package com.exiledradio.backportcore.waterlog.builtin;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.tag.Tags;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.LoaderState;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.Nullable;

/**
 * What data packs and Core's own list say about which blocks hold which liquids, and through which sides a liquid runs:
 * the files in {@code data/<namespace>/backportcore/liquid_blocks/}, described in docs/WATERLOGGING.md. A file holds one
 * rule or a list of them:
 *
 * <pre>
 * {"blocks": ["mod:pipe", "#mod:frames"], "states": {"facing": ["up", "down"]}, "liquids": ["minecraft:lava"],
 *  "allow": true, "open_sides": ["up", "north"]}
 * </pre>
 *
 * <p>The last rule that fits a block and a liquid counts, and a data pack's rules come after Core's list for other mods'
 * blocks. A block that answers for itself ({@code Waterloggable}) and the two block tags of {@link Holders} come before any
 * rule.
 */
public final class LiquidRules {

    /** The folder of a data pack these rules are in, after {@code data/<namespace>/}. */
    public static final String FOLDER = "backportcore/liquid_blocks";
    /** Core's list for other mods' blocks, made by tools/liquidblocks. */
    private static final String OWN_LIST = "/assets/backportcore/compat/liquid_blocks.json";

    private static final Rule[] NONE = new Rule[0];

    private static final Map<Block, Rule[]> BY_BLOCK = new ConcurrentHashMap<Block, Rule[]>();
    private static volatile List<Rule> rules = Collections.emptyList();
    private static volatile int generation = -1;

    private LiquidRules() {
    }

    /** One rule of a file. */
    public static final class Rule {
        final Set<String> ids = new HashSet<String>();
        /** For today's names 1.12.2 does not know: its block, and which of its metadata the name stands for. */
        private final Map<Block, Set<Integer>> today = new HashMap<Block, Set<Integer>>();
        private final List<String> tags = new ArrayList<String>();
        private final List<Class<?>> classes = new ArrayList<Class<?>>();
        /** Property name to the values that fit; empty for every state. */
        private final Map<String, Set<String>> states = new TreeMap<String, Set<String>>();
        /** Fluid ids and tags, or null for every liquid. */
        @Nullable
        private List<String> liquids;
        final boolean allow;
        /** The sides a liquid runs through, or null to go by the block's shape. */
        @Nullable
        final EnumSet<EnumFacing> openSides;

        Rule(JsonObject json) {
            for (String id : strings(json.get("blocks"))) {
                if (id.startsWith("#")) {
                    this.tags.add(id.substring(1));
                } else {
                    addId(new ResourceLocation(id));
                }
            }
            for (String name : strings(json.get("classes"))) {
                try {
                    this.classes.add(Class.forName(name, false, LiquidRules.class.getClassLoader()));
                } catch (ClassNotFoundException | LinkageError e) {
                    // The mod with this class is not installed, or is another version: the rule is not for this game.
                    BackportCore.LOGGER.debug("Liquid rule for the class {}: not there ({})", name, e.toString());
                }
            }
            JsonElement wanted = json.get("states");
            if (wanted != null) {
                for (Map.Entry<String, JsonElement> e : wanted.getAsJsonObject().entrySet()) {
                    this.states.put(e.getKey(), new HashSet<String>(strings(e.getValue())));
                }
            }
            this.liquids = json.has("liquids") ? strings(json.get("liquids")) : null;
            this.allow = !json.has("allow") || json.get("allow").getAsBoolean();
            this.openSides = sides(json.get("open_sides"));
        }

        /** This game's own name of a block, or today's: {@code minecraft:oak_fence} is 1.12.2's {@code minecraft:fence}. */
        private void addId(ResourceLocation id) {
            this.ids.add(id.toString());
            if (!Block.REGISTRY.containsKey(id)) {
                for (IBlockState state : ModernPalette.legacyStates(id.toString())) {
                    Block block = state.getBlock();
                    this.today.computeIfAbsent(block, b -> new HashSet<Integer>()).add(block.getMetaFromState(state));
                }
            }
        }

        @Nullable
        private static EnumSet<EnumFacing> sides(@Nullable JsonElement json) {
            if (json == null || json.isJsonNull()) {
                return null;
            }
            EnumSet<EnumFacing> out = EnumSet.noneOf(EnumFacing.class);
            if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isBoolean()) {
                return json.getAsBoolean() ? EnumSet.allOf(EnumFacing.class) : out;
            }
            for (String name : strings(json)) {
                EnumFacing side = EnumFacing.byName(name);
                if (side == null) {
                    throw new JsonParseException("no side is called \"" + name + "\"");
                }
                out.add(side);
            }
            return out;
        }

        /** @return whether the rule is for this block, or for some of its states ({@link #fits}) */
        boolean names(Block block, String id) {
            return this.today.containsKey(block) || namesAll(block, id);
        }

        private boolean namesAll(Block block, String id) {
            if (this.ids.contains(id)) {
                return true;
            }
            for (String tag : this.tags) {
                if (Tags.block(tag).contains(block)) {
                    return true;
                }
            }
            for (Class<?> type : this.classes) {
                if (type.isInstance(block)) {
                    return true;
                }
            }
            return false;
        }

        boolean fits(IBlockState state) {
            Block block = state.getBlock();
            Set<Integer> metas = this.today.get(block);
            if (metas != null && !metas.contains(block.getMetaFromState(state)) && !namesAll(block, String.valueOf(block.getRegistryName()))) {
                return false;
            }
            if (this.states.isEmpty()) {
                return true;
            }
            int found = 0;
            for (Map.Entry<IProperty<?>, Comparable<?>> e : state.getProperties().entrySet()) {
                Set<String> values = this.states.get(e.getKey().getName());
                if (values != null) {
                    if (!values.contains(valueName(e.getKey(), e.getValue()))) {
                        return false;
                    }
                    found++;
                }
            }
            return found == this.states.size();
        }

