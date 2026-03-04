package com.glowmod.mixin;

import com.glowmod.GlowMod;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public class WorldRendererMixin {

    /**
     * Inject after each BlockEntity is rendered to draw a glow outline around matching block types.
     * We hook into renderBlockEntity which is called for every visible block entity each frame.
     */
    @Inject(
        method = "renderBlockEntity",
        at = @At("HEAD")
    )
    private void onRenderBlockEntity(
        BlockEntity blockEntity,
        float tickDelta,
        MatrixStack matrices,
        VertexConsumerProvider vertexConsumers,
        CallbackInfo ci
    ) {
        if (blockEntity == null) return;

        String blockId = blockEntity.getType().toString();
        // blockId looks like "minecraft:chest", "minecraft:shulker_box" etc.

        for (String entry : GlowMod.glowingBlocks) {
            if (blockId.contains(entry.toLowerCase())) {
                BlockPos pos = blockEntity.getPos();
                GlowMod.scheduleBlockOutline(pos);
                break;
            }
        }
    }
}
