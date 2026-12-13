import java.io.Serializable;
import java.util.*;

public class DecisionTree implements Serializable {
    private static final long serialVersionUID = 1L;
    private DecisionNode root;
    private final int max_depth;
    private final Random random;
    private final boolean all_features;

    public DecisionTree(Random random, int max_depth, boolean all_features) {
        this.random = random;
        this.max_depth = max_depth;
        this.all_features = all_features;
    }

    public DecisionNode generateTree(DataTable bootstrapped_data_table, int depth) {
        root = createTree(bootstrapped_data_table, depth);
        return root;
    }

    private DecisionNode createTree(DataTable table, int depth) {
        if (depth >= max_depth) {
            return new LeafNode(LeafNode.majorityClass(table));
        }
        Map.Entry<String, Double> decision = decisionMaker(table, "loan_status");
        if (decision.getKey() == null) {
            return new LeafNode(LeafNode.majorityClass(table));
        }
        List<DataTable> children = InternalNode.split(table, decision.getKey(), decision.getValue());
        return new InternalNode(decision.getKey(), decision.getValue(),
                createTree(children.get(0), depth + 1), createTree(children.get(1), depth + 1));
    }

    private static double gini(int positives, int total) {
        if (total == 0) {
            return 0;
        }
        double p = (double) positives / total;
        return 2 * p * (1 - p);
    }

    public double calculateGiniImpurity(DataTable table) {
        int positives = 0;
        for (Map<String, Object> row : table.getRows()) {
            positives += (int) DataTable.number(row, "loan_status");
        }
        return gini(positives, table.size());
    }

    /** Sort once per candidate, then scan every distinct midpoint using running class counts. */
    public Map.Entry<String, Double> decisionMaker(DataTable table, String target_attribute) {
        double best_gini = calculateGiniImpurity(table);
        String best_attribute = null;
        Double best_threshold = null;
        int total = table.size();
        if (total < 4 || best_gini == 0) {
            return new AbstractMap.SimpleImmutableEntry<>(null, null);
        }
        List<String> attributes = new ArrayList<>(table.predictiveColumns());
        if (attributes.isEmpty()) {
            return new AbstractMap.SimpleImmutableEntry<>(null, null);
        }
        if (!all_features) {
            Collections.shuffle(attributes, random);
            attributes = new ArrayList<>(attributes.subList(0, Math.max(1, (int) Math.sqrt(attributes.size()))));
        }
        attributes.sort(Comparator.comparingInt(table.getColumns()::indexOf));
        int positives = 0;
        for (Map<String, Object> row : table.getRows()) {
            positives += (int) DataTable.number(row, target_attribute);
        }
        for (String attribute : attributes) {
            if (UserData.isCategorical(attribute)) {
                List<String> categories = UserData.categories(attribute);
                int[] counts = new int[categories.size()];
                int[] approved = new int[categories.size()];
                for (Map<String, Object> row : table.getRows()) {
                    int index = categories.indexOf(row.get(attribute));
                    if (index < 0) {
                        throw new IllegalArgumentException("Unknown category: " + attribute);
                    }
                    counts[index]++;
                    approved[index] += (int) DataTable.number(row, target_attribute);
                }
                // Fix the first category on the left to avoid complementary duplicates.
                for (int mask = 1; mask < (1 << categories.size()) - 1; mask += 2) {
                    int left_size = 0;
                    int left_positives = 0;
                    for (int i = 0; i < categories.size(); i++) {
                        if ((mask & (1 << i)) != 0) {
                            left_size += counts[i];
                            left_positives += approved[i];
                        }
                    }
                    int right_size = total - left_size;
                    if (left_size < 2 || right_size < 2) {
                        continue;
                    }
                    double weighted = (left_size * gini(left_positives, left_size)
                            + right_size * gini(positives - left_positives, right_size)) / total;
                    if (weighted < best_gini - 1e-12) {
                        best_gini = weighted;
                        best_attribute = attribute;
                        best_threshold = (double) mask;
                    }
                }
                continue;
            }
            double[] approved_values = new double[positives];
            double[] denied_values = new double[total - positives];
            int approved_index = 0;
            int denied_index = 0;
            for (Map<String, Object> row : table.getRows()) {
                double value = DataTable.number(row, attribute);
                if (DataTable.number(row, target_attribute) == 1) {
                    approved_values[approved_index++] = value;
                } else {
                    denied_values[denied_index++] = value;
                }
            }
            Arrays.sort(approved_values);
            Arrays.sort(denied_values);
            int left_positives = 0;
            int left_negatives = 0;
            while (left_positives + left_negatives < total) {
                double next_approved = left_positives < approved_values.length
                        ? approved_values[left_positives] : Double.POSITIVE_INFINITY;
                double next_denied = left_negatives < denied_values.length
                        ? denied_values[left_negatives] : Double.POSITIVE_INFINITY;
                double a = Math.min(next_approved, next_denied);
                while (left_positives < approved_values.length && approved_values[left_positives] == a) {
                    left_positives++;
                }
                while (left_negatives < denied_values.length && denied_values[left_negatives] == a) {
                    left_negatives++;
                }
                int left_size = left_positives + left_negatives;
                int right_size = total - left_size;
                if (left_size < 2 || right_size < 2) {
                    continue;
                }
                double b = Math.min(
                        left_positives < approved_values.length ? approved_values[left_positives] : Double.POSITIVE_INFINITY,
                        left_negatives < denied_values.length ? denied_values[left_negatives] : Double.POSITIVE_INFINITY);
                double weighted = (left_size * gini(left_positives, left_size)
                        + right_size * gini(positives - left_positives, right_size)) / total;
                if (weighted < best_gini - 1e-12) {
                    best_gini = weighted;
                    best_attribute = attribute;
                    best_threshold = a + (b - a) / 2;
                }
            }
        }
        return new AbstractMap.SimpleImmutableEntry<>(best_attribute, best_threshold);
    }

    public int getClassification(Map<String, ?> form) {
        return root.evaluate(form);
    }

    public void countFeatures(Map<String, Integer> counts) {
        if (root instanceof InternalNode node) {
            node.countFeatures(counts);
        }
    }
}
