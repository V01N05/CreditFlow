package creditflow.logic;

import creditflow.data.Neighbor;
import creditflow.model.RandomForest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Routes one submission through SR-FR-1 and then SR-FR-2 (Approved) or
 * SR-FR-3 (Denied), without retraining or re-running the Random Forest.
 */
public class ApplicationController {

    public static final String REFILL_FORM = "refill form";

    private final RandomForest forest;
    private final CreditLimitGenerator creditLimitGenerator;
    private final FeedbackGenerator feedbackGenerator;
    private Integer currentPrediction;

    public ApplicationController(RandomForest forest, CreditLimitGenerator creditLimitGenerator,
                                 FeedbackGenerator feedbackGenerator) {
        this.forest = forest;
        this.creditLimitGenerator = creditLimitGenerator;
        this.feedbackGenerator = feedbackGenerator;
    }

    public Integer getCurrentPrediction() {
        return currentPrediction;
    }

    public RandomForest getForest() {
        return forest;
    }

    /** Everything the UI needs to display one result. */
    public static class Result {
        public boolean ok;
        public String message;
        public Map<String, String> errors = new LinkedHashMap<>();
        public int prediction;
        public int approvedVotes;
        public int nTrees;
        public Map<String, Double> applicant;
        public List<String> imputedFields = new ArrayList<>();
        // SR-FR-2
        public double creditLimit;
        public CreditLimitGenerator.Breakdown breakdown;
        public List<CreditLimitGenerator.Advice> limitFeedback = new ArrayList<>();
        public Neighbor limitNeighbor;
        // SR-FR-3
        public FeedbackGenerator.DenialReport denialReport;
        public double elapsedMs;

        public boolean isApproved() {
            return ok && prediction == 1;
        }
    }

    public Result processSubmission(Map<String, ?> form) {
        long started = System.nanoTime();
        Result result = new Result();
        UserData user = new UserData(form);
        if (!user.validateForm()) {
            // Invalid form: never invoke the Random Forest.
            currentPrediction = null;
            result.ok = false;
            result.message = REFILL_FORM;
            result.errors.putAll(user.getErrors());
            return result;
        }
        Map<String, Double> medians = forest.getMedians();
        Map<String, Double> features = user.toFeatureMap(medians);

        List<Integer> votes = forest.getVotes(features);
        int prediction = RandomForest.countClassifications(votes);
        currentPrediction = prediction;

        result.ok = true;
        result.prediction = prediction;
        result.approvedVotes = votes.stream().mapToInt(Integer::intValue).sum();
        result.nTrees = votes.size();
        result.applicant = features;
        result.imputedFields = user.imputedFields(medians);
        if (prediction == 1) {
            routeToCreditLimit(prediction, features, result);
        } else {
            routeToDenialFeedback(prediction, features, result);
        }
        result.elapsedMs = (System.nanoTime() - started) / 1e6;
        return result;
    }

    /** SR-FR-2: credit limit and limit-improvement feedback. */
    public Result routeToCreditLimit(int prediction, Map<String, Double> form, Result into) {
        Result result = into == null ? new Result() : into;
        result.creditLimit = creditLimitGenerator.genCreditLimit(prediction, form);
        result.breakdown = creditLimitGenerator.calculateBreakdown(form);
        result.limitNeighbor = creditLimitGenerator.findHigherLimitNeighbor(form, result.creditLimit);
        result.limitFeedback = creditLimitGenerator.limitFeedback(form, result.limitNeighbor);
        return result;
    }

    /** SR-FR-3: nearest approved comparison plus rule-based recommendations. */
    public Result routeToDenialFeedback(int prediction, Map<String, Double> form, Result into) {
        Result result = into == null ? new Result() : into;
        result.denialReport = feedbackGenerator.buildDenialReport(form);
        return result;
    }
}
