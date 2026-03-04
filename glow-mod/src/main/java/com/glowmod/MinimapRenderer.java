package com.glowmod;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.*;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.block.MapColor;

import java.util.*;

public class MinimapRenderer {

    // ── Größe & Position ──────────────────────────────────────────────────────
    public static final int MAP_SIZE    = 192;   // px auf dem Bildschirm
    public static final int BLOCK_RANGE = 64;    // Blöcke die die Map abdeckt (64 = 128 blocks Breite)
    private static final int MARGIN     = 8;     // Abstand zum Bildschirmrand (oben rechts)

    // ── Farb-Cache für Terrain ────────────────────────────────────────────────
    // key = "x,z" → ARGB Farbe des höchsten Blocks
    private static final Map<Long, Integer> blockColorCache = new LinkedHashMap<>() {
        protected boolean removeEldestEntry(Map.Entry<Long, Integer> e) {
            return size() > 32768; // max ~32k gecachte Blöcke
        }
    };

    // Wann zuletzt der Cache geleert wurde (bei Spieler-Bewegung)
    private static int lastPlayerX = Integer.MIN_VALUE;
    private static int lastPlayerZ = Integer.MIN_VALUE;

    // ── Haupt-Render-Methode ─────────────────────────────────────────────────
    public static void render(DrawContext context, MinecraftClient client) {
        if (!GlowMod.minimapEnabled) return;
        if (client.player == null || client.world == null) return;

        int screenW = client.getWindow().getScaledWidth();
        int mapX = screenW - MAP_SIZE - MARGIN;   // oben rechts
        int mapY = MARGIN;

        // Cache invalidieren wenn Spieler sich bewegt hat (> 8 Blöcke)
        int px = (int) client.player.getX();
        int pz = (int) client.player.getZ();
        if (Math.abs(px - lastPlayerX) > 8 || Math.abs(pz - lastPlayerZ) > 8) {
            blockColorCache.clear();
            lastPlayerX = px;
            lastPlayerZ = pz;
        }

        // ── 1. Terrain zeichnen ───────────────────────────────────────────────
        drawTerrain(context, client, mapX, mapY);

        // ── 2. Glow-Umrandung (mehrere Schichten für Glow-Effekt) ─────────────
        drawGlowBorder(context, mapX, mapY);

        // ── 3. Himmelsrichtungen ──────────────────────────────────────────────
        drawCompass(context, client, mapX, mapY);

        // ── 4. Tiere ─────────────────────────────────────────────────────────
        drawAnimals(context, client, mapX, mapY);

        // ── 5. Spieler ────────────────────────────────────────────────────────
        drawPlayers(context, client, mapX, mapY);

        // ── 6. Eigener Spieler (Pfeil in der Mitte) ───────────────────────────
        drawSelfArrow(context, client, mapX, mapY);
    }

    // ── Terrain ───────────────────────────────────────────────────────────────
    private static void drawTerrain(DrawContext context, MinecraftClient client, int mapX, int mapY) {
        World world = client.world;
        PlayerEntity player = client.player;
        int playerBlockX = (int) Math.floor(player.getX());
        int playerBlockZ = (int) Math.floor(player.getZ());

        // Pixel pro Block
        float pixelsPerBlock = (float) MAP_SIZE / (BLOCK_RANGE * 2);

        for (int px = 0; px < MAP_SIZE; px++) {
            for (int pz = 0; pz < MAP_SIZE; pz++) {
                // Welchen Block repräsentiert dieser Pixel?
                int blockOffsetX = Math.round((px - MAP_SIZE / 2f) / pixelsPerBlock);
                int blockOffsetZ = Math.round((pz - MAP_SIZE / 2f) / pixelsPerBlock);
                int worldX = playerBlockX + blockOffsetX;
                int worldZ = playerBlockZ + blockOffsetZ;

                long cacheKey = ((long)(worldX + 30000000)) << 32 | ((worldZ + 30000000) & 0xFFFFFFFFL);
                Integer cached = blockColorCache.get(cacheKey);
                int color;
                if (cached != null) {
                    color = cached;
                } else {
                    color = getTerrainColor(world, worldX, worldZ);
                    blockColorCache.put(cacheKey, color);
                }

                context.fill(mapX + px, mapY + pz, mapX + px + 1, mapY + pz + 1, color);
            }
        }
    }

