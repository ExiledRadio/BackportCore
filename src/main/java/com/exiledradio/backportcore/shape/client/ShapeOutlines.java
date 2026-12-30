package com.exiledradio.backportcore.shape.client;

import com.exiledradio.backportcore.shape.Shape;
import com.exiledradio.backportcore.shape.ShapedBlocks;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import net.minecraftforge.client.event.DrawBlockHighlightEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;

/**
 * The outline of a {@code ShapedBlock}: every edge of its shape, as today's {@code LevelRenderer.renderHitOutline},
 * in place of 1.12.2's one box. Through Forge's {@code DrawBlockHighlightEvent} (OptiFine keeps the event's call in
 * its {@code EntityRenderer}). Low priority, so a handler that draws its own outline (1.21.2's high contrast outline)
 * cancels first and this one stays out of its way; such a handler draws a shaped block's edges with {@link #drawEdges}.
 */
@SideOnly(Side.CLIENT)
public final class ShapeOutlines {

    /** For tests and a look in game: shaped outlines drawn. */
    private static volatile int drawn;

    /** Called once by Core on the client. */
    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ShapeOutlines());
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public void highlight(DrawBlockHighlightEvent event) {
        RayTraceResult target = event.getTarget();
        if (event.getSubID() != 0 || target == null || target.typeOfHit != RayTraceResult.Type.BLOCK) {
            return;
        }
        EntityPlayer player = event.getPlayer();
        World world = player.world;
        BlockPos pos = target.getBlockPos();
        Shape shape = ShapedBlocks.outlineAt(world, pos);
        if (shape == null) {
            return;
        }
        event.setCanceled(true);
        IBlockState state = world.getBlockState(pos);
        if (state.getMaterial() == Material.AIR || !world.getWorldBorder().contains(pos)) {
            return;
        }
        float partial = event.getPartialTicks();
        double x = player.lastTickPosX + (player.posX - player.lastTickPosX) * partial;
        double y = player.lastTickPosY + (player.posY - player.lastTickPosY) * partial;
        double z = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * partial;
        // 1.12.2's RenderGlobal.drawSelectionBox state.
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.glLineWidth(2.0F);
        GlStateManager.disableTexture2D();
        GlStateManager.depthMask(false);
        drawEdges(shape, pos, x, y, z, 0.0F, 0.0F, 0.0F, 0.4F);
        GlStateManager.depthMask(true);
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        drawn++;
    }

    /** The shaped block's outline at {@code pos}, or {@code null} when the block there is not a {@code ShapedBlock}. */
    @Nullable
    public static Shape outline(World world, BlockPos pos) {
        return ShapedBlocks.outlineAt(world, pos);
    }

    /**
     * Draws the shape's edges at {@code pos} as lines, the camera at ({@code camX}, {@code camY}, {@code camZ}), in the
     * GL state the caller set (line width, blend, no texture). Drawn a hair closer to the camera, as today's line layer
     * ({@code VIEW_OFFSET_Z_LAYERING}), so the lines win over the block's own faces without 1.12.2's grown box.
     */
    public static void drawEdges(Shape shape, BlockPos pos, double camX, double camY, double camZ, float r, float g, float b, float a) {
        final double ox = pos.getX() - camX;
        final double oy = pos.getY() - camY;
        final double oz = pos.getZ() - camZ;
        GlStateManager.pushMatrix();
        GlStateManager.scale(0.99975586F, 0.99975586F, 0.99975586F);
        Tessellator tessellator = Tessellator.getInstance();
        final BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        shape.forAllEdges((x1, y1, z1, x2, y2, z2) -> {
            buffer.pos(ox + x1, oy + y1, oz + z1).color(r, g, b, a).endVertex();
            buffer.pos(ox + x2, oy + y2, oz + z2).color(r, g, b, a).endVertex();
        });
        tessellator.draw();
        GlStateManager.popMatrix();
    }

    public static int drawn() {
        return drawn;
    }
}
