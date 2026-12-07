package com.exiledradio.backportcore.client.modernpacks.model;

import java.util.Map;
import java.util.WeakHashMap;

import com.exiledradio.backportcore.client.anim.AnimationState;
import com.exiledradio.backportcore.client.anim.KeyframeAnimation;
import com.exiledradio.backportcore.client.model.BabyModel;
import com.exiledradio.backportcore.client.model.CubeListBuilder;
import com.exiledradio.backportcore.client.model.LayerDefinition;
import com.exiledradio.backportcore.client.model.MeshDefinition;
import com.exiledradio.backportcore.client.model.ModelPart;
import com.exiledradio.backportcore.client.model.PartDefinition;
import com.exiledradio.backportcore.client.model.PartPose;

import net.minecraft.entity.passive.EntityBat;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 26.3's {@code BatModel} (1.20.3's bat): its mesh, the keyframed flying and resting animations, and the head turn
 * while resting. 1.12's bat has no animation states, so {@code Bat.setupAnimationStates} runs here, once per entity
 * tick seen.
 */
@SideOnly(Side.CLIENT)
public final class BatModel extends BabyModel<EntityBat> {

    private static final Map<EntityBat, States> STATES = new WeakHashMap<EntityBat, States>();

    private final ModelPart head;
    private final KeyframeAnimation flyingAnimation;
    private final KeyframeAnimation restingAnimation;

    private static final class States {
        final AnimationState fly = new AnimationState();
        final AnimationState rest = new AnimationState();
        int lastTick = Integer.MIN_VALUE;
    }

    public BatModel() {
        super(createBodyLayer());
        head = root.getChild("head");
        flyingAnimation = KeyframeAnimation.bake(BatAnimation.BAT_FLYING, root);
        restingAnimation = KeyframeAnimation.bake(BatAnimation.BAT_RESTING, root);
    }

    static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body",
                CubeListBuilder.create().texOffs(0, 0).addBox(-1.5F, 0.0F, -1.0F, 3.0F, 5.0F, 2.0F), PartPose.offset(0.0F, 17.0F, 0.0F));
        PartDefinition head = root.addOrReplaceChild("head",
                CubeListBuilder.create().texOffs(0, 7).addBox(-2.0F, -3.0F, -1.0F, 4.0F, 3.0F, 2.0F), PartPose.offset(0.0F, 17.0F, 0.0F));
        head.addOrReplaceChild("right_ear",
                CubeListBuilder.create().texOffs(1, 15).addBox(-2.5F, -4.0F, 0.0F, 3.0F, 5.0F, 0.0F), PartPose.offset(-1.5F, -2.0F, 0.0F));
        head.addOrReplaceChild("left_ear",
                CubeListBuilder.create().texOffs(8, 15).addBox(-0.1F, -3.0F, 0.0F, 3.0F, 5.0F, 0.0F), PartPose.offset(1.1F, -3.0F, 0.0F));
        PartDefinition rightWing = body.addOrReplaceChild("right_wing",
                CubeListBuilder.create().texOffs(12, 0).addBox(-2.0F, -2.0F, 0.0F, 2.0F, 7.0F, 0.0F), PartPose.offset(-1.5F, 0.0F, 0.0F));
        rightWing.addOrReplaceChild("right_wing_tip",
                CubeListBuilder.create().texOffs(16, 0).addBox(-6.0F, -2.0F, 0.0F, 6.0F, 8.0F, 0.0F), PartPose.offset(-2.0F, 0.0F, 0.0F));
        PartDefinition leftWing = body.addOrReplaceChild("left_wing",
                CubeListBuilder.create().texOffs(12, 7).addBox(0.0F, -2.0F, 0.0F, 2.0F, 7.0F, 0.0F), PartPose.offset(1.5F, 0.0F, 0.0F));
        leftWing.addOrReplaceChild("left_wing_tip",
                CubeListBuilder.create().texOffs(16, 8).addBox(0.0F, -2.0F, 0.0F, 6.0F, 8.0F, 0.0F), PartPose.offset(2.0F, 0.0F, 0.0F));
        body.addOrReplaceChild("feet",
                CubeListBuilder.create().texOffs(16, 16).addBox(-1.5F, 0.0F, 0.0F, 3.0F, 2.0F, 0.0F), PartPose.offset(0.0F, 5.0F, 0.0F));
        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    protected void setupAnim(EntityBat e, float pos, float speed, float ageInTicks, float yRot, float xRot) {
        States s = tick(e);
        if (e.getIsBatHanging()) {
            head.yRot = yRot * RAD;
        }
        flyingAnimation.apply(s.fly, ageInTicks);
        restingAnimation.apply(s.rest, ageInTicks);
    }

    /** {@code Bat.setupAnimationStates}, from the client's {@code tick}. */
    private static States tick(EntityBat e) {
        States s = STATES.get(e);
        if (s == null) {
            s = new States();
            STATES.put(e, s);
        }
        int now = e.ticksExisted;
        if (s.lastTick != now) {
            s.lastTick = now;
            if (e.getIsBatHanging()) {
                s.fly.stop();
                s.rest.startIfStopped(now);
            } else {
                s.rest.stop();
                s.fly.startIfStopped(now);
            }
        }
        return s;
    }
}
