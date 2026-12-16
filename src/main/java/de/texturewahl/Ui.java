package de.texturewahl;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/** Kleine Zeichenhilfen. */
final class Ui {

    private Ui() {
    }

    /** Kuerzt Text mit "..." auf die Breite w (Pixel). */
    static String fit(TextRenderer tr, String s, int w) {
        if (tr.getWidth(s) <= w) {
            return s;
        }
        String t = s;
        while (t.length() > 1 && tr.getWidth(t + "...") > w) {
            t = t.substring(0, t.length() - 1);
        }
        return t + "...";
    }

    static void border(DrawContext ctx, int x, int y, int w, int h, int color) {
        ctx.fill(x, y, x + w, y + 1, color);
        ctx.fill(x, y + h - 1, x + w, y + h, color);
        ctx.fill(x, y, x + 1, y + h, color);
        ctx.fill(x + w - 1, y, x + w, y + h, color);
    }
}
