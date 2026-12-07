package com.exiledradio.backportcore.command;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.potion.PotionEffect;

/**
 * 1.19.4's infinite effects (patch P134, docs/PATCHES.md): an effect whose duration is {@link #INFINITE} never counts
 * down. 26.3 stores -1; 1.12.2 reads a duration of 0 or less as over, so Core stores {@code Integer.MAX_VALUE}, which
 * nothing in 1.12.2 can reach by counting (the old {@code /effect} tops out at 20 000 000 ticks). Saved and loaded as
 * any other duration. Milk and {@code /effect clear} remove it as any other effect.
 */
public final class InfiniteEffects {

    /** The duration of an effect that never ends. */
    public static final int INFINITE = Integer.MAX_VALUE;

    private InfiniteEffects() {
    }

    public static boolean isInfinite(PotionEffect effect) {
        return effect.getDuration() == INFINITE;
    }

    /**
     * P134, first in {@code PotionEffect.onUpdate}: true (the effect stays, its duration as it was) for an infinite
     * effect, after applying it when due. As 26.3, an infinite effect's timing (regeneration, poison and the rest)
     * follows the entity's age, as its duration never changes. False: vanilla's countdown runs.
     */
    public static boolean tick(PotionEffect effect, EntityLivingBase entity) {
        if (effect.getDuration() != INFINITE) {
            return false;
        }
        if (effect.getPotion().isReady(entity.ticksExisted, effect.getAmplifier())) {
            effect.performEffect(entity);
        }
        return true;
    }

    /**
     * P134, in {@code SPacketEntityEffect}'s constructor: an infinite effect goes to the client as itself, not capped
     * at 32767 ticks ("**:**" counting down there), so the client keeps it and can show it as infinite. The packet
     * writes the duration as a VarInt, so any int fits.
     */
    public static int packetDuration(int capped, PotionEffect effect) {
        return effect.getDuration() == INFINITE ? INFINITE : capped;
    }
}
