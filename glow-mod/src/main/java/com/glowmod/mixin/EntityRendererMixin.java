package com.glowmod.mixin;

import com.glowmod.GlowMod;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public class EntityRendererMixin<T extends Entity> {

    /**
     * Erzwingt das Rendern von getrackten Spielern unabhängig davon ob sie:
     * - unsichtbar sind (Invisibility-Effekt)
     * - schleichen (Sneaking)
     * - außerhalb des normalen Render-Radius wären
     */
    @Inject(method = "shouldRender", at = @At("RETURN"), cancellable = true)
    private void onShouldRender(T entity, Frustum frustum, double x, double y, double z,
                                CallbackInfoReturnable<Boolean> cir) {
        if (!(entity instanceof PlayerEntity player)) return;

        // Nur eingreifen wenn der Spieler normalerweise NICHT gerendert würde
        if (cir.getReturnValue()) return;

        String name = player.getName().getString();
        boolean tracked = GlowMod.glowAll
                       || GlowMod.glowingPlayers.contains(name)
                       || GlowMod.nametagsEnabled;

        if (tracked) {
            cir.setReturnValue(true);
        }
    }
}
