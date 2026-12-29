package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.block.BlockSet;
import com.exiledradio.backportcore.worldgen.pack.block.BlockTable;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Changes the blocks of a {@link Template} on their way into the world: a {@code structure_processor} of a pack. */
abstract class Processor {

    /** @return the block as it goes on, or null to leave the place alone */
    Template.Block block(Region r, Placing how, Pos reference, Pos inTemplate, Template.Block b) {
        return b;
    }

    /** Whether it has to see the whole template, what lies outside the part to fill too. */
    boolean whole() {
        return false;
    }

    /** Goes over every block once all of them are through the others. @param from the template's own, one for each */
    void finish(Region r, Placing how, Pos at, Pos reference, List<Template.Block> from, List<Template.Block> blocks) {
    }

    /** A name of a processor list, a list, or one with a name of its own for it; nothing for null. */
    static List<Processor> list(JsonElement json, Features f) {
        if (json == null) {
            return Collections.emptyList();
        }
        if (json.isJsonPrimitive()) {
            String id = ResourceIds.full(json.getAsString());
            JsonElement file = f.data.json("processor_list", id);
            if (file == null) {
                throw new IllegalArgumentException("no processor_list called " + id);
            }
            return list(file, f);
        }
        List<Processor> out = new ArrayList<Processor>();
        for (JsonElement e : json.isJsonArray() ? json.getAsJsonArray() : json.getAsJsonObject().getAsJsonArray("processors")) {
            out.add(read(e.getAsJsonObject(), f));
        }
        return out;
    }

    static Processor read(JsonObject o, Features f) {
        String type = ResourceIds.full(o.get("processor_type").getAsString());
        type = type.startsWith("minecraft:") ? type.substring(10) : type;
        switch (type) {
            case "nop":
                return new Processor() {
                };
            case "rule":
                return new Rules(o.getAsJsonArray("rules"), f);
            case "capped":
                return new Capped(read(o.getAsJsonObject("delegate"), f), Numbers.whole(o.get("limit")));
            case "block_age":
                return new Aging(o.get("mossiness").getAsFloat());
            case "blackstone_replace":
            case "blackstone_age":
                return new Blackstone();
            case "block_rot":
                return rot(o.has("rottable_blocks") ? new BlockSet(f.blocks.list(o.get("rottable_blocks"))) : null, o.get("integrity").getAsFloat());
            case "block_ignore":
                return ignore(o.getAsJsonArray("blocks"));
            case "protected_blocks":
                return spare(new BlockSet(f.blocks.list(o.get("value"))));
            case "gravity":
                return gravity(Heightmap.of(o.has("heightmap") ? o.get("heightmap").getAsString() : "WORLD_SURFACE_WG"), o.has("offset")
                        ? o.get("offset").getAsInt() : 0);
            case "jigsaw_replacement":
                return jigsaw();
            case "lava_submerged_block":
                return lava();
            default:
                throw new IllegalArgumentException("no such processor: " + type);
        }
    }

    private static Processor rot(final BlockSet only, final float stays) {
        return new Processor() {
            @Override
            Template.Block block(Region r, Placing how, Pos reference, Pos inTemplate, Template.Block b) {
                if (only != null && !only.has(b.state)) {
                    return b;
                }
                return how.random(b.pos).nextFloat() <= stays ? b : null;
            }
        };
    }

    private static Processor ignore(JsonArray list) {
        List<String> blocks = new ArrayList<String>();
        for (JsonElement e : list) {
            blocks.add(State.read(e).block);
        }
        final BlockSet set = new BlockSet(blocks);
        return new Processor() {
            @Override
            Template.Block block(Region r, Placing how, Pos reference, Pos inTemplate, Template.Block b) {
                return set.has(b.state) ? null : b;
            }
        };
    }

    /** Leaves some blocks of the world alone. */
    private static Processor spare(final BlockSet set) {
        return new Processor() {
            @Override
            Template.Block block(Region r, Placing how, Pos reference, Pos inTemplate, Template.Block b) {
                return set.has(r.get(b.pos)) ? null : b;
            }
        };
    }

