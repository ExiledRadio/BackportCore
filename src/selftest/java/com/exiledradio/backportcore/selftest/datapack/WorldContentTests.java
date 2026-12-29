package com.exiledradio.backportcore.selftest.datapack;

import com.exiledradio.backportcore.datapack.WorldEntries;
import com.exiledradio.backportcore.datapack.WorldPackSync;
import com.exiledradio.backportcore.datapack.registry.BannerPatterns;
import com.exiledradio.backportcore.datapack.registry.JukeboxSongs;
import com.exiledradio.backportcore.datapack.registry.MobVariants;
import com.exiledradio.backportcore.datapack.registry.PaintingVariants;
import com.exiledradio.backportcore.enchantment.DataEnchantment;
import com.exiledradio.backportcore.enchantment.ModernEnchantments;
import com.exiledradio.backportcore.loot.LootModifiers;
import com.exiledradio.backportcore.smithing.ArmorTrims;
import com.exiledradio.backportcore.smithing.SmithingTemplates;
import com.exiledradio.backportcore.supply.SuppliedBlocks;
import com.exiledradio.backportcore.tweak.RecipeTweaks;
import com.exiledradio.backportcore.tweak.TweakList;
import com.exiledradio.backportcore.tweak.TweakRecipe;

import net.minecraft.block.Block;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.LootTableList;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.oredict.OreDictionary;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;

/**
 * What a world's own pack brings that 1.12.2 only takes at startup, in that world alone: a new enchantment, each
 * machine's recipes, a loot modifier, an Ore Dictionary name, the registries (painting, trims, banner pattern, mob
 * variants, song) and a modern block of its structure. Part of {@link NewWorldPacksTests}' world and of the client's
 * script. {@link #state} is the whole of it in words, so a game can be compared with and without the world.
 */
public final class WorldContentTests {

    private static final String NS = "bcst_ps";
    public static final ResourceLocation ZAP = new ResourceLocation(NS, "zap");
    private static final String BLOCK = "polished_tuff";

    private static Map<String, String> startup;
    private static int zapNumber;
    private static int blockNumber;

    private WorldContentTests() {
    }

    /** The pack's files, besides the structure's. */
    static void files(Map<String, String> text) {
        String d = "data/" + NS + "/";
        text.put(d + "enchantment/zap.json", "{\"description\":{\"text\":\"World Zap\"},\"supported_items\":\"#minecraft:pickaxes\",\"weight\":7,"
                + "\"max_level\":3,\"min_cost\":{\"base\":1,\"per_level_above_first\":10},\"max_cost\":{\"base\":51,\"per_level_above_first\":10},"
                + "\"anvil_cost\":2,\"slots\":[\"mainhand\"],\"effects\":{\"minecraft:damage\":[{\"effect\":{\"type\":\"minecraft:add\",\"value\":5.0}}]}}");
        cook(text, "blast", "blasting", "minecraft:clay_ball");
        cook(text, "smoke", "smoking", "minecraft:rotten_flesh");
        text.put(d + "recipe/cut.json", "{\"type\":\"minecraft:stonecutting\",\"ingredient\":\"minecraft:sandstone\","
                + "\"result\":{\"id\":\"minecraft:ender_eye\",\"count\":4}}");
        cook(text, "camp", "campfire_cooking", "minecraft:apple");
        text.put(d + "recipe/smith.json", "{\"type\":\"minecraft:smithing_transform\",\"template\":\"minecraft:feather\","
                + "\"base\":\"minecraft:golden_hoe\",\"addition\":\"minecraft:emerald\",\"result\":{\"id\":\"minecraft:diamond_hoe\"}}");
        text.put(d + "loot_modifiers/egg.json", "{\"type\":\"backportcore:add_item\",\"conditions\":[{\"condition\":\"backportcore:table_id\","
                + "\"table_id\":\"minecraft:chests/simple_dungeon\"}],\"item\":\"minecraft:dragon_egg\",\"count\":1,\"chance\":1.0}");
        text.put("data/c/tags/item/ingots/ps_world.json", "{\"values\":[\"minecraft:clay_ball\"]}");
        text.put(d + "painting_variant/wide.json", "{\"asset_id\":\"" + NS + ":wide\",\"width\":4,\"height\":1}");
        text.put("data/minecraft/tags/painting_variant/placeable.json", "{\"values\":[\"" + NS + ":wide\"]}");
        text.put(d + "trim_pattern/spiral.json", "{\"asset_id\":\"" + NS + ":spiral\",\"description\":{\"text\":\"Spiral\"},"
                + "\"template_item\":\"minecraft:blaze_rod\",\"decal\":false}");
        text.put(d + "trim_material/flinty.json", "{\"asset_name\":\"flinty\",\"description\":{\"text\":\"Flinty\",\"color\":\"#B87333\"},"
                + "\"ingredient\":\"minecraft:flint\"}");
        text.put(d + "banner_pattern/sun.json", "{\"asset_id\":\"minecraft:sun\",\"translation_key\":\"block." + NS + ".banner.sun\"}");
        text.put(d + "wolf_variant/glow.json", "{\"assets\":{\"wild\":\"" + NS + ":entity/wolf/glow\",\"tame\":\"" + NS
                + ":entity/wolf/glow_tame\",\"angry\":\"" + NS + ":entity/wolf/glow_angry\"},\"spawn_conditions\":[{\"priority\":0}]}");
        text.put(d + "cat_variant/tux.json", "{\"asset_id\":\"" + NS + ":entity/cat/tux\",\"spawn_conditions\":[{\"priority\":0}]}");
        text.put("data/minecraft/jukebox_song/13.json", "{\"sound_event\":\"minecraft:music_disc.13\",\"description\":{\"text\":\"13\"},"
                + "\"length_in_seconds\":10.0,\"comparator_output\":15}");
    }

