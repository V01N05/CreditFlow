package creditflow.data;

import creditflow.Config;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Approved credit-card records used for nearest-neighbour comparisons
 * (SR-FR-2 Step 6 and SR-FR-3 Step 2). Raw records stay in this layer; only a
 * selected neighbour's comparison values are returned.
 */
public class ReferenceData {

    public enum Status { OK, EMPTY, UNAVAILABLE }

    public static final List<String> SIMILARITY_ATTRIBUTES =
            new ArrayList<>(Config.SIMILARITY_SCALES.keySet());

    private Status status;
    private final List<String> ids = new ArrayList<>();
    private final List<double[]> values = new ArrayList<>();

    private ReferenceData(Status status) {
        this.status = status;
    }

    public static ReferenceData unavailable() {
        return new ReferenceData(Status.UNAVAILABLE);
    }

    /** Case 2: an unreadable file gives an UNAVAILABLE reference set. */
    public static ReferenceData fromCsv(Path path) {
        try {
            return fromTable(new DataSet(path).readFile());
        } catch (IOException | RuntimeException e) {
            return unavailable();
        }
    }

    public static ReferenceData fromTable(DataTable table) {
        List<String> required = new ArrayList<>(SIMILARITY_ATTRIBUTES);
        required.add(Config.TARGET);
        required.add(Config.ID_COLUMN);
        if (!table.getColumns().containsAll(required)) {
            return unavailable();
        }
        ReferenceData ref = new ReferenceData(Status.OK);
        DataTable approved = table.filterProductType().filterRows(r ->
                r.get(Config.TARGET) instanceof Number
                        && ((Number) r.get(Config.TARGET)).doubleValue() == 1.0);
        for (Map<String, Object> row : approved.getRows()) {
            double[] v = new double[SIMILARITY_ATTRIBUTES.size()];
            boolean valid = true;
            for (int j = 0; j < v.length; j++) {
                Object o = row.get(SIMILARITY_ATTRIBUTES.get(j));
                if (DataTable.isMissing(o) || !(o instanceof Number)) {
                    valid = false; // never compute a distance from invalid data
                    break;
                }
                v[j] = ((Number) o).doubleValue();
            }
            if (valid) {
                ref.ids.add(String.valueOf(row.get(Config.ID_COLUMN)));
                ref.values.add(v);
            }
        }
        if (ref.ids.isEmpty()) {
            ref.status = Status.EMPTY; // Case 1
        }
        return ref;
    }

    public static ReferenceData fromRecords(List<Map<String, Object>> records) {
        if (records.isEmpty()) {
            return new ReferenceData(Status.EMPTY);
        }
        return fromTable(new DataTable(records));
    }

    public Status getStatus() {
        return status;
    }

    public int size() {
        return ids.size();
    }

    public String id(int i) {
        return ids.get(i);
    }

    /** Values of record i keyed by attribute name. */
    public Map<String, Double> record(int i) {
        Map<String, Double> rec = new LinkedHashMap<>();
        double[] v = values.get(i);
        for (int j = 0; j < v.length; j++) {
            rec.put(SIMILARITY_ATTRIBUTES.get(j), v[j]);
        }
        return rec;
    }

    /** SR-FR-3 similarity distance from every approved record. */
    public double[] distances(Map<String, Double> form) {
        int k = SIMILARITY_ATTRIBUTES.size();
        double[] applicant = new double[k];
        double[] scales = new double[k];
        for (int j = 0; j < k; j++) {
            String a = SIMILARITY_ATTRIBUTES.get(j);
            applicant[j] = form.get(a);
            scales[j] = Config.SIMILARITY_SCALES.get(a);
        }
        double[] out = new double[ids.size()];
        for (int i = 0; i < out.length; i++) {
            double[] v = values.get(i);
            double sum = 0;
            for (int j = 0; j < k; j++) {
                sum += Math.min(1.0, Math.abs(applicant[j] - v[j]) / scales[j]);
            }
            out[i] = sum / k;
        }
        return out;
    }

    /**
     * Closest approved record; ties go to the lexicographically smallest
     * customer_id. Only records with {@code allowed[i] == true} are considered
     * when a mask is given. Returns null when no record qualifies.
     */
    public Neighbor nearest(Map<String, Double> form, boolean[] allowed) {
        if (ids.isEmpty()) {
            return null;
        }
        double[] d = distances(form);
        int best = -1;
        for (int i = 0; i < d.length; i++) {
            if (allowed != null && !allowed[i]) {
                continue;
            }
            if (best < 0 || d[i] < d[best] - 1e-12
                    || (Math.abs(d[i] - d[best]) <= 1e-12 && ids.get(i).compareTo(ids.get(best)) < 0)) {
                best = i;
            }
        }
        if (best < 0) {
            return null;
        }
        return new Neighbor(ids.get(best), record(best), d[best]);
    }

    public Neighbor nearest(Map<String, Double> form) {
        return nearest(form, null);
    }
}
