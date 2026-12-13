package creditflow.logic;

import creditflow.data.Neighbor;
import creditflow.data.ReferenceData;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** SR-FR-2: credit-limit formula and limit-improvement feedback. */
public class CreditLimitGenerator {

    public static final double LIMIT_FLOOR = 500.0;
    public static final double LIMIT_CEILING = 30_000.0;
    public static final double INCOME_CAP_RATE = 0.35;

    // Thresholds deciding which attributes are restricting the limit.
    public static final double GOOD_SCORE = 740;
    public static final double GOOD_DTI = 0.20;
    public static final double GOOD_PTI = 0.30;
    public static final double GOOD_HISTORY_YEARS = 5;
    public static final double GOOD_SAVINGS_RATE = 0.05;

    private final ReferenceData reference;
    private double[] referenceLimits;

    public CreditLimitGenerator(ReferenceData reference) {
        this.reference = reference;
    }

    public CreditLimitGenerator() {
        this(null);
    }

    // ------------------------------------------------------------------- formula
    public static double clamp(double value, double minVal, double maxVal) {
        if (value < minVal) {
            return minVal;
        }
        if (value > maxVal) {
            return maxVal;
        }
        return value;
    }

    /** Round half up to the nearest $100. */
    public static double roundToHundred(double value) {
        return Math.floor(value / 100.0 + 0.5) * 100.0;
    }

    /** Every intermediate value of the SR-FR-2 formula. */
    public static class Breakdown {
        public double scoreFactor;
        public double debtFactor;
        public double historyFactor;
        public double base;
        public double savingsBonus;
        public double rawLimit;
        public double ceiling;
        public double limit;
        public boolean atCeiling;
        public boolean atFloor;
    }

    public Breakdown calculateBreakdown(Map<String, Double> form) {
        Breakdown b = new Breakdown();
        double income = form.get("annual_income");
        b.scoreFactor = clamp((form.get("credit_score") - 300) / 550, 0.40, 1.00);
        b.debtFactor = clamp(1 - form.get("debt_to_income_ratio"), 0.50, 1.00);
        b.historyFactor = clamp(1
                - 0.15 * form.get("defaults_on_file")
                - 0.05 * form.get("delinquencies_last_2yrs")
                - 0.10 * form.get("derogatory_marks"), 0.50, 1.00);
        b.base = 0.20 * income * b.scoreFactor * b.debtFactor * b.historyFactor;
        b.savingsBonus = 0.05 * form.get("savings_assets");
        b.rawLimit = b.base + b.savingsBonus;
        b.ceiling = Math.min(LIMIT_CEILING, INCOME_CAP_RATE * income);
        b.limit = roundToHundred(clamp(b.rawLimit, LIMIT_FLOOR, b.ceiling));
        b.atCeiling = b.rawLimit >= b.ceiling;
        b.atFloor = b.rawLimit <= LIMIT_FLOOR;
        return b;
    }

    /** Credit limit for an Approved (1) applicant, rounded to the nearest $100. */
    public double genCreditLimit(int prediction, Map<String, Double> form) {
        if (prediction != 1) {
            throw new IllegalArgumentException("A credit limit is only generated for Approved (1) applicants.");
        }
        return calculateBreakdown(form).limit;
    }

    // ------------------------------------------------------------------ feedback

    /** Most similar approved applicant whose formula limit is higher (SR-FR-2 Step 6). */
    public Neighbor findHigherLimitNeighbor(Map<String, Double> form, double limit) {
        if (reference == null || reference.getStatus() != ReferenceData.Status.OK) {
            return null;
        }
        if (referenceLimits == null) {
            referenceLimits = new double[reference.size()];
            for (int i = 0; i < reference.size(); i++) {
                referenceLimits[i] = calculateBreakdown(reference.record(i)).limit;
            }
        }
        boolean[] allowed = new boolean[referenceLimits.length];
        for (int i = 0; i < allowed.length; i++) {
            allowed[i] = referenceLimits[i] > limit;
        }
        Neighbor neighbor = reference.nearest(form, allowed);
        if (neighbor != null) {
            neighbor.setCreditLimit(calculateBreakdown(neighbor.getValues()).limit);
        }
        return neighbor;
    }

    /** One piece of limit advice. */
    public static class Advice {
        public final String attribute;
        public final String title;
        public final String message;

        Advice(String attribute, String title, String message) {
            this.attribute = attribute;
            this.title = title;
            this.message = message;
        }
    }

    /** Attributes restricting the calculated limit (SR-FR-2 Steps 5-8). */
    public List<Advice> limitFeedback(Map<String, Double> form, Neighbor neighbor) {
        List<Advice> items = new ArrayList<>();
        double score = form.get("credit_score");
        double dti = form.get("debt_to_income_ratio");
        double pti = form.getOrDefault("payment_to_income_ratio", 0.0);
        double history = form.getOrDefault("credit_history_years", 0.0);
        double income = form.get("annual_income");
        double savings = form.get("savings_assets");

        if (score < GOOD_SCORE) {
            items.add(new Advice("credit_score", "Raise your credit score", String.format(
                    "A score of %d reduces your limit. Scores of %d+ earn a much larger multiplier - "
                            + "pay on time and keep card balances low.", Math.round(score), (int) GOOD_SCORE)));
        }
        if (dti > GOOD_DTI) {
            items.add(new Advice("debt_to_income_ratio", "Lower your debt relative to income", String.format(
                    "Your current debt equals %.1f%% of your income. Paying it down below %.0f%% "
                            + "would raise your limit.", dti * 100, GOOD_DTI * 100)));
        }
        if (pti > GOOD_PTI) {
            items.add(new Advice("payment_to_income_ratio", "Reduce payment obligations", String.format(
                    "Expected payments take %.1f%% of your income. Requesting a smaller amount or "
                            + "increasing income lowers this ratio.", pti * 100)));
        }
        if (form.get("defaults_on_file") > 0) {
            items.add(new Advice("defaults_on_file", "Resolve defaults on file",
                    "A default on file cuts 15% from your limit multiplier. Resolving it helps most."));
        }
        if (form.get("delinquencies_last_2yrs") > 0) {
            items.add(new Advice("delinquencies_last_2yrs", "Avoid late payments",
                    "Each recent delinquency cuts 5% from your limit multiplier. They age off over time."));
        }
        if (form.get("derogatory_marks") > 0) {
            items.add(new Advice("derogatory_marks", "Address derogatory marks",
                    "Each derogatory mark cuts 10% from your limit multiplier. Check your report for errors."));
        }
        if (history < GOOD_HISTORY_YEARS) {
            items.add(new Advice("credit_history_years", "Build a longer credit history", String.format(
                    "%.1f years of history is limited. Keeping accounts open in good standing lengthens it.",
                    history)));
        }
        if (income > 0 && savings / income < GOOD_SAVINGS_RATE) {
            items.add(new Advice("savings_assets", "Grow your savings",
                    "5% of your savings is added directly to your limit, and savings show stability."));
        }
        return items;
    }
}
