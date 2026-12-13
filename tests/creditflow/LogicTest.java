package creditflow;

import creditflow.data.Neighbor;
import creditflow.logic.ApplicationController;
import creditflow.logic.CreditLimitGenerator;
import creditflow.logic.FeedbackGenerator;
import creditflow.logic.UserData;
import creditflow.model.RandomForest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static creditflow.TestSupport.cust100000;
import static creditflow.TestSupport.cust100005;
import static creditflow.TestSupport.doubles;
import static creditflow.TestSupport.with;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Testing document Section 2: Test Cases 2.8 - 2.11 (application logic). */
class LogicTest {

    // ---------------------------------------------------------------------- 2.8
    @Test
    @DisplayName("2.8 Form validation and derived ratios (DTI 0.423, PTI 0.008)")
    void formValidationAndDerivedRatios() {
        UserData user = new UserData();
        assertTrue(user.validateForm(cust100000()));
        assertEquals(0.423, user.getFeatureValue("debt_to_income_ratio"), 0.001);

        UserData ratios = new UserData();
        ratios.calculateDerivedRatios(25579.0, 10820.0, 204.632);
        assertEquals(0.423, ratios.getFeatureValue("debt_to_income_ratio"), 0.001);
        assertEquals(0.008, ratios.getFeatureValue("payment_to_income_ratio"), 0.001);

        assertFalse(new UserData().validateForm(with(cust100000(), "credit_score", -50)));
        assertFalse(new UserData().validateForm(with(cust100000(), "annual_income", null)));
    }

    @ParameterizedTest(name = "2.8 boundary: {0} = ''{1}'' -> valid {2}")
    @CsvSource({
            "credit_score, 299, false", "credit_score, 300, true",
            "credit_score, 850, true", "credit_score, 851, false",
            "credit_score, 700.5, false", "defaults_on_file, 2, false",
            "annual_income, 0, false", "annual_income, abc, false",
            "occupation_status, Astronaut, false", "interest_rate, '', true",
            "annual_income, '85,000', true",
    })
    void validationBoundaries(String field, String value, boolean ok) {
        assertEquals(ok, new UserData().validateForm(with(cust100000(), field, value == null ? "" : value)));
    }

    // ---------------------------------------------------------------------- 2.9
    /** Test double standing in for the trained forest: fixed votes, counts calls. */
    static class StubForest extends RandomForest {
        final int vote;
        int calls;

        StubForest(int vote) {
            this.vote = vote;
        }

        @Override
        public List<Integer> getVotes(Map<String, Double> form) {
            calls++;
            return new ArrayList<>(Collections.nCopies(100, vote));
        }

        @Override
        public Map<String, Double> getMedians() {
            return new LinkedHashMap<>();
        }
    }

    static class SpyLimit extends CreditLimitGenerator {
        int calls;
        Integer lastPrediction;

        @Override
        public double genCreditLimit(int prediction, Map<String, Double> form) {
            calls++;
            lastPrediction = prediction;
            return 2100.0;
        }

        @Override
        public Neighbor findHigherLimitNeighbor(Map<String, Double> form, double limit) {
            return null;
        }
    }

    static class SpyFeedback extends FeedbackGenerator {
        int calls;

        SpyFeedback() {
            super(null);
        }

        @Override
        public DenialReport buildDenialReport(Map<String, Double> form) {
            calls++;
            DenialReport r = new DenialReport();
            r.recommendations = new ArrayList<>();
            return r;
        }
    }

    @Test
    @DisplayName("2.9 Controller routes an Approved prediction to the credit-limit generator")
    void controllerRoutesApproved() {
        StubForest forest = new StubForest(1);
        SpyLimit limit = new SpyLimit();
        SpyFeedback feedback = new SpyFeedback();
        ApplicationController c = new ApplicationController(forest, limit, feedback);
        c.processSubmission(cust100000());
        assertEquals(1, c.getCurrentPrediction());
        assertEquals(1, limit.calls);
        assertEquals(1, limit.lastPrediction);
        assertEquals(0, feedback.calls);
        assertEquals(1, forest.calls, "the forest runs exactly once");
    }

