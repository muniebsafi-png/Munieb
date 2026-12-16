package de.texturewahl;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Durchsucht Resourcepacks (ZIP und Ordner), Mod-JARs, heruntergeladene Modrinth-Packs und
 * eigene Texturen und ordnet gefundene PNGs den Eintraegen zu. Jeder Scan baut den Index neu auf,
 * es entstehen also keine Duplikate bei wiederholtem Scannen.
 */
public final class TextureIndex {

    private static final int MAX_PNG = 4 * 1024 * 1024;
    private static final int MAX_JSON = 1024 * 1024;
    private static final int CAP_PER_SOURCE_ENTRY = 40;
    private static final int UNKNOWN_CAP = 400;
    private static final Map<String, String> LEGACY_DIRS = Map.of(
            "end_crystal", "crystal", "respawn_anchor", "anchor", "sword", "schwert");

    private TextureIndex() {
    }

    // ------------------------------------------------------------------ Typen

    /** Eine Textur-Quelle: ZIP, Ordner oder JAR. */
    public static final class Source implements AutoCloseable {
        public final String key;
        public final String name;
        public final String kind;
        private final Path file;
        private final boolean zip;
        private final Map<String, String> paths = new LinkedHashMap<>();
        private ZipFile open;

        Source(String key, String name, String kind, Path file, boolean zip) {
            this.key = key;
            this.name = name;
            this.kind = kind;
            this.file = file;
            this.zip = zip;
        }

        static String norm(String name) {
            String n = name.replace('\\', '/');
            String s;
            if (n.startsWith("assets/")) {
                s = n;
            } else {
                int k = n.indexOf("/assets/");
                if (k < 0) {
                    return null;
                }
                s = n.substring(k + 1);
            }
            return s.toLowerCase(Locale.ROOT);
        }

        void index() throws IOException {
            if (zip) {
                try (ZipFile z = new ZipFile(file.toFile())) {
                    Enumeration<? extends ZipEntry> en = z.entries();
                    int n = 0;
                    while (en.hasMoreElements() && n < 200_000) {
                        ZipEntry e = en.nextElement();
                        if (e.isDirectory()) {
                            continue;
                        }
                        String k = norm(e.getName());
                        if (k != null) {
                            paths.put(k, e.getName());
                            n++;
                        }
                    }
                }
            } else {
                try (Stream<Path> s = Files.walk(file, 32)) {
                    s.filter(Files::isRegularFile).limit(200_000).forEach(p -> {
                        String rel = file.relativize(p).toString();
                        String k = norm(rel);
                        if (k != null) {
                            paths.put(k, rel);
                        }
                    });
                } catch (RuntimeException e) {
                    System.err.println("[TexturWahl] Ordner teilweise gelesen: " + file + " (" + e + ")");
                }
            }
        }

        void openForScan() throws IOException {
            if (zip) {
                open = new ZipFile(file.toFile());
            }
        }

        @Override
        public void close() {
            if (open != null) {
                try {
                    open.close();
                } catch (IOException ignored) {
                }
                open = null;
            }
        }

        public boolean has(String key) {
            return paths.containsKey(key);
        }

        public byte[] read(String key, int max) throws IOException {
            String real = paths.get(key);
            if (real == null) {
                throw new IOException("Datei nicht gefunden: " + key);
            }
            if (zip) {
                ZipFile z = open;
                boolean temp = false;
                if (z == null) {
                    z = new ZipFile(file.toFile());
                    temp = true;
                }
                try {
                    ZipEntry e = z.getEntry(real);
                    if (e == null) {
                        throw new IOException("Eintrag fehlt: " + real);
                    }
                    try (InputStream in = z.getInputStream(e)) {
                        byte[] b = in.readNBytes(max + 1);
                        if (b.length > max) {
                            throw new IOException("Datei zu gross: " + real);
                        }
                        return b;
                    }
                } finally {
                    if (temp) {
                        z.close();
                    }
                }
            }
            Path p = file.resolve(real).normalize();
            if (!p.startsWith(file.normalize())) {
                throw new IOException("Ungueltiger Pfad");
            }
            if (Files.size(p) > max) {
                throw new IOException("Datei zu gross: " + real);
            }
            return Files.readAllBytes(p);
        }
    }

