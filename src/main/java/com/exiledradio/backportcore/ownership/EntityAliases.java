package com.exiledradio.backportcore.ownership;

import net.minecraft.entity.EntityList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;

/**
 * Old entity names on spawn eggs (patch P101). Vanilla hatches, colors and names a spawn egg only by an id in
 * {@code EntityList.ENTITY_EGGS}, which holds each entity's current name. When a world remaps an entity to a new name
 * (Core's goat since 1.6.0, for {@code cavesandcliffsbackport:goat} and {@code wildupdatebackport:goat}), Forge keeps
 * the old name as an alias, but an egg saved with it would stay a blank egg that hatches nothing.
 */
public final class EntityAliases {

    private EntityAliases() {
    }

    /**
     * From {@code ItemMonsterPlacer.getNamedIdFrom}: an id with an egg, or no entity behind it, is returned as it is;
     * a name the entity registry resolves (through an alias) to an entity with another name becomes that name.
     */
    @Nullable
    public static ResourceLocation eggId(@Nullable ResourceLocation id) {
        if (id == null || EntityList.ENTITY_EGGS.containsKey(id)) {
            return id;
        }
        EntityEntry entry = ForgeRegistries.ENTITIES.getValue(id);
        ResourceLocation now = entry == null ? null : entry.getRegistryName();
        return now == null ? id : now;
    }
}
