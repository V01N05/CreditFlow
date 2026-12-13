package creditflow;

import creditflow.ui.ApplicationGUI;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Testing document Section 2: Test Cases 2.12 - 2.13 (user-interface layer, headless). */
class GuiTest {

    @Test
    @DisplayName("2.12 Output formatting: $32,015.00, 3.5%, 570")
    void outputFormatting() {
        assertEquals("$32,015.00", ApplicationGUI.formatCurrency(32015));
        assertEquals("3.5%", ApplicationGUI.formatPercentage(0.035));
        assertEquals("570", ApplicationGUI.formatCreditScore(570));
        assertEquals("7.3 yrs", ApplicationGUI.formatValue("credit_history_years", 7.3));
        assertEquals("Student", ApplicationGUI.formatValue("occupation_status", 2));
        assertEquals("$2,100", ApplicationGUI.formatCurrency(2100, 0));
    }

    @Test
    @DisplayName("2.13 Error display shows 'refill form' and the field errors")
    void errorDisplay() {
        ApplicationGUI gui = new ApplicationGUI();
        gui.Error("refill form", Map.of("annual_income", "Annual income must be a number."));
        assertEquals("refill form", gui.getError());
        assertTrue(gui.getFieldErrors().containsKey("annual_income"));
        assertEquals("570", ApplicationGUI.formatCreditScore(570.0));
        gui.display(List.of("a", "b"));
        assertEquals(List.of("a", "b"), gui.getFeedback());
    }
}
