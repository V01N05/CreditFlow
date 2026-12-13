package creditflow.logic;

import creditflow.Config;
import creditflow.data.DataTable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One applicant's information: form validation and derived ratios
 * (SR-FR-1 Steps 1-6).
 */
public class UserData {

    /** field -> {label, min, max, integerOnly(1/0)} */
    static final Map<String, Object[]> REQUIRED_NUMERIC = new LinkedHashMap<>();
    static final Map<String, Object[]> OPTIONAL_NUMERIC = new LinkedHashMap<>();
    static final Map<String, String> CATEGORY_FIELDS = new LinkedHashMap<>();

    static {
        REQUIRED_NUMERIC.put("age", new Object[]{"Age", 18.0, 100.0, true});
        REQUIRED_NUMERIC.put("years_employed", new Object[]{"Years employed", 0.0, 60.0, false});
        REQUIRED_NUMERIC.put("annual_income", new Object[]{"Annual income", 1.0, 10_000_000.0, false});
        REQUIRED_NUMERIC.put("credit_score", new Object[]{"Credit score", 300.0, 850.0, true});
        REQUIRED_NUMERIC.put("credit_history_years", new Object[]{"Credit history", 0.0, 80.0, false});
        REQUIRED_NUMERIC.put("savings_assets", new Object[]{"Savings & assets", 0.0, 100_000_000.0, false});
        REQUIRED_NUMERIC.put("current_debt", new Object[]{"Current debt", 0.0, 100_000_000.0, false});
        REQUIRED_NUMERIC.put("defaults_on_file", new Object[]{"Defaults on file", 0.0, 1.0, true});
        REQUIRED_NUMERIC.put("delinquencies_last_2yrs", new Object[]{"Delinquencies", 0.0, 50.0, true});
        REQUIRED_NUMERIC.put("derogatory_marks", new Object[]{"Derogatory marks", 0.0, 50.0, true});
        REQUIRED_NUMERIC.put("loan_amount", new Object[]{"Requested credit", 100.0, 1_000_000.0, false});

        OPTIONAL_NUMERIC.put("interest_rate", new Object[]{"Interest rate", 0.0, 100.0, false});
        OPTIONAL_NUMERIC.put("required_payment", new Object[]{"Yearly payment", 0.0, 100_000_000.0, false});
        OPTIONAL_NUMERIC.put("debt_to_income_ratio", new Object[]{"Debt-to-income ratio", 0.0, 100.0, false});
        OPTIONAL_NUMERIC.put("payment_to_income_ratio", new Object[]{"Payment-to-income ratio", 0.0, 100.0, false});
        OPTIONAL_NUMERIC.put("loan_to_income_ratio", new Object[]{"Credit-to-income ratio", 0.0, 100.0, false});

        CATEGORY_FIELDS.put("occupation_status", "Occupation status");
        CATEGORY_FIELDS.put("loan_intent", "Primary use");
    }

    private static final List<String> RATIO_FIELDS =
            List.of("debt_to_income_ratio", "payment_to_income_ratio", "loan_to_income_ratio");

    private final Map<String, Double> values = new LinkedHashMap<>();
    private final Map<String, String> errors = new LinkedHashMap<>();
    private Map<String, ?> raw;

    public UserData() {
        this(new LinkedHashMap<String, Object>());
    }

    public UserData(Map<String, ?> form) {
        this.raw = form == null ? new LinkedHashMap<String, Object>() : form;
    }

    // ------------------------------------------------------------- validation

    public boolean validateForm(Map<String, ?> form) {
        this.raw = form == null ? new LinkedHashMap<String, Object>() : form;
        return validateForm();
    }

    /**
     * Checks that every required field is present, numeric and in range.
     * Fills {@link #getErrors()} and the internal values. Returns true if valid.
     */
    public boolean validateForm() {
        values.clear();
        errors.clear();

        for (Map.Entry<String, Object[]> e : REQUIRED_NUMERIC.entrySet()) {
            checkNumber(e.getKey(), e.getValue(), true);
        }
        for (Map.Entry<String, Object[]> e : OPTIONAL_NUMERIC.entrySet()) {
            checkNumber(e.getKey(), e.getValue(), false);
        }
        for (Map.Entry<String, String> e : CATEGORY_FIELDS.entrySet()) {
            Object v = raw.get(e.getKey());
            if (isBlank(v)) {
                errors.put(e.getKey(), e.getValue() + " is required.");
                continue;
            }
            Double code = DataTable.encodeCategory(e.getKey(), v);
            if (code == null) {
                errors.put(e.getKey(), "Please choose a valid " + e.getValue().toLowerCase() + ".");
            } else {
                values.put(e.getKey(), code);
            }
        }
        if (!errors.isEmpty()) {
            return false;
        }

        // SR-FR-1 Step 4: derive ratios the applicant did not enter directly.
        double payment = values.containsKey("required_payment")
                ? values.get("required_payment")
                : values.get("loan_amount") / Config.PAYMENT_YEARS;
        calculateDerivedRatios(values.get("annual_income"), values.get("current_debt"), payment,
                values.get("loan_amount"));
        return true;
    }

