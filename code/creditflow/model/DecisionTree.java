package creditflow.model;

import creditflow.Config;
import creditflow.data.DataTable;

import java.util.AbstractMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * One CART-style decision tree trained with Gini impurity and a fresh random
 * subset of features at every node (SR-FR-0 Phases 3-4).
 */
public class DecisionTree {

    private static final double EPS = 1e-12;

    private final Random rng;
    private final List<String> features;
    private final int maxDepth;
    private final int minRecordsToSplit;
    private final int minRecordsPerChild;
    private final int featuresPerNode;

    private double[][] x;   // row-major training matrix
    private int[] y;        // labels
    private DecisionNode root;

    public DecisionTree(Random rng, List<String> features, int maxDepth, int minRecordsToSplit,
                        int minRecordsPerChild, int featuresPerNode) {
        this.rng = rng;
        this.features = features;
        this.maxDepth = maxDepth;
        this.minRecordsToSplit = minRecordsToSplit;
        this.minRecordsPerChild = minRecordsPerChild;
        this.featuresPerNode = Math.min(featuresPerNode, features.size());
    }

    public DecisionTree(Random rng, List<String> features, int featuresPerNode) {
        this(rng, features, Config.MAX_DEPTH, Config.MIN_RECORDS_TO_SPLIT,
                Config.MIN_RECORDS_PER_CHILD, featuresPerNode);
    }

    public DecisionTree(Random rng) {
        this(rng, Config.FEATURES, Config.FEATURES_PER_NODE);
    }

    public DecisionNode getRoot() {
        return root;
    }

    // ------------------------------------------------------------ Gini impurity

    /** Gini = 1 - (p0^2 + p1^2). */
    public static double gini(double ones, double total) {
        if (total == 0) {
            return 0.0;
        }
        double p1 = ones / total;
        double p0 = 1.0 - p1;
        return 1.0 - (p0 * p0 + p1 * p1);
    }

    public double calculateGiniImpurity(DataTable table) {
        return calculateGiniImpurity(table.labels(Config.TARGET));
    }

    public double calculateGiniImpurity(int[] labels) {
        int ones = 0;
        for (int v : labels) {
            ones += v;
        }
        return gini(ones, labels.length);
    }

    // ------------------------------------------------------------- decisionMaker

    /**
     * Best (attribute, threshold) for splitting the table, or (null, null) when a
     * stopping condition is met. Features absent from the table are treated as 0.
     */
    public Map.Entry<String, Double> decisionMaker(DataTable table, String targetAttribute) {
        double[][] matrix = new double[table.size()][features.size()];
        for (int j = 0; j < features.size(); j++) {
            String f = features.get(j);
            boolean present = table.getColumns().contains(f);
            for (int i = 0; i < table.size(); i++) {
                matrix[i][j] = present ? DataTable.asDouble(table.getRow(i).get(f)) : 0.0;
            }
        }
        this.x = matrix;
        this.y = table.labels(targetAttribute);
        int[] rows = allRows(table.size());
        double[] best = findBestSplit(rows);
        if (best == null) {
            return new AbstractMap.SimpleEntry<>(null, null);
        }
        return new AbstractMap.SimpleEntry<>(features.get((int) best[0]), best[1]);
    }

    /** Returns {featureIndex, threshold} or null. */
    private double[] findBestSplit(int[] rows) {
        int n = rows.length;
        if (n == 0) {
            return null;
        }
        int ones = 0;
        for (int r : rows) {
            ones += y[r];
        }
        if (ones == 0 || ones == n) {
            return null;            // all records share one classification
        }
        if (n < minRecordsToSplit) {
            return null;            // fewer than four records
        }

        double bestGini = gini(ones, n);
        int bestIndex = -1;
        double bestThreshold = Double.NaN;

        int[] candidates = sampleFeatures();
        double[] keys = new double[n];
        int[] sortedLabels = new int[n];
        double[] sortedKeys = new double[n];
        int[] order = new int[n];
        int[] buffer = new int[n];

        for (int index : candidates) {
            for (int i = 0; i < n; i++) {
                keys[i] = x[rows[i]][index];
                order[i] = i;
            }
            mergeSort(order, buffer, keys, 0, n);
            for (int i = 0; i < n; i++) {
                sortedKeys[i] = keys[order[i]];
                sortedLabels[i] = y[rows[order[i]]];
            }

            double featureBest = Double.POSITIVE_INFINITY;
            double featureThreshold = Double.NaN;
            int leftOnes = 0;
            for (int i = 0; i < n - 1; i++) {
                leftOnes += sortedLabels[i];
                if (sortedKeys[i] == sortedKeys[i + 1]) {
                    continue;       // only boundaries between unique values
                }
                int nl = i + 1;
                int nr = n - nl;
                if (nl < minRecordsPerChild || nr < minRecordsPerChild) {
                    continue;
                }
                double weighted = ((double) nl / n) * gini(leftOnes, nl)
                        + ((double) nr / n) * gini(ones - leftOnes, nr);
                if (weighted < featureBest) {   // strict: keeps the lowest threshold
                    featureBest = weighted;
                    featureThreshold = (sortedKeys[i] + sortedKeys[i + 1]) / 2.0;
                }
            }
            if (Double.isNaN(featureThreshold)) {
                continue;
            }
            if (featureBest < bestGini - EPS) {
                bestGini = featureBest;
                bestIndex = index;
                bestThreshold = featureThreshold;
            } else if (Math.abs(featureBest - bestGini) <= EPS && bestIndex >= 0) {
                // Tie: earliest attribute in the predefined order, then lowest threshold.
                if (index < bestIndex || (index == bestIndex && featureThreshold < bestThreshold)) {
                    bestIndex = index;
                    bestThreshold = featureThreshold;
                }
            }
        }
        return bestIndex < 0 ? null : new double[]{bestIndex, bestThreshold};
    }

