import java.nio.file.*;
import javax.swing.SwingUtilities;

public class Main {
    public static void main(String[] args) throws Exception {
        DataSet data = new DataSet();
        if (args.length > 0 && args[0].equals("--train")) {
            String csv = args.length > 1 ? args[1] : "data/Credit_Card_Only_2025.csv";
            boolean all = args.length > 2 && args[2].equals("--all-features");
            RandomForest forest = new RandomForest(all);
            forest.generateForest(csv);
            data.saveTrainedModel(forest, "creditflow.model");
            Files.writeString(Path.of("results.txt"), forest.report());
            System.out.print(forest.report());
            return;
        }
        if (!Files.exists(Path.of("creditflow.model"))) {
            System.err.println("Train first: java -cp out Main --train");
            return;
        }
        RandomForest forest = data.loadTrainedModel("creditflow.model");
        if (args.length > 0 && args[0].equals("--evaluate")) {
            System.out.print(forest.report());
            return;
        }
        SwingUtilities.invokeLater(() -> new ApplicationGUI(new ApplicationController(forest)).setVisible(true));
    }
}
