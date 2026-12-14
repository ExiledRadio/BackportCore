package com.exiledradio.backportcore.item;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;

/** Whose crumbs fly just now on the client: 1.12.2's particle is told an item and its damage, a pack's model goes by the stack. */
public final class Crumbs {

    private static ItemStack stack = ItemStack.EMPTY;

    private Crumbs() {
    }

    /** Head of {@code EntityLivingBase.updateItemUse} and {@code renderBrokenItemStack} (P195). */
    public static void fly(EntityLivingBase entity, ItemStack of) {
        if (entity.world.isRemote) {
            stack = of;
        }
    }

    /** Their end. */
    public static void done(EntityLivingBase entity) {
        if (entity.world.isRemote) {
            stack = ItemStack.EMPTY;
        }
    }

    public static ItemStack stack() {
        return stack;
    }
}
