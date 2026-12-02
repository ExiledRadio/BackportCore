package com.exiledradio.backportcore.attribute;

import com.google.common.collect.MapMaker;

import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.passive.AbstractHorse;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.util.math.AxisAlignedBB;

import java.util.Map;

/**
 * What the attribute patches (PA1-PA8, {@code docs/PATCHES.md}) call. Each hook hands back vanilla's own number while
 * the attribute is at its default, so an entity nobody changed moves, falls and burns exactly as on 1.12.2.
 */
public final class AttributeHooks {

    /** Per living entity: the size it asked for last and the scale it has now. Identity keys, weak. */
    private static final Map<Entity, State> STATES = new MapMaker().weakKeys().concurrencyLevel(2).<Entity, State>makeMap();

    /** True once any entity anywhere has had a scale other than 1: until then the eye hooks do nothing at all. */
    private static volatile boolean anyScaled;

    private static final ThreadLocal<EyeFrame> EYES = new ThreadLocal<EyeFrame>() {
        @Override
        protected EyeFrame initialValue() {
            return new EyeFrame();
        }
    };

    static final class State {
        /** The width and height of the entity's last {@code setSize}, before scaling; -1 until it has one. */
        float baseWidth = -1.0F;
        float baseHeight = -1.0F;
        /** The scale the box has now. */
        float applied = 1.0F;
        /** What the step-height hook last added to {@code stepHeight}, and the value it left there. */
        float stepAdded;
        float stepLeft = Float.NaN;
    }

    private static final class EyeFrame {
        int depth;
        Entity entity;
        float savedHeight;
        float scale;
    }

    private AttributeHooks() {
    }

    static State state(Entity entity) {
        State s = STATES.get(entity);
        if (s == null) {
            s = new State();
            STATES.put(entity, s);
        }
        return s;
    }

    static float appliedScale(Entity entity) {
        State s = STATES.get(entity);
        return s == null ? 1.0F : s.applied;
    }

    static boolean anyScaled() {
        return anyScaled;
    }

    // -- PA1: Entity.setSize -------------------------------------------------------------------------------------

    /**
     * PA1, the head of {@code Entity.setSize}: remembers the size the entity asks for and gives back the width at the
     * entity's current scale. The scale itself changes only in {@link #refreshScale}, never here, so vanilla's growing
     * {@code setSize} (which moves the entity by the growth) never runs for a change of scale.
     */
    public static float sizeWidth(Entity entity, float width, float height) {
        if (!(entity instanceof EntityLivingBase)) {
            return width;
        }
        State s = state(entity);
        s.baseWidth = width;
        s.baseHeight = height;
        return s.applied == 1.0F ? width : width * s.applied;
    }

    /** PA1: the height to go with {@link #sizeWidth}. */
    public static float sizeHeight(Entity entity, float height) {
        if (!(entity instanceof EntityLivingBase)) {
            return height;
        }
        State s = STATES.get(entity);
        return s == null || s.applied == 1.0F ? height : height * s.applied;
    }

    /**
     * Brings the box to the entity's scale attribute, centered where the entity stands (today's
     * {@code refreshDimensions}); each tick on both sides, and from {@link CoreAttributes#refreshSize}.
     */
    static void refreshScale(EntityLivingBase entity) {
        IAttributeInstance i = entity.getAttributeMap().getAttributeInstance(CoreAttributes.SCALE);
        float target = i == null ? 1.0F : (float) i.getAttributeValue();
        State s = STATES.get(entity);
        if (s == null) {
            if (target == 1.0F) {
                return;
            }
            s = state(entity);
        }
        if (s.applied == target) {
            return;
        }
        if (s.baseWidth < 0.0F) {
            s.baseWidth = entity.width / s.applied;
            s.baseHeight = entity.height / s.applied;
        }
        s.applied = target;
        if (target != 1.0F) {
            anyScaled = true;
        }
        entity.width = s.baseWidth * target;
        entity.height = s.baseHeight * target;
        double half = entity.width / 2.0D;
        entity.setEntityBoundingBox(new AxisAlignedBB(entity.posX - half, entity.posY, entity.posZ - half,
                entity.posX + half, entity.posY + entity.height, entity.posZ + half));
    }

    // -- PA2: getEyeHeight ---------------------------------------------------------------------------------------

    /**
     * PA2, the head of every {@code getEyeHeight()}: for a scaled entity, the method works with the entity's unscaled
     * height (1.12.2's methods compare it with fixed sizes, 1.65 and 0.6 for players), and {@link #eyeExit} scales
     * the answer once, however many {@code super} calls it makes.
     */
    public static void eyeEnter(Object self) {
        if (!anyScaled) {
            return;
        }
        EyeFrame f = EYES.get();
        if (f.depth++ == 0 && self instanceof EntityLivingBase) {
            State s = STATES.get(self);
            if (s != null && s.applied != 1.0F && s.baseHeight >= 0.0F) {
                Entity e = (Entity) self;
                f.entity = e;
                f.savedHeight = e.height;
                f.scale = s.applied;
                e.height = s.baseHeight;
            }
        }
    }

    /** PA2, each {@code FRETURN} of {@code getEyeHeight()}: the eye height at the entity's scale. */
    public static float eyeExit(float eyes) {
        if (!anyScaled) {
            return eyes;
        }
        EyeFrame f = EYES.get();
        if (f.depth == 0) {
            return eyes;
        }
        if (--f.depth == 0 && f.entity != null) {
            f.entity.height = f.savedHeight;
            f.entity = null;
            return eyes * f.scale;
        }
        return eyes;
    }