    private void checkNumber(String field, Object[] rule, boolean required) {
        String label = (String) rule[0];
        double low = (Double) rule[1];
        double high = (Double) rule[2];
        boolean integer = (Boolean) rule[3];
        Object v = raw.get(field);
        if (isBlank(v)) {
            if (required) {
                errors.put(field, label + " is required.");
            }
            return;
        }
        Double number = toNumber(v);
        if (number == null) {
            errors.put(field, label + " must be a number.");
        } else if (number < low || number > high) {
            errors.put(field, String.format("%s must be between %s and %s.", label, plain(low), plain(high)));
        } else if (integer && number != Math.floor(number)) {
            errors.put(field, label + " must be a whole number.");
        } else {
            values.put(field, number);
        }
    }

    /**
     * debt_to_income = debt / income; payment_to_income = yearly payment / income.
     * Ratios entered directly are kept.
     */
    public void calculateDerivedRatios(double income, double debt, double payment) {
        calculateDerivedRatios(income, debt, payment, Double.NaN);
    }

    public void calculateDerivedRatios(double income, double debt, double payment, double requested) {
        if (!(income > 0)) {
            throw new IllegalArgumentException("Annual income must be greater than zero.");
        }
        values.putIfAbsent("annual_income", income);
        values.putIfAbsent("current_debt", debt);
        values.put("required_payment", payment);
        if (!explicit("debt_to_income_ratio")) {
            values.put("debt_to_income_ratio", debt / income);
        }
        if (!explicit("payment_to_income_ratio")) {
            values.put("payment_to_income_ratio", payment / income);
        }
        if (!Double.isNaN(requested) && !explicit("loan_to_income_ratio")) {
            values.put("loan_to_income_ratio", requested / income);
        }
    }

    private boolean explicit(String ratio) {
        return RATIO_FIELDS.contains(ratio) && !isBlank(raw.get(ratio)) && values.containsKey(ratio);
    }

    // ------------------------------------------------------------------ access
    public double getFeatureValue(String name) {
        Double v = values.get(name);
        if (v == null) {
            throw new IllegalArgumentException("No value for " + name);
        }
        return v;
    }

    public Map<String, String> getErrors() {
        return errors;
    }

    /**
     * All model features in training format. Optional fields left blank (e.g.
     * interest rate) are filled with the stored training medians.
     */
    public Map<String, Double> toFeatureMap(Map<String, Double> defaults) {
        Map<String, Double> features = new LinkedHashMap<>();
        for (String f : Config.FEATURES) {
            if (values.containsKey(f)) {
                features.put(f, values.get(f));
            } else if (defaults != null && defaults.containsKey(f)) {
                features.put(f, defaults.get(f));
            } else {
                throw new IllegalStateException("No value available for feature '" + f + "'");
            }
        }
        return features;
    }

    public List<String> imputedFields(Map<String, Double> defaults) {
        List<String> out = new ArrayList<>();
        for (String f : Config.FEATURES) {
            if (!values.containsKey(f) && defaults != null && defaults.containsKey(f)) {
                out.add(f);
            }
        }
        return out;
    }

    // ----------------------------------------------------------------- helpers
    static boolean isBlank(Object v) {
        return v == null || (v instanceof String && ((String) v).trim().isEmpty());
    }

    static Double toNumber(Object v) {
        if (v instanceof Boolean) {
            return null;
        }
        if (v instanceof Number) {
            double d = ((Number) v).doubleValue();
            return Double.isNaN(d) || Double.isInfinite(d) ? null : d;
        }
        String text = v.toString().trim().replace(",", "").replace("$", "");
        if (text.isEmpty()) {
            return null;
        }
        try {
            double d = Double.parseDouble(text);
            return Double.isNaN(d) || Double.isInfinite(d) ? null : d;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String plain(double d) {
        return d == Math.floor(d) ? String.format("%,d", (long) d) : String.valueOf(d);
    }
}
