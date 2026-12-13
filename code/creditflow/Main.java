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
                if (relaunchWithLinuxDisplayFixes(args)) {
                    return;
                }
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

    /**
     * On Linux, Java windows can stay blank inside containers (X shared memory is
     * unavailable), under some window managers, or with the XRender pipeline. The
     * fixes for the first two are environment variables, which a running JVM cannot
     * set for itself, so the GUI restarts once in a child JVM with all of them set.
     *
     * @return true if a child process ran the app (the caller should just return)
     */
    static boolean relaunchWithLinuxDisplayFixes(String[] args) {
        boolean linux = System.getProperty("os.name", "").toLowerCase().contains("linux");
        boolean forced = Boolean.getBoolean("creditflow.forceRelaunch");
        if ((!linux && !forced) || Boolean.getBoolean("creditflow.relaunched")
                || "1".equals(System.getenv("CREDITFLOW_NO_RELAUNCH"))) {
            return false;
        }
        try {
            String javaBin = ProcessHandle.current().info().command()
                    .orElse(Paths.get(System.getProperty("java.home"), "bin", "java").toString());
            java.util.List<String> cmd = new java.util.ArrayList<>();
            cmd.add(javaBin);
            cmd.add("-Dcreditflow.relaunched=true");
            cmd.add("-Dsun.java2d.xrender=false");
            cmd.add("-Dsun.java2d.opengl=false");
            cmd.add("-cp");
            cmd.add(System.getProperty("java.class.path"));
            cmd.add(Main.class.getName());
            cmd.addAll(java.util.Arrays.asList(args));
            ProcessBuilder pb = new ProcessBuilder(cmd).inheritIO();
            pb.environment().put("NO_AWT_MITSHM", "1");
            pb.environment().put("NO_J2D_MITSHM", "1");
            pb.environment().put("_JAVA_AWT_WM_NONREPARENTING", "1");
            int code = pb.start().waitFor();
            System.exit(code);
            return true;
        } catch (Exception e) {
            System.err.println("Could not restart with display fixes (" + e + "); starting normally.");
            return false;
        }
    }

    static void launchGui(Path data, Path model) {
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("apple.awt.application.name", "CreditFlow");
        if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
            // Direct3D drawing leaves Swing windows blank on some graphics drivers and
            // virtual machines; the software pipeline works everywhere.
            System.setProperty("sun.java2d.d3d", "false");
            System.setProperty("sun.java2d.noddraw", "true");
        }
        // The packaged app has no console, so any error must be shown and logged.
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> reportFatal(error));
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // default look and feel is fine
        }
        try {
            if (!Files.exists(model)) {
                System.out.println("No saved model found - training once (SR-FR-0)...");
                if (!train(data, model, Config.N_TREES)) {
                    throw new IllegalStateException("Training failed; see the console output.");
                }
            }
            if (!Files.exists(data)) {
                throw new IllegalStateException("Dataset not found: " + data
                        + "\nKeep the data and models folders next to the program.");
            }
            RandomForest forest = RandomForest.load(model);
            ReferenceData reference = ReferenceData.fromCsv(data);
            ApplicationController controller = new ApplicationController(forest,
                    new CreditLimitGenerator(reference), new FeedbackGenerator(reference));
            new ApplicationGUI(controller).launch();
        } catch (Throwable error) {
            reportFatal(error);
        }
    }

    /** Writes the error to CreditFlow-error.log in the user's home folder and shows it. */
    static void reportFatal(Throwable error) {
        error.printStackTrace();
        Path log = Paths.get(System.getProperty("user.home"), "CreditFlow-error.log");
        try {
            java.io.StringWriter text = new java.io.StringWriter();
            error.printStackTrace(new java.io.PrintWriter(text));
            Files.writeString(log, "CreditFlow error\n"
                    + "Java " + System.getProperty("java.version") + " on " + System.getProperty("os.name")
                    + " " + System.getProperty("os.arch") + "\n"
                    + "Working folder: " + Paths.get("").toAbsolutePath() + "\n"
                    + "Project folder: " + Config.projectRoot() + "\n\n" + text);
        } catch (Exception ignored) {
            // best effort
        }
        if (!java.awt.GraphicsEnvironment.isHeadless()) {
            javax.swing.JOptionPane.showMessageDialog(null,
                    "CreditFlow could not start:\n" + error + "\n\nDetails were saved to:\n" + log,
                    "CreditFlow", javax.swing.JOptionPane.ERROR_MESSAGE);
        }
        System.exit(1);
    }
}
