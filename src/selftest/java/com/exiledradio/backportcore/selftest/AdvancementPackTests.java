package com.exiledradio.backportcore.selftest;

import com.exiledradio.backportcore.advancement.PackAdvancements;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.tag.Tags;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementManager;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.FMLCommonHandler;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Data packs, Phase 4: a 1.20.1 pack's advancements (one replacing 1.12.2's {@code story/mine_stone}), predicates and
 * item modifiers, and a 1.21 world pack's advancement, loaded through P143 and read by loot's {@code reference}.
 * Group {@code datapacks}.
 */
final class AdvancementPackTests {

    private static final String NS = "bcst_adv";

    private AdvancementPackTests() {
    }

    private static File global() {
        return new File(PackRepository.globalFolder(), "bcst_dp_adv");
    }

    private static File world() {
        return new File(DimensionManager.getCurrentSaveRootDirectory(), "datapacks/bcst_adv_world");
    }

    private static void write(File f, String text) throws IOException {
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    private static final String ROOT = "{\"display\":{\"icon\":{\"item\":\"minecraft:grass\"},\"title\":{\"text\":\"Root\"},"
            + "\"description\":\"Get planks\",\"background\":\"minecraft:textures/gui/advancements/backgrounds/stone.png\"},"
            + "\"criteria\":{\"has_planks\":{\"trigger\":\"minecraft:inventory_changed\",\"conditions\":{\"items\":[{\"items\":[\"minecraft:oak_planks\"]}]}}}}";

    private static final String CHILD = "{\"parent\":\"" + NS + ":root\",\"display\":{\"icon\":{\"item\":\"minecraft:no_such_item\"},"
            + "\"title\":\"Child\",\"description\":\"Many ways\",\"frame\":\"goal\"},\"criteria\":{"
            + "\"plains\":{\"trigger\":\"minecraft:location\",\"conditions\":{\"player\":[{\"condition\":\"minecraft:entity_properties\","
            + "\"entity\":\"this\",\"predicate\":{\"location\":{\"biome\":\"minecraft:plains\"}}}]}},"
            + "\"sculk\":{\"trigger\":\"minecraft:kill_mob_near_sculk_catalyst\"},"
            + "\"granite\":{\"trigger\":\"minecraft:placed_block\",\"conditions\":{\"block\":\"minecraft:granite\"}},"
            + "\"piglin\":{\"trigger\":\"minecraft:player_killed_entity\",\"conditions\":{\"entity\":[{\"condition\":\"minecraft:entity_properties\","
            + "\"entity\":\"this\",\"predicate\":{\"type\":\"minecraft:zombified_piglin\"}}]}},"
            + "\"tagged\":{\"trigger\":\"minecraft:location\",\"conditions\":{\"player\":{\"location\":{\"biome\":\"#minecraft:is_forest\"}}}}},"
            + "\"requirements\":[[\"plains\",\"sculk\",\"granite\",\"piglin\",\"tagged\"]],"
            + "\"rewards\":{\"experience\":5,\"recipes\":[\"minecraft:no_such_recipe\"],\"function\":\"" + NS + ":reward\"}}";

    private static final String MINE_STONE = "{\"parent\":\"minecraft:story/root\",\"display\":{\"icon\":{\"item\":\"minecraft:diamond_pickaxe\"},"
            + "\"title\":\"Pack stone\",\"description\":\"Replaced\"},\"criteria\":{\"pack_criterion\":{\"trigger\":\"minecraft:tick\"}}}";

    static void schedule() {
        then(1, "advancements: setup", world -> {
            File g = global();
            write(new File(g, "pack.mcmeta"), "{\"pack\":{\"pack_format\":15,\"description\":\"advancements\"}}");
            write(new File(g, "data/" + NS + "/advancements/root.json"), ROOT);
            write(new File(g, "data/" + NS + "/advancements/child.json"), CHILD);
            write(new File(g, "data/" + NS + "/advancements/bad.json"), "{\"criteria\":{}}");
            write(new File(g, "data/minecraft/advancements/story/mine_stone.json"), MINE_STONE);
            write(new File(g, "data/" + NS + "/predicates/always.json"), "{\"condition\":\"minecraft:random_chance\",\"chance\":1.0}");
            write(new File(g, "data/" + NS + "/item_modifiers/five.json"), "[{\"function\":\"minecraft:set_count\",\"count\":5}]");
            write(new File(g, "data/" + NS + "/loot_tables/ref.json"), "{\"pools\":["
                    + "{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:diamond\","
                    + "\"conditions\":[{\"condition\":\"minecraft:reference\",\"name\":\"" + NS + ":always\"}],"
                    + "\"functions\":[{\"function\":\"minecraft:reference\",\"name\":\"" + NS + ":five\"}]}]},"
                    + "{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:emerald\","
                    + "\"conditions\":[{\"condition\":\"minecraft:reference\",\"name\":\"" + NS + ":none\"}]}]}]}");
            File w = world();
            write(new File(w, "pack.mcmeta"), "{\"pack\":{\"pack_format\":48}}");
            write(new File(w, "data/" + NS + "/advancement/world.json"), "{\"parent\":\"" + NS + ":root\",\"display\":{\"icon\":{\"id\":\"minecraft:diamond\"},"
                    + "\"title\":\"World\",\"description\":\"From the world\",\"background\":\"minecraft:gui/advancements/backgrounds/adventure\"},"
                    + "\"criteria\":{\"t\":{\"trigger\":\"minecraft:tick\"}}}");
            DataPacks.scanDropIns();
            Tags.filesChanged();
        });
        then(1, "advancements: pack advancements", world -> {
            MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
            AdvancementManager manager = server.getAdvancementManager();
            manager.reload();
            check("advancements: P143 applied", "applied".equals(com.exiledradio.backportcore.asm.Asm.state("P143")), com.exiledradio.backportcore.asm.Asm.state("P143"));
            Advancement root = manager.getAdvancement(new ResourceLocation(NS, "root"));
            Advancement child = manager.getAdvancement(new ResourceLocation(NS, "child"));
            Advancement fromWorld = manager.getAdvancement(new ResourceLocation(NS, "world"));
            Advancement stone = manager.getAdvancement(new ResourceLocation("minecraft", "story/mine_stone"));
            if (!check("advancements: a 1.20 pack's advancements load", root != null && child != null,
                    PackAdvancements.loaded + " loaded, skipped " + PackAdvancements.SKIPPED)) {
                return;
            }
            ItemStack icon = icon(root);
            check("advancements: a 1.20 icon's grass is short grass", icon.getItem() == Item.getItemFromBlock(Blocks.TALLGRASS) && icon.getMetadata() == 1, icon);
            check("advancements: background kept", "minecraft:textures/gui/advancements/backgrounds/stone.png".equals(String.valueOf(background(root))), "");
            check("advancements: parent linked", child.getParent() == root, child.getParent());
            check("advancements: an icon not here is a barrier", icon(child).getItem() == Item.getItemFromBlock(Blocks.BARRIER), "");
            check("advancements: a world pack's 1.21 advancement loads", fromWorld != null && icon(fromWorld).getItem() == Items.DIAMOND
                    && "minecraft:textures/gui/advancements/backgrounds/adventure.png".equals(String.valueOf(background(fromWorld))), fromWorld);
            check("advancements: a pack's replaces 1.12.2's", stone != null && stone.getCriteria().containsKey("pack_criterion")
                    && PackAdvancements.replaced >= 1, stone == null ? null : stone.getCriteria().keySet());
            check("advancements: one that does not read is skipped", manager.getAdvancement(new ResourceLocation(NS, "bad")) == null
                    && PackAdvancements.SKIPPED.toString().contains(NS + ":bad"), PackAdvancements.SKIPPED);
            String trig = triggers(child);
            check("advancements: a trigger 1.12.2 lacks is impossible, the others kept", trig.contains("sculk=ImpossibleTrigger")
                    && trig.contains("plains=PositionTrigger") && trig.contains("granite=PlacedBlockTrigger") && trig.contains("piglin=KilledTrigger"), trig);
            check("advancements: a biome tag goes to Core's modern trigger", trig.contains("tagged=ModernTrigger"), trig);
            List<String> notes = PackAdvancements.NOTES.get(NS + ":child");
            check("advancements: notes name what was left out", notes != null && notes.toString().contains("reward function")
                    && notes.toString().contains("no_such_recipe") && notes.toString().contains("kill_mob_near_sculk_catalyst"), notes);

            // The converted JSON: items, blocks and entities read as the pack's release names them.
            List<String> n = new ArrayList<String>();
            JsonObject legacy = PackAdvancements.convert(new JsonParser().parse(CHILD).getAsJsonObject(), PackFormat.of(15), n);
            JsonObject granite = legacy.getAsJsonObject("criteria").getAsJsonObject("granite").getAsJsonObject("conditions");
            check("advancements: placed granite is 1.12.2's stone, variant granite", "minecraft:stone".equals(granite.get("block").getAsString())
                    && granite.has("state") && "granite".equals(granite.getAsJsonObject("state").get("variant").getAsString()), granite);
            JsonObject piglin = legacy.getAsJsonObject("criteria").getAsJsonObject("piglin").getAsJsonObject("conditions");
            check("advancements: zombified piglin is 1.12.2's zombie pigman", "minecraft:zombie_pigman".equals(piglin.getAsJsonObject("entity").get("type").getAsString()), piglin);
            JsonObject plains = legacy.getAsJsonObject("criteria").getAsJsonObject("plains").getAsJsonObject("conditions");
            check("advancements: a 1.20 player location is 1.12.2's location", "minecraft:plains".equals(plains.get("biome").getAsString()), plains);
            JsonObject rootLegacy = PackAdvancements.convert(new JsonParser().parse(ROOT).getAsJsonObject(), PackFormat.of(15), n);
            ItemPredicate planks = ItemPredicate.deserialize(rootLegacy.getAsJsonObject("criteria").getAsJsonObject("has_planks")
                    .getAsJsonObject("conditions").getAsJsonArray("items").get(0));
            check("advancements: a modern item predicate tests oak planks only", planks.test(new ItemStack(Blocks.PLANKS, 1, 0))
                    && !planks.test(new ItemStack(Blocks.PLANKS, 1, 2)) && !planks.test(new ItemStack(Blocks.DIRT)), planks);
            ItemPredicate counted = ItemPredicate.deserialize(new JsonParser().parse("{\"type\":\"backportcore:modern\",\"predicate\":"
                    + "{\"items\":\"#minecraft:logs\",\"count\":{\"min\":2}}}"));
            check("advancements: tag and count in a modern item predicate", counted.test(new ItemStack(Blocks.LOG, 3, 1))
                    && !counted.test(new ItemStack(Blocks.LOG, 1, 1)) && !counted.test(new ItemStack(Blocks.STONE, 3)), "");
        });
        then(1, "advancements: modern predicates and trigger", world -> {
            WorldServer ws = (WorldServer) world;
            net.minecraftforge.common.util.FakePlayer fake = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(ws);
            fake.setPosition(0.5, 70, 0.5);
            net.minecraft.world.biome.Biome here = ws.getBiome(new net.minecraft.util.math.BlockPos(fake));
            String id = com.exiledradio.backportcore.locate.BiomeLocate.id(here);
            PackFormat f121 = PackFormat.of(121);
            JsonParser jp = new JsonParser();
            check("predicates: biomes list of where the player is", com.exiledradio.backportcore.predicate.ModernPredicates.entity(
                    jp.parse("{\"location\":{\"biomes\":[\"minecraft:the_void\",\"" + id + "\"]}}"), fake, null, f121), id);
            check("predicates: a biome elsewhere is false", !com.exiledradio.backportcore.predicate.ModernPredicates.entity(
                    jp.parse("{\"location\":{\"biomes\":\"minecraft:the_void\"}}"), fake, null, f121), id);
            check("predicates: player type, flags, dimension, 1.20 condition list", com.exiledradio.backportcore.predicate.ModernPredicates.entity(
                    jp.parse("[{\"condition\":\"minecraft:entity_properties\",\"entity\":\"this\",\"predicate\":{\"type\":\"minecraft:player\","
                            + "\"flags\":{\"is_sneaking\":false},\"location\":{\"dimension\":\"minecraft:overworld\"}}}]"), fake, null, f121), "");
            check("predicates: an unknown test is false", !com.exiledradio.backportcore.predicate.ModernPredicates.entity(
                    jp.parse("{\"movement\":{\"speed\":{\"min\":0}}}"), fake, null, f121), "");
            ModernLoot.Context lctx = new ModernLoot.Context(new Random(1), null, f121).about(fake, ws, null);
            boolean here70 = ModernLoot.test(jp.parse("{\"condition\":\"minecraft:location_check\",\"predicate\":{\"position\":{\"y\":{\"min\":69,\"max\":71}}}}"), lctx);
            boolean value = ModernLoot.test(jp.parse("{\"condition\":\"minecraft:value_check\",\"value\":3,\"range\":{\"min\":1,\"max\":5}}"), lctx)
                    && !ModernLoot.test(jp.parse("{\"condition\":\"minecraft:value_check\",\"value\":7,\"range\":{\"min\":1,\"max\":5}}"), lctx);
            boolean offset = !ModernLoot.test(jp.parse("{\"condition\":\"minecraft:location_check\",\"offsetY\":10,\"predicate\":{\"position\":{\"y\":{\"max\":71}}}}"), lctx);
            check("predicates: loot location_check and value_check", here70 && value && offset,
                    "here=" + here70 + " value=" + value + " offset=" + offset + " origin=" + lctx.origin() + " y=" + fake.posY);
            com.exiledradio.backportcore.advancement.ModernTrigger.Instance inst = com.exiledradio.backportcore.advancement.ModernTrigger.INSTANCE.deserializeInstance(
                    jp.parse("{\"trigger\":\"minecraft:location\",\"conditions\":{\"player\":{\"location\":{\"biomes\":\"" + id + "\"}}},\"format\":[121,0]}").getAsJsonObject(), null);
            check("advancements: modern trigger tests a 1.20.5 player location", inst.player(fake) && inst.where(fake), inst.conditions);
            com.exiledradio.backportcore.advancement.ModernTrigger.Instance used = com.exiledradio.backportcore.advancement.ModernTrigger.INSTANCE.deserializeInstance(
                    jp.parse("{\"trigger\":\"minecraft:item_used_on_block\",\"conditions\":{\"location\":[{\"condition\":\"minecraft:match_tool\","
                            + "\"predicate\":{\"items\":\"minecraft:diamond_hoe\"}}]},\"format\":[121,0]}").getAsJsonObject(), null);
            check("advancements: modern trigger reads only what it knows", used.only("location", "item") && !used.only(), "");
        });
        then(1, "advancements: predicates and item modifiers", world -> {
            WorldServer ws = (WorldServer) world;
            List<ItemStack> got = ModernLoot.roll(ws, NS + ":ref", new Random(1), 0.0F);
            check("advancements: loot reference to a pack predicate and item modifier", got.size() == 1 && got.get(0).getItem() == Items.DIAMOND
                    && got.get(0).getCount() == 5, got);
        });
        then(1, "advancements: cleanup", world -> {
            deleteTree(global());
            deleteTree(world());
            DataPacks.scanDropIns();
            Tags.filesChanged();
            MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
            server.getAdvancementManager().reload();
            Advancement stone = server.getAdvancementManager().getAdvancement(new ResourceLocation("minecraft", "story/mine_stone"));
            check("advancements: 1.12.2's back once the pack is gone", stone != null && !stone.getCriteria().containsKey("pack_criterion")
                    && server.getAdvancementManager().getAdvancement(new ResourceLocation(NS, "root")) == null, stone == null ? null : stone.getCriteria().keySet());
        });
    }

    /** DisplayInfo's icon and background getters are client-only. */
    private static ItemStack icon(Advancement a) {
        Object v = a.getDisplay() == null ? null : net.minecraftforge.fml.common.ObfuscationReflectionHelper.getPrivateValue(
                net.minecraft.advancements.DisplayInfo.class, a.getDisplay(), "field_192301_b");
        return v instanceof ItemStack ? (ItemStack) v : ItemStack.EMPTY;
    }

    private static Object background(Advancement a) {
        return a.getDisplay() == null ? null : net.minecraftforge.fml.common.ObfuscationReflectionHelper.getPrivateValue(
                net.minecraft.advancements.DisplayInfo.class, a.getDisplay(), "field_192302_c");
    }

    private static String triggers(Advancement a) {
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String, Criterion> e : a.getCriteria().entrySet()) {
            Object inst = e.getValue().getCriterionInstance();
            String cls = inst.getClass().getName();
            cls = cls.substring(cls.lastIndexOf('.') + 1);
            sb.append(e.getKey()).append('=').append(cls.contains("$") ? cls.substring(0, cls.indexOf('$')) : cls).append(' ');
        }
        return sb.toString();
    }

    private static void deleteTree(File f) {
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) {
                deleteTree(c);
            }
        }
        f.delete();
    }
}
