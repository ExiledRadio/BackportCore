package com.exiledradio.backportcore.client.modernpacks;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.LegacyStates;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.block.statemap.BlockStateMapper;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A modern pack's block states and block models, read as 1.12.2's.
 *
 * <p>1.12.2 asks for {@code blockstates/<file>.json}: the file its state mapper names for a set of its block states
 * ({@code white_wool}, {@code oak_leaves} ...). Each of those states is today's state through the Flattening table
 * ({@link LegacyStates}), with the 1.12.2 values of properties both share (a door's hinge, a fence's sides). A modern
 * view answers the file when its pack draws one of those blocks its own way: it ships the block's block state, or a
 * model that block state reaches. The answer is a 1.12.2 block state built from the pack's block state (vanilla's
 * newest, {@code tools/textures/pack_models.py}, when the pack has only models): every 1.12.2 state gets the variants,
 * or the multipart cases, today's state picks; as 1.12.2 variants when each state picks one, else as multipart cases
 * on the 1.12.2 properties.
 *
 * <p>Models are kept apart from 1.12.2's own (whose names mean other things: 1.12.2's {@code block/grass} is a grass
 * block): today's {@code minecraft:block/oak_leaves1} is 1.12.2's {@code minecraft:block/modernpack/minecraft/block/oak_leaves1}.
 * The view that has it serves it, the bottom one vanilla's when no pack below has it, translated
 * ({@link #model}): parents follow the same naming, textures are the pack's own by today's name or else 1.12.2's
 * name for them, rotations 1.12.2 cannot draw are snapped to the nearest it can.
 */
@SideOnly(Side.CLIENT)
final class ModernBlockModels {

    /** 1.12.2's model path of today's model {@code ns:path}: {@code block/modernpack/<ns>/<path>}. */
    static final String PREFIX = "block/modernpack/";
    private static final String VANILLA = "/assets/" + BackportCore.MOD_ID + "/modernpacks/vanilla/";

    /** One state 1.12.2's mapper sends to a block state file: its variant name and today's state. */
    static final class State {
        final String variant;
        final Map<String, String> props;
        final String modern;
        final Map<String, String> modernProps;

        State(String variant, Map<String, String> props, String modern, Map<String, String> modernProps) {
            this.variant = variant;
            this.props = props;
            this.modern = modern;
            this.modernProps = modernProps;
        }
    }

    private static Map<String, List<State>> files;
    private static final Map<String, JsonObject> VANILLA_STATES = new HashMap<>();

    private ModernBlockModels() {
    }

    /** @return whether 1.12.2's state mappers are there to read (the block renderer is made after the first resource load) */
    static boolean ready() {
        return files != null || Minecraft.getMinecraft().getBlockRendererDispatcher() != null;
    }

    /** @return the 1.12.2 states whose models block state file {@code ns:file} gives, or an empty list */
    static synchronized List<State> states(String ns, String file) {
        if (files == null) {
            if (!ready()) {
                return Collections.emptyList();
            }
            files = index();
        }
        List<State> s = files.get(ns + ":" + file);
        return s == null ? Collections.<State>emptyList() : s;
    }

    private static Map<String, List<State>> index() {
        Map<String, List<State>> out = new HashMap<>();
        try {
            BlockStateMapper mapper = Minecraft.getMinecraft()
                    .getBlockRendererDispatcher().getBlockModelShapes().getBlockStateMapper();
            int found = 0;
            int missing = 0;
            for (Block block : Block.REGISTRY) {
                ResourceLocation id = block.getRegistryName();
                if (id == null || !"minecraft".equals(id.getNamespace())) {
                    continue;
                }
                Map<IBlockState, ModelResourceLocation> variants = mapper.getVariants(block);
                Map<String, Boolean> seen = new HashMap<>();
                for (Map.Entry<IBlockState, ModelResourceLocation> e : variants.entrySet()) {
                    ModelResourceLocation mrl = e.getValue();
                    String file = mrl.getNamespace() + ":" + mrl.getPath();
                    if (seen.put(file + "#" + mrl.getVariant(), Boolean.TRUE) != null) {
                        continue;
                    }
                    Map<String, String> all = new HashMap<>();
                    for (Map.Entry<IProperty<?>, Comparable<?>> p : e.getKey().getProperties().entrySet()) {
                        all.put(p.getKey().getName(), name(p.getKey(), p.getValue()));
                    }
                    LegacyStates.Modern m = LegacyStates.modern(id.toString(), all);
                    if (m == null) {
                        missing++;
                        continue;
                    }
                    found++;
                    Map<String, String> modernProps = new HashMap<>(m.props);
                    for (Map.Entry<String, String> p : modernProps.entrySet()) {
                        String legacy = all.get(p.getKey());
                        if (legacy != null) {
                            p.setValue(sameProperty(p.getValue(), legacy));
                        }
                    }
                    out.computeIfAbsent(file, k -> new ArrayList<>()).add(
                            new State(mrl.getVariant(), variantProps(mrl.getVariant()), m.name, modernProps));
                }
            }
            BackportCore.LOGGER.debug("Modern resource packs: {} 1.12.2 block model variants by today's states ({} not in the Flattening table).",
                    found, missing);
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("Modern resource packs: could not index 1.12.2's block states; modern block models are left out.", e);
        }
        return out;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String name(IProperty p, Comparable v) {
        return p.getName(v);
    }

    /** A value 1.12.2 and 1.13 name alike, in today's terms: 1.16's walls went from true/false to low/none. */
    private static String sameProperty(String modern, String legacy) {
        if (("none".equals(modern) || "low".equals(modern) || "tall".equals(modern)) && ("true".equals(legacy) || "false".equals(legacy))) {
            return "true".equals(legacy) ? "low" : "none";
        }
        return legacy;
    }

    private static Map<String, String> variantProps(String variant) {
        Map<String, String> out = new LinkedHashMap<>();
        if (variant.isEmpty() || "normal".equals(variant) || "inventory".equals(variant)) {
            return out;
        }
        for (String pair : variant.split(",")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                out.put(pair.substring(0, eq), pair.substring(eq + 1));
            }
        }
        return out;
    }

    /** @return vanilla's newest block state of today's block {@code name} ({@code minecraft:oak_leaves}), or null */
    @Nullable
    static synchronized JsonObject vanillaState(String name) {
        if (!name.startsWith("minecraft:")) {
            return null;
        }
        if (!VANILLA_STATES.containsKey(name)) {
            VANILLA_STATES.put(name, read(VANILLA + "blockstates/" + name.substring("minecraft:".length()) + ".json"));
        }
        return VANILLA_STATES.get(name);
    }

    /** @return vanilla's newest model {@code minecraft/<path>} as JSON, or null */
    @Nullable
    static JsonObject vanillaModel(String model) {
        if (!model.startsWith("minecraft/")) {
            return null;
        }
        return read(VANILLA + "models/" + model.substring("minecraft/".length()) + ".json");
    }

    @Nullable
    private static JsonObject read(String path) {
        try (InputStream in = ModernBlockModels.class.getResourceAsStream(path)) {
            return in == null ? null : new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.warn("Modern resource packs: could not read {}", path, e);
            return null;
        }
    }

    // ---- block states ----

    /** {@code minecraft:block/x}, {@code block/x} -> {@code minecraft/block/x} */
    static String ref(String model) {
        int colon = model.indexOf(':');
        return colon < 0 ? "minecraft/" + model : model.substring(0, colon) + "/" + model.substring(colon + 1);
    }

    /** @return the models (as {@link #ref}) a modern block state can pick */
    static List<String> models(JsonObject state) {
        List<String> out = new ArrayList<>();
        if (state.has("variants")) {
            for (Map.Entry<String, JsonElement> e : state.getAsJsonObject("variants").entrySet()) {
                addModels(e.getValue(), out);
            }
        }
        if (state.has("multipart")) {
            for (JsonElement part : state.getAsJsonArray("multipart")) {
                addModels(part.getAsJsonObject().get("apply"), out);
            }
        }
        return out;
    }

    private static void addModels(JsonElement apply, List<String> out) {
        if (apply.isJsonArray()) {
            for (JsonElement v : apply.getAsJsonArray()) {
                addModels(v, out);
            }
        } else if (apply.isJsonObject() && apply.getAsJsonObject().has("model")) {
            out.add(ref(apply.getAsJsonObject().get("model").getAsString()));
        }
    }

    /**
     * Builds 1.12.2's block state for {@code states}.
     *
     * @param modernState today's block state for a block (the pack's or vanilla's), by today's block name
     * @return the block state, or null when it would have to leave some state undrawn (1.12.2's own then stands)
     */
    @Nullable
    static JsonObject blockState(List<State> states, Function<String, JsonObject> modernState) {
        List<List<JsonElement>> picked = new ArrayList<>(states.size());
        boolean single = true;
        for (State s : states) {
            JsonObject ms = modernState.apply(s.modern);
            List<JsonElement> groups = ms == null ? Collections.<JsonElement>emptyList() : pick(ms, s);
            picked.add(groups);
            single &= groups.size() <= 1;
        }
        JsonObject out = new JsonObject();
        if (single) {
            // Variants merge over 1.12.2's own: a state today's block state cannot draw keeps 1.12.2's model.
            JsonObject variants = new JsonObject();
            for (int i = 0; i < states.size(); i++) {
                if (!picked.get(i).isEmpty()) {
                    variants.add(states.get(i).variant, picked.get(i).get(0));
                }
            }
            if (variants.size() == 0) {
                return null;
            }
            out.add("variants", variants);
            return out;
        }
        // Cases: each apply, on the 1.12.2 states that pick it.
        Map<String, JsonElement> applies = new LinkedHashMap<>();
        Map<String, JsonArray> when = new LinkedHashMap<>();
        Map<String, Boolean> always = new HashMap<>();
        for (int i = 0; i < states.size(); i++) {
            State s = states.get(i);
            if (picked.get(i).isEmpty()) {
                return null; // cases replace 1.12.2's block state whole
            }
            for (JsonElement g : picked.get(i)) {
                String key = g.toString();
                applies.put(key, g);
                if (s.props.isEmpty()) {
                    always.put(key, Boolean.TRUE);
                    continue;
                }
                JsonObject cond = new JsonObject();
                for (Map.Entry<String, String> p : s.props.entrySet()) {
                    cond.addProperty(p.getKey(), p.getValue());
                }
                when.computeIfAbsent(key, k -> new JsonArray()).add(cond);
            }
        }
        JsonArray multipart = new JsonArray();
        for (Map.Entry<String, JsonElement> a : applies.entrySet()) {
            JsonObject part = new JsonObject();
            part.add("apply", a.getValue());
            JsonArray w = when.get(a.getKey());
            if (!always.containsKey(a.getKey()) && w != null) {
                JsonObject or = new JsonObject();
                or.add("OR", w);
                part.add("when", or);
            }
            multipart.add(part);
        }
        out.add("multipart", multipart);
        return out;
    }

    /** @return the variant lists (1.12.2's form) today's block state draws state {@code s} with */
    private static List<JsonElement> pick(JsonObject ms, State s) {
        List<JsonElement> out = new ArrayList<>();
        if (ms.has("variants")) {
            JsonElement best = null;
            int bestScore = -1;
            for (Map.Entry<String, JsonElement> e : ms.getAsJsonObject("variants").entrySet()) {
                int score = matchKey(e.getKey(), s);
                if (score > bestScore) {
                    bestScore = score;
                    best = e.getValue();
                }
            }
            if (best != null) {
                out.add(variants(best));
            }
        }
        if (ms.has("multipart")) {
            for (JsonElement part : ms.getAsJsonArray("multipart")) {
                JsonObject p = part.getAsJsonObject();
                if (!p.has("when") || matches(p.get("when"), s)) {
                    out.add(variants(p.get("apply")));
                }
            }
        }
        return out;
    }

    /** @return -1 when a variant key ({@code facing=north,half=top}) does not fit, else how well its unknowns do */
    private static int matchKey(String key, State s) {
        if (key.isEmpty() || "normal".equals(key)) {
            return 0;
        }
        int score = 0;
        for (String pair : key.split(",")) {
            int eq = pair.indexOf('=');
            if (eq < 0) {
                continue;
            }
            String k = pair.substring(0, eq);
            String v = pair.substring(eq + 1);
            String have = value(s, k);
            if (have == null) {
                score += defaultish(v) ? 1 : 0;
            } else if (!have.equals(v)) {
                return -1;
            }
        }
        return score;
    }

    private static boolean matches(JsonElement when, State s) {
        JsonObject w = when.getAsJsonObject();
        if (w.has("OR")) {
            for (JsonElement c : w.getAsJsonArray("OR")) {
                if (matches(c, s)) {
                    return true;
                }
            }
            return false;
        }
        if (w.has("AND")) {
            for (JsonElement c : w.getAsJsonArray("AND")) {
                if (!matches(c, s)) {
                    return false;
                }
            }
            return true;
        }
        for (Map.Entry<String, JsonElement> e : w.entrySet()) {
            String have = value(s, e.getKey());
            String want = e.getValue().getAsString();
            boolean negate = want.startsWith("!");
            if (negate) {
                want = want.substring(1);
            }
            boolean any = false;
            for (String alt : want.split("\\|")) {
                any |= have == null ? defaultish(alt) : have.equals(alt);
            }
            if (any == negate) {
                return false;
            }
        }
        return true;
    }

    /** @return today's state's value of {@code key}: the table's, else the block's default, else null */
    @Nullable
    private static String value(State s, String key) {
        String v = s.modernProps.get(key);
        return v != null ? v : LegacyStates.defaults(s.modern).get(key);
    }

    /** A value a property newer than the table most likely has on a 1.12.2 block (not waterlogged, no side, ...). */
    private static boolean defaultish(String v) {
        return "false".equals(v) || "none".equals(v) || "0".equals(v);
    }

    /** Today's variant (or list) as 1.12.2's: the model under {@link #PREFIX}; x, y, uvlock and weight kept. */
    private static JsonElement variants(JsonElement apply) {
        if (apply.isJsonArray()) {
            JsonArray out = new JsonArray();
            for (JsonElement v : apply.getAsJsonArray()) {
                out.add(variant(v.getAsJsonObject()));
            }
            return out;
        }
        return variant(apply.getAsJsonObject());
    }

    private static JsonObject variant(JsonObject v) {
        JsonObject out = new JsonObject();
        out.addProperty("model", "minecraft:modernpack/" + ref(v.get("model").getAsString()));
        for (String k : new String[] {"x", "y", "uvlock", "weight"}) {
            if (v.has(k)) {
                out.add(k, v.get(k));
            }
        }
        return out;
    }

    // ---- models ----

    /** How a model's textures are named for 1.12.2: today's name {@code ns:path} in, the name to read out. */
    interface Textures {
        String name(String ns, String path);
    }

    /** Today's model as 1.12.2 reads it: parents and textures renamed, rotations 1.12.2 cannot draw snapped. */
    static JsonObject model(JsonObject in, Textures textures) {
        JsonObject out = new JsonObject();
        for (Map.Entry<String, JsonElement> e : in.entrySet()) {
            String k = e.getKey();
            JsonElement v = e.getValue();
            if ("parent".equals(k)) {
                String p = v.getAsString();
                out.addProperty("parent", p.startsWith("builtin/") || p.startsWith("minecraft:builtin/") ? p
                        : "minecraft:" + PREFIX + ref(p));
            } else if ("textures".equals(k) && v.isJsonObject()) {
                JsonObject t = new JsonObject();
                for (Map.Entry<String, JsonElement> te : v.getAsJsonObject().entrySet()) {
                    JsonElement tv = te.getValue();
                    String name = tv.isJsonObject() && tv.getAsJsonObject().has("sprite") ? tv.getAsJsonObject().get("sprite").getAsString()
                            : tv.isJsonPrimitive() ? tv.getAsString() : null;
                    if (name == null) {
                        continue;
                    }
                    if (name.startsWith("#")) {
                        t.addProperty(te.getKey(), name);
                    } else {
                        int colon = name.indexOf(':');
                        String ns = colon < 0 ? "minecraft" : name.substring(0, colon);
                        t.addProperty(te.getKey(), textures.name(ns, colon < 0 ? name : name.substring(colon + 1)));
                    }
                }
                out.add("textures", t);
            } else if ("overrides".equals(k) && v.isJsonArray()) {
                // A pre-1.21.4 item model's overrides: their models under the same naming.
                JsonArray os = new JsonArray();
                for (JsonElement o : v.getAsJsonArray()) {
                    JsonObject oo = o.getAsJsonObject();
                    JsonObject copy = new JsonObject();
                    for (Map.Entry<String, JsonElement> oe : oo.entrySet()) {
                        copy.add(oe.getKey(), "model".equals(oe.getKey())
                                ? new JsonPrimitive("minecraft:" + PREFIX + ref(oe.getValue().getAsString())) : oe.getValue());
                    }
                    os.add(copy);
                }
                out.add("overrides", os);
            } else if ("elements".equals(k) && v.isJsonArray()) {
                JsonArray els = new JsonArray();
                for (JsonElement el : v.getAsJsonArray()) {
                    els.add(element(el.getAsJsonObject()));
                }
                out.add("elements", els);
            } else {
                out.add(k, v);
            }
        }
        return out;
    }

    private static final float[] ANGLES = {-45.0F, -22.5F, 0.0F, 22.5F, 45.0F};

    private static JsonObject element(JsonObject el) {
        JsonObject out = new JsonObject();
        for (Map.Entry<String, JsonElement> e : el.entrySet()) {
            if (!"rotation".equals(e.getKey()) || !e.getValue().isJsonObject()) {
                out.add(e.getKey(), e.getValue());
                continue;
            }
            JsonObject r = e.getValue().getAsJsonObject();
            String axis = r.has("axis") ? r.get("axis").getAsString() : null;
            float angle = r.has("angle") ? r.get("angle").getAsFloat() : 0.0F;
            if (axis == null) {
                // A rotation by axis name (x, y, z): the first that turns.
                for (String a : new String[] {"x", "y", "z"}) {
                    if (r.has(a) && r.get(a).getAsFloat() != 0.0F) {
                        axis = a;
                        angle = r.get(a).getAsFloat();
                        break;
                    }
                }
            }
            if (axis == null) {
                continue;
            }
            float snapped = 0.0F;
            for (float a : ANGLES) {
                if (Math.abs(a - angle) < Math.abs(snapped - angle)) {
                    snapped = a;
                }
            }
            JsonObject rot = new JsonObject();
            rot.add("origin", r.has("origin") ? r.get("origin") : origin());
            rot.addProperty("axis", axis);
            rot.addProperty("angle", snapped);
            if (r.has("rescale")) {
                rot.add("rescale", r.get("rescale"));
            }
            out.add("rotation", rot);
        }
        return out;
    }

    private static JsonArray origin() {
        JsonArray o = new JsonArray();
        o.add(new JsonPrimitive(8));
        o.add(new JsonPrimitive(8));
        o.add(new JsonPrimitive(8));
        return o;
    }
}
