package de.texturewahl;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/** Gestaltungsmenue: jedes Item als eigener Eintrag, nach Gruppen sortiert. */
public class DesignScreen extends Screen {

    private record Header(int x, int y, String text) {
    }

    private final List<Header> headers = new ArrayList<>();
    private boolean refreshing = false;

    public DesignScreen() {
        super(Text.literal("Mod gestalten"));
    }

    @Override
    protected void init() {
        headers.clear();
        if (!TextureIndex.hasScanned() && !refreshing) {
            refreshing = true;
            TextureIndex.scanAsync(() -> this.client.execute(() -> {
                refreshing = false;
                if (this.client.currentScreen == this) {
                    this.clearAndInit();
                }
            }));
        }

        int margin = 10;
        int gap = 8;
        int colW = (this.width - 2 * margin - 2 * gap) / 3;
        int rowH = Math.max(14, Math.min(20, (this.height - 42 - 34) / 10));
        int x0 = margin;
        int x1 = margin + colW + gap;
        int x2 = margin + 2 * (colW + gap);

        addGroup(Entries.G_WEAPONS, x0, 30, colW, rowH);
        addGroup(Entries.G_PVP, x1, 30, colW, rowH);
        int y = addGroup(Entries.G_TOOLS, x2, 30, colW, rowH);
        addGroup(Entries.G_BLOCKS, x2, y + 6, colW, rowH);

        int by = this.height - 30;
        this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Unbekannte Texturen (" + TextureIndex.get().unknown().size() + ")"),
                        b -> this.client.setScreen(new UnknownScreen()))
                .dimensions(margin, by, 170, 18).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Zur\u00fcck"),
                        b -> this.client.setScreen(new MainMenuScreen()))
                .dimensions(this.width - margin - 100, by, 100, 18).build());
    }

    private int addGroup(String group, int x, int y, int w, int rowH) {
        headers.add(new Header(x, y, group));
        int by = y + 12;
        for (Entries.Entry e : Entries.ALL) {
            if (!e.group().equals(group)) {
                continue;
            }
            final Entries.Entry entry = e;
            String label = (Store.selection(e.id()) != null ? "* " : "") + e.display()
                    + " (" + TextureIndex.count(e.id()) + ")";
            this.addDrawableChild(ButtonWidget.builder(Text.literal(Ui.fit(this.textRenderer, label, w - 10)),
                            b -> this.client.setScreen(new TextureSelectScreen(entry)))
                    .dimensions(x, by, w, rowH - 2).build());
            by += rowH;
        }
        return by;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 8, 0xFFFFFFFF);
        TextureIndex.Snapshot s = TextureIndex.get();
        String info = TextureIndex.isScanning() || !TextureIndex.hasScanned()
                ? "Scan l\u00e4uft ..."
                : s.packs() + " Packs, " + s.mods() + " Mods, " + s.textures() + " Texturen   (* = angewendet)";
        context.drawCenteredTextWithShadow(this.textRenderer, Text.literal(info), this.width / 2, 19, 0xFF888888);
        for (Header h : headers) {
            context.drawTextWithShadow(this.textRenderer, Text.literal(h.text()), h.x(), h.y(), 0xFFFFD24A);
        }
    }

    @Override
    public void close() {
        this.client.setScreen(new MainMenuScreen());
    }
}
