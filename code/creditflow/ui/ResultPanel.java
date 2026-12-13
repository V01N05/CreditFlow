package creditflow.ui;

import creditflow.Config;
import creditflow.logic.ApplicationController.Result;
import creditflow.logic.CreditLimitGenerator;
import creditflow.logic.FeedbackGenerator;
import creditflow.ui.Components.PillButton;
import creditflow.ui.Components.RoundedPanel;
import creditflow.ui.Components.Style;

import javax.swing.Box;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;

import static creditflow.ui.Components.kicker;
import static creditflow.ui.Components.label;
import static creditflow.ui.Components.pad;
import static creditflow.ui.Layouts.text;

/** Result screen: Approved (SR-FR-2) or Denied (SR-FR-3). */
class ResultPanel extends Components.Page {

    private static final int HALF = (Layouts.CONTENT - 20) / 2;

    ResultPanel(Result r, Runnable onEdit, Runnable onNew) {
        boolean approved = r.isApproved();
        add(hero(r, approved));

        JPanel body = Components.vertical(20);
        if (approved) {
            buildApproved(body, r);
        } else {
            buildDenied(body, r.denialReport);
        }
        if (!r.imputedFields.isEmpty()) {
            List<String> names = new ArrayList<>();
            r.imputedFields.forEach(f -> names.add(Config.FEATURE_LABELS.get(f).toLowerCase()));
            body.add(label("You left " + String.join(", ", names)
                    + " blank, so we used a typical value from approved applicants.", Theme.regular(13f), Theme.MUTED));
            body.add(Box.createVerticalStrut(6));
        }

        PillButton edit = new PillButton("\u2190  Edit my answers", Style.DARK);
        edit.addActionListener(e -> onEdit.run());
        PillButton fresh = new PillButton("Start a new check", Style.GHOST);
        fresh.addActionListener(e -> onNew.run());
        JPanel actions = Components.row(12, edit, fresh,
                label(String.format("Result computed in %.0f ms", r.elapsedMs), Theme.regular(12.5f), Theme.MUTED));
        actions.setAlignmentX(LEFT_ALIGNMENT);
        body.add(actions);

        Layouts.Center center = new Layouts.Center(body, Layouts.CONTENT, Theme.BG);
        center.setBorder(pad(26, 0, 40, 0));
        add(center);
    }

    // ---------------------------------------------------------------------- hero
    private JComponent hero(Result r, boolean approved) {
        Components.GradientPanel hero = approved
                ? new Components.GradientPanel(new Color(0x064E3B), new Color(0x047857),
                null, new Color(110, 231, 183, 90))
                : new Components.GradientPanel(new Color(0x1E1B4B), new Color(0x4C1D95),
                null, new Color(251, 113, 133, 80));
        hero.setLayout(new BorderLayout());

        JPanel content = new JPanel(new BorderLayout(24, 0));
        content.setOpaque(false);
        JPanel iconCol = new JPanel(new BorderLayout());
        iconCol.setOpaque(false);
        iconCol.add(new Components.ResultIcon(approved), BorderLayout.CENTER);
        content.add(iconCol, BorderLayout.WEST);

        String eyebrow = "APPLICATION RESULT: " + (approved ? "APPROVED" : "DENIED");
        String title = approved ? "You're likely approved!" : "You're not likely to be approved right now.";
        String lead = approved
                ? "Based on what you told us, our model predicts approval. Here's the credit limit you can expect."
                : "That's not the end of the road \u2014 below is what's holding your application back and how to fix it.";
        content.add(Components.vertical(8,
                label(eyebrow, Theme.bold(12f), new Color(255, 255, 255, 180)),
                text(title, Theme.bold(30f), Color.WHITE, 540),
                text(lead, Theme.regular(15.5f), new Color(255, 255, 255, 210), 540)), BorderLayout.CENTER);

        RoundedPanel vote = new RoundedPanel(18, new Color(255, 255, 255, 22), new Color(255, 255, 255, 40), false);
        vote.setLayout(new BorderLayout(14, 0));
        vote.setBorder(pad(14, 16, 14, 20));
        vote.add(new Components.VoteRing(r.approvedVotes, r.nTrees,
                approved ? Theme.GREEN_LIGHT : Theme.RED_LIGHT), BorderLayout.WEST);
        vote.add(Components.vertical(4,
                label("trees voted \u201Capprove\u201D", Theme.bold(14f), Color.WHITE),
                label("51 or more are needed for approval.", Theme.regular(12.5f), new Color(255, 255, 255, 190))),
                BorderLayout.CENTER);
        JPanel voteWrap = new JPanel(new java.awt.GridBagLayout());
        voteWrap.setOpaque(false);
        voteWrap.add(vote);
        content.add(voteWrap, BorderLayout.EAST);

        Layouts.Center center = new Layouts.Center(content, Layouts.CONTENT, null);
        center.setBorder(pad(36, 0, 40, 0));
        hero.add(center);
        hero.setMaximumSize(new Dimension(Integer.MAX_VALUE, center.getPreferredSize().height));
        return hero;
    }

