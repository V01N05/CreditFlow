package creditflow.ui;

import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Colours and fonts used across the CreditFlow interface. */
public final class Theme {

    private Theme() {
    }

    public static final Color BG = new Color(0xF5F7FB);
    public static final Color SURFACE = Color.WHITE;
    public static final Color INK = new Color(0x0F172A);
    public static final Color INK_2 = new Color(0x334155);
    public static final Color MUTED = new Color(0x64748B);
    public static final Color LINE = new Color(0xE2E8F0);
    public static final Color FIELD_BG = new Color(0xF8FAFC);
    public static final Color PRIMARY = new Color(0x4F46E5);
    public static final Color PRIMARY_2 = new Color(0x6366F1);
    public static final Color PRIMARY_SOFT = new Color(0xEEF2FF);
    public static final Color PRIMARY_LINE = new Color(0xC7D2FE);
    public static final Color GREEN = new Color(0x059669);
    public static final Color GREEN_LIGHT = new Color(0x6EE7B7);
    public static final Color GREEN_SOFT = new Color(0xECFDF5);
    public static final Color RED = new Color(0xE11D48);
    public static final Color RED_LIGHT = new Color(0xFDA4AF);
    public static final Color RED_SOFT = new Color(0xFFF1F2);
    public static final Color AMBER = new Color(0xD97706);
    public static final Color NAVY = new Color(0x0B1437);
    public static final Color NAVY_TEXT = new Color(0xCBD5E1);
    public static final Color INDIGO_TEXT = new Color(0xA5B4FC);

    private static final String FAMILY = pickFamily();

    private static String pickFamily() {
        try {
            if (GraphicsEnvironment.isHeadless()) {
                return Font.SANS_SERIF;
            }
            Set<String> available = new HashSet<>(Arrays.asList(
                    GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
            String forced = System.getProperty("creditflow.font");   // e.g. for layout testing
            if (forced != null && available.contains(forced)) {
                return forced;
            }
            for (String f : new String[]{"Inter", "SF Pro Text", "Helvetica Neue", "Segoe UI", "Roboto",
                    "Noto Sans", "Ubuntu", "Cantarell", "Liberation Sans", "Arial", "DejaVu Sans"}) {
                if (available.contains(f)) {
                    return f;
                }
            }
        } catch (Throwable ignored) {
            // fall through
        }
        return Font.SANS_SERIF;
    }

    public static Font font(int style, float size) {
        return new Font(FAMILY, style, Math.round(size)).deriveFont(size);
    }

    /** Uses the logical SansSerif font (which falls back across fonts) if {@code font} lacks a glyph. */
    public static Font withFallback(Font font, String text) {
        if (text == null || font.canDisplayUpTo(text) == -1) {
            return font;
        }
        return new Font(Font.SANS_SERIF, font.getStyle(), font.getSize()).deriveFont(font.getSize2D());
    }

    public static Font regular(float size) {
        return font(Font.PLAIN, size);
    }

    public static Font bold(float size) {
        return font(Font.BOLD, size);
    }
}
