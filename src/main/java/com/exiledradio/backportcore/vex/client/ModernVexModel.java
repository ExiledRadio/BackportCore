package com.exiledradio.backportcore.vex.client;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.monster.EntityVex;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHandSide;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The vex model 1.19.3 brought (22w45a), transcribed box for box from its {@code VexModel}: a 5x5x5 head, a two-box
 * body (the lower one shrunk by 0.2), two thin arms and two flat wings on the body, laid out for its 32x32 textures.
 * {@code ModelPart} is 1.12.2's {@link ModelRenderer}, {@code CubeDeformation} the box's inflate, {@code resetPose} a
 * reset to the rotations below (all 0).
 *
 * <p>The charging pose: 1.19.3 raised the right arm with or without a sword. 1.19.4 raised whichever arms hold an
 * item, and both arms, reaching forward, when neither does ({@link #emptyHandsPose}); 26.x is the same.
 */
@SideOnly(Side.CLIENT)
public class ModernVexModel extends ModelBase {

    private final ModelRenderer root;
    private final ModelRenderer head;
    private final ModelRenderer body;
    private final ModelRenderer rightArm;
    private final ModelRenderer leftArm;
    private final ModelRenderer rightWing;
    private final ModelRenderer leftWing;

    /** 1.19.4's charging arms (raised by what each hand holds, both forward when empty); 1.19.3's when false. */
    boolean emptyHandsPose = true;

    public ModernVexModel() {
        this.textureWidth = 32;
        this.textureHeight = 32;
        this.root = new ModelRenderer(this, 0, 0);
        this.root.setRotationPoint(0.0F, -2.5F, 0.0F);
        this.head = new ModelRenderer(this, 0, 0);
        this.head.addBox(-2.5F, -5.0F, -2.5F, 5, 5, 5, 0.0F);
        this.head.setRotationPoint(0.0F, 20.0F, 0.0F);
        this.root.addChild(this.head);
        this.body = new ModelRenderer(this, 0, 10);
        this.body.addBox(-1.5F, 0.0F, -1.0F, 3, 4, 2, 0.0F);
        this.body.setTextureOffset(0, 16);
        this.body.addBox(-1.5F, 1.0F, -1.0F, 3, 5, 2, -0.2F);
        this.body.setRotationPoint(0.0F, 20.0F, 0.0F);
        this.root.addChild(this.body);
        this.rightArm = new ModelRenderer(this, 23, 0);
        this.rightArm.addBox(-1.25F, -0.5F, -1.0F, 2, 4, 2, -0.1F);
        this.rightArm.setRotationPoint(-1.75F, 0.25F, 0.0F);
        this.body.addChild(this.rightArm);
        this.leftArm = new ModelRenderer(this, 23, 6);
        this.leftArm.addBox(-0.75F, -0.5F, -1.0F, 2, 4, 2, -0.1F);
        this.leftArm.setRotationPoint(1.75F, 0.25F, 0.0F);
        this.body.addChild(this.leftArm);
        this.leftWing = new ModelRenderer(this, 16, 14);
        this.leftWing.mirror = true;
        this.leftWing.addBox(0.0F, 0.0F, 0.0F, 0, 5, 8, 0.0F);
        this.leftWing.setRotationPoint(0.5F, 1.0F, 1.0F);
        this.body.addChild(this.leftWing);
        this.rightWing = new ModelRenderer(this, 16, 14);
        this.rightWing.addBox(0.0F, 0.0F, 0.0F, 0, 5, 8, 0.0F);
        this.rightWing.setRotationPoint(-0.5F, 1.0F, 1.0F);
        this.body.addChild(this.rightWing);
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
                       float headPitch, float scale) {
        this.setRotationAngles(limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale, entity);
        this.root.render(scale);
    }

    @Override
    public void setRotationAngles(float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
                                  float headPitch, float scale, Entity entity) {
        for (ModelRenderer part : new ModelRenderer[] {this.root, this.head, this.body, this.rightArm, this.leftArm,
                this.rightWing, this.leftWing}) {
            part.rotateAngleX = 0.0F;
            part.rotateAngleY = 0.0F;
            part.rotateAngleZ = 0.0F;
        }
        boolean charging = entity instanceof EntityVex && ((EntityVex) entity).isCharging();
        this.head.rotateAngleY = netHeadYaw * ((float) Math.PI / 180.0F);
        this.head.rotateAngleX = headPitch * ((float) Math.PI / 180.0F);
        if (this.emptyHandsPose) {
            // 1.19.4 to 26.x.
            float bob = MathHelper.cos(ageInTicks * 5.5F * ((float) Math.PI / 180.0F)) * 0.1F;
            this.rightArm.rotateAngleZ = (float) (Math.PI / 5) + bob;
            this.leftArm.rotateAngleZ = -((float) (Math.PI / 5) + bob);
            if (charging) {
                this.body.rotateAngleX = 0.0F;
                EntityVex vex = (EntityVex) entity;
                boolean rightMain = vex.getPrimaryHand() == EnumHandSide.RIGHT;
                ItemStack right = rightMain ? vex.getHeldItemMainhand() : vex.getHeldItemOffhand();
                ItemStack left = rightMain ? vex.getHeldItemOffhand() : vex.getHeldItemMainhand();
                this.armsCharging(!right.isEmpty(), !left.isEmpty(), bob);
            } else {
                this.body.rotateAngleX = (float) (Math.PI / 20);
            }
        } else {
            // 1.19.3.
            float sway = (float) (Math.PI / 5) + MathHelper.cos(ageInTicks * 5.5F * ((float) Math.PI / 180.0F)) * 0.1F;
            if (charging) {
                this.body.rotateAngleX = 0.0F;
                this.rightArm.rotateAngleX = (float) (Math.PI * 7.0 / 6.0);
                this.rightArm.rotateAngleY = (float) (Math.PI / 12);
                this.rightArm.rotateAngleZ = -0.47123888F;
            } else {
                this.body.rotateAngleX = (float) (Math.PI / 20);
                this.rightArm.rotateAngleZ = sway;
            }
            this.leftArm.rotateAngleZ = -sway;
        }
        this.rightWing.rotationPointY = 1.0F;
        this.leftWing.rotationPointY = 1.0F;
        this.leftWing.rotateAngleY = 1.0995574F + MathHelper.cos(ageInTicks * 45.836624F * ((float) Math.PI / 180.0F))
                * ((float) Math.PI / 180.0F) * 16.2F;
        this.rightWing.rotateAngleY = -this.leftWing.rotateAngleY;
        this.leftWing.rotateAngleX = 0.47123888F;
        this.leftWing.rotateAngleZ = -0.47123888F;
        this.rightWing.rotateAngleX = 0.47123888F;
        this.rightWing.rotateAngleZ = 0.47123888F;
    }

    private void armsCharging(boolean rightHolds, boolean leftHolds, float bob) {
        if (!rightHolds && !leftHolds) {
            this.rightArm.rotateAngleX = -1.2217305F;
            this.rightArm.rotateAngleY = (float) (Math.PI / 12);
            this.rightArm.rotateAngleZ = -0.47123888F - bob;
            this.leftArm.rotateAngleX = -1.2217305F;
            this.leftArm.rotateAngleY = (float) (-Math.PI / 12);
            this.leftArm.rotateAngleZ = 0.47123888F + bob;
            return;
        }
        if (rightHolds) {
            this.rightArm.rotateAngleX = (float) (Math.PI * 7.0 / 6.0);
            this.rightArm.rotateAngleY = (float) (Math.PI / 12);
            this.rightArm.rotateAngleZ = -0.47123888F - bob;
        }
        if (leftHolds) {
            this.leftArm.rotateAngleX = (float) (Math.PI * 7.0 / 6.0);
            this.leftArm.rotateAngleY = (float) (-Math.PI / 12);
            this.leftArm.rotateAngleZ = 0.47123888F + bob;
        }
    }

    /** 1.19.3's {@code translateToHand}: to the arm, scaled to 0.55, onto the hand. */
    void translateToHand(EnumHandSide side, float scale) {
        boolean right = side == EnumHandSide.RIGHT;
        this.root.postRender(scale);
        this.body.postRender(scale);
        (right ? this.rightArm : this.leftArm).postRender(scale);
        GlStateManager.scale(0.55F, 0.55F, 0.55F);
        GlStateManager.translate(right ? 0.046875F : -0.046875F, -0.15625F, 0.078125F);
    }
}
