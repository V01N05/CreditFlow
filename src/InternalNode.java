import java.util.*;

public class InternalNode extends DecisionNode {
    private static final long serialVersionUID = 1L;
    private final String split_attribute;
    private final double split_threshold;
    private final DecisionNode left_child;
    private final DecisionNode right_child;

    public InternalNode(String attribute, double threshold, DecisionNode left, DecisionNode right) {
        split_attribute = attribute;
        split_threshold = threshold;
        left_child = left;
        right_child = right;
    }

    public static List<DataTable> split(DataTable table, String attribute, double threshold) {
        List<Map<String, Object>> left = new ArrayList<>();
        List<Map<String, Object>> right = new ArrayList<>();
        for (Map<String, Object> row : table.getRows()) {
            (goesLeft(row, attribute, threshold) ? left : right).add(row);
        }
        return List.of(new DataTable(left, table.getColumns()), new DataTable(right, table.getColumns()));
    }

    // Categorical splits store a membership bitmask, not an ordinal threshold.
    private static boolean goesLeft(Map<String, ?> row, String attribute, double threshold) {
        if (UserData.isCategorical(attribute)) {
            int index = UserData.categories(attribute).indexOf(row.get(attribute));
            if (index < 0) {
                throw new IllegalArgumentException("Unknown category: " + attribute);
            }
            return (((int) threshold) & (1 << index)) != 0;
        }
        return DataTable.number(row, attribute) <= threshold;
    }

    public void countFeatures(Map<String, Integer> counts) {
        counts.merge(split_attribute, 1, Integer::sum);
        if (left_child instanceof InternalNode node) {
            node.countFeatures(counts);
        }
        if (right_child instanceof InternalNode node) {
            node.countFeatures(counts);
        }
    }

    @Override
    public boolean isLeaf() {
        return false;
    }

    @Override
    public int evaluate(Map<String, ?> form) {
        return (goesLeft(form, split_attribute, split_threshold) ? left_child : right_child).evaluate(form);
    }
}
