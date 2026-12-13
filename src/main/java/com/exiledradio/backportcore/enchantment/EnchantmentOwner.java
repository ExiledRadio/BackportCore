package com.exiledradio.backportcore.enchantment;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.ItemEnchantedBook;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The mod an enchantment under a {@code minecraft:} id comes from: the one whose package its class is in. JEI's mod
 * search ({@code @tricky}) and mod name line, and any tooltip mod, ask {@code Item.getCreatorModId}; commands, data packs
 * and saved items go on using the {@code minecraft:} id. Patch P190. Since 1.9.0.
 */
public final class EnchantmentOwner {

    private static final Map<Class<?>, String> OWNERS = new ConcurrentHashMap<Class<?>, String>();

    private EnchantmentOwner() {
    }

    /** Called by {@code ForgeHooks.getDefaultCreatorModId}: the mod of a book's one enchantment, else what Forge found. */
    public static String creator(String modId, ItemStack stack) {
        if (!"minecraft".equals(modId) || !(stack.getItem() instanceof ItemEnchantedBook)) {
            return modId;
        }
        NBTTagList stored = ItemEnchantedBook.getEnchantments(stack);
        if (stored.tagCount() != 1) {
            return modId;
        }
        Enchantment enchantment = Enchantment.getEnchantmentByID(stored.getCompoundTagAt(0).getShort("id"));
        return enchantment == null ? modId : of(enchantment);
    }

    /** @return the id of the mod this enchantment's class belongs to; {@code minecraft} for the game's own */
    public static String of(Enchantment enchantment) {
        String known = OWNERS.get(enchantment.getClass());
        if (known == null) {
            known = find(enchantment.getClass().getName());
            OWNERS.put(enchantment.getClass(), known);
        }
        return known;
    }

    private static String find(String className) {
        String best = "minecraft";
        int length = 0;
        if (className.startsWith("net.minecraft.")) {
            return best;
        }
        for (ModContainer mod : Loader.instance().getActiveModList()) {
            Object main = mod.getMod();
            if (main == null) {
                continue;
            }
            String name = main.getClass().getName();
            int dot = name.lastIndexOf('.');
            if (dot > length && className.startsWith(name.substring(0, dot + 1))) {
                best = mod.getModId();
                length = dot;
            }
        }
        return best;
    }
}
