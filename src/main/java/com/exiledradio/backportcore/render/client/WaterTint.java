package com.exiledradio.backportcore.render.client;

import java.awt.image.BufferedImage;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.water.WaterColors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.biome.BiomeColorHelper;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Patch P214 (docs/PATCHES.md): water in other mods' block and item models. 1.12.2's water texture is blue, so a sink,
 * bath or tank drew {@code blocks/water_still} with no tint. 1.13's is gray (Update Aquatic Backport or a modern
 * resource pack puts it in place) and the same models came out gray. Where 1.13 and later draw such water, the model
 * asks for the biome's water color; here every baked face with a water sprite and no tint gets {@link #TINT}, which
 * {@code BlockColors} and {@code ItemColors} answer with it. Faces with a tint of their own are the mod's business.
 * With a blue water texture (1.12.2's, or a pack's) nothing changes.
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID, value = Side.CLIENT)
public final class WaterTint {

    /** A tint index no model file uses. */
    public static final int TINT = 0x57A7E4;

    /** Whether the water texture in place is gray; null until a face asks after a stitch. */
    @Nullable
    private static volatile Boolean gray;

    private WaterTint() {
    }

    /** Every resource load stitches the atlas before it bakes models. */
    @SubscribeEvent
    public static void onStitch(TextureStitchEvent.Pre event) {
        gray = null;
    }

    /** From {@code FaceBakery.makeBakedQuad}: the face, tinted if it is untinted gray water. */
    public static BakedQuad quad(BakedQuad q) {
        TextureAtlasSprite sprite = q == null ? null : q.getSprite();
        if (sprite == null || q.hasTintIndex() || !isWater(sprite.getIconName()) || !gray()) {
            return q;
        }
        return new BakedQuad(q.getVertexData(), TINT, q.getFace(), sprite, q.shouldApplyDiffuseLighting(), q.getFormat());
    }

    private static boolean isWater(String name) {
        return name != null && name.startsWith("minecraft:blocks/water_")
                && (name.endsWith("_still") || name.endsWith("_flow") || name.endsWith("_overlay"));
    }

    /** From {@code BlockColors.colorMultiplier}, for {@link #TINT} alone. */
    public static int block(@Nullable IBlockAccess world, @Nullable BlockPos pos) {
        return world != null && pos != null ? BiomeColorHelper.getWaterColorAtPos(world, pos) : item();
    }

    /** From {@code ItemColors.colorMultiplier}, for {@link #TINT} alone: an item has no biome. */
    public static int item() {
        int fluid = FluidRegistry.WATER.getColor() & 0xFFFFFF;
        return fluid == 0xFFFFFF ? WaterColors.DEFAULT_WATER : fluid;
    }

    private static boolean gray() {
        Boolean g = gray;
        if (g == null) {
            g = readGray();
            gray = g;
        }
        return g;
    }

    private static boolean readGray() {
        try (IResource r = Minecraft.getMinecraft().getResourceManager().getResource(new ResourceLocation("textures/blocks/water_still.png"))) {
            BufferedImage image = ImageIO.read(r.getInputStream());
            long spread = 0;
            int size = image.getWidth() * image.getWidth();
            for (int i = 0; i < size; i++) {
                int c = image.getRGB(i % image.getWidth(), i / image.getWidth());
                int red = c >> 16 & 0xFF;
                int green = c >> 8 & 0xFF;
                int blue = c & 0xFF;
                spread += Math.max(red, Math.max(green, blue)) - Math.min(red, Math.min(green, blue));
            }
            return spread <= 8L * size;
        } catch (Exception e) {
            BackportCore.LOGGER.warn("Water in mods' models keeps its colors: the water texture cannot be read ({}).", e.toString());
            return false;
        }
    }
}
