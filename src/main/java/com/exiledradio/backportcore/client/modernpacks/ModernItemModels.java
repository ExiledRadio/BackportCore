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
import java.util.TreeMap;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.LegacyStates;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemModelMesher;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.ItemModelMesherForge;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.registries.IRegistryDelegate;

/**
 * A modern pack's item models, read as 1.12.2's.
 *
 * <p>1.12.2 draws an item with {@code models/item/<name>.json}, switching models by its {@code overrides} (a bow's
 * {@code pull}, a clock's {@code time}, a compass's {@code angle} ...). Since 1.21.4 {@code items/<id>.json} says which
 * model an item draws, by conditions, ranges and selections. A modern view answers {@code models/item/<name>.json} of
 * vanilla's items when its pack draws the item its own way (its {@code items/} file, or a model that file reaches), with
 * a model whose parent is the definition's plain model and whose overrides are what 1.12.2 can tell apart: using
 * (a bow's {@code pulling}), use time ({@code pull}), time, compass angle, a fishing rod's cast, a broken elytra, damage.
 * Selections (display context, trim, components, {@code custom_model_data}) take their fallback; special models
 * (chests, shields, banners, heads) stay 1.12.2's.
 */
@SideOnly(Side.CLIENT)
final class ModernItemModels {

    private static final String VANILLA = "/assets/" + BackportCore.MOD_ID + "/modernpacks/vanilla/items/";
    private static Map<String, String> index;

    private ModernItemModels() {
    }

    /** @return whether 1.12.2's item model names are known (its item renderer exists) */
    static boolean ready() {
        return index != null || Minecraft.getMinecraft().getRenderItem() != null;
    }

