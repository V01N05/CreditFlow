package creditflow.data;

import creditflow.Config;

import java.io.BufferedReader;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Database layer: loads the historical credit approval dataset from disk.
 */
public class DataSet {

    private final Path path;

    public DataSet() {
        this(Config.dataPath());
    }

    public DataSet(Path path) {
        this.path = path;
    }

    /** Reads the configured dataset path. */
    public DataTable readFile() throws IOException {
        return readFile(path.toString());
    }

    /**
     * Loads a CSV file into a DataTable (simple, unquoted CSV as supplied).
     *
     * @throws FileNotFoundException when the path does not exist (SR-FR-3 Exception Case 2)
     */
    public DataTable readFile(String csvFilePath) throws IOException {
        Path file = Paths.get(csvFilePath);
        if (!file.isAbsolute() && !Files.exists(file)) {
            Path underRoot = Config.projectRoot().resolve(csvFilePath);
            if (Files.exists(underRoot)) {
                file = underRoot;
            }
        }
        if (!Files.isRegularFile(file)) {
            throw new FileNotFoundException("Dataset file not found: " + csvFilePath);
        }
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String header = reader.readLine();
            if (header == null) {
                return new DataTable(new ArrayList<>(), List.of());
            }
            List<String> columns = Arrays.asList(stripBom(header).split(",", -1));
            for (int i = 0; i < columns.size(); i++) {
                columns.set(i, columns.get(i).trim());
            }
            List<Map<String, Object>> rows = new ArrayList<>();
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                String[] cells = line.split(",", -1);
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 0; i < columns.size(); i++) {
                    String col = columns.get(i);
                    String raw = i < cells.length ? cells[i] : null;
                    if (col.equals(Config.ID_COLUMN) || col.equals(Config.PRODUCT_COLUMN)) {
                        row.put(col, raw == null ? null : raw.trim());
                    } else {
                        row.put(col, parseValue(raw));
                    }
                }
                rows.add(row);
            }
            return new DataTable(rows, columns);
        }
    }

    /** SR-FR-0 Steps 1-4: read, filter to credit cards, keep model columns, validate. */
    public DataTable loadTrainingTable() throws IOException {
        DataTable table = readFile().filterProductType();
        List<String> keep = new ArrayList<>(Config.FEATURES);
        keep.add(Config.TARGET);
        table = table.selectColumns(keep).validate(Config.FEATURES, Config.TARGET);
        if (table.size() < 10) {
            throw new IllegalStateException("Not enough valid credit card records to train.");
        }
        return table;
    }

    /** Converts one CSV cell to Double, String, or null (missing). */
    static Object parseValue(String raw) {
        if (raw == null) {
            return null;
        }
        String text = raw.trim();
        if (text.isEmpty() || text.equalsIgnoreCase("na") || text.equalsIgnoreCase("nan")
                || text.equalsIgnoreCase("null") || text.equalsIgnoreCase("none")) {
            return null;
        }
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return text;
        }
    }

    private static String stripBom(String s) {
        return s.startsWith("\uFEFF") ? s.substring(1) : s;
    }
}
