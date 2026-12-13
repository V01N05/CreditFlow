package creditflow.data;

/**
 * Raised when a feature has no valid values among approved training records
 * (SR-FR-0, Step 6.6 -- IMPUTATION_ERROR).
 */
public class ImputationErrorException extends RuntimeException {
    public ImputationErrorException(String message) {
        super(message);
    }
}
