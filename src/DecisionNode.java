import java.io.Serializable;
import java.util.Map;

public abstract class DecisionNode implements Serializable {
    private static final long serialVersionUID = 1L;
    public abstract boolean isLeaf();
    public abstract int evaluate(Map<String, ?> form);
}
