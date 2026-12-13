package creditflow.model;

import java.util.Map;

/** Abstract node of a decision tree. */
public abstract class DecisionNode {

    public static final int APPROVED = 1;
    public static final int DENIED = 0;

    public abstract boolean isLeaf();

    /** Walks the tree for one applicant given by attribute name (SR-FR-0 Step 25). */
    public abstract int evaluate(Map<String, Double> form);

    /** Walks the tree for one row of a feature matrix (fast path). */
    public abstract int evaluateRow(double[] row);

    public abstract int depth();

    public abstract int count();

    /** Pre-order serialisation: "L0"/"L1" for leaves, "N&lt;feature&gt;:&lt;threshold&gt;" for decisions. */
    abstract void write(StringBuilder out);

    public String serialize() {
        StringBuilder sb = new StringBuilder();
        write(sb);
        return sb.toString().trim();
    }

    public static DecisionNode deserialize(String text, java.util.List<String> features) {
        String[] tokens = text.trim().split(" ");
        int[] pos = {0};
        return read(tokens, pos, features);
    }

    private static DecisionNode read(String[] tokens, int[] pos, java.util.List<String> features) {
        String t = tokens[pos[0]++];
        if (t.charAt(0) == 'L') {
            return new LeafNode(t.charAt(1) - '0');
        }
        int colon = t.indexOf(':');
        int index = Integer.parseInt(t.substring(1, colon));
        double threshold = Double.parseDouble(t.substring(colon + 1));
        DecisionNode left = read(tokens, pos, features);
        DecisionNode right = read(tokens, pos, features);
        return new InternalNode(features.get(index), threshold, left, right, index);
    }
}
