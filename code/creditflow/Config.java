package creditflow;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Central configuration (SR-FR-0 "Random Forest Configuration" table, SR-FR-3 scales).
 */
public final class Config {

    private Config() {
    }

    // ------------------------------------------------------------- dataset schema
    public static final String TARGET = "loan_status";
    public static final String ID_COLUMN = "customer_id";
    public static final String PRODUCT_COLUMN = "product_type";
    public static final String PRODUCT_VALUE = "Credit Card";

    /** The ten core financial attributes from SR-FR-0 "Inputs and Sources". */
    public static final List<String> CORE_FEATURES = List.of(
            "annual_income",
            "credit_score",
            "current_debt",
            "debt_to_income_ratio",
            "payment_to_income_ratio",
            "savings_assets",
            "credit_history_years",
            "defaults_on_file",
            "delinquencies_last_2yrs",
            "derogatory_marks");

    /**
     * The 16 predictive attributes: everything the 13-question form collects plus
     * the three ratios derived from it. The ten core attributes come first so they
     * keep their place in the predefined feature order used for tie-breaking in
     * decisionMaker() (SR-FR-0, Step 20). interest_rate is not used because the
     * applicant is never asked for it.
     */
    public static final List<String> FEATURES = concat(CORE_FEATURES, List.of(
            "age",
            "years_employed",
            "loan_amount",
            "loan_to_income_ratio",
            "occupation_status",
            "loan_intent"));

    /** Categorical attributes are ordinal-encoded with these fixed category lists. */
    public static final Map<String, List<String>> CATEGORICAL_FEATURES = orderedMap(
            "occupation_status", List.of("Employed", "Self-Employed", "Student"),
            "loan_intent", List.of("Business", "Debt Consolidation", "Education",
                    "Home Improvement", "Medical", "Personal"));

    /** payment_to_income = (requested amount / 3) / income in the dataset. */
    public static final double PAYMENT_YEARS = 3.0;

    // --------------------------------------------------------- forest parameters
    public static final int N_TREES = 100;
    public static final int MAX_DEPTH = 20;
    public static final int MIN_RECORDS_TO_SPLIT = 4;
    public static final int MIN_RECORDS_PER_CHILD = 2;
    public static final int FEATURES_PER_NODE = (int) Math.floor(Math.sqrt(FEATURES.size())); // 4
    public static final double TEST_RATIO = 0.20;
    public static final long RANDOM_SEED = 42L;

    // ------------------------------------------------- SR-FR-3 similarity scales
    public static final Map<String, Double> SIMILARITY_SCALES = orderedMap(
            "credit_score", 100.0,
            "annual_income", 50_000.0,
            "current_debt", 20_000.0,
            "debt_to_income_ratio", 0.20,
            "payment_to_income_ratio", 0.20,
            "savings_assets", 5_000.0,
            "credit_history_years", 10.0,
            "defaults_on_file", 1.0,
            "delinquencies_last_2yrs", 3.0,
            "derogatory_marks", 2.0);

    /** Attributes shown side by side in the denial comparison (SR-FR-3 Step 3). */
    public static final List<String> COMPARISON_ATTRIBUTES = List.of(
            "credit_score", "annual_income", "current_debt",
            "debt_to_income_ratio", "payment_to_income_ratio");

    public static final Map<String, String> FEATURE_LABELS = orderedMap(
            "annual_income", "Annual income",
            "credit_score", "Credit score",
            "current_debt", "Current debt",
            "debt_to_income_ratio", "Debt-to-income ratio",
            "payment_to_income_ratio", "Payment-to-income ratio",
            "savings_assets", "Savings & assets",
            "credit_history_years", "Credit history",
            "defaults_on_file", "Defaults on file",
            "delinquencies_last_2yrs", "Delinquencies (last 2 yrs)",
            "derogatory_marks", "Derogatory marks",
            "age", "Age",
            "years_employed", "Years employed",
            "loan_amount", "Requested credit",
            "interest_rate", "Interest rate",
            "loan_to_income_ratio", "Credit-to-income ratio",
            "occupation_status", "Occupation status",
            "loan_intent", "Loan intent");

    /** money | ratio | score | years | count | category | percent */
    public static final Map<String, String> FEATURE_KINDS = orderedMap(
            "annual_income", "money",
            "credit_score", "score",
            "current_debt", "money",
            "debt_to_income_ratio", "ratio",
            "payment_to_income_ratio", "ratio",
            "savings_assets", "money",
            "credit_history_years", "years",
            "defaults_on_file", "count",
            "delinquencies_last_2yrs", "count",
            "derogatory_marks", "count",
            "age", "count",
            "years_employed", "years",
            "loan_amount", "money",
            "interest_rate", "percent",
            "loan_to_income_ratio", "ratio",
            "occupation_status", "category",
            "loan_intent", "category");

    // ---------------------------------------------------------------- file paths
    /** Project root: -Dcreditflow.home, else the nearest folder (upwards) containing data/. */
    public static Path projectRoot() {
        String home = System.getProperty("creditflow.home");
        if (home != null && !home.isBlank()) {
            return Paths.get(home).toAbsolutePath();
        }
        Path dir = Paths.get("").toAbsolutePath();
        Path found = findDataUpwards(dir);
        if (found == null) {
            // Started by double-click or from another folder: look next to the jar / classes.
            try {
                Path code = Paths.get(Config.class.getProtectionDomain().getCodeSource().getLocation().toURI());
                found = findDataUpwards(code.toAbsolutePath());
            } catch (Exception ignored) {
                // fall through
            }
        }
        return found != null ? found : dir;
    }

    private static Path findDataUpwards(Path start) {
        for (Path p = start; p != null; p = p.getParent()) {
            if (Files.isRegularFile(p.resolve("data").resolve("Credit_Card_Only_2025.csv"))) {
                return p;
            }
        }
        return null;
    }

    public static Path dataPath() {
        return projectRoot().resolve("data").resolve("Credit_Card_Only_2025.csv");
    }

    public static Path modelPath() {
        return projectRoot().resolve("models").resolve("creditflow_model.txt.gz");
    }

    // ------------------------------------------------------------------- helpers
    private static List<String> concat(List<String> a, List<String> b) {
        String[] all = new String[a.size() + b.size()];
        for (int i = 0; i < a.size(); i++) {
            all[i] = a.get(i);
        }
        for (int i = 0; i < b.size(); i++) {
            all[a.size() + i] = b.get(i);
        }
        return Collections.unmodifiableList(Arrays.asList(all));
    }

    @SuppressWarnings("unchecked")
    private static <V> Map<String, V> orderedMap(Object... kv) {
        Map<String, V> map = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put((String) kv[i], (V) kv[i + 1]);
        }
        return Collections.unmodifiableMap(map);
    }
}