    @Test
    @DisplayName("2.9 Controller routes a Denied prediction to the feedback generator")
    void controllerRoutesDenied() {
        StubForest forest = new StubForest(0);
        SpyLimit limit = new SpyLimit();
        SpyFeedback feedback = new SpyFeedback();
        ApplicationController c = new ApplicationController(forest, limit, feedback);
        c.processSubmission(cust100005());
        assertEquals(0, c.getCurrentPrediction());
        assertEquals(1, feedback.calls);
        assertEquals(0, limit.calls);
        assertEquals(1, forest.calls);
    }

    @Test
    @DisplayName("2.9 An invalid form never invokes the Random Forest")
    void controllerInvalidFormNeverCallsForest() {
        StubForest forest = new StubForest(1);
        ApplicationController c = new ApplicationController(forest, new SpyLimit(), new SpyFeedback());
        Map<String, Object> bad = new LinkedHashMap<>();
        bad.put("annual_income", "abc");
        bad.put("credit_score", "");
        ApplicationController.Result r = c.processSubmission(bad);
        assertFalse(r.ok);
        assertEquals(ApplicationController.REFILL_FORM, r.message);
        assertEquals(0, forest.calls);
    }

    // --------------------------------------------------------------------- 2.10
    @ParameterizedTest(name = "2.10 clamp({0}, 0.4, 1.0) = {1}")
    @CsvSource({"0.3, 0.4", "0.4, 0.4", "0.7, 0.7", "1.0, 1.0", "1.2, 1.0"})
    void clampBoundaries(double value, double expected) {
        assertEquals(expected, CreditLimitGenerator.clamp(value, 0.4, 1.0), 0.0);
    }

    @Test
    @DisplayName("2.10 Credit-limit formula: standard ($2,100), floor ($500) and cap ($30,000)")
    void creditLimitFormula() {
        CreditLimitGenerator gen = new CreditLimitGenerator();
        Map<String, Double> standard = limitForm(25579, 692, 0.423, 895, 0, 0, 0);
        Map<String, Double> floor = limitForm(5000, 300, 0.70, 0, 1, 4, 3);
        Map<String, Double> cap = limitForm(250000, 850, 0.0, 300000, 0, 0, 0);

        CreditLimitGenerator.Breakdown b = gen.calculateBreakdown(standard);
        assertEquals(0.7127, b.scoreFactor, 1e-4);
        assertEquals(0.5770, b.debtFactor, 1e-4);
        assertEquals(1.0, b.historyFactor, 1e-9);
        assertEquals(2148.59, b.rawLimit, 0.01);
        assertEquals(2100.0, gen.genCreditLimit(1, standard), 0.01);

        CreditLimitGenerator.Breakdown fb = gen.calculateBreakdown(floor);
        assertEquals(0.4, fb.scoreFactor, 1e-9);
        assertEquals(0.5, fb.debtFactor, 1e-9);
        assertEquals(0.5, fb.historyFactor, 1e-9);
        assertEquals(100.0, fb.rawLimit, 1e-6);
        assertEquals(500.0, gen.genCreditLimit(1, floor), 0.01);

        assertEquals(65000.0, gen.calculateBreakdown(cap).rawLimit, 1e-6);
        assertEquals(30000.0, gen.genCreditLimit(1, cap), 0.01);
    }

    @Test
    @DisplayName("2.10 Rounding is half-up to $100; a limit requires an Approved prediction")
    void roundingAndApprovalRequired() {
        assertEquals(2200.0, CreditLimitGenerator.roundToHundred(2150), 0.0);
        assertEquals(2100.0, CreditLimitGenerator.roundToHundred(2149.99), 0.0);
        assertThrows(IllegalArgumentException.class,
                () -> new CreditLimitGenerator().genCreditLimit(0, new LinkedHashMap<>()));
    }

