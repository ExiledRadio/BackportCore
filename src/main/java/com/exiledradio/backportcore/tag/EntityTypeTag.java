package com.exiledradio.backportcore.tag;

import com.exiledradio.backportcore.structure.ModernPalette;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.EntityRegistry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.util.HashMap;
import java.util.Map;

/**
 * An entity type tag. Entries are 1.12.2's entity ids ({@code minecraft:zombie_pigman}); today's names
 * ({@code zombified_piglin}, and a backport's mob mapped with {@link ModernPalette#entity(String, ResourceLocation)})
 * are read as those. {@code minecraft:player}, which has no entity type in 1.12.2, puts players in the tag.
 *
 * @since 1.6.0
 */
public final class EntityTypeTag extends Tag<EntityEntry> {

    /** Today's names to 1.12.2's. */
    private static final Map<String, String> RENAMES = new HashMap<String, String>();

    static {
        String[][] renames = {
                {"zombified_piglin", "zombie_pigman"}, {"snow_golem", "snowman"}, {"iron_golem", "villager_golem"},
                {"evoker", "evocation_illager"}, {"vindicator", "vindication_illager"}, {"illusioner", "illusion_illager"},
                {"end_crystal", "ender_crystal"}, {"experience_orb", "xp_orb"}, {"experience_bottle", "xp_bottle"},
                {"eye_of_ender", "eye_of_ender_signal"}, {"firework_rocket", "fireworks_rocket"},
                {"command_block_minecart", "commandblock_minecart"}, {"evoker_fangs", "evocation_fangs"},
                {"splash_potion", "potion"}, {"lingering_potion", "potion"}, {"oak_boat", "boat"}, {"spruce_boat", "boat"},
                {"birch_boat", "boat"}, {"jungle_boat", "boat"}, {"acacia_boat", "boat"}, {"dark_oak_boat", "boat"}};
        for (String[] r : renames) {
            RENAMES.put("minecraft:" + r[0], "minecraft:" + r[1]);
        }
    }

    EntityTypeTag(ResourceLocation id) {
        super(TagRegistry.ENTITY_TYPE, id);
    }

    /** @return true if the entity's type is in the tag (a player when the tag has {@code minecraft:player}) */
    public boolean contains(Entity entity) {
        return entity != null && contains(entity.getClass());
    }

    /** @return true if the entity class's registered type is in the tag */
    public boolean contains(Class<? extends Entity> type) {
        if (type != null && EntityPlayer.class.isAssignableFrom(type)) {
            return containsPlayers();
        }
        EntityEntry entry = type == null ? null : EntityRegistry.getEntry(type);
        return entry != null && contains(entry);
    }

    /** @return true if the tag has {@code minecraft:player}. Since 1.7.1. */
    public boolean containsPlayers() {
        return contents().players;
    }

    @Override
    protected boolean add(TagEntry entry, Contents<EntityEntry> out) {
        if ("minecraft:player".equals(entry.id)) {
            out.players = true;
            return true;
        }
        EntityEntry found = registered(entry.id);
        if (found == null) {
            String mapped = ModernPalette.entity(entry.id);
            found = registered(mapped.equals(entry.id) ? RENAMES.get(entry.id) : mapped);
        }
        if (found == null) {
            String[] boat = com.exiledradio.backportcore.boat.Boats.ofToday(Tags.location(entry.id).toString());
            found = boat == null ? null : registered(boat[0]);
        }
        if (found == null && "minecraft".equals(Tags.location(entry.id).getNamespace())) {
            found = Tags.family(ForgeRegistries.ENTITIES, entry.id);
        }
        if (found == null) {
            return false;
        }
        out.addWhole(found);
        return true;
    }

    /**
     * @return the registered entity a today's id stands for (renamed, mapped by a backport or the family's), or null;
     *         {@code minecraft:player} is null too. Since 1.9.0.
     */
    @javax.annotation.Nullable
    public static EntityEntry legacy(String id) {
        String full = Tags.location(id).toString();
        EntityEntry found = registered(full);
        if (found == null) {
            String mapped = ModernPalette.entity(full);
            found = registered(mapped.equals(full) ? RENAMES.get(full) : mapped);
        }
        if (found == null) {
            String[] boat = com.exiledradio.backportcore.boat.Boats.ofToday(full);
            found = boat == null ? null : registered(boat[0]);
        }
        if (found == null && "minecraft".equals(Tags.location(full).getNamespace())) {
            found = Tags.family(ForgeRegistries.ENTITIES, full);
        }
        return found;
    }

    private static EntityEntry registered(String id) {
        if (id == null) {
            return null;
        }
        ResourceLocation rl = Tags.location(id);
        return ForgeRegistries.ENTITIES.containsKey(rl) ? ForgeRegistries.ENTITIES.getValue(rl) : null;
    }
}
