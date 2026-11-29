package com.exiledradio.backportcore.smithing.client;

import com.exiledradio.backportcore.BackportCore;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Which boxes of an armor model of its own take a trim ({@link ProjectedTrim}), from
 * {@code assets/backportcore/armor_trim_models.json} in Backport Core and in any resource pack (all are read; a later
 * pack's entry for a model replaces an earlier one):
 *
 * <pre>
 * { "com.example.client.ModelDragonArmor": { "paint": ["HeadFront"], "skip": ["head#0", "BackSpike1"] } }
 * </pre>
 *
 * A name is the model's field holding the renderer ({@code HeadFront}), or a body part: {@code head}, {@code headwear},
 * {@code body}, {@code rightArm}, {@code leftArm}, {@code rightLeg}, {@code leftLeg}. {@code #n} names one box of it
 * (from 0). Without an entry, or for a box no entry names: the body parts' own boxes take the trim, what hangs from them
 * does not, and a flat plane never does.
 */
@SideOnly(Side.CLIENT)
public final class TrimModelRules {

    static final ResourceLocation FILE = new ResourceLocation("backportcore", "armor_trim_models.json");

    private static Map<String, Rules> byClass;
    private static final Rules NONE = new Rules(new HashSet<String>(), new HashSet<String>());

    private TrimModelRules() {
    }

    static void reset() {
        byClass = null;
    }

    /** The rules for a model class, or its nearest superclass with rules; the defaults when none has any. */
    static Rules forModel(Class<?> model) {
        load();
        for (Class<?> c = model; c != null && c != Object.class; c = c.getSuperclass()) {
            Rules r = byClass.get(c.getName());
            if (r != null) {
                return r;
            }
        }
        return NONE;
    }

    /** For the self-tests: the model classes with rules. */
    public static Set<String> models() {
        load();
        return java.util.Collections.unmodifiableSet(byClass.keySet());
    }

    private static synchronized void load() {
        if (byClass != null) {
            return;
        }
        Map<String, Rules> out = new HashMap<String, Rules>();
        try {
            for (IResource res : Minecraft.getMinecraft().getResourceManager().getAllResources(FILE)) {
                try (InputStreamReader in = new InputStreamReader(res.getInputStream(), StandardCharsets.UTF_8)) {
                    JsonObject root = new JsonParser().parse(in).getAsJsonObject();
                    for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                        if (e.getKey().startsWith("_")) {
                            continue;
                        }
                        JsonObject o = e.getValue().getAsJsonObject();
                        out.put(e.getKey(), new Rules(names(o, "paint"), names(o, "skip")));
                    }
                } catch (Exception e) {
                    BackportCore.LOGGER.warn("Armor trims: cannot read {} from {}", FILE, res.getResourcePackName(), e);
                }
            }
        } catch (java.io.IOException e) {
            // No file anywhere: the defaults.
        }
        byClass = out;
        BackportCore.LOGGER.info("Armor trims: rules for {} armor models of their own.", out.size());
    }

    private static Set<String> names(JsonObject o, String key) {
        Set<String> out = new HashSet<String>();
        if (o.has(key)) {
            JsonArray a = o.getAsJsonArray(key);
            for (JsonElement e : a) {
                out.add(e.getAsString());
            }
        }
        return out;
    }

    /** One model's rules. */
    static final class Rules {
        final Set<String> paint;
        final Set<String> skip;

        Rules(Set<String> paint, Set<String> skip) {
            this.paint = paint;
            this.skip = skip;
        }

        /**
         * @param name the renderer's name, or null when it has none
         * @param box the box's index in it
         * @param top whether the renderer is a body part itself
         * @param flat whether the box is a flat plane
         */
        boolean paints(@Nullable String name, int box, boolean top, boolean flat) {
            if (name != null) {
                String one = name + "#" + box;
                if (this.paint.contains(one)) {
                    return true;
                }
                if (this.skip.contains(one)) {
                    return false;
                }
                if (this.skip.contains(name)) {
                    return false;
                }
                if (this.paint.contains(name)) {
                    return !flat;
                }
            }
            return top && !flat;
        }
    }
}