    private static void cook(Map<String, String> text, String name, String type, String in) {
        text.put("data/" + NS + "/recipe/" + name + ".json", "{\"type\":\"minecraft:" + type + "\",\"ingredient\":\"" + in
                + "\",\"result\":{\"id\":\"minecraft:ender_eye\"},\"experience\":1.0,\"cookingtime\":100}");
    }

    private static boolean takes(TweakList<TweakRecipe> list, ItemStack in, Item out) {
        for (TweakRecipe r : list.added()) {
            if (r.output.getItem() == out && r.takes(in)) {
                return true;
            }
        }
        return false;
    }

    /** What of the pack is in the game now. With the world open all of it, without it none. */
    public static Map<String, String> state() {
        Map<String, String> s = new LinkedHashMap<String, String>();
        Enchantment zap = ForgeRegistries.ENCHANTMENTS.getValue(ZAP);
        s.put("enchantment", String.valueOf(zap != null && ModernEnchantments.dataEnchantments().contains(zap)));
        s.put("blasting", String.valueOf(takes(RecipeTweaks.BLAST_FURNACE_RECIPES, new ItemStack(Items.CLAY_BALL), Items.ENDER_EYE)));
        s.put("smoking", String.valueOf(takes(RecipeTweaks.SMOKER_RECIPES, new ItemStack(Items.ROTTEN_FLESH), Items.ENDER_EYE)));
        s.put("campfire", String.valueOf(takes(RecipeTweaks.CAMPFIRE_RECIPES, new ItemStack(Items.APPLE), Items.ENDER_EYE)));
        s.put("stonecutting", String.valueOf(takes(RecipeTweaks.STONECUTTER_RECIPES, new ItemStack(Blocks.SANDSTONE), Items.ENDER_EYE)));
        s.put("smithing", String.valueOf(SmithingTemplates.find(new ItemStack(Items.FEATHER), new ItemStack(Items.GOLDEN_HOE), new ItemStack(Items.EMERALD)) != null));
        boolean ore = false;
        for (ItemStack o : OreDictionary.getOres("ingotPsWorld", false)) {
            ore |= o.getItem() == Items.CLAY_BALL;
        }
        s.put("ore name", String.valueOf(ore));
        s.put("painting", String.valueOf(PaintingVariants.REGISTRY.get(NS + ":wide") != null && PaintingVariants.placeable(NS + ":wide")));
        s.put("trim pattern", String.valueOf(ArmorTrims.pattern(new ResourceLocation(NS, "spiral")) != null));
        s.put("trim material", String.valueOf(ArmorTrims.material(new ResourceLocation(NS, "flinty")) != null));
        s.put("banner pattern", String.valueOf(BannerPatterns.REGISTRY.contains(NS + ":sun")));
        s.put("wolf variant", String.valueOf(MobVariants.get(MobVariants.Kind.WOLF, NS + ":glow") != null));
        s.put("cat variant", String.valueOf(MobVariants.get(MobVariants.Kind.CAT, NS + ":tux") != null));
        s.put("song", String.valueOf(JukeboxSongs.lengthTicks(new ItemStack(Items.RECORD_13)) == 200));
        s.put("block", String.valueOf(SuppliedBlocks.block(BLOCK) != null));
        return s;
    }

    /** @param on whether the world with the pack is open (or the server is joined) */
    public static List<String> wrong(boolean on) {
        List<String> out = new ArrayList<String>();
        for (Map.Entry<String, String> e : state().entrySet()) {
            if (!e.getValue().equals(String.valueOf(on))) {
                out.add(e.getKey());
            }
        }
        return out;
    }

