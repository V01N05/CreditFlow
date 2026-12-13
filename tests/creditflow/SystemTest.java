package creditflow;

import creditflow.data.ImputationErrorException;
import creditflow.data.Neighbor;
import creditflow.data.ReferenceData;
import creditflow.logic.ApplicationController;
import creditflow.logic.CreditLimitGenerator;
import creditflow.logic.FeedbackGenerator;
import creditflow.model.DecisionNode;
import creditflow.model.Metrics;
import creditflow.model.ModelTrainer;
import creditflow.model.RandomForest;
import creditflow.ui.ApplicationGUI;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;

import static creditflow.TestSupport.cust100000;
import static creditflow.TestSupport.cust100005;
import static creditflow.TestSupport.doubles;
import static creditflow.TestSupport.features;
import static creditflow.TestSupport.reference;
import static creditflow.TestSupport.trainedForest;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Testing document Section 3 (system tests 3.1 - 3.9) and the NFR acceptance tests. */
class SystemTest {

    private static ApplicationController controller() {
        return new ApplicationController(trainedForest(), new CreditLimitGenerator(reference()),
                new FeedbackGenerator(reference()));
    }

    // ---------------------------------------------------------------------- 3.1
    @Test
    @DisplayName("3.1 Training pipeline end to end: split, 100 trees, medians, validation, saved model")
    void trainingPipelineEndToEnd() throws Exception {
        RandomForest forest = trainedForest();
        assertEquals("17964", forest.getMetadata().get("n_train"));
        assertEquals("4491", forest.getMetadata().get("n_test"));
        assertEquals(100, forest.getTrees().size());
        assertEquals(Config.FEATURES, new ArrayList<>(forest.getMedians().keySet()));
        assertNotNull(forest.getValidation());
        for (DecisionNode t : forest.getTrees()) {
            assertTrue(t.depth() <= Config.MAX_DEPTH);
        }

        RandomForest reloaded = RandomForest.load(TestSupport.trainedModelPath());
        assertEquals(100, reloaded.getTrees().size());
        assertEquals(Config.FEATURES, reloaded.getFeatures());
        assertEquals(forest.getValidation().accuracy(), reloaded.getValidation().accuracy(), 0.0);
        assertEquals(forest.getMedians(), reloaded.getMedians());

        // Reloading reproduces identical predictions without retraining.
        Random rng = new Random(7);
        double[][] x = new double[200][Config.FEATURES.size()];
        for (double[] row : x) {
            for (int j = 0; j < row.length; j++) {
                row[j] = rng.nextDouble() * 1000;
            }
        }
        assertArrayEquals(forest.predictBatch(x), reloaded.predictBatch(x));
    }

    @Test
    @DisplayName("3.1 The split is stratified (approved rate preserved)")
    void splitIsStratified() {
        double rate = Double.parseDouble(trainedForest().getMetadata().get("approved_rate"));
        assertEquals(13770.0 / 22455.0, rate, 0.001);
    }

    // ---------------------------------------------------------------------- 3.2
    @Test
    @DisplayName("3.2 IMPUTATION_ERROR aborts training without overwriting the saved model")
    void imputationErrorAbortsWithoutOverwriting(@TempDir Path tmp) throws Exception {
        List<String> lines = Files.readAllLines(Config.dataPath(), StandardCharsets.UTF_8).subList(0, 601);
        List<String> header = Arrays.asList(lines.get(0).split(","));
        int savings = header.indexOf("savings_assets");
        int status = header.indexOf("loan_status");
        List<String> corrupt = new ArrayList<>();
        corrupt.add(lines.get(0));
        for (String line : lines.subList(1, lines.size())) {
            String[] cells = line.split(",", -1);
            if (cells[status].equals("1")) {
                cells[savings] = "";
            }
            corrupt.add(String.join(",", cells));
        }
        Path badCsv = tmp.resolve("corrupt.csv");
        Files.write(badCsv, corrupt, StandardCharsets.UTF_8);
        Path model = tmp.resolve("existing.txt.gz");
        Files.write(model, "previous model".getBytes(StandardCharsets.UTF_8));

        ImputationErrorException e = assertThrows(ImputationErrorException.class,
                () -> ModelTrainer.trainModel(badCsv, model, 2, true, null, m -> { }));
        assertTrue(e.getMessage().contains("savings_assets"));
        assertEquals("previous model", new String(Files.readAllBytes(model), StandardCharsets.UTF_8));
    }

