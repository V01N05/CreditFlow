import javax.swing.*;
import java.awt.*;
import java.util.*;
import java.util.List;

public class ApplicationGUI extends JFrame {
    private final ApplicationController controller;
    private final Map<String, JComponent> fields = new LinkedHashMap<>();
    private final JTextArea output = new JTextArea(12, 45);
    private final JLabel error = new JLabel(" ");
    private final JButton submit = new JButton("Check eligibility");

    public ApplicationGUI(ApplicationController controller) {
        super("CreditFlow | Credit Card Eligibility");
        this.controller = controller;
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        JPanel content = new JPanel(new BorderLayout(12, 12));
        content.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));
        JPanel inputs = new JPanel(new GridLayout(0, 2, 8, 8));
        for (String key : UserData.FORM_FIELDS) {
            JComponent field;
            if (UserData.isCategorical(key)) {
                JComboBox<String> choices = new JComboBox<>(UserData.categories(key).toArray(String[]::new));
                choices.setSelectedIndex(-1);
                field = choices;
            } else {
                field = new JTextField(14);
            }
            fields.put(key, field);
            inputs.add(new JLabel(key.replace('_', ' ')));
            inputs.add(field);
        }
        JPanel top = new JPanel(new BorderLayout(8, 8));
        top.add(new JLabel("Enter applicant information. Educational estimate only."), BorderLayout.NORTH);
        top.add(inputs, BorderLayout.CENTER);
        JPanel actions = new JPanel(new BorderLayout());
        actions.add(submit, BorderLayout.WEST);
        error.setForeground(Color.RED);
        actions.add(error, BorderLayout.CENTER);
        top.add(actions, BorderLayout.SOUTH);
        content.add(top, BorderLayout.NORTH);
        output.setEditable(false);
        output.setLineWrap(true);
        output.setWrapStyleWord(true);
        content.add(new JScrollPane(output), BorderLayout.CENTER);
        submit.addActionListener(event -> fillForm());
        setContentPane(content);
        pack();
        setLocationRelativeTo(null);
    }

    public void fillForm() {
        Map<String, String> form = new LinkedHashMap<>();
        fields.forEach((key, field) -> {
            if (field instanceof JTextField text) {
                form.put(key, text.getText());
            } else if (field instanceof JComboBox<?> choices) {
                form.put(key, Objects.toString(choices.getSelectedItem(), ""));
            }
        });
        error.setText(" ");
        output.setText("");
        submit.setEnabled(false);
        new SwingWorker<List<String>, Void>() {
            @Override
            protected List<String> doInBackground() {
                return controller.processSubmission(form);
            }

            @Override
            protected void done() {
                try {
                    display(get());
                } catch (Exception ex) {
                    Error("refill form: check all fields");
                } finally {
                    submit.setEnabled(true);
                }
            }
        }.execute();
    }

    public void display(List<String> feedback) {
        output.setText(String.join("\n\n", feedback));
        output.setCaretPosition(0);
    }

    public void Error(String errorMessage) {
        error.setText(errorMessage);
    }

    public static String formatCurrency(double value) {
        return String.format(Locale.US, "$%,.2f", value);
    }

    public static String formatPercentage(double value) {
        return String.format(Locale.US, "%.1f%%", value * 100);
    }

    public static String formatCreditScore(double value) {
        return String.format(Locale.US, "%.0f", value);
    }
}
