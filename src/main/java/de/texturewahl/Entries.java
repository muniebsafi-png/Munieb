package de.texturewahl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Alle gestaltbaren Eintraege. Ein Eintrag deckt alle Materialvarianten ab. */
public final class Entries {

    public static final String TEX = "assets/minecraft/textures/";

    public static final String G_WEAPONS = "Waffen";
    public static final String G_TOOLS = "Werkzeuge";
    public static final String G_PVP = "PvP-Items";
    public static final String G_BLOCKS = "Bl\u00f6cke";

    /**
     * @param candidates Vanilla-Pfade (relativ zu textures/), die als Kandidaten erkannt werden
     * @param targets    Pfade, die beim Anwenden ueberschrieben werden
     * @param siblings   true: fehlende Zieldateien kommen aus demselben Pack, sonst die gewaehlte Textur
     * @param folders    erlaubte Textur-Ordner (item, block, entity) fuer Namens-Erkennung
     * @param itemIds    Item-IDs fuer die Modell-Aufloesung (models/item/&lt;id&gt;.json)
     */
    public record Entry(String id, String display, String group, List<String> candidates, List<String> targets,
                        boolean siblings, Set<String> folders, List<String> itemIds) {
    }

    public static final List<Entry> ALL = new ArrayList<>();
    public static final Map<String, Entry> BY_ID = new LinkedHashMap<>();
    /** Vanilla-Pfad (relativ zu textures/) -> Eintrag. */
    public static final Map<String, Entry> EXACT = new LinkedHashMap<>();

    private static final String[] MATERIALS = {"wooden", "stone", "copper", "iron", "golden", "diamond", "netherite"};

    private Entries() {
    }

    private static void put(Entry e) {
        ALL.add(e);
        BY_ID.put(e.id(), e);
        for (String c : e.candidates()) {
            EXACT.put(c, e);
        }
    }

    private static List<String> idsOf(List<String> paths) {
        List<String> ids = new ArrayList<>();
        for (String p : paths) {
            String n = p.substring(p.lastIndexOf('/') + 1);
            ids.add(n.substring(0, n.length() - 4));
        }
        return ids;
    }

    private static void family(String group, String id, String display, String suffix) {
        List<String> p = new ArrayList<>();
        for (String m : MATERIALS) {
            p.add("item/" + m + "_" + suffix + ".png");
        }
        put(new Entry(id, display, group, p, p, false, Set.of("item"), idsOf(p)));
    }

    private static void single(String group, String id, String display, String folder, String path) {
        List<String> p = List.of(path);
        put(new Entry(id, display, group, p, p, false, Set.of(folder), idsOf(p)));
    }

    private static void multi(String group, String id, String display, Set<String> folders, String cand,
                              List<String> targets, List<String> itemIds) {
        put(new Entry(id, display, group, List.of(cand), targets, true, folders, itemIds));
    }

    static {
        // Waffen
        family(G_WEAPONS, "sword", "Schwerter", "sword");
        family(G_WEAPONS, "axe", "\u00c4xte", "axe");
        multi(G_WEAPONS, "bow", "B\u00f6gen", Set.of("item"), "item/bow.png",
                List.of("item/bow.png", "item/bow_pulling_0.png", "item/bow_pulling_1.png",
                        "item/bow_pulling_2.png"), List.of("bow"));
        multi(G_WEAPONS, "crossbow", "Armbr\u00fcste", Set.of("item"), "item/crossbow_standby.png",
                List.of("item/crossbow_standby.png", "item/crossbow_pulling_0.png", "item/crossbow_pulling_1.png",
                        "item/crossbow_pulling_2.png", "item/crossbow_arrow.png", "item/crossbow_firework.png"),
                List.of("crossbow"));
        single(G_WEAPONS, "trident", "Dreizack", "item", "item/trident.png");
        family(G_WEAPONS, "spear", "Speere", "spear");
        single(G_WEAPONS, "mace", "Mace", "item", "item/mace.png");

        // Werkzeuge
        family(G_TOOLS, "pickaxe", "Spitzhacken", "pickaxe");
        family(G_TOOLS, "shovel", "Schaufeln", "shovel");
        family(G_TOOLS, "hoe", "Hacken", "hoe");

        // PvP-Items
        single(G_PVP, "golden_apple", "Goldapfel", "item", "item/golden_apple.png");
        single(G_PVP, "enchanted_golden_apple", "Verzauberter Goldapfel", "item", "item/enchanted_golden_apple.png");
        single(G_PVP, "totem", "Totem", "item", "item/totem_of_undying.png");
        single(G_PVP, "cobweb", "Cobweb", "block", "block/cobweb.png");
        put(new Entry("end_crystal", "End Crystal", G_PVP, List.of("entity/end_crystal/end_crystal.png"),
                List.of("entity/end_crystal/end_crystal.png"), false, Set.of("entity", "item"), List.of()));
        multi(G_PVP, "respawn_anchor", "Respawn Anchor", Set.of("block"), "block/respawn_anchor_top.png",
                List.of("block/respawn_anchor_top.png", "block/respawn_anchor_top_off.png",
                        "block/respawn_anchor_bottom.png", "block/respawn_anchor_side0.png",
                        "block/respawn_anchor_side1.png", "block/respawn_anchor_side2.png",
                        "block/respawn_anchor_side3.png", "block/respawn_anchor_side4.png"), List.of());
        single(G_PVP, "ender_pearl", "Enderperle", "item", "item/ender_pearl.png");
        single(G_PVP, "wind_charge", "Wind Charge", "item", "item/wind_charge.png");
        single(G_PVP, "arrow", "Pfeil", "item", "item/arrow.png");
        single(G_PVP, "xp_bottle", "XP-Flasche", "item", "item/experience_bottle.png");

        // Bloecke
        single(G_BLOCKS, "obsidian", "Obsidian", "block", "block/obsidian.png");
        single(G_BLOCKS, "crying_obsidian", "Weinender Obsidian", "block", "block/crying_obsidian.png");
        single(G_BLOCKS, "glowstone", "Glowstone", "block", "block/glowstone.png");
        multi(G_BLOCKS, "tnt", "TNT", Set.of("block"), "block/tnt_side.png",
                List.of("block/tnt_side.png", "block/tnt_top.png", "block/tnt_bottom.png"), List.of());
    }
}
