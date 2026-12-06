package com.exiledradio.backportcore.presentation.client;

import com.exiledradio.backportcore.command.InfiniteEffects;
import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.client.resources.I18n;
import net.minecraft.potion.PotionEffect;

/**
 * P134 (docs/PATCHES.md), at each return of {@code Potion.getPotionDurationString}: an infinite effect
 * ({@link InfiniteEffects}) reads "∞" ({@code effect.duration.infinite}) from the 1.19.4 look on, and 1.12.2's "**:**"
 * before. Every other effect keeps vanilla's text. The inventory, Core's effect list and other mods' screens all ask
 * this method.
 */
public final class EffectDurations {

    private EffectDurations() {
    }

    public static String text(String vanilla, PotionEffect effect) {
        if (!InfiniteEffects.isInfinite(effect)) {
            return vanilla;
        }
        return Presentation.isAtLeast("1.19.4") ? I18n.format("effect.duration.infinite") : "**:**";
    }
}
