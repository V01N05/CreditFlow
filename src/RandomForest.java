import java.io.*;
import java.util.*;

public class RandomForest implements Serializable {
    private static final long serialVersionUID = 2L;
    private final List<DecisionTree> trees = new ArrayList<>();
    private final int num_trees = 100;
    private final int random_seed = 42;
    private final boolean all_features;
    private List<String> feature_order;
    private Map<String, Double> medians;
    private Map<String, String> modes;
    private DataTable approved_cases;
    private Map<String, Double> validation_results;
    private int training_size;
    private int testing_size;

    public RandomForest(boolean all_features) {
        this.all_features = all_features;
    }

    public void generateForest(String csv_file_path) throws IOException {
        Random random = new Random(random_seed);
        // PHASE 1: preprocessing (no bootstrap sampling).
        DataTable source = new DataSet().readFile(csv_file_path).filterCreditCardRecords("Credit Card");
        if (!source.getColumns().containsAll(UserData.FINANCIAL_FIELDS) || !source.getColumns().contains("customer_id")) {
            throw new IllegalArgumentException("Missing required dataset columns");
        }
        List<DataTable> partitions = source.stratifiedSplit(random);
        DataTable training = partitions.get(0);
        DataTable testing = partitions.get(1);
        if (training.size() == 0 || testing.size() == 0) {
            throw new IllegalArgumentException("Insufficient records");
        }
        training.imputeMissingValues(training, testing);
        feature_order = new ArrayList<>(training.predictiveColumns());
        medians = new LinkedHashMap<>(training.getApprovedMedians());
        training_size = training.size();
        testing_size = testing.size();
        modes = new LinkedHashMap<>(training.getApprovedModes());
        List<Map<String, Object>> references = new ArrayList<>();
        for (Map<String, Object> row : training.getApprovedCases().getRows()) {
            Map<String, Object> reference = new LinkedHashMap<>();
            for (String key : feature_order) {
                reference.put(key, row.get(key));
            }
            reference.put("customer_id", row.get("customer_id"));
            reference.put("loan_status", 1);
            reference.put("debt_to_income_ratio", DataTable.number(row, "current_debt")
                    / DataTable.number(row, "annual_income"));
            references.add(reference);
        }
        List<String> reference_columns = new ArrayList<>(feature_order);
        reference_columns.addAll(List.of("customer_id", "loan_status", "debt_to_income_ratio"));
        approved_cases = new DataTable(references, reference_columns);
        // PHASE 2: post-preprocessing model construction.
        trainForest(training, random);
        // PHASE 3: validation, after all trees have been trained.
        validation_results = validateModel(testing);
        printAccuracyResults();
    }

    private void trainForest(DataTable training, Random random) {
        trees.clear();
        for (int i = 0; i < num_trees; i++) {
            DataTable sample = training.bootstrap(random);
            DecisionTree tree = new DecisionTree(random, 20, all_features);
            tree.generateTree(sample, 0);
            trees.add(tree);
            if ((i + 1) % 10 == 0) {
                System.out.println("Trained " + (i + 1) + "/" + num_trees + " trees");
            }
        }
    }

    public int getPrediction(Map<String, ?> form) {
        if (trees.size() != num_trees) {
            throw new IllegalStateException("Forest not trained");
        }
        List<Integer> votes = new ArrayList<>(num_trees);
        for (DecisionTree tree : trees) {
            votes.add(tree.getClassification(form));
        }
        return countClassifications(votes);
    }

    public int countClassifications(List<Integer> votes) {
        if (votes.size() != num_trees || votes.stream().anyMatch(v -> v != 0 && v != 1)) {
            throw new IllegalArgumentException("Expected 100 binary votes");
        }
        return votes.stream().mapToInt(Integer::intValue).sum() > 50 ? 1 : 0;
    }

    public Map<String, Double> validateModel(DataTable testing_table) {
        if (trees.size() != num_trees) {
            throw new IllegalStateException("Forest not trained");
        }

        if (testing_table.size() == 0) {
            throw new IllegalArgumentException("Testing table is empty");
        }

        int tp = 0;
        int tn = 0;
        int fp = 0;
        int fn = 0;

        for (Map<String, Object> row : testing_table.getRows()) {
            int actual = (int) DataTable.number(row, "loan_status");
            int predicted = getPrediction(row);
            if (actual == 1 && predicted == 1) {
                tp++;
            } else if (actual == 0 && predicted == 0) {
                tn++;
            } else if (predicted == 1) {
                fp++;
            } else {
                fn++;
            }
        }
        Map<String, Double> result = new LinkedHashMap<>();
        result.put("TP", (double) tp);
        result.put("TN", (double) tn);
        result.put("FP", (double) fp);
        result.put("FN", (double) fn);
        result.put("Accuracy", (double) (tp + tn) / testing_table.size());
        result.put("Precision", divide(tp, tp + fp));
        result.put("Recall", divide(tp, tp + fn));
        result.put("F1", divide(2 * tp, 2 * tp + fp + fn));
        return result;
    }

    private void printAccuracyResults() {
        int tp = validation_results.get("TP").intValue();
        int tn = validation_results.get("TN").intValue();
        int fp = validation_results.get("FP").intValue();
        int fn = validation_results.get("FN").intValue();
        double accuracy = validation_results.get("Accuracy");

        System.out.println("\nMODEL VALIDATION RESULTS");
        System.out.println("------------------------");
        System.out.println("Total records: " + (tp + tn + fp + fn));
        System.out.println("Correct predictions: " + (tp + tn));
        System.out.println("Incorrect predictions: " + (fp + fn));
        System.out.println("True positives: " + tp);
        System.out.println("True negatives: " + tn);
        System.out.println("False positives: " + fp);
        System.out.println("False negatives: " + fn);
        System.out.printf("Accuracy: %.2f%%\n", accuracy * 100);
        System.out.printf("Precision: %.2f%%\n", validation_results.get("Precision") * 100);
        System.out.printf("Recall: %.2f%%\n", validation_results.get("Recall") * 100);
        System.out.printf("F1-score: %.2f%%\n", validation_results.get("F1") * 100);
        System.out.println("Accuracy requirement: " + (accuracy >= 0.90 ? "PASSED" : "FAILED"));
    }

    private static double divide(int numerator, int denominator) {
        return denominator == 0 ? 0 : (double) numerator / denominator;
    }

    public DataTable getApprovedCases() {
        return approved_cases;
    }

    public Map<String, Integer> getFeatureCounts() {
        Map<String, Integer> counts = new TreeMap<>();
        for (DecisionTree tree : trees) {
            tree.countFeatures(counts);
        }
        return counts;
    }

    public String report() {
        return "Training records: " + training_size + "\nTesting records: " + testing_size
                + "\nMode: " + (all_features ? "all eligible features" : "random sqrt(F) per node")
                + "\nEligible features: " + feature_order + "\nTrees: " + trees.size() + "\nMetrics: " + validation_results
                + "\nLearned split counts: " + getFeatureCounts() + "\n";
    }
}