    /** Step 18: m distinct features chosen at random (partial Fisher-Yates). */
    private int[] sampleFeatures() {
        int total = features.size();
        int[] pool = new int[total];
        for (int i = 0; i < total; i++) {
            pool[i] = i;
        }
        for (int i = 0; i < featuresPerNode; i++) {
            int j = i + rng.nextInt(total - i);
            int tmp = pool[i];
            pool[i] = pool[j];
            pool[j] = tmp;
        }
        int[] out = new int[featuresPerNode];
        System.arraycopy(pool, 0, out, 0, featuresPerNode);
        return out;
    }

    /** Stable merge sort of positions by key value. */
    private static void mergeSort(int[] a, int[] tmp, double[] key, int lo, int hi) {
        if (hi - lo < 24) {
            for (int i = lo + 1; i < hi; i++) {
                int v = a[i];
                int j = i - 1;
                while (j >= lo && key[a[j]] > key[v]) {
                    a[j + 1] = a[j];
                    j--;
                }
                a[j + 1] = v;
            }
            return;
        }
        int mid = (lo + hi) >>> 1;
        mergeSort(a, tmp, key, lo, mid);
        mergeSort(a, tmp, key, mid, hi);
        if (key[a[mid - 1]] <= key[a[mid]]) {
            return;
        }
        System.arraycopy(a, lo, tmp, lo, hi - lo);
        int i = lo;
        int j = mid;
        for (int k = lo; k < hi; k++) {
            if (j >= hi || (i < mid && key[tmp[i]] <= key[tmp[j]])) {
                a[k] = tmp[i++];
            } else {
                a[k] = tmp[j++];
            }
        }
    }

    // ---------------------------------------------------------------- createTree

    /** Builds a tree from a DataTable (recursive createTree from SR-FR-0). */
    public DecisionNode createTree(DataTable table, String targetAttribute, int depth) {
        this.x = table.toMatrix(features);
        this.y = table.labels(targetAttribute);
        root = build(allRows(table.size()), depth);
        return root;
    }

    /** Trains on a row-major matrix. */
    public DecisionTree fit(double[][] matrix, int[] labels) {
        this.x = matrix;
        this.y = labels;
        root = build(allRows(labels.length), 0);
        this.x = null;  // release training data
        this.y = null;
        return this;
    }

    private DecisionNode build(int[] rows, int depth) {
        if (depth >= maxDepth) {
            return new LeafNode(majority(rows));
        }
        double[] split = findBestSplit(rows);
        if (split == null) {
            return new LeafNode(majority(rows));
        }
        int index = (int) split[0];
        double threshold = split[1];
        int nLeft = 0;
        for (int r : rows) {
            if (x[r][index] <= threshold) {
                nLeft++;
            }
        }
        int[] left = new int[nLeft];
        int[] right = new int[rows.length - nLeft];
        int li = 0;
        int ri = 0;
        for (int r : rows) {
            if (x[r][index] <= threshold) {
                left[li++] = r;
            } else {
                right[ri++] = r;
            }
        }
        InternalNode node = new InternalNode(features.get(index), threshold, null, null, index);
        node.setChildren(build(left, depth + 1), build(right, depth + 1));
        return node;
    }

    private int majority(int[] rows) {
        int ones = 0;
        for (int r : rows) {
            ones += y[r];
        }
        return ones > rows.length - ones ? DecisionNode.APPROVED : DecisionNode.DENIED;
    }

    private static int[] allRows(int n) {
        int[] rows = new int[n];
        for (int i = 0; i < n; i++) {
            rows[i] = i;
        }
        return rows;
    }

    // ---------------------------------------------------------------- prediction
    public int predict(Map<String, Double> form) {
        return root.evaluate(form);
    }
}