    // ------------------------------------------------------------------ approved
    private void buildApproved(JPanel body, Result r) {
        CreditLimitGenerator.Breakdown b = r.breakdown;

        RoundedPanel limit = Components.card();
        String note = b.atCeiling ? "This is the maximum limit available for your income level."
                : b.atFloor ? "This is our starting limit. Responsible use is the fastest way to grow it."
                : "Rounded to the nearest $100. Maximum for your income: "
                + ApplicationGUI.formatCurrency(b.ceiling, 0) + ".";
        JPanel formula = Components.grid(2, 8, 6,
                label("20% of income \u00D7 factors", Theme.regular(13.5f), Theme.INK_2),
                right(label(ApplicationGUI.formatCurrency(b.base), Theme.bold(13.5f), Theme.INK)),
                label("+ 5% of savings", Theme.regular(13.5f), Theme.INK_2),
                right(label(ApplicationGUI.formatCurrency(b.savingsBonus), Theme.bold(13.5f), Theme.INK)));
        RoundedPanel formulaBox = new RoundedPanel(12, Theme.FIELD_BG, null, false);
        formulaBox.setLayout(new BorderLayout());
        formulaBox.setBorder(pad(12, 14, 12, 14));
        formulaBox.add(formula);

        limit.add(Components.vertical(6,
                kicker("Estimated credit limit"),
                label(ApplicationGUI.formatCurrency(r.creditLimit, 0), Theme.bold(54f), Theme.GREEN),
                text(note, Theme.regular(13.5f), Theme.MUTED, HALF - 60),
                Box.createVerticalStrut(10),
                new Components.FactorBar("Credit score", b.scoreFactor, "Higher scores raise this toward 100%"),
                new Components.FactorBar("Debt load", b.debtFactor, "Less debt relative to income raises this"),
                new Components.FactorBar("Payment record", b.historyFactor,
                        "Defaults, late payments and marks lower this"),
                Box.createVerticalStrut(6),
                formulaBox));

        RoundedPanel advice = Components.card();
        JPanel adviceCol = Components.vertical(12, kicker("How to raise your limit"));
        if (r.limitFeedback.isEmpty()) {
            adviceCol.add(Box.createVerticalStrut(30));
            adviceCol.add(Components.center(label("No recommendations", Theme.bold(17f), Theme.INK)));
            adviceCol.add(text("Nothing in your profile is holding your limit back.",
                    Theme.regular(14f), Theme.MUTED, HALF - 60));
        } else {
            for (CreditLimitGenerator.Advice a : r.limitFeedback) {
                adviceCol.add(adviceItem(a));
            }
        }
        advice.add(adviceCol, BorderLayout.NORTH);

        JPanel twoCol = new JPanel(new GridLayout(1, 2, 20, 0));
        twoCol.setOpaque(false);
        twoCol.add(limit);
        twoCol.add(advice);
        body.add(twoCol);

        if (r.limitNeighbor != null) {
            RoundedPanel cmp = Components.card();
            List<String[]> rows = new ArrayList<>();
            for (String a : new String[]{"credit_score", "annual_income", "current_debt",
                    "debt_to_income_ratio", "credit_history_years", "savings_assets"}) {
                rows.add(new String[]{Config.FEATURE_LABELS.get(a),
                        ApplicationGUI.formatValue(a, r.applicant.get(a)),
                        ApplicationGUI.formatValue(a, r.limitNeighbor.get(a))});
            }
            cmp.add(Components.vertical(4,
                    kicker("Compared with a similar approved applicant"),
                    label("A similar profile qualified for "
                            + ApplicationGUI.formatCurrency(r.limitNeighbor.getCreditLimit(), 0),
                            Theme.bold(18f), Theme.INK),
                    Box.createVerticalStrut(8),
                    table("Similar applicant", rows)));
            body.add(cmp);
        }
    }

    private static JComponent adviceItem(CreditLimitGenerator.Advice a) {
        RoundedPanel item = new RoundedPanel(12, Color.WHITE, Theme.LINE, false);
        item.setLayout(new BorderLayout(12, 0));
        item.setBorder(pad(12, 12, 12, 12));
        JPanel iconCol = new JPanel(new BorderLayout());
        iconCol.setOpaque(false);
        iconCol.add(new Components.Badge("\u2191", Theme.GREEN_SOFT, Theme.GREEN, 30), BorderLayout.NORTH);
        item.add(iconCol, BorderLayout.WEST);
        item.add(Components.vertical(3,
                label(a.title, Theme.bold(14f), Theme.INK),
                text(a.message, Theme.regular(13f), Theme.INK_2, HALF - 130)), BorderLayout.CENTER);
        return item;
    }

