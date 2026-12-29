package com.exiledradio.backportcore.loot;

import net.minecraft.entity.EntityLiving;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import javax.annotation.Nullable;
import java.lang.reflect.Method;

/** A mob's loot table id, which 1.12.2 keeps to itself. */
public final class MobTables {

    @Nullable
    private static Method lootTableMethod;

    private MobTables() {
    }

    /** @return the mob's own ({@code DeathLootTable}) or its kind's table; null for a mob that drops without one */
    @Nullable
    public static ResourceLocation of(EntityLiving e) {
        try {
            ResourceLocation set = ObfuscationReflectionHelper.getPrivateValue(EntityLiving.class, e, "field_184659_bA");
            if (set != null) {
                return set;
            }
        } catch (RuntimeException ignored) {
            // no deathLootTable field by that name: ask the entity
        }
        try {
            if (lootTableMethod == null) {
                for (Method m : EntityLiving.class.getDeclaredMethods()) {
                    if ((m.getName().equals("getLootTable") || m.getName().equals("func_184647_J")) && m.getParameterCount() == 0) {
                        m.setAccessible(true);
                        lootTableMethod = m;
                    }
                }
            }
            return lootTableMethod == null ? null : (ResourceLocation) lootTableMethod.invoke(e);
        } catch (ReflectiveOperationException ex) {
            return null;
        }
    }
}
