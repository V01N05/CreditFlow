package creditflow;

import creditflow.data.ImputationErrorException;
import creditflow.data.ReferenceData;
import creditflow.logic.ApplicationController;
import creditflow.logic.CreditLimitGenerator;
import creditflow.logic.FeedbackGenerator;
import creditflow.model.Metrics;
import creditflow.model.ModelTrainer;
import creditflow.model.RandomForest;
import creditflow.ui.ApplicationGUI;

import javax.swing.UIManager;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * CreditFlow entry point.
 *
 * <pre>
 *   java -cp build/classes creditflow.Main               open the desktop app
 *   java -cp build/classes creditflow.Main --train       retrain (SR-FR-0) and save the model
 *   java -cp build/classes creditflow.Main --evaluate    print the saved model's validation report
 * </pre>
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) throws Exception {
        Path data = Config.dataPath();
        Path model = Config.modelPath();
        int trees = Config.N_TREES;
        String mode = "gui";
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--train":
                    mode = "train";
                    break;
                case "--evaluate":
                    mode = "evaluate";
                    break;
                case "--data":
                    data = Paths.get(args[++i]);
                    break;
                case "--model":
                    model = Paths.get(args[++i]);
                    break;
                case "--trees":
                    trees = Integer.parseInt(args[++i]);
                    break;
                default:
                    System.out.println("Unknown option: " + args[i]);
                    System.out.println("Usage: creditflow.Main [--train [--trees N] [--data CSV]] [--evaluate]");
                    System.exit(2);
            }
        }

        switch (mode) {
            case "train":
                System.exit(train(data, model, trees) ? 0 : 1);
                break;
            case "evaluate":
                RandomForest forest = RandomForest.load(model);
                System.out.println("Model: " + model);
                System.out.println("Trees: " + forest.getTrees().size() + ", nodes: " + forest.totalNodes());
                System.out.println("Validation -> " + forest.getValidation());
                break;
            default:
                launchGui(data, model);
        }
    }

    static boolean train(Path data, Path model, int trees) throws IOException {
        try {
            RandomForest forest = ModelTrainer.trainModel(data, model, trees, true, (done, total) -> {
                int width = 30;
                int filled = width * done / total;
                System.out.print("\r  building trees [" + "#".repeat(filled) + " ".repeat(width - filled) + "] "
                        + done + "/" + total);
                if (done.equals(total)) {
                    System.out.println();
                }
            }, System.out::println);
            Metrics m = forest.getValidation();
            System.out.printf("NFR-01 accuracy target (>= 90%%): %.2f%% -> %s%n", m.accuracy() * 100,
                    m.accuracy() >= 0.90 ? "PASS" : "BELOW TARGET");
            return true;
        } catch (ImputationErrorException e) {
            System.out.println("Training aborted: " + e.getMessage());
            System.out.println("The existing saved model was not modified.");
            return false;
        }
    }

    static void launchGui(Path data, Path model) throws Exception {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("apple.awt.application.name", "CreditFlow");
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // default look and feel is fine
        }
        if (!Files.exists(model)) {
            System.out.println("No saved model found - training once (SR-FR-0)...");
            if (!train(data, model, Config.N_TREES)) {
                return;
            }
        }
        RandomForest forest = RandomForest.load(model);
        ReferenceData reference = ReferenceData.fromCsv(data);
        ApplicationController controller = new ApplicationController(forest,
                new CreditLimitGenerator(reference), new FeedbackGenerator(reference));
        new ApplicationGUI(controller).launch();
    }
}
