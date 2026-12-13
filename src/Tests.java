import java.io.*;
import java.util.*;

/** Dependency-free, independently reported regression checks. */
public class Tests {
    private static int passed;
    private static int failed;

    @FunctionalInterface
    interface Test {
        void run() throws Exception;
    }

    private static void test(String name, Test action) {
        try {
            action.run();
            passed++;
            System.out.println("PASS " + name);
        } catch (Exception | AssertionError ex) {
            failed++;
            System.out.println("FAIL " + name + ": " + ex.getMessage());
        }
    }

    private static void check(boolean condition) {
        if (!condition) {
            throw new AssertionError("Unexpected result");
        }
    }

    private static void equal(double expected, double actual) {
        if (Math.abs(expected - actual) > 0.0001) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }

    private static Map<String, Object> row(Double score, int label) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("credit_score", score);
        result.put("loan_status", label);
        return result;
    }

    @SafeVarargs
    private static DataTable table(Map<String, Object>... rows) {
        return new DataTable(Arrays.asList(rows), List.of("credit_score", "loan_status"));
    }

    private static Map<String, Object> profile(double income, double score, double dti, double savings,
                                                int defaults, int late, int marks) {
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("annual_income", income);
        form.put("credit_score", score);
        form.put("debt_to_income_ratio", dti);
        form.put("current_debt", income * dti);
        form.put("age", 40);
        form.put("occupation_status", "Employed");
        form.put("years_employed", 17.2);
        form.put("loan_intent", "Business");
        form.put("savings_assets", savings);
        form.put("credit_history_years", 5.3);
        form.put("defaults_on_file", defaults);
        form.put("delinquencies_last_2yrs", late);
        form.put("derogatory_marks", marks);
        return form;
    }

    public static void main(String[] args) throws Exception {
        DataSet dataset = new DataSet();
        test("2.0 valid CSV rows and columns", () -> {
            DataTable data = dataset.readFile("data/Credit_Card_Only_2025.csv");
            equal(22455, data.size());
            equal(20, data.getColumns().size());
        });
        test("2.1 missing CSV", () -> {
            try {
                dataset.readFile("Missing_File.csv");
                throw new AssertionError("Expected FileNotFoundException");
            } catch (FileNotFoundException expected) {
                // Expected.
            }
        });
        test("2.2 approved-only median and holdout imputation", () -> {
            DataTable training = table(row(680.0, 1), row(720.0, 1), row(null, 1), row(400.0, 0));
            DataTable testing = table(row(null, 0));
            training.imputeMissingValues(training, testing);
            equal(700, DataTable.number(training.getRow(2), "credit_score"));
            equal(700, DataTable.number(testing.getRow(0), "credit_score"));
            equal(400, DataTable.number(training.getRow(3), "credit_score"));
        });
        test("2.3 imputation error", () -> {
            DataTable training = table(row(null, 1), row(400.0, 0));
            try {
                training.imputeMissingValues(training, table(row(800.0, 1)));
                throw new AssertionError("Expected imputation error");
            } catch (ImputationErrorException expected) {
                // Expected.
            }
        });
        InternalNode node = new InternalNode("credit_score", 650, new LeafNode(0), new LeafNode(1));
        for (int score : List.of(649, 650, 651)) {
            test("2.4 split boundary " + score, () -> {
                check(!node.isLeaf());
                equal(score > 650 ? 1 : 0, node.evaluate(row((double) score, 0)));
            });
        }
        test("2.4 partition boundary", () -> {
            List<DataTable> parts = InternalNode.split(table(row(649.0, 0), row(650.0, 0), row(651.0, 1)), "credit_score", 650);
            equal(2, parts.get(0).size());
            equal(1, parts.get(1).size());
        });
        test("2.5 leaf tie", () -> {
            equal(0, LeafNode.majorityClass(table(row(600.0, 0), row(700.0, 1))));
            check(new LeafNode(0).isLeaf());
        });
        DecisionTree tree = new DecisionTree(new Random(42), 20, true);
        test("2.6 pure Gini", () -> {
            DataTable pure = table(row(600.0, 1), row(610.0, 1), row(620.0, 1), row(630.0, 1));
            equal(0, tree.calculateGiniImpurity(pure));
            check(tree.decisionMaker(pure, "loan_status").getKey() == null);
        });
        test("2.6 balanced Gini and learned midpoint", () -> {
            DataTable balanced = table(row(600.0, 0), row(620.0, 0), row(680.0, 1), row(700.0, 1));
            equal(0.5, tree.calculateGiniImpurity(balanced));
            equal(650, tree.decisionMaker(balanced, "loan_status").getValue());
        });
        test("2.6 minimum size", () -> check(tree.decisionMaker(table(row(600.0, 0), row(650.0, 1), row(700.0, 1)), "loan_status").getKey() == null));
        test("Dynamic feature selection chooses strongest candidate", () -> {
            List<Map<String, Object>> rows = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                Map<String, Object> record = row(650.0, i < 4 ? 0 : 1);
                record.put("annual_income", i < 4 ? 10000.0 : 50000.0);
                rows.add(record);
            }
            DataTable data = new DataTable(rows, List.of("credit_score", "annual_income", "loan_status"));
            check("annual_income".equals(tree.decisionMaker(data, "loan_status").getKey()));
        });
        test("Bootstrap size and sampling with replacement", () -> {
            DataTable source = table(row(600.0, 0), row(650.0, 1), row(700.0, 1), row(710.0, 1));
            DataTable sample = source.bootstrap(new Random(42));
            equal(source.size(), sample.size());
            check(new HashSet<>(sample.getRows()).size() < sample.size());
        });
        RandomForest empty_forest = new RandomForest(false);
        for (int count : List.of(49, 50, 51)) {
            test("2.7 votes " + count, () -> {
                List<Integer> votes = new ArrayList<>(Collections.nCopies(count, 1));
                votes.addAll(Collections.nCopies(100 - count, 0));
                equal(count > 50 ? 1 : 0, empty_forest.countClassifications(votes));
            });
        }
        Map<String, Object> approved = profile(25579, 692, 0.423, 895, 0, 0, 0);
        approved.put("current_debt", 10820.0);

        test("2.8 valid form and derived ratios", () -> {
            UserData user = new UserData();
            check(user.validateForm(approved));
            equal(10820.0 / 25579, user.getFeatureValue("debt_to_income_ratio"));

        });
        test("2.8 invalid score", () -> {
            Map<String, Object> invalid = new HashMap<>(approved);
            invalid.put("credit_score", -50);
            check(!new UserData().validateForm(invalid));
        });
        test("2.8 missing income", () -> {
            Map<String, Object> invalid = new HashMap<>(approved);
            invalid.remove("annual_income");
            check(!new UserData().validateForm(invalid));
        });
        test("Approved-only categorical mode imputation", () -> {
            List<Map<String, Object>> training_rows = new ArrayList<>();
            for (String category : List.of("Employed", "Employed", "Student")) {
                training_rows.add(new HashMap<>(Map.of("occupation_status", category, "loan_status", 1)));
            }
            for (int i = 0; i < 4; i++) {
                training_rows.add(new HashMap<>(Map.of("occupation_status", "Student", "loan_status", 0)));
            }
            Map<String, Object> missing_training = new HashMap<>();
            missing_training.put("occupation_status", null);
            missing_training.put("loan_status", 1);
            training_rows.add(missing_training);
            Map<String, Object> missing_test = new HashMap<>();
            missing_test.put("occupation_status", null);
            missing_test.put("loan_status", 0);
            List<String> columns = List.of("occupation_status", "loan_status");
            DataTable training = new DataTable(training_rows, columns);
            DataTable testing = new DataTable(List.of(missing_test), columns);
            training.imputeMissingValues(training, testing);
            check("Employed".equals(training.getApprovedModes().get("occupation_status")));
            check("Employed".equals(missing_training.get("occupation_status")));
            check("Employed".equals(missing_test.get("occupation_status")));
        });
        test("Unknown occupation rejected", () -> {
            Map<String, Object> input = new HashMap<>(approved);
            input.put("occupation_status", "Unknown");
            check(!new UserData().validateForm(input));
        });
        test("Missing loan intent rejected", () -> {
            Map<String, Object> input = new HashMap<>(approved);
            input.remove("loan_intent");
            check(!new UserData().validateForm(input));
        });
        test("Categorical split learns non-ordinal groups", () -> {
            List<Map<String, Object>> records = new ArrayList<>();
            for (String category : UserData.categories("occupation_status")) {
                for (int i = 0; i < 2; i++) {
                    records.add(Map.of("occupation_status", category, "loan_status",
                            category.equals("Self-Employed") ? 0 : 1));
                }
            }
            DataTable data = new DataTable(records, List.of("occupation_status", "loan_status"));
            DecisionTree categorical = new DecisionTree(new Random(42), 20, true);
            categorical.generateTree(data, 0);
            for (Map<String, Object> record : records) {
                equal(DataTable.number(record, "loan_status"), categorical.getClassification(record));
            }
        });
        test("Excluded columns cannot split", () -> {
            DataTable data = new DataTable(List.of(), List.of("age", "loan_status", "interest_rate",
                    "loan_amount", "payment_to_income_ratio", "customer_id", "product_type",
                    "debt_to_income_ratio", "loan_to_income_ratio"));
            check(data.predictiveColumns().equals(List.of("age")));
        });
        CreditLimitGenerator limits = new CreditLimitGenerator();
        test("2.10 standard credit limit", () -> equal(2100, limits.genCreditLimit(1, approved)));
        test("2.10 minimum limit", () -> equal(500, limits.genCreditLimit(1, profile(5000, 300, .70, 0, 1, 4, 3))));
        test("2.10 maximum limit", () -> equal(30000, limits.genCreditLimit(1, profile(250000, 850, 0, 300000, 0, 0, 0))));
        test("3.7 formula-correct optimal limit (PDF expected 22500 conflicts with formula)", () ->
                equal(21500, limits.genCreditLimit(1, profile(100000, 850, .05, 50000, 0, 0, 0))));
        FeedbackGenerator feedback = new FeedbackGenerator();
        test("2.11 rule boundaries and order", () -> {
            Map<String, Object> boundary = profile(40000, 669, .36, 1500, 1, 0, 2);

            List<String> messages = feedback.generateFeedback(boundary, null);
            equal(4, messages.size());
            check(messages.get(0).startsWith("Improve your credit score"));
            check(messages.get(1).contains("default"));
        });
        test("2.11 nearest neighbor tie", () -> {
            Map<String, Object> a = new HashMap<>(approved);
            Map<String, Object> b = new HashMap<>(approved);
            a.put("customer_id", "CUST100010");
            b.put("customer_id", "CUST100002");
            equal(0, feedback.checkSimilarity(a, b));
            check("CUST100002".equals(feedback.selectNearestNeighbor(List.of(a, b), approved).get("customer_id")));
        });
        test("2.12 GUI formatting", () -> {
            check("$32,015.00".equals(ApplicationGUI.formatCurrency(32015)));
            check("3.5%".equals(ApplicationGUI.formatPercentage(.035)));
            check("570".equals(ApplicationGUI.formatCreditScore(570)));
        });
        RandomForest forest = dataset.loadTrainedModel("creditflow.model");
        ApplicationController controller = new ApplicationController(forest);
        test("3.5 invalid submission stops before prediction", () -> {
            try {
                controller.processSubmission(Map.of("annual_income", "abc"));
                throw new AssertionError("Expected validation failure");
            } catch (IllegalArgumentException expected) {
                equal(-1, controller.getCurrentPrediction());
            }
        });
        test("2.9/3.3/3.4 saved-model workflow routing", () -> {
            List<String> result = controller.processSubmission(approved);
            int prediction = controller.getCurrentPrediction();
            check(result.get(0).contains(prediction == 1 ? "Approved" : "Denied"));
            check(result.get(result.size() - 1).equals(FeedbackGenerator.DISCLAIMER));
        });
        test("Saved model uses exactly the twelve eligible features", () -> {
            check(forest.getFeatureCounts().keySet().equals(new HashSet<>(UserData.FINANCIAL_FIELDS)));
            UserData user = new UserData();
            check(user.validateForm(approved));
            Map<String, Object> input = new HashMap<>(user.getForm());
            int original = forest.getPrediction(input);
            input.put("loan_status", 1 - original);
            input.put("loan_amount", 9999999);
            input.put("interest_rate", 999);
            input.put("payment_to_income_ratio", 999);
            input.put("loan_to_income_ratio", 999);
            input.put("debt_to_income_ratio", 999);
            equal(original, forest.getPrediction(input));
        });
        test("3.6 approved route produces documented limit", () -> {
            List<String> result = controller.routeToCreditLimit(1, approved);
            check(result.get(1).contains("$2,100.00"));
        });
        test("3.8 denial route returns comparison and disclaimer", () -> {
            Map<String, Object> denied = profile(32015, 570, .035, 253, 0, 0, 2);

            List<String> result = controller.routeToDenialFeedback(0, denied);
            check(result.stream().anyMatch(line -> line.contains("Comparison with Similar Approved Applicant")));
            check(result.contains(FeedbackGenerator.DISCLAIMER));
        });
        test("3.9 empty reference and no triggered rules", () -> {
            Map<String, Object> normal = profile(40000, 700, .25, 4000, 0, 0, 0);
            check(feedback.findApprovedNeighbor(normal, new DataTable(List.of(), List.of())) == null);
            check(feedback.generateFeedback(normal, null).get(0).startsWith("No specific"));
        });
        System.out.println("Regression checks: " + passed + " passed, " + failed + " failed");
        System.out.println("NFR-02 headless controller timing (excludes GUI rendering):");
        DataTable samples = dataset.readFile("data/Credit_Card_Only_2025.csv");
        long maximum = 0;
        int valid = 0;
        int approved_count = 0;
        int denied_count = 0;
        for (Map<String, Object> source : samples.getRows()) {
            if (valid == 100) {
                break;
            }
            Map<String, Object> input = new HashMap<>(source);
            if (!new UserData().validateForm(input)) {
                continue;
            }
            long start = System.nanoTime();
            controller.processSubmission(input);
            maximum = Math.max(maximum, System.nanoTime() - start);
            valid++;
            if (controller.getCurrentPrediction() == 1) {
                approved_count++;
            } else {
                denied_count++;
            }
        }
        System.out.printf(Locale.US, "%d valid submissions; %d approved, %d denied; maximum %.3f ms%n", valid, approved_count, denied_count, maximum / 1e6);
        if (failed > 0) {
            System.exit(1);
        }
    }
}
