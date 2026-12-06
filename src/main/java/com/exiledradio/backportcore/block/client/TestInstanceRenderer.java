package com.exiledradio.backportcore.block.client;

import com.exiledradio.backportcore.block.TileEntityTestInstance;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.tileentity.TileEntityBeaconRenderer;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 1.21.5's {@code TestInstanceRenderer}: the structure's box, as a structure block's, for a player who may use
 * operator blocks (or a spectator), and a beacon beam colored by the last run: gray running, green passed, red a
 * required test failed, orange an optional one. Since Core 1.8.0.
 */
@SideOnly(Side.CLIENT)
public class TestInstanceRenderer extends TileEntitySpecialRenderer<TileEntityTestInstance> {

    /** Today's beam reaches the build limit; 1.12.2's beacon draws to 256 at most. */
    static final int BEAM_HEIGHT = 1024;

    @Override
    public void render(TileEntityTestInstance te, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
        int color = te.beamColor();
        if (color >= 0 && te.getWorld() != null) {
            float[] rgb = {(color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F};
            GlStateManager.alphaFunc(516, 0.1F);
            bindTexture(TileEntityBeaconRenderer.TEXTURE_BEACON_BEAM);
            GlStateManager.disableFog();
            TileEntityBeaconRenderer.renderBeamSegment(x, y, z, partialTicks, 1.0, te.getWorld().getTotalWorldTime(), 0, BEAM_HEIGHT, rgb);
            GlStateManager.enableFog();
        }
        EntityPlayerSP player = Minecraft.getMinecraft().player;
        if (player == null || !(player.canUseCommandBlock() || player.isSpectator())) {
            return;
        }
        BlockPos size = te.getSize();
        if (size.getX() < 1 || size.getY() < 1 || size.getZ() < 1) {
            return;
        }
        BlockPos pos = te.getPos();
        AxisAlignedBB box = te.getStructureBounds().offset(x - pos.getX(), y - pos.getY(), z - pos.getZ()).grow(0.01);
        GlStateManager.disableFog();
        GlStateManager.disableLighting();
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        setLightmapDisabled(true);
        GlStateManager.glLineWidth(2.0F);
        RenderGlobal.drawSelectionBoundingBox(box, 0.9F, 0.9F, 0.9F, 1.0F);
        GlStateManager.glLineWidth(1.0F);
        setLightmapDisabled(false);
        GlStateManager.enableLighting();
        GlStateManager.enableTexture2D();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.enableFog();
    }

    @Override
    public boolean isGlobalRenderer(TileEntityTestInstance te) {
        return true;
    }
}