    /** Eine erkannte Textur. */
    public static final class Cand {
        public final String id;
        public final String entryId;
        public final String name;
        public final String path;
        public final String how;
        public final Source src;
        public String hash = "";
        public String note = "";
        public final List<String> alsoIn = new ArrayList<>();

        Cand(Source src, String entryId, String path, String how) {
            this.src = src;
            this.entryId = entryId;
            this.path = path;
            this.how = how;
            this.id = src.key + "|" + path;
            String n = path.substring(path.lastIndexOf('/') + 1);
            this.name = n.toLowerCase(Locale.ROOT).endsWith(".png") ? n.substring(0, n.length() - 4) : n;
        }

        public byte[] read() throws IOException {
            return src.read(path, MAX_PNG);
        }

        public String origin() {
            return src.kind + ": " + src.name;
        }
    }

    public record Snapshot(Map<String, List<Cand>> byEntry, List<Cand> unknown, int packs, int mods,
                           int textures) {
    }

    private record Match(Entries.Entry entry, boolean folderOk, String folder) {
    }

    private static volatile Snapshot snap = new Snapshot(Map.of(), List.of(), 0, 0, 0);
    private static volatile boolean scanned = false;
    private static volatile boolean scanning = false;

    public static Snapshot get() {
        return snap;
    }

    public static boolean hasScanned() {
        return scanned;
    }

    public static boolean isScanning() {
        return scanning;
    }

    public static int count(String entryId) {
        List<Cand> l = snap.byEntry().get(entryId);
        return l == null ? 0 : l.size();
    }

    public static int countFrom(String sourceKey) {
        int n = 0;
        for (List<Cand> l : snap.byEntry().values()) {
            for (Cand c : l) {
                if (c.src.key.equals(sourceKey)) {
                    n++;
                }
            }
        }
        return n;
    }

    public static void scanAsync(Runnable done) {
        Thread t = new Thread(() -> {
            try {
                scanNow();
            } catch (Exception e) {
                System.err.println("[TexturWahl] Scan fehlgeschlagen: " + e);
            }
            if (done != null) {
                done.run();
            }
        }, "TexturWahl-Scan");
        t.setDaemon(true);
        t.start();
    }

    // ------------------------------------------------------------------- Scan

    public static synchronized Snapshot scanNow() {
        scanning = true;
        try {
            Map<String, List<Cand>> raw = new LinkedHashMap<>();
            for (Entries.Entry e : Entries.ALL) {
                raw.put(e.id(), new ArrayList<>());
            }
            List<Cand> unknown = new ArrayList<>();
            Map<String, String> manual = Store.manual();
            int packs = 0;
            int mods = 0;

            for (Source s : discoverPacks()) {
                if (scanOne(s, raw, unknown, manual)) {
                    packs++;
                }
            }
            for (Source s : discoverMods()) {
                if (scanOne(s, raw, unknown, manual)) {
                    mods++;
                }
            }
            scanOwn(raw);

            int total = 0;
            Map<String, List<Cand>> result = new LinkedHashMap<>();
            for (Map.Entry<String, List<Cand>> en : raw.entrySet()) {
                result.put(en.getKey(), dedupe(en.getValue()));
                total += result.get(en.getKey()).size();
            }
            unknown.sort(Comparator.comparing((Cand c) -> c.src.name.toLowerCase(Locale.ROOT))
                    .thenComparing(c -> c.name));
            Snapshot s = new Snapshot(result, List.copyOf(unknown), packs, mods, total);
            snap = s;
            scanned = true;
            Preview.clear();
            return s;
        } finally {
            scanning = false;
        }
    }

    private static boolean scanOne(Source s, Map<String, List<Cand>> raw, List<Cand> unknown,
                                   Map<String, String> manual) {
        try {
            s.index();
            s.openForScan();
            scanSource(s, raw, unknown, manual);
            return true;
        } catch (Exception | StackOverflowError e) {
            System.err.println("[TexturWahl] " + s.name + " uebersprungen: " + e);
            return false;
        } finally {
            s.close();
        }
    }

