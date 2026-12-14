package com.exiledradio.backportcore.entity.client;

import net.minecraft.client.renderer.BlockModelRenderer;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.entity.Entity;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Patch P191's client part: an invisible item frame draws its item only. Since 1.9.0. */
@SideOnly(Side.CLIENT)
public final class InvisibleFrames {

    private InvisibleFrames() {
    }

    /** In {@code RenderItemFrame.doRender}, for {@code renderModelBrightnessColor} of the frame itself. */
    public static void frame(BlockModelRenderer renderer, IBakedModel model, float brightness, float r, float g, float b, Entity e) {
        if (!e.isInvisible()) {
            renderer.renderModelBrightnessColor(model, brightness, r, g, b);
        }
    }
}