    // --------------------------------------------------------------------- 2.11
    static Map<String, Double> boundaryForm() {
        return doubles("credit_score", 669, "debt_to_income_ratio", 0.36, "payment_to_income_ratio", 0.31,
                "defaults_on_file", 1, "delinquencies_last_2yrs", 0, "derogatory_marks", 2,
                "annual_income", 40000, "savings_assets", 1500, "current_debt", 14400,
                "credit_history_years", 6);
    }

    private static Map<String, Double> approved() {
        return doubles("credit_score", 690, "annual_income", 40000, "current_debt", 5000,
                "debt_to_income_ratio", 0.125, "payment_to_income_ratio", 0.10, "savings_assets", 3000,
                "credit_history_years", 6, "defaults_on_file", 0, "delinquencies_last_2yrs", 0,
                "derogatory_marks", 0);
    }

    @Test
    @DisplayName("2.11 Similarity distance is the mean of capped, scaled differences")
    void similarityDistance() {
        Map<String, Double> form = boundaryForm();
        Map<String, Double> other = new LinkedHashMap<>(form);
        assertEquals(0.0, FeedbackGenerator.checkSimilarity(other, form), 0.0);
        other.put("credit_score", form.get("credit_score") + 50);        // 0.5 of the 100 scale
        other.put("annual_income", form.get("annual_income") + 500000);  // capped at 1.0
        assertEquals(0.15, FeedbackGenerator.checkSimilarity(other, form), 1e-9);
    }

    @Test
    @DisplayName("2.11 Equal distances are broken by the smallest customer_id")
    void nearestNeighborTieBreak() {
        List<Neighbor> tied = List.of(new Neighbor("CUST100010", approved(), 0.125),
                new Neighbor("CUST100002", approved(), 0.125));
        assertEquals("CUST100002", FeedbackGenerator.selectNearestNeighbor(tied).getCustomerId());

        List<Neighbor> computed = List.of(new Neighbor("CUST100010", approved(), Double.NaN),
                new Neighbor("CUST100002", approved(), Double.NaN));
        assertEquals("CUST100002",
                FeedbackGenerator.selectNearestNeighbor(computed, boundaryForm()).getCustomerId());
    }

    @Test
    @DisplayName("2.11 Rule boundaries produce exactly five recommendations (rules 1,3,4,6,7)")
    void ruleBoundaries() {
        List<String> recs = new FeedbackGenerator(null).generateFeedback(boundaryForm(), null);
        assertEquals(5, recs.size());
        assertEquals(List.of(1, 3, 4, 6, 7), FeedbackGenerator.triggeredRules(boundaryForm()));
        assertTrue(recs.get(0).startsWith("Improve your credit score"));
        assertTrue(recs.get(4).startsWith("Your reported savings"));
        assertTrue(recs.stream().noneMatch(r -> r.contains("debt-to-income")), "Rule 2 not at 0.36");
        assertTrue(recs.stream().noneMatch(r -> r.contains("late or delinquent")), "Rule 5 not at 0");
    }

    @Test
    @DisplayName("2.11 A profile triggering no rules returns an empty list")
    void noRulesTriggered() {
        Map<String, Double> clean = boundaryForm();
        clean.put("credit_score", 670.0);
        clean.put("payment_to_income_ratio", 0.30);
        clean.put("defaults_on_file", 0.0);
        clean.put("derogatory_marks", 0.0);
        clean.put("savings_assets", 2000.0);
        assertTrue(new FeedbackGenerator(null).generateFeedback(clean, null).isEmpty());
        assertNull(null);
    }

    private static Map<String, Double> limitForm(double income, double score, double dti, double savings,
                                                 double defaults, double delinquencies, double marks) {
        return doubles("annual_income", income, "credit_score", score, "debt_to_income_ratio", dti,
                "savings_assets", savings, "defaults_on_file", defaults,
                "delinquencies_last_2yrs", delinquencies, "derogatory_marks", marks);
    }
}
