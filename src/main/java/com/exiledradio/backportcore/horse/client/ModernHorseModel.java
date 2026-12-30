package com.exiledradio.backportcore.horse.client;

import com.exiledradio.backportcore.worn.client.GearLayer;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.AbstractHorse;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.Arrays;

/**
 * The horse model 1.13 brought (18w03a), as 1.14.4's {@code HorseModel} has it (1.14 added only the inflate for its
 * armor layer): one box per leg, no hoof or shin segments, a head box with the
 * neck, mane, mouth and ears as its children, a straight tail on the body, and the saddle, bridle and reins as parts
 * of their own, shown only on a saddled horse (the reins only when ridden). Laid out for 1.14's 64x64 textures.
 * Transcribed box for box from 1.14.4's code: {@code ModelPart} is 1.12.2's {@link ModelRenderer}.
 */
@SideOnly(Side.CLIENT)
public class ModernHorseModel extends ModelBase {

    protected final ModelRenderer body;
    protected final ModelRenderer headParts;
    private final ModelRenderer leg1A;
    private final ModelRenderer leg2A;
    private final ModelRenderer leg3A;
    private final ModelRenderer leg4A;
    private final ModelRenderer tail;
    private final ModelRenderer[] saddleParts;
    private final ModelRenderer[] ridingParts;
    /** Whether the saddle's parts are drawn; null: as the horse is saddled. */
    private Boolean saddle;

    /** For a model that draws the saddle always, or never. */
    public ModernHorseModel saddle(boolean shown) {
        this.saddle = shown;
        return this;
    }

    /** @param inflate how far the boxes that take it grow (0 for the horse, 0.1 for its armor) */
    public ModernHorseModel(float inflate) {
        this.textureWidth = 64;
        this.textureHeight = 64;
        this.body = new ModelRenderer(this, 0, 32);
        this.body.addBox(-5.0F, -8.0F, -17.0F, 10, 10, 22, 0.05F);
        this.body.setRotationPoint(0.0F, 11.0F, 5.0F);
        this.headParts = new ModelRenderer(this, 0, 35);
        this.headParts.addBox(-2.05F, -6.0F, -2.0F, 4, 12, 7);
        this.headParts.rotateAngleX = (float) (Math.PI / 6);
        ModelRenderer head = new ModelRenderer(this, 0, 13);
        head.addBox(-3.0F, -11.0F, -2.0F, 6, 5, 7, inflate);
        ModelRenderer mane = new ModelRenderer(this, 56, 36);
        mane.addBox(-1.0F, -11.0F, 5.01F, 2, 16, 2, inflate);
        ModelRenderer upperMouth = new ModelRenderer(this, 0, 25);
        upperMouth.addBox(-2.0F, -11.0F, -7.0F, 4, 5, 5, inflate);
        this.headParts.addChild(head);
        this.headParts.addChild(mane);
        this.headParts.addChild(upperMouth);
        this.addEarModels(this.headParts);
        this.leg1A = new ModelRenderer(this, 48, 21);
        this.leg1A.mirror = true;
        this.leg1A.addBox(-3.0F, -1.01F, -1.0F, 4, 11, 4, inflate);
        this.leg1A.setRotationPoint(4.0F, 14.0F, 7.0F);
        this.leg2A = new ModelRenderer(this, 48, 21);
        this.leg2A.addBox(-1.0F, -1.01F, -1.0F, 4, 11, 4, inflate);
        this.leg2A.setRotationPoint(-4.0F, 14.0F, 7.0F);
        this.leg3A = new ModelRenderer(this, 48, 21);
        this.leg3A.mirror = true;
        this.leg3A.addBox(-3.0F, -1.01F, -1.9F, 4, 11, 4, inflate);
        this.leg3A.setRotationPoint(4.0F, 6.0F, -12.0F);
        this.leg4A = new ModelRenderer(this, 48, 21);
        this.leg4A.addBox(-1.0F, -1.01F, -1.9F, 4, 11, 4, inflate);
        this.leg4A.setRotationPoint(-4.0F, 6.0F, -12.0F);
        this.tail = new ModelRenderer(this, 42, 36);
        this.tail.addBox(-1.5F, 0.0F, 0.0F, 3, 14, 4, inflate);
        this.tail.setRotationPoint(0.0F, -5.0F, 2.0F);
        this.tail.rotateAngleX = (float) (Math.PI / 6);
        this.body.addChild(this.tail);
        ModelRenderer saddle = new ModelRenderer(this, 26, 0);
        saddle.addBox(-5.0F, -8.0F, -9.0F, 10, 9, 9, 0.5F);
        this.body.addChild(saddle);
        ModelRenderer leftSaddleMouth = new ModelRenderer(this, 29, 5);
        leftSaddleMouth.addBox(2.0F, -9.0F, -6.0F, 1, 2, 2, inflate);
        this.headParts.addChild(leftSaddleMouth);
        ModelRenderer rightSaddleMouth = new ModelRenderer(this, 29, 5);
        rightSaddleMouth.addBox(-3.0F, -9.0F, -6.0F, 1, 2, 2, inflate);
        this.headParts.addChild(rightSaddleMouth);
        ModelRenderer leftSaddleLine = new ModelRenderer(this, 32, 2);
        leftSaddleLine.addBox(3.1F, -6.0F, -8.0F, 0, 3, 16, inflate);
        leftSaddleLine.rotateAngleX = (float) (-Math.PI / 6);
        this.headParts.addChild(leftSaddleLine);
        ModelRenderer rightSaddleLine = new ModelRenderer(this, 32, 2);
        rightSaddleLine.addBox(-3.1F, -6.0F, -8.0F, 0, 3, 16, inflate);
        rightSaddleLine.rotateAngleX = (float) (-Math.PI / 6);
        this.headParts.addChild(rightSaddleLine);
        ModelRenderer headSaddle = new ModelRenderer(this, 1, 1);
        headSaddle.addBox(-3.0F, -11.0F, -1.9F, 6, 5, 6, 0.2F);
        this.headParts.addChild(headSaddle);
        ModelRenderer mouthSaddleWrap = new ModelRenderer(this, 19, 0);
        mouthSaddleWrap.addBox(-2.0F, -11.0F, -4.0F, 4, 5, 2, 0.2F);
        this.headParts.addChild(mouthSaddleWrap);
        this.saddleParts = new ModelRenderer[] {saddle, leftSaddleMouth, rightSaddleMouth, headSaddle, mouthSaddleWrap};
        this.ridingParts = new ModelRenderer[] {leftSaddleLine, rightSaddleLine};
    }

