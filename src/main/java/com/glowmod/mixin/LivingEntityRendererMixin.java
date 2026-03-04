package com.glowmod.mixin;

import com.glowmod.GlowMod;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public class LivingEntityRendererMixin {

    // ── Outline immer anzeigen ────────────────────────────────────────────────
    @Inject(method = "hasOutline", at = @At("RETURN"), cancellable = true)
    private void onHasOutline(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!(entity instanceof PlayerEntity player)) return;
        String name = player.getName().getString();
        if (GlowMod.glowAll || GlowMod.glowingPlayers.contains(name)) {
            cir.setReturnValue(true);
        }
    }

    // ── Outline-Farbe nach cglow ──────────────────────────────────────────────
    @Inject(method = "getOutlineColor", at = @At("RETURN"), cancellable = true)
    private void onGetOutlineColor(LivingEntity entity, CallbackInfoReturnable<Integer> cir) {
        if (!(entity instanceof PlayerEntity player)) return;
        String name = player.getName().getString();
        if (!GlowMod.glowAll && !GlowMod.glowingPlayers.contains(name)) return;
        String colorName = GlowMod.playerColors.getOrDefault(name,
                           GlowMod.globalColor.isEmpty() ? "gold" : GlowMod.globalColor);
        cir.setReturnValue(GlowMod.colorARGB(colorName, 0xFF));
    }

    // ── Unsichtbarkeit aufheben: volle Opazität erzwingen ────────────────────
    @Inject(method = "getAnimationProgress", at = @At("RETURN"), cancellable = true)
    private void onGetAnimationProgress(LivingEntity entity, float tickDelta,
                                        CallbackInfoReturnable<Float> cir) {
        if (!(entity instanceof PlayerEntity player)) return;
        if (!player.isInvisible()) return;
        String name = player.getName().getString();
        boolean tracked = GlowMod.glowAll
                       || GlowMod.glowingPlayers.contains(name)
                       || GlowMod.nametagsEnabled;
        if (tracked) cir.setReturnValue(1.0f);
    }
}
