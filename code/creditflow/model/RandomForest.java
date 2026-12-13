package creditflow.model;

import creditflow.Config;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.BiConsumer;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Random Forest: bootstrap training, majority voting, validation and
 * persistence (SR-FR-0 Phases 2, 5, 6, 7).
 */
public class RandomForest {

    private final int nTrees;
    private final long seed;
    private final List<String> features;
    private final List<DecisionNode> trees = new ArrayList<>();
    private Map<String, Double> medians = new LinkedHashMap<>();
    private Map<String, String> metadata = new LinkedHashMap<>();
    private Metrics validation;

    public RandomForest(int nTrees, long seed, List<String> features) {
        this.nTrees = nTrees;
        this.seed = seed;
        this.features = List.copyOf(features);
    }

    public RandomForest() {
        this(Config.N_TREES, Config.RANDOM_SEED, Config.FEATURES);
    }

    // ------------------------------------------------------------------ training

    /**
     * createRandomForest(): each tree gets N records drawn with replacement. One
     * seeded generator advances through bootstrap sampling and feature selection.
     */
    public RandomForest train(double[][] x, int[] y, BiConsumer<Integer, Integer> progress) {
        Random rng = new Random(seed);
        int n = x.length;
        trees.clear();
        for (int t = 0; t < nTrees; t++) {
            double[][] bx = new double[n][];
            int[] by = new int[n];
            for (int j = 0; j < n; j++) {
                int r = rng.nextInt(n);    // random_integer(0, N - 1)
                bx[j] = x[r];
                by[j] = y[r];
            }
            DecisionTree tree = new DecisionTree(rng, features,
                    (int) Math.floor(Math.sqrt(features.size())));
            tree.fit(bx, by);
            trees.add(tree.getRoot());
            if (progress != null) {
                progress.accept(t + 1, nTrees);
            }
        }
        return this;
    }

    public RandomForest train(double[][] x, int[] y) {
        return train(x, y, null);
    }

    // ---------------------------------------------------------------- prediction

    /** Approved only when approved_votes &gt; half the trees; a tie is Denied (0). */
    public static int countClassifications(List<Integer> votes) {
        int approved = 0;
        for (int v : votes) {
            approved += v;
        }
        return approved * 2 > votes.size() ? DecisionNode.APPROVED : DecisionNode.DENIED;
    }

    public static int countClassifications(int[] votes) {
        List<Integer> list = new ArrayList<>(votes.length);
        for (int v : votes) {
            list.add(v);
        }
        return countClassifications(list);
    }

    public List<Integer> getVotes(Map<String, Double> form) {
        List<Integer> votes = new ArrayList<>(trees.size());
        for (DecisionNode tree : trees) {
            votes.add(tree.evaluate(form));
        }
        return votes;
    }

    public int getPrediction(Map<String, Double> form) {
        return countClassifications(getVotes(form));
    }

    public int approvedVotes(double[] row) {
        int votes = 0;
        for (DecisionNode tree : trees) {
            votes += tree.evaluateRow(row);
        }
        return votes;
    }

    public int[] predictBatch(double[][] x) {
        int[] out = new int[x.length];
        for (int i = 0; i < x.length; i++) {
            out[i] = approvedVotes(x[i]) * 2 > trees.size() ? 1 : 0;
        }
        return out;
    }

    // ---------------------------------------------------------------- validation
    public Metrics validateModel(double[][] x, int[] y) {
        validation = Metrics.compute(y, predictBatch(x));
        return validation;
    }

    // --------------------------------------------------------------- persistence

