package com.exiledradio.backportcore.tag;

import com.exiledradio.backportcore.enchantment.ModernEnchantments;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.util.ResourceLocation;

/**
 * An enchantment tag (1.21's {@code tags/enchantment/}): {@code minecraft:exclusive_set/armor},
 * {@code minecraft:in_enchanting_table}. An entry is today's id, read as {@link ModernEnchantments#resolve} reads it:
 * 1.12.2's enchantment of that name ({@code minecraft:sweeping_edge} is 1.12.2's {@code sweeping}), a backport's
 * ({@code minecraft:swift_sneak}), or a data pack's own.
 *
 * @since 1.9.0
 */
public final class EnchantmentTag extends Tag<Enchantment> {

    EnchantmentTag(ResourceLocation id) {
        super(TagRegistry.ENCHANTMENT, id);
    }

    @Override
    protected boolean add(TagEntry entry, Contents<Enchantment> out) {
        if (entry.properties != null || entry.meta != TagEntry.ANY) {
            throw new IllegalArgumentException("an enchantment entry takes no @metadata or [properties]: " + entry);
        }
        Enchantment e = ModernEnchantments.resolve(entry.id);
        if (e == null) {
            return false;
        }
        out.addWhole(e);
        return true;
    }
}
