package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

import java.util.HashSet;
import java.util.Set;

/** A mushroom as big as a tree: the brown one's cap is a plate, the red one's a dome. */
final class Mushroom extends Feature {
    private final boolean red;
    private final Chooser cap;
    private final Chooser stem;
    private final int radius;
    private final Test soil;
    private final BlockSet open;
    private final BlockSet leaves;

    Mushroom(boolean red, JsonObject o, Features f) {
        this.red = red;
        this.cap = Chooser.read(o.get("cap_provider"), f);
        this.stem = Chooser.read(o.get("stem_provider"), f);
        this.radius = Tree.number(o, "foliage_radius", 2);
        this.soil = o.has("can_place_on") ? Test.read(o.get("can_place_on"), f) : oldSoil(red, f);
        this.open = f.blocks.blocks("replaceable_by_mushrooms");
        this.leaves = f.blocks.blocks("leaves");
    }

    /** Before 26.1 it was no choice of the pack's but for one tag, which is gone. */
    private static Test oldSoil(boolean red, Features f) {
        Set<String> blocks = new HashSet<String>(f.blocks.get(red ? "huge_red_mushroom_can_place_on" : "huge_brown_mushroom_can_place_on"));
        blocks.addAll(f.blocks.get("mushroom_grow_block"));
        blocks.addAll(f.blocks.get("dirt"));
        return Test.blocks(new BlockSet(blocks));
    }

    @Override
    public boolean place(Region r, Rng random, Pos at) {
        if (r.grown(Region.TREE, at)) {
            return false;
        }
        int height = random.nextInt(3) + 4;
        if (random.nextInt(12) == 0) {
            height *= 2;
        }
        if (at.y < r.minY + 1 || at.y + height + 1 > r.maxY() || !this.soil.test(r, at.down()) || !this.fits(r, at, height)) {
            return false;
        }
        if (this.red) {
            this.dome(r, random, at, height);
        } else {
            this.plate(r, random, at, height);
        }
        for (int y = 0; y < height; y++) {
            this.put(r, at.up(y), this.stem.get(r, random, at));
        }
        return true;
    }

    /** The red one only looks at its stem, not at what its cap will meet. */
    private boolean fits(Region r, Pos at, int height) {
        for (int y = 0; y <= height; y++) {
            int n = this.red || y <= 3 ? 0 : this.radius;
            for (int dx = -n; dx <= n; dx++) {
                for (int dz = -n; dz <= n; dz++) {
                    State s = r.get(at.x + dx, at.y + y, at.z + dz);
                    if (!s.air && !this.leaves.has(s)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private void put(Region r, Pos p, State s) {
        State was = r.get(p);
        if (was.air || this.open.has(was)) {
            r.set(p, s);
        }
    }

    private static State sides(State s, boolean north, boolean east, boolean south, boolean west) {
        return s.with("north", String.valueOf(north)).with("east", String.valueOf(east)).with("south", String.valueOf(south))
                .with("west", String.valueOf(west));
    }

    private void plate(Region r, Rng random, Pos at, int height) {
        int n = this.radius;
        for (int dx = -n; dx <= n; dx++) {
            for (int dz = -n; dz <= n; dz++) {
                boolean edgeX = dx == -n || dx == n;
                boolean edgeZ = dz == -n || dz == n;
                if (!edgeX || !edgeZ) {
                    // The blocks beside a missing corner show their skin to it.
                    boolean north = dz == -n || edgeX && dz == 1 - n;
                    boolean south = dz == n || edgeX && dz == n - 1;
                    boolean west = dx == -n || edgeZ && dx == 1 - n;
                    boolean east = dx == n || edgeZ && dx == n - 1;
                    this.put(r, at.add(dx, height, dz), sides(this.cap.get(r, random, at), north, east, south, west));
                }
            }
        }
    }

    private void dome(Region r, Rng random, Pos at, int height) {
        int inner = this.radius - 2;
        for (int y = height - 3; y <= height; y++) {
            int n = y < height ? this.radius : this.radius - 1;
            for (int dx = -n; dx <= n; dx++) {
                for (int dz = -n; dz <= n; dz++) {
                    boolean edgeX = dx == -n || dx == n;
                    boolean edgeZ = dz == -n || dz == n;
                    if (y >= height || edgeX != edgeZ) {
                        State s = this.cap.get(r, random, at).with("up", String.valueOf(y >= height - 1));
                        this.put(r, at.add(dx, y, dz), sides(s, dz < -inner, dx > inner, dz > inner, dx < -inner));
                    }
                }
            }
        }
    }
}