    /** Leaves the head and neck without the tack, seen from the side, as this model's only part. Never drawn after. */
    ModernHorseModel faceOnly() {
        this.headParts.childModels.removeAll(Arrays.asList(this.saddleParts));
        this.headParts.childModels.removeAll(Arrays.asList(this.ridingParts));
        this.headParts.rotateAngleY = (float) (Math.PI / 2);
        this.boxList.clear();
        this.boxList.add(this.headParts);
        return this;
    }

    /** The horse's ears; a donkey's and a mule's are longer ({@link ModernChestedHorseModel}). */
    protected void addEarModels(ModelRenderer headParts) {
        ModelRenderer leftEar = new ModelRenderer(this, 19, 16);
        leftEar.addBox(0.55F, -13.0F, 4.0F, 2, 3, 1, -0.001F);
        ModelRenderer rightEar = new ModelRenderer(this, 19, 16);
        rightEar.addBox(-2.55F, -13.0F, 4.0F, 2, 3, 1, -0.001F);
        headParts.addChild(leftEar);
        headParts.addChild(rightEar);
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
                       float headPitch, float scale) {
        AbstractHorse horse = (AbstractHorse) entity;
        boolean baby = horse.isChild();
        // LivingEntity.getScale(): 0.5 for a baby.
        float size = baby ? 0.5F : 1.0F;
        boolean saddled = this.saddle != null ? this.saddle
                : horse.isHorseSaddled() && !GearLayer.instead(horse, true);
        boolean ridden = horse.isBeingRidden();
        for (ModelRenderer part : this.saddleParts) {
            part.showModel = saddled;
        }
        for (ModelRenderer part : this.ridingParts) {
            part.showModel = ridden && saddled;
        }
        if (baby) {
            GlStateManager.pushMatrix();
            GlStateManager.scale(size, 0.5F + size * 0.5F, size);
            GlStateManager.translate(0.0F, 0.95F * (1.0F - size), 0.0F);
        }
        this.leg1A.render(scale);
        this.leg2A.render(scale);
        this.leg3A.render(scale);
        this.leg4A.render(scale);
        if (baby) {
            GlStateManager.popMatrix();
            GlStateManager.pushMatrix();
            GlStateManager.scale(size, size, size);
            GlStateManager.translate(0.0F, 2.3F * (1.0F - size), 0.0F);
        }
        this.body.render(scale);
        if (baby) {
            GlStateManager.popMatrix();
            GlStateManager.pushMatrix();
            float headSize = size + 0.1F * size;
            GlStateManager.scale(headSize, headSize, headSize);
            GlStateManager.translate(0.0F, 2.25F * (1.0F - headSize), 0.1F * (1.4F - headSize));
        }
        this.headParts.render(scale);
        if (baby) {
            GlStateManager.popMatrix();
        }
    }

