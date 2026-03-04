package com.glowmod;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix4f;

public class GlowNametagRenderer {

    private static final float SCALE      = 0.038f;
    private static final float ITEM_SCALE = 0.55f;
    private static final int   TEXT_COLOR = 0xFFFFFFFF;

    private static final float BAR_WIDTH    = 13.0f;
    private static final float BAR_HEIGHT   = 1.5f;
    private static final float BAR_OFFSET_Y = 9.5f;

    public static void render(
        PlayerEntity player,
        MatrixStack matrices,
        VertexConsumerProvider provider,
        int light
    ) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        if (player == client.player) return;

        String name = player.getName().getString();
        if (!GlowMod.nametagsEnabled && !GlowMod.glowAll && !GlowMod.glowingPlayers.contains(name)) return;

        TextRenderer textRenderer = client.textRenderer;
        ItemRenderer itemRenderer = client.getItemRenderer();
        EntityRenderDispatcher dispatcher = client.getEntityRenderDispatcher();
        Camera camera = dispatcher.camera;

        double dist = camera.getPos().distanceTo(player.getPos().add(0, player.getHeight() + 0.5, 0));
        if (dist > 64.0) return;
        float alpha = (float) MathHelper.clamp(1.0 - Math.max(0, dist - 24.0) / 40.0, 0.15, 1.0);
        int alphaI = (int)(alpha * 0xFF);

        // ── Farbe bestimmen ───────────────────────────────────────────────────
        // Spieler-spezifische Farbe hat Priorität, dann global, dann Gold
        String colorName = GlowMod.playerColors.getOrDefault(name,
                           GlowMod.globalColor.isEmpty() ? "gold" : GlowMod.globalColor);
        int glowColor = GlowMod.colorARGB(colorName, alphaI);

        // ── Equipment ─────────────────────────────────────────────────────────
        ItemStack helmet     = player.getEquippedStack(EquipmentSlot.HEAD);
        ItemStack chestplate = player.getEquippedStack(EquipmentSlot.CHEST);
        ItemStack leggings   = player.getEquippedStack(EquipmentSlot.LEGS);
        ItemStack boots      = player.getEquippedStack(EquipmentSlot.FEET);
        ItemStack mainHand   = player.getMainHandStack();
        ItemStack offHand    = player.getOffHandStack();

        // ── Herzen & Ping ─────────────────────────────────────────────────────
        float health    = player.getHealth();
        float maxHealth = player.getMaxHealth();
        int hearts      = (int) Math.ceil(health / 2f);       // 1 Herz = 2 HP
        int maxHearts   = (int) Math.ceil(maxHealth / 2f);
        String heartStr = "♥ " + hearts + "/" + maxHearts;

        int ping = getPing(client, name);
        String pingStr = ping >= 0 ? ping + "ms" : "?ms";

        // ── Layout-Berechnungen ───────────────────────────────────────────────
        Text displayName = player.getDisplayName();
        float nameWidth  = textRenderer.getWidth(displayName);
        float halfW      = nameWidth / 2.0f;
        float padding    = 3.0f;

        // Ping & Herzen werden kleiner gezeichnet (scale 0.7)
        float smallScale  = 0.7f;
        float heartWidth  = textRenderer.getWidth(heartStr)  * smallScale;
        float pingWidth   = textRenderer.getWidth(pingStr)   * smallScale;
        float smallGap    = 4.0f;

        // Gesamt-Nametag-Breite: Name + Ping links + Herzen rechts
        float nameRowWidth = pingWidth + smallGap + nameWidth + smallGap + heartWidth;
        float halfNameRow  = nameRowWidth / 2f;

        float itemSpacing   = 18.0f;
        float armorRowWidth = 4 * itemSpacing;
        float totalWidth    = Math.max(nameRowWidth + 36f, armorRowWidth) + padding * 2;

        float entityHeight = player.getHeight() + 0.75f;
        matrices.push();
        matrices.translate(0.0, entityHeight, 0.0);
        matrices.multiply(dispatcher.getRotation());
        matrices.scale(-SCALE, -SCALE, SCALE);

        Matrix4f matrix = matrices.peek().getPositionMatrix();
        int bgAlpha = (int)(alpha * 0x70);

        float armorY = -22.0f;
        float nameY  =   0.0f;

