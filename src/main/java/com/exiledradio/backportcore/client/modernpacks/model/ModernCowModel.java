package com.exiledradio.backportcore.client.modernpacks.model;

import net.minecraft.client.model.ModelCow;
import net.minecraft.client.model.ModelRenderer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 1.21.5's cow ({@code CowModel}, the same through 26.x) as a 1.12 {@link ModelCow}: a 64x64 texture, a muzzle of
 * its own, the horns a pixel further forward, the front legs a pixel back and the left legs mirrored. Still a
 * {@code ModelQuadruped}, so 1.12's walk, head look, baby scaling and the mooshroom's mushrooms (on {@code head})
 * work as before.
 */
@SideOnly(Side.CLIENT)
public final class ModernCowModel extends ModelCow {

    public ModernCowModel() {
        textureWidth = 64;
        textureHeight = 64;
        head = new ModelRenderer(this, 0, 0);
        head.addBox(-4.0F, -4.0F, -6.0F, 8, 8, 6, 0.0F);
        head.setTextureOffset(1, 33).addBox(-3.0F, 1.0F, -7.0F, 6, 3, 1, 0.0F);
        head.setTextureOffset(22, 0).addBox(-5.0F, -5.0F, -5.0F, 1, 3, 1, 0.0F);
        head.setTextureOffset(22, 0).addBox(4.0F, -5.0F, -5.0F, 1, 3, 1, 0.0F);
        head.setRotationPoint(0.0F, 4.0F, -8.0F);
        body = new ModelRenderer(this, 18, 4);
        body.addBox(-6.0F, -10.0F, -7.0F, 12, 18, 10, 0.0F);
        body.setTextureOffset(52, 0).addBox(-2.0F, 2.0F, -8.0F, 4, 6, 1);
        body.setRotationPoint(0.0F, 5.0F, 2.0F);
        leg1 = leg(false, -4.0F, 7.0F);
        leg2 = leg(true, 4.0F, 7.0F);
        leg3 = leg(false, -4.0F, -5.0F);
        leg4 = leg(true, 4.0F, -5.0F);
    }

    private ModelRenderer leg(boolean mirror, float x, float z) {
        ModelRenderer leg = new ModelRenderer(this, 0, 16);
        leg.mirror = mirror;
        leg.addBox(-2.0F, 0.0F, -2.0F, 4, 12, 4, 0.0F);
        leg.setRotationPoint(x, 12.0F, z);
        return leg;
    }
}