    public static int enchantmentNumber() {
        return Enchantment.getEnchantmentID(ForgeRegistries.ENCHANTMENTS.getValue(ZAP));
    }

    public static int blockNumber() {
        Block b = SuppliedBlocks.block(BLOCK);
        return b == null ? -1 : Block.getIdFromBlock(b);
    }

    /** Before the world first loads. */
    static void before() {
        startup = state();
        check("world content: none of it is in the game before the world opens", wrong(false).isEmpty(), startup);
    }

    private static List<String> loot(WorldServer world) {
        List<String> out = new ArrayList<String>();
        for (ItemStack s : world.getLootTableManager().getLootTableFromLocation(LootTableList.CHESTS_SIMPLE_DUNGEON)
                .generateLootForPools(new Random(1), new LootContext.Builder(world).build())) {
            out.add(String.valueOf(s.getItem().getRegistryName()));
        }
        return out;
    }

    static void made(WorldServer world, int built) {
        check("world content: all of it is in the game", wrong(true).isEmpty(), state());
        Enchantment zap = ForgeRegistries.ENCHANTMENTS.getValue(ZAP);
        check("world content: the enchantment has its values", zap instanceof DataEnchantment && zap.getMaxLevel() == 3
                && zap.canApply(new ItemStack(Items.IRON_PICKAXE)) && !zap.canApply(new ItemStack(Items.IRON_SWORD)), zap);
        ItemStack pick = new ItemStack(Items.IRON_PICKAXE);
        pick.addEnchantment(zap, 2);
        check("world content: and stays on an item", EnchantmentHelper.getEnchantmentLevel(zap, new ItemStack(pick.writeToNBT(new NBTTagCompound()))) == 2,
                pick.getTagCompound());
        check("world content: the loot modifier ran", LootModifiers.ids().contains(new ResourceLocation(NS, "egg"))
                && loot(world).contains("minecraft:dragon_egg"), loot(world));
        Block block = SuppliedBlocks.block(BLOCK);
        check("world content: the structure's newer block is registered with its item", block != null
                && ForgeRegistries.BLOCKS.getValue(block.getRegistryName()) == block && Item.getItemFromBlock(block) != Items.AIR, block);
        check("world content: 1.12.2 counts mining it", net.minecraft.stats.StatList.getBlockStats(block) != null
                && com.exiledradio.backportcore.mcfunction.ModernStats.minedId(block) == null, null);
        check("world content: and stands in the world's first chunks", built > 0, built + " of it");
        zapNumber = enchantmentNumber();
        blockNumber = blockNumber();
        check("world content: counted as the world's", WorldEntries.count() >= 3, WorldEntries.count());

        // The packets, as a client reads them.
        NBTTagCompound entries = WorldPackSync.buildEntries();
        check("world content: clients are told the numbers", entries.getCompoundTag("enchantments").getIntArray(ZAP.toString())[0] == zapNumber
                && entries.getCompoundTag("blocks").getCompoundTag(BLOCK).getInteger("block") == blockNumber
                && entries.getCompoundTag("blocks").getCompoundTag(BLOCK).getInteger("item") == Item.getIdFromItem(Item.getItemFromBlock(block)), entries);
        WorldPackSync.Sync sync = WorldPackSync.build();
        String all = sync.root.toString();
        StringBuilder missing = new StringBuilder();
        for (String s : new String[] {NS + ":zap", NS + ":blast", NS + ":cut", NS + ":smith", "ingotPsWorld", "wide", "spiral", "flinty", "sun", "glow", "tux"}) {
            if (!all.contains(s)) {
                missing.append(s).append(' ');
            }
        }
        check("world content: and the rest at login", missing.length() == 0, "missing " + missing + "of " + sync.root.getCompoundTag("parts").getKeySet()
                + ", " + sync.size() + " bytes");
    }

    static void closed() {
        Map<String, String> now = state();
        check("world content: closed: the game is as before the world", now.equals(startup), now);
        check("world content: closed: no loot modifier", !LootModifiers.ids().contains(new ResourceLocation(NS, "egg")), LootModifiers.ids());
        check("world content: closed: nothing counted", WorldEntries.count() == 0 && SuppliedBlocks.forWorld().isEmpty()
                && ModernEnchantments.forWorld().isEmpty(), WorldEntries.count());
    }

    static void again() {
        check("world content: opened again: all of it is back", wrong(true).isEmpty(), state());
        check("world content: opened again: with the same numbers", enchantmentNumber() == zapNumber && blockNumber() == blockNumber,
                enchantmentNumber() + " " + blockNumber());
    }
}