    /** Each tick: undoes an eye-height call an exception left open (never seen; it would leave the height unscaled). */
    static void resetEyes() {
        EyeFrame f = EYES.get();
        if (f.entity != null) {
            f.entity.height = f.savedHeight;
            f.entity = null;
        }
        f.depth = 0;
    }

    // -- PA3/PA4/PA5: EntityLivingBase ---------------------------------------------------------------------------

    /** PA3: a gravity constant of {@code travel} (0.08, lava's and water's 0.02, the elytra's), at this entity's gravity. */
    public static double gravity(double vanilla, EntityLivingBase entity) {
        IAttributeInstance i = entity.getAttributeMap().getAttributeInstance(CoreAttributes.GRAVITY);
        if (i == null) {
            return vanilla;
        }
        double g = i.getAttributeValue();
        return g == 0.08D ? vanilla : vanilla * g / 0.08D;
    }

    /** PA4: Depth Strider's level in {@code travel} (as a float, 3 = full) plus three times the water movement efficiency. */
    public static float waterEfficiency(float depthStrider, EntityLivingBase entity) {
        IAttributeInstance i = entity.getAttributeMap().getAttributeInstance(CoreAttributes.WATER_MOVEMENT_EFFICIENCY);
        double a = i == null ? 0.0D : i.getAttributeValue();
        return a == 0.0D ? depthStrider : depthStrider + (float) (a * 3.0D);
    }

    /** PA5: whether {@code decreaseAirSupply} takes today's rule, {@link #decreaseAir} (only with an oxygen bonus). */
    public static boolean ownsAir(EntityLivingBase entity) {
        IAttributeInstance i = entity.getAttributeMap().getAttributeInstance(CoreAttributes.OXYGEN_BONUS);
        return i != null && i.getAttributeValue() != 0.0D;
    }

    /** PA5: today's {@code decreaseAirSupply}: air goes with chance 1 / (1 + bonus); Respiration adds its level. */
    public static int decreaseAir(EntityLivingBase entity, int air) {
        double bonus = EnchantmentHelper.getRespirationModifier(entity)
                + CoreAttributes.value(entity, CoreAttributes.OXYGEN_BONUS);
        return bonus > 0.0D && entity.getRNG().nextDouble() >= 1.0D / (bonus + 1.0D) ? air : air - 1;
    }

    // -- PA6: EnchantmentProtection.getFireTimeForEntity ---------------------------------------------------------

    /** PA6: the ticks a living entity is set on fire for, times its burning time (before Fire Protection). */
    public static int burnTicks(EntityLivingBase entity, int ticks) {
        IAttributeInstance i = entity.getAttributeMap().getAttributeInstance(CoreAttributes.BURNING_TIME);
        double b = i == null ? 1.0D : i.getAttributeValue();
        return b == 1.0D ? ticks : (int) Math.floor(ticks * b);
    }

    // -- PA7: BlockSoulSand ---------------------------------------------------------------------------------------

    /** PA7: soul sand's 0.4 slowdown, eased toward none by movement efficiency (today's {@code getBlockSpeedFactor}). */
    public static double soulSand(double vanilla, Entity entity) {
        if (!(entity instanceof EntityLivingBase)) {
            return vanilla;
        }
        double m = CoreAttributes.value((EntityLivingBase) entity, CoreAttributes.MOVEMENT_EFFICIENCY);
        return m == 0.0D ? vanilla : vanilla + (1.0D - vanilla) * m;
    }

    // -- PA8: NetHandlerPlayServer.processUseEntity -------------------------------------------------------------

    /**
     * PA8: the server's squared reach for using or attacking an entity, 36 (6 blocks: 3 plus today's 3-block lag
     * allowance) or 9 out of sight, grown with the player's entity interaction range.
     */
    public static double entityReachSq(double vanilla, NetHandlerPlayServer handler) {
        EntityPlayerMP player = handler.player;
        if (player == null) {
            return vanilla;
        }
        double reach = CoreAttributes.value(player, CoreAttributes.ENTITY_INTERACTION_RANGE) + 3.0D;
        return reach == 6.0D ? vanilla : vanilla * reach * reach / 36.0D;
    }

    // -- events' helpers -----------------------------------------------------------------------------------------

    /** The base 1.12.2's own code already behaves as: horses fall like today's horses and step a block. */
    static double nativeBase(EntityLivingBase entity, IAttribute attribute) {
        if (entity instanceof AbstractHorse) {
            if (attribute == CoreAttributes.SAFE_FALL_DISTANCE) {
                return 6.0D;
            }
            if (attribute == CoreAttributes.FALL_DAMAGE_MULTIPLIER) {
                return 0.5D;
            }
            if (attribute == CoreAttributes.STEP_HEIGHT) {
                return 1.0D;
            }
        }
        return attribute.getDefaultValue();
    }

    /**
     * Adds the step height's change from its base to the entity's {@code stepHeight}, on top of whatever the entity
     * or another mod sets there itself (a value someone else wrote since is taken as the new starting point).
     */
    static void step(EntityLivingBase entity) {
        IAttributeInstance i = entity.getAttributeMap().getAttributeInstance(CoreAttributes.STEP_HEIGHT);
        if (i == null) {
            return;
        }
        float add = (float) (i.getAttributeValue() - nativeBase(entity, CoreAttributes.STEP_HEIGHT));
        State s = STATES.get(entity);
        if (s == null) {
            if (add == 0.0F) {
                return;
            }
            s = state(entity);
        }
        float own = entity.stepHeight == s.stepLeft ? entity.stepHeight - s.stepAdded : entity.stepHeight;
        if (add == 0.0F && s.stepAdded == 0.0F) {
            return;
        }
        entity.stepHeight = Math.max(0.0F, own + add);
        s.stepAdded = entity.stepHeight - own;
        s.stepLeft = entity.stepHeight;
    }
}
