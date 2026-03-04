package com.glowmod.mixin;

import com.glowmod.GlowMod;
import com.glowmod.GlowNametagRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyReturnValue;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerEntityRenderer.class)
public class PlayerEntityRendererMixin {

    // ── Custom Nametag nach dem Vanilla-Label ─────────────────────────────────
    @Inject(
        method = "renderLabelIfPresent(Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/text/Text;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
        at = @At("TAIL")
    )
    private void onRenderLabel(
        PlayerEntity player,
        net.minecraft.text.Text text,
        MatrixStack matrices,
        VertexConsumerProvider vertexConsumers,
        int light,
        CallbackInfo ci
    ) {
        String name = player.getName().getString();
        if (GlowMod.nametagsEnabled || GlowMod.glowAll || GlowMod.glowingPlayers.contains(name)) {
            GlowNametagRenderer.render(player, matrices, vertexConsumers, light);
        }
    }

    // ── Sneaking-Transparenz aufheben ─────────────────────────────────────────
    // Vanilla gibt beim Sneaken einen Alpha < 1.0 zurück → Spieler wird halbtransparent
    // Für getrackte Spieler erzwingen wir 1.0f (voll sichtbar)
    @Inject(method = "getAnimationCounter", at = @At("RETURN"), cancellable = true)
    private void onGetAnimationCounter(PlayerEntity player, float tickDelta,
                                       CallbackInfoReturnable<Float> cir) {
        String name = player.getName().getString();
        boolean tracked = GlowMod.glowAll
                       || GlowMod.glowingPlayers.contains(name)
                       || GlowMod.nametagsEnabled;
        if (tracked && player.isSneaking()) {
            cir.setReturnValue(0.0f); // 0.0 = kein Sneak-Dim-Effekt
        }
    }

    // ── Nametag auch beim Sneaken erzwingen ───────────────────────────────────
    // Vanilla überspringt das Nametag wenn der Spieler schleicht und nicht im Team ist
    // Wir rufen es direkt selbst auf wenn der Spieler getracked wird
    @Inject(
        method = "render(Lnet/minecraft/entity/player/PlayerEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
        at = @At("TAIL")
    )
    private void onRender(
        PlayerEntity player,
        float yaw, float tickDelta,
        MatrixStack matrices,
        VertexConsumerProvider vertexConsumers,
        int light,
        CallbackInfo ci
    ) {
        if (!player.isSneaking()) return; // nur bei Sneakenden nötig
        String name = player.getName().getString();
        boolean tracked = GlowMod.glowAll
                       || GlowMod.glowingPlayers.contains(name)
                       || GlowMod.nametagsEnabled;
        if (tracked) {
            GlowNametagRenderer.render(player, matrices, vertexConsumers, light);
        }
    }
}
