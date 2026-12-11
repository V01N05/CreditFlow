import java.util.*;

public class FeedbackGenerator {
    public static final String DISCLAIMER = "These recommendations are informational and do not guarantee approval. "
            + "The comparison applicant's approval does not establish that changing any particular attribute will result in approval.";
    private static final Map<String, Double> SCALES = Map.of(
            "credit_score", 100.0, "annual_income", 50000.0, "current_debt", 20000.0,
            "debt_to_income_ratio", 0.20, "payment_to_income_ratio", 0.20, "savings_assets", 5000.0,
            "credit_history_years", 10.0, "defaults_on_file", 1.0,
            "delinquencies_last_2yrs", 3.0, "derogatory_marks", 2.0);
    private final CreditLimitGenerator limits = new CreditLimitGenerator();

    public double checkSimilarity(Map<String, ?> case_record, Map<String, ?> form) {
        double distance = 0;
        for (String attribute : UserData.FINANCIAL_FIELDS) {
            distance += Math.min(1, Math.abs(DataTable.number(form, attribute)
                    - DataTable.number(case_record, attribute)) / SCALES.get(attribute));
        }
        return distance / SCALES.size();
    }

    public Map<String, Object> selectNearestNeighbor(List<Map<String, Object>> candidates, Map<String, ?> form) {
        Map<String, Object> best = null;
        double best_distance = Double.POSITIVE_INFINITY;
        for (Map<String, Object> candidate : candidates) {
            double distance = checkSimilarity(candidate, form);
            if (best == null || distance < best_distance - 1e-12
                    || (Math.abs(distance - best_distance) <= 1e-12
                    && String.valueOf(candidate.get("customer_id")).compareTo(String.valueOf(best.get("customer_id"))) < 0)) {
                best = candidate;
                best_distance = distance;
            }
        }
        return best;
    }

    public Map<String, Object> findApprovedNeighbor(Map<String, ?> form, DataTable approved_cases) {
        return selectNearestNeighbor(approved_cases.getApprovedCases().getRows(), form);
    }

    public Map<String, Object> findHigherNeighbor(DataTable approved_cases, Map<String, ?> form, double credit_limit) {
        List<Map<String, Object>> candidates = approved_cases.getApprovedCases().getRows().stream()
                .filter(row -> limits.compareLimits(row, credit_limit)).toList();
        return selectNearestNeighbor(candidates, form);
    }

    public List<String> generateFeedback(Map<String, ?> form, Map<String, ?> neighbor) {
        List<String> feedback = new ArrayList<>();
        if (DataTable.number(form, "credit_score") < 670) {
            feedback.add("Improve your credit score by making payments on time and maintaining responsible credit usage.");
        }
        if (DataTable.number(form, "debt_to_income_ratio") > 0.36) {
            feedback.add("Your debt-to-income ratio exceeds 36%. Consider reducing your outstanding debt relative to your income.");
        }
        if (DataTable.number(form, "payment_to_income_ratio") > 0.30) {
            feedback.add("Your payment-to-income ratio exceeds 30%. Consider reducing recurring debt payments relative to your income.");
        }
        if (DataTable.number(form, "defaults_on_file") == 1) {
            feedback.add("Your credit history contains a recorded default. Resolve any outstanding defaulted obligations where possible and maintain consistent payment behavior.");
        }
        if (DataTable.number(form, "delinquencies_last_2yrs") > 0) {
            feedback.add("Your credit history contains late or delinquent payments within the last two years. Make future payments on time to establish a more consistent payment history.");
        }
        if (DataTable.number(form, "derogatory_marks") > 0) {
            feedback.add("Your credit history contains derogatory marks. Review your credit reports for errors and address outstanding negative credit obligations where possible.");
        }
        double income = DataTable.number(form, "annual_income");
        if (income > 0 && DataTable.number(form, "savings_assets") / income < 0.05) {
            feedback.add("Your reported savings are less than 5% of your annual income. Consider building savings to improve your financial stability.");
        }
        if (feedback.isEmpty()) {
            feedback.add("No specific improvement recommendations were identified using the current evaluation rules.");
        }
        return feedback;
    }

    public List<String> generateLimitFeedback(Map<String, ?> form, Map<String, ?> neighbor) {
        List<String> feedback = new ArrayList<>();
        if (neighbor != null) {
            double current = limits.calculateCreditLimit(form);
            for (String attribute : List.of("credit_score", "debt_to_income_ratio", "defaults_on_file",
                    "delinquencies_last_2yrs", "derogatory_marks", "annual_income", "savings_assets")) {
                double value = DataTable.number(form, attribute);
                double comparison = DataTable.number(neighbor, attribute);
                Map<String, Object> modified = new HashMap<>(form);
                boolean higher_is_better = List.of("credit_score", "annual_income", "savings_assets").contains(attribute);
                if ((higher_is_better && comparison <= value) || (!higher_is_better && comparison >= value)) {
                    continue;
                }
                modified.put(attribute, comparison);
                if (limits.calculateCreditLimit(modified) > current) {
                    feedback.add("Consider " + (higher_is_better ? "improving " : "reducing ")
                            + attribute.replace('_', ' ') + ". This factor reduced the estimated limit compared with the reference profile.");
                }
            }
        }
        if (feedback.isEmpty()) {
            feedback.add("No recommendations");
        }
        return feedback;
    }
}
