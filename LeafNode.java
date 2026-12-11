import java.util.Map;

public class LeafNode extends DecisionNode {
    private static final long serialVersionUID = 1L;
    private final int classification;

    public LeafNode(int classification) {
        this.classification = classification;
    }

    public static int majorityClass(DataTable table) {
        int approved = 0;
        for (Map<String, Object> row : table.getRows()) {
            approved += (int) DataTable.number(row, "loan_status");
        }
        return approved * 2 > table.size() ? 1 : 0;
    }

    @Override
    public boolean isLeaf() {
        return true;
    }

    @Override
    public int evaluate(Map<String, ?> form) {
        return classification;
    }
}
