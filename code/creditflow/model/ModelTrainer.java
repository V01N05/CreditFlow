package creditflow.model;

import creditflow.Config;
import creditflow.data.DataSet;
import creditflow.data.DataTable;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** End-to-end SR-FR-0 training pipeline (offline / maintenance step). */
public final class ModelTrainer {

    private ModelTrainer() {
    }

    public static RandomForest trainModel(Path csvPath, Path modelPath, int nTrees, boolean save,
                                          BiConsumer<Integer, Integer> progress,
                                          Consumer<String> log) throws IOException {
        long started = System.nanoTime();

        // Phase 1 -- load, filter, validate.
        DataTable table = new DataSet(csvPath).loadTrainingTable();
        log.accept(String.format("Loaded %,d valid credit card records", table.size()));

        // Step 5 -- stratified 80/20 split (seed 42).
        DataTable[] split = table.stratifiedSplit();
        log.accept(String.format("Split: %,d training / %,d testing", split[0].size(), split[1].size()));

        // Step 6 -- approved-case median imputation (throws ImputationErrorException).
        DataTable.Imputed imputed = DataTable.imputeMissingValues(split[0], split[1]);

        double[][] xTrain = imputed.training.toMatrix(Config.FEATURES);
        int[] yTrain = imputed.training.labels(Config.TARGET);
        double[][] xTest = imputed.testing.toMatrix(Config.FEATURES);
        int[] yTest = imputed.testing.labels(Config.TARGET);

        // Phases 2-5 -- build the forest.
        RandomForest forest = new RandomForest(nTrees, Config.RANDOM_SEED, Config.FEATURES);
        forest.setMedians(imputed.medians);
        forest.train(xTrain, yTrain, progress);

        // Phase 6 -- validation on the untouched testing subset.
        Metrics metrics = forest.validateModel(xTest, yTest);
        double approvedRate = 0;
        for (int v : yTrain) {
            approvedRate += v;
        }
        approvedRate /= yTrain.length;
        double seconds = (System.nanoTime() - started) / 1e9;

        forest.getMetadata().put("trained_at",
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
        forest.getMetadata().put("training_seconds", String.format("%.1f", seconds));
        forest.getMetadata().put("n_train", String.valueOf(xTrain.length));
        forest.getMetadata().put("n_test", String.valueOf(xTest.length));
        forest.getMetadata().put("n_total", String.valueOf(table.size()));
        forest.getMetadata().put("approved_rate", String.valueOf(approvedRate));
        forest.getMetadata().put("total_nodes", String.valueOf(forest.totalNodes()));
        log.accept("Validation -> " + metrics);

        // Phase 7 -- persist.
        if (save) {
            forest.save(modelPath);
            log.accept("Model saved to " + modelPath);
        }
        return forest;
    }

    public static RandomForest trainModel(Path csvPath, Path modelPath) throws IOException {
        return trainModel(csvPath, modelPath, Config.N_TREES, true, null, System.out::println);
    }
}
