package com.exiledradio.backportcore.recipe;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.WorldPackSync;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.smithing.SmithingTemplates;
import com.exiledradio.backportcore.smithing.SmithingUpgrades;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.WorldFiles;
import com.exiledradio.backportcore.tweak.RecipeTweaks;
import com.exiledradio.backportcore.tweak.TweakList;
import com.exiledradio.backportcore.tweak.TweakRecipe;

import com.exiledradio.backportcore.util.ResourceIds;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * The data packs' blasting, smoking, campfire, stonecutting and smithing recipes: one layer under the scripts' changes
 * to Core's machine lists ({@link TweakList#packAdd}) and in the smithing tables' lists, put in whole and taken out
 * whole. At startup it is the drop-in packs' recipes; while a world is open, those that are on there with the world's
 * own packs' on top; on a client of a server with Core, the server's ({@link WorldPackSync} part {@code machines}).
 *
 * @since 1.9.0
 */
public final class MachineRecipes {

    private static final Set<String> TYPES = new HashSet<String>(Arrays.asList("blasting", "smoking", "campfire_cooking",
            "stonecutting", "smithing", "smithing_transform"));
    /** What the smithing lists call a pack's recipe. */
    private static final String SOURCE = "datapack";

    /** The layer startup put in. */
    private static List<PackRecipes.Pending> startup = new ArrayList<PackRecipes.Pending>();
    /** The layer that is in now. */
    private static List<PackRecipes.Pending> current = startup;

    private MachineRecipes() {
    }

    static boolean reads(String type) {
        return TYPES.contains(type);
    }

    /** Startup: the drop-in packs' recipes. */
    static synchronized int startup(List<PackRecipes.Pending> recipes) {
        startup = new ArrayList<PackRecipes.Pending>(recipes);
        return put(startup, PackRecipes::skip);
    }

    /** Server, the world's packs were read: the drop-in packs' recipes as this world has them, and its own. */
    static synchronized int world(Collection<PackRecipes.Pending> worldFiles, BiConsumer<ResourceLocation, String> skip) {
        Map<ResourceLocation, PackRecipes.Pending> out = new LinkedHashMap<ResourceLocation, PackRecipes.Pending>();
        for (PackRecipes.Pending p : PackRepository.worldChoosesGlobal() ? of(PackRecipes.read().values()) : startup) {
            out.put(p.id, p);
        }
        int own = 0;
        for (PackRecipes.Pending p : worldFiles) {
            // A world's file of any type takes the id, as in today's game.
            out.remove(p.id);
            if (reads(type(p))) {
                out.put(p.id, p);
                own++;
            }
        }
        List<PackRecipes.Pending> next = new ArrayList<PackRecipes.Pending>(out.values());
        if (!same(next, current)) {
            put(next, skip);
        }
        return own;
    }

    /** The world closed, or the client left its server: startup's recipes again. */
    public static synchronized void restore() {
        if (!same(startup, current)) {
            put(startup, (id, why) -> { });
        }
    }

    private static List<PackRecipes.Pending> of(Collection<PackRecipes.Pending> recipes) {
        List<PackRecipes.Pending> out = new ArrayList<PackRecipes.Pending>();
        for (PackRecipes.Pending p : recipes) {
            if (reads(type(p))) {
                out.add(p);
            }
        }
        return out;
    }

    private static String type(PackRecipes.Pending p) {
        return ModernLoot.name(ModernLoot.string(p.json, "type", ""));
    }

