import java.io.Serializable;
import java.util.*;

public class DataTable implements Serializable {
    private static final long serialVersionUID = 1L;
    private final List<Map<String, Object>> rows;
    private final List<String> columns;
    private Map<String, String> approved_modes = new LinkedHashMap<>();
    private Map<String, Double> approved_medians = new LinkedHashMap<>();

    public DataTable(List<Map<String, Object>> rows, List<String> columns) {
        this.rows = new ArrayList<>(rows);
        this.columns = new ArrayList<>(columns);
    }

    public List<Map<String, Object>> getRows() {
        return Collections.unmodifiableList(rows);
    }

    public List<String> getColumns() {
        return Collections.unmodifiableList(columns);
    }

    public Map<String, Object> getRow(int index) {
        return rows.get(index);
    }

    public int size() {
        return rows.size();
    }

    public static double number(Map<String, ?> row, String attribute) {
        Object value = row.get(attribute);
        if (!(value instanceof Number number) || !Double.isFinite(number.doubleValue())) {
            throw new IllegalArgumentException("Invalid numeric value: " + attribute);
        }
        return number.doubleValue();
    }

    public DataTable filterCreditCardRecords(String product_type) {
        return new DataTable(rows.stream().filter(row -> product_type.equals(row.get("product_type")))
                .filter(row -> row.get("loan_status") instanceof Number n &&
                        (n.doubleValue() == 0 || n.doubleValue() == 1)).toList(), columns);
    }

    public DataTable getApprovedCases() {
        return new DataTable(rows.stream().filter(row -> number(row, "loan_status") == 1).toList(), columns);
    }

    /** Stratified holdout; no sampling with replacement occurs here. */
    public List<DataTable> stratifiedSplit(Random random) {
        List<Map<String, Object>> training = new ArrayList<>();
        List<Map<String, Object>> testing = new ArrayList<>();
        for (int label = 0; label <= 1; label++) {
            List<Map<String, Object>> group = new ArrayList<>();
            for (Map<String, Object> row : rows) {
                if (number(row, "loan_status") == label) {
                    group.add(new LinkedHashMap<>(row));
                }
            }
            Collections.shuffle(group, random);
            int count = (int) Math.round(group.size() * 0.8);
            training.addAll(group.subList(0, count));
            testing.addAll(group.subList(count, group.size()));
        }
        Collections.shuffle(training, random);
        Collections.shuffle(testing, random);
        return List.of(new DataTable(training, columns), new DataTable(testing, columns));
    }

    public Map<String, Double> getApprovedMedians() {
        return Collections.unmodifiableMap(approved_medians);
    }

    public DataTable imputeMissingValues(DataTable training_table, DataTable testing_table) {
        Map<String, Double> medians = new LinkedHashMap<>();
        Map<String, String> modes = new LinkedHashMap<>();
        for (String attribute : training_table.predictiveColumns()) {
            if (UserData.isCategorical(attribute)) {
                Map<String, Long> counts = new TreeMap<>();
                for (Map<String, Object> row : training_table.rows) {
                    if (number(row, "loan_status") == 1 && UserData.isValidCategory(attribute, row.get(attribute))) {
                        counts.merge((String) row.get(attribute), 1L, Long::sum);
                    }
                }
                String mode = counts.entrySet().stream()
                        .max(Comparator.<Map.Entry<String, Long>>comparingLong(Map.Entry::getValue)
                                .thenComparing(Map.Entry::getKey, Comparator.reverseOrder()))
                        .orElseThrow(() -> new ImputationErrorException(attribute)).getKey();
                modes.put(attribute, mode);
                continue;
            }
            double[] values = training_table.rows.stream()
                    .filter(row -> number(row, "loan_status") == 1)
                    .map(row -> row.get(attribute))
                    .filter(value -> value instanceof Number n && Double.isFinite(n.doubleValue()))
                    .mapToDouble(value -> ((Number) value).doubleValue()).sorted().toArray();
            if (values.length == 0) {
                throw new ImputationErrorException(attribute);
            }
            int mid = values.length / 2;
            medians.put(attribute, values.length % 2 == 0 ? (values[mid - 1] + values[mid]) / 2 : values[mid]);
        }
        for (DataTable table : List.of(training_table, testing_table)) {
            for (Map<String, Object> row : table.rows) {
                for (String attribute : modes.keySet()) {
                    if (!UserData.isValidCategory(attribute, row.get(attribute))) {
                        row.put(attribute, modes.get(attribute));
                    }
                }
                for (String attribute : medians.keySet()) {
                    if (!(row.get(attribute) instanceof Number n) || !Double.isFinite(n.doubleValue())) {
                        row.put(attribute, medians.get(attribute));
                    }
                }
            }
            table.approved_medians = new LinkedHashMap<>(medians);
            table.approved_modes = new LinkedHashMap<>(modes);
        }
        return training_table;
    }

    public Map<String, String> getApprovedModes() {
        return Collections.unmodifiableMap(approved_modes);
    }

    public List<String> predictiveColumns() {
        return columns.stream().filter(UserData::isPredictiveField).toList();
    }

    /** Invoked only by the forest's training phase, after preprocessing. */
    public DataTable bootstrap(Random random) {
        List<Map<String, Object>> sample = new ArrayList<>(size());
        for (int i = 0; i < size(); i++) {
            sample.add(rows.get(random.nextInt(size())));
        }
        return new DataTable(sample, columns);
    }
}
