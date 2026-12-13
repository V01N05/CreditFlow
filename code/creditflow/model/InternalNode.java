package creditflow.model;

import creditflow.Config;
import creditflow.data.DataTable;

import java.util.List;
import java.util.Map;

/** Decision node: records with attribute &lt;= threshold go left, others go right. */
public class InternalNode extends DecisionNode {

    private final String attribute;
    private final double threshold;
    private final int featureIndex;
    private DecisionNode left;
    private DecisionNode right;

    public InternalNode(String attribute, double threshold, DecisionNode left, DecisionNode right,
                        int featureIndex) {
        this.attribute = attribute;
        this.threshold = threshold;
        this.left = left;
        this.right = right;
        this.featureIndex = featureIndex;
    }

    public InternalNode(String attribute, double threshold, DecisionNode left, DecisionNode right) {
        this(attribute, threshold, left, right, Config.FEATURES.indexOf(attribute));
    }

    public String getAttribute() {
        return attribute;
    }

    public double getThreshold() {
        return threshold;
    }

    public DecisionNode getLeft() {
        return left;
    }

    public DecisionNode getRight() {
        return right;
    }

    void setChildren(DecisionNode left, DecisionNode right) {
        this.left = left;
        this.right = right;
    }

    /** SR-FR-0 Step 13: table1 = attribute &lt;= threshold, table2 = attribute &gt; threshold. */
    public static List<DataTable> split(DataTable table, String attribute, double threshold) {
        DataTable table1 = table.filterRows(r -> DataTable.asDouble(r.get(attribute)) <= threshold);
        DataTable table2 = table.filterRows(r -> DataTable.asDouble(r.get(attribute)) > threshold);
        return List.of(table1, table2);
    }

    @Override
    public boolean isLeaf() {
        return false;
    }

    @Override
    public int evaluate(Map<String, Double> form) {
        Double value = form.get(attribute);
        if (value == null) {
            throw new IllegalArgumentException("Missing value for " + attribute);
        }
        return (value <= threshold ? left : right).evaluate(form);
    }

    @Override
    public int evaluateRow(double[] row) {
        DecisionNode node = this;
        while (!node.isLeaf()) {
            InternalNode n = (InternalNode) node;
            node = row[n.featureIndex] <= n.threshold ? n.left : n.right;
        }
        return node.evaluateRow(row);
    }

    @Override
    public int depth() {
        return 1 + Math.max(left.depth(), right.depth());
    }

    @Override
    public int count() {
        return 1 + left.count() + right.count();
    }

    @Override
    void write(StringBuilder out) {
        out.append('N').append(featureIndex).append(':').append(threshold).append(' ');
        left.write(out);
        right.write(out);
    }
}
