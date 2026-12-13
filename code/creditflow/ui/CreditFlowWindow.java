package creditflow.ui;

import creditflow.logic.ApplicationController;
import creditflow.ui.Components.PillButton;
import creditflow.ui.Components.Style;

import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.Map;

import static creditflow.ui.Components.label;
import static creditflow.ui.Components.pad;

/** Main desktop window: top bar, and Form / Result / Model screens. */
class CreditFlowWindow extends JFrame {

    private final ApplicationGUI gui;
    private final ApplicationController controller;
    private final CardLayout cards = new CardLayout();
    private final JPanel deck = new JPanel(cards);
    private final FormPanel form;
    private final JScrollPane formScroll;
    private JScrollPane resultScroll;
    private JScrollPane modelScroll;
    private final PillButton navCheck = new PillButton("Check eligibility", Style.NAV_ACTIVE);
    private final PillButton navModel = new PillButton("How it works", Style.NAV);

    CreditFlowWindow(ApplicationGUI gui, ApplicationController controller) {
        super("CreditFlow \u2014 Credit Card Pre-Qualification");
        this.gui = gui;
        this.controller = controller;
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        getContentPane().setBackground(Theme.BG);
        setLayout(new BorderLayout());
        add(topBar(), BorderLayout.NORTH);

        form = new FormPanel(this::submit);
        formScroll = scroll(form);
        deck.add(formScroll, "form");
        add(deck, BorderLayout.CENTER);

        setMinimumSize(new Dimension(1120, 720));
        setSize(new Dimension(1200, 880));
        setLocationRelativeTo(null);
    }

    private JPanel topBar() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setBackground(Theme.NAVY);
        bar.setBorder(pad(12, 28, 12, 28));
        JPanel brand = Components.row(10, new Components.Logo(),
                new javax.swing.JLabel("<html>Credit<b>Flow</b></html>") {
                    {
                        setFont(Theme.regular(19f));
                        setForeground(Color.WHITE);
                    }
                });
        brand.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        brand.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                showForm();
            }
        });
        bar.add(brand, BorderLayout.WEST);
        navCheck.addActionListener(e -> showForm());
        navModel.addActionListener(e -> showModel());
        JPanel nav = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        nav.setOpaque(false);
        nav.add(navCheck);
        nav.add(navModel);
        bar.add(nav, BorderLayout.EAST);
        return bar;
    }

    private static JScrollPane scroll(JPanel page) {
        JScrollPane s = new JScrollPane(page);
        s.setBorder(null);
        s.getViewport().setBackground(Theme.BG);
        s.getVerticalScrollBar().setUnitIncrement(24);
        s.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        return s;
    }

    private void submit(Map<String, String> values) {
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        try {
            gui.fillForm(values);
        } finally {
            setCursor(Cursor.getDefaultCursor());
        }
    }

    // --------------------------------------------------------------- navigation
    void showForm() {
        setNav(true);
        cards.show(deck, "form");
    }

    void showModel() {
        if (modelScroll == null) {
            modelScroll = scroll(new ModelPanel(controller.getForest()));
            deck.add(modelScroll, "model");
        }
        setNav(false);
        cards.show(deck, "model");
        toTop(modelScroll);
    }

    void showResult(ApplicationController.Result result) {
        if (resultScroll != null) {
            deck.remove(resultScroll);
        }
        form.clearErrors();
        resultScroll = scroll(new ResultPanel(result, this::showForm, () -> {
            form.clearForm();
            showForm();
            toTop(formScroll);
        }));
        deck.add(resultScroll, "result");
        setNav(true);
        cards.show(deck, "result");
        deck.revalidate();
        toTop(resultScroll);
    }

    void showFormErrors(String message, Map<String, String> errors) {
        form.showErrors(message, errors);
        showForm();
        SwingUtilities.invokeLater(() -> {
            int heroHeight = form.getComponent(0).getHeight();
            formScroll.getVerticalScrollBar().setValue(Math.max(0, heroHeight - 10));
        });
    }

    private void setNav(boolean check) {
        navCheck.setStyle(check ? Style.NAV_ACTIVE : Style.NAV);
        navModel.setStyle(check ? Style.NAV : Style.NAV_ACTIVE);
    }

    private static void toTop(JScrollPane s) {
        SwingUtilities.invokeLater(() -> s.getVerticalScrollBar().setValue(0));
    }

    @SuppressWarnings("unused")
    private static javax.swing.JLabel unused() {
        return label("", Theme.regular(1f), Color.BLACK);
    }
}
