package com.exiledradio.backportcore.client.modernpacks.model;

import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.ModelZombie;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 26.3's {@code AdultZombifiedPiglinModel} (1.16's zombified piglin) as a 1.12 {@link ModelZombie}: the player mesh
 * without hat or jacket (sleeves and pants kept), a piglin head with snout, tusks and ears that sway, on the
 * zombie's pose. Still a {@code ModelBiped}, so held items, heads and armor sit where 1.12 puts them.
 */
@SideOnly(Side.CLIENT)
public final class ModernZombifiedPiglinModel extends ModelZombie {

    private static final float EAR_ANGLE = 30.0F * (float) (Math.PI / 180.0);

    private final ModelRenderer leftEar;
    private final ModelRenderer rightEar;

    public ModernZombifiedPiglinModel() {
        super(0.0F, false);
        bipedHead = new ModelRenderer(this, 0, 0);
        bipedHead.addBox(-5.0F, -8.0F, -4.0F, 10, 8, 8, 0.0F);
        bipedHead.setTextureOffset(31, 1).addBox(-2.0F, -4.0F, -5.0F, 4, 4, 1, 0.0F);
        bipedHead.setTextureOffset(2, 4).addBox(2.0F, -2.0F, -5.0F, 1, 2, 1, 0.0F);
        bipedHead.setTextureOffset(2, 0).addBox(-3.0F, -2.0F, -5.0F, 1, 2, 1, 0.0F);
        leftEar = new ModelRenderer(this, 51, 6);
        leftEar.addBox(0.0F, 0.0F, -2.0F, 1, 5, 4, 0.0F);
        leftEar.setRotationPoint(4.5F, -6.0F, 0.0F);
        rightEar = new ModelRenderer(this, 39, 6);
        rightEar.addBox(-1.0F, 0.0F, -2.0F, 1, 5, 4, 0.0F);
        rightEar.setRotationPoint(-4.5F, -6.0F, 0.0F);
        bipedHead.addChild(leftEar);
        bipedHead.addChild(rightEar);
        bipedHeadwear = new ModelRenderer(this, 32, 0);
        bipedHeadwear.showModel = false;
        bipedBody = new ModelRenderer(this, 16, 16);
        bipedBody.addBox(-4.0F, 0.0F, -2.0F, 8, 12, 4, 0.0F);
        bipedRightArm = limb(40, 16, -3.0F, -2.0F, -5.0F, 2.0F, 40, 32);
        bipedLeftArm = limb(32, 48, -1.0F, -2.0F, 5.0F, 2.0F, 48, 48);
        bipedRightLeg = limb(0, 16, -2.0F, 0.0F, -1.9F, 12.0F, 0, 32);
        bipedLeftLeg = limb(16, 48, -2.0F, 0.0F, 1.9F, 12.0F, 0, 48);
    }

    /** An arm or leg (4x12x4) at its pivot, with its sleeve or pants a quarter pixel out. */
    private ModelRenderer limb(int u, int v, float x0, float y0, float px, float py, int overlayU, int overlayV) {
        ModelRenderer limb = new ModelRenderer(this, u, v);
        limb.addBox(x0, y0, -2.0F, 4, 12, 4, 0.0F);
        limb.setRotationPoint(px, py, 0.0F);
        ModelRenderer overlay = new ModelRenderer(this, overlayU, overlayV);
        overlay.addBox(x0, y0, -2.0F, 4, 12, 4, 0.25F);
        limb.addChild(overlay);
        return limb;
    }

    @Override
    public void setRotationAngles(float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch,
            float scaleFactor, Entity entity) {
        super.setRotationAngles(limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scaleFactor, entity);
        // AbstractPiglinModel.setupAnim: the ears sway with time and walking.
        float frequency = ageInTicks * 0.1F + limbSwing * 0.5F;
        float amplitude = 0.08F + limbSwingAmount * 0.4F;
        leftEar.rotateAngleZ = -EAR_ANGLE - MathHelper.cos(frequency * 1.2F) * amplitude;
        rightEar.rotateAngleZ = EAR_ANGLE + MathHelper.cos(frequency) * amplitude;
    }
}