    /** Writes atomically so a failed run never overwrites an existing model. */
    public Path save(Path path) throws IOException {
        Files.createDirectories(path.toAbsolutePath().getParent());
        Path tmp = Files.createTempFile(path.toAbsolutePath().getParent(), "model", ".tmp");
        try {
            try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(
                    new GZIPOutputStream(Files.newOutputStream(tmp)), StandardCharsets.UTF_8))) {
                w.write("CREDITFLOW-RANDOM-FOREST 1\n");
                w.write("config\tn_trees=" + nTrees + "\tseed=" + seed + "\tmax_depth=" + Config.MAX_DEPTH
                        + "\tfeatures_per_node=" + (int) Math.floor(Math.sqrt(features.size()))
                        + "\tmin_split=" + Config.MIN_RECORDS_TO_SPLIT
                        + "\tmin_child=" + Config.MIN_RECORDS_PER_CHILD + "\n");
                w.write("features\t" + String.join(",", features) + "\n");
                w.write("medians" + kv(medians) + "\n");
                w.write("metadata" + kv(metadata) + "\n");
                if (validation != null) {
                    w.write("validation\t" + validation.tp + "\t" + validation.tn + "\t"
                            + validation.fp + "\t" + validation.fn + "\n");
                }
                for (DecisionNode tree : trees) {
                    w.write("tree\t" + tree.serialize() + "\n");
                }
            }
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(tmp);
        }
        return path;
    }

    public static RandomForest load(Path path) throws IOException {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(
                new GZIPInputStream(Files.newInputStream(path)), StandardCharsets.UTF_8))) {
            String header = r.readLine();
            if (header == null || !header.startsWith("CREDITFLOW-RANDOM-FOREST")) {
                throw new IOException("Not a CreditFlow model file: " + path);
            }
            Map<String, String> config = new LinkedHashMap<>();
            List<String> features = Config.FEATURES;
            Map<String, Double> medians = new LinkedHashMap<>();
            Map<String, String> metadata = new LinkedHashMap<>();
            Metrics validation = null;
            List<String> treeLines = new ArrayList<>();
            String line;
            while ((line = r.readLine()) != null) {
                String[] parts = line.split("\t");
                switch (parts[0]) {
                    case "config":
                        config = parseKv(parts);
                        break;
                    case "features":
                        features = Arrays.asList(parts[1].split(","));
                        break;
                    case "medians":
                        parseKv(parts).forEach((k, v) -> medians.put(k, Double.parseDouble(v)));
                        break;
                    case "metadata":
                        metadata = parseKv(parts);
                        break;
                    case "validation":
                        validation = new Metrics(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]),
                                Integer.parseInt(parts[3]), Integer.parseInt(parts[4]));
                        break;
                    case "tree":
                        treeLines.add(parts[1]);
                        break;
                    default:
                        break;
                }
            }
            RandomForest forest = new RandomForest(
                    Integer.parseInt(config.getOrDefault("n_trees", String.valueOf(treeLines.size()))),
                    Long.parseLong(config.getOrDefault("seed", "42")), features);
            for (String t : treeLines) {
                forest.trees.add(DecisionNode.deserialize(t, forest.features));
            }
            forest.medians = medians;
            forest.metadata = metadata;
            forest.validation = validation;
            return forest;
        }
    }

    private static String kv(Map<String, ?> map) {
        StringBuilder sb = new StringBuilder();
        map.forEach((k, v) -> sb.append('\t').append(k).append('=').append(v));
        return sb.toString();
    }

    private static Map<String, String> parseKv(String[] parts) {
        Map<String, String> out = new LinkedHashMap<>();
        for (int i = 1; i < parts.length; i++) {
            int eq = parts[i].indexOf('=');
            if (eq > 0) {
                out.put(parts[i].substring(0, eq), parts[i].substring(eq + 1));
            }
        }
        return out;
    }

    // -------------------------------------------------------------------- access
    public List<DecisionNode> getTrees() {
        return trees;
    }

    public List<String> getFeatures() {
        return features;
    }

    public Map<String, Double> getMedians() {
        return medians;
    }

    public void setMedians(Map<String, Double> medians) {
        this.medians = new LinkedHashMap<>(medians);
    }

    public Map<String, String> getMetadata() {
        return metadata;
    }

    public Metrics getValidation() {
        return validation;
    }

    public int totalNodes() {
        int total = 0;
        for (DecisionNode t : trees) {
            total += t.count();
        }
        return total;
    }
}
