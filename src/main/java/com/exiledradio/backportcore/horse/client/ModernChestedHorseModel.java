package com.exiledradio.backportcore.horse.client;

import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.AbstractChestHorse;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The donkey and mule model 1.13 brought, as 1.14.4's {@code ChestedHorseModel} has it: the horse model with long ears and a chest on
 * each side, shown while the animal carries one.
 */
@SideOnly(Side.CLIENT)
public class ModernChestedHorseModel extends ModernHorseModel {

    private final ModelRenderer boxL;
    private final ModelRenderer boxR;

    public ModernChestedHorseModel(float inflate) {
        super(inflate);
        this.boxL = new ModelRenderer(this, 26, 21);
        this.boxL.addBox(-4.0F, 0.0F, -2.0F, 8, 8, 3);
        this.boxR = new ModelRenderer(this, 26, 21);
        this.boxR.addBox(-4.0F, 0.0F, -2.0F, 8, 8, 3);
        this.boxL.rotateAngleY = (float) (-Math.PI / 2);
        this.boxR.rotateAngleY = (float) (Math.PI / 2);
        this.boxL.setRotationPoint(6.0F, -8.0F, 0.0F);
        this.boxR.setRotationPoint(-6.0F, -8.0F, 0.0F);
        this.body.addChild(this.boxL);
        this.body.addChild(this.boxR);
    }

    @Override
    protected void addEarModels(ModelRenderer headParts) {
        ModelRenderer leftEar = new ModelRenderer(this, 0, 12);
        leftEar.addBox(-1.0F, -7.0F, 0.0F, 2, 7, 1);
        leftEar.setRotationPoint(1.25F, -10.0F, 4.0F);
        ModelRenderer rightEar = new ModelRenderer(this, 0, 12);
        rightEar.addBox(-1.0F, -7.0F, 0.0F, 2, 7, 1);
        rightEar.setRotationPoint(-1.25F, -10.0F, 4.0F);
        leftEar.rotateAngleX = (float) (Math.PI / 12);
        leftEar.rotateAngleZ = (float) (Math.PI / 12);
        rightEar.rotateAngleX = (float) (Math.PI / 12);
        rightEar.rotateAngleZ = (float) (-Math.PI / 12);
        headParts.addChild(leftEar);
        headParts.addChild(rightEar);
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
                       float headPitch, float scale) {
        boolean chest = entity instanceof AbstractChestHorse && ((AbstractChestHorse) entity).hasChest();
        this.boxL.showModel = chest;
        this.boxR.showModel = chest;
        super.render(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale);
    }
}
