package de.texturewahl;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.ResourcePackManager;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

/** Speichert Auswahl und manuelle Zuordnungen und schreibt die Texturen ins Resource Pack. */
public final class Store {

    /** Gespeicherte Auswahl eines Eintrags. */
    public static final class Sel {
        public String candId;
        public String name;
        public String origin;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int MAX_PNG = 4 * 1024 * 1024;
    private static final int MAX_JSON = 1024 * 1024;

    private static Map<String, Sel> selections;
    private static Map<String, String> manual;

    private Store() {
    }

    private static Path selFile() {
        return TexturWahl.configDir().resolve("selection.json");
    }

    private static Path manualFile() {
        return TexturWahl.configDir().resolve("manual.json");
    }

    private static synchronized void load() {
        if (selections != null) {
            return;
        }
        selections = new LinkedHashMap<>();
        manual = new LinkedHashMap<>();
        try {
            if (Files.exists(selFile())) {
                Type t = new TypeToken<Map<String, Sel>>() { }.getType();
                Map<String, Sel> m = GSON.fromJson(Files.readString(selFile(), StandardCharsets.UTF_8), t);
                if (m != null) {
                    selections.putAll(m);
                }
            }
        } catch (Exception e) {
            System.err.println("[TexturWahl] selection.json nicht lesbar: " + e);
        }
        try {
            if (Files.exists(manualFile())) {
                Type t = new TypeToken<Map<String, String>>() { }.getType();
                Map<String, String> m = GSON.fromJson(Files.readString(manualFile(), StandardCharsets.UTF_8), t);
                if (m != null) {
                    manual.putAll(m);
                }
            }
        } catch (Exception e) {
            System.err.println("[TexturWahl] manual.json nicht lesbar: " + e);
        }
    }

    private static void saveSelections() {
        try {
            Files.createDirectories(TexturWahl.configDir());
            Files.writeString(selFile(), GSON.toJson(selections), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[TexturWahl] selection.json nicht speicherbar: " + e);
        }
    }

    public static synchronized Sel selection(String entryId) {
        load();
        return selections.get(entryId);
    }

    public static synchronized Map<String, String> manual() {
        load();
        return new LinkedHashMap<>(manual);
    }

    public static synchronized void assign(String candId, String entryId) {
        load();
        manual.put(candId, entryId);
        try {
            Files.createDirectories(TexturWahl.configDir());
            Files.writeString(manualFile(), GSON.toJson(manual), StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("[TexturWahl] manual.json nicht speicherbar: " + e);
        }
    }

    // ------------------------------------------------------------ Anwenden

    /** Schreibt die Textur fuer alle Ziele des Eintrags ins Resource Pack und merkt sich die Auswahl. */
    public static synchronized void apply(Entries.Entry e, TextureIndex.Cand c) throws IOException {
        load();
        byte[] main = c.read();
        String mainMeta = c.src.has(c.path + ".mcmeta") ? c.path + ".mcmeta" : null;
        for (String target : e.targets()) {
            byte[] data = main;
            String metaKey = mainMeta;
            if (e.siblings()) {
                int slash = c.path.lastIndexOf('/');
                if (slash > 0) {
                    String sib = c.path.substring(0, slash + 1) + target.substring(target.lastIndexOf('/') + 1);
                    if (!sib.equals(c.path) && c.src.has(sib)) {
                        try {
                            data = c.src.read(sib, MAX_PNG);
                            metaKey = c.src.has(sib + ".mcmeta") ? sib + ".mcmeta" : null;
                        } catch (IOException ex) {
                            data = main;
                            metaKey = mainMeta;
                        }
                    }
                }
            }
            Path out = TexturWahl.packDir().resolve(Entries.TEX + target);
            Files.createDirectories(out.getParent());
            Path meta = out.resolveSibling(out.getFileName() + ".mcmeta");
            if (metaKey != null) {
                Files.write(out, data);
                Files.write(meta, c.src.read(metaKey, MAX_JSON));
            } else {
                Files.write(out, firstFrame(data));
                Files.deleteIfExists(meta);
            }
        }
        Sel s = new Sel();
        s.candId = c.id;
        s.name = c.name;
        s.origin = c.origin();
        selections.put(e.id(), s);
        saveSelections();
    }

    /** Stellt die Original-Minecraft-Textur wieder her. */
    public static synchronized void reset(Entries.Entry e) throws IOException {
        load();
        for (String target : e.targets()) {
            Path out = TexturWahl.packDir().resolve(Entries.TEX + target);
            Files.deleteIfExists(out);
            Files.deleteIfExists(out.resolveSibling(out.getFileName() + ".mcmeta"));
        }
        selections.remove(e.id());
        saveSelections();
    }

    /** Animierte Streifen ohne .mcmeta werden auf den ersten Frame zugeschnitten. */
    private static byte[] firstFrame(byte[] data) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(data));
            if (img == null) {
                return data;
            }
            int w = img.getWidth();
            int h = img.getHeight();
            if (h > w && h % w == 0) {
                BufferedImage frame = img.getSubimage(0, 0, w, w);
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                if (ImageIO.write(frame, "png", bos)) {
                    return bos.toByteArray();
                }
            }
        } catch (Exception ignored) {
        }
        return data;
    }

    /** Aktiviert das Pack "TextureWahl" und setzt es an die oberste Stelle (hoechste Prioritaet). */
    public static void ensurePackEnabled(MinecraftClient client) {
        try {
            ResourcePackManager m = client.getResourcePackManager();
            m.scanPacks();
            String id = "file/" + TexturWahl.PACK_NAME;
            if (m.getProfile(id) == null) {
                return;
            }
            List<String> ids = new ArrayList<>(m.getEnabledIds());
            if (!ids.isEmpty() && ids.get(ids.size() - 1).equals(id)) {
                return;
            }
            ids.remove(id);
            ids.add(id);
            m.setEnabledProfiles(ids);
            client.options.refreshResourcePacks(m);
        } catch (Exception ex) {
            System.err.println("[TexturWahl] Pack konnte nicht aktiviert werden: " + ex);
        }
    }
}
