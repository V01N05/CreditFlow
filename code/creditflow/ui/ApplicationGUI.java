package creditflow.ui;

import creditflow.Config;
import creditflow.logic.ApplicationController;

import javax.swing.SwingUtilities;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * User-interface layer entry point. Holds the formatting rules of SR-FR-3
 * Step 6 (money to two decimals, ratios as percentages to one decimal, credit
 * scores as whole numbers) and drives the Swing window.
 *
 * Formatting and error state work without a display, so they are unit-testable.
 */
public class ApplicationGUI {

    private final ApplicationController controller;
    private CreditFlowWindow window;
    private String error;
    private Map<String, String> fieldErrors = new LinkedHashMap<>();
    private List<String> feedback = new ArrayList<>();
    private ApplicationController.Result lastResult;

    public ApplicationGUI() {
        this(null);
    }

    public ApplicationGUI(ApplicationController controller) {
        this.controller = controller;
    }

    // ---------------------------------------------------------------- formatting
    public static String formatCurrency(double value) {
        return formatCurrency(value, 2);
    }

    public static String formatCurrency(double value, int decimals) {
        String body = String.format(Locale.US, "%,." + decimals + "f", Math.abs(value));
        return (value < 0 ? "-$" : "$") + body;
    }

    public static String formatPercentage(double ratio) {
        return String.format(Locale.US, "%.1f%%", ratio * 100);
    }

    public static String formatCreditScore(double score) {
        return String.valueOf(Math.round(score));
    }

    /** Formats any model attribute for display, using its kind. */
    public static String formatValue(String attribute, double value) {
        String kind = Config.FEATURE_KINDS.getOrDefault(attribute, "count");
        switch (kind) {
            case "money":
                return formatCurrency(value);
            case "ratio":
                return formatPercentage(value);
            case "score":
                return formatCreditScore(value);
            case "years":
                return String.format(Locale.US, "%.1f yrs", value);
            case "percent":
                return String.format(Locale.US, "%.2f%%", value);
            case "category":
                return Config.CATEGORICAL_FEATURES.get(attribute).get((int) value);
            default:
                return value == Math.floor(value) ? String.valueOf((long) value)
                        : String.format(Locale.US, "%,.2f", value);
        }
    }

    // ------------------------------------------------------------------ workflow

    /** Submits the applicant's form (SR-FR-1) and shows the outcome. */
    public ApplicationController.Result fillForm(Map<String, String> form) {
        ApplicationController.Result result = controller.processSubmission(form);
        lastResult = result;
        if (!result.ok) {
            Error(result.message, result.errors);
        } else {
            error = null;
            fieldErrors.clear();
            if (result.isApproved()) {
                List<String> lines = new ArrayList<>();
                result.limitFeedback.forEach(a -> lines.add(a.title + ": " + a.message));
                display(lines);
            } else {
                display(result.denialReport.recommendations);
            }
            if (window != null) {
                window.showResult(result);
            }
        }
        return result;
    }

    /** Shows the "refill form" error banner (Test Case 2.13). */
    public void Error(String errorMessage) {
        Error(errorMessage, new LinkedHashMap<>());
    }

    public void Error(String errorMessage, Map<String, String> errors) {
        this.error = errorMessage;
        this.fieldErrors = new LinkedHashMap<>(errors);
        if (window != null) {
            window.showFormErrors(errorMessage, errors);
        }
    }

    /** Stores the feedback lines that are rendered for the applicant. */
    public void display(List<String> feedbackLines) {
        this.feedback = new ArrayList<>(feedbackLines);
    }

    /** Opens the desktop window. */
    public void launch() {
        SwingUtilities.invokeLater(() -> {
            window = new CreditFlowWindow(this, controller);
            window.setVisible(true);
        });
    }

    // -------------------------------------------------------------------- access
    public String getError() {
        return error;
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }

    public List<String> getFeedback() {
        return feedback;
    }

    public ApplicationController.Result getLastResult() {
        return lastResult;
    }
}