    // ---------------------------------------------------------------------- 3.3
    @Test
    @DisplayName("3.3 Valid approved path (CUST100000): ratios derived, majority approves, limit generated")
    void validApprovedPath() {
        ApplicationController c = controller();
        ApplicationController.Result r = c.processSubmission(cust100000());
        assertTrue(r.ok);
        assertEquals(0.423, r.applicant.get("debt_to_income_ratio"), 0.001);
        assertEquals(0.008, r.applicant.get("payment_to_income_ratio"), 0.001);
        assertTrue(r.approvedVotes > 50);
        assertEquals(1, r.prediction);
        assertEquals(1, c.getCurrentPrediction());
        assertEquals(2100.0, r.creditLimit, 0.0);
        assertNull(r.denialReport);
    }

    // ---------------------------------------------------------------------- 3.4
    @Test
    @DisplayName("3.4 Valid denied path (CUST100005): majority denies, feedback generated")
    void validDeniedPath() {
        ApplicationController.Result r = controller().processSubmission(cust100005());
        assertTrue(r.ok);
        assertEquals(0.385, r.applicant.get("payment_to_income_ratio"), 0.001);
        assertTrue(r.approvedVotes <= 50);
        assertEquals(0, r.prediction);
        assertNotNull(r.denialReport);
        assertNull(r.breakdown);
    }

    // ---------------------------------------------------------------------- 3.5
    @Test
    @DisplayName("3.5 Invalid form loop: 'refill form', errors listed, no prediction")
    void invalidFormLoop() {
        ApplicationController c = controller();
        ApplicationController.Result r = c.processSubmission(Map.of("annual_income", "abc", "credit_score", ""));
        assertFalse(r.ok);
        assertEquals("refill form", r.message);
        assertTrue(r.errors.containsKey("annual_income"));
        assertTrue(r.errors.containsKey("credit_score"));
        assertNull(c.getCurrentPrediction());

        ApplicationGUI gui = new ApplicationGUI(c);
        gui.fillForm(Map.of("annual_income", "abc"));
        assertEquals("refill form", gui.getError());
    }

    // ---------------------------------------------------------------------- 3.6
    @Test
    @DisplayName("3.6 Credit limit with limiting factors and a higher-limit comparison applicant")
    void creditLimitWithLimitingFactors() {
        ApplicationController.Result r = controller().routeToCreditLimit(1, features(cust100000()), null);
        assertEquals(2100.0, r.creditLimit, 0.0);
        CreditLimitGenerator.Advice dti = r.limitFeedback.stream()
                .filter(a -> a.attribute.equals("debt_to_income_ratio")).findFirst().orElse(null);
        assertNotNull(dti);
        assertTrue(dti.message.contains("42.3%"));
        assertNotNull(r.limitNeighbor);
        assertTrue(r.limitNeighbor.getCreditLimit() > 2100.0);
    }

    // ---------------------------------------------------------------------- 3.7
    @Test
    @DisplayName("3.7 Optimal profile: $21,500 limit and no limiting factors")
    void optimalProfile() {
        Map<String, Double> form = doubles("annual_income", 100000, "credit_score", 850,
                "debt_to_income_ratio", 0.05, "payment_to_income_ratio", 0.05, "savings_assets", 50000,
                "credit_history_years", 15, "defaults_on_file", 0, "delinquencies_last_2yrs", 0,
                "derogatory_marks", 0, "current_debt", 5000);
        CreditLimitGenerator gen = new CreditLimitGenerator(reference());
        // 0.20 * 100,000 * 1.0 * 0.95 * 1.0 + 0.05 * 50,000 = 21,500.
        // (The Testing document lists $22,500, which does not match the SR-FR-2 formula.)
        assertEquals(21500.0, gen.genCreditLimit(1, form), 0.0);
        assertTrue(gen.limitFeedback(form, null).isEmpty());
    }

