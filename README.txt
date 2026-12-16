RDXMALI - TexturWahl (Minecraft 1.21.11, Fabric, Java 21, Mod-Version 1.0.0)
===========================================================================

BAUEN
  Auf GitHub hochladen -> Reiter "Actions" -> "Mod bauen" -> Artefakt "texturewahl-mod" (JAR).
  Die JAR zusammen mit der Fabric API in den mods-Ordner legen.

BEDIENUNG
  Taste K (aenderbar unter Steuerung), Befehl /texturewahl oder Knopf "RDXMALI" im Pause-Menue.

  Hauptmenue (RDXMALI)
    1. Mods ueberpruefen  - scannt resourcepacks, mods, Modrinth-Downloads und eigene Texturen neu
    2. Modrinth oeffnen   - Resourcepacks suchen und herunterladen (landen in config/texturewahl/downloads)
    3. Mod gestalten      - Gestaltungsmenue

  Gestaltungsmenue (jedes Item hat einen eigenen Eintrag, Zahl = gefundene Texturen, * = angewendet)
    Waffen:      Schwerter, Aexte, Boegen, Armbrueste, Dreizack, Speere, Mace
    Werkzeuge:   Spitzhacken, Schaufeln, Hacken
    PvP-Items:   Goldapfel, Verzauberter Goldapfel, Totem, Cobweb, End Crystal, Respawn Anchor,
                 Enderperle, Wind Charge, Pfeil, XP-Flasche
    Bloecke:     Obsidian, Weinender Obsidian, Glowstone, TNT
    (Mace war nicht in der Liste, ist aber aus der alten Version erhalten geblieben.)

  Texturauswahl
    Kachel anklicken = vormerken (Vorschau rechts). APPLY uebernimmt, RESET stellt das Original
    wieder her. Das Menue bleibt offen. Eigene PNG per Drag & Drop ins Fenster ziehen.

MATERIALUNABHAENGIG
  "Schwerter" gilt fuer Holz, Stein, Kupfer, Eisen, Gold, Diamant und Netherit zugleich. Genauso
  Aexte, Speere, Spitzhacken, Schaufeln und Hacken. Bogen/Armbrust/Anchor/TNT: gehoeren mehrere
  Dateien zum Item (z.B. bow_pulling_0..2), werden sie aus demselben Pack uebernommen; fehlen sie
  dort, wird die gewaehlte Textur verwendet.

SCANNER
  Quellen: resourcepacks (ZIP und entpackte Ordner, auch mit zusaetzlichem Unterordner),
  Mod-JARs im mods-Ordner (ohne Fabric API und diese Mod), Modrinth-Downloads, eigene Texturen.
  Erkennung in dieser Reihenfolge:
    1. exakter Minecraft-Pfad (assets/minecraft/textures/...)
    2. Modell-/Item-JSONs (assets/minecraft/items und models/item -> layer0)
    3. Dateiname (Woerter wie sword, totem, golden_apple) im passenden Ordner (item/block/entity)
  Unklare Treffer (z.B. Blocktextur mit Schwert im Namen) kommen NICHT in die Auswahl, sondern
  unter "Unbekannte Texturen" und koennen dort manuell einem Eintrag zugeordnet werden.
  Identische Texturen (gleicher Hash) erscheinen einmal, "+N" zeigt weitere Quellen. Verschiedene
  Texturen desselben Items aus verschiedenen Packs bleiben getrennt waehlbar (Packname auf der Kachel).
  Jeder Scan baut den Index neu auf, es gibt keine Duplikate. Kaputte ZIPs werden uebersprungen.

ANWENDEN IM SPIEL
  Die Mod schreibt die Texturen in das Resource Pack "TextureWahl" (resourcepacks/TextureWahl),
  aktiviert es und setzt es an die oberste Stelle (hoechste Prioritaet), dann laedt sie die
  Ressourcen neu. Auswahl: config/texturewahl/selection.json (bleibt nach Neustart erhalten).
  Manuelle Zuordnungen: config/texturewahl/manual.json. Credits der Modrinth-Packs: CREDITS.txt.

GRENZEN
  - Vorschau ist 2D (max. 32x32 Raster). Animierte Streifen ohne .mcmeta werden auf Frame 1 gekuerzt.
  - Dreizack: nur das Inventar-Icon (item/trident.png), nicht das 3D-Modell in der Hand.
  - Texturen anderer Autoren: Lizenz beachten.
