package com.exiledradio.backportcore.pose;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.entity.player.EntityPlayer;

import java.util.function.BooleanSupplier;

/**
 * 1.14's crawling, as one rule any backport can switch on: a player with no room to stand or crouch drops into the
 * swimming pose (0.6 x 0.6, eyes 0.4) and crawls at sneaking speed until there is room again, as 1.14.4's
 * {@code PlayerEntity.updatePose} does with {@code isPoseClear}. Crawling is the swimming pose out of water, so
 * it needs no swimming: a backport without water rules gets it from here alone.
 *
 * <p>A backport calls {@link PoseRules#enableCrawling} in pre-init with its owner id (its modid) and its switch.
 * <b>With several backports, crawling is on while any one of their switches is on</b>; to turn it off, turn it
 * off in every installed backport that offers it.
 *
 * <p>Each switch must give the server's value on a client while connected (each backport sends its own setting
 * at login): the server checks every move against the box the pose gives, so client and server must agree. Since
 * every switch is the server's, the combination is the server's too.
 */
public final class Crawling {

    /** 1.14's sneaking speed, which a crawler moves at with the sneak key up. */
    public static final float SPEED = 0.3F;

    private static final Map<String, BooleanSupplier> OWNERS = new ConcurrentHashMap<String, BooleanSupplier>();

    /** Registered with the engine the first time a backport asks for crawling. */
    private static final PoseRules RULES = new PoseRules() {
        @Override
        public boolean enabled() {
            return on();
        }

        @Override
        public boolean crawls() {
            return true;
        }

        @Override
        public boolean appliesTo(EntityPlayer player) {
            return !OWNERS.isEmpty() || CoreMoves.allowed(player);
        }
    };

    private Crawling() {
    }

    static synchronized void enable(String owner, BooleanSupplier on) {
        if (owner == null || on == null) {
            throw new IllegalArgumentException("Backport Core: crawling needs an owner and a switch");
        }
        OWNERS.put(owner, on);
    }

    /** From {@link CoreMoves#init}: the rule goes to the engine once, on while someone's switch is on. */
    static synchronized void init() {
        Poses.register(RULES);
    }

    /**
     * @return true while some backport that asked for crawling has its switch on (the server's, on a client), or none
     * asked and Core's own {@code movement.crawling} decides and is on (1.6.1)
     */
    public static boolean on() {
        if (OWNERS.isEmpty()) {
            return CoreMoves.crawl();
        }
        for (BooleanSupplier on : OWNERS.values()) {
            if (on.getAsBoolean()) {
                return true;
            }
        }
        return false;
    }

    /** @return true if crawling may pose this player now (Core's own switch counts only for clients that read it) */
    static boolean appliesTo(EntityPlayer player) {
        return RULES.appliesTo(player);
    }

    /** @return true if this owner asked for crawling and its switch is on now */
    public static boolean on(String owner) {
        BooleanSupplier on = OWNERS.get(owner);
        return on != null && on.getAsBoolean();
    }

    /** @return true if this owner asked for crawling (whatever its switch says) */
    public static boolean asked(String owner) {
        return OWNERS.containsKey(owner);
    }

    /**
     * @return true if a player crawling now is slowed here, by the library: crawling is on through
     * {@link PoseRules#enableCrawling} and no backport still answers {@link PoseRules#crawls()} with rules of its own
     * (one built before this API, which slows its crawlers itself)
     */
    public static boolean slowedHere() {
        if (!on()) {
            return false;
        }
        for (PoseRules rules : Poses.rules()) {
            if (rules != RULES && rules.enabled() && rules.crawls()) {
                return false;
            }
        }
        return true;
    }
}