    // Ermittelt die Farbe des obersten sichtbaren Blocks an worldX, worldZ
    private static int getTerrainColor(World world, int worldX, int worldZ) {
        int topY = world.getTopY();
        int bottomY = world.getBottomY();

        for (int y = topY; y > bottomY; y--) {
            BlockPos pos = new BlockPos(worldX, y, worldZ);
            var state = world.getBlockState(pos);
            if (state.isAir()) continue;

            MapColor mapColor = state.getMapColor(world, pos);
            if (mapColor == MapColor.CLEAR) continue;

            // Höhen-Shading: höhere Blöcke = heller
            float shade = MathHelper.clamp((y - bottomY) / (float)(topY - bottomY), 0.3f, 1.0f);

            int rgb = mapColor.color;
            int r = (int)(((rgb >> 16) & 0xFF) * shade);
            int g = (int)(((rgb >> 8)  & 0xFF) * shade);
            int b = (int)(( rgb        & 0xFF) * shade);
            return 0xFF000000 | (r << 16) | (g << 8) | b;
        }
        return 0xFF111111; // Void / unbekannt
    }

    // ── Glow-Umrandung ────────────────────────────────────────────────────────
    private static void drawGlowBorder(DrawContext context, int mapX, int mapY) {
        // Glow-Farbe aus globalColor oder Gold als Standard
        String colorName = GlowMod.globalColor.isEmpty() ? "gold" : GlowMod.globalColor;

        // Mehrere Schichten mit abnehmender Deckkraft = Glow-Effekt
        int[][] glowLayers = {
            { -3, 0x18 }, // äußerste Schicht, sehr transparent
            { -2, 0x35 },
            { -1, 0x70 },
            {  0, 0xFF }, // direkte Umrandung, voll sichtbar
        };

        for (int[] layer : glowLayers) {
            int offset = layer[0];
            int alpha  = layer[1];
            int color  = GlowMod.colorARGB(colorName, alpha);

            int x1 = mapX + offset;
            int y1 = mapY + offset;
            int x2 = mapX + MAP_SIZE - offset;
            int y2 = mapY + MAP_SIZE - offset;

            // Oben
            context.fill(x1, y1, x2, y1 + 1, color);
            // Unten
            context.fill(x1, y2 - 1, x2, y2, color);
            // Links
            context.fill(x1, y1, x1 + 1, y2, color);
            // Rechts
            context.fill(x2 - 1, y1, x2, y2, color);
        }
    }

    // ── Himmelsrichtungen ─────────────────────────────────────────────────────
    private static void drawCompass(DrawContext context, MinecraftClient client, int mapX, int mapY) {
        TextRenderer tr = client.textRenderer;
        int centerX = mapX + MAP_SIZE / 2;
        int centerY = mapY + MAP_SIZE / 2;

        int pad = 6;
        int textColor = 0xFFFFFFFF;
        int shadowColor = 0xAA000000;

        // N = oben (Norden = -Z in Minecraft)
        drawMapLabel(context, tr, "N", centerX - 2, mapY + pad,       0xFFFF4444, shadowColor);
        // S = unten
        drawMapLabel(context, tr, "S", centerX - 2, mapY + MAP_SIZE - pad - 8, 0xFF44FF44, shadowColor);
        // W = links (Westen = -X)
        drawMapLabel(context, tr, "W", mapX + pad,  centerY - 4,      textColor, shadowColor);
        // O = rechts (Osten = +X)
        drawMapLabel(context, tr, "O", mapX + MAP_SIZE - pad - 5, centerY - 4, textColor, shadowColor);
    }

    private static void drawMapLabel(DrawContext context, TextRenderer tr,
                                     String text, int x, int y, int color, int shadow) {
        // Schatten
        context.drawText(tr, text, x + 1, y + 1, shadow, false);
        // Text
        context.drawText(tr, text, x, y, color, false);
    }