        boolean isFor(@Nullable Fluid fluid) {
            if (this.liquids == null) {
                return true;
            }
            for (String id : this.liquids) {
                if (id.startsWith("#") ? Tags.fluid(id).contains(fluid) : fluid == byId(id)) {
                    return fluid != null;
                }
            }
            return false;
        }

        @SuppressWarnings("unchecked")
        private static <T extends Comparable<T>> String valueName(IProperty<T> property, Comparable<?> value) {
            return property.getName((T) value).toLowerCase(Locale.ROOT);
        }
    }

    /** @return the fluid of an id: {@code minecraft:lava}, or {@code anymod:oil} for the fluid Forge calls {@code oil} */
    @Nullable
    static Fluid byId(String id) {
        Fluid fluid = FluidRegistry.getFluid(id.substring(id.indexOf(':') + 1));
        return fluid != null ? fluid : FluidRegistry.getFluid(id);
    }

    static List<String> strings(@Nullable JsonElement json) {
        List<String> out = new ArrayList<String>();
        if (json != null && json.isJsonArray()) {
            for (JsonElement e : json.getAsJsonArray()) {
                out.add(e.getAsString());
            }
        } else if (json != null && !json.isJsonNull()) {
            out.add(json.getAsString());
        }
        return out;
    }

    /** @return the rules that name this block, the one that counts most first */
    private static Rule[] of(Block block) {
        if (generation != Tags.generation()) {
            load();
        }
        Rule[] known = BY_BLOCK.get(block);
        if (known == null) {
            List<Rule> found = new ArrayList<Rule>();
            String id = String.valueOf(block.getRegistryName());
            List<Rule> all = rules;
            for (int i = all.size() - 1; i >= 0; i--) {
                if (all.get(i).names(block, id)) {
                    found.add(all.get(i));
                }
            }
            known = found.isEmpty() ? NONE : found.toArray(NONE);
            BY_BLOCK.put(block, known);
        }
        return known;
    }

    /** @return whether a rule lets any state of this block hold any liquid */
    static boolean anyAllows(Block block) {
        for (Rule rule : of(block)) {
            if (rule.allow) {
                return true;
            }
        }
        return false;
    }

    /** @return the rule for this block and liquid, or null when none names it */
    @Nullable
    static Rule find(IBlockState state, IBlockState liquid) {
        Rule[] all = of(state.getBlock());
        if (all.length == 0) {
            return null;
        }
        Fluid fluid = LiquidStates.fluid(liquid);
        for (Rule rule : all) {
            if (rule.fits(state) && rule.isFor(fluid)) {
                return rule;
            }
        }
        return null;
    }

    /** @return whether a liquid runs through this side of the block, or null when no rule says */
    @Nullable
    static Boolean isOpen(IBlockState state, EnumFacing side) {
        for (Rule rule : of(state.getBlock())) {
            if (rule.openSides != null && rule.fits(state)) {
                return rule.openSides.contains(side);
            }
        }
        return null;
    }

    /** @return how many rules are in use */
    public static int count() {
        if (generation != Tags.generation()) {
            load();
        }
        return rules.size();
    }

    /** Reads every rule again on the next question, after the setting for Core's list changed. */
    static void forget() {
        generation = -1;
    }

    private static synchronized void load() {
        int now = Tags.generation();
        if (generation == now || !Loader.instance().hasReachedState(LoaderState.POSTINITIALIZATION)) {
            // Before every mod has its blocks, a rule could be taken for one that names nothing.
            return;
        }
        List<Rule> found = new ArrayList<Rule>();
        if (CoreConfig.waterlogging.otherModsBlocks) {
            try (InputStream in = LiquidRules.class.getResourceAsStream(OWN_LIST)) {
                if (in != null) {
                    add(found, new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)), OWN_LIST, true);
                }
            } catch (IOException e) {
                BackportCore.LOGGER.warn("Core's list of blocks that hold liquids could not be read; other mods' blocks go without it.", e);
            }
        }
        for (Map.Entry<ResourceLocation, String> file : DataPacks.list(FOLDER, ".json").entrySet()) {
            add(found, DataPacks.json(file.getValue()), file.getKey().toString(), false);
        }
        rules = found;
        BY_BLOCK.clear();
        generation = now;
    }

    private static void add(List<Rule> found, @Nullable JsonElement json, String file, boolean byMod) {
        if (json == null) {
            return;
        }
        try {
            if (byMod) {
                // Core's own list is by mod id, so the rules for mods that are not there cost nothing.
                for (Map.Entry<String, JsonElement> mod : json.getAsJsonObject().entrySet()) {
                    if (Loader.isModLoaded(mod.getKey())) {
                        add(found, mod.getValue(), file + " " + mod.getKey(), false);
                    }
                }
                return;
            }
            found.addAll(parse(json));
        } catch (RuntimeException e) {
            BackportCore.LOGGER.warn("Liquid rules in {} are left out: {}. docs/WATERLOGGING.md shows what a rule looks like.", file, e.toString());
        }
    }

    /** @return the rules of one file: a rule, or a list of them */
    static Collection<Rule> parse(JsonElement json) {
        List<Rule> out = new ArrayList<Rule>();
        if (json.isJsonArray()) {
            JsonArray list = json.getAsJsonArray();
            for (JsonElement rule : list) {
                out.add(new Rule(rule.getAsJsonObject()));
            }
        } else {
            out.add(new Rule(json.getAsJsonObject()));
        }
        return out;
    }
}