    // ---------------------------------------------------------------------- 3.8
    @Test
    @DisplayName("3.8 Denial report with multiple rules (1, 3, 6, 7), comparison and disclaimer")
    void denialMultiRuleReport() {
        Map<String, Double> form = features(cust100005());
        FeedbackGenerator.DenialReport rep = new FeedbackGenerator(reference()).buildDenialReport(form);
        assertEquals("Denied", rep.result);
        assertEquals(Config.COMPARISON_ATTRIBUTES,
                rep.comparison.stream().map(row -> row.attribute).collect(Collectors.toList()));
        assertEquals(List.of(1, 3, 6, 7), FeedbackGenerator.triggeredRules(form));
        assertEquals(4, rep.recommendations.size());
        assertEquals(FeedbackGenerator.DISCLAIMER, rep.disclaimer);
    }

    @Test
    @DisplayName("3.8 The comparison applicant is the true nearest approved record")
    void neighborIsTrueNearest() {
        Map<String, Double> form = features(cust100005());
        Neighbor n = reference().nearest(form);
        double min = Arrays.stream(reference().distances(form)).min().orElseThrow();
        assertEquals(min, n.getDistance(), 1e-12);
        assertEquals(FeedbackGenerator.checkSimilarity(n.getValues(), form), n.getDistance(), 1e-12);
    }

    // ---------------------------------------------------------------------- 3.9
    @Test
    @DisplayName("3.9 Empty reference set and no triggered rules give the fixed messages")
    void emptyReferenceAndNoRules() {
        Map<String, Double> form = doubles("credit_score", 700, "debt_to_income_ratio", 0.25,
                "payment_to_income_ratio", 0.20, "defaults_on_file", 0, "delinquencies_last_2yrs", 0,
                "derogatory_marks", 0, "annual_income", 50000, "savings_assets", 5000, "current_debt", 12500,
                "credit_history_years", 8);
        FeedbackGenerator.DenialReport rep =
                new FeedbackGenerator(ReferenceData.fromRecords(List.of())).buildDenialReport(form);
        assertNull(rep.comparison);
        assertEquals(FeedbackGenerator.NO_APPROVED_RECORDS, rep.comparisonMessage);
        assertTrue(rep.recommendations.isEmpty());
        assertEquals(FeedbackGenerator.NO_RECOMMENDATIONS, rep.noRecommendationsMessage);
        assertEquals(FeedbackGenerator.DISCLAIMER, rep.disclaimer);
    }

    @Test
    @DisplayName("3.9 Unreadable reference dataset: comparison unavailable, rules still applied")
    void unreadableReferenceDataset() {
        FeedbackGenerator.DenialReport rep = new FeedbackGenerator(
                ReferenceData.fromCsv(Paths.get("does_not_exist.csv"))).buildDenialReport(features(cust100005()));
        assertEquals(FeedbackGenerator.COMPARISON_UNAVAILABLE, rep.comparisonMessage);
        assertEquals(4, rep.recommendations.size());
    }

    // ------------------------------------------------------------------- NFR-01
    @Test
    @DisplayName("NFR-01 Accuracy is at least 90% (>= 4,042 of 4,491 correct)")
    void accuracyAtLeast90Percent() {
        Metrics v = trainedForest().getValidation();
        assertEquals(4491, v.total());
        assertTrue(v.correct() >= 4042, "correct = " + v.correct());
        assertTrue(v.accuracy() >= 0.90);
    }

    // ------------------------------------------------------------------- NFR-02
    @Test
    @DisplayName("NFR-02 100 consecutive submissions each respond within 30 seconds")
    void responseTimeUnder30Seconds() {
        ApplicationGUI gui = new ApplicationGUI(controller());
        double worst = 0;
        for (int i = 0; i < 100; i++) {
            Map<String, Object> form = i % 2 == 0 ? cust100000() : cust100005();
            Map<String, String> text = form.entrySet().stream()
                    .collect(Collectors.toMap(Map.Entry::getKey, e -> String.valueOf(e.getValue())));
            long start = System.nanoTime();
            ApplicationController.Result r = gui.fillForm(text);
            worst = Math.max(worst, (System.nanoTime() - start) / 1e9);
            assertTrue(r.ok);
            assertEquals(i % 2 == 0 ? 1 : 0, r.prediction);
        }
        assertTrue(worst <= 30.0, "worst = " + worst + " s");
    }
}
