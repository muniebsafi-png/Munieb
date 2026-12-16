package de.texturewahl;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/** Kachel-Auswahl aller gefundenen Texturen eines Eintrags mit Vorschau, APPLY und RESET. */
public class TextureSelectScreen extends Screen {

    private static final int TILE_W = 130;
    private static final int TILE_H = 44;
    private static final int TILE_GAP = 4;
    private static final int PANEL_W = 140;

    private final Entries.Entry entry;
    private List<TextureIndex.Cand> cands = List.of();
    private int page = 0;
    private int perPage = 1;
    private TextureIndex.Cand pending;
    private boolean pendingInit = false;
    private volatile String status = "";
    private ButtonWidget applyBtn;
    private final List<int[]> tiles = new ArrayList<>();

    public TextureSelectScreen(Entries.Entry entry) {
        super(Text.literal(entry.display()));
        this.entry = entry;
    }

    @Override
    protected void init() {
        tiles.clear();
        cands = TextureIndex.get().byEntry().getOrDefault(entry.id(), List.of());

        Store.Sel active = Store.selection(entry.id());
        if (!pendingInit) {
            pendingInit = true;
            if (active != null) {
                for (TextureIndex.Cand c : cands) {
                    if (c.id.equals(active.candId)) {
                        pending = c;
                        break;
                    }
                }
            }
        }
        if (pending != null && !cands.contains(pending)) {
            pending = null;
        }

        int margin = 10;
        int gridTop = 36;
        int gridW = this.width - 2 * margin - PANEL_W - 10;
        int cols = Math.max(1, gridW / (TILE_W + TILE_GAP));
        int rows = Math.max(1, (this.height - gridTop - 40) / (TILE_H + TILE_GAP));
        perPage = cols * rows;
        int pages = Math.max(1, (cands.size() + perPage - 1) / perPage);
        page = Math.min(page, pages - 1);

        for (int i = 0; i < perPage; i++) {
            int idx = page * perPage + i;
            if (idx >= cands.size()) {
                break;
            }
            final TextureIndex.Cand c = cands.get(idx);
            int x = margin + (i % cols) * (TILE_W + TILE_GAP);
            int y = gridTop + (i / cols) * (TILE_H + TILE_GAP);
            this.addDrawableChild(ButtonWidget.builder(Text.literal(""), b -> {
                        pending = c;
                        if (applyBtn != null) {
                            applyBtn.active = true;
                        }
                        status = "";
                    })
                    .dimensions(x, y, TILE_W, TILE_H).build());
            tiles.add(new int[]{x, y, idx});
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
                .dimensions(margin + 150, by, 24, 18).build();
        next.active = page < pages - 1;
        this.addDrawableChild(next);

        int px = this.width - margin - PANEL_W;
        applyBtn = ButtonWidget.builder(Text.literal("APPLY"), b -> applyChoice())
                .dimensions(px, this.height - 74, PANEL_W, 20).build();
        applyBtn.active = pending != null;
        this.addDrawableChild(applyBtn);
        this.addDrawableChild(ButtonWidget.builder(Text.literal("RESET"), b -> resetChoice())
                .dimensions(px, this.height - 50, PANEL_W, 20).build());
    }

    private void applyChoice() {
        if (pending == null) {
            return;
        }
        try {
            Store.apply(entry, pending);
            Store.ensurePackEnabled(this.client);
            this.client.reloadResources();
            status = "Angewendet: " + pending.name + " (" + pending.src.name + ")";
        } catch (IOException e) {
            status = "Fehler: " + e.getMessage();
        }
    }

    private void resetChoice() {
        try {
            Store.reset(entry);
            Store.ensurePackEnabled(this.client);
            this.client.reloadResources();
            status = entry.display() + " zur\u00fcckgesetzt (Original-Textur)";
        } catch (IOException e) {
            status = "Fehler: " + e.getMessage();
        }
    }

    /** Eigene PNG per Drag &amp; Drop hinzufuegen. */
    @Override
    public void onFilesDropped(List<Path> paths) {
        int added = 0;
        for (Path p : paths) {
            String name = p.getFileName().toString();
            if (!name.toLowerCase().endsWith(".png")) {
                continue;
            }
            try {
                Path dir = TexturWahl.ownDir(entry.id());
                Files.createDirectories(dir);
                Files.copy(p, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
                added++;
            } catch (IOException e) {
                status = "Fehler beim Kopieren: " + e.getMessage();
            }
        }
        if (added > 0) {
            status = added + " Textur(en) hinzugef\u00fcgt - Scan l\u00e4uft ...";
            TextureIndex.scanAsync(() -> this.client.execute(() -> {
                status = "Texturen aktualisiert";
                if (this.client.currentScreen == this) {
                    this.clearAndInit();
                }
            }));
        } else {
            status = "Nur .png-Dateien werden angenommen";
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int margin = 10;
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.literal(entry.display() + " - Textur w\u00e4hlen (gilt f\u00fcr alle Materialvarianten)"),
                this.width / 2, 8, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.literal(cands.size() + " Textur(en) gefunden, Seite " + (page + 1)),
                this.width / 2, 20, 0xFF888888);

        Store.Sel active = Store.selection(entry.id());
        if (cands.isEmpty()) {
            context.drawTextWithShadow(this.textRenderer, Text.literal("Keine Texturen gefunden."),
                    margin, 44, 0xFFFFFFFF);
            context.drawTextWithShadow(this.textRenderer,
                    Text.literal("Lege Resourcepacks in den Ordner resourcepacks,"), margin, 58, 0xFFAAAAAA);
            context.drawTextWithShadow(this.textRenderer,
                    Text.literal("nutze Modrinth oder ziehe eine PNG ins Fenster."), margin, 70, 0xFFAAAAAA);
        }

        for (int[] t : tiles) {
            TextureIndex.Cand c = cands.get(t[2]);
            int x = t[0];
            int y = t[1];
            Preview.draw(context, Preview.get(c), x + 4, y + 4, 36);
            int tw = TILE_W - 48;
            context.drawTextWithShadow(this.textRenderer, Text.literal(Ui.fit(this.textRenderer, c.name, tw)),
                    x + 44, y + 6, 0xFFFFFFFF);
            context.drawTextWithShadow(this.textRenderer,
                    Text.literal(Ui.fit(this.textRenderer, c.src.name, tw)), x + 44, y + 18, 0xFFAAAAAA);
            boolean isActive = active != null && active.candId.equals(c.id);
            String badge = isActive ? "AKTIV" : c.src.kind + (c.alsoIn.isEmpty() ? "" : " +" + c.alsoIn.size());
            context.drawTextWithShadow(this.textRenderer, Text.literal(badge), x + 44, y + 30,
                    isActive ? 0xFF55FF55 : 0xFF777777);
            if (c == pending) {
                Ui.border(context, x, y, TILE_W, TILE_H, 0xFFFFD24A);
            } else if (isActive) {
                Ui.border(context, x, y, TILE_W, TILE_H, 0xFF55FF55);
            }
        }

        int px = this.width - margin - PANEL_W;
        context.drawTextWithShadow(this.textRenderer, Text.literal("Vorschau"), px, 26, 0xFFFFD24A);
        if (pending != null) {
            Preview.draw(context, Preview.get(pending), px + (PANEL_W - 96) / 2, 38, 96);
            int ty = 140;
            context.drawTextWithShadow(this.textRenderer,
                    Text.literal(Ui.fit(this.textRenderer, pending.name, PANEL_W)), px, ty, 0xFFFFFFFF);
            context.drawTextWithShadow(this.textRenderer,
                    Text.literal(Ui.fit(this.textRenderer, pending.origin(), PANEL_W)), px, ty + 11, 0xFFAAAAAA);
            context.drawTextWithShadow(this.textRenderer,
                    Text.literal(Ui.fit(this.textRenderer, "Erkannt: " + pending.how, PANEL_W)),
                    px, ty + 22, 0xFF888888);
            if (!pending.alsoIn.isEmpty()) {
                context.drawTextWithShadow(this.textRenderer,
                        Text.literal(Ui.fit(this.textRenderer, "Auch in: " + String.join(", ", pending.alsoIn),
                                PANEL_W)), px, ty + 33, 0xFF888888);
            }
        } else {
            context.fill(px + (PANEL_W - 96) / 2, 38, px + (PANEL_W - 96) / 2 + 96, 134, 0xFF1E1E1E);
            context.drawCenteredTextWithShadow(this.textRenderer, Text.literal("Textur anklicken"),
                    px + PANEL_W / 2, 82, 0xFF777777);
        }

        String s = status;
        if (s.isEmpty()) {
            s = "PNG ins Fenster ziehen = eigene Textur hinzuf\u00fcgen";
            context.drawCenteredTextWithShadow(this.textRenderer, Text.literal(s), this.width / 2,
                    this.height - 9, 0xFF666666);
        } else {
            context.drawCenteredTextWithShadow(this.textRenderer, Text.literal(s), this.width / 2,
                    this.height - 9, 0xFFFFFF55);
        }
    }

    @Override
    public void close() {
        this.client.setScreen(new DesignScreen());
    }
}
