import java.util.*;

public class UserData {
    /** Revised twelve-input contract; no predetermined splitting rules. */
    public static final List<String> FINANCIAL_FIELDS = List.of(
            "age", "occupation_status", "years_employed", "annual_income", "credit_score",
            "credit_history_years", "savings_assets", "current_debt", "defaults_on_file",
            "delinquencies_last_2yrs", "derogatory_marks", "loan_intent"
    );
    public static final List<String> FORM_FIELDS = FINANCIAL_FIELDS;
    private static final Map<String, List<String>> CATEGORIES = Map.of(
            "occupation_status", List.of("Employed", "Self-Employed", "Student"),
            "loan_intent", List.of("Business", "Debt Consolidation", "Education",
                    "Home Improvement", "Medical", "Personal")
    );
    private Map<String, Object> form = new LinkedHashMap<>();

    public static List<String> categories(String key) {
        return CATEGORIES.getOrDefault(key, List.of());
    }

    public static boolean isCategorical(String key) {
        return CATEGORIES.containsKey(key);
    }

    public static boolean isPredictiveField(String attribute) {
        return FINANCIAL_FIELDS.contains(attribute);
    }

    public static boolean isValidCategory(String key, Object value) {
        return value instanceof String text && categories(key).contains(text);
    }

    public boolean validateForm(Map<String, ?> input) {
        form = new LinkedHashMap<>();
        try {
            for (String key : FORM_FIELDS) {
                Object raw = input.get(key);
                if (isCategorical(key)) {
                    if (!isValidCategory(key, raw)) {
                        return false;
                    }
                    form.put(key, raw);
                    continue;
                }
                double value = raw instanceof Number n ? n.doubleValue() : Double.parseDouble(String.valueOf(raw));
                if (!Double.isFinite(value) || value < 0) {
                    return false;
                }
                form.put(key, value);
            }
            double score = getFeatureValue("credit_score");
            if (getFeatureValue("age") < 18 || getFeatureValue("annual_income") <= 0 || score < 300 || score > 850 || score != Math.rint(score)) {
                return false;
            }
            if (getFeatureValue("defaults_on_file") > 1) {
                return false;
            }
            for (String key : List.of("age", "defaults_on_file", "delinquencies_last_2yrs", "derogatory_marks")) {
                if (getFeatureValue(key) != Math.rint(getFeatureValue(key))) {
                    return false;
                }
            }
            calculateDerivedRatios(
                    getFeatureValue("annual_income"),
                    getFeatureValue("current_debt")
            );
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    public void calculateDerivedRatios(double income, double debt) {
        if (income <= 0 || !Double.isFinite(income)) {
            throw new IllegalArgumentException("Income must be positive");
        }
        // Derived for limit and feedback only; not eligible for tree splits.
        double ratio = debt / income;
        if (!Double.isFinite(ratio)) {
            throw new IllegalArgumentException("Invalid debt-to-income ratio");
        }
        form.put("debt_to_income_ratio", ratio);
    }

    public double getFeatureValue(String attribute_name) {
        return DataTable.number(form, attribute_name);
    }

    public Map<String, Object> getForm() {
        return Map.copyOf(form);
    }
}
