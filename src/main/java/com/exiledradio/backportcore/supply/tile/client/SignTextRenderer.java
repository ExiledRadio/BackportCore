package com.exiledradio.backportcore.supply.tile.client;

import com.exiledradio.backportcore.supply.tile.SuppliedSigns;

import net.minecraft.block.Block;
import net.minecraft.block.BlockStandingSign;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiUtilRenderComponents;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.text.ITextComponent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The text of Core's supplied signs; their boards are today's block models. Standing and hanging signs show both
 * sides (a wall sign's back is against the wall), each in its color, a glowing side in full color at full light, as
 * today's signs draw them. Places and sizes are 1.12.2's sign's and 1.20's hanging sign's.
 *
 * @since 1.6.0
 */
@SideOnly(Side.CLIENT)
public final class SignTextRenderer extends TileEntitySpecialRenderer<SuppliedSigns.Tile> {

    /** Today's {@code DyeColor.getTextColor}. */
    private static final Map<String, Integer> COLORS = new HashMap<String, Integer>();

    static {
        String[] names = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan",
                "purple", "blue", "brown", "green", "red", "black", "silver"};
        int[] colors = {0xFFFFFF, 0xFF681F, 0xFF00FF, 0x9AC0CD, 0xFFFF00, 0xBFFF00, 0xFF69B4, 0x808080, 0xD3D3D3, 0x00FFFF,
                0xA020F0, 0x0000FF, 0x8B4513, 0x00FF00, 0xFF0000, 0x000000, 0xD3D3D3};
        for (int i = 0; i < names.length; i++) {
            COLORS.put(names[i], colors[i]);
        }
    }

    @Override
    public void render(SuppliedSigns.Tile te, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
        if (destroyStage >= 0 || !te.hasWorld()) {
            return;
        }
        Block block = te.getBlockType();
        // Core's tile can sit under a backport's sign block while Core still supplies some of that tile's blocks: the
        // kind of sign from the block's name then, with the family's layout (rotation, or the facing's index).
        String path = block.getRegistryName() == null ? "" : block.getRegistryName().getPath();
        boolean wallHanging = block instanceof SuppliedSigns.WallHanging || path.endsWith("_wall_hanging_sign");
        boolean hanging = block instanceof SuppliedSigns.Hanging || path.endsWith("_hanging_sign");
        boolean standing = block instanceof BlockStandingSign || hanging && !wallHanging;
        GlStateManager.pushMatrix();
        if (hanging) {
            float yaw = wallHanging ? EnumFacing.byIndex(te.getBlockMetadata() & 7).getHorizontalAngle()
                    : te.getBlockMetadata() * 360 / 16.0F;
            GlStateManager.translate((float) x + 0.5F, (float) y + 0.9375F, (float) z + 0.5F);
            GlStateManager.rotate(-yaw, 0.0F, 1.0F, 0.0F);
            GlStateManager.translate(0.0F, -0.3125F, 0.0F);
        } else {
            GlStateManager.translate((float) x + 0.5F, (float) y + 0.5F, (float) z + 0.5F);
            if (standing) {
                GlStateManager.rotate(-(te.getBlockMetadata() * 360) / 16.0F, 0.0F, 1.0F, 0.0F);
            } else {
                int facing = te.getBlockMetadata();
                float angle = facing == 2 ? 180.0F : facing == 4 ? 90.0F : facing == 5 ? -90.0F : 0.0F;
                GlStateManager.rotate(-angle, 0.0F, 1.0F, 0.0F);
                GlStateManager.translate(0.0F, -0.3125F, -0.4375F);
            }
        }
        side(te, te.signText, te.frontColor(), te.glowing(true), hanging, te.lineBeingEdited);
        if ((standing || hanging) && te.hasBack()) {
            GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);
            side(te, te.backText, te.backColor(), te.glowing(false), hanging, -1);
        }
        GlStateManager.popMatrix();
    }

    private void side(SuppliedSigns.Tile te, ITextComponent[] lines, String color, boolean glowing, boolean hanging, int editing) {
        FontRenderer font = getFontRenderer();
        GlStateManager.pushMatrix();
        float scale;
        int width;
        int height;
        if (hanging) {
            scale = 0.015625F * 0.9F;
            GlStateManager.translate(0.0F, -0.32F, 0.073F);
            width = 60;
            height = 9;
        } else {
            scale = 0.010416667F;
            GlStateManager.translate(0.0F, 0.33333334F, 0.046666667F);
            width = 90;
            height = 10;
        }
        GlStateManager.scale(scale, -scale, scale);
        GlStateManager.glNormal3f(0.0F, 0.0F, -scale);
        GlStateManager.depthMask(false);
        int rgb = textColor(color, glowing);
        float lastX = OpenGlHelper.lastBrightnessX;
        float lastY = OpenGlHelper.lastBrightnessY;
        if (glowing) {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240.0F, 240.0F);
        }
        for (int line = 0; line < lines.length; line++) {
            if (lines[line] == null) {
                continue;
            }
            List<ITextComponent> split = GuiUtilRenderComponents.splitText(lines[line], width, font, false, true);
            String s = split != null && !split.isEmpty() ? split.get(0).getFormattedText() : "";
            if (line == editing) {
                s = "> " + s + " <";
            }
            font.drawString(s, -font.getStringWidth(s) / 2, line * height - lines.length * height / 2, rgb);
        }
        if (glowing) {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lastX, lastY);
        }
        GlStateManager.depthMask(true);
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.popMatrix();
    }

    /** A side's color: today's dark text (0.4 of the dye's) unless it glows, then the dye's own. */
    static int textColor(String dye, boolean glowing) {
        Integer full = COLORS.get(dye);
        if (full == null) {
            full = 0;
        }
        if (glowing) {
            return full == 0 ? 0xF0EBCC : full;
        }
        int r = (int) (((full >> 16) & 255) * 0.4D);
        int g = (int) (((full >> 8) & 255) * 0.4D);
        int b = (int) ((full & 255) * 0.4D);
        return r << 16 | g << 8 | b;
    }
}
