package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Features put together from structure templates: wells, springs, fossils. Reads the rest of its group too. */
final class Builds {

    private Builds() {
    }

    static Feature read(String type, JsonObject o, final Features f) {
        if (type.equals("template")) {
            return new Building(o, f);
        }
        if (type.equals("fossil")) {
            return new Fossil(o, f);
        }
        if (type.equals("basalt_pillar") || type.equals("desert_well")) {
            return today(type, f);
        }
        Feature out = Heaps.read(type, o, f);
        out = out == null ? Lake.read(type, o, f) : out;
        out = out == null ? Geode.read(type, o, f) : out;
        return out == null ? Rooms.read(type) : out;
    }

    /** Types without settings that are put together from simpler ones today, as the game's own feature of that name. */
    private static Feature today(final String type, final Features f) {
        JsonElement json = f.data.json("feature", "minecraft:" + type);
        if (json == null || Features.type(json.getAsJsonObject()).equals(type)) {
            throw new IllegalArgumentException("no such feature: " + type);
        }
        return f.feature(json);
    }

    private static Template template(Features f, String id) {
        Template out = f.templates == null ? null : f.templates.template(id);
        return out == null ? Template.NONE : out;
    }

    /** One of some templates, turned one of some ways, with its middle at the place. */
    private static final class Building extends Feature {
        private final Weights<String> templates = new Weights<String>();
        private final Map<String, int[]> turns = new HashMap<String, int[]>();
        private final List<Processor> processors;
        private final Features f;

        Building(JsonObject o, Features f) {
            this.f = f;
            this.processors = Processor.list(o.get("processors"), f);
            int n = 0;
            for (JsonElement e : o.getAsJsonArray("templates")) {
                JsonObject data = e.getAsJsonObject().getAsJsonObject("data");
                // One template can be listed twice with other turns, so each has a key of its own.
                String key = n++ + " " + ResourceIds.full(data.get("id").getAsString());
                this.templates.add(key, e.getAsJsonObject());
                this.turns.put(key, data.has("rotations") ? turns(data.getAsJsonArray("rotations")) : new int[] {0, 1, 2, 3});
            }
        }

        @Override
        public boolean place(Region r, Rng random, Pos at) {
            String key = this.templates.pick(random);
            int[] turns = this.turns.get(key);
            Placing how = new Placing();
            how.turns = turns[random.nextInt(turns.length)];
            how.random = random;
            how.processors = this.processors;
            Template t = template(this.f, key.substring(key.indexOf(' ') + 1));
            Pos p = at.to(Turn.dir(Dir.WEST, how.turns), t.sizeX / 2).to(Turn.dir(Dir.NORTH, how.turns), t.sizeZ / 2);
            return how.place(t, r, p, p, random);
        }
    }

    private static int[] turns(JsonArray list) {
        int[] out = new int[list.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = Turn.of(list.get(i).getAsString());
        }
        return out;
    }

    /** Bones deep in the ground, and over them the same bones with ore for some of them. */
    private static final class Fossil extends Feature {
        private final List<String> bones = new ArrayList<String>();
        private final List<String> ores = new ArrayList<String>();
        private final List<Processor> boneProcessors;
        private final List<Processor> oreProcessors;
        private final int open;
        private final Features f;

        Fossil(JsonObject o, Features f) {
            this.f = f;
            for (JsonElement e : o.getAsJsonArray("fossil_structures")) {
                this.bones.add(ResourceIds.full(e.getAsString()));
            }
            for (JsonElement e : o.getAsJsonArray("overlay_structures")) {
                this.ores.add(ResourceIds.full(e.getAsString()));
            }
            this.boneProcessors = Processor.list(o.get("fossil_processors"), f);
            this.oreProcessors = Processor.list(o.get("overlay_processors"), f);
            this.open = o.get("max_empty_corners_allowed").getAsInt();
        }

        @Override
        public boolean place(Region r, Rng random, Pos at) {
            Placing how = new Placing();
            how.turns = random.nextInt(4);
            how.random = random;
            int i = random.nextInt(this.bones.size());
            Template t = template(this.f, this.bones.get(i));
            how.low = new Pos((at.x & -16) - 16, r.minY, (at.z & -16) - 16);
            how.high = new Pos((at.x | 15) + 16, r.maxY(), (at.z | 15) + 16);
            int sx = (how.turns & 1) == 0 ? t.sizeX : t.sizeZ;
            int sz = (how.turns & 1) == 0 ? t.sizeZ : t.sizeX;
            Pos corner = at.add(-sx / 2, 0, -sz / 2);
            int ground = at.y;
            for (int x = 0; x < sx; x++) {
                for (int z = 0; z < sz; z++) {
                    ground = Math.min(ground, r.top(Heightmap.OCEAN_FLOOR_WG, corner.x + x, corner.z + z));
                }
            }
            int y = Math.max(ground - 15 - random.nextInt(10), r.minY + 10);
            Pos p = Turn.corner(corner.at(y), Turn.NO_MIRROR, how.turns, t.sizeX, t.sizeZ);
            if (empty(r, how.place(new Pos(0, 0, 0), p), how.place(new Pos(t.sizeX - 1, t.sizeY - 1, t.sizeZ - 1), p)) > this.open) {
                return false;
            }
            how.processors = this.boneProcessors;
            how.place(t, r, p, p, random);
            how.processors = this.oreProcessors;
            how.place(template(this.f, this.ores.get(i)), r, p, p, random);
            return true;
        }

        /** How many of a box's corners are in the open. */
        private static int empty(Region r, Pos a, Pos b) {
            int out = 0;
            for (int i = 0; i < 8; i++) {
                State s = r.get((i & 1) == 0 ? a.x : b.x, (i & 2) == 0 ? a.y : b.y, (i & 4) == 0 ? a.z : b.z);
                out += s.air || s.lava || s.water ? 1 : 0;
            }
            return out;
        }
    }
}
