package creditflow.data;

import creditflow.Config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

/**
 * An in-memory table of records (one map per row). Implements SR-FR-0 Phase 1:
 * filtering, validation, stratified 80/20 split and approved-case median imputation.
 *
 * Cell values are {@link Double}, {@link String} or {@code null} (missing).
 */
public class DataTable {

    private final List<Map<String, Object>> rows;
    private final List<String> columns;

    public DataTable(List<Map<String, Object>> rows, List<String> columns) {
        this.rows = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            this.rows.add(new LinkedHashMap<>(r));
        }
        this.columns = new ArrayList<>(columns);
    }

    public DataTable(List<Map<String, Object>> rows) {
        this(rows, rows.isEmpty() ? List.of() : new ArrayList<>(rows.get(0).keySet()));
    }

    // ------------------------------------------------------------------ access
    public List<Map<String, Object>> getRows() {
        return rows;
    }

    public Map<String, Object> getRow(int index) {
        return rows.get(index);
    }

    public List<String> getColumns() {
        return Collections.unmodifiableList(columns);
    }

    public int size() {
        return rows.size();
    }

    public List<Object> column(String name) {
        List<Object> out = new ArrayList<>(rows.size());
        for (Map<String, Object> r : rows) {
            out.add(r.get(name));
        }
        return out;
    }

    /** Class labels (loan_status) as ints. */
    public int[] labels(String target) {
        int[] y = new int[rows.size()];
        for (int i = 0; i < y.length; i++) {
            y[i] = (int) Math.round(asDouble(rows.get(i).get(target)));
        }
        return y;
    }

    /** Row-major feature matrix; missing values become NaN. */
    public double[][] toMatrix(List<String> features) {
        double[][] x = new double[rows.size()][features.size()];
        for (int i = 0; i < rows.size(); i++) {
            Map<String, Object> r = rows.get(i);
            for (int j = 0; j < features.size(); j++) {
                Object v = r.get(features.get(j));
                x[i][j] = isMissing(v) || !(v instanceof Number) ? Double.NaN : ((Number) v).doubleValue();
            }
        }
        return x;
    }

    // -------------------------------------------------------------- transforms
    public DataTable filterRows(Predicate<Map<String, Object>> predicate) {
        List<Map<String, Object>> kept = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            if (predicate.test(r)) {
                kept.add(r);
            }
        }
        return new DataTable(kept, columns);
    }

    /** SR-FR-0 Step 2: keep only rows where product_type == "Credit Card". */
    public DataTable filterProductType() {
        if (!columns.contains(Config.PRODUCT_COLUMN)) {
            return this;
        }
        return filterRows(r -> Config.PRODUCT_VALUE.equals(r.get(Config.PRODUCT_COLUMN)));
    }

    /** SR-FR-0 Step 3: drop every column not listed. */
    public DataTable selectColumns(List<String> keep) {
        List<String> missing = new ArrayList<>();
        for (String c : keep) {
            if (!columns.contains(c)) {
                missing.add(c);
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("Dataset is missing required columns: " + missing);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (String c : keep) {
                row.put(c, r.get(c));
            }
            out.add(row);
        }
        return new DataTable(out, keep);
    }

    /**
     * SR-FR-0 Step 4: drop rows whose target is missing or not 0/1, encode
     * categorical attributes and mark non-numeric feature values as missing.
     */
    public DataTable validate(List<String> features, String target) {
        List<Map<String, Object>> kept = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            Object label = r.get(target);
            if (!(label instanceof Number)) {
                continue;
            }
            double l = ((Number) label).doubleValue();
            if (l != 0.0 && l != 1.0) {
                continue;
            }
            Map<String, Object> clean = new LinkedHashMap<>(r);
            clean.put(target, l);
            for (String f : features) {
                Object v = clean.get(f);
                if (Config.CATEGORICAL_FEATURES.containsKey(f)) {
                    clean.put(f, encodeCategory(f, v));
                } else if (!isMissing(v) && !(v instanceof Number)) {
                    clean.put(f, null);
                }
            }
            kept.add(clean);
        }
        return new DataTable(kept, columns);
    }

    /** SR-FR-0 Step 5: stratified random split that preserves class proportions. */
    public DataTable[] stratifiedSplit(double testRatio, long seed, String target) {
        Random rng = new Random(seed);
        int[] y = labels(target);
        Set<Integer> testIdx = new HashSet<>();
        for (int cls = 0; cls <= 1; cls++) {
            List<Integer> idx = new ArrayList<>();
            for (int i = 0; i < y.length; i++) {
                if (y[i] == cls) {
                    idx.add(i);
                }
            }
            Collections.shuffle(idx, rng);
            int nTest = (int) Math.round(idx.size() * testRatio);
            testIdx.addAll(idx.subList(0, nTest));
        }
        List<Map<String, Object>> train = new ArrayList<>();
        List<Map<String, Object>> test = new ArrayList<>();
        for (int i = 0; i < rows.size(); i++) {
            (testIdx.contains(i) ? test : train).add(rows.get(i));
        }
        return new DataTable[]{new DataTable(train, columns), new DataTable(test, columns)};
    }

    public DataTable[] stratifiedSplit() {
        return stratifiedSplit(Config.TEST_RATIO, Config.RANDOM_SEED, Config.TARGET);
    }

    // -------------------------------------------------------------- imputation

    /** Result of {@link #imputeMissingValues}: imputed copies plus stored medians. */
    public static final class Imputed {
        public final DataTable training;
        public final DataTable testing;
        public final Map<String, Double> medians;

        Imputed(DataTable training, DataTable testing, Map<String, Double> medians) {
            this.training = training;
            this.testing = testing;
            this.medians = medians;
        }
    }

    /**
     * SR-FR-0 Step 6: replace missing values with the median of that feature
     * computed from <b>approved</b> training records only (categorical attributes
     * use the most frequent approved category). Applied to both partitions.
     *
     * @throws ImputationErrorException if a feature has no approved values
     */
    public static Imputed imputeMissingValues(DataTable trainingTable, DataTable testingTable,
                                              List<String> features, String target) {
        List<Map<String, Object>> approved = new ArrayList<>();
        for (Map<String, Object> r : trainingTable.rows) {
            Object l = r.get(target);
            if (l instanceof Number && ((Number) l).doubleValue() == 1.0) {
                approved.add(r);
            }
        }
        Map<String, Double> medians = new LinkedHashMap<>();
        for (String attribute : features) {
            List<Double> values = new ArrayList<>();
            for (Map<String, Object> r : approved) {
                Object v = r.get(attribute);
                if (!isMissing(v) && v instanceof Number) {
                    values.add(((Number) v).doubleValue());
                }
            }
            if (values.isEmpty()) {
                throw new ImputationErrorException("IMPUTATION_ERROR: feature '" + attribute
                        + "' has no valid values among approved training records.");
            }
            medians.put(attribute, Config.CATEGORICAL_FEATURES.containsKey(attribute)
                    ? mode(values) : median(values));
        }
        return new Imputed(fill(trainingTable, features, medians),
                fill(testingTable, features, medians), medians);
    }

    /** Imputes every configured feature that is present in the training table. */
    public static Imputed imputeMissingValues(DataTable trainingTable, DataTable testingTable) {
        List<String> features = new ArrayList<>();
        for (String f : Config.FEATURES) {
            if (trainingTable.columns.contains(f)) {
                features.add(f);
            }
        }
        return imputeMissingValues(trainingTable, testingTable, features, Config.TARGET);
    }

    private static DataTable fill(DataTable table, List<String> features, Map<String, Double> medians) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : table.rows) {
            Map<String, Object> row = new LinkedHashMap<>(r);
            for (String attribute : features) {
                if (isMissing(row.get(attribute))) {
                    row.put(attribute, medians.get(attribute));
                }
            }
            out.add(row);
        }
        return new DataTable(out, table.columns);
    }

    // ----------------------------------------------------------------- helpers
    public static boolean isMissing(Object value) {
        return value == null || (value instanceof Double && ((Double) value).isNaN());
    }

    public static double asDouble(Object value) {
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        if (value == null) {
            return Double.NaN;
        }
        return Double.parseDouble(value.toString().trim());
    }

    /**
     * Ordinal-encodes a categorical value with the fixed category list. Already
     * encoded numbers pass through; unknown labels become missing (null).
     */
    public static Double encodeCategory(String feature, Object value) {
        if (isMissing(value)) {
            return null;
        }
        List<String> categories = Config.CATEGORICAL_FEATURES.get(feature);
        if (value instanceof Number) {
            double code = ((Number) value).doubleValue();
            return code >= 0 && code < categories.size() && code == Math.floor(code) ? code : null;
        }
        String text = value.toString().trim();
        for (int i = 0; i < categories.size(); i++) {
            if (categories.get(i).equalsIgnoreCase(text)) {
                return (double) i;
            }
        }
        return null;
    }

    static double median(List<Double> values) {
        double[] v = values.stream().mapToDouble(Double::doubleValue).toArray();
        Arrays.sort(v);
        int n = v.length;
        return n % 2 == 1 ? v[n / 2] : (v[n / 2 - 1] + v[n / 2]) / 2.0;
    }

    static double mode(List<Double> values) {
        Map<Double, Integer> counts = new HashMap<>();
        for (double v : values) {
            counts.merge(v, 1, Integer::sum);
        }
        double best = values.get(0);
        int bestCount = -1;
        for (Map.Entry<Double, Integer> e : counts.entrySet()) {
            if (e.getValue() > bestCount || (e.getValue() == bestCount && e.getKey() < best)) {
                best = e.getKey();
                bestCount = e.getValue();
            }
        }
        return best;
    }
}