    /** @return today's id ({@code oak_leaves}) of the vanilla item 1.12.2 draws with {@code models/item/<name>.json}, or null */
    @Nullable
    static synchronized String modern(String name) {
        if (index == null) {
            if (!ready()) {
                return null;
            }
            index = index();
        }
        return index.get(name);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> index() {
        Map<String, String> out = new HashMap<>();
        try {
            ItemModelMesher mesher = Minecraft.getMinecraft().getRenderItem().getItemModelMesher();
            Map<IRegistryDelegate<Item>, Int2ObjectMap<ModelResourceLocation>> locations = ReflectionHelper.getPrivateValue(
                    ItemModelMesherForge.class, (ItemModelMesherForge) mesher, "locations");
            for (Map.Entry<IRegistryDelegate<Item>, Int2ObjectMap<ModelResourceLocation>> e : locations.entrySet()) {
                ResourceLocation id = e.getKey().name();
                if (id == null || !"minecraft".equals(id.getNamespace())) {
                    continue;
                }
                for (Int2ObjectMap.Entry<ModelResourceLocation> m : e.getValue().int2ObjectEntrySet()) {
                    ModelResourceLocation mrl = m.getValue();
                    if (!"minecraft".equals(mrl.getNamespace())) {
                        continue;
                    }
                    String modern = LegacyStates.modernItem(id.toString(), m.getIntKey());
                    String name = modern != null ? modern.substring(modern.indexOf(':') + 1) : id.getPath();
                    if (!out.containsKey(mrl.getPath())) {
                        out.put(mrl.getPath(), name);
                    }
                }
            }
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("Modern resource packs: could not index 1.12.2's item models; modern item models are left out.", e);
        }
        return out;
    }

    /** @return vanilla's newest definition of item {@code id}, or null */
    @Nullable
    static JsonObject vanilla(String id) {
        try (InputStream in = ModernItemModels.class.getResourceAsStream(VANILLA + id + ".json")) {
            return in == null ? null : new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** One model of an item and when 1.12.2 draws it. */
    static final class Case {
        final Map<String, Float> when;
        final String model;
        /** A composite's models, drawn together ({@link #COMPOSITE}{@code <item>/<n>} is then the model), else null */
        @Nullable
        final List<String> parts;

        Case(Map<String, Float> when, String model) {
            this(when, model, null);
        }

        Case(Map<String, Float> when, String model, @Nullable List<String> parts) {
            this.when = when;
            this.model = model;
            this.parts = parts;
        }
    }

    /** The model a composite draws: its parts merged into one ({@code ModernPack}). */
    static final String COMPOSITE = "backportcore:composite/";

    /** @return the models of the item's {@code n}th composite, in drawing order, or null */
    @Nullable
    static List<String> compositeParts(JsonObject definition, String item, int n) {
        int at = 0;
        for (Case c : cases(definition, item)) {
            if (c.parts != null && at++ == n) {
                return c.parts;
            }
        }
        return null;
    }

    /** @return the plain models an item definition draws, with 1.12.2's predicates; first the default */
    static List<Case> cases(JsonObject definition, String item) {
        List<Case> out = new ArrayList<>();
        if (definition.has("model")) {
            walk(definition.get("model"), Collections.<String, Float>emptyMap(), item, out, 0);
        }
        return out;
    }

    /** @return the models (as {@link ModernBlockModels#ref}) a definition can draw */
    static List<String> models(JsonObject definition, String item) {
        List<String> out = new ArrayList<>();
        for (Case c : cases(definition, item)) {
            for (String m : c.parts != null ? c.parts : Collections.singletonList(c.model)) {
                out.add(ModernBlockModels.ref(m));
            }
        }
        return out;
    }

    private static void walk(JsonElement e, Map<String, Float> when, String item, List<Case> out, int depth) {
        if (e == null || !e.isJsonObject() || depth > 16) {
            return;
        }
        JsonObject n = e.getAsJsonObject();
        String type = strip(n.has("type") ? n.get("type").getAsString() : "");
        switch (type) {
            case "model":
                out.add(new Case(when, n.get("model").getAsString()));
                return;
            case "composite": {
                // 1.12.2 draws one model: the parts' plain models (each part's default), merged by ModernPack.
                JsonArray models = n.getAsJsonArray("models");
                List<String> parts = new ArrayList<>();
                if (models != null) {
                    for (JsonElement part : models) {
                        List<Case> sub = new ArrayList<>();
                        walk(part, when, item, sub, depth + 1);
                        if (!sub.isEmpty()) {
                            Case first = sub.get(0);
                            if (first.parts != null) {
                                parts.addAll(first.parts);
                            } else {
                                parts.add(first.model);
                            }
                        }
                    }
                }
                if (parts.size() == 1) {
                    out.add(new Case(when, parts.get(0)));
                } else if (!parts.isEmpty()) {
                    int index = 0;
                    for (Case c : out) {
                        index += c.parts != null ? 1 : 0;
                    }
                    out.add(new Case(when, COMPOSITE + item + "/" + index, parts));
                }
                return;
            }
            case "condition": {
                String predicate = condition(strip(n.has("property") ? n.get("property").getAsString() : ""), item);
                walk(n.get("on_false"), when, item, out, depth + 1);
                if (predicate != null) {
                    walk(n.get("on_true"), with(when, predicate, 1.0F), item, out, depth + 1);
                }
                return;
            }
            case "range_dispatch": {
                String property = strip(n.has("property") ? n.get("property").getAsString() : "");
                String predicate = range(property);
                float scale = n.has("scale") ? n.get("scale").getAsFloat() : 1.0F;
                walk(n.get("fallback"), when, item, out, depth + 1);
                JsonArray entries = n.getAsJsonArray("entries");
                if (predicate != null && entries != null && scale != 0) {
                    float per = "use_duration".equals(property) ? 1.0F / 20 : 1.0F;
                    for (JsonElement entry : entries) {
                        JsonObject en = entry.getAsJsonObject();
                        float value = en.get("threshold").getAsFloat() / scale * per;
                        walk(en.get("model"), with(when, predicate, value), item, out, depth + 1);
                    }
                }
                return;
            }
            case "select": {
                if (n.has("fallback")) {
                    walk(n.get("fallback"), when, item, out, depth + 1);
                } else if (n.has("cases") && n.getAsJsonArray("cases").size() > 0) {
                    walk(n.getAsJsonArray("cases").get(0).getAsJsonObject().get("model"), when, item, out, depth + 1);
                }
                return;
            }
            default:
                // special, empty, bundle: 1.12.2's own drawing stays
        }
    }

    private static String strip(String id) {
        return id.startsWith("minecraft:") ? id.substring("minecraft:".length()) : id;
    }

    /** @return 1.12.2's predicate for a condition, or null when 1.12.2 cannot tell it apart (only the false branch) */
    @Nullable
    private static String condition(String property, String item) {
        switch (property) {
            case "using_item":
                return "bow".equals(item) ? "pulling" : "shield".equals(item) ? "blocking" : null;
            case "fishing_rod/cast":
                return "cast";
            case "broken":
                return "broken";
            case "damaged":
                return "damaged";
            default:
                return null;
        }
    }

    @Nullable
    private static String range(String property) {
        switch (property) {
            case "time":
                return "time";
            case "compass":
                return "angle";
            case "use_duration":
                return "pull";
            case "damage":
                return "damage";
            default:
                return null;
        }
    }

    private static Map<String, Float> with(Map<String, Float> when, String key, float value) {
        Map<String, Float> out = new TreeMap<>(when);
        out.put(key, value);
        return out;
    }

    /**
     * @return 1.12.2's item model for a definition: its default model as parent, the rest as overrides (fewer
     *         predicates and lower values first, as 1.12.2 lets the last match win); null when it draws no plain model
     */
    @Nullable
    static JsonObject itemModel(JsonObject definition, String item) {
        List<Case> cases = cases(definition, item);
        if (cases.isEmpty()) {
            return null;
        }
        Case base = cases.get(0);
        for (Case c : cases) {
            if (c.when.isEmpty()) {
                base = c;
                break;
            }
        }
        JsonObject out = new JsonObject();
        out.addProperty("parent", "minecraft:" + ModernBlockModels.PREFIX + ModernBlockModels.ref(base.model));
        List<Case> rest = new ArrayList<>();
        Map<String, Boolean> seen = new LinkedHashMap<>();
        for (Case c : cases) {
            if (!c.when.isEmpty() && seen.put(c.when + c.model, Boolean.TRUE) == null) {
                rest.add(c);
            }
        }
        rest.sort((a, b) -> {
            if (a.when.size() != b.when.size()) {
                return a.when.size() - b.when.size();
            }
            for (String k : a.when.keySet()) {
                Float bv = b.when.get(k);
                if (bv != null && !bv.equals(a.when.get(k))) {
                    return Float.compare(a.when.get(k), bv);
                }
            }
            return 0;
        });
        if (!rest.isEmpty()) {
            JsonArray overrides = new JsonArray();
            for (Case c : rest) {
                JsonObject o = new JsonObject();
                JsonObject p = new JsonObject();
                for (Map.Entry<String, Float> w : c.when.entrySet()) {
                    p.addProperty(w.getKey(), w.getValue());
                }
                o.add("predicate", p);
                o.addProperty("model", "minecraft:" + ModernBlockModels.PREFIX + ModernBlockModels.ref(c.model));
                overrides.add(o);
            }
            out.add("overrides", overrides);
        }
        return out;
    }
}
