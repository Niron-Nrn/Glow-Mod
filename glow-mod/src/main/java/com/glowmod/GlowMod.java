package com.glowmod;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.command.CommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public class GlowMod implements ClientModInitializer {

    // ── Player glow ───────────────────────────────────────────────────────────
    public static final Set<String> glowingPlayers = new HashSet<>();
    public static boolean glowAll = false;

    // ── Nametag glow ──────────────────────────────────────────────────────────
    public static boolean nametagsEnabled = false;

    // ── Minimap ───────────────────────────────────────────────────────────────
    public static boolean minimapEnabled = false;

    // ── Master-Toggle Snapshot ────────────────────────────────────────────────
    public static boolean masterOff = false;
    public static boolean snapshot_glowAll = false;
    public static boolean snapshot_nametagsEnabled = false;
    public static boolean snapshot_minimapEnabled = false;
    public static final Set<String> snapshot_glowingPlayers = new HashSet<>();
    public static final Set<String> snapshot_glowingBlocks  = new HashSet<>();

    // ── Farben ────────────────────────────────────────────────────────────────
    public static String globalColor = "";
    public static final Map<String, String> playerColors = new HashMap<>();

    // ── Block glow ────────────────────────────────────────────────────────────
    public static final Set<String> glowingBlocks = new HashSet<>();
    public static final Set<BlockPos> pendingOutlines = ConcurrentHashMap.newKeySet();

    public static void scheduleBlockOutline(BlockPos pos) {
        pendingOutlines.add(pos);
    }

    // ── Farb-Konstanten ───────────────────────────────────────────────────────
    private static final List<String> COLORS = Arrays.asList(
        "rot", "gruen", "blau", "gelb", "pink", "cyan", "weiss", "orange", "gold"
    );

    private static final List<String> COMMON_BLOCKS = Arrays.asList(
        "chest", "shulker_box", "barrel", "furnace", "blast_furnace",
        "smoker", "hopper", "dispenser", "dropper", "ancient_debris",
        "gilded_blackstone", "diamond_ore", "deepslate_diamond_ore",
        "emerald_ore", "deepslate_emerald_ore", "gold_ore", "deepslate_gold_ore",
        "iron_ore", "deepslate_iron_ore", "coal_ore", "deepslate_coal_ore",
        "copper_ore", "deepslate_copper_ore", "lapis_ore", "deepslate_lapis_ore",
        "redstone_ore", "deepslate_redstone_ore", "nether_gold_ore",
        "nether_quartz_ore", "spawner", "ender_chest", "trapped_chest",
        "ore", "blackstone", "deepslate"
    );

    @Override
    public void onInitializeClient() {
        ConfigManager.load();
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(BlockOutlineRenderer::render);

        // ── Master-Toggle Keybind (Minus-Taste) ───────────────────────────────
        KeyBinding masterToggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.glowmod.mastertoggle",
            InputUtil.Type.KEYSYM,
            GLFW.GLFW_KEY_MINUS,
            "GlowMod"
        ));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (masterToggleKey.wasPressed()) toggleMaster(client);
        });

        // ── Befehle registrieren ──────────────────────────────────────────────
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {

            // Suggestion-Provider
            SuggestionProvider<FabricClientCommandSource> onlinePlayers = (ctx, builder) -> {
                MinecraftClient client = MinecraftClient.getInstance();
                if (client.getNetworkHandler() != null) {
                    client.getNetworkHandler().getPlayerList().forEach(e ->
                        builder.suggest(e.getProfile().getName()));
                }
                return builder.buildFuture();
            };

            SuggestionProvider<FabricClientCommandSource> glowingPlayersList = (ctx, builder) -> {
                if (glowAll) {
                    MinecraftClient client = MinecraftClient.getInstance();
                    if (client.getNetworkHandler() != null)
                        client.getNetworkHandler().getPlayerList().forEach(e ->
                            builder.suggest(e.getProfile().getName()));
                } else {
                    glowingPlayers.forEach(builder::suggest);
                }
                return builder.buildFuture();
            };

            SuggestionProvider<FabricClientCommandSource> colorSuggestions = (ctx, builder) ->
                CommandSource.suggestMatching(COLORS, builder);

            SuggestionProvider<FabricClientCommandSource> blockSuggestions = (ctx, builder) -> {
                List<String> list = new ArrayList<>(COMMON_BLOCKS);
                list.add("clear");
                return CommandSource.suggestMatching(list, builder);
            };

            // ── /hglow ────────────────────────────────────────────────────────
            dispatcher.register(ClientCommandManager.literal("hglow").executes(ctx -> {
                sendHelp(ctx.getSource());
                return 1;
            }));

            // ── /nglow ────────────────────────────────────────────────────────
            dispatcher.register(ClientCommandManager.literal("nglow").executes(ctx -> {
                nametagsEnabled = !nametagsEnabled;
                ConfigManager.save();
                msg(ctx.getSource(), nametagsEnabled
                    ? "§aNametag-Glow aktiviert §7– Rüstung, Items, Herzen & Ping sichtbar."
                    : "§cNametag-Glow deaktiviert.");
                return 1;
            }));

            // ── /mglow ────────────────────────────────────────────────────────
            dispatcher.register(ClientCommandManager.literal("mglow").executes(ctx -> {
                minimapEnabled = !minimapEnabled;
                ConfigManager.save();
                msg(ctx.getSource(), minimapEnabled ? "§aMinimap aktiviert." : "§cMinimap deaktiviert.");
                return 1;
            }));

            // ── /cglow ────────────────────────────────────────────────────────
            dispatcher.register(ClientCommandManager.literal("cglow")
                .then(ClientCommandManager.argument("farbe", StringArgumentType.word())
                    .suggests(colorSuggestions)
                    .executes(ctx -> {
                        String color = StringArgumentType.getString(ctx, "farbe").toLowerCase();
                        if (color.equals("reset")) {
                            globalColor = "";
                            playerColors.clear();
                            ConfigManager.save();
                            msg(ctx.getSource(), "§7Alle Farben zurückgesetzt.");
                            return 1;
                        }
                        if (!isValidColor(color)) {
                            msg(ctx.getSource(), "§cUnbekannte Farbe: §f" + color);
                            msg(ctx.getSource(), "§7Verfügbar: " + String.join(", ", COLORS));
                            return 0;
                        }
                        globalColor = color;
                        ConfigManager.save();
                        msg(ctx.getSource(), "§aAlle Nametags & Outlines gefärbt in §r" + colorCode(color) + color);
                        return 1;
                    })
                    .then(ClientCommandManager.argument("spieler", StringArgumentType.word())
                        .suggests(onlinePlayers)
                        .executes(ctx -> {
                            String color = StringArgumentType.getString(ctx, "farbe").toLowerCase();
                            String target = StringArgumentType.getString(ctx, "spieler");
                            if (!isValidColor(color)) {
                                msg(ctx.getSource(), "§cUnbekannte Farbe: §f" + color);
                                return 0;
                            }
                            playerColors.put(target, color);
                            ConfigManager.save();
                            msg(ctx.getSource(), "§aNametag + Outline von §f" + target + " §agefärbt in §r" + colorCode(color) + color);
                            return 1;
                        }))));

            // ── /pglow ────────────────────────────────────────────────────────
            dispatcher.register(ClientCommandManager.literal("pglow")
                // /pglow → Liste
                .executes(ctx -> {
                    FabricClientCommandSource src = ctx.getSource();
                    src.sendFeedback(Text.literal("§8§m                                        "));
                    if (glowAll) {
                        src.sendFeedback(Text.literal("  §6§lSpieler-Glow §7– §aAlle Spieler leuchten"));
                    } else {
                        src.sendFeedback(Text.literal("  §6§lSpieler-Glow §7– Aktive Spieler"));
                        if (glowingPlayers.isEmpty()) {
                            src.sendFeedback(Text.literal("  §7Kein Spieler leuchtet aktuell."));
                        } else {
                            glowingPlayers.forEach(p -> src.sendFeedback(Text.literal("  §a✦ §f" + p)));
                        }
                    }
                    src.sendFeedback(Text.literal("§8§m                                        "));
                    return 1;
                })
                // /pglow all
                .then(ClientCommandManager.literal("all").executes(ctx -> {
                    glowAll = true;
                    glowingPlayers.clear();
                    ConfigManager.save();
                    msg(ctx.getSource(), "§aAlle Spieler leuchten jetzt!");
                    return 1;
                }))
                // /pglow clear
                .then(ClientCommandManager.literal("clear")
                    .executes(ctx -> {
                        glowAll = false;
                        glowingPlayers.clear();
                        ConfigManager.save();
                        msg(ctx.getSource(), "§cGlow bei allen Spielern entfernt.");
                        return 1;
                    })
                    // /pglow clear <name>
                    .then(ClientCommandManager.argument("spieler", StringArgumentType.word())
                        .suggests(glowingPlayersList)
                        .executes(ctx -> {
                            String target = StringArgumentType.getString(ctx, "spieler");
                            if (glowAll) {
                                glowAll = false;
                                MinecraftClient client = MinecraftClient.getInstance();
                                if (client.getNetworkHandler() != null)
                                    client.getNetworkHandler().getPlayerList().forEach(e -> {
                                        String n = e.getProfile().getName();
                                        if (!n.equals(target)) glowingPlayers.add(n);
                                    });
                            } else {
                                glowingPlayers.remove(target);
                            }
                            ConfigManager.save();
                            msg(ctx.getSource(), "§cGlow entfernt von §f" + target);
                            return 1;
                        })))
                // /pglow <name>
                .then(ClientCommandManager.argument("spieler", StringArgumentType.word())
                    .suggests(onlinePlayers)
                    .executes(ctx -> {
                        String target = StringArgumentType.getString(ctx, "spieler");
                        if (!glowAll && glowingPlayers.contains(target)) {
                            glowingPlayers.remove(target);
                            msg(ctx.getSource(), "§cGlow entfernt von §f" + target);
                        } else {
                            glowAll = false;
                            glowingPlayers.add(target);
                            msg(ctx.getSource(), "§aGlow aktiviert für §f" + target);
                        }
                        ConfigManager.save();
                        return 1;
                    })));

            // ── /bglow ────────────────────────────────────────────────────────
            dispatcher.register(ClientCommandManager.literal("bglow")
                // /bglow → Liste
                .executes(ctx -> {
                    FabricClientCommandSource src = ctx.getSource();
                    src.sendFeedback(Text.literal("§8§m                                        "));
                    src.sendFeedback(Text.literal("  §6§lBlock-Glow §7– Aktive Blöcke"));
                    src.sendFeedback(Text.literal("§8§m                                        "));
                    if (glowingBlocks.isEmpty()) {
                        src.sendFeedback(Text.literal("  §7Keine Blöcke aktiv."));
                    } else {
                        glowingBlocks.forEach(b -> src.sendFeedback(Text.literal("  §a✦ §f" + b)));
                    }
                    src.sendFeedback(Text.literal("§8§m                                        "));
                    return 1;
                })
                // /bglow <block>
                .then(ClientCommandManager.argument("block", StringArgumentType.word())
                    .suggests(blockSuggestions)
                    .executes(ctx -> {
                        String blockName = StringArgumentType.getString(ctx, "block").toLowerCase();
                        if (blockName.equals("clear")) {
                            glowingBlocks.clear();
                            ConfigManager.save();
                            msg(ctx.getSource(), "§cBlock-Glow bei allen Blöcken entfernt.");
                            return 1;
                        }
                        if (glowingBlocks.contains(blockName)) {
                            glowingBlocks.remove(blockName);
                            msg(ctx.getSource(), "§cBlock-Glow entfernt für: §f" + blockName);
                        } else {
                            glowingBlocks.add(blockName);
                            msg(ctx.getSource(), "§aBlock-Glow aktiviert für: §f" + blockName);
                        }
                        ConfigManager.save();
                        return 1;
                    })));
        });
    }

    // ── Farb-Hilfsmethoden ────────────────────────────────────────────────────
    public static boolean isValidColor(String c) {
        return COLORS.contains(c);
    }

    public static String colorCode(String c) {
        return switch (c) {
            case "rot"    -> "§c";
            case "gruen"  -> "§a";
            case "blau"   -> "§9";
            case "gelb"   -> "§e";
            case "pink"   -> "§d";
            case "cyan"   -> "§b";
            case "weiss"  -> "§f";
            case "orange" -> "§6";
            case "gold"   -> "§6";
            default       -> "§6";
        };
    }

    public static int colorARGB(String c, int alpha) {
        int a = alpha & 0xFF;
        return switch (c) {
            case "rot"    -> (a << 24) | 0xFF5555;
            case "gruen"  -> (a << 24) | 0x55FF55;
            case "blau"   -> (a << 24) | 0x5555FF;
            case "gelb"   -> (a << 24) | 0xFFFF55;
            case "pink"   -> (a << 24) | 0xFF55FF;
            case "cyan"   -> (a << 24) | 0x55FFFF;
            case "weiss"  -> (a << 24) | 0xFFFFFF;
            case "orange" -> (a << 24) | 0xFFAA00;
            case "gold"   -> (a << 24) | 0xFFD700;
            default       -> (a << 24) | 0xFFD700;
        };
    }

    // ── Master-Toggle ─────────────────────────────────────────────────────────
    public static void toggleMaster(MinecraftClient client) {
        if (!masterOff) {
            snapshot_glowAll         = glowAll;
            snapshot_nametagsEnabled = nametagsEnabled;
            snapshot_minimapEnabled  = minimapEnabled;
            snapshot_glowingPlayers.clear();
            snapshot_glowingPlayers.addAll(glowingPlayers);
            snapshot_glowingBlocks.clear();
            snapshot_glowingBlocks.addAll(glowingBlocks);
            glowAll = false; nametagsEnabled = false; minimapEnabled = false;
            glowingPlayers.clear(); glowingBlocks.clear();
            masterOff = true;
            ConfigManager.save();
            if (client.player != null)
                client.player.sendMessage(Text.literal("§7[GlowMod] §cAlle Features deaktiviert. §7(- zum Reaktivieren)"), false);
        } else {
            glowAll         = snapshot_glowAll;
            nametagsEnabled = snapshot_nametagsEnabled;
            minimapEnabled  = snapshot_minimapEnabled;
            glowingPlayers.clear(); glowingPlayers.addAll(snapshot_glowingPlayers);
            glowingBlocks.clear();  glowingBlocks.addAll(snapshot_glowingBlocks);
            masterOff = false;
            ConfigManager.save();
            if (client.player != null)
                client.player.sendMessage(Text.literal("§7[GlowMod] §aAlle Features reaktiviert."), false);
        }
    }

    // ── /hglow Ausgabe ────────────────────────────────────────────────────────
    private static void sendHelp(FabricClientCommandSource src) {
        src.sendFeedback(Text.literal("§8§m                                        "));
        src.sendFeedback(Text.literal("  §6§lGlowMod §7– Befehlsübersicht"));
        src.sendFeedback(Text.literal("§8§m                                        "));
        src.sendFeedback(Text.literal(""));

        src.sendFeedback(Text.literal("§e§lSpieler-Glow"));
        src.sendFeedback(Text.literal(""));
        src.sendFeedback(Text.literal("§f/pglow §7- Liste leuchtender Spieler"));
        src.sendFeedback(Text.literal(""));
        src.sendFeedback(Text.literal("§f/pglow <n> §7- Spieler-Glow ein/aus"));
        src.sendFeedback(Text.literal(""));
        src.sendFeedback(Text.literal("§f/pglow all §7- Alle Spieler leuchten"));
        src.sendFeedback(Text.literal(""));
        src.sendFeedback(Text.literal("§f/pglow clear <n> §7- Glow bei Spieler entfernen"));
        src.sendFeedback(Text.literal(""));
        src.sendFeedback(Text.literal("§f/pglow clear §7- Glow bei allen entfernen"));
        src.sendFeedback(Text.literal(""));

        src.sendFeedback(Text.literal("§e§lNametag-Glow"));
        src.sendFeedback(Text.literal(""));
        src.sendFeedback(Text.literal("§f/nglow §7- Erweiterte Nametags ein/aus"));
        src.sendFeedback(Text.literal("§7   Zeigt Rüstung, Haltbarkeit, Items, Herzen & Ping durch Wände"));
        src.sendFeedback(Text.literal(""));

        src.sendFeedback(Text.literal("§e§lMinimap"));
        src.sendFeedback(Text.literal(""));
        src.sendFeedback(Text.literal("§f/mglow §7- Minimap ein/aus"));
        src.sendFeedback(Text.literal("§7   Zeigt Terrain, Spieler, Tiere & Himmelsrichtungen"));
        src.sendFeedback(Text.literal(""));

        src.sendFeedback(Text.literal("§e§lGlow-Farbe"));
        src.sendFeedback(Text.literal(""));
        src.sendFeedback(Text.literal("§f/cglow <farbe> §7- Nametag + Outline aller Spieler einfärben"));
        src.sendFeedback(Text.literal(""));
        src.sendFeedback(Text.literal("§f/cglow <farbe> <n> §7- Nametag + Outline eines Spielers einfärben"));
        src.sendFeedback(Text.literal(""));
        src.sendFeedback(Text.literal("§f/cglow reset §7- Alle Farben zurücksetzen"));
        src.sendFeedback(Text.literal("§7   Farben: rot, gruen, blau, gelb, pink, cyan, weiss, orange, gold"));
        src.sendFeedback(Text.literal(""));

        src.sendFeedback(Text.literal("§e§lBlock-Glow"));
        src.sendFeedback(Text.literal(""));
        src.sendFeedback(Text.literal("§f/bglow §7- Liste aktiver Block-Typen"));
        src.sendFeedback(Text.literal(""));
        src.sendFeedback(Text.literal("§f/bglow <Block> §7- Block-Typ ein/aus (z.B. chest, shulker_box, barrel)"));
        src.sendFeedback(Text.literal(""));
        src.sendFeedback(Text.literal("§f/bglow clear §7- Alle Block-Glows entfernen"));
        src.sendFeedback(Text.literal(""));

        src.sendFeedback(Text.literal("§e§lSonstige"));
        src.sendFeedback(Text.literal(""));
        src.sendFeedback(Text.literal("§f/hglow §7- Diese Hilfe anzeigen"));
        src.sendFeedback(Text.literal(""));
        src.sendFeedback(Text.literal("§f- (Minus) §7- Master-Toggle: alles aus/wieder an wie vorher"));
        src.sendFeedback(Text.literal(""));
        src.sendFeedback(Text.literal("§7   Alle Einstellungen werden automatisch gespeichert."));
        src.sendFeedback(Text.literal("§8§m                                        "));
    }

    private static void msg(FabricClientCommandSource src, String text) {
        src.sendFeedback(Text.literal("§7[GlowMod] " + text));
    }
}
