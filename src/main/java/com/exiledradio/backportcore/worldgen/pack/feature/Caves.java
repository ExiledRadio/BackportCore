package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.BlockTable;
import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/** What grows and gathers on floors, walls and ceilings, caves' most of all. The smallest ones are here. */
final class Caves {
    private static final State VINE = State.of("minecraft:vine");
    private static final State MAGMA = State.of("minecraft:magma_block");

    private Caves() {
    }

    static Feature read(String type, JsonObject o, Features f) {
        if (type.equals("vines")) {
            return vines();
        }
        if (type.equals("underwater_magma")) {
            return magma(o);
        }
        Feature out = Patches.read(type, o, f);
        out = out == null ? Speleothems.read(type, o, f) : out;
        out = out == null ? Growths.read(type, o, f) : out;
        out = out == null ? Sculk.read(type, o) : out;
        return out == null ? Columns.read(type, o, f) : out;
    }

    static boolean airOrWater(State s) {
        return s.air || s.water;
    }

    /** Blocks by name or tag. 1.17 wrote a tag without its {@code #}, and some lists as whole states. */
    static BlockSet blocks(JsonElement json, Features f) {
        if (json.isJsonPrimitive()) {
            String name = json.getAsString();
            if (!name.startsWith("#") && !BlockTable.knows(ResourceIds.full(name)) && !f.blocks.get(name).isEmpty()) {
                return f.blocks.blocks(name);
            }
        } else if (json.isJsonArray()) {
            List<String> names = new ArrayList<String>();
            for (JsonElement e : json.getAsJsonArray()) {
                if (e.isJsonObject()) {
                    names.add(State.read(e).block);
                } else {
                    names.addAll(f.blocks.list(e));
                }
            }
            return new BlockSet(names);
        }
        return new BlockSet(f.blocks.list(json));
    }

    private static Feature vines() {
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                if (!r.empty(at)) {
                    return false;
                }
                for (int dir = Dir.UP; dir < 6; dir++) {
                    if (Survival.holds(r, at.x, at.y, at.z, dir)) {
                        r.set(at, VINE.with(Dir.name(dir), "true"));
                        return true;
                    }
                }
                return false;
            }
        };
    }

    private static Feature magma(JsonObject o) {
        final int search = o.get("floor_search_range").getAsInt();
        final int reach = o.get("placement_radius_around_floor").getAsInt();
        final float chance = o.get("placement_probability_per_valid_position").getAsFloat();
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                int floor = at.y;
                for (int i = 1; i < search && r.get(at.x, floor, at.z).water; i++) {
                    floor--;
                }
                if (!r.get(at).water || r.get(at.x, floor, at.z).water) {
                    return false;
                }
                boolean any = false;
                for (int dz = -reach; dz <= reach; dz++) {
                    for (int dy = -reach; dy <= reach; dy++) {
                        for (int dx = -reach; dx <= reach; dx++) {
                            if (random.nextFloat() < chance) {
                                Pos p = new Pos(at.x + dx, floor + dy, at.z + dz);
                                if (buried(r, p)) {
                                    r.set(p, MAGMA);
                                    any = true;
                                }
                            }
                        }
                    }
                }
                return any;
            }
        };
    }

    /** Whether nothing but a block's top can be seen. */
    private static boolean buried(Region r, Pos p) {
        if (airOrWater(r.get(p)) || !covers(r.get(p.down()), Dir.UP)) {
            return false;
        }
        for (int dir : Dir.AROUND) {
            if (!covers(r.get(p.to(dir)), Dir.back(dir))) {
                return false;
            }
        }
        return true;
    }

    /** Whether a side of a block hides all of what it touches. */
    static boolean covers(State s, int side) {
        return s.opaque() || s.sturdy(side) && !seenThrough(s.block);
    }

    /** Whether a block with a whole side can still be looked through, or past. */
    private static boolean seenThrough(String block) {
        if (block.endsWith("door") || block.endsWith("glass") || block.endsWith("shulker_box") || block.endsWith("copper_grate")
                || block.endsWith("campfire") || block.endsWith("azalea") || block.endsWith("spawner")) {
            return true;
        }
        switch (block) {
            case "minecraft:ice":
            case "minecraft:frosted_ice":
            case "minecraft:brittle_ice":
            case "minecraft:barrier":
            case "minecraft:beacon":
            case "minecraft:honey_block":
            case "minecraft:slime_block":
            case "minecraft:mangrove_roots":
            case "minecraft:vault":
            case "minecraft:straw_bed":
            case "minecraft:test_instance_block":
            case "minecraft:pale_moss_carpet":
            case "minecraft:ladder":
            case "minecraft:scaffolding":
                return true;
            default:
                return false;
        }
    }
}
