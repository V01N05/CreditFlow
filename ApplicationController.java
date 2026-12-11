import java.util.*;

public class ApplicationController {
    private final RandomForest forest;
    private final CreditLimitGenerator limits = new CreditLimitGenerator();
    private final FeedbackGenerator feedback = new FeedbackGenerator();
    private int current_prediction = -1;

    public ApplicationController(RandomForest forest) {
        this.forest = forest;
    }

    public int getCurrentPrediction() {
        return current_prediction;
    }

    public List<String> processSubmission(Map<String, ?> form) {
        current_prediction = -1;
        UserData data = new UserData();
        if (!data.validateForm(form)) {
            throw new IllegalArgumentException("refill form");
        }
        Map<String, Double> current_form = data.getForm();
        current_prediction = forest.getPrediction(current_form);
        return current_prediction == 1 ? routeToCreditLimit(1, current_form) : routeToDenialFeedback(0, current_form);
    }

    public List<String> routeToCreditLimit(int prediction, Map<String, ?> form) {
        double limit = limits.genCreditLimit(prediction, form);
        List<String> result = new ArrayList<>();
        result.add("Application Result: Approved (1)");
        result.add("Estimated credit limit: " + ApplicationGUI.formatCurrency(limit));
        result.add("Credit limit improvement feedback:");
        try {
            Map<String, Object> neighbor = feedback.findHigherNeighbor(forest.getApprovedCases(), form, limit);
            result.addAll(feedback.generateLimitFeedback(form, neighbor));
        } catch (RuntimeException ex) {
            result.add("Approved applicant comparison is unavailable.");
        }
        result.add(FeedbackGenerator.DISCLAIMER);
        return result;
    }

    public List<String> routeToDenialFeedback(int prediction, Map<String, ?> form) {
        if (prediction != 0) {
            throw new IllegalArgumentException("Denial result required");
        }
        List<String> result = new ArrayList<>();
        result.add("Application Result: Denied (0)");
        Map<String, Object> neighbor = null;
        try {
            neighbor = feedback.findApprovedNeighbor(form, forest.getApprovedCases());
            if (neighbor == null) {
                result.add("No approved credit card comparison record is available.");
            } else {
                result.add("Comparison with Similar Approved Applicant (you | reference):");
                for (String key : List.of("credit_score", "annual_income", "current_debt", "debt_to_income_ratio", "payment_to_income_ratio")) {
                    result.add(key.replace('_', ' ') + ": " + format(key, DataTable.number(form, key))
                            + " | " + format(key, DataTable.number(neighbor, key)));
                }
            }
        } catch (RuntimeException ex) {
            result.add("Approved applicant comparison is unavailable.");
        }
        result.add("Improvement Recommendations:");
        result.addAll(feedback.generateFeedback(form, neighbor));
        result.add(FeedbackGenerator.DISCLAIMER);
        return result;
    }

    private String format(String key, double value) {
        if (key.endsWith("ratio")) {
            return ApplicationGUI.formatPercentage(value);
        }
        if (key.equals("credit_score")) {
            return ApplicationGUI.formatCreditScore(value);
        }
        return ApplicationGUI.formatCurrency(value);
    }
}
