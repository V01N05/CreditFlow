package creditflow;

import creditflow.data.ReferenceData;
import creditflow.logic.UserData;
import creditflow.model.ModelTrainer;
import creditflow.model.RandomForest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Shared fixtures: real applicant forms and a forest trained once per test run. */
public final class TestSupport {

    private TestSupport() {
    }

    private static RandomForest forest;
    private static Path modelPath;
    private static ReferenceData reference;

    /** CUST100000 from the dataset (approved). */
    public static Map<String, Object> cust100000() {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("age", 40);
        f.put("occupation_status", "Employed");
        f.put("years_employed", 17.2);
        f.put("annual_income", 25579);
        f.put("credit_score", 692);
        f.put("credit_history_years", 5.3);
        f.put("savings_assets", 895);
        f.put("current_debt", 10820);
        f.put("defaults_on_file", 0);
        f.put("delinquencies_last_2yrs", 0);
        f.put("derogatory_marks", 0);
        f.put("loan_intent", "Business");
        f.put("loan_amount", 600);
        f.put("interest_rate", 17.02);
        return f;
    }

    /** CUST100005 from the dataset (denied). */
    public static Map<String, Object> cust100005() {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("age", 32);
        f.put("occupation_status", "Employed");
        f.put("years_employed", 13.4);
        f.put("annual_income", 32015);
        f.put("credit_score", 570);
        f.put("credit_history_years", 7.3);
        f.put("savings_assets", 253);
        f.put("current_debt", 1120);
        f.put("defaults_on_file", 0);
        f.put("delinquencies_last_2yrs", 0);
        f.put("derogatory_marks", 2);
        f.put("loan_intent", "Personal");
        f.put("loan_amount", 37000);
        f.put("interest_rate", 22.92);
        return f;
    }

    public static Map<String, Object> with(Map<String, Object> base, String key, Object value) {
        Map<String, Object> copy = new LinkedHashMap<>(base);
        copy.put(key, value);
        return copy;
    }

    /** Validated feature map for a form. */
    public static Map<String, Double> features(Map<String, Object> form) {
        UserData user = new UserData(form);
        if (!user.validateForm()) {
            throw new IllegalStateException("fixture invalid: " + user.getErrors());
        }
        return user.toFeatureMap(null);
    }

    /** Map literal helper: doubles("a", 1, "b", 2). */
    public static Map<String, Double> doubles(Object... kv) {
        Map<String, Double> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], ((Number) kv[i + 1]).doubleValue());
        }
        return m;
    }

    public static Map<String, Object> row(Object... kv) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    /** Full SR-FR-0 pipeline (100 trees, seed 42) into a temporary file, run once. */
    public static synchronized RandomForest trainedForest() {
        if (forest == null) {
            try {
                modelPath = Files.createTempDirectory("creditflow-test").resolve("model.txt.gz");
                forest = ModelTrainer.trainModel(Config.dataPath(), modelPath, Config.N_TREES, true,
                        null, m -> { });
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return forest;
    }

    public static synchronized Path trainedModelPath() {
        trainedForest();
        return modelPath;
    }

    public static synchronized ReferenceData reference() {
        if (reference == null) {
            reference = ReferenceData.fromCsv(Config.dataPath());
        }
        return reference;
    }

    public static List<Map<String, Object>> rows(Map<String, Object>... rows) {
        return List.of(rows);
    }
}