    private static List<Source> discoverPacks() {
        List<Source> list = new ArrayList<>();
        Path rp = FabricLoader.getInstance().getGameDir().resolve("resourcepacks");
        if (Files.isDirectory(rp)) {
            try (Stream<Path> st = Files.list(rp)) {
                for (Path p : st.sorted().toList()) {
                    String n = p.getFileName().toString();
                    if (n.equalsIgnoreCase(TexturWahl.PACK_NAME)) {
                        continue;
                    }
                    if (Files.isDirectory(p)) {
                        list.add(new Source("pack:" + n, n, "Pack", p, false));
                    } else if (n.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                        list.add(new Source("pack:" + n, n.substring(0, n.length() - 4), "Pack", p, true));
                    }
                }
            } catch (IOException e) {
                System.err.println("[TexturWahl] resourcepacks nicht lesbar: " + e);
            }
        }
        Path dl = TexturWahl.downloadsDir();
        if (Files.isDirectory(dl)) {
            try (Stream<Path> st = Files.list(dl)) {
                for (Path p : st.sorted().toList()) {
                    String n = p.getFileName().toString();
                    if (n.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                        list.add(new Source("pack:dl-" + n, n.substring(0, n.length() - 4) + " (Modrinth)",
                                "Pack", p, true));
                    }
                }
            } catch (IOException e) {
                System.err.println("[TexturWahl] downloads nicht lesbar: " + e);
            }
        }
        return list;
    }

    private static List<Source> discoverMods() {
        List<Source> list = new ArrayList<>();
        Path mods = FabricLoader.getInstance().getGameDir().resolve("mods");
        if (!Files.isDirectory(mods)) {
            return list;
        }
        try (Stream<Path> st = Files.list(mods)) {
            for (Path p : st.sorted().toList()) {
                String n = p.getFileName().toString();
                String l = n.toLowerCase(Locale.ROOT);
                if (!l.endsWith(".jar") || l.startsWith("texturewahl") || l.startsWith("fabric-api")
                        || l.startsWith("fabric_api")) {
                    continue;
                }
                list.add(new Source("mod:" + n, n.substring(0, n.length() - 4), "Mod", p, true));
            }
        } catch (IOException e) {
            System.err.println("[TexturWahl] mods nicht lesbar: " + e);
        }
        return list;
    }

    private static void scanOwn(Map<String, List<Cand>> raw) {
        for (Entries.Entry e : Entries.ALL) {
            List<Path> dirs = new ArrayList<>();
            dirs.add(TexturWahl.ownDir(e.id()));
            String legacy = LEGACY_DIRS.get(e.id());
            if (legacy != null) {
                dirs.add(TexturWahl.configDir().resolve(legacy));
            } else {
                dirs.add(TexturWahl.configDir().resolve(e.id()));
            }
            for (Path dir : dirs) {
                if (!Files.isDirectory(dir)) {
                    continue;
                }
                Source own = new Source("own:" + dir.getFileName() + "/" + e.id(), "Eigene Texturen", "Eigene",
                        dir, false);
                try (Stream<Path> st = Files.list(dir)) {
                    for (Path p : st.sorted().toList()) {
                        String fn = p.getFileName().toString();
                        if (Files.isRegularFile(p) && fn.toLowerCase(Locale.ROOT).endsWith(".png")) {
                            own.paths.put(fn.toLowerCase(Locale.ROOT), fn);
                        }
                    }
                } catch (IOException ex) {
                    continue;
                }
                int n = 0;
                for (String key : own.paths.keySet()) {
                    if (n++ >= 200) {
                        break;
                    }
                    Cand c = makeCand(own, e.id(), key, "eigene");
                    if (c != null) {
                        raw.get(e.id()).add(c);
                    }
                }
            }
        }
    }

