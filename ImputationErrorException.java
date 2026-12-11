public class ImputationErrorException extends IllegalArgumentException {
    public ImputationErrorException(String attribute) {
        super("IMPUTATION_ERROR: " + attribute);
    }
}
