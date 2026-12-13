import java.util.*;

public class UserData {
    /** Input contract from SR-FR-0, not a ranking or a predetermined split list. */
    public static final List<String> FINANCIAL_FIELDS = List.of(
            "annual_income", "credit_score", "current_debt", "debt_to_income_ratio",
            "payment_to_income_ratio", "savings_assets", "credit_history_years",
            "defaults_on_file", "delinquencies_last_2yrs", "derogatory_marks");
    public static final List<String> FORM_FIELDS = List.of(
            "annual_income", "credit_score", "current_debt", "required_payment",
            "savings_assets", "credit_history_years", "defaults_on_file",
            "delinquencies_last_2yrs", "derogatory_marks");
    private Map<String, Double> form = new LinkedHashMap<>();

    public static boolean isPredictiveField(String attribute) {
        return FINANCIAL_FIELDS.contains(attribute);
    }

    public boolean validateForm(Map<String, ?> input) {
        form = new LinkedHashMap<>();
        try {
            for (String key : FORM_FIELDS) {
                Object raw = input.get(key);
                double value = raw instanceof Number n ? n.doubleValue() : Double.parseDouble(String.valueOf(raw));
                if (!Double.isFinite(value) || value < 0) {
                    return false;
                }
                form.put(key, value);
            }
            double score = form.get("credit_score");
            if (form.get("annual_income") <= 0 || score < 300 || score > 850 || score != Math.rint(score)) {
                return false;
            }
            if (form.get("defaults_on_file") > 1) {
                return false;
            }
            for (String key : List.of("defaults_on_file", "delinquencies_last_2yrs", "derogatory_marks")) {
                if (form.get(key) != Math.rint(form.get(key))) {
                    return false;
                }
            }
            calculateDerivedRatios(form.get("annual_income"), form.get("current_debt"), form.get("required_payment"));
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public void calculateDerivedRatios(double income, double debt, double payment) {
        if (income <= 0 || !Double.isFinite(income)) {
            throw new IllegalArgumentException("Income must be positive");
        }
        form.put("debt_to_income_ratio", debt / income);
        form.put("payment_to_income_ratio", payment / income);
    }

    public double getFeatureValue(String attribute_name) {
        return form.get(attribute_name);
    }

    public Map<String, Double> getForm() {
        return Map.copyOf(form);
    }
}
