package com.exiledradio.backportcore.tag;

import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.EntityRegistry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

/**
 * An entity type tag. Entries are 1.12.2's entity ids ({@code minecraft:zombie_pigman}, not today's
 * {@code zombified_piglin}); the shipped vanilla tags are written that way.
 *
 * @since 1.6.0
 */
public final class EntityTypeTag extends Tag<EntityEntry> {

    EntityTypeTag(ResourceLocation id) {
        super(TagRegistry.ENTITY_TYPE, id);
    }

    /** @return true if the entity's type is in the tag (a player, having none, never is) */
    public boolean contains(Entity entity) {
        return entity != null && contains(entity.getClass());
    }

    /** @return true if the entity class's registered type is in the tag */
    public boolean contains(Class<? extends Entity> type) {
        EntityEntry entry = type == null ? null : EntityRegistry.getEntry(type);
        return entry != null && contains(entry);
    }

    @Override
    protected boolean add(TagEntry entry, Contents<EntityEntry> out) {
        ResourceLocation rl = Tags.location(entry.id);
        if (!ForgeRegistries.ENTITIES.containsKey(rl)) {
            return false;
        }
        out.addWhole(ForgeRegistries.ENTITIES.getValue(rl));
        return true;
    }
}