    // ── Tiere ─────────────────────────────────────────────────────────────────
    private static void drawAnimals(DrawContext context, MinecraftClient client, int mapX, int mapY) {
        World world = client.world;
        PlayerEntity self = client.player;
        float pixelsPerBlock = (float) MAP_SIZE / (BLOCK_RANGE * 2);

        for (Entity entity : world.getEntities()) {
            if (!isAnimal(entity)) continue;

            double dx = entity.getX() - self.getX();
            double dz = entity.getZ() - self.getZ();
            if (Math.abs(dx) > BLOCK_RANGE || Math.abs(dz) > BLOCK_RANGE) continue;

            int dotX = mapX + MAP_SIZE / 2 + (int)(dx * pixelsPerBlock);
            int dotZ = mapY + MAP_SIZE / 2 + (int)(dz * pixelsPerBlock);

            // Klippe an Map-Grenzen
            if (dotX < mapX + 2 || dotX >= mapX + MAP_SIZE - 2) continue;
            if (dotZ < mapY + 2 || dotZ >= mapY + MAP_SIZE - 2) continue;

            // Kleiner weißer Punkt für Tiere (3x3)
            int animalColor = getAnimalColor(entity);
            context.fill(dotX - 1, dotZ - 1, dotX + 2, dotZ + 2, 0xFF000000);
            context.fill(dotX,     dotZ,     dotX + 1, dotZ + 1, animalColor);
        }
    }

    private static boolean isAnimal(Entity e) {
        return e instanceof AnimalEntity
            || e instanceof WaterCreatureEntity
            || e instanceof AmbientEntity;
    }

    private static int getAnimalColor(Entity e) {
        if (e instanceof CowEntity || e instanceof MooshroomEntity) return 0xFFB05A2F;
        if (e instanceof SheepEntity)   return 0xFFE0E0E0;
        if (e instanceof PigEntity)     return 0xFFF0A0A0;
        if (e instanceof ChickenEntity) return 0xFFFFFFAA;
        if (e instanceof WolfEntity)    return 0xFF888888;
        if (e instanceof CatEntity)     return 0xFFFFAA44;
        if (e instanceof HorseEntity)   return 0xFFAA8844;
        if (e instanceof FishEntity || e instanceof SquidEntity) return 0xFF4444FF;
        return 0xFFAAFFAA; // andere Tiere: hellgrün
    }

    // ── Spieler ───────────────────────────────────────────────────────────────
    private static void drawPlayers(DrawContext context, MinecraftClient client, int mapX, int mapY) {
        World world = client.world;
        PlayerEntity self = client.player;
        TextRenderer tr = client.textRenderer;
        float pixelsPerBlock = (float) MAP_SIZE / (BLOCK_RANGE * 2);

        for (Entity entity : world.getEntities()) {
            if (!(entity instanceof PlayerEntity player)) continue;
            if (player == self) continue;

            double dx = player.getX() - self.getX();
            double dz = player.getZ() - self.getZ();
            if (Math.abs(dx) > BLOCK_RANGE || Math.abs(dz) > BLOCK_RANGE) continue;

            int dotX = mapX + MAP_SIZE / 2 + (int)(dx * pixelsPerBlock);
            int dotZ = mapY + MAP_SIZE / 2 + (int)(dz * pixelsPerBlock);

            if (dotX < mapX + 4 || dotX >= mapX + MAP_SIZE - 4) continue;
            if (dotZ < mapY + 4 || dotZ >= mapY + MAP_SIZE - 4) continue;

            String name = player.getName().getString();
            String colorName = GlowMod.playerColors.getOrDefault(name,
                               GlowMod.globalColor.isEmpty() ? "gold" : GlowMod.globalColor);
            int playerColor = GlowMod.colorARGB(colorName, 0xFF);

            // Spieler-Punkt: 5x5 mit Umrandung
            context.fill(dotX - 3, dotZ - 3, dotX + 3, dotZ + 3, 0xFF000000);
            context.fill(dotX - 2, dotZ - 2, dotX + 2, dotZ + 2, playerColor);

            // Name unter dem Punkt (sehr klein)
            int nameWidth = tr.getWidth(name);
            context.drawText(tr, name, dotX - nameWidth / 2, dotZ + 4, 0xFFFFFFFF, false);
        }
    }

    // ── Eigener Spieler als Richtungspfeil ────────────────────────────────────
    private static void drawSelfArrow(DrawContext context, MinecraftClient client, int mapX, int mapY) {
        int cx = mapX + MAP_SIZE / 2;
        int cy = mapY + MAP_SIZE / 2;

        // Eigener Spieler = weißer Punkt mit Kreuz
        context.fill(cx - 3, cy - 3, cx + 3, cy + 3, 0xFF000000);
        context.fill(cx - 2, cy - 2, cx + 2, cy + 2, 0xFFFFFFFF);
        // Kreuz-Markierung
        context.fill(cx - 1, cy - 3, cx,     cy + 3, 0xFF000000);
        context.fill(cx - 3, cy - 1, cx + 3, cy,     0xFF000000);
    }
}