        // ── Hintergrund ───────────────────────────────────────────────────────
        var bgBuf = provider.getBuffer(RenderLayer.getTextBackgroundSeeThrough());
        float bgLeft  = -totalWidth / 2f;
        float bgRight =  totalWidth / 2f;
        bgBuf.vertex(matrix, bgLeft,  armorY - padding,                         0f).color(0,0,0,bgAlpha).texture(0,0).light(light);
        bgBuf.vertex(matrix, bgLeft,  nameY + textRenderer.fontHeight + padding + 3f, 0f).color(0,0,0,bgAlpha).texture(0,1).light(light);
        bgBuf.vertex(matrix, bgRight, nameY + textRenderer.fontHeight + padding + 3f, 0f).color(0,0,0,bgAlpha).texture(1,1).light(light);
        bgBuf.vertex(matrix, bgRight, armorY - padding,                         0f).color(0,0,0,bgAlpha).texture(1,0).light(light);

        // ── Rüstungs-Reihe ────────────────────────────────────────────────────
        ItemStack[] armorPieces = { helmet, chestplate, leggings, boots };
        float armorStartX = -(armorRowWidth / 2f) + itemSpacing / 2f;
        for (int i = 0; i < armorPieces.length; i++) {
            ItemStack stack = armorPieces[i];
            if (stack.isEmpty()) continue;
            float ix = armorStartX + i * itemSpacing;
            renderItemIcon(client, itemRenderer, matrices, provider, stack, ix, armorY, ITEM_SCALE, light);
            if (stack.isDamageable()) {
                float pct = 1f - (float) stack.getDamage() / stack.getMaxDamage();
                renderDurabilityBar(provider, matrices, ix, armorY, pct, alpha, light);
            }
        }

        // ── Name-Reihe: Ping | Name | Herzen ─────────────────────────────────
        // X-Positionen berechnen: alles zentriert als Block
        float cursorX = -halfNameRow;

        // Ping (links, klein, farbig je nach Latenz)
        int pingColor = getPingColor(ping, alphaI);
        drawSmallText(textRenderer, matrices, provider, pingStr, cursorX, nameY + 1f, pingColor, smallScale);
        cursorX += pingWidth + smallGap;

        // Glow-Outline für Name
        float nameStartX = cursorX;
        float[] off = {-1.5f, 0f, 1.5f};
        for (float ox : off) {
            for (float oy : off) {
                if (ox == 0f && oy == 0f) continue;
                matrices.push();
                matrices.translate(ox, oy, -0.1f);
                textRenderer.draw(displayName, nameStartX, nameY, glowColor, false,
                    matrices.peek().getPositionMatrix(), provider,
                    TextRenderer.TextLayerType.SEE_THROUGH, 0, 0xF000F0);
                matrices.pop();
            }
        }
        // Haupt-Name
        int nameTextColor = (alphaI << 24) | (TEXT_COLOR & 0x00FFFFFF);
        textRenderer.draw(displayName, nameStartX, nameY, nameTextColor, false,
            matrix, provider, TextRenderer.TextLayerType.SEE_THROUGH, 0, 0xF000F0);
        cursorX += nameWidth + smallGap;

        // Herzen (rechts, klein, farbe je nach HP)
        int heartColor = getHealthColor(health, maxHealth, alphaI);
        drawSmallText(textRenderer, matrices, provider, heartStr, cursorX, nameY + 1f, heartColor, smallScale);

        // ── Mainhand (links vom Nametag) ──────────────────────────────────────
        if (!mainHand.isEmpty()) {
            float mx = -halfNameRow - 16f;
            float my = nameY - 3f;
            renderItemIcon(client, itemRenderer, matrices, provider, mainHand, mx, my, ITEM_SCALE, light);
            if (mainHand.isDamageable()) {
                float pct = 1f - (float) mainHand.getDamage() / mainHand.getMaxDamage();
                renderDurabilityBar(provider, matrices, mx, my, pct, alpha, light);
            }
        }

        // ── Offhand (rechts vom Nametag) ──────────────────────────────────────
        if (!offHand.isEmpty()) {
            float ox2 = halfNameRow + 16f;
            float oy2 = nameY - 3f;
            renderItemIcon(client, itemRenderer, matrices, provider, offHand, ox2, oy2, ITEM_SCALE, light);
            if (offHand.isDamageable()) {
                float pct = 1f - (float) offHand.getDamage() / offHand.getMaxDamage();
                renderDurabilityBar(provider, matrices, ox2, oy2, pct, alpha, light);
            }
        }