    private static void scanSource(Source s, Map<String, List<Cand>> raw, List<Cand> unknown,
                                   Map<String, String> manual) {
        Set<String> used = new HashSet<>();
        Map<String, Integer> counts = new HashMap<>();
        for (String p : new ArrayList<>(s.paths.keySet())) {
            if (!p.endsWith(".png")) {
                continue;
            }
            String[] seg = p.split("/", 4);
            if (seg.length < 4 || !seg[2].equals("textures")) {
                continue;
            }
            String ns = seg[1];
            String rest = seg[3];
            Entries.Entry e = null;
            String how = null;
            if (ns.equals("minecraft")) {
                e = Entries.EXACT.get(rest);
                if (e != null) {
                    how = "exact";
                }
            }
            if (e == null) {
                String mid = manual.get(s.key + "|" + p);
                if (mid != null) {
                    e = Entries.BY_ID.get(mid);
                    if (e != null) {
                        how = "manuell";
                    }
                }
            }
            Match m = null;
            if (e == null) {
                m = match(rest);
                if (m != null && m.folderOk()) {
                    e = m.entry();
                    how = "name";
                }
            }
            if (e == null) {
                if (m != null && unknown.size() < UNKNOWN_CAP) {
                    Cand u = makeCand(s, null, p, "unbekannt");
                    if (u != null) {
                        u.note = "Name erinnert an " + m.entry().display() + ", liegt aber im Ordner \""
                                + (m.folder().isEmpty() ? "(kein)" : m.folder()) + "\"";
                        unknown.add(u);
                    }
                }
                continue;
            }
            tryAdd(s, e, p, how, raw, used, counts);
        }

        // Texturreferenzen aus Modell-JSONs (z.B. Packs mit eigenen Dateinamen)
        for (Entries.Entry e : Entries.ALL) {
            for (String itemId : e.itemIds()) {
                String tex = resolveModelTexture(s, itemId);
                if (tex != null && tex.endsWith(".png") && s.has(tex)) {
                    tryAdd(s, e, tex, "modell", raw, used, counts);
                }
            }
        }
    }

    private static void tryAdd(Source s, Entries.Entry e, String p, String how, Map<String, List<Cand>> raw,
                               Set<String> used, Map<String, Integer> counts) {
        if (!used.add(e.id() + "|" + p)) {
            return;
        }
        if (counts.merge(e.id(), 1, Integer::sum) > CAP_PER_SOURCE_ENTRY) {
            return;
        }
        Cand c = makeCand(s, e.id(), p, how);
        if (c != null) {
            raw.get(e.id()).add(c);
        }
    }

    private static Cand makeCand(Source s, String entryId, String path, String how) {
        try {
            byte[] b = s.read(path, MAX_PNG);
            if (b.length < 8 || (b[0] & 0xFF) != 0x89 || b[1] != 'P' || b[2] != 'N' || b[3] != 'G') {
                return null;
            }
            Cand c = new Cand(s, entryId, path, how);
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            StringBuilder sb = new StringBuilder();
            for (byte x : md.digest(b)) {
                sb.append(String.format("%02x", x));
            }
            c.hash = sb.toString();
            return c;
        } catch (Exception e) {
            return null;
        }
    }

    private static List<Cand> dedupe(List<Cand> list) {
        Map<String, Cand> byHash = new LinkedHashMap<>();
        List<Cand> sorted = new ArrayList<>(list);
        sorted.sort(Comparator.comparingInt((Cand c) -> kindRank(c.src.kind))
                .thenComparing(c -> c.src.name.toLowerCase(Locale.ROOT))
                .thenComparing(c -> c.name));
        for (Cand c : sorted) {
            Cand prim = byHash.get(c.hash);
            if (prim == null) {
                byHash.put(c.hash, c);
            } else if (!prim.origin().equals(c.origin()) && !prim.alsoIn.contains(c.origin())) {
                prim.alsoIn.add(c.origin());
            }
        }
        return List.copyOf(byHash.values());
    }

    private static int kindRank(String kind) {
        return switch (kind) {
            case "Eigene" -> 0;
            case "Pack" -> 1;
            default -> 2;
        };
    }

    // ------------------------------------------------------------ Erkennung

    private static Set<String> tokens(String stem) {
        return Arrays.stream(stem.split("[_\\-.\\s]+")).filter(t -> !t.isEmpty()).collect(Collectors.toSet());
    }

    private static Match match(String rest) {
        int slash = rest.lastIndexOf('/');
        String folderPath = slash < 0 ? "" : rest.substring(0, slash);
        String stem = rest.substring(slash + 1, rest.length() - 4);
        String top = folderPath.isEmpty() ? "" : folderPath.split("/")[0];
        String folder = top.equals("items") ? "item" : top.equals("blocks") ? "block" : top;
        Set<String> t = tokens(stem);
        for (Entries.Entry e : Entries.ALL) {
            if (matches(e.id(), t, stem)) {
                return new Match(e, e.folders().contains(folder), folder);
            }
        }
        return null;
    }

