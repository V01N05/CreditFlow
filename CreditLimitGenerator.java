import java.util.Map;

public class CreditLimitGenerator {
    public double clamp(double value, double min_val, double max_val) {
        return Math.max(min_val, Math.min(max_val, value));
    }

    public double genCreditLimit(int prediction, Map<String, ?> form) {
        if (prediction != 1) {
            throw new IllegalArgumentException("Credit limit requires approved prediction");
        }
        return calculateCreditLimit(form);
    }

    public double calculateCreditLimit(Map<String, ?> form) {
        double income = DataTable.number(form, "annual_income");
        double score = DataTable.number(form, "credit_score");
        double dti = DataTable.number(form, "debt_to_income_ratio");
        double savings = DataTable.number(form, "savings_assets");
        double defaults = DataTable.number(form, "defaults_on_file");
        double delinquencies = DataTable.number(form, "delinquencies_last_2yrs");
        double derogatory = DataTable.number(form, "derogatory_marks");
        double score_factor = clamp((score - 300) / 550, 0.40, 1.00);
        double debt_factor = clamp(1 - dti, 0.50, 1.00);
        double history_factor = clamp(1 - 0.15 * defaults - 0.05 * delinquencies - 0.10 * derogatory, 0.50, 1.00);
        double raw_limit = 0.20 * income * score_factor * debt_factor * history_factor + 0.05 * savings;
        double ceiling = Math.max(500, Math.min(30000, 0.35 * income));
        return Math.round(clamp(raw_limit, 500, ceiling) / 100) * 100;
    }

    public boolean compareLimits(Map<String, ?> case_record, double credit_limit) {
        return calculateCreditLimit(case_record) > credit_limit;
    }
}
