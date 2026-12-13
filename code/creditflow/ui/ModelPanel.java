package creditflow.ui;

import creditflow.Config;
import creditflow.model.Metrics;
import creditflow.model.RandomForest;
import creditflow.ui.Components.RoundedPanel;

import javax.swing.Box;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.Map;

import static creditflow.ui.Components.kicker;
import static creditflow.ui.Components.label;
import static creditflow.ui.Components.pad;
import static creditflow.ui.Layouts.text;

/** "How it works" screen: validation metrics, confusion matrix and configuration. */
class ModelPanel extends Components.Page {

    ModelPanel(RandomForest forest) {
        Metrics v = forest.getValidation();
        Map<String, String> meta = forest.getMetadata();

        Components.GradientPanel hero = new Components.GradientPanel(Theme.NAVY, new Color(0x111C4E),
                new Color(99, 102, 241, 100), null);
        hero.setLayout(new BorderLayout());
        JPanel heroContent = Components.vertical(10,
                label("MODEL TRANSPARENCY", Theme.bold(12f), Theme.INDIGO_TEXT),
                label("How CreditFlow decides", Theme.bold(38f), Color.WHITE),
                text("A Random Forest of " + forest.getTrees().size() + " decision trees, built from scratch and "
                        + "trained on " + thousands(meta.getOrDefault("n_total", "22455")) + " historical credit card "
                        + "applications. Each tree votes; a majority decides.",
                        Theme.regular(16f), Theme.NAVY_TEXT, 720));
        Layouts.Center hc = new Layouts.Center(heroContent, Layouts.CONTENT, null);
        hc.setBorder(pad(40, 0, 44, 0));
        hero.add(hc);
        hero.setMaximumSize(new Dimension(Integer.MAX_VALUE, hc.getPreferredSize().height));
        add(hero);

        JPanel body = Components.vertical(20);
        if (v != null) {
            body.add(Components.grid(4, 16, 0,
                    metric("Accuracy", v.accuracy(), "Target ≥ 90%", v.accuracy() >= 0.90),
                    metric("Precision", v.precision(), "Approvals that were right", false),
                    metric("Recall", v.recall(), "Approved applicants we caught", false),
                    metric("F1-score", v.f1(), "Balance of the two", false)));

            JPanel two = new JPanel(new GridLayout(1, 2, 20, 0));
            two.setOpaque(false);
            two.add(confusion(v));
            two.add(configuration(forest, meta));
            body.add(two);
        }
        body.add(features(forest));

        Layouts.Center center = new Layouts.Center(body, Layouts.CONTENT, Theme.BG);
        center.setBorder(pad(26, 0, 40, 0));
        add(center);
    }

    private static String thousands(String n) {
        try {
            return String.format("%,d", Long.parseLong(n));
        } catch (NumberFormatException e) {
            return n;
        }
    }

    private static JComponent metric(String name, double value, String note, boolean pass) {
        RoundedPanel card = Components.card();
        card.setBorder(pad(20, 22, 20, 22));
        card.add(Components.vertical(4,
                label(name, Theme.bold(13.5f), Theme.MUTED),
                label(String.format("%.1f%%", value * 100), Theme.bold(34f), pass ? Theme.GREEN : Theme.INK),
                label(note, Theme.regular(12.5f), Theme.MUTED)));
        return card;
    }

