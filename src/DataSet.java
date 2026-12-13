import java.io.*;
import java.nio.file.*;
import java.util.*;

/** CSV access and offline model persistence. */
public class DataSet {
    public DataTable readFile(String csv_file_path) throws IOException {
        try (BufferedReader reader = new BufferedReader(new FileReader(csv_file_path))) {
            String header = reader.readLine();
            if (header == null) {
                throw new IOException("Empty dataset");
            }
            List<String> columns = Arrays.asList(header.split(",", -1));
            List<Map<String, Object>> rows = new ArrayList<>();
            String line;
            while ((line = reader.readLine()) != null) {
                String[] values = line.split(",", -1);
                if (values.length != columns.size()) {
                    throw new IOException("Malformed CSV row");
                }
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 0; i < values.length; i++) {
                    String value = values[i].trim();
                    Object parsed = value;
                    try {
                        double number = Double.parseDouble(value);
                        parsed = Double.isFinite(number) ? number : null;
                    } catch (NumberFormatException ignored) {
                        if (value.isEmpty() || value.equalsIgnoreCase("null") || value.equalsIgnoreCase("NA")) {
                            parsed = null;
                        }
                    }
                    row.put(columns.get(i), parsed);
                }
                rows.add(row);
            }
            return new DataTable(rows, columns);
        }
    }

    public void saveTrainedModel(RandomForest forest, String model_path) throws IOException {
        Path target = Path.of(model_path).toAbsolutePath();
        Path temp = Files.createTempFile(target.getParent(), "creditflow-", ".tmp");
        try {
            try (ObjectOutputStream output = new ObjectOutputStream(Files.newOutputStream(temp))) {
                output.writeObject(forest);
            }
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public RandomForest loadTrainedModel(String model_path) throws IOException, ClassNotFoundException {
        try (ObjectInputStream input = new ObjectInputStream(Files.newInputStream(Path.of(model_path)))) {
            return (RandomForest) input.readObject();
        }
    }
}
