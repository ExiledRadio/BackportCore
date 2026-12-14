package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/** The dungeon with its spawner, and the chest a new world starts with. */
final class Rooms {
    private static final State CAVE_AIR = State.of("minecraft:cave_air");
    private static final State COBBLESTONE = State.of("minecraft:cobblestone");
    private static final State MOSSY = State.of("minecraft:mossy_cobblestone");
    private static final State CHEST = State.of("minecraft:chest");
    private static final State SPAWNER = State.of("minecraft:spawner");
    private static final State TORCH = State.of("minecraft:torch");
    private static final String[] MOBS = {"minecraft:skeleton", "minecraft:zombie", "minecraft:zombie", "minecraft:spider"};

    private Rooms() {
    }

    static Feature read(String type) {
        if (type.equals("monster_room")) {
            return new Feature() {
                @Override
                public boolean place(Region r, Rng random, Pos at) {
                    return dungeon(r, random, at);
                }
            };
        }
        if (type.equals("bonus_chest")) {
            return new Feature() {
                @Override
                public boolean place(Region r, Rng random, Pos at) {
                    return bonus(r, random, at);
                }
            };
        }
        return null;
    }

    private static JsonObject loot(String table, Rng random) {
        JsonObject tag = new JsonObject();
        tag.addProperty("LootTable", table);
        tag.addProperty("LootTableSeed", random.nextLong());
        return tag;
    }

    private static void put(Region r, Pos p, State s) {
        if (!r.in(r.get(p), "features_cannot_replace")) {
            r.set(p, s);
        }
    }

    /** One way in to five, with floor and roof whole. */
    private static boolean fits(Region r, Pos at, int xr, int zr) {
        int ways = 0;
        for (int x = -xr; x <= xr; x++) {
            for (int y = -1; y <= 4; y++) {
                for (int z = -zr; z <= zr; z++) {
                    Pos p = at.add(x, y, z);
                    if ((y == -1 || y == 4) && !r.get(p).solid()) {
                        return false;
                    }
                    if (y == 0 && (Math.abs(x) == xr || Math.abs(z) == zr) && r.empty(p) && r.empty(p.up())) {
                        ways++;
                    }
                }
            }
        }
        return ways >= 1 && ways <= 5;
    }

    private static boolean dungeon(Region r, Rng random, Pos at) {
        int xr = random.nextInt(2) + 3;
        int zr = random.nextInt(2) + 3;
        if (!fits(r, at, xr, zr)) {
            return false;
        }
        for (int x = -xr; x <= xr; x++) {
            for (int y = 3; y >= -1; y--) {
                for (int z = -zr; z <= zr; z++) {
                    Pos p = at.add(x, y, z);
                    State here = r.get(p);
                    if (Math.abs(x) == xr || y == -1 || Math.abs(z) == zr) {
                        if (p.y >= r.minY && !r.get(p.down()).solid()) {
                            r.set(p, CAVE_AIR);
                        } else if (here.solid() && !here.is(CHEST.block)) {
                            put(r, p, y == -1 && random.nextInt(4) != 0 ? MOSSY : COBBLESTONE);
                        }
                    } else if (!here.is(CHEST.block) && !here.is(SPAWNER.block)) {
                        put(r, p, CAVE_AIR);
                    }
                }
            }
        }
        for (int i = 0; i < 2; i++) {
            for (int tries = 0; tries < 3; tries++) {
                int x = at.x + random.nextInt(xr * 2 - 1) - (xr - 1);
                int z = at.z + random.nextInt(zr * 2 - 1) - (zr - 1);
                if (chest(r, random, new Pos(x, at.y, z))) {
                    break;
                }
            }
        }
        put(r, at, SPAWNER);
        if (r.get(at).is(SPAWNER.block)) {
            JsonObject entity = new JsonObject();
            entity.addProperty("id", MOBS[random.nextInt(MOBS.length)]);
            JsonObject data = new JsonObject();
            data.add("entity", entity);
            JsonObject tag = new JsonObject();
            tag.add("SpawnData", data);
            tag.add("SpawnPotentials", new JsonArray());
            r.data(at, tag);
        }
        return true;
    }

    /** A chest with its back to the only wall beside it. */
    private static boolean chest(Region r, Rng random, Pos p) {
        if (!r.empty(p)) {
            return false;
        }
        int walls = 0;
        for (int dir : Dir.AROUND) {
            walls += r.get(p.to(dir)).solid() ? 1 : 0;
        }
        if (walls != 1) {
            return false;
        }
        put(r, p, turned(r, p));
        if (r.get(p).is(CHEST.block)) {
            r.data(p, loot("minecraft:chests/simple_dungeon", random));
        }
        return true;
    }

    private static State turned(Region r, Pos p) {
        int wall = -1;
        for (int dir : Dir.AROUND) {
            State side = r.get(p.to(dir));
            if (side.is(CHEST.block)) {
                return CHEST;
            }
            if (side.opaque()) {
                if (wall >= 0) {
                    wall = -1;
                    break;
                }
                wall = dir;
            }
        }
        if (wall >= 0) {
            return CHEST.with("facing", Dir.name(Dir.back(wall)));
        }
        int facing = Dir.of(CHEST.get("facing"));
        if (r.get(p.to(facing)).opaque()) {
            facing = Dir.back(facing);
        }
        if (r.get(p.to(facing)).opaque()) {
            facing = Dir.right(facing);
        }
        if (r.get(p.to(facing)).opaque()) {
            facing = Dir.back(facing);
        }
        return CHEST.with("facing", Dir.name(facing));
    }

    private static int[] shuffled(int from, Rng random) {
        int[] out = new int[16];
        for (int i = 0; i < 16; i++) {
            out[i] = from + i;
        }
        for (int i = 16; i > 1; i--) {
            int j = random.nextInt(i);
            int v = out[i - 1];
            out[i - 1] = out[j];
            out[j] = v;
        }
        return out;
    }

    private static boolean bonus(Region r, Rng random, Pos at) {
        int[] xs = shuffled(at.x & -16, random);
        int[] zs = shuffled(at.z & -16, random);
        for (int x : xs) {
            for (int z : zs) {
                Pos p = new Pos(x, r.top(Heightmap.MOTION_BLOCKING_NO_LEAVES, x, z), z);
                if (r.empty(p) || r.get(p).noCollision()) {
                    r.set(p, CHEST);
                    if (r.get(p).is(CHEST.block)) {
                        r.data(p, loot("minecraft:chests/spawn_bonus_chest", random));
                    }
                    for (int dir : Dir.AROUND) {
                        Pos side = p.to(dir);
                        if (Survival.can(r, TORCH, side)) {
                            r.set(side, TORCH);
                        }
                    }
                    return true;
                }
            }
        }
        return false;
    }
}
