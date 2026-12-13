package creditflow;

import creditflow.data.DataSet;
import creditflow.data.DataTable;
import creditflow.data.ImputationErrorException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.FileNotFoundException;
import java.util.List;

import static creditflow.TestSupport.row;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Testing document Section 2: Test Cases 2.0 - 2.3 (DataSet and DataTable). */
class DataLayerTest {

    @Test
    @DisplayName("2.0 DataSet reads the valid file: 22,455 rows and 20 columns")
    void datasetReadsValidFile() throws Exception {
        DataTable table = new DataSet().readFile(Config.dataPath().toString());
        assertEquals(22455, table.getRows().size());
        assertEquals(20, table.getColumns().size());
    }

    @Test
    @DisplayName("2.1 A missing file raises a controlled FileNotFoundException")
    void missingFileRaisesControlledException() {
        assertThrows(FileNotFoundException.class, () -> new DataSet().readFile("Missing_File.csv"));
    }

    @Test
    @DisplayName("2.2 Imputation uses the median of approved training records only")
    void imputationUsesApprovedRecordsOnly() {
        DataTable train = new DataTable(List.of(
                row("credit_score", 680, "loan_status", 1),
                row("credit_score", 720, "loan_status", 1),
                row("credit_score", null, "loan_status", 1),
                row("credit_score", 400, "loan_status", 0)));
        DataTable test = new DataTable(List.of(row("credit_score", null, "loan_status", 0)));

        DataTable.Imputed imputed = DataTable.imputeMissingValues(train, test);

        assertEquals(700.0, imputed.medians.get("credit_score"), 1e-9);           // median of {680, 720}
        assertEquals(700.0, DataTable.asDouble(imputed.training.getRow(2).get("credit_score")), 0.001);
        assertEquals(700.0, DataTable.asDouble(imputed.testing.getRow(0).get("credit_score")), 0.001);
        assertEquals(400.0, DataTable.asDouble(imputed.training.getRow(3).get("credit_score")), 0.0);
        assertNull(train.getRow(2).get("credit_score"), "input tables must not be mutated");
    }

    @Test
    @DisplayName("2.3 No approved values for a feature raises IMPUTATION_ERROR")
    void imputationErrorWhenNoApprovedValues() {
        DataTable train = new DataTable(List.of(
                row("annual_income", null, "loan_status", 1),
                row("annual_income", null, "loan_status", 1),
                row("annual_income", 50000, "loan_status", 0)));   // denied values must not be used
        DataTable test = new DataTable(List.of(row("annual_income", null, "loan_status", 1)));

        ImputationErrorException e = assertThrows(ImputationErrorException.class,
                () -> DataTable.imputeMissingValues(train, test));
        assertTrue(e.getMessage().contains("IMPUTATION_ERROR"));
    }

    @Test
    @DisplayName("Stratified split keeps 17,964 training and 4,491 testing records")
    void stratifiedSplitSizes() throws Exception {
        DataTable table = new DataSet().loadTrainingTable();
        DataTable[] split = table.stratifiedSplit();
        assertEquals(17964, split[0].size());
        assertEquals(4491, split[1].size());
        int approvedTest = 0;
        for (int y : split[1].labels(Config.TARGET)) {
            approvedTest += y;
        }
        assertEquals(2754, approvedTest);
    }
}
