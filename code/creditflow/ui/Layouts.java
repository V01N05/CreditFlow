package creditflow.ui;

import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Insets;

/** Layout helpers: a fixed-width centred column and wrapping HTML labels. */
final class Layouts {

    /** Width of the main content column, in pixels. */
    static final int CONTENT = 1040;

    private Layouts() {
    }

    /** Centres a fixed-width child horizontally inside a full-width strip. */
    static class Center extends JPanel {
        private final Component child;
        private final int width;

        Center(Component child, int width, Color background) {
            super(null);
            this.child = child;
            this.width = width;
            if (background == null) {
                setOpaque(false);
            } else {
                setBackground(background);
            }
            add(child);
        }

        @Override
        public void doLayout() {
            Insets in = getInsets();
            int h = child.getPreferredSize().height;
            child.setBounds(Math.max(in.left, (getWidth() - width) / 2), in.top, width, h);
        }

        @Override
        public Dimension getPreferredSize() {
            Insets in = getInsets();
            return new Dimension(width + in.left + in.right, child.getPreferredSize().height + in.top + in.bottom);
        }

        @Override
        public Dimension getMaximumSize() {
            return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
        }
    }

    /** Label that wraps text at the given pixel width. */
    static JLabel text(String text, Font font, Color color, int width) {
        String html = "<html><div style='width:" + css(width) + "px'>" + escape(text) + "</div></html>";
        JLabel l = new JLabel(html);
        l.setFont(font);
        l.setForeground(color);
        return l;
    }

    /** Swing's HTML renderer draws CSS px about 4/3 larger; convert real pixels to CSS px. */
    static int css(int pixels) {
        return Math.round(pixels * 0.75f);
    }

    static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    static JComponent fixedWidth(JComponent c, int width) {
        c.setPreferredSize(new Dimension(width, c.getPreferredSize().height));
        return c;
    }
}
