package com.exiledradio.backportcore.client.modernpacks.model;

import com.exiledradio.backportcore.client.anim.AnimationDefinition;
import com.exiledradio.backportcore.client.anim.AnimationState;
import com.exiledradio.backportcore.client.anim.KeyframeAnimation;
import com.exiledradio.backportcore.client.model.BabyModel;
import com.exiledradio.backportcore.client.model.LayerDefinition;
import com.exiledradio.backportcore.client.model.ModelPart;

import net.minecraft.entity.passive.EntityRabbit;

import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;

/**
 * 26.3's {@code RabbitModel}: the keyframed hop and idle head tilt both rabbit models share. 1.12's rabbit has no
 * animation states, so {@code Rabbit.setupAnimationStates} runs here, once per entity tick seen; a rabbit keeps its
 * states when it grows up.
 */
public abstract class RabbitModel extends BabyModel<EntityRabbit> {

    private static final Random RANDOM = new Random();
    private static final Map<EntityRabbit, States> STATES = new WeakHashMap<EntityRabbit, States>();

    private final ModelPart head;
    private final KeyframeAnimation hopAnimation;
    private final KeyframeAnimation idleHeadTiltAnimation;

    /** A rabbit's client animation state ({@code Rabbit}'s fields). */
    public static final class States {
        public final AnimationState hop = new AnimationState();
        public final AnimationState idleHeadTilt = new AnimationState();
        /** {@code Rabbit.idleAnimationTimeout}, which starts at {@code random.nextInt(40) + 180}. */
        public int idleAnimationTimeout = RANDOM.nextInt(40) + 180;
        int lastTick = Integer.MIN_VALUE;
    }

    protected RabbitModel(LayerDefinition layer, AnimationDefinition hop, AnimationDefinition idleHeadTilt) {
        super(layer);
        head = root.getChild("body").getChild("head");
        hopAnimation = KeyframeAnimation.bake(hop, root);
        idleHeadTiltAnimation = KeyframeAnimation.bake(idleHeadTilt, root);
    }

    @Override
    protected void setupAnim(EntityRabbit e, float pos, float speed, float ageInTicks, float yRot, float xRot) {
        States s = tick(e);
        if (!s.idleHeadTilt.isStarted()) {
            head.yRot = yRot * RAD;
            head.xRot = xRot * RAD;
        }
        hopAnimation.apply(s.hop, ageInTicks);
        idleHeadTiltAnimation.apply(s.idleHeadTilt, ageInTicks);
    }

    /** The rabbit's animation states, as last ticked (for the self-test's scenes). */
    public static States states(EntityRabbit e) {
        States s = STATES.get(e);
        if (s == null) {
            s = new States();
            STATES.put(e, s);
        }
        return s;
    }

    /** {@code Rabbit.setupAnimationStates}, from the client's {@code baseTick}. */
    public static States tick(EntityRabbit e) {
        States s = states(e);
        int now = e.ticksExisted;
        if (s.lastTick == now) {
            return s;
        }
        int elapsed = s.lastTick == Integer.MIN_VALUE ? 1 : Math.max(1, now - s.lastTick);
        s.lastTick = now;
        // Rabbit.jumpTicks > 0: 1.12's getJumpCompletion(0) is jumpTicks / jumpDuration.
        boolean jumping = e.getJumpCompletion(0.0F) > 0.0F;
        if (s.idleAnimationTimeout <= 0 && !e.getLeashed() && !e.isAIDisabled()) {
            s.idleAnimationTimeout = RANDOM.nextInt(40) + 180;
            s.idleHeadTilt.start(now);
        } else if (jumping) {
            s.hop.startIfStopped(now);
            s.idleHeadTilt.stop();
        } else {
            s.idleAnimationTimeout -= elapsed;
            s.hop.stop();
        }
        if (e.getLeashed()) {
            // Rabbit.setLeashData stops the tilt.
            s.idleHeadTilt.stop();
        }
        return s;
    }
}