    private static JComponent confusion(Metrics v) {
        RoundedPanel card = Components.card();
        JPanel grid = new JPanel(new java.awt.GridBagLayout());
        grid.setOpaque(false);
        Object[][] cells = {
                {new JLabel(), Components.center(label("PREDICTED DENIED", Theme.bold(11f), Theme.MUTED)),
                        Components.center(label("PREDICTED APPROVED", Theme.bold(11f), Theme.MUTED))},
                {label("ACTUALLY DENIED", Theme.bold(11f), Theme.MUTED), cell(v.tn, "True negatives", true),
                        cell(v.fp, "False positives", false)},
                {label("ACTUALLY APPROVED", Theme.bold(11f), Theme.MUTED), cell(v.fn, "False negatives", false),
                        cell(v.tp, "True positives", true)},
        };
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                java.awt.GridBagConstraints gc = new java.awt.GridBagConstraints();
                gc.gridx = c;
                gc.gridy = r;
                gc.fill = java.awt.GridBagConstraints.BOTH;
                gc.weightx = c == 0 ? 0.6 : 1.0;
                gc.insets = new java.awt.Insets(4, 4, 4, 4);
                grid.add((java.awt.Component) cells[r][c], gc);
            }
        }
        card.add(Components.vertical(8,
                kicker(String.format("Confusion matrix · %,d held-out test applications", v.total())),
                grid,
                label(String.format("%,d of %,d test predictions were correct.", v.correct(), v.total()),
                        Theme.regular(13f), Theme.MUTED)));
        return card;
    }

    private static JComponent cell(int n, String caption, boolean good) {
        RoundedPanel c = new RoundedPanel(12, good ? Theme.GREEN_SOFT : Theme.RED_SOFT, null, false);
        c.setLayout(new BorderLayout());
        c.setBorder(pad(14, 8, 14, 8));
        c.add(Components.center(label(String.format("%,d", n), Theme.bold(26f), good ? Theme.GREEN : Theme.RED)),
                BorderLayout.CENTER);
        c.add(Components.center(label(caption, Theme.regular(12f), Theme.MUTED)), BorderLayout.SOUTH);
        return c;
    }

    private static JComponent configuration(RandomForest forest, Map<String, String> meta) {
        RoundedPanel card = Components.card();
        String[][] rows = {
                {"Decision trees", String.valueOf(forest.getTrees().size())},
                {"Training / testing split", thousands(meta.getOrDefault("n_train", "?")) + " / "
                        + thousands(meta.getOrDefault("n_test", "?")) + " (stratified 80/20)"},
                {"Bootstrap sampling", "With replacement, N per tree"},
                {"Split criterion", "Gini impurity"},
                {"Features tried per node", Config.FEATURES_PER_NODE + " of " + forest.getFeatures().size()},
                {"Maximum depth", String.valueOf(Config.MAX_DEPTH)},
                {"Min records to split / per child", Config.MIN_RECORDS_TO_SPLIT + " / " + Config.MIN_RECORDS_PER_CHILD},
                {"Tie votes", "Denied"},
                {"Random seed", String.valueOf(Config.RANDOM_SEED)},
                {"Total tree nodes", String.format("%,d", forest.totalNodes())},
                {"Trained", meta.getOrDefault("trained_at", "?") + " (" + meta.getOrDefault("training_seconds", "?") + " s)"},
        };
        JPanel table = new JPanel(new GridLayout(0, 1));
        table.setOpaque(false);
        for (String[] r : rows) {
            JPanel row = new JPanel(new BorderLayout()) {
                @Override
                protected void paintComponent(java.awt.Graphics g) {
                    super.paintComponent(g);
                    g.setColor(Theme.LINE);
                    g.fillRect(0, getHeight() - 1, getWidth(), 1);
                }
            };
            row.setOpaque(false);
            row.setBorder(pad(7, 0, 7, 0));
            row.add(label(r[0], Theme.regular(13.5f), Theme.MUTED), BorderLayout.WEST);
            row.add(label(r[1], Theme.bold(13.5f), Theme.INK), BorderLayout.EAST);
            table.add(row);
        }
        card.add(Components.vertical(4, kicker("Configuration"), table));
        return card;
    }

    private static JComponent features(RandomForest forest) {
        RoundedPanel card = Components.card();
        JPanel chips = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 6));
        chips.setOpaque(false);
        for (String f : forest.getFeatures()) {
            RoundedPanel chip = new RoundedPanel(16, new Color(0xF1F5F9), Theme.LINE, false);
            chip.setLayout(new BorderLayout());
            chip.setBorder(pad(5, 12, 5, 12));
            chip.add(label(Config.FEATURE_LABELS.getOrDefault(f, f), Theme.regular(12.5f), Theme.INK_2));
            chips.add(chip);
        }
        chips.setPreferredSize(new Dimension(Layouts.CONTENT - 60, 118));

        int w = (Layouts.CONTENT - 60 - 40) / 3;
        JPanel steps = Components.grid(3, 20, 0,
                step("1", "Predict", "Your answers pass through all " + forest.getTrees().size()
                        + " trees. More than half voting “approve” means a likely approval.", w),
                step("2", "Credit limit", "Approved applicants get 20% of income, scaled by score, debt and "
                        + "payment-record factors, plus 5% of savings — between $500 and $30,000.", w),
                step("3", "Guidance", "Denied applicants are compared with the most similar approved applicant "
                        + "and checked against seven improvement rules.", w));
        card.add(Components.vertical(10, kicker("What the model looks at"), chips, Box.createVerticalStrut(10), steps));
        return card;
    }

    private static JComponent step(String n, String title, String body, int width) {
        return Components.vertical(6, new Components.Badge(n, Theme.PRIMARY, Color.WHITE, 26),
                label(title, Theme.bold(15f), Theme.INK), text(body, Theme.regular(13.5f), Theme.INK_2, width - 10));
    }
}
