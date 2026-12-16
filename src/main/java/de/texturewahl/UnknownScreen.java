package de.texturewahl;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.List;

/** Unbekannte Texturen anzeigen und manuell einem Eintrag zuordnen. */
public class UnknownScreen extends Screen {

    private static final int PANEL_W = 150;

    private List<TextureIndex.Cand> unknown = List.of();
    private int page = 0;
    private int perPage = 1;
    private TextureIndex.Cand selected;
    private int targetIndex = 0;
    private volatile String status = "";
    private ButtonWidget targetBtn;
    private ButtonWidget assignBtn;

    public UnknownScreen() {
        super(Text.literal("Unbekannte Texturen"));
    }

    @Override
    protected void init() {
        unknown = TextureIndex.get().unknown();
        if (selected != null && !unknown.contains(selected)) {
            selected = null;
        }
        int margin = 10;
        int rowH = 20;
        int listW = this.width - 2 * margin - PANEL_W - 10;
        perPage = Math.max(1, (this.height - 36 - 40) / rowH);
        int pages = Math.max(1, (unknown.size() + perPage - 1) / perPage);
        page = Math.min(page, pages - 1);

        for (int i = 0; i < perPage; i++) {
            int idx = page * perPage + i;
            if (idx >= unknown.size()) {
                break;
            }
            final TextureIndex.Cand c = unknown.get(idx);
            String label = c.name + " (" + c.src.name + ")";
            this.addDrawableChild(ButtonWidget.builder(Text.literal(Ui.fit(this.textRenderer, label, listW - 8)),
                            b -> {
                                selected = c;
                                assignBtn.active = true;
                            })
                    .dimensions(margin, 36 + i * rowH, listW, rowH - 2).build());
        }

        int by = this.height - 28;
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Zur\u00fcck"),
                        b -> this.client.setScreen(new DesignScreen()))
                .dimensions(margin, by, 80, 18).build());
        ButtonWidget prev = ButtonWidget.builder(Text.literal("<"), b -> {
                    page = Math.max(0, page - 1);
                    this.clearAndInit();
                })
                .dimensions(margin + 90, by, 24, 18).build();
        prev.active = page > 0;
        this.addDrawableChild(prev);
        ButtonWidget next = ButtonWidget.builder(Text.literal(">"), b -> {
                    page++;
                    this.clearAndInit();
                })
                .dimensions(margin + 120, by, 24, 18).build();
        next.active = page < pages - 1;
        this.addDrawableChild(next);

        int px = this.width - margin - PANEL_W;
        targetBtn = ButtonWidget.builder(targetLabel(), b -> {
                    targetIndex = (targetIndex + 1) % Entries.ALL.size();
                    targetBtn.setMessage(targetLabel());
                })
                .dimensions(px, this.height - 74, PANEL_W, 20).build();
        this.addDrawableChild(targetBtn);
        assignBtn = ButtonWidget.builder(Text.literal("Zuordnen"), b -> assign())
                .dimensions(px, this.height - 50, PANEL_W, 20).build();
        assignBtn.active = selected != null;
        this.addDrawableChild(assignBtn);
    }

    private Text targetLabel() {
        return Text.literal("Ziel: " + Entries.ALL.get(targetIndex).display());
    }

    private void assign() {
        if (selected == null) {
            return;
        }
        Entries.Entry e = Entries.ALL.get(targetIndex);
        Store.assign(selected.id, e.id());
        status = "Zugeordnet zu " + e.display() + " - Scan l\u00e4uft ...";
        selected = null;
        TextureIndex.scanAsync(() -> this.client.execute(() -> {
            status = "Zuordnung gespeichert";
            if (this.client.currentScreen == this) {
                this.clearAndInit();
            }
        }));
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 8, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.literal(unknown.size() + " nicht eindeutig erkannt - Eintrag w\u00e4hlen, Ziel setzen, zuordnen"),
                this.width / 2, 20, 0xFF888888);
        if (unknown.isEmpty()) {
            context.drawTextWithShadow(this.textRenderer, Text.literal("Keine unbekannten Texturen."),
                    10, 44, 0xFFFFFFFF);
        }
        int px = this.width - 10 - PANEL_W;
        if (selected != null) {
            Preview.draw(context, Preview.get(selected), px + (PANEL_W - 64) / 2, 36, 64);
            context.drawTextWithShadow(this.textRenderer,
                    Text.literal(Ui.fit(this.textRenderer, selected.name, PANEL_W)), px, 106, 0xFFFFFFFF);
            context.drawTextWithShadow(this.textRenderer,
                    Text.literal(Ui.fit(this.textRenderer, selected.origin(), PANEL_W)), px, 117, 0xFFAAAAAA);
            context.drawTextWithShadow(this.textRenderer,
                    Text.literal(Ui.fit(this.textRenderer, selected.path, PANEL_W)), px, 128, 0xFF888888);
            context.drawTextWithShadow(this.textRenderer,
                    Text.literal(Ui.fit(this.textRenderer, selected.note, PANEL_W)), px, 139, 0xFF888888);
        }
        if (!status.isEmpty()) {
            context.drawCenteredTextWithShadow(this.textRenderer, Text.literal(status), this.width / 2,
                    this.height - 9, 0xFFFFFF55);
        }
    }

    @Override
    public void close() {
        this.client.setScreen(new DesignScreen());
    }
}
