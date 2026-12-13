package creditflow;

import creditflow.data.DataTable;
import creditflow.model.DecisionNode;
import creditflow.model.DecisionTree;
import creditflow.model.InternalNode;
import creditflow.model.LeafNode;
import creditflow.model.RandomForest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static creditflow.TestSupport.doubles;
import static creditflow.TestSupport.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Testing document Section 2: Test Cases 2.4 - 2.7 (nodes, tree and forest). */
class ModelTest {

    @Test
    @DisplayName("2.4 InternalNode: values <= threshold go left, others go right")
    void internalNodeThresholdBoundary() {
        InternalNode node = new InternalNode("credit_score", 650.0, new LeafNode(0), new LeafNode(1));
        assertFalse(node.isLeaf());
        assertEquals(0, node.evaluate(doubles("credit_score", 649)));
        assertEquals(0, node.evaluate(doubles("credit_score", 650)));   // exact boundary -> left
        assertEquals(1, node.evaluate(doubles("credit_score", 651)));

        DataTable table = new DataTable(List.of(
                row("credit_score", 649, "loan_status", 0),
                row("credit_score", 650, "loan_status", 0),
                row("credit_score", 651, "loan_status", 0)));
        List<DataTable> parts = InternalNode.split(table, "credit_score", 650.0);
        assertEquals(List.of(649, 650), parts.get(0).column("credit_score"));
        assertEquals(List.of(651), parts.get(1).column("credit_score"));
    }

    @Test
    @DisplayName("2.5 LeafNode: a 3-3 tie is Denied; a clear majority wins")
    void leafMajorityTieIsDenied() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            rows.add(row("loan_status", i < 3 ? 1 : 0));
        }
        DataTable tied = new DataTable(rows);
        assertEquals(0, LeafNode.majorityClass(tied));
        LeafNode leaf = new LeafNode(LeafNode.majorityClass(tied));
        assertTrue(leaf.isLeaf());
        assertEquals(0, leaf.evaluate(doubles("credit_score", 800)));
        assertEquals(1, LeafNode.majorityClass(new int[]{1, 1, 0}));
        assertEquals(0, LeafNode.majorityClass(new int[]{1, 0, 0}));
    }

    @Test
    @DisplayName("2.5 LeafNode rejects a classification other than 0 or 1")
    void leafRejectsInvalidClassification() {
        assertThrows(IllegalArgumentException.class, () -> new LeafNode(2));
    }

    @Test
    @DisplayName("2.6 Gini impurity and stopping conditions (pure node, fewer than 4 records)")
    void giniAndStoppingConditions() {
        DecisionTree tree = new DecisionTree(new Random(42));
        DataTable pure = table(new int[]{600, 601, 602, 603}, new int[]{1, 1, 1, 1});
        DataTable mixed = table(new int[]{600, 601, 602, 603}, new int[]{0, 1, 0, 1});
        DataTable small = table(new int[]{600, 601, 602}, new int[]{0, 1, 0});

        assertEquals(0.0, tree.calculateGiniImpurity(pure), 1e-4);
        assertNull(tree.decisionMaker(pure, "loan_status").getKey());
        assertNull(tree.decisionMaker(pure, "loan_status").getValue());
        assertEquals(0.50, tree.calculateGiniImpurity(mixed), 1e-4);
        assertNull(tree.decisionMaker(small, "loan_status").getKey());
    }

    @Test
    @DisplayName("2.6 decisionMaker finds the midpoint threshold on separable data")
    void decisionMakerFindsPerfectSplit() {
        DecisionTree tree = new DecisionTree(new Random(0), List.of("credit_score"), 1);
        int[] scores = {600, 610, 620, 640, 660, 680, 700, 720};
        int[] labels = new int[scores.length];
        for (int i = 0; i < scores.length; i++) {
            labels[i] = scores[i] > 650 ? 1 : 0;
        }
        Map.Entry<String, Double> best = tree.decisionMaker(table(scores, labels), "loan_status");
        assertEquals("credit_score", best.getKey());
        assertEquals(650.0, best.getValue(), 1e-9);   // (640 + 660) / 2
    }

    @Test
    @DisplayName("2.6 decisionMaker requires at least two records in each child")
    void decisionMakerRequiresTwoRecordsPerChild() {
        DecisionTree tree = new DecisionTree(new Random(0), List.of("credit_score"), 1);
        DataTable t = table(new int[]{600, 700, 700, 700}, new int[]{0, 1, 0, 1});
        assertNull(tree.decisionMaker(t, "loan_status").getKey());
    }

    @Test
    @DisplayName("2.6 createTree respects the maximum depth")
    void createTreeRespectsMaxDepth() {
        Random rng = new Random(1);
        int n = 300;
        double[][] x = new double[n][Config.FEATURES.size()];
        int[] y = new int[n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < x[i].length; j++) {
                x[i][j] = rng.nextGaussian();
            }
            y[i] = rng.nextInt(2);   // pure noise -> would grow deep without a cap
        }
        DecisionTree tree = new DecisionTree(new Random(1), Config.FEATURES, 3, 4, 2, 4).fit(x, y);
        assertTrue(tree.getRoot().depth() <= 3);
    }

    @Test
    @DisplayName("2.7 Majority voting: 49 and 50 approve votes -> Denied, 51 -> Approved")
    void majorityVotingBoundary() {
        assertEquals(0, RandomForest.countClassifications(votes(49)));
        assertEquals(0, RandomForest.countClassifications(votes(50)));   // tie -> Denied
        assertEquals(1, RandomForest.countClassifications(votes(51)));
    }

    @Test
    @DisplayName("Tree serialisation round-trips exactly")
    void serializationRoundTrip() {
        DecisionNode tree = new InternalNode("credit_score", 650.5,
                new LeafNode(0), new InternalNode("annual_income", 40000.25, new LeafNode(0), new LeafNode(1)));
        DecisionNode copy = DecisionNode.deserialize(tree.serialize(), Config.FEATURES);
        assertEquals(tree.serialize(), copy.serialize());
        assertEquals(3, copy.depth() + 1);
    }

    // ------------------------------------------------------------------ helpers
    private static DataTable table(int[] scores, int[] labels) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (int i = 0; i < scores.length; i++) {
            rows.add(row("credit_score", scores[i], "loan_status", labels[i]));
        }
        return new DataTable(rows);
    }

    private static List<Integer> votes(int approve) {
        List<Integer> v = new ArrayList<>(Collections.nCopies(approve, 1));
        v.addAll(Collections.nCopies(100 - approve, 0));
        Collections.shuffle(v, new Random(3));
        return v;
    }
}