    private static boolean same(List<PackRecipes.Pending> a, List<PackRecipes.Pending> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            PackRecipes.Pending x = a.get(i);
            PackRecipes.Pending y = b.get(i);
            if (!x.id.equals(y.id) || !x.json.equals(y.json) || !Objects.equals(x.format, y.format)) {
                return false;
            }
        }
        return true;
    }

    /** Takes the layer out and puts this one in. @return how many recipes went in */
    private static int put(List<PackRecipes.Pending> recipes, BiConsumer<ResourceLocation, String> skip) {
        for (TweakList<TweakRecipe> list : Arrays.asList(RecipeTweaks.BLAST_FURNACE_RECIPES, RecipeTweaks.SMOKER_RECIPES,
                RecipeTweaks.CAMPFIRE_RECIPES, RecipeTweaks.STONECUTTER_RECIPES)) {
            list.packClear();
        }
        SmithingTemplates.removeTransforms(SOURCE);
        SmithingUpgrades.remove(SOURCE);
        int in = 0;
        for (PackRecipes.Pending p : recipes) {
            try {
                if (PackRecipes.off(p.json)) {
                    continue;
                }
                String type = type(p);
                if (type.startsWith("smithing") ? smithing(type, p) : machine(type, p)) {
                    in++;
                } else {
                    skip.accept(p.id, "names an item this game does not have");
                }
            } catch (RuntimeException e) {
                skip.accept(p.id, "does not read: " + e);
            }
        }
        current = recipes;
        return in;
    }

    /**
     * Blasting, smoking and campfire cooking (one result per input: the pack's replaces the machine's) and
     * stonecutting (many per input: the pack's replaces the same input's cut to the same item).
     */
    private static boolean machine(String type, PackRecipes.Pending p) {
        ItemStack result = PackRecipes.result(p.json.get("result"), p.json, p.format);
        Ingredient input = PackRecipes.ingredient(p.json.get("ingredient"), p.format);
        if (result.isEmpty() || input == null) {
            return false;
        }
        float xp = p.json.has("experience") ? p.json.get("experience").getAsFloat() : 0.0F;
        boolean cutter = "stonecutting".equals(type);
        TweakList<TweakRecipe> list = cutter ? RecipeTweaks.STONECUTTER_RECIPES : "blasting".equals(type) ? RecipeTweaks.BLAST_FURNACE_RECIPES
                : "smoking".equals(type) ? RecipeTweaks.SMOKER_RECIPES : RecipeTweaks.CAMPFIRE_RECIPES;
        list.packRemove(r -> PackRecipes.overlap(r.input, input) && (!cutter || r.output.getItem() == result.getItem()
                && r.output.getMetadata() == result.getMetadata()));
        list.packAdd(new TweakRecipe(input, result, null, xp));
        return true;
    }

    /** 1.16-1.19's {@code smithing} (base + addition) and 1.20's {@code smithing_transform} (template too). */
    private static boolean smithing(String type, PackRecipes.Pending p) {
        ItemStack result = PackRecipes.result(p.json.get("result"), p.json, p.format);
        Ingredient base = PackRecipes.ingredient(p.json.get("base"), p.format);
        Ingredient addition = PackRecipes.ingredient(p.json.get("addition"), p.format);
        Ingredient template = "smithing".equals(type) ? null : PackRecipes.ingredient(p.json.get("template"), p.format);
        if (result.isEmpty() || base == null || addition == null || !"smithing".equals(type) && template == null) {
            return false;
        }
        if (template != null) {
            SmithingTemplates.addTransform(template, base, addition, result, SOURCE);
        } else {
            for (ItemStack b : base.getMatchingStacks()) {
                SmithingUpgrades.add(b.getItem(), addition, result, SOURCE);
            }
        }
        return true;
    }

    // ---- sync

    /** Core's pre-init: the part of {@link WorldPackSync}'s packet. */
    public static void init() {
        WorldPackSync.register("machines", new WorldPackSync.Part() {
            @Override
            public NBTTagCompound write() {
                return MachineRecipes.write();
            }

            @Override
            public void read(NBTTagCompound tag) {
                MachineRecipes.read(tag);
            }

            @Override
            public void clear() {
                if (!WorldFiles.open()) {
                    restore();
                }
            }
        });
    }

    static synchronized NBTTagCompound write() {
        NBTTagList list = new NBTTagList();
        for (PackRecipes.Pending p : current) {
            NBTTagCompound r = new NBTTagCompound();
            r.setString("id", p.id.toString());
            r.setString("json", p.json.toString());
            if (p.format != null) {
                r.setInteger("major", p.format.major);
                r.setInteger("minor", p.format.minor);
            }
            list.appendTag(r);
        }
        NBTTagCompound out = new NBTTagCompound();
        out.setTag("recipes", list);
        return out;
    }

    static synchronized void read(NBTTagCompound tag) {
        List<PackRecipes.Pending> next = new ArrayList<PackRecipes.Pending>();
        NBTTagList list = tag.getTagList("recipes", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound r = list.getCompoundTagAt(i);
            JsonObject json = new JsonParser().parse(r.getString("json")).getAsJsonObject();
            PackFormat format = r.hasKey("major") ? new PackFormat(r.getInteger("major"), r.getInteger("minor")) : null;
            next.add(new PackRecipes.Pending(ResourceIds.of(r.getString("id")), json, format));
        }
        if (!same(next, current)) {
            put(next, (id, why) -> BackportCore.LOGGER.warn("Data pack recipe {} from the server {}.", id, why));
        }
    }

    /** @return the ids in the layer now (for the self-test and the report) */
    public static synchronized List<ResourceLocation> ids() {
        List<ResourceLocation> out = new ArrayList<ResourceLocation>();
        for (PackRecipes.Pending p : current) {
            out.add(p.id);
        }
        return out;
    }

    @Nullable
    static JsonObject json(ResourceLocation id) {
        for (PackRecipes.Pending p : current) {
            if (p.id.equals(id)) {
                return p.json;
            }
        }
        return null;
    }
}
