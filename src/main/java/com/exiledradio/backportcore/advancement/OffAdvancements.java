package com.exiledradio.backportcore.advancement;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.settings.Family;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementManager;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.common.crafting.JsonContext;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The backports' advancements about things their settings switched off (patch P210): left out, with one line in the log,
 * where Forge logs an error and a stack trace for each.
 *
 * <p>An advancement is left out only when it names something of a backport that is not in the game <i>and</i> 1.12.2
 * cannot read it. Any other advancement 1.12.2 cannot read is still Forge's error. One whose parent was left out goes
 * too.
 *
 * @since 1.9.0
 */
public final class OffAdvancements {

    /** Keys whose values are no registry names: texts, textures, other advancements, loot tables, names of criteria. */
    private static final Set<String> SKIP = new HashSet<String>(Arrays.asList("parent", "title", "description", "background",
            "requirements", "loot", "function"));

    /** Left out since the last load ended, each as the first missing name. */
    private static final List<String> LEFT_OUT = new ArrayList<String>();

    /** How many the last load left out, with those whose parent was: for the self-tests. */
    private static volatile int lastLoad;

    private OffAdvancements() {
    }

    /** P210, in place of {@code CraftingHelper.processConditions}: whether Forge loads this advancement of a mod. */
    public static boolean load(JsonObject json, String key, JsonContext context) {
        if (!CraftingHelper.processConditions(json, key, context)) {
            return false;
        }
        String missing = Family.get(context.getModId()) == null ? null : missing(json);
        if (missing == null || reads(json)) {
            return true;
        }
        LEFT_OUT.add(missing);
        return false;
    }

    private static boolean reads(JsonObject json) {
        try {
            return AdvancementManager.GSON.fromJson(json, Advancement.Builder.class) != null;
        } catch (JsonParseException | IllegalArgumentException e) {
            return false;
        }
    }

    /** @return the first name of a backport's thing in here that is not in the game, or null */
    @Nullable
    public static String missing(JsonElement json) {
        return missing("", json);
    }

    @Nullable
    private static String missing(String key, JsonElement json) {
        if (json.isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : json.getAsJsonObject().entrySet()) {
                String missing = SKIP.contains(e.getKey()) ? null : missing(e.getKey(), e.getValue());
                if (missing != null) {
                    return missing;
                }
            }
        } else if (json.isJsonArray()) {
            for (JsonElement e : json.getAsJsonArray()) {
                String missing = missing(key, e);
                if (missing != null) {
                    return missing;
                }
            }
        } else if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isString()) {
            String name = json.getAsString();
            int colon = name.indexOf(':');
            if (colon > 0 && Family.get(name.substring(0, colon)) != null
                    && !inGame(key, new ResourceLocation(name.substring(0, colon), name.substring(colon + 1)))) {
                return name;
            }
        }
        return null;
    }

    /**
     * Each key's own registry: a world opened after its blocks were switched off keeps a stand-in block of Forge's under
     * every old name, with no item.
     */
    private static boolean inGame(String key, ResourceLocation id) {
        switch (key) {
            case "item":
                return Item.REGISTRY.getObject(id) != null;
            case "recipe":
                return ForgeRegistries.RECIPES.containsKey(id);
            case "trigger":
                return CriteriaTriggers.get(id) != null;
            default:
                break;
        }
        return ForgeRegistries.ITEMS.containsKey(id) || ForgeRegistries.BLOCKS.containsKey(id) || ForgeRegistries.ENTITIES.containsKey(id)
                || ForgeRegistries.RECIPES.containsKey(id) || CriteriaTriggers.get(id) != null || ForgeRegistries.BIOMES.containsKey(id)
                || ForgeRegistries.POTIONS.containsKey(id) || ForgeRegistries.POTION_TYPES.containsKey(id)
                || ForgeRegistries.ENCHANTMENTS.containsKey(id);
    }

    /** P143, with every advancement of this load in: takes out the backports' whose parent was left out, and logs. */
    static void finish(Map<ResourceLocation, Advancement.Builder> map) {
        int left = LEFT_OUT.size();
        if (left > 0) {
            BackportCore.LOGGER.debug("Advancements left out, by what they miss: {}", LEFT_OUT);
            LEFT_OUT.clear();
            Map<ResourceLocation, ResourceLocation> parents = new HashMap<ResourceLocation, ResourceLocation>();
            for (Map.Entry<ResourceLocation, Advancement.Builder> e : map.entrySet()) {
                if (Family.get(e.getKey().getNamespace()) != null) {
                    // Asks for its parent's id; the list's own load asks again.
                    e.getValue().resolveParent(parent -> {
                        parents.put(e.getKey(), parent);
                        return null;
                    });
                }
            }
            for (ResourceLocation id : PackAdvancements.orphans(map.keySet(), parents)) {
                map.remove(id);
                left++;
            }
            BackportCore.LOGGER.info("{} advancements of switched-off features are left out.", left);
        }
        lastLoad = left;
    }

    public static int lastLoad() {
        return lastLoad;
    }
}