    /** Lets every column down onto the ground. */
    private static Processor gravity(final int heightmap, final int offset) {
        return new Processor() {
            @Override
            Template.Block block(Region r, Placing how, Pos reference, Pos inTemplate, Template.Block b) {
                int y = r.top(heightmap, b.pos.x, b.pos.z) + offset + inTemplate.y;
                return new Template.Block(b.pos.at(y), b.state, b.tag);
            }
        };
    }

    /** Jigsaws become what they say they end up as. */
    private static Processor jigsaw() {
        return new Processor() {
            @Override
            Template.Block block(Region r, Placing how, Pos reference, Pos inTemplate, Template.Block b) {
                if (!b.state.is("minecraft:jigsaw") || b.tag == null) {
                    return b;
                }
                State to = parsed(b.tag.has("final_state") ? b.tag.get("final_state").getAsString() : "minecraft:air");
                return to == null || to.is("minecraft:structure_void") ? null : new Template.Block(b.pos, to, null);
            }
        };
    }

    /** A block as commands write it, {@code oak_log[axis=x]{...}}, or null when there is none like it. */
    static State parsed(String text) {
        int tag = text.indexOf('{');
        String s = tag < 0 ? text : text.substring(0, tag);
        int open = s.indexOf('[');
        String id = ResourceIds.full(open < 0 ? s : s.substring(0, open));
        if (!BlockTable.knows(id)) {
            return null;
        }
        Map<String, String> props = new HashMap<String, String>();
        if (open >= 0) {
            if (!s.endsWith("]")) {
                return null;
            }
            for (String part : s.substring(open + 1, s.length() - 1).split(",")) {
                int is = part.indexOf('=');
                String name = is < 0 ? "" : part.substring(0, is).trim();
                String value = part.substring(is + 1).trim();
                List<String> values = BlockTable.values(id, name);
                if (is < 0 ? !part.trim().isEmpty() : values == null || !values.contains(value) || props.put(name, value) != null) {
                    return null;
                }
            }
        }
        return State.of(id, props);
    }

    /** Lava stays where the template's block would not fill the place. */
    private static Processor lava() {
        return new Processor() {
            @Override
            Template.Block block(Region r, Placing how, Pos reference, Pos inTemplate, Template.Block b) {
                return r.get(b.pos).lava && !Neighbors.fills(b.state) ? b.with(State.LAVA) : b;
            }
        };
    }

    /** Runs another processor over a few blocks, picked at random. */
    private static final class Capped extends Processor {
        private final Processor inner;
        private final Numbers.Whole limit;

        Capped(Processor inner, Numbers.Whole limit) {
            this.inner = inner;
            this.limit = limit;
        }

        @Override
        boolean whole() {
            return true;
        }

        @Override
        void finish(Region r, Placing how, Pos at, Pos reference, List<Template.Block> from, List<Template.Block> blocks) {
            int n = blocks.size();
            if (n == 0) {
                return;
            }
            Rng random = new Rng.Legacy(r.seed).positional().at(at.x, at.y, at.z);
            int max = Math.min(this.limit.pick(random), n);
            if (max < 1) {
                return;
            }
            List<Integer> order = new ArrayList<Integer>(n);
            for (int i = 0; i < n; i++) {
                order.add(i);
            }
            for (int i = n; i > 1; i--) {
                Collections.swap(order, i - 1, random.nextInt(i));
            }
            int done = 0;
            for (int i = 0; i < n && done < max; i++) {
                int k = order.get(i);
                Template.Block was = blocks.get(k);
                Template.Block now = this.inner.block(r, how, reference, from.get(k).pos, was);
                if (now != null && !now.same(was)) {
                    done++;
                    blocks.set(k, now);
                }
            }
        }
    }

    /** The first rule that fits says what a block becomes. */
    private static final class Rules extends Processor {
        private final List<Rule> rules = new ArrayList<Rule>();

