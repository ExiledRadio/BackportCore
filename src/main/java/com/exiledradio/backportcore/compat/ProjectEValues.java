package com.exiledradio.backportcore.compat;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.smithing.SmithingTemplates;
import com.exiledradio.backportcore.smithing.SmithingUpgrades;
import com.exiledradio.backportcore.structure.ModernItems;
import com.exiledradio.backportcore.util.ModIds;
import com.exiledradio.backportcore.util.ModOwner;
import com.exiledradio.backportcore.util.ResourceIds;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * EMC values for the backports' items in ProjectE, as today's ProjectE has them.
 *
 * <p>ProjectE works out what a crafting or smelting recipe makes. It has to be told what nothing makes (moss, shards,
 * armor trims, corals: {@link #postInit}, from {@code compat/projecte_emc.txt}) and what is made at a block it does not
 * know: the smithing table and Village &amp; Pillage's stonecutter ({@link #tableRecipes}). Without the stonecutter,
 * stairs cut one for one would be worth more than the block they were cut from.
 *
 * <p>Only the backports' items get values. A player's {@code custom_emc.json} still wins, and ProjectE's
 * {@code mapping.cfg} can turn all of it off. By reflection: Core has no ProjectE to compile against. Since 1.9.4.
 */
public final class ProjectEValues {

    private static final String PROJECT_E = "projecte";
    private static final String FILE = "/assets/backportcore/compat/projecte_emc.txt";

    /** ProjectE's value for a name tag, and what one costs that is made of paper (32) and the cheapest nugget (copper, 14). */
    private static final long FOUND_NAME_TAG = 192;
    private static final long MADE_NAME_TAG = 46;

    private static Object conversions;
    private static Method addConversion;

    private ProjectEValues() {
    }

    /** The values and conversions of the file. ProjectE takes values in postInit at the latest. */
    public static void postInit() {
        if (!Loader.isModLoaded(PROJECT_E)) {
            return;
        }
        try {
            Class<?> api = Class.forName("moze_intel.projecte.api.ProjectEAPI");
            Object values = api.getMethod("getEMCProxy").invoke(null);
            Method setValue = Class.forName("moze_intel.projecte.api.proxy.IEMCProxy")
                    .getMethod("registerCustomEMC", ItemStack.class, long.class);
            conversions = api.getMethod("getConversionProxy").invoke(null);
            addConversion = Class.forName("moze_intel.projecte.api.proxy.IConversionProxy")
                    .getMethod("addConversion", int.class, Object.class, Map.class);

            Map<String, List<ItemStack>> ours = ours();
            int set = 0;
            for (String line : lines()) {
                String[] words = line.split(" +");
                if (words[0].equals("value")) {
                    for (int i = 2; i < words.length; i++) {
                        for (ItemStack stack : named(ours, words[i])) {
                            setValue.invoke(values, stack, Long.parseLong(words[1]));
                            set++;
                        }
                    }
                } else if (words[0].equals("make")) {
                    // make <count> <output> = <count> <input> + <count> <input>
                    Map<Object, Integer> inputs = new LinkedHashMap<Object, Integer>();
                    boolean known = true;
                    for (int i = 4; i + 1 < words.length; i += 3) {
                        Object input = input(ours, words[i + 1]);
                        known &= input != null;
                        inputs.put(input, Integer.valueOf(words[i]));
                    }
                    if (known) {
                        for (ItemStack stack : named(ours, words[2])) {
                            addConversion.invoke(conversions, Integer.parseInt(words[1]), stack, inputs);
                            set++;
                        }
                    }
                }
            }
            BackportCore.LOGGER.info("ProjectE found: {} EMC values for the backports' items.", set);
        } catch (ReflectiveOperationException | IOException | RuntimeException | LinkageError e) {
            conversions = null;
            BackportCore.LOGGER.warn("Could not give the backports' items EMC values in ProjectE.", e);
        }
    }

    /**
     * What the smithing table and the stonecutter make, once every mod has added its recipes: when the server is about to
     * start. ProjectE works its values out right after.
     */
    public static void tableRecipes() {
        if (conversions == null) {
            return;
        }
        try {
            int added = 0;
            for (SmithingUpgrades.Upgrade upgrade : SmithingUpgrades.list()) {
                added += convert(upgrade.result(), new ItemStack(upgrade.base), first(upgrade.additions()), ItemStack.EMPTY);
            }
            for (SmithingTemplates.Recipe recipe : SmithingTemplates.list()) {
                if (!recipe.trim) {
                    added += convert(recipe.example, first(recipe.bases), first(recipe.additions), first(recipe.templates));
                }
            }
            for (ItemStack[] cut : cuts()) {
                added += convert(cut[1], cut[0], ItemStack.EMPTY, ItemStack.EMPTY);
            }
            BackportCore.LOGGER.info("ProjectE: {} smithing and stonecutter recipes counted.", added);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            BackportCore.LOGGER.warn("Could not give ProjectE the smithing and stonecutter recipes.", e);
        }
        conversions = null; // it keeps them for the next world
    }

    private static int convert(ItemStack result, ItemStack base, ItemStack addition, ItemStack template)
            throws ReflectiveOperationException {
        if (result.isEmpty() || base.isEmpty()) {
            return 0;
        }
        Map<Object, Integer> inputs = new LinkedHashMap<Object, Integer>();
        for (ItemStack input : new ItemStack[] {base, addition, template}) {
            if (!input.isEmpty()) {
                inputs.put(one(input), 1);
            }
        }
        addConversion.invoke(conversions, result.getCount(), one(result), inputs);
        return 1;
    }

    /** Item and damage, as ProjectE tells items apart. */
    private static ItemStack one(ItemStack stack) {
        return new ItemStack(stack.getItem(), 1, stack.getItemDamage());
    }

    private static ItemStack first(List<ItemStack> stacks) {
        return stacks.isEmpty() ? ItemStack.EMPTY : stacks.get(0);
    }

    /**
     * Where a backport has today's name tag recipe, a name tag is worth what it is made of: ProjectE's value for one from
     * a chest would be free EMC. Its own list is read after other mods' values, so this comes once the values are worked
     * out: when the server has started. A value the player gave it stays.
     */
    @SuppressWarnings("unchecked")
    public static void serverStarted() {
        if (!Loader.isModLoaded(PROJECT_E) || !makesNameTags()) {
            return;
        }
        try {
            Map<Object, Long> values = (Map<Object, Long>) Class.forName("moze_intel.projecte.emc.EMCMapper").getField("emc").get(null);
            Object nameTag = Class.forName("moze_intel.projecte.emc.SimpleStack").getConstructor(ResourceLocation.class, int.class)
                    .newInstance(Items.NAME_TAG.getRegistryName(), 0);
            if (Long.valueOf(FOUND_NAME_TAG).equals(values.get(nameTag))) {
                values.put(nameTag, MADE_NAME_TAG);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            BackportCore.LOGGER.warn("Could not give the name tag the EMC of its recipe in ProjectE.", e);
        }
    }

    private static boolean makesNameTags() {
        for (IRecipe recipe : ForgeRegistries.RECIPES) {
            if (recipe.getRecipeOutput().getItem() == Items.NAME_TAG
                    && ModOwner.isFamily(Loader.instance().getIndexedModList().get(recipe.getRegistryName().getNamespace()))) {
                return true;
            }
        }
        return false;
    }

    /** Every cut of Village &amp; Pillage's saws as {input, output}; empty without it. Any version of it has these. */
    @SuppressWarnings("unchecked")
    private static List<ItemStack[]> cuts() throws ReflectiveOperationException {
        List<ItemStack[]> all = new ArrayList<ItemStack[]>();
        if (Loader.isModLoaded(ModIds.VILLAGE_AND_PILLAGE)) {
            Class<?> kinds = Class.forName("com.exiledradio.villagerbackport.block.CutterKind");
            Class<?> recipes = Class.forName("com.exiledradio.villagerbackport.block.StonecutterRecipes");
            Method of = recipes.getMethod("of", kinds);
            Method list = recipes.getMethod("all");
            for (Object kind : kinds.getEnumConstants()) {
                all.addAll((List<ItemStack[]>) list.invoke(of.invoke(null, kind)));
            }
        }
        return all;
    }

    /** The backports' items and metadata by today's name and by registry name. */
    private static Map<String, List<ItemStack>> ours() {
        Map<String, List<ItemStack>> byName = new HashMap<String, List<ItemStack>>();
        Map<String, Boolean> family = new HashMap<String, Boolean>();
        for (Item item : ForgeRegistries.ITEMS) {
            String mod = item.getRegistryName().getNamespace();
            Boolean is = family.get(mod);
            if (is == null) {
                ModContainer container = Loader.instance().getIndexedModList().get(mod);
                is = ModOwner.isFamily(container);
                family.put(mod, is);
            }
            if (!is) {
                continue;
            }
            NonNullList<ItemStack> stacks = NonNullList.create();
            try {
                item.getSubItems(CreativeTabs.SEARCH, stacks);
            } catch (RuntimeException e) {
                stacks.clear();
            }
            stacks.add(new ItemStack(item));
            Set<Integer> seen = new HashSet<Integer>();
            for (ItemStack stack : stacks) {
                if (stack.getItem() != item || !seen.add(stack.getItemDamage())) {
                    continue;
                }
                String registry = item.getRegistryName().toString();
                String today = ModernItems.todayName(item, stack.getItemDamage());
                put(byName, today, one(stack));
                if (!registry.equals(today)) {
                    put(byName, registry, one(stack));
                }
            }
        }
        return byName;
    }

    private static void put(Map<String, List<ItemStack>> byName, String name, ItemStack stack) {
        List<ItemStack> stacks = byName.get(name);
        if (stacks == null) {
            stacks = new ArrayList<ItemStack>();
            byName.put(name, stacks);
        }
        stacks.add(stack);
    }

    private static List<ItemStack> named(Map<String, List<ItemStack>> ours, String name) {
        List<ItemStack> stacks = ours.get(ResourceIds.full(name));
        return stacks == null ? new ArrayList<ItemStack>() : stacks;
    }

    /** @return the Ore Dictionary name, or the stack of a backport or 1.12.2, or null when this game has none */
    private static Object input(Map<String, List<ItemStack>> ours, String name) {
        if (name.startsWith("ore:")) {
            return name.substring(4);
        }
        List<ItemStack> own = named(ours, name);
        ItemStack stack = own.isEmpty() ? ModernItems.stack("minecraft:" + name) : own.get(0);
        return stack.isEmpty() ? null : one(stack);
    }

    private static List<String> lines() throws IOException {
        List<String> lines = new ArrayList<String>();
        InputStream in = ProjectEValues.class.getResourceAsStream(FILE);
        if (in == null) {
            throw new IOException("Missing " + FILE);
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (!line.isEmpty() && line.charAt(0) != '#') {
                    lines.add(line);
                }
            }
        }
        return lines;
    }
}
