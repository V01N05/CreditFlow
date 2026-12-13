package creditflow.ui;

import creditflow.Config;
import creditflow.ui.Components.FieldBox;
import creditflow.ui.Components.HintField;
import creditflow.ui.Components.PillButton;
import creditflow.ui.Components.RoundedPanel;
import creditflow.ui.Components.Segmented;
import creditflow.ui.Components.Style;

import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import static creditflow.ui.Components.label;
import static creditflow.ui.Components.pad;
import static creditflow.ui.Layouts.text;

/** The application form screen (SR-FR-1 input). */
class FormPanel extends Components.Page {

    static final Map<String, Map<String, String>> SAMPLES = new LinkedHashMap<>();

    static {
        Map<String, String> strong = new LinkedHashMap<>();
        strong.put("age", "34");
        strong.put("occupation_status", "Employed");
        strong.put("years_employed", "8");
        strong.put("annual_income", "85000");
        strong.put("savings_assets", "15000");
        strong.put("current_debt", "12000");
        strong.put("credit_score", "745");
        strong.put("credit_history_years", "10");
        strong.put("defaults_on_file", "0");
        strong.put("delinquencies_last_2yrs", "0");
        strong.put("derogatory_marks", "0");
        strong.put("loan_amount", "5000");
        strong.put("loan_intent", "Personal");
        SAMPLES.put("strong", strong);

        // CUST100005 from the dataset (denied).
        Map<String, String> risky = new LinkedHashMap<>();
        risky.put("age", "32");
        risky.put("occupation_status", "Employed");
        risky.put("years_employed", "13.4");
        risky.put("annual_income", "32015");
        risky.put("savings_assets", "253");
        risky.put("current_debt", "1120");
        risky.put("credit_score", "570");
        risky.put("credit_history_years", "7.3");
        risky.put("defaults_on_file", "0");
        risky.put("delinquencies_last_2yrs", "0");
        risky.put("derogatory_marks", "2");
        risky.put("loan_amount", "37000");
        risky.put("loan_intent", "Personal");
        SAMPLES.put("risky", risky);
    }

    private static final int FORM_WIDTH = 720;
    private static final int SIDE_WIDTH = 300;

    private final Map<String, FieldBox> boxes = new LinkedHashMap<>();
    private final Map<String, JTextField> texts = new LinkedHashMap<>();
    private final Map<String, JComboBox<String>> combos = new LinkedHashMap<>();
    private Segmented defaults;
    private final RoundedPanel banner;
    private final JLabel bannerText;
    private final JLabel dti = ratioValue();
    private final JLabel lti = ratioValue();
    private final JLabel pti = ratioValue();
    private final Consumer<Map<String, String>> onSubmit;

    FormPanel(Consumer<Map<String, String>> onSubmit) {
        this.onSubmit = onSubmit;
        add(hero());

        banner = new RoundedPanel(12, Theme.RED_SOFT, new Color(0xFECDD3), false);
        banner.setLayout(new BorderLayout());
        banner.setBorder(pad(12, 16, 12, 16));
        bannerText = label("", Theme.regular(14f), new Color(0x9F1239));
        banner.add(bannerText);
        banner.setVisible(false);

        JPanel body = new JPanel(new BorderLayout(20, 0));
        body.setOpaque(false);
        JPanel left = Components.vertical(14, banner, formCard());
        body.add(left, BorderLayout.CENTER);
        body.add(side(), BorderLayout.EAST);

        Layouts.Center center = new Layouts.Center(body, Layouts.CONTENT, Theme.BG);
        center.setBorder(pad(26, 0, 40, 0));
        add(center);
        updateRatios();
    }

    // ---------------------------------------------------------------------- hero
    private JComponent hero() {
        Components.GradientPanel hero = new Components.GradientPanel(Theme.NAVY, new Color(0x111C4E),
                new Color(99, 102, 241, 110), new Color(16, 185, 129, 70));
        hero.setLayout(new BorderLayout());

        JPanel content = new JPanel(new BorderLayout(40, 0));
        content.setOpaque(false);

        JLabel eyebrow = label("CREDIT CARD PRE-QUALIFICATION", Theme.bold(12f), Theme.INDIGO_TEXT);
        JLabel h1 = new JLabel("<html>Know your odds<br><span style='color:#6ee7b7'>before you apply.</span></html>");
        h1.setFont(Theme.bold(40f));
        h1.setForeground(Color.WHITE);
        JLabel lead = text("Answer a few questions and our 100-tree Random Forest estimates whether you'd be "
                + "approved, what credit limit to expect, and exactly what would improve your chances.",
                Theme.regular(16f), Theme.NAVY_TEXT, 560);
        JPanel points = Components.vertical(8,
                point("No hard inquiry \u2014 your credit score is not affected"),
                point("Results in under a second"),
                point("Personalized, plain-English guidance"));
        content.add(Components.vertical(14, eyebrow, h1, lead, points), BorderLayout.CENTER);

        JPanel stats = Components.vertical(12,
                stat(STAT_NUMBERS[0], "historical applications learned from"),
                stat(STAT_NUMBERS[1], "decision trees vote on every result"),
                stat(STAT_NUMBERS[2], "is all it takes to fill in the form"));
        content.add(stats, BorderLayout.EAST);

        Layouts.Center center = new Layouts.Center(content, Layouts.CONTENT, null);
        center.setBorder(pad(40, 0, 44, 0));
        hero.add(center);
        hero.setMaximumSize(new Dimension(Integer.MAX_VALUE, center.getPreferredSize().height));
        return hero;
    }

