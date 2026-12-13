package creditflow.logic;

import creditflow.Config;
import creditflow.data.Neighbor;
import creditflow.data.ReferenceData;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** SR-FR-3: denial improvement recommendations. */
public class FeedbackGenerator {

    public static final String NO_RECOMMENDATIONS =
            "No specific improvement recommendations were identified using the current evaluation rules.";
    public static final String NO_APPROVED_RECORDS = "No approved credit card comparison record is available.";
    public static final String COMPARISON_UNAVAILABLE = "Approved applicant comparison is unavailable.";
    public static final String DISCLAIMER = "These recommendations are informational and do not guarantee "
            + "approval. The comparison applicant's approval does not establish that changing any particular "
            + "attribute will result in approval.";

    private static final class Rule {
        final Predicate<Map<String, Double>> condition;
        final String message;

        Rule(Predicate<Map<String, Double>> condition, String message) {
            this.condition = condition;
            this.message = message;
        }
    }

    /** The seven rules of SR-FR-3 Step 4, in order. */
    private static final List<Rule> RULES = List.of(
            new Rule(f -> f.get("credit_score") < 670,
                    "Improve your credit score by making payments on time and maintaining responsible "
                            + "credit usage."),
            new Rule(f -> f.get("debt_to_income_ratio") > 0.36,
                    "Your debt-to-income ratio exceeds 36%. Consider reducing your outstanding debt relative "
                            + "to your income."),
            new Rule(f -> f.get("payment_to_income_ratio") > 0.30,
                    "Your payment-to-income ratio exceeds 30%. Consider reducing recurring debt payments "
                            + "relative to your income."),
            new Rule(f -> f.get("defaults_on_file") == 1.0,
                    "Your credit history contains a recorded default. Resolve any outstanding defaulted "
                            + "obligations where possible and maintain consistent payment behavior."),
            new Rule(f -> f.get("delinquencies_last_2yrs") > 0,
                    "Your credit history contains late or delinquent payments within the last two years. "
                            + "Make future payments on time to establish a more consistent payment history."),
            new Rule(f -> f.get("derogatory_marks") > 0,
                    "Your credit history contains derogatory marks. Review your credit reports for errors "
                            + "and address outstanding negative credit obligations where possible."),
            new Rule(f -> f.get("annual_income") > 0 && f.get("savings_assets") / f.get("annual_income") < 0.05,
                    "Your reported savings are less than 5% of your annual income. Consider building savings "
                            + "to improve your financial stability."));

    private final ReferenceData reference;

    public FeedbackGenerator(ReferenceData reference) {
        this.reference = reference;
    }

    // ---------------------------------------------------------------- similarity

    /** Normalised distance over the ten attributes (SR-FR-3 Step 2). */
    public static double checkSimilarity(Map<String, Double> caseRecord, Map<String, Double> form) {
        double total = 0;
        for (Map.Entry<String, Double> e : Config.SIMILARITY_SCALES.entrySet()) {
            double diff = Math.abs(form.get(e.getKey()) - caseRecord.get(e.getKey())) / e.getValue();
            total += Math.min(1.0, diff);
        }
        return total / Config.SIMILARITY_SCALES.size();
    }

    /** Smallest stored distance wins; ties go to the lexicographically smallest customer_id. */
    public static Neighbor selectNearestNeighbor(List<Neighbor> candidates) {
        Neighbor best = null;
        for (Neighbor c : candidates) {
            if (best == null || c.getDistance() < best.getDistance() - 1e-12
                    || (Math.abs(c.getDistance() - best.getDistance()) <= 1e-12
                    && c.getCustomerId().compareTo(best.getCustomerId()) < 0)) {
                best = c;
            }
        }
        return best;
    }

    /** Computes each candidate's distance to the form, then selects the nearest. */
    public static Neighbor selectNearestNeighbor(List<Neighbor> candidates, Map<String, Double> form) {
        for (Neighbor c : candidates) {
            c.setDistance(checkSimilarity(c.getValues(), form));
        }
        return selectNearestNeighbor(candidates);
    }

    // ----------------------------------------------------------- recommendations

    /**
     * Evaluates the seven rules in order; each satisfied rule adds one message.
     * The neighbour is informational only and never changes the thresholds.
     */
    public List<String> generateFeedback(Map<String, Double> form, Neighbor neighbor) {
        List<String> recommendations = new ArrayList<>();
        for (Rule rule : RULES) {
            if (rule.condition.test(form) && !recommendations.contains(rule.message)) {
                recommendations.add(rule.message);
            }
        }
        return recommendations;
    }

    /** 1-based numbers of the rules the form satisfies. */
    public static List<Integer> triggeredRules(Map<String, Double> form) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < RULES.size(); i++) {
            if (RULES.get(i).condition.test(form)) {
                out.add(i + 1);
            }
        }
        return out;
    }

    // -------------------------------------------------------------------- report

    /** One row of the side-by-side comparison. */
    public static class ComparisonRow {
        public final String attribute;
        public final double applicant;
        public final double approved;

        public ComparisonRow(String attribute, double applicant, double approved) {
            this.attribute = attribute;
            this.applicant = applicant;
            this.approved = approved;
        }
    }

    /** Sections in display order: result, comparison, recommendations, disclaimer. */
    public static class DenialReport {
        public final String result = "Denied";
        public List<ComparisonRow> comparison;
        public String comparisonMessage;
        public List<String> recommendations;
        public String noRecommendationsMessage;
        public List<Integer> triggeredRules;
        public final String disclaimer = DISCLAIMER;
    }

    public DenialReport buildDenialReport(Map<String, Double> form) {
        DenialReport report = new DenialReport();
        ReferenceData.Status status = reference == null ? ReferenceData.Status.UNAVAILABLE : reference.getStatus();
        Neighbor neighbor = null;
        if (status == ReferenceData.Status.EMPTY) {
            report.comparisonMessage = NO_APPROVED_RECORDS;          // Exception Case 1
        } else if (status != ReferenceData.Status.OK) {
            report.comparisonMessage = COMPARISON_UNAVAILABLE;       // Exception Case 2
        } else {
            neighbor = reference.nearest(form);
            if (neighbor == null) {
                report.comparisonMessage = NO_APPROVED_RECORDS;
            } else {
                report.comparison = new ArrayList<>();
                for (String a : Config.COMPARISON_ATTRIBUTES) {
                    report.comparison.add(new ComparisonRow(a, form.get(a), neighbor.get(a)));
                }
            }
        }
        report.recommendations = generateFeedback(form, neighbor);
        report.noRecommendationsMessage = report.recommendations.isEmpty() ? NO_RECOMMENDATIONS : null;
        report.triggeredRules = triggeredRules(form);
        return report;
    }
}
