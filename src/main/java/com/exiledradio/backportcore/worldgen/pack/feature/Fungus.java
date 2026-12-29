package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

import java.util.HashSet;
import java.util.Set;

/** A huge fungus of the Nether: a stem, at times three blocks wide, and a hat with lights and vines. */
final class Fungus extends Feature {
    /** The plants it grew through before a pack could say which. */
    private static final String PLANTS = "oak_sapling spruce_sapling birch_sapling jungle_sapling acacia_sapling cherry_sapling dark_oak_sapling "
            + "mangrove_propagule "
            + "dandelion torchflower poppy blue_orchid allium azure_bluet red_tulip orange_tulip white_tulip pink_tulip oxeye_daisy cornflower wither_rose "
            + "lily_of_the_valley brown_mushroom red_mushroom wheat sugar_cane attached_pumpkin_stem attached_melon_stem pumpkin_stem melon_stem "
            + "lily_pad nether_wart "
            + "cocoa carrots potatoes chorus_plant chorus_flower torchflower_crop pitcher_crop beetroots sweet_berry_bush warped_fungus "
            + "crimson_fungus weeping_vines "
            + "weeping_vines_plant twisting_vines twisting_vines_plant cave_vines cave_vines_plant spore_blossom azalea flowering_azalea moss_carpet "
            + "pink_petals "
            + "big_dripleaf big_dripleaf_stem small_dripleaf";
    private static final State VINES = State.of("minecraft:weeping_vines");
    private static final State VINES_UP = State.of("minecraft:weeping_vines_plant");

    private final State soil;
    private final State stem;
    private final State hat;
    private final State light;
    private final Test replaces;
    private final boolean planted;
    private final boolean vines;

    Fungus(JsonObject o, Features f) {
        this.soil = State.read(o.get("valid_base_block"));
        this.stem = State.read(o.get("stem_state"));
        this.hat = State.read(o.get("hat_state"));
        this.light = State.read(o.get("decor_state"));
        this.replaces = o.has("replaceable_blocks") ? Test.read(o.get("replaceable_blocks"), f) : plants();
        this.planted = o.has("planted") && o.get("planted").getAsBoolean();
        this.vines = this.hat.is("minecraft:nether_wart_block");
    }

    private static Test plants() {
        Set<String> blocks = new HashSet<String>();
        for (String name : PLANTS.split(" ")) {
            blocks.add("minecraft:" + name);
        }
        return Test.blocks(new BlockSet(blocks));
    }

    @Override
    public boolean place(Region r, Rng random, Pos at) {
        if (!r.get(at.down()).is(this.soil.block) || !this.planted && r.grown(Region.FUNGUS, at)) {
            return false;
        }
        int height = random.between(4, 13);
        if (random.nextInt(12) == 0) {
            height *= 2;
        }
        if (!this.planted && at.y + height + 1 >= r.heights.height) {
            return false;
        }
        boolean thick = !this.planted && random.nextFloat() < 0.06F;
        r.set(at, State.AIR);
        this.stem(r, random, at, height, thick ? 1 : 0);
        this.hat(r, random, at, height, thick);
        return true;
    }

    /** A planted one breaks what stands on something, as a player would. */
    private void clear(Region r, Pos p) {
        if (this.planted && !r.empty(p.down()) && !r.empty(p)) {
            r.set(p, State.AIR);
        }
    }

    private void stem(Region r, Rng random, Pos at, int height, int radius) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                boolean corner = dx != 0 && dz != 0;
                for (int y = 0; y < height; y++) {
                    Pos p = at.add(dx, y, dz);
                    if ((r.get(p).replaceable() || this.replaces.test(r, p)) && (!corner || random.nextFloat() < 0.1F)) {
                        this.clear(r, p);
                        r.set(p, this.stem);
                    }
                }
            }
        }
    }

    private void hat(Region r, Rng random, Pos at, int height, boolean thick) {
        int tall = Math.min(random.nextInt(1 + height / 3) + 5, height);
        int from = height - tall;
        for (int y = from; y <= height; y++) {
            int n = y < height - random.nextInt(3) ? 2 : 1;
            if (tall > 8 && y < from + 4) {
                n = 3;
            }
            n += thick ? 1 : 0;
            for (int dx = -n; dx <= n; dx++) {
                for (int dz = -n; dz <= n; dz++) {
                    Pos p = at.add(dx, y, dz);
                    if (!r.get(p).replaceable()) {
                        continue;
                    }
                    this.clear(r, p);
                    boolean edgeX = dx == -n || dx == n;
                    boolean edgeZ = dz == -n || dz == n;
                    boolean inside = !edgeX && !edgeZ && y != height;
                    if (y < from + 3) {
                        if (!inside) {
                            this.brim(r, random, p);
                        }
                    } else if (inside) {
                        this.block(r, random, p, 0.1F, 0.2F, 0.1F);
                    } else if (edgeX && edgeZ) {
                        this.block(r, random, p, 0.01F, 0.7F, 0.083F);
                    } else {
                        this.block(r, random, p, 5.0E-4F, 0.98F, 0.07F);
                    }
                }
            }
        }
    }

    private void block(Region r, Rng random, Pos p, float light, float hat, float vines) {
        if (random.nextFloat() < light) {
            r.set(p, this.light);
        } else if (random.nextFloat() < hat) {
            r.set(p, this.hat);
            // Drawn even when there are no vines to grow.
            if (random.nextFloat() < (this.vines ? vines : 0.0F)) {
                this.vines(r, random, p.down());
            }
        }
    }

    /** The ragged lower edge. */
    private void brim(Region r, Rng random, Pos p) {
        if (r.get(p.down()).is(this.hat.block)) {
            r.set(p, this.hat);
        } else if ((double) random.nextFloat() < 0.15) {
            r.set(p, this.hat);
            if (this.vines && random.nextInt(11) == 0) {
                this.vines(r, random, p.down());
            }
        }
    }

    private void vines(Region r, Rng random, Pos p) {
        if (!r.empty(p)) {
            return;
        }
        int length = random.between(1, 5);
        if (random.nextInt(7) == 0) {
            length *= 2;
        }
        for (int i = 0; i <= length; i++) {
            Pos q = p.down(i);
            if (r.empty(q)) {
                if (i == length || !r.empty(q.down())) {
                    r.set(q, VINES.with("age", String.valueOf(random.between(23, 25))));
                    return;
                }
                r.set(q, VINES_UP);
            }
        }
    }
}