    private static JComponent point(String text) {
        Components.Badge check = new Components.Badge("\u2713", new Color(16, 185, 129, 60),
                Theme.GREEN_LIGHT, 22);
        JPanel row = Components.row(10, check, label(text, Theme.regular(15f), new Color(0xE2E8F0)));
        return row;
    }

    private static final String[] STAT_NUMBERS = {"22,455", "100", "2 min"};

    private static JComponent stat(String number, String caption) {
        RoundedPanel p = new RoundedPanel(16, new Color(255, 255, 255, 16), new Color(255, 255, 255, 30), false);
        p.setLayout(new BorderLayout(16, 0));
        p.setBorder(pad(16, 20, 16, 18));
        JLabel n = label(number, Theme.bold(26f), Color.WHITE);
        // Same number-column width on every card, measured with the font actually in use.
        int widest = 0;
        for (String s : STAT_NUMBERS) {
            widest = Math.max(widest, n.getFontMetrics(n.getFont()).stringWidth(s));
        }
        n.setPreferredSize(new Dimension(widest + 4, n.getPreferredSize().height));
        p.add(n, BorderLayout.WEST);
        p.add(text(caption, Theme.regular(14f), Theme.NAVY_TEXT, 170), BorderLayout.CENTER);
        return p;
    }

    // ------------------------------------------------------------------ the form
    private JComponent formCard() {
        RoundedPanel card = Components.card();
        card.setBorder(pad(28, 30, 28, 30));
        JPanel col = new JPanel();
        col.setOpaque(false);
        col.setLayout(new BoxLayout(col, BoxLayout.Y_AXIS));

        // Header with sample buttons.
        JPanel head = new JPanel(new BorderLayout());
        head.setOpaque(false);
        head.add(Components.vertical(4,
                label("Your information", Theme.bold(22f), Theme.INK),
                label("13 quick questions \u2014 all are required.", Theme.regular(13.5f), Theme.MUTED)),
                BorderLayout.WEST);
        PillButton strong = new PillButton("Strong profile", Style.CHIP);
        PillButton risky = new PillButton("Risky profile", Style.CHIP);
        PillButton clear = new PillButton("Clear", Style.CHIP_GHOST);
        strong.addActionListener(e -> setValues(SAMPLES.get("strong")));
        risky.addActionListener(e -> setValues(SAMPLES.get("risky")));
        clear.addActionListener(e -> clearForm());
        JPanel samples = Components.row(6, label("Try an example:", Theme.regular(12.5f), Theme.MUTED),
                strong, risky, clear);
        head.add(samples, BorderLayout.EAST);
        add(col, head);
        col.add(Box.createVerticalStrut(22));

        // 1. About you
        add(col, legend("1", "About you"));
        add(col, fields(
                textField("age", "Age", "34", null, "yrs", "18 or older", false),
                comboField("occupation_status", "Occupation status", "Your current work status"),
                textField("years_employed", "Years employed", "5", null, "yrs", "Total years working", false)));

        // 2. Income & finances
        add(col, legend("2", "Income & finances"));
        add(col, fields(
                textField("annual_income", "Annual income", "65000", "$", null, "Before taxes", false),
                textField("savings_assets", "Savings & assets", "8000", "$", null, "Cash, savings, investments", false),
                textField("current_debt", "Current debt", "12000", "$", null, "Loans and card balances", false)));

        // 3. Credit history
        add(col, legend("3", "Credit history"));
        defaults = new Segmented(new String[]{"No", "Yes"}, new String[]{"0", "1"});
        FieldBox defaultsBox = new FieldBox("Any defaults on file?", defaults, null, null,
                "Collections or charge-offs", false) {
            {
                // The segmented control paints its own box.
            }
        };
        boxes.put("defaults_on_file", defaultsBox);
        add(col, fields(
                textField("credit_score", "Credit score", "700", null, null, "300 \u2013 850", false),
                textField("credit_history_years", "Length of credit history", "6", null, "yrs", null, false),
                defaultsBox));
        add(col, fields(
                textField("delinquencies_last_2yrs", "Late payments (last 2 years)", "0", null, null,
                        "30+ days late", false),
                textField("derogatory_marks", "Derogatory marks", "0", null, null,
                        "Bankruptcies, liens, judgments", false),
                spacer()));

        // 4. Your card
        add(col, legend("4", "Your card"));
        add(col, fields(
                comboField("loan_intent", "Loan intent", "What you'll mostly use it for"),
                textField("loan_amount", "Credit amount requested", "5000", "$", null,
                        "The credit line you'd like", false),
                spacer()));

        // Live ratios.
        col.add(Box.createVerticalStrut(8));
        add(col, ratioStrip());
        col.add(Box.createVerticalStrut(22));
        add(col, Components.divider());
        col.add(Box.createVerticalStrut(18));

        // Actions.
        JPanel actions = new JPanel(new BorderLayout(20, 0));
        actions.setOpaque(false);
        JPanel note = new JPanel(new java.awt.GridBagLayout());   // vertically centred, wraps
        note.setOpaque(false);
        note.add(text("Your answers stay on this computer and are only used for your estimate.",
                Theme.regular(12.5f), Theme.MUTED, 330));
        actions.add(note, BorderLayout.WEST);
        PillButton submit = new PillButton("Check my eligibility  \u2192", Style.PRIMARY);
        submit.addActionListener(e -> onSubmit.accept(getValues()));
        actions.add(submit, BorderLayout.EAST);
        add(col, actions);

        card.add(col);
        return card;
    }

