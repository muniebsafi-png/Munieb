package de.texturewahl;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Hauptmenue (Taste K): RDXMALI, Strich, drei Menuepunkte. */
public class MainMenuScreen extends Screen {

    // 5x7-Pixelschrift fuer den Schriftzug "RDXMALI" (unabhaengig von Minecraft-Skalierung).
    private static final String[][] GLYPHS = {
            {"1111.", "1...1", "1...1", "1111.", "1.1..", "1..1.", "1...1"}, // R
            {"1111.", "1...1", "1...1", "1...1", "1...1", "1...1", "1111."}, // D
            {"1...1", "1...1", ".1.1.", "..1..", ".1.1.", "1...1", "1...1"}, // X
            {"1...1", "11.11", "1.1.1", "1.1.1", "1...1", "1...1", "1...1"}, // M
            {".111.", "1...1", "1...1", "11111", "1...1", "1...1", "1...1"}, // A
            {"1....", "1....", "1....", "1....", "1....", "1....", "11111"}, // L
            {"11111", "..1..", "..1..", "..1..", "..1..", "..1..", "11111"}  // I
    };

    private volatile String status = "";
    private boolean busy = false;

    public MainMenuScreen() {
        super(Text.literal("RDXMALI"));
    }

    private int pixelSize() {
        return Math.max(2, Math.min(6, (this.width - 40) / 41));
    }

    private int lineY() {
        return 20 + 7 * pixelSize() + 12;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int y = lineY() + 22;
        int w = Math.min(220, this.width - 40);

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Mods \u00fcberpr\u00fcfen"), b -> checkMods())
                .dimensions(cx - w / 2, y, w, 22).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Modrinth \u00f6ffnen"),
                        b -> this.client.setScreen(new ModrinthScreen()))
                .dimensions(cx - w / 2, y + 28, w, 22).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Mod gestalten"),
                        b -> this.client.setScreen(new DesignScreen()))
                .dimensions(cx - w / 2, y + 56, w, 22).build());
    }

    private void checkMods() {
        if (busy) {
            return;
        }
        busy = true;
        status = "Scan l\u00e4uft ...";
        TextureIndex.scanAsync(() -> {
            TextureIndex.Snapshot s = TextureIndex.get();
            status = s.packs() + " Resourcepack(s), " + s.mods() + " Mod(s) durchsucht - "
                    + s.textures() + " Texturen zugeordnet, " + s.unknown().size() + " unbekannt";
            busy = false;
        });
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int cx = this.width / 2;
        int ps = pixelSize();
        int total = 7 * 5 * ps + 6 * ps;
        int x = cx - total / 2;
        int y = 20;
        for (String[] glyph : GLYPHS) {
            for (int row = 0; row < 7; row++) {
                for (int col = 0; col < 5; col++) {
                    if (glyph[row].charAt(col) == '1') {
                        int px = x + col * ps;
                        int py = y + row * ps;
                        context.fill(px + 1, py + 1, px + ps + 1, py + ps + 1, 0xFF3A3A3A);
                        context.fill(px, py, px + ps, py + ps, 0xFFFFFFFF);
                    }
                }
            }
            x += 6 * ps;
        }
        int lineW = Math.min(this.width - 40, 320);
        context.fill(cx - lineW / 2, lineY(), cx + lineW / 2, lineY() + 2, 0xFFFFFFFF);

        String s = status;
        if (!s.isEmpty()) {
            context.drawCenteredTextWithShadow(this.textRenderer, Text.literal(s), cx, this.height - 16,
                    0xFFFFFF55);
        }
    }

    @Override
    public void close() {
        this.client.setScreen(null);
    }
}
