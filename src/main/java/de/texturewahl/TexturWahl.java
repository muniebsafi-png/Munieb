package de.texturewahl;

import com.mojang.brigadier.Command;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** RDXMALI - TexturWahl: Texture-Customizer fuer Minecraft 1.21.11 (Fabric, Client). */
public class TexturWahl implements ClientModInitializer {

    public static final String PACK_NAME = "TextureWahl";

    /** Mitgelieferte Texturen: Ordner in default_textures -> Eintrags-ID. */
    private static final Map<String, String> DEFAULT_MAP = Map.of(
            "crystal", "end_crystal", "anchor", "respawn_anchor", "totem", "totem",
            "schwert", "sword", "mace", "mace");

    private static KeyBinding openKey;

    public static Path configDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("texturewahl");
    }

    public static Path downloadsDir() {
        return configDir().resolve("downloads");
    }

    public static Path ownDir(String entryId) {
        return configDir().resolve("own").resolve(entryId);
    }

    public static Path packDir() {
        return FabricLoader.getInstance().getGameDir().resolve("resourcepacks").resolve(PACK_NAME);
    }

    @Override
    public void onInitializeClient() {
        try {
            Files.createDirectories(configDir());
            installDefaults();
            Path mcmeta = packDir().resolve("pack.mcmeta");
            Files.createDirectories(packDir());
            if (!Files.exists(mcmeta)) {
                String json = "{\"pack\":{\"pack_format\":75,\"min_format\":75,\"max_format\":75,"
                        + "\"description\":\"RDXMALI TexturWahl - von der Mod verwaltet\"}}";
                Files.writeString(mcmeta, json, StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            System.err.println("[TexturWahl] Ordner konnten nicht erstellt werden: " + e);
        }

        // Resourcepacks, Mods und eigene Texturen im Hintergrund indexieren
        TextureIndex.scanAsync(null);

        openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.texturewahl.open",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_K,
                KeyBinding.Category.create(Identifier.of("texturewahl", "main"))));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openKey.wasPressed()) {
                if (client.currentScreen == null) {
                    client.setScreen(new MainMenuScreen());
                }
            }
        });

        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof GameMenuScreen) {
                Screens.getButtons(screen).add(ButtonWidget.builder(Text.literal("RDXMALI"),
                                b -> client.setScreen(new MainMenuScreen()))
                        .dimensions(8, 8, 90, 20).build());
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ClientCommandManager.literal("texturewahl").executes(ctx -> {
                    MinecraftClient client = MinecraftClient.getInstance();
                    client.send(() -> client.setScreen(new MainMenuScreen()));
                    return Command.SINGLE_SUCCESS;
                })));
    }

    /** Kopiert die mitgelieferten Texturen beim ersten Start in die Ordner "Eigene Texturen". */
    private static void installDefaults() throws IOException {
        Path marker = configDir().resolve(".defaults_installed");
        if (Files.exists(marker)) {
            return;
        }
        try (InputStream idx = TexturWahl.class.getResourceAsStream("/default_textures/index.txt")) {
            if (idx != null) {
                for (String line : new String(idx.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    line = line.trim();
                    int slash = line.indexOf('/');
                    if (slash < 1) {
                        continue;
                    }
                    String id = DEFAULT_MAP.get(line.substring(0, slash));
                    if (id == null) {
                        continue;
                    }
                    Files.createDirectories(ownDir(id));
                    Path out = ownDir(id).resolve(line.substring(slash + 1));
                    if (Files.exists(out)) {
                        continue;
                    }
                    try (InputStream in = TexturWahl.class.getResourceAsStream("/default_textures/" + line)) {
                        if (in != null) {
                            Files.copy(in, out);
                        }
                    }
                }
            }
        }
        Files.createFile(marker);
    }
}