    private static void add(JPanel col, JComponent c) {
        c.setAlignmentX(Component.LEFT_ALIGNMENT);
        col.add(c);
    }

    private static JComponent legend(String number, String title) {
        JPanel row = Components.row(10, new Components.Badge(number, Theme.PRIMARY, Color.WHITE, 26),
                label(title, Theme.bold(16f), Theme.INK));
        row.setBorder(pad(4, 0, 12, 0));
        return row;
    }

    private static JComponent fields(JComponent... boxes) {
        JPanel grid = new JPanel(new GridLayout(1, 3, 16, 0));
        grid.setOpaque(false);
        for (JComponent b : boxes) {
            grid.add(b);
        }
        grid.setBorder(pad(0, 0, 18, 0));
        return grid;
    }

    private static JComponent spacer() {
        JPanel p = new JPanel();
        p.setOpaque(false);
        return p;
    }

    private FieldBox textField(String name, String title, String hint, String prefix, String suffix,
                               String help, boolean optional) {
        HintField field = new HintField(hint);
        texts.put(name, field);
        FieldBox box = new FieldBox(title, field, prefix, suffix, help, optional);
        boxes.put(name, box);
        if (name.equals("annual_income") || name.equals("current_debt") || name.equals("loan_amount")) {
            field.getDocument().addDocumentListener(new DocumentListener() {
                @Override
                public void insertUpdate(DocumentEvent e) {
                    updateRatios();
                }

                @Override
                public void removeUpdate(DocumentEvent e) {
                    updateRatios();
                }

                @Override
                public void changedUpdate(DocumentEvent e) {
                    updateRatios();
                }
            });
        }
        return box;
    }

    private FieldBox comboField(String name, String title, String help) {
        JComboBox<String> combo = Components.combo(Config.CATEGORICAL_FEATURES.get(name));
        combos.put(name, combo);
        FieldBox box = new FieldBox(title, combo, null, null, help, false);
        boxes.put(name, box);
        return box;
    }

    // ---------------------------------------------------------------- ratio strip
    private static JLabel ratioValue() {
        return label("\u2014", Theme.bold(22f), Theme.PRIMARY);
    }

    private JComponent ratioStrip() {
        RoundedPanel strip = new RoundedPanel(14, Theme.PRIMARY_SOFT, Theme.PRIMARY_LINE, false);
        strip.setLayout(new BorderLayout(0, 8));
        strip.setBorder(pad(14, 18, 14, 18));
        JPanel grid = Components.grid(3, 16, 0,
                ratio("DEBT-TO-INCOME", dti), ratio("CREDIT-TO-INCOME", lti), ratio("PAYMENT-TO-INCOME", pti));
        strip.add(grid, BorderLayout.CENTER);
        strip.add(label("Calculated automatically from your answers.", Theme.regular(12f), Theme.MUTED),
                BorderLayout.SOUTH);
        return strip;
    }

