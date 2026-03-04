package com.glowmod.mixin;

import com.glowmod.GlowMod;
import com.glowmod.GlowNametagRenderer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderDispatcher.class)
public class EntityRenderDispatcherMixin {

    /**
     * After the dispatcher renders an entity (including invisible ones we forced visible),
     * we manually call our nametag renderer for invisible tracked players.
     * This is needed because vanilla skips renderLabel for invisible entities.
     */
    @Inject(method = "render", at = @At("TAIL"))
    private <E extends Entity> void onRender(
        E entity,
        double x, double y, double z,
        float yaw, float tickDelta,
        MatrixStack matrices,
        VertexConsumerProvider vertexConsumers,
        int light,
        CallbackInfo ci
    ) {
        if (!(entity instanceof PlayerEntity player)) return;
        if (!player.isInvisible()) return; // visible players handled by PlayerEntityRendererMixin

        String name = player.getName().getString();
        boolean tracked = GlowMod.glowAll
                       || GlowMod.glowingPlayers.contains(name)
                       || GlowMod.nametagsEnabled;

        if (tracked) {
            GlowNametagRenderer.render(player, matrices, vertexConsumers, light);
        }
    }
}
