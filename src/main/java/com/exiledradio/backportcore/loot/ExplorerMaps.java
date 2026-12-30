package com.exiledradio.backportcore.loot;

import com.exiledradio.backportcore.structure.Structures;

import com.google.gson.JsonObject;

import net.minecraft.item.ItemMap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.MapData;
import net.minecraft.world.storage.MapDecoration;

import javax.annotation.Nullable;
import java.util.Locale;

/** {@code exploration_map}: the map a chest or a trade gives, drawn to the nearest structure of its kind. */
final class ExplorerMaps {

    private ExplorerMaps() {
    }

    /**
     * Explorer maps: 1.12.2's own monument and mansion, and every kind a mod finds through Core's
     * {@link com.exiledradio.backportcore.structure.Structures} (buried treasure, ocean ruins, trial chambers...).
     * A destination tag {@code on_<kind>_maps} or {@code on_<kind>_explorer_maps} stands for that kind. With no
     * structure found the item stays as it is, as vanilla leaves it (1.21's tables then filter it out).
     */
    static ItemStack explorationMap(JsonObject fn, ItemStack stack, ModernLoot.Context ctx) {
        String destination = ModernLoot.name(ModernLoot.string(fn, "destination", "on_treasure_maps").replace("#", ""));
        String kind = explorationKind(destination);
        WorldServer world = ctx.world();
        BlockPos origin = ctx.origin();
        if (kind == null || world == null || origin == null) {
            if (kind == null) {
                ModernLoot.report("exploration_map to " + destination);
            }
            return stack;
        }
        boolean skip = !fn.has("skip_existing_chunks") || fn.get("skip_existing_chunks").getAsBoolean();
        BlockPos target = "Monument".equals(kind) || "Mansion".equals(kind)
                ? world.findNearestStructure(kind, origin, skip)
                : Structures.nearest(world, kind, origin, ModernLoot.intOf(fn.get("search_radius"), ctx, 50));
        if (target == null) {
            return stack;
        }
        MapDecoration.Type type;
        try {
            type = MapDecoration.Type.valueOf(ModernLoot.name(ModernLoot.string(fn, "decoration", "mansion")).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            type = MapDecoration.Type.TARGET_X;
        }
        ItemStack map = ItemMap.setupNewMap(world, target.getX(), target.getZ(), (byte) ModernLoot.intOf(fn.get("zoom"), ctx, 2), true, true);
        ItemMap.renderBiomePreviewMap(world, map);
        MapData.addTargetDecoration(map, target, "+", type);
        map.setTranslatableName("filled_map." + kind.toLowerCase(Locale.ROOT));
        map.setCount(stack.getCount());
        return map;
    }

    /** @return the structure kind of a map destination: "Monument" and "Mansion" for 1.12.2's own, null for none */
    @Nullable
    static String explorationKind(String destination) {
        switch (destination) {
            case "on_ocean_explorer_maps":
            case "monument":
            case "ocean_monument":
                return "Monument";
            case "on_woodland_explorer_maps":
            case "mansion":
            case "woodland_mansion":
                return "Mansion";
            case "on_treasure_maps":
                return Structures.BURIED_TREASURE;
            default:
                break;
        }
        String kind = destination;
        if (kind.startsWith("on_")) {
            kind = kind.substring(3);
            kind = kind.endsWith("_explorer_maps") ? kind.substring(0, kind.length() - 14)
                    : kind.endsWith("_maps") ? kind.substring(0, kind.length() - 5) : kind;
        }
        return Structures.has(kind) ? kind : null;
    }
}
