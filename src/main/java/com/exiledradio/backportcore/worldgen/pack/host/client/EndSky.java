package com.exiledradio.backportcore.worldgen.pack.host.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.IRenderHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** The end's sky around a pack's dimension: the game draws it only in dimension 1. */
@SideOnly(Side.CLIENT)
public final class EndSky extends IRenderHandler {
    public static final EndSky INSTANCE = new EndSky();
    private static final ResourceLocation TEXTURE = new ResourceLocation("textures/environment/end_sky.png");

    private EndSky() {
    }

    @Override
    public void render(float partialTicks, WorldClient world, Minecraft mc) {
        GlStateManager.disableFog();
        GlStateManager.disableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.depthMask(false);
        mc.getTextureManager().bindTexture(TEXTURE);
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        float[][] turns = {{0.0F, 0.0F, 0.0F, 0.0F}, {90.0F, 1.0F, 0.0F, 0.0F}, {-90.0F, 1.0F, 0.0F, 0.0F}, {180.0F, 1.0F, 0.0F, 0.0F},
                {90.0F, 0.0F, 0.0F, 1.0F}, {-90.0F, 0.0F, 0.0F, 1.0F}};
        for (float[] turn : turns) {
            GlStateManager.pushMatrix();
            if (turn[0] != 0.0F) {
                GlStateManager.rotate(turn[0], turn[1], turn[2], turn[3]);
            }
            buffer.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
            buffer.pos(-100.0D, -100.0D, -100.0D).tex(0.0D, 0.0D).color(40, 40, 40, 255).endVertex();
            buffer.pos(-100.0D, -100.0D, 100.0D).tex(0.0D, 16.0D).color(40, 40, 40, 255).endVertex();
            buffer.pos(100.0D, -100.0D, 100.0D).tex(16.0D, 16.0D).color(40, 40, 40, 255).endVertex();
            buffer.pos(100.0D, -100.0D, -100.0D).tex(16.0D, 0.0D).color(40, 40, 40, 255).endVertex();
            tessellator.draw();
            GlStateManager.popMatrix();
        }
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
    }
}
