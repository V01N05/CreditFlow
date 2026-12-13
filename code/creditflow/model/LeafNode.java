package creditflow.model;

import creditflow.Config;
import creditflow.data.DataTable;

import java.util.Map;

/** Terminal node holding a classification: Approved (1) or Denied (0). */
public class LeafNode extends DecisionNode {

    private final int classification;

    public LeafNode(int classification) {
        if (classification != APPROVED && classification != DENIED) {
            throw new IllegalArgumentException("Leaf classification must be 0 or 1");
        }
        this.classification = classification;
    }

    public int getClassification() {
        return classification;
    }

    /** Majority class of a table; an exact tie returns Denied (0) (SR-FR-0 Step 12). */
    public static int majorityClass(DataTable table) {
        return majorityClass(table.labels(Config.TARGET));
    }

    public static int majorityClass(int[] labels) {
        int ones = 0;
        for (int y : labels) {
            ones += y;
        }
        int zeros = labels.length - ones;
        return ones > zeros ? APPROVED : DENIED;
    }

    @Override
    public boolean isLeaf() {
        return true;
    }

    @Override
    public int evaluate(Map<String, Double> form) {
        return classification;
    }

    @Override
    public int evaluateRow(double[] row) {
        return classification;
    }

    @Override
    public int depth() {
        return 0;
    }

    @Override
    public int count() {
        return 1;
    }

    @Override
    void write(StringBuilder out) {
        out.append('L').append(classification).append(' ');
    }
}