        Rules(JsonArray rules, Features f) {
            for (JsonElement e : rules) {
                this.rules.add(new Rule(e.getAsJsonObject(), f));
            }
        }

        @Override
        Template.Block block(Region r, Placing how, Pos reference, Pos inTemplate, Template.Block b) {
            Rng random = new Rng.Legacy(Rng.seedAt(b.pos.x, b.pos.y, b.pos.z));
            for (Rule rule : this.rules) {
                if (rule.fits(r, b, reference, random)) {
                    return new Template.Block(b.pos, rule.to, rule.tag(b.tag, random));
                }
            }
            return b;
        }
    }

    private static final class Rule {
        private final Match input;
        private final Match location;
        private final JsonObject where;
        private final State to;
        private final String change;
        private final JsonObject add;
        private final String loot;
        private final boolean far;
        private final int axis;
        private final float[] chances = new float[2];
        private final int[] distances = new int[2];

        Rule(JsonObject o, Features f) {
            this.input = Match.read(o.get("input_predicate"), f);
            this.location = Match.read(o.get("location_predicate"), f);
            this.to = State.read(o.get("output_state"));
            this.where = o.has("position_predicate") ? o.getAsJsonObject("position_predicate") : new JsonObject();
            String test = this.where.has("predicate_type") ? ResourceIds.full(this.where.get("predicate_type").getAsString()) : "minecraft:always_true";
            this.far = !test.equals("minecraft:always_true");
            String along = this.where.has("axis") ? this.where.get("axis").getAsString() : "y";
            this.axis = test.equals("minecraft:axis_aligned_linear_pos") ? "xyz".indexOf(along) : -1;
            if (this.far) {
                this.chances[0] = this.number("min_chance");
                this.chances[1] = this.number("max_chance");
                this.distances[0] = (int) this.number("min_dist");
                this.distances[1] = (int) this.number("max_dist");
            }
            // Before 1.20 a rule could only give the block data of its own.
            JsonObject change = o.has("block_entity_modifier") ? o.getAsJsonObject("block_entity_modifier") : null;
            this.change = change != null ? Features.type(change) : o.has("output_nbt") ? "set" : "passthrough";
            this.add = change != null && change.has("data") ? change.getAsJsonObject("data") : o.has("output_nbt") ? o.getAsJsonObject("output_nbt") : null;
            this.loot = change != null && change.has("loot_table") ? ResourceIds.full(change.get("loot_table").getAsString()) : null;
        }

        private float number(String name) {
            return this.where.has(name) ? this.where.get(name).getAsFloat() : 0.0F;
        }

        boolean fits(Region r, Template.Block b, Pos reference, Rng random) {
            return this.input.test(b.state, b.pos.y, random) && this.location.test(r.get(b.pos), b.pos.y, random) && this.near(b.pos, reference, random);
        }

        /** The chance goes from one number to another over the distance. */
        private boolean near(Pos p, Pos reference, Rng random) {
            if (!this.far) {
                return true;
            }
            int distance = this.axis == 0 ? Math.abs(p.x - reference.x) : this.axis == 1 ? Math.abs(p.y - reference.y)
                    : this.axis == 2 ? Math.abs(p.z - reference.z) : p.blocks(reference);
            return random.nextFloat() <= ModernMath.clampedMap((float) distance, (float) this.distances[0], (float) this.distances[1], this.chances[0],
                    this.chances[1]);
        }

        JsonObject tag(JsonObject own, Rng random) {
            switch (this.change) {
                case "passthrough":
                    return own;
                case "clear":
                    return new JsonObject();
                case "set":
                    return Template.copy(this.add);
                case "append_static":
                    return own == null ? Template.copy(this.add) : Template.merge(own, this.add);
                case "append_loot": {
                    JsonObject out = own == null ? new JsonObject() : Template.copy(own);
                    out.addProperty("LootTable", this.loot);
                    out.addProperty("LootTableSeed", random.nextLong());
                    return out;
                }
                default:
                    throw new IllegalArgumentException("no such block entity modifier: " + this.change);
            }
        }
    }
}
