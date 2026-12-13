package creditflow.ui;

import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.RadialGradientPaint;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;

/** Reusable, custom-painted Swing components for the CreditFlow look. */
final class Components {

    private Components() {
    }

    static Graphics2D smooth(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        return g2;
    }

    // ------------------------------------------------------------------ factories
    static JLabel label(String text, Font font, Color color) {
        JLabel l = new JLabel(text);
        l.setFont(font);
        l.setForeground(color);
        return l;
    }

    /** Upper-case small heading used at the top of cards. */
    static JLabel kicker(String text) {
        JLabel l = label(text.toUpperCase(), Theme.bold(11.5f), Theme.MUTED);
        l.setBorder(new EmptyBorder(0, 0, 8, 0));
        return l;
    }

    /** Multi-line wrapping text. */
    static JTextArea wrap(String text, Font font, Color color) {
        JTextArea t = new JTextArea(text);
        t.setFont(font);
        t.setForeground(color);
        t.setLineWrap(true);
        t.setWrapStyleWord(true);
        t.setEditable(false);
        t.setFocusable(false);
        t.setOpaque(false);
        t.setBorder(null);
        t.setHighlighter(null);
        return t;
    }

    static JPanel row(int gap, Component... parts) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, gap, 0));
        p.setOpaque(false);
        p.setBorder(new EmptyBorder(0, -gap, 0, 0));   // no leading gap
        for (Component c : parts) {
            p.add(c);
        }
        return p;
    }

    static JPanel vertical(int gap, Component... parts) {
        VStack p = new VStack(gap);
        for (Component c : parts) {
            p.add(c);
        }
        return p;
    }

    /** Vertical stack: every child is left-aligned and separated by a fixed gap. */
    static class VStack extends JPanel {
        private final int gap;

        VStack(int gap) {
            this.gap = gap;
            setOpaque(false);
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        }

        @Override
        protected void addImpl(Component comp, Object constraints, int index) {
            boolean filler = comp instanceof Box.Filler;
            if (!filler && gap > 0 && getComponentCount() > 0) {
                super.addImpl(Box.createVerticalStrut(gap), null, -1);
            }
            if (comp instanceof JComponent) {
                ((JComponent) comp).setAlignmentX(Component.LEFT_ALIGNMENT);
            }
            super.addImpl(comp, constraints, filler ? index : -1);
        }
    }

    static JPanel grid(int cols, int hgap, int vgap, Component... parts) {
        JPanel p = new JPanel(new GridLayout(0, cols, hgap, vgap));
        p.setOpaque(false);
        for (Component c : parts) {
            p.add(c);
        }
        return p;
    }

    /** White rounded card with a soft shadow. */
    static RoundedPanel card() {
        RoundedPanel card = new RoundedPanel(18, Theme.SURFACE, Theme.LINE, true);
        card.setLayout(new BorderLayout());
        card.setBorder(new EmptyBorder(24, 26, 24, 26));
        return card;
    }

    // ---------------------------------------------------------------- containers

    /** Rounded panel with optional border and drop shadow. */
    static class RoundedPanel extends JPanel {
        private final int radius;
        private Color fill;
        private Color stroke;
        private final boolean shadow;

        RoundedPanel(int radius, Color fill, Color stroke, boolean shadow) {
            this.radius = radius;
            this.fill = fill;
            this.stroke = stroke;
            this.shadow = shadow;
            setOpaque(false);
        }

        void setColors(Color fill, Color stroke) {
            this.fill = fill;
            this.stroke = stroke;
            repaint();
        }

        @Override
        public Insets getInsets() {
            Insets in = super.getInsets();
            return shadow ? new Insets(in.top, in.left, in.bottom + 4, in.right) : in;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int w = getWidth();
            int h = getHeight() - (shadow ? 4 : 0);
            if (shadow) {
                for (int i = 4; i >= 1; i--) {
                    g2.setColor(new Color(15, 23, 42, 7));
                    g2.fill(new RoundRectangle2D.Float(0, i, w, h, radius + i, radius + i));
                }
            }
            g2.setColor(fill);
            g2.fill(new RoundRectangle2D.Float(0, 0, w - 1, h - 1, radius, radius));
            if (stroke != null) {
                g2.setColor(stroke);
                g2.setStroke(new BasicStroke(1.2f));
                g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, w - 2, h - 2, radius, radius));
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /** Full-width banner with a diagonal gradient and soft glows. */
    static class GradientPanel extends JPanel {
        private final Color from;
        private final Color to;
        private final Color glowA;
        private final Color glowB;

        GradientPanel(Color from, Color to, Color glowA, Color glowB) {
            this.from = from;
            this.to = to;
            this.glowA = glowA;
            this.glowB = glowB;
            setOpaque(true);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int w = getWidth();
            int h = getHeight();
            g2.setPaint(new GradientPaint(0, 0, from, w, h, to));
            g2.fillRect(0, 0, w, h);
            if (glowA != null) {
                glow(g2, w * 0.12f, -h * 0.1f, Math.max(w, h) * 0.55f, glowA);
            }
            if (glowB != null) {
                glow(g2, w * 0.9f, -h * 0.2f, Math.max(w, h) * 0.5f, glowB);
            }
            g2.dispose();
        }

        private static void glow(Graphics2D g2, float cx, float cy, float r, Color c) {
            Color clear = new Color(c.getRed(), c.getGreen(), c.getBlue(), 0);
            g2.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), r,
                    new float[]{0f, 1f}, new Color[]{c, clear}));
            g2.fillRect(0, 0, (int) (cx + r) + 1, (int) (cy + r) + 1);
        }
    }

    /** Scrollable column whose width tracks the viewport, so text wraps. */
    static class Page extends JPanel implements Scrollable {
        Page() {
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBackground(Theme.BG);
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle r, int o, int d) {
            return 24;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle r, int o, int d) {
            return r.height - 48;
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return false;
        }
    }

    // ------------------------------------------------------------------- buttons

    enum Style { PRIMARY, DARK, GHOST, CHIP, CHIP_GHOST, NAV, NAV_ACTIVE }

    /** Rounded, custom-painted button. */
    static class PillButton extends JButton {
        private Style style;

        PillButton(String text, Style style) {
            super(text);
            this.style = style;
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            applyStyle();
        }

        void setStyle(Style style) {
            this.style = style;
            applyStyle();
            repaint();
        }

        @Override
        public void setFont(Font font) {
            super.setFont(font == null ? null : Theme.withFallback(font, getText()));
        }

        private void applyStyle() {
            switch (style) {
                case PRIMARY:
                    setFont(Theme.bold(15f));
                    setForeground(Color.WHITE);
                    setBorder(new EmptyBorder(14, 28, 14, 28));
                    break;
                case DARK:
                    setFont(Theme.bold(14f));
                    setForeground(Color.WHITE);
                    setBorder(new EmptyBorder(11, 20, 11, 20));
                    break;
                case GHOST:
                    setFont(Theme.bold(14f));
                    setForeground(Theme.INK_2);
                    setBorder(new EmptyBorder(11, 20, 11, 20));
                    break;
                case CHIP:
                    setFont(Theme.bold(12.5f));
                    setForeground(Theme.PRIMARY);
                    setBorder(new EmptyBorder(6, 13, 6, 13));
                    break;
                case CHIP_GHOST:
                    setFont(Theme.bold(12.5f));
                    setForeground(Theme.MUTED);
                    setBorder(new EmptyBorder(6, 13, 6, 13));
                    break;
                case NAV:
                    setFont(Theme.font(Font.PLAIN, 14f));
                    setForeground(new Color(0xC7D2FE));
                    setBorder(new EmptyBorder(8, 16, 8, 16));
                    break;
                case NAV_ACTIVE:
                    setFont(Theme.bold(14f));
                    setForeground(Color.WHITE);
                    setBorder(new EmptyBorder(8, 16, 8, 16));
                    break;
                default:
                    break;
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int w = getWidth();
            int h = getHeight();
            boolean hover = getModel().isRollover();
            boolean pressed = getModel().isPressed();
            float arc = (style == Style.CHIP || style == Style.CHIP_GHOST || style == Style.NAV
                    || style == Style.NAV_ACTIVE) ? h : 14;
            RoundRectangle2D shape = new RoundRectangle2D.Float(0, 0, w - 1, h - 1, arc, arc);
            switch (style) {
                case PRIMARY:
                    g2.setPaint(new GradientPaint(0, 0, hover ? new Color(0x7C83F7) : Theme.PRIMARY_2,
                            w, h, pressed ? new Color(0x3730A3) : Theme.PRIMARY));
                    g2.fill(shape);
                    break;
                case DARK:
                    g2.setColor(hover ? new Color(0x1E293B) : Theme.INK);
                    g2.fill(shape);
                    break;
                case GHOST:
                    g2.setColor(hover ? Color.WHITE : new Color(255, 255, 255, 0));
                    g2.fill(shape);
                    g2.setColor(Theme.LINE);
                    g2.setStroke(new BasicStroke(1.5f));
                    g2.draw(shape);
                    break;
                case CHIP:
                    g2.setColor(hover ? new Color(0xE0E7FF) : Theme.PRIMARY_SOFT);
                    g2.fill(shape);
                    g2.setColor(new Color(0xE0E7FF));
                    g2.draw(shape);
                    break;
                case CHIP_GHOST:
                    g2.setColor(hover ? Theme.FIELD_BG : Color.WHITE);
                    g2.fill(shape);
                    g2.setColor(Theme.LINE);
                    g2.draw(shape);
                    break;
                case NAV:
                    if (hover) {
                        g2.setColor(new Color(255, 255, 255, 20));
                        g2.fill(shape);
                    }
                    break;
                case NAV_ACTIVE:
                    g2.setColor(new Color(255, 255, 255, 36));
                    g2.fill(shape);
                    break;
                default:
                    break;
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    // -------------------------------------------------------------------- inputs

    /** Text field with a grey placeholder. */
    static class HintField extends JTextField {
        private final String hint;

        HintField(String hint) {
            this.hint = hint;
            setFont(Theme.regular(15f));
            setForeground(Theme.INK);
            setCaretColor(Theme.PRIMARY);
            setOpaque(false);
            setBorder(new EmptyBorder(10, 12, 10, 12));
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (getText().isEmpty() && hint != null) {
                Graphics2D g2 = smooth(g);
                g2.setColor(new Color(0x94A3B8));
                g2.setFont(getFont());
                FontMetrics fm = g2.getFontMetrics();
                Insets in = getInsets();
                g2.drawString(hint, in.left, (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
                g2.dispose();
            }
        }
    }

    /** Label + rounded input box (with optional prefix/suffix) + hint/error line. */
    static class FieldBox extends JPanel {
        private final RoundedPanel box;
        private final JLabel note;
        private final String hint;
        final JComponent input;

        FieldBox(String title, JComponent input, String prefix, String suffix, String hint, boolean optional) {
            this.input = input;
            this.hint = hint == null ? " " : hint;
            setOpaque(false);
            setLayout(new BorderLayout(0, 6));

            JPanel titleRow = row(6, label(title, Theme.bold(13f), Theme.INK_2));
            if (optional) {
                JLabel tag = label("optional", Theme.regular(11f), Theme.MUTED);
                titleRow.add(tag);
            }
            add(titleRow, BorderLayout.NORTH);

            box = new RoundedPanel(12, Color.WHITE, Theme.LINE, false);
            box.setLayout(new BorderLayout());
            if (prefix != null) {
                box.add(affix(prefix, true), BorderLayout.WEST);
            }
            box.add(input, BorderLayout.CENTER);
            if (suffix != null) {
                box.add(affix(suffix, false), BorderLayout.EAST);
            }
            box.setPreferredSize(new Dimension(120, 44));
            add(box, BorderLayout.CENTER);

            note = label(this.hint, Theme.regular(12f), Theme.MUTED);
            add(note, BorderLayout.SOUTH);

            input.addFocusListener(new java.awt.event.FocusAdapter() {
                @Override
                public void focusGained(java.awt.event.FocusEvent e) {
                    if (note.getForeground() != Theme.RED) {
                        box.setColors(Color.WHITE, Theme.PRIMARY_2);
                    }
                }

                @Override
                public void focusLost(java.awt.event.FocusEvent e) {
                    if (note.getForeground() != Theme.RED) {
                        box.setColors(Color.WHITE, Theme.LINE);
                    }
                }
            });
        }

        private static JLabel affix(String text, boolean left) {
            JLabel l = label(text, Theme.bold(13.5f), Theme.MUTED);
            l.setBorder(left ? new EmptyBorder(0, 14, 0, 0) : new EmptyBorder(0, 0, 0, 14));
            return l;
        }

        void setError(String message) {
            note.setText(message);
            note.setForeground(Theme.RED);
            note.setFont(Theme.bold(12f));
            box.setColors(Theme.RED_SOFT, Theme.RED);
        }

        void clearError() {
            note.setText(hint);
            note.setForeground(Theme.MUTED);
            note.setFont(Theme.regular(12f));
            box.setColors(Color.WHITE, Theme.LINE);
        }

        boolean hasError() {
            return note.getForeground() == Theme.RED;
        }
    }

    static JComboBox<String> combo(java.util.List<String> options) {
        JComboBox<String> c = new JComboBox<>();
        c.addItem("Choose\u2026");
        for (String o : options) {
            c.addItem(o);
        }
        c.setFont(Theme.regular(14.5f));
        c.setOpaque(false);
        c.setBorder(new EmptyBorder(4, 6, 4, 6));
        return c;
    }

    /** Two-option segmented control (e.g. No / Yes). */
    static class Segmented extends RoundedPanel {
        private final JToggleButton[] buttons;
        private final String[] values;

        Segmented(String[] labels, String[] values) {
            super(12, Theme.FIELD_BG, Theme.LINE, false);
            this.values = values;
            setLayout(new GridLayout(1, labels.length, 4, 0));
            setBorder(new EmptyBorder(4, 4, 4, 4));
            ButtonGroup group = new ButtonGroup();
            buttons = new JToggleButton[labels.length];
            for (int i = 0; i < labels.length; i++) {
                JToggleButton b = new SegmentButton(labels[i]);
                group.add(b);
                buttons[i] = b;
                add(b);
            }
            buttons[0].setSelected(true);
            setPreferredSize(new Dimension(120, 44));
        }

        String getValue() {
            for (int i = 0; i < buttons.length; i++) {
                if (buttons[i].isSelected()) {
                    return values[i];
                }
            }
            return values[0];
        }

        void setValue(String value) {
            for (int i = 0; i < buttons.length; i++) {
                if (values[i].equals(value)) {
                    buttons[i].setSelected(true);
                }
            }
            repaint();
        }
    }

    private static class SegmentButton extends JToggleButton {
        SegmentButton(String text) {
            super(text);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setOpaque(false);
            setFont(Theme.bold(13.5f));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addItemListener(e -> repaint());
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            if (isSelected()) {
                g2.setColor(new Color(15, 23, 42, 22));
                g2.fill(new RoundRectangle2D.Float(0, 1, getWidth() - 1, getHeight() - 1, 9, 9));
                g2.setColor(Color.WHITE);
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth() - 1, getHeight() - 2, 9, 9));
            }
            g2.dispose();
            setForeground(isSelected() ? Theme.INK : Theme.MUTED);
            super.paintComponent(g);
        }
    }

    // ------------------------------------------------------------------- visuals

    /** Circular gauge showing how many trees voted "approve". */
    static class VoteRing extends JComponent {
        private final int votes;
        private final int total;
        private final Color color;

        VoteRing(int votes, int total, Color color) {
            this.votes = votes;
            this.total = total;
            this.color = color;
            setPreferredSize(new Dimension(92, 92));
            setMinimumSize(new Dimension(92, 92));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int size = Math.min(getWidth(), getHeight()) - 8;
            int x = (getWidth() - size) / 2;
            int y = (getHeight() - size) / 2;
            g2.setStroke(new BasicStroke(9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.setColor(new Color(255, 255, 255, 45));
            g2.drawOval(x, y, size, size);
            g2.setColor(color);
            double extent = -360.0 * votes / Math.max(1, total);
            g2.draw(new Arc2D.Double(x, y, size, size, 90, extent, Arc2D.OPEN));
            g2.setColor(Color.WHITE);
            g2.setFont(Theme.bold(22f));
            String n = String.valueOf(votes);
            FontMetrics fm = g2.getFontMetrics();
            int tx = getWidth() / 2 - fm.stringWidth(n) / 2;
            int ty = getHeight() / 2 + fm.getAscent() / 2 - 4;
            g2.drawString(n, tx, ty);
            g2.setFont(Theme.bold(10.5f));
            g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.7f));
            String of = "of " + total;
            FontMetrics fm2 = g2.getFontMetrics();
            g2.drawString(of, getWidth() / 2 - fm2.stringWidth(of) / 2, ty + 14);
            g2.dispose();
        }
    }

    /** Labelled horizontal progress bar (0..1). */
    static class FactorBar extends JPanel {
        FactorBar(String title, double value, String help) {
            setOpaque(false);
            setLayout(new BorderLayout(0, 6));
            JPanel top = new JPanel(new BorderLayout());
            top.setOpaque(false);
            top.add(label(title, Theme.bold(13.5f), Theme.INK_2), BorderLayout.WEST);
            top.add(label(Math.round(value * 100) + "%", Theme.bold(13.5f), Theme.INK), BorderLayout.EAST);
            add(top, BorderLayout.NORTH);
            add(new Bar(value), BorderLayout.CENTER);
            add(label(help, Theme.regular(12f), Theme.MUTED), BorderLayout.SOUTH);
        }
    }

    private static class Bar extends JComponent {
        private final double value;

        Bar(double value) {
            this.value = Math.max(0, Math.min(1, value));
            setPreferredSize(new Dimension(100, 10));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            int w = getWidth();
            int h = getHeight();
            g2.setColor(new Color(0xF1F5F9));
            g2.fill(new RoundRectangle2D.Float(0, 0, w, h, h, h));
            int fw = (int) Math.round(w * value);
            g2.setPaint(new GradientPaint(0, 0, new Color(0x34D399), fw, 0, Theme.GREEN));
            g2.fill(new RoundRectangle2D.Float(0, 0, fw, h, h, h));
            g2.dispose();
        }
    }

    /** Small numbered circle (1, 2, 3 ...). */
    static class Badge extends JComponent {
        private final String text;
        private final Color bg;
        private final Color fg;
        private final int size;

        Badge(String text, Color bg, Color fg, int size) {
            this.text = text;
            this.bg = bg;
            this.fg = fg;
            this.size = size;
            setPreferredSize(new Dimension(size, size));
            setMinimumSize(new Dimension(size, size));
            setMaximumSize(new Dimension(size, size));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            g2.setColor(bg);
            g2.fill(new RoundRectangle2D.Float(0, 0, size, size, size * 0.6f, size * 0.6f));
            g2.setColor(fg);
            g2.setFont(Theme.withFallback(Theme.bold(size * 0.46f), text));
            FontMetrics fm = g2.getFontMetrics();
            g2.drawString(text, (size - fm.stringWidth(text)) / 2, (size + fm.getAscent() - fm.getDescent()) / 2);
            g2.dispose();
        }
    }

    /** Big circle icon with a check mark or exclamation mark. */
    static class ResultIcon extends JComponent {
        private final boolean approved;

        ResultIcon(boolean approved) {
            this.approved = approved;
            setPreferredSize(new Dimension(64, 64));
            setMinimumSize(new Dimension(64, 64));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            Color c = approved ? Theme.GREEN_LIGHT : Theme.RED_LIGHT;
            g2.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 50));
            g2.fillOval(2, 2, 60, 60);
            g2.setColor(c);
            g2.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            if (approved) {
                g2.drawPolyline(new int[]{19, 28, 45}, new int[]{33, 42, 23}, 3);
            } else {
                g2.drawLine(32, 18, 32, 36);
                g2.fillOval(29, 42, 6, 6);
            }
            g2.dispose();
        }
    }

    /** Application logo mark. */
    static class Logo extends JComponent {
        Logo() {
            setPreferredSize(new Dimension(30, 30));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = smooth(g);
            g2.setPaint(new GradientPaint(0, 0, Theme.PRIMARY_2, 30, 30, new Color(0x10B981)));
            g2.fill(new RoundRectangle2D.Float(0, 0, 30, 30, 9, 9));
            g2.setColor(Color.WHITE);
            g2.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(new java.awt.geom.QuadCurve2D.Float(7, 21, 12, 11, 22, 11));
            g2.fillOval(20, 9, 5, 5);
            g2.dispose();
        }
    }

    /** Left-aligned row of items that wraps onto new lines and reports its true height. */
    static class WrapPanel extends JPanel {
        private final int width;
        private final int hgap;
        private final int vgap;

        WrapPanel(int width, int hgap, int vgap) {
            super(new FlowLayout(FlowLayout.LEFT, hgap, vgap));
            this.width = width;
            this.hgap = hgap;
            this.vgap = vgap;
            setOpaque(false);
        }

        @Override
        public Dimension getPreferredSize() {
            int x = 0;
            int rows = 1;
            int rowHeight = 0;
            for (Component c : getComponents()) {
                Dimension d = c.getPreferredSize();
                rowHeight = Math.max(rowHeight, d.height);
                if (x > 0 && x + hgap + d.width > width) {
                    rows++;
                    x = 0;
                }
                x += hgap + d.width;
            }
            return new Dimension(width, rows * (rowHeight + vgap) + vgap);
        }
    }

    /** Horizontal divider line. */
    static JComponent divider() {
        JPanel line = new JPanel();
        line.setBackground(Theme.LINE);
        line.setPreferredSize(new Dimension(10, 1));
        line.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
        return line;
    }

    static void setHandCursor(AbstractButton b) {
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    static JLabel center(JLabel l) {
        l.setHorizontalAlignment(SwingConstants.CENTER);
        return l;
    }

    static EmptyBorder pad(int t, int l, int b, int r) {
        return new EmptyBorder(t, l, b, r);
    }

    static javax.swing.border.Border none() {
        return BorderFactory.createEmptyBorder();
    }
}
