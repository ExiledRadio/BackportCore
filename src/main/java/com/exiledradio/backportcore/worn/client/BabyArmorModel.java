package com.exiledradio.backportcore.worn.client;

import com.exiledradio.backportcore.client.model.CubeDeformation;
import com.exiledradio.backportcore.client.model.CubeListBuilder;
import com.exiledradio.backportcore.client.model.LayerDefinition;
import com.exiledradio.backportcore.client.model.MeshDefinition;
import com.exiledradio.backportcore.client.model.ModelPart;
import com.exiledradio.backportcore.client.model.PartDefinition;
import com.exiledradio.backportcore.client.model.PartPose;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.entity.Entity;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 26.4's {@code HumanoidModel.createBabyArmorMesh}, the layout of {@code humanoid_baby} textures, on a 1.12.2 baby:
 * posed as the armor model it stands in for, and stretched from 26.4's 9 pixels below the neck to 1.12.2's 12.
 */
@SideOnly(Side.CLIENT)
final class BabyArmorModel extends ModelBase {

    private static final float STRETCH = 12 / 9F;

    private final EntityEquipmentSlot slot;
    private final ModelPart head;
    private final ModelPart body;
    private final ModelPart waist;
    private final ModelPart[] arms;
    private final ModelPart[] legs;
    private ModelBiped like;

    BabyArmorModel(EntityEquipmentSlot slot) {
        this.slot = slot;
        CubeDeformation g = new CubeDeformation(-0.1F, slot == EntityEquipmentSlot.LEGS ? 0.3F : 0.5F, 0.3F);
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4.5F, -7.0F, -4.5F, 9.0F, 8.0F, 8.0F, g), PartPose.offset(0, 15, 0));
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 17).addBox(-3.0F, -3.0F, -1.5F, 6.0F, 5.0F, 3.0F, g), PartPose.offset(0, 18, 0));
        root.addOrReplaceChild("waist", CubeListBuilder.create().texOffs(0, 36).addBox(-3.0F, -1.2F, -1.49F, 5.9F, 2.0F, 2.9F, g.extend(-0.1F)),
                PartPose.offset(0, 19, 0));
        root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(30, 25).addBox(-1.0F, 0.0F, -1.53F, 2.0F, 5.0F, 3.0F, g),
                PartPose.offset(-3.5F, 15.5F, 0));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(30, 17).addBox(-1.0F, 0.0F, -1.53F, 2.0F, 5.0F, 3.0F, g),
                PartPose.offset(3.5F, 15.5F, 0));
        boolean feet = slot == EntityEquipmentSlot.FEET;
        root.addOrReplaceChild("right_leg", feet
                ? CubeListBuilder.create().texOffs(0, 29).mirror().addBox(-1.0F, 2.9F, -2.0F, 3.0F, 1.0F, 3.0F, g).mirror(false)
                : CubeListBuilder.create().texOffs(18, 17).addBox(-1.0F, -0.2F, -2.0F, 3.0F, 4.0F, 3.0F, g.extend(-0.1F)), PartPose.offset(-1.5F, 20, 0.5F));
        root.addOrReplaceChild("left_leg", feet
                ? CubeListBuilder.create().texOffs(0, 25).addBox(-2.0F, 2.9F, -2.0F, 3.0F, 1.0F, 3.0F, g)
                : CubeListBuilder.create().texOffs(18, 24).addBox(-2.0F, -0.2F, -2.0F, 3.0F, 4.0F, 3.0F, g.extend(-0.1F)), PartPose.offset(1.5F, 20, 0.5F));
        ModelPart r = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        head = r.getChild("head");
        body = r.getChild("body");
        waist = r.getChild("waist");
        arms = new ModelPart[] {r.getChild("right_arm"), r.getChild("left_arm")};
        legs = new ModelPart[] {r.getChild("right_leg"), r.getChild("left_leg")};
    }

    BabyArmorModel like(ModelBiped armor) {
        like = armor;
        return this;
    }

    private static void pose(ModelPart part, ModelRenderer like, float x, float y, float z, float restY, float restZ) {
        part.xRot = like.rotateAngleX;
        part.yRot = like.rotateAngleY;
        part.zRot = like.rotateAngleZ;
        // Half of what a pose (sneaking, riding) moves the grown model's part.
        part.x = x;
        part.y = 24 + (y - 24) * STRETCH + (like.rotationPointY - restY) / 2;
        part.z = z + (like.rotationPointZ - restZ) / 2;
        part.yScale = STRETCH;
    }

    @Override
    public void render(Entity entity, float limbSwing, float limbSwingAmount, float age, float yaw, float pitch, float scale) {
        like.setRotationAngles(limbSwing, limbSwingAmount, age, yaw, pitch, scale, entity);
        switch (slot) {
            case HEAD:
                pose(head, like.bipedHead, 0, 15, 0, 0, 0);
                head.yScale = 1;
                head.render(scale);
                break;
            case CHEST:
                pose(body, like.bipedBody, 0, 18, 0, 0, 0);
                body.render(scale);
                pose(arms[0], like.bipedRightArm, -3.5F, 15.5F, 0, 2, 0);
                pose(arms[1], like.bipedLeftArm, 3.5F, 15.5F, 0, 2, 0);
                arms[0].render(scale);
                arms[1].render(scale);
                break;
            default:
                if (slot == EntityEquipmentSlot.LEGS) {
                    pose(waist, like.bipedBody, 0, 19, 0, 0, 0);
                    waist.render(scale);
                }
                pose(legs[0], like.bipedRightLeg, -1.5F, 20, 0.5F, 12, 0.1F);
                pose(legs[1], like.bipedLeftLeg, 1.5F, 20, 0.5F, 12, 0.1F);
                legs[0].render(scale);
                legs[1].render(scale);
        }
    }
}
