package creditflow.data;

import java.util.Map;

/** One approved applicant selected for comparison. */
public class Neighbor {
    private final String customerId;
    private final Map<String, Double> values;
    private double distance;
    private double creditLimit = Double.NaN;

    public Neighbor(String customerId, Map<String, Double> values, double distance) {
        this.customerId = customerId;
        this.values = values;
        this.distance = distance;
    }

    public String getCustomerId() {
        return customerId;
    }

    public Map<String, Double> getValues() {
        return values;
    }

    public double get(String attribute) {
        return values.get(attribute);
    }

    public double getDistance() {
        return distance;
    }

    public void setDistance(double distance) {
        this.distance = distance;
    }

    public double getCreditLimit() {
        return creditLimit;
    }

    public void setCreditLimit(double creditLimit) {
        this.creditLimit = creditLimit;
    }
}