    // -------------------------------------------------------------------- denied
    private void buildDenied(JPanel body, FeedbackGenerator.DenialReport rep) {
        // 2. Comparison with similar approved applicant
        RoundedPanel cmp = Components.card();
        JPanel cmpCol = Components.vertical(4, kicker("Comparison with similar approved applicant"));
        if (rep.comparison != null) {
            List<String[]> rows = new ArrayList<>();
            for (FeedbackGenerator.ComparisonRow row : rep.comparison) {
                rows.add(new String[]{Config.FEATURE_LABELS.get(row.attribute),
                        ApplicationGUI.formatValue(row.attribute, row.applicant),
                        ApplicationGUI.formatValue(row.attribute, row.approved)});
            }
            cmpCol.add(label("The closest approved applicant to you", Theme.bold(18f), Theme.INK));
            cmpCol.add(Box.createVerticalStrut(8));
            cmpCol.add(table("Approved applicant", rows));
        } else {
            cmpCol.add(notice(rep.comparisonMessage));
        }
        cmp.add(cmpCol);
        body.add(cmp);

        // 3. Improvement recommendations
        RoundedPanel recs = Components.card();
        JPanel recCol = Components.vertical(10, kicker("Improvement recommendations"));
        if (rep.recommendations.isEmpty()) {
            recCol.add(notice(rep.noRecommendationsMessage));
        } else {
            int n = rep.recommendations.size();
            recCol.add(label(n + " step" + (n == 1 ? "" : "s") + " to improve your chances",
                    Theme.bold(18f), Theme.INK));
            int i = 1;
            for (String rec : rep.recommendations) {
                RoundedPanel item = new RoundedPanel(12, new Color(0xFAFAFF), new Color(0xE0E7FF), false);
                item.setLayout(new BorderLayout(14, 0));
                item.setBorder(pad(14, 14, 14, 14));
                JPanel badge = new JPanel(new BorderLayout());
                badge.setOpaque(false);
                badge.add(new Components.Badge(String.valueOf(i++), Theme.PRIMARY, Color.WHITE, 28),
                        BorderLayout.NORTH);
                item.add(badge, BorderLayout.WEST);
                item.add(text(rec, Theme.regular(14f), Theme.INK_2, Layouts.CONTENT - 150), BorderLayout.CENTER);
                recCol.add(item);
            }
        }
        recs.add(recCol);
        body.add(recs);

        // 4. Disclaimer
        RoundedPanel disclaimer = new RoundedPanel(10, Color.WHITE, Theme.LINE, false) {
            @Override
            protected void paintComponent(java.awt.Graphics g) {
                super.paintComponent(g);
                java.awt.Graphics2D g2 = Components.smooth(g);
                g2.setColor(Theme.AMBER);
                g2.fillRoundRect(0, 0, 5, getHeight() - 1, 4, 4);
                g2.dispose();
            }
        };
        disclaimer.setLayout(new BorderLayout());
        disclaimer.setBorder(pad(14, 20, 14, 18));
        disclaimer.add(new JLabel("<html><div style='width:" + Layouts.css(Layouts.CONTENT - 60) + "px'><b>Disclaimer:</b> "
                + Layouts.escape(rep.disclaimer) + "</div></html>") {
            {
                setFont(Theme.regular(13f));
                setForeground(Theme.MUTED);
            }
        });
        body.add(disclaimer);
    }

    // ------------------------------------------------------------------- helpers
    private static JComponent notice(String message) {
        RoundedPanel n = new RoundedPanel(10, Theme.FIELD_BG, Theme.LINE, false);
        n.setLayout(new BorderLayout());
        n.setBorder(pad(14, 16, 14, 16));
        n.add(label(message, Theme.regular(14f), Theme.INK_2));
        return n;
    }

    private static JComponent right(JLabel l) {
        l.setHorizontalAlignment(JLabel.RIGHT);
        return l;
    }

    /** Three-column comparison table: Attribute | You | other. */
    private static JComponent table(String otherTitle, List<String[]> rows) {
        JPanel t = new JPanel(new GridLayout(0, 1));
        t.setOpaque(false);
        t.add(tableRow(new String[]{"ATTRIBUTE", "YOU", otherTitle.toUpperCase()}, true));
        for (String[] row : rows) {
            t.add(tableRow(row, false));
        }
        return t;
    }

    private static JComponent tableRow(String[] cells, boolean header) {
        JPanel row = new JPanel(new GridLayout(1, 3, 12, 0)) {
            @Override
            protected void paintComponent(java.awt.Graphics g) {
                super.paintComponent(g);
                g.setColor(Theme.LINE);
                g.fillRect(0, getHeight() - 1, getWidth(), 1);
            }
        };
        row.setOpaque(false);
        row.setBorder(pad(11, 4, 11, 4));
        for (int i = 0; i < cells.length; i++) {
            JLabel l;
            if (header) {
                l = label(cells[i], Theme.bold(11.5f), Theme.MUTED);
            } else if (i == 0) {
                l = label(cells[i], Theme.regular(14f), Theme.INK_2);
            } else {
                l = label(cells[i], Theme.bold(14f), i == 2 ? Theme.GREEN : Theme.INK);
            }
            row.add(l);
        }
        return row;
    }
}
