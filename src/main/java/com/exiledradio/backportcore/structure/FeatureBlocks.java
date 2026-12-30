package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.util.ResourceIds;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.block.properties.IProperty;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Today's block state providers: which block a feature sets at a place. */
final class FeatureBlocks {

    private FeatureBlocks() {
    }

    /** Today's {@code BlockStateProvider}; null where it has no block for the place. */
    interface Provider {
        @Nullable
        Named get(World world, Random random, BlockPos pos);
    }

    /** A block by today's name and properties. */
    static final class Named {
        final String name;
        final Map<String, String> props;

        Named(String name, Map<String, String> props) {
            this.name = name;
            this.props = props;
        }

        Named with(String key, String value) {
            Map<String, String> p = new LinkedHashMap<String, String>(this.props);
            p.put(key, value);
            return new Named(this.name, p);
        }

        ModernPalette.Resolved resolve() {
            return ModernPalette.resolveUpToDate(this.name, this.props);
        }
    }

    static Provider provider(JsonElement json) {
        if (json.isJsonPrimitive() || !json.getAsJsonObject().has("type")) {
            Named block = named(json);
            return (world, random, pos) -> block;
        }
        JsonObject o = json.getAsJsonObject();
        String type = ResourceIds.full(o.get("type").getAsString());
        // 26.3 shortened every name.
        switch (type.replace("_block_state_provider", "").replace("_state_provider", "").replace("_block_provider", "")
                .replace("_provider", "")) {
            case "minecraft:simple": {
                Named block = named(o.get("state"));
                return (world, random, pos) -> block;
            }
            case "minecraft:weighted": {
                Weights<Named> all = new Weights<Named>();
                for (JsonElement e : o.getAsJsonArray("entries")) {
                    all.add(named(e.getAsJsonObject().get("data")), weight(e.getAsJsonObject()));
                }
                return (world, random, pos) -> all.pick(random);
            }
            case "minecraft:rotated": {
                Provider of = provider(o.get("state"));
                EnumFacing fixed = o.has("direction") ? DataFeatures.direction(o.get("direction")) : null;
                return (world, random, pos) -> {
                    EnumFacing way = fixed != null ? fixed : EnumFacing.VALUES[random.nextInt(6)];
                    Named block = of.get(world, random, pos);
                    if (block == null) {
                        return null;
                    }
                    if (!block.props.containsKey("facing")) {
                        block = block.with("axis", way.getAxis().getName());
                    }
                    return block.props.containsKey("axis") && !block.props.containsKey("facing") ? block : block.with("facing", way.getName());
                };
            }
            case "minecraft:random_block":
            case "minecraft:random": {
                List<Named> all = new ArrayList<Named>();
                for (JsonElement e : o.get("blocks").isJsonArray() ? o.getAsJsonArray("blocks") : DataFeatures.single(o.get("blocks"))) {
                    if (e.getAsString().startsWith("#")) {
                        throw new DataFeatures.Unsupported("a random block of a tag is not read");
                    }
                    all.add(named(e));
                }
                return (world, random, pos) -> all.get(random.nextInt(all.size()));
            }
            case "minecraft:randomized_int": {
                Provider of = provider(o.get("source"));
                String property = o.get("property").getAsString();
                DataFeatures.Ints values = DataFeatures.ints(o.get("values"));
                return (world, random, pos) -> {
                    Named block = of.get(world, random, pos);
                    return block == null ? null : block.with(property, String.valueOf(values.sample(random)));
                };
            }
            case "minecraft:rule_based": {
                List<FeatureTests.Test> tests = new ArrayList<FeatureTests.Test>();
                List<Provider> then = new ArrayList<Provider>();
                for (JsonElement e : o.getAsJsonArray("rules")) {
                    tests.add(FeatureTests.test(e.getAsJsonObject().get("if_true")));
                    then.add(provider(e.getAsJsonObject().get("then")));
                }
                Provider fallback = o.has("fallback") ? provider(o.get("fallback")) : null;
                return (world, random, pos) -> {
                    for (int i = 0; i < tests.size(); i++) {
                        if (tests.get(i).test(world, pos)) {
                            Named block = then.get(i).get(world, random, pos);
                            if (block != null) {
                                return block;
                            }
                        }
                    }
                    return fallback == null ? null : fallback.get(world, random, pos);
                };
            }
            case "minecraft:copy_properties": {
                Provider of = provider(o.get("source"));
                return (world, random, pos) -> {
                    Named block = of.get(world, random, pos);
                    if (block != null) {
                        for (Map.Entry<IProperty<?>, Comparable<?>> e : world.getBlockState(pos).getProperties().entrySet()) {
                            block = block.with(e.getKey().getName(), String.valueOf(e.getValue()));
                        }
                    }
                    return block;
                };
            }
            default:
                throw new DataFeatures.Unsupported("block provider " + type + " is not read");
        }
    }

    static Named named(JsonElement json) {
        JsonObject state = ModernProcessors.state(json);
        String name = ResourceIds.full(ModernProcessors.stateName(state));
        Map<String, String> props = new LinkedHashMap<String, String>();
        JsonObject p = state.has("Properties") ? state.getAsJsonObject("Properties") : null;
        if (p != null) {
            for (Map.Entry<String, JsonElement> e : p.entrySet()) {
                props.put(e.getKey(), e.getValue().getAsString());
            }
        }
        return new Named(name, props);
    }

    /** Today's {@code WeightedList}: one draw. */
    static final class Weights<T> {
        private final List<T> values = new ArrayList<T>();
        private final List<Integer> weights = new ArrayList<Integer>();
        private int total;

        void add(T value, int weight) {
            this.values.add(value);
            this.weights.add(weight);
            this.total += weight;
        }

        T pick(Random random) {
            int at = random.nextInt(this.total);
            for (int i = 0; i < this.values.size(); i++) {
                at -= this.weights.get(i);
                if (at < 0) {
                    return this.values.get(i);
                }
            }
            throw new IllegalStateException();
        }
    }

    static int weight(JsonObject o) {
        return o.has("weight") ? o.get("weight").getAsInt() : 1;
    }
}
