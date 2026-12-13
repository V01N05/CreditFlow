package creditflow.model;

/** Validation report with Approved (1) as the positive class (SR-FR-0 Step 28). */
public class Metrics {
    public final int tp;
    public final int tn;
    public final int fp;
    public final int fn;

    public Metrics(int tp, int tn, int fp, int fn) {
        this.tp = tp;
        this.tn = tn;
        this.fp = fp;
        this.fn = fn;
    }

    public static Metrics compute(int[] actual, int[] predicted) {
        int tp = 0, tn = 0, fp = 0, fn = 0;
        for (int i = 0; i < actual.length; i++) {
            if (actual[i] == 1 && predicted[i] == 1) tp++;
            else if (actual[i] == 0 && predicted[i] == 0) tn++;
            else if (actual[i] == 0) fp++;
            else fn++;
        }
        return new Metrics(tp, tn, fp, fn);
    }

    public int total() {
        return tp + tn + fp + fn;
    }

    public int correct() {
        return tp + tn;
    }

    public double accuracy() {
        return total() == 0 ? 0 : (double) correct() / total();
    }

    public double precision() {
        return tp + fp == 0 ? 0 : (double) tp / (tp + fp);
    }

    public double recall() {
        return tp + fn == 0 ? 0 : (double) tp / (tp + fn);
    }

    public double f1() {
        double p = precision();
        double r = recall();
        return p + r == 0 ? 0 : 2 * p * r / (p + r);
    }

    @Override
    public String toString() {
        return String.format("accuracy %.4f | precision %.4f | recall %.4f | F1 %.4f | TP %d TN %d FP %d FN %d",
                accuracy(), precision(), recall(), f1(), tp, tn, fp, fn);
    }
}
