package de.texturewahl;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Modrinth-Browser: Resource Packs suchen, herunterladen und die passenden
 * Texturen (Crystal, Anchor, Totem, Schwert, Mace) in die Bibliothek importieren.
 */
public class ModrinthScreen extends Screen {

    private static final String API = "https://api.modrinth.com/v2";
    private static final String MC_VERSION = "1.21.11";
    private static final int PAGE = 6;
    private static final long MAX_BYTES = 150L * 1024 * 1024;

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    private record Hit(String id, String slug, String title, String author, String license, long downloads) {
    }

    private TextFieldWidget field;
    private String query = "";
    private int offset = 0;
    private boolean started = false;
    private volatile boolean busy = false;
    private volatile String status = "";
    private volatile List<Hit> hits = new ArrayList<>();

    public ModrinthScreen() {
        super(Text.literal("TexturWahl - Modrinth"));
    }

    @Override
    protected void init() {
        int cx = this.width / 2;

        field = new TextFieldWidget(this.textRenderer, cx - 150, 30, 210, 20, Text.literal("Suche"));
        field.setMaxLength(60);
        field.setText(query);
        this.addDrawableChild(field);

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Suchen"), b -> {
                    offset = 0;
                    search();
                })
                .dimensions(cx + 65, 30, 85, 20).build());

        List<Hit> current = hits;
        int y = 58;
        for (Hit h : current) {
            final Hit hit = h;
            this.addDrawableChild(ButtonWidget.builder(Text.literal(label(hit)), b -> importPack(hit))
                    .dimensions(cx - 150, y, 300, 20).build());
            y += 22;
        }

        int pagerY = 58 + PAGE * 22 + 4;
        ButtonWidget prev = ButtonWidget.builder(Text.literal("<"), b -> {
                    offset = Math.max(0, offset - PAGE);
                    search();
                })
                .dimensions(cx - 150, pagerY, 40, 20).build();
        prev.active = offset > 0;
        this.addDrawableChild(prev);

        ButtonWidget next = ButtonWidget.builder(Text.literal(">"), b -> {
                    offset += PAGE;
                    search();
                })
                .dimensions(cx + 110, pagerY, 40, 20).build();
        next.active = current.size() >= PAGE;
        this.addDrawableChild(next);

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Zur\u00fcck"),
                        b -> this.client.setScreen(new MainMenuScreen()))
                .dimensions(cx - 50, pagerY + 30, 100, 20).build());

        if (!started) {
            started = true;
            search();
        }
    }

    private static String label(Hit h) {
        String title = h.title();
        if (title.length() > 26) {
            title = title.substring(0, 25) + "...";
        }
        String author = h.author();
        if (author.length() > 14) {
            author = author.substring(0, 13) + "...";
        }
        return title + " - " + author + " [" + h.license() + ", " + compact(h.downloads()) + "]";
    }

    private static String compact(long n) {
        if (n >= 1_000_000) {
            return (n / 100_000) / 10.0 + "M";
        }
        if (n >= 1_000) {
            return (n / 100) / 10.0 + "k";
        }
        return Long.toString(n);
    }

    // ------------------------------------------------------------------ Suche

    private void search() {
        if (busy) {
            return;
        }
        if (field != null) {
            query = field.getText().trim();
        }
        final String q = query;
        final int off = offset;
        runTask("Suche laeuft ...", () -> {
            String facets = "[[\"project_type:resourcepack\"],[\"versions:" + MC_VERSION + "\"]]";
            String url = API + "/search?query=" + enc(q)
                    + "&facets=" + enc(facets)
                    + "&limit=" + PAGE
                    + "&offset=" + off
                    + "&index=downloads";
            JsonObject root = JsonParser.parseString(getString(url)).getAsJsonObject();
            List<Hit> result = new ArrayList<>();
            for (JsonElement e : root.getAsJsonArray("hits")) {
                JsonObject o = e.getAsJsonObject();
                result.add(new Hit(
                        str(o, "project_id"),
                        str(o, "slug"),
                        str(o, "title"),
                        str(o, "author"),
                        str(o, "license"),
                        o.has("downloads") ? o.get("downloads").getAsLong() : 0L));
            }
            hits = result;
            status = result.isEmpty() ? "Nichts gefunden" : "Pack anklicken = herunterladen und Texturen importieren";
        });
    }

    // ----------------------------------------------------------------- Import

    private void importPack(Hit hit) {
        if (busy) {
            return;
        }
        runTask("Lade " + hit.title() + " ...", () -> {
            String versionsUrl = API + "/project/" + hit.id() + "/version?game_versions="
                    + enc("[\"" + MC_VERSION + "\"]");
            JsonArray versions = JsonParser.parseString(getString(versionsUrl)).getAsJsonArray();
            if (versions.isEmpty()) {
                throw new IOException("Keine Version fuer " + MC_VERSION);
            }
            JsonArray files = versions.get(0).getAsJsonObject().getAsJsonArray("files");
            JsonObject file = null;
            for (JsonElement e : files) {
                JsonObject f = e.getAsJsonObject();
                if (!str(f, "filename").toLowerCase().endsWith(".zip")) {
                    continue;
                }
                boolean primary = f.has("primary") && f.get("primary").getAsBoolean();
                if (file == null || primary) {
                    file = f;
                }
            }
            if (file == null) {
                throw new IOException("Keine ZIP-Datei im Pack");
            }
            if (file.has("size") && file.get("size").getAsLong() > MAX_BYTES) {
                throw new IOException("Pack zu gross (max. 150 MB)");
            }

            Path tmp = Files.createTempFile("texturewahl-", ".zip");
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(str(file, "url")))
                        .header("User-Agent", userAgent())
                        .timeout(Duration.ofMinutes(5))
                        .GET().build();
                HttpResponse<Path> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofFile(tmp,
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING));
                if (resp.statusCode() != 200) {
                    throw new IOException("Download: HTTP " + resp.statusCode());
                }
                Path dl = TexturWahl.downloadsDir();
                Files.createDirectories(dl);
                String safe = hit.slug().replaceAll("[^a-zA-Z0-9_-]", "_");
                Files.copy(tmp, dl.resolve(safe + ".zip"), StandardCopyOption.REPLACE_EXISTING);
                writeCredits(hit);
                status = "Scanne " + hit.title() + " ...";
                TextureIndex.scanNow();
                int count = TextureIndex.countFrom("pack:dl-" + safe + ".zip");
                if (count == 0) {
                    status = "Keine passenden Texturen in " + hit.title() + " gefunden";
                } else {
                    status = count + " Textur(en) aus " + hit.title() + " erkannt - unter \"Mod gestalten\" w\u00e4hlbar";
                }
            } finally {
                Files.deleteIfExists(tmp);
            }
        });
    }

    private static void writeCredits(Hit hit) throws IOException {
        Path file = TexturWahl.configDir().resolve("CREDITS.txt");
        String line = hit.title() + " von " + hit.author() + " (Lizenz: " + hit.license()
                + ") - https://modrinth.com/resourcepack/" + hit.slug() + System.lineSeparator();
        Files.writeString(file, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    // ------------------------------------------------------------------ Hilfen

    private interface Task {
        void run() throws Exception;
    }

    /** Fuehrt eine Aufgabe im Hintergrund aus und baut danach die Oberflaeche neu auf. */
    private void runTask(String startStatus, Task task) {
        busy = true;
        status = startStatus;
        Thread t = new Thread(() -> {
            try {
                task.run();
            } catch (Exception e) {
                status = "Fehler: " + (e.getMessage() == null ? e.toString() : e.getMessage());
            } finally {
                busy = false;
                if (this.client != null) {
                    this.client.execute(() -> {
                        if (this.client.currentScreen == this) {
                            this.clearAndInit();
                        }
                    });
                }
            }
        }, "TexturWahl-Modrinth");
        t.setDaemon(true);
        t.start();
    }

    private static String userAgent() {
        return "TexturWahl/1.0.0 (Fabric client mod)";
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
    }

    private static String getString(String url) throws IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", userAgent())
                .timeout(Duration.ofSeconds(30))
                .GET().build();
        HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() != 200) {
            throw new IOException("HTTP " + resp.statusCode());
        }
        return resp.body();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 12, 0xFFFFFFFF);
        int pagerY = 58 + PAGE * 22 + 4;
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.literal("Seite " + (offset / PAGE + 1)), this.width / 2, pagerY + 6, 0xFFAAAAAA);
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.literal("Texturen gehoeren den Autoren - Credits: config/texturewahl/CREDITS.txt"),
                this.width / 2, pagerY + 56, 0xFF888888);
        String s = status;
        if (!s.isEmpty()) {
            context.drawCenteredTextWithShadow(this.textRenderer, Text.literal(s),
                    this.width / 2, this.height - 20, 0xFFFFFF55);
        }
    }

    @Override
    public void close() {
        this.client.setScreen(new MainMenuScreen());
    }
}