    private static JComponent ratio(String title, JLabel value) {
        return Components.vertical(2, label(title, Theme.bold(11f), Theme.MUTED), value);
    }

    private void updateRatios() {
        double income = number("annual_income");
        double debt = number("current_debt");
        double requested = number("loan_amount");
        boolean ok = income > 0;
        setRatio(dti, ok ? debt / income : Double.NaN, 0.36);
        setRatio(lti, ok ? requested / income : Double.NaN, 1.0);
        setRatio(pti, ok ? requested / Config.PAYMENT_YEARS / income : Double.NaN, 0.30);
    }

    private static void setRatio(JLabel label, double value, double warnAbove) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            label.setText("\u2014");
            label.setForeground(Theme.PRIMARY);
            return;
        }
        label.setText(ApplicationGUI.formatPercentage(value));
        label.setForeground(value > warnAbove ? Theme.AMBER : Theme.PRIMARY);
    }

    private double number(String name) {
        JTextField f = texts.get(name);
        if (f == null) {
            return Double.NaN;
        }
        try {
            return Double.parseDouble(f.getText().trim().replace(",", "").replace("$", ""));
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    // ---------------------------------------------------------------- side cards
    private JComponent side() {
        RoundedPanel next = Components.card();
        next.setBorder(pad(22, 22, 22, 22));
        next.add(Components.vertical(14,
                label("What happens next", Theme.bold(16f), Theme.INK),
                step("1", "We validate your answers", "and compute your debt and payment ratios."),
                step("2", "100 decision trees vote", "A majority (51+) means you're likely approved."),
                step("3", "You get a clear next step", "An estimated credit limit \u2014 or a plan to get approved.")));

        RoundedPanel tip = Components.card();
        tip.setBorder(pad(22, 22, 22, 22));
        tip.add(Components.vertical(8,
                label("Tip", Theme.bold(16f), Theme.INK),
                text("Not sure of your score? Most banking apps show a free estimate. A close guess still "
                        + "gives a useful result.", Theme.regular(13.5f), Theme.INK_2, 230)));

        JPanel side = Components.vertical(16, next, tip);
        side.setPreferredSize(new Dimension(SIDE_WIDTH, side.getPreferredSize().height));
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);
        wrapper.add(side, BorderLayout.NORTH);
        return wrapper;
    }

    private static JComponent step(String n, String title, String body) {
        JPanel row = new JPanel(new BorderLayout(12, 0));
        row.setOpaque(false);
        JPanel badgeCol = new JPanel(new BorderLayout());
        badgeCol.setOpaque(false);
        badgeCol.add(new Components.Badge(n, Theme.PRIMARY_SOFT, Theme.PRIMARY, 24), BorderLayout.NORTH);
        row.add(badgeCol, BorderLayout.WEST);
        row.add(Components.vertical(2, label(title, Theme.bold(13.5f), Theme.INK),
                text(body, Theme.regular(13f), Theme.MUTED, 200)), BorderLayout.CENTER);
        return row;
    }

    // ------------------------------------------------------------------ state API
    Map<String, String> getValues() {
        Map<String, String> values = new LinkedHashMap<>();
        texts.forEach((k, f) -> values.put(k, f.getText().trim()));
        combos.forEach((k, c) -> values.put(k, c.getSelectedIndex() <= 0 ? "" : (String) c.getSelectedItem()));
        values.put("defaults_on_file", defaults.getValue());
        return values;
    }

    void setValues(Map<String, String> values) {
        clearErrors();
        texts.forEach((k, f) -> f.setText(values.getOrDefault(k, "")));
        combos.forEach((k, c) -> {
            String v = values.getOrDefault(k, "");
            c.setSelectedItem(v.isEmpty() ? "Choose\u2026" : v);
        });
        defaults.setValue(values.getOrDefault("defaults_on_file", "0"));
        updateRatios();
    }

    void clearForm() {
        setValues(new LinkedHashMap<>());
    }

    void clearErrors() {
        banner.setVisible(false);
        boxes.values().forEach(FieldBox::clearError);
    }

    void showErrors(String message, Map<String, String> errors) {
        clearErrors();
        bannerText.setText("<html><b>Please refill the form.</b> Some answers need attention \u2014 they're "
                + "highlighted below. <span style='color:#be7c8b'>(" + Layouts.escape(message) + ")</span></html>");
        banner.setVisible(true);
        errors.forEach((field, msg) -> {
            FieldBox box = boxes.get(field);
            if (box != null) {
                box.setError(msg);
            }
        });
        revalidate();
        repaint();
    }
}
