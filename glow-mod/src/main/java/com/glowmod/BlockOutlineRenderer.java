package com.glowmod;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;

public class BlockOutlineRenderer {

    /**
     * Called every frame via WorldRenderEvents.BEFORE_DEBUG_RENDER.
     * Draws a glowing outline around all scheduled block positions.
     */
    public static void render(WorldRenderContext context) {
        if (GlowMod.pendingOutlines.isEmpty()) return;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null) return;

        MatrixStack matrices = context.matrixStack();
        if (matrices == null) return;

        Camera camera = context.camera();
        double camX = camera.getPos().x;
        double camY = camera.getPos().y;
        double camZ = camera.getPos().z;

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.begin(VertexFormat.DrawMode.LINES, VertexFormats.LINES);

        matrices.push();

        for (BlockPos pos : GlowMod.pendingOutlines) {
            double x = pos.getX() - camX;
            double y = pos.getY() - camY;
            double z = pos.getZ() - camZ;

            matrices.push();
            matrices.translate(x, y, z);

            VoxelShape shape = VoxelShapes.fullCube();
            // Draw outline slightly expanded for visibility
            Box box = shape.getBoundingBox().expand(0.002);

            WorldRenderer.drawBox(
                matrices,
                buffer,
                box.minX, box.minY, box.minZ,
                box.maxX, box.maxY, box.maxZ,
                0.0f, 1.0f, 0.0f, 1.0f  // RGBA: green glow
            );

            matrices.pop();
        }

        matrices.pop();

        // Clear for next frame — WorldRendererMixin will repopulate
        GlowMod.pendingOutlines.clear();

        try {
            BufferRenderer.drawWithGlobalProgram(buffer.end());
        } catch (Exception ignored) {
            // Buffer may be empty if no outlines were drawn
        }
    }
}