        matrices.pop();
    }

    // ── Kleiner Text mit Scale ────────────────────────────────────────────────
    private static void drawSmallText(
        TextRenderer textRenderer,
        MatrixStack matrices,
        VertexConsumerProvider provider,
        String text, float x, float y,
        int color, float scale
    ) {
        matrices.push();
        matrices.translate(x, y, 0);
        matrices.scale(scale, scale, 1f);
        textRenderer.draw(text, 0, 0, color, false,
            matrices.peek().getPositionMatrix(), provider,
            TextRenderer.TextLayerType.SEE_THROUGH, 0, 0xF000F0);
        matrices.pop();
    }

    // ── Ping aus der TabList auslesen ─────────────────────────────────────────
    private static int getPing(MinecraftClient client, String name) {
        ClientPlayNetworkHandler handler = client.getNetworkHandler();
        if (handler == null) return -1;
        for (PlayerListEntry entry : handler.getPlayerList()) {
            if (entry.getProfile().getName().equals(name)) {
                return entry.getLatency();
            }
        }
        return -1;
    }

    // Ping-Farbe: grün < 80ms, gelb < 150ms, orange < 250ms, rot darüber
    private static int getPingColor(int ping, int alpha) {
        if (ping < 0)   return (alpha << 24) | 0xAAAAAA; // unbekannt grau
        if (ping < 80)  return (alpha << 24) | 0x55FF55; // grün
        if (ping < 150) return (alpha << 24) | 0xFFFF55; // gelb
        if (ping < 250) return (alpha << 24) | 0xFFAA00; // orange
        return               (alpha << 24) | 0xFF5555;   // rot
    }

    // HP-Farbe: grün > 60%, gelb > 30%, rot darunter
    private static int getHealthColor(float health, float maxHealth, int alpha) {
        float pct = maxHealth > 0 ? health / maxHealth : 1f;
        if (pct > 0.6f) return (alpha << 24) | 0xFF5555; // Minecraft-Herzrot
        if (pct > 0.3f) return (alpha << 24) | 0xFFFF55; // gelb
        return               (alpha << 24) | 0xFF2222;   // dunkelrot = kritisch
    }

    // ── Vanilla-Style Haltbarkeitsbalken ──────────────────────────────────────
    private static void renderDurabilityBar(
        VertexConsumerProvider provider, MatrixStack matrices,
        float cx, float cy, float pct, float alpha, int light
    ) {
        pct = MathHelper.clamp(pct, 0f, 1f);
        float left   = cx - BAR_WIDTH / 2f;
        float top    = cy + BAR_OFFSET_Y;
        float bottom = top + BAR_HEIGHT;
        Matrix4f m   = matrices.peek().getPositionMatrix();
        int a        = (int)(alpha * 0xFF);

        var bg = provider.getBuffer(RenderLayer.getTextBackgroundSeeThrough());
        bg.vertex(m, left,           top,    0f).color(0,0,0,a).texture(0,0).light(light);
        bg.vertex(m, left,           bottom, 0f).color(0,0,0,a).texture(0,1).light(light);
        bg.vertex(m, left+BAR_WIDTH, bottom, 0f).color(0,0,0,a).texture(1,1).light(light);
        bg.vertex(m, left+BAR_WIDTH, top,    0f).color(0,0,0,a).texture(1,0).light(light);

        float fillRight = left + BAR_WIDTH * pct;
        int[] rgb = getDurabilityRGB(pct);
        var fg = provider.getBuffer(RenderLayer.getTextBackgroundSeeThrough());
        fg.vertex(m, left,      top,    0.01f).color(rgb[0],rgb[1],0,a).texture(0,0).light(light);
        fg.vertex(m, left,      bottom, 0.01f).color(rgb[0],rgb[1],0,a).texture(0,1).light(light);
        fg.vertex(m, fillRight, bottom, 0.01f).color(rgb[0],rgb[1],0,a).texture(1,1).light(light);
        fg.vertex(m, fillRight, top,    0.01f).color(rgb[0],rgb[1],0,a).texture(1,0).light(light);
    }

    private static int[] getDurabilityRGB(float pct) {
        int r, g;
        if (pct > 0.5f) { r = Math.round((1f-pct)*2f*255f); g = 255; }
        else             { r = 255; g = Math.round(pct*2f*255f); }
        return new int[]{ r, g };
    }

    // ── Item-Icon ─────────────────────────────────────────────────────────────
    private static void renderItemIcon(
        MinecraftClient client, ItemRenderer itemRenderer,
        MatrixStack matrices, VertexConsumerProvider provider,
        ItemStack stack, float cx, float cy, float scale, int light
    ) {
        if (stack == null || stack.isEmpty()) return;
        matrices.push();
        matrices.translate(cx, cy, -1.0);
        matrices.scale(scale, -scale, scale);
        matrices.translate(-8.0, -8.0, 0.0);
        BakedModel model = itemRenderer.getModel(stack, null, client.player, 0);
        itemRenderer.renderItem(stack,
            net.minecraft.client.render.model.json.ModelTransformationMode.GUI,
            false, matrices, provider, light, OverlayTexture.DEFAULT_UV, model);
        matrices.pop();
    }
}
