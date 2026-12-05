package com.exiledradio.backportcore.render.client;

import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraftforge.fml.client.FMLClientHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * What patch P119 (docs/PATCHES.md) calls from {@code FaceBakery.makeBakedQuad}: the face's UVs pulled a quarter
 * of an atlas pixel toward their center, as 1.14's {@code FaceBakery.makeBakedQuad} and 1.16's {@code bakeQuad} do,
 * so a face never samples its neighbor in the atlas (the lines at block edges). A new {@link BlockFaceUV} is
 * returned; the model's own is left as it was, so a face baked again (other rotations, other variants) starts from
 * the same UVs and two threads baking at once see no half-written array.
 */
@SideOnly(Side.CLIENT)
public final class TextureEdgeHooks {

    private static Boolean optifine;

    private TextureEdgeHooks() {
    }

    public static BlockFaceUV shrink(BlockFaceUV uv, TextureAtlasSprite sprite) {
        if (uv == null || sprite == null || uv.uvs == null || uv.uvs.length < 4 || optifine()) {
            return uv;
        }
        float spanU = sprite.getMaxU() - sprite.getMinU();
        float spanV = sprite.getMaxV() - sprite.getMinV();
        if (!(spanU > 0.0F) || !(spanV > 0.0F)) {
            return uv;
        }
        // 4 / the atlas size in pixels: a quarter of an atlas pixel's share of the face's 16 units (1.14's f2).
        float ratio = 4.0F / Math.max(sprite.getIconWidth() / spanU, sprite.getIconHeight() / spanV);
        if (!(ratio > 0.0F) || Float.isInfinite(ratio)) {
            return uv;
        }
        float[] uvs = uv.uvs.clone();
        float cu = (uvs[0] + uvs[2]) / 2.0F;
        float cv = (uvs[1] + uvs[3]) / 2.0F;
        uvs[0] = lerp(ratio, uvs[0], cu);
        uvs[2] = lerp(ratio, uvs[2], cu);
        uvs[1] = lerp(ratio, uvs[1], cv);
        uvs[3] = lerp(ratio, uvs[3], cv);
        return new BlockFaceUV(uvs, uv.rotation);
    }

    private static float lerp(float t, float a, float b) {
        return a + t * (b - a);
    }

    /** OptiFine has its own fix in its {@code FaceBakery}. */
    private static boolean optifine() {
        if (optifine == null) {
            optifine = FMLClientHandler.instance().hasOptifine();
        }
        return optifine;
    }
}