    private static boolean any(Set<String> t, String... words) {
        for (String w : words) {
            if (t.contains(w)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matches(String id, Set<String> t, String stem) {
        boolean variant = any(t, "pulling", "standby", "arrow", "firework", "charged", "loaded");
        return switch (id) {
            case "sword" -> t.contains("sword");
            case "axe" -> t.contains("axe");
            case "bow" -> t.contains("bow") && !variant;
            case "crossbow" -> t.contains("crossbow") && !variant;
            case "trident" -> t.contains("trident");
            case "spear" -> t.contains("spear");
            case "mace" -> t.contains("mace");
            case "pickaxe" -> t.contains("pickaxe");
            case "shovel" -> t.contains("shovel");
            case "hoe" -> t.contains("hoe");
            case "golden_apple" -> t.contains("golden") && t.contains("apple") && !t.contains("enchanted");
            case "enchanted_golden_apple" -> t.contains("enchanted") && t.contains("apple");
            case "totem" -> t.contains("totem");
            case "cobweb" -> t.contains("cobweb");
            case "end_crystal" -> t.contains("end") && t.contains("crystal");
            case "respawn_anchor" -> t.contains("respawn") && t.contains("anchor")
                    && !any(t, "bottom", "side0", "side1", "side2", "side3", "side4", "off");
            case "ender_pearl" -> t.contains("ender") && t.contains("pearl");
            case "wind_charge" -> t.contains("wind") && t.contains("charge");
            case "arrow" -> stem.equals("arrow");
            case "xp_bottle" -> (t.contains("experience") || t.contains("xp")) && t.contains("bottle");
            case "obsidian" -> stem.equals("obsidian");
            case "crying_obsidian" -> t.contains("crying") && t.contains("obsidian");
            case "glowstone" -> stem.equals("glowstone");
            case "tnt" -> t.contains("tnt") && !any(t, "minecart", "top", "bottom");
            default -> false;
        };
    }

    // --------------------------------------------------------- Modell-JSONs

    private static String assetKey(String ref, String type, String ext) {
        String ns = "minecraft";
        String path = ref;
        int c = ref.indexOf(':');
        if (c >= 0) {
            ns = ref.substring(0, c);
            path = ref.substring(c + 1);
        }
        return ("assets/" + ns + "/" + type + "/" + path + ext).toLowerCase(Locale.ROOT);
    }

    private static String findModelRef(JsonElement e, int depth) {
        if (e == null || depth > 12) {
            return null;
        }
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            JsonElement direct = o.get("model");
            if (direct != null && direct.isJsonPrimitive()) {
                return direct.getAsString();
            }
            for (Map.Entry<String, JsonElement> en : o.entrySet()) {
                String r = findModelRef(en.getValue(), depth + 1);
                if (r != null) {
                    return r;
                }
            }
        } else if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) {
                String r = findModelRef(x, depth + 1);
                if (r != null) {
                    return r;
                }
            }
        }
        return null;
    }

    private static String resolveModelTexture(Source s, String itemId) {
        try {
            String ref = null;
            String defKey = "assets/minecraft/items/" + itemId + ".json";
            if (s.has(defKey)) {
                String json = new String(s.read(defKey, MAX_JSON), StandardCharsets.UTF_8);
                ref = findModelRef(JsonParser.parseString(json), 0);
            }
            if (ref == null) {
                ref = "minecraft:item/" + itemId;
            }
            String modelKey = assetKey(ref, "models", ".json");
            if (!s.has(modelKey)) {
                return null;
            }
            JsonElement root = JsonParser.parseString(new String(s.read(modelKey, MAX_JSON),
                    StandardCharsets.UTF_8));
            if (!root.isJsonObject() || !root.getAsJsonObject().has("textures")
                    || !root.getAsJsonObject().get("textures").isJsonObject()) {
                return null;
            }
            JsonObject tex = root.getAsJsonObject().getAsJsonObject("textures");
            JsonElement l = tex.get("layer0");
            if (l == null || !l.isJsonPrimitive()) {
                l = null;
                for (Map.Entry<String, JsonElement> en : tex.entrySet()) {
                    if (en.getValue().isJsonPrimitive()) {
                        l = en.getValue();
                        break;
                    }
                }
            }
            if (l == null) {
                return null;
            }
            String t = l.getAsString();
            if (t.startsWith("#")) {
                return null;
            }
            return assetKey(t, "textures", ".png");
        } catch (Exception ex) {
            return null;
        }
    }
}
