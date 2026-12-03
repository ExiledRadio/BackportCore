package com.exiledradio.backportcore.pose;

import net.minecraft.entity.player.EntityPlayer;

import java.util.function.BooleanSupplier;

/**
 * A backport's rules for when a player takes a pose, handed to {@link Poses#register}. The library asks
 * them once a tick for every player it simulates (each server player, and a client's own player) and
 * works the pose out from the answers the way 1.14's {@code PlayerEntity.updatePose} does.
 */
public interface PoseRules {

    /**
     * Switches on 1.14's crawling for a backport, with no pose rules of its own needed: a player with no room to
     * stand or crouch drops into the swimming pose and crawls (see {@link Crawling}). Call once, in pre-init.
     * With several backports, crawling is on while any owner's switch is on.
     *
     * @param owner the backport's modid
     * @param on    its switch; on a client, the connected server's value (the server checks movement against the
     *              crawl box)
     */
    static void enableCrawling(String owner, BooleanSupplier on) {
        Crawling.enable(owner, on);
    }

    /**
     * Switches on 1.13's swimming for a backport, with no pose rules of its own needed: sprinting with the eyes under
     * water swims, in the swimming pose, with 1.13's movement in water and 1.14's sprint rules (see {@link Swimming}).
     * Call once, in pre-init. With several backports, swimming is on while any owner's switch is on; once any backport
     * asks, Core's own {@code movement.swimming} no longer counts.
     *
     * @param owner the backport's modid
     * @param on    its switch; on a client, the connected server's value (the server checks movement against the
     *              swimming box)
     */
    static void enableSwimming(String owner, BooleanSupplier on) {
        Swimming.enable(owner, on);
    }

    /** @return false while the rules are switched off; the player then stands as in vanilla 1.12.2 */
    boolean enabled();

    /**
     * Called first, once a tick, for each simulated player: where a backport updates its own state (1.13's
     * swimming flag, for one). Runs at the end of the player's tick, after vanilla's movement.
     */
    default void tick(EntityPlayer player) {
    }

    /** @return true if the player is swimming (1.13's sprint-swimming); the swimming pose wins over others */
    default boolean isSwimming(EntityPlayer player) {
        return false;
    }

    /** @return true if the player is in a spin attack (1.13's Riptide), drawn and sized as 1.14 does */
    default boolean isSpinAttacking(EntityPlayer player) {
        return false;
    }

    /**
     * @return true if a player who has no room to stand or sneak drops into the swimming pose and crawls,
     * as 1.14 does. Rules that answer yes here slow their own crawlers; new backports call
     * {@link #enableCrawling} instead, and the library slows them.
     */
    default boolean crawls() {
        return false;
    }

    /**
     * @return true for 1.14's shorter crouch: a sneaking player is 1.5 blocks tall with eyes at 1.27 (1.12.2:
     * 1.65 and 1.54), fits through a 1.5-block gap, and is held crouched (drawn crouching, moving at
     * sneaking speed) where there is no room to stand
     */
    default boolean shortCrouch() {
        return false;
    }

    /**
     * @return true if these rules may pose this player (1.6.1). Rules switched on by a server-wide setting that a
     * client must know about answer false on the server for players whose client lacks it, so the server never
     * sizes a player differently from their own client.
     */
    default boolean appliesTo(EntityPlayer player) {
        return true;
    }
}