    /** 1.14's {@code prepareMobModel}: grazing, rearing, the mouth, the gait, the tail swish. */
    @Override
    public void setLivingAnimations(EntityLivingBase entity, float limbSwing, float limbSwingAmount, float partialTicks) {
        super.setLivingAnimations(entity, limbSwing, limbSwingAmount, partialTicks);
        AbstractHorse horse = (AbstractHorse) entity;
        float bodyYaw = rotlerp(horse.prevRenderYawOffset, horse.renderYawOffset, partialTicks);
        float headYaw = rotlerp(horse.prevRotationYawHead, horse.rotationYawHead, partialTicks);
        float pitch = horse.prevRotationPitch + (horse.rotationPitch - horse.prevRotationPitch) * partialTicks;
        float yaw = headYaw - bodyYaw;
        float pitchRad = pitch * 0.017453292F;
        if (yaw > 20.0F) {
            yaw = 20.0F;
        }
        if (yaw < -20.0F) {
            yaw = -20.0F;
        }
        if (limbSwingAmount > 0.2F) {
            pitchRad += MathHelper.cos(limbSwing * 0.4F) * 0.15F * limbSwingAmount;
        }
        float eat = horse.getGrassEatingAmount(partialTicks);
        float stand = horse.getRearingAmount(partialTicks);
        float notStand = 1.0F - stand;
        float mouth = horse.getMouthOpennessAngle(partialTicks);
        boolean swishing = horse.tailCounter != 0;
        float time = horse.ticksExisted + partialTicks;
        this.headParts.rotationPointY = 4.0F;
        this.headParts.rotationPointZ = -12.0F;
        this.body.rotateAngleX = 0.0F;
        this.headParts.rotateAngleX = (float) (Math.PI / 6) + pitchRad;
        this.headParts.rotateAngleY = yaw * 0.017453292F;
        float water = horse.isInWater() ? 0.2F : 1.0F;
        float swing = MathHelper.cos(water * limbSwing * 0.6662F + (float) Math.PI);
        float frontSwing = swing * 0.8F * limbSwingAmount;
        float headAtRest = (1.0F - Math.max(stand, eat))
                * ((float) (Math.PI / 6) + pitchRad + mouth * MathHelper.sin(time) * 0.05F);
        this.headParts.rotateAngleX = stand * ((float) (Math.PI / 12) + pitchRad)
                + eat * (2.1816616F + MathHelper.sin(time) * 0.05F) + headAtRest;
        this.headParts.rotateAngleY = stand * yaw * 0.017453292F + (1.0F - Math.max(stand, eat)) * this.headParts.rotateAngleY;
        this.headParts.rotationPointY = stand * -4.0F + eat * 11.0F + (1.0F - Math.max(stand, eat)) * this.headParts.rotationPointY;
        this.headParts.rotationPointZ = stand * -4.0F + eat * -12.0F + (1.0F - Math.max(stand, eat)) * this.headParts.rotationPointZ;
        this.body.rotateAngleX = stand * (float) (-Math.PI / 4) + notStand * this.body.rotateAngleX;
        float rearBack = (float) (Math.PI / 12) * stand;
        float rearFront = MathHelper.cos(time * 0.6F + (float) Math.PI);
        this.leg3A.rotationPointY = 2.0F * stand + 14.0F * notStand;
        this.leg3A.rotationPointZ = -6.0F * stand - 10.0F * notStand;
        this.leg4A.rotationPointY = this.leg3A.rotationPointY;
        this.leg4A.rotationPointZ = this.leg3A.rotationPointZ;
        float leftFront = ((float) (-Math.PI / 3) + rearFront) * stand + frontSwing * notStand;
        float rightFront = ((float) (-Math.PI / 3) - rearFront) * stand - frontSwing * notStand;
        this.leg1A.rotateAngleX = rearBack - swing * 0.5F * limbSwingAmount * notStand;
        this.leg2A.rotateAngleX = rearBack + swing * 0.5F * limbSwingAmount * notStand;
        this.leg3A.rotateAngleX = leftFront;
        this.leg4A.rotateAngleX = rightFront;
        this.tail.rotateAngleX = (float) (Math.PI / 6) + limbSwingAmount * 0.75F;
        this.tail.rotationPointY = -5.0F + limbSwingAmount;
        this.tail.rotationPointZ = 2.0F + limbSwingAmount * 2.0F;
        if (swishing) {
            this.tail.rotateAngleY = MathHelper.cos(time * 0.7F);
        } else {
            this.tail.rotateAngleY = 0.0F;
        }
    }

    private static float rotlerp(float from, float to, float t) {
        float d = to - from;
        while (d < -180.0F) {
            d += 360.0F;
        }
        while (d >= 180.0F) {
            d -= 360.0F;
        }
        return from + t * d;
    }
}
