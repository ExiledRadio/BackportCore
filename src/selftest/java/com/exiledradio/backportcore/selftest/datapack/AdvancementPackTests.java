package com.exiledradio.backportcore.selftest.datapack;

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
public final class AdvancementPackTests {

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

    /** P210: a backport's advancement about a thing that is not in the game is left out; every other goes on as Forge has it. */
    private static void switchedOff() {
        check("advancements: P210 applied", "applied".equals(com.exiledradio.backportcore.asm.Asm.state("P210")), com.exiledradio.backportcore.asm.Asm.state("P210"));
        String off = "{\"display\":{\"icon\":{\"item\":\"netherupdatebackport:no_such_thing\"},\"title\":\"a\",\"description\":\"b\"},"
                + "\"criteria\":{\"t\":{\"trigger\":\"minecraft:tick\"}}}";
        check("advancements: a backport's about a missing item is left out", !loads(off, "netherupdatebackport"), "");
        check("advancements: not another mod's", loads(off, "somemod"), "");
        check("advancements: nor one that is only written wrong", loads("{\"criteria\":{}}", "netherupdatebackport"), "");
        check("advancements: nor one about things in the game", loads(off.replace("netherupdatebackport:no_such_thing", "minecraft:stone"), "netherupdatebackport"), "");
        check("advancements: nor one 1.12.2 reads all the same", loads("{\"parent\":\"netherupdatebackport:none\",\"criteria\":{\"netherupdatebackport:x\":"
                + "{\"trigger\":\"minecraft:tick\"}},\"requirements\":[[\"netherupdatebackport:x\"]]}", "netherupdatebackport"), "");
        String trigger = "{\"criteria\":{\"t\":{\"trigger\":\"wildupdatebackport:no_such_trigger\"}}}";
        check("advancements: a missing trigger counts", !loads(trigger, "wildupdatebackport"), "");
        check("advancements: and a missing recipe", !loads("{\"criteria\":{\"t\":{\"trigger\":\"minecraft:recipe_unlocked\",\"conditions\":"
                + "{\"recipe\":\"trickytrialsbackport:no_such_recipe\"}}}}", "trickytrialsbackport"), "");
        // A block with no item, as Forge's stand-in for a block an old world lost: the item is what counts.
        ResourceLocation noItem = null;
        for (ResourceLocation id : net.minecraftforge.fml.common.registry.ForgeRegistries.BLOCKS.getKeys()) {
            if ("backportcore".equals(id.getNamespace()) && Item.REGISTRY.getObject(id) == null) {
                noItem = id;
            }
        }
        check("advancements: a block with no item does not stand for the item", noItem != null
                && !loads(off.replace("netherupdatebackport:no_such_thing", noItem.toString()), "netherupdatebackport"), noItem);
        JsonObject modern = new JsonParser().parse("{\"display\":{\"icon\":{\"id\":\"minecraft:echo_shard\"},\"title\":{\"translate\":\"no.such.title\","
                + "\"fallback\":\"Echoes in the Wind\",\"color\":\"#FFAA00\"},\"description\":[{\"translate\":\"no.such.desc\",\"fallback\":\"%2$s gives 50%% of %1$s.\","
                + "\"with\":[{\"translate\":\"item.apple.name\"},\"A\"]},{\"translate\":\"item.apple.name\",\"fallback\":\"not this\"}]},"
                + "\"criteria\":{\"a\":{\"trigger\":\"minecraft:impossible\"}}}").getAsJsonObject();
        JsonObject shown = com.exiledradio.backportcore.advancement.PackAdvancements.convert(modern, null, new java.util.ArrayList<String>()).getAsJsonObject("display");
        String title = net.minecraft.util.text.ITextComponent.Serializer.jsonToComponent(shown.get("title").toString()).getUnformattedText();
        String desc = net.minecraft.util.text.ITextComponent.Serializer.jsonToComponent(shown.get("description").toString()).getUnformattedText();
        check("advancements: a title without a translation shows its fallback", "Echoes in the Wind".equals(title), shown);
        check("advancements: with its arguments; a key that has a translation shows that", "A gives 50% of Apple.Apple".equals(desc), desc);
        String page = net.minecraft.util.text.ITextComponent.Serializer.jsonToComponent(com.exiledradio.backportcore.mcfunction.text.Texts.fallbacks(
                "[\"\",{\"translate\":\"no.such.page\",\"fallback\":\"100% sure\"},{\"text\":\"!\"}]")).getUnformattedText();
        check("texts: a book's page shows its fallback", "100% sure!".equals(page), page);
        // This load's count is the four above; then none.
        AdvancementManager manager = FMLCommonHandler.instance().getMinecraftServerInstance().getAdvancementManager();
        manager.reload();
        check("advancements: what is left out is counted", com.exiledradio.backportcore.advancement.OffAdvancements.lastLoad() == 4,
                com.exiledradio.backportcore.advancement.OffAdvancements.lastLoad());
        manager.reload();
        check("advancements: nothing is left out of Core's own", com.exiledradio.backportcore.advancement.OffAdvancements.lastLoad() == 0,
                com.exiledradio.backportcore.advancement.OffAdvancements.lastLoad());
    }

    private static boolean loads(String json, String mod) {
        return com.exiledradio.backportcore.advancement.OffAdvancements.load(new JsonParser().parse(json).getAsJsonObject(), "conditions",
                new net.minecraftforge.common.crafting.JsonContext(mod));
    }

    public static void schedule() {
        then(1, "advancements: switched-off things", world -> switchedOff());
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
                    PackAdvancements.loaded() + " loaded, skipped " + PackAdvancements.SKIPPED)) {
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
                    && PackAdvancements.replaced() >= 1, stone == null ? null : stone.getCriteria().keySet());
            check("advancements: one that does not read is skipped", manager.getAdvancement(new ResourceLocation(NS, "bad")) == null
                    && PackAdvancements.SKIPPED.toString().contains(NS + ":bad"), PackAdvancements.SKIPPED);
            String trig = triggers(child);
            check("advancements: a trigger 1.12.2 lacks is impossible, the others kept", trig.contains("sculk=ImpossibleTrigger")
                    && trig.contains("plains=PositionTrigger") && trig.contains("granite=PlacedBlockTrigger") && trig.contains("piglin=KilledTrigger"), trig);
            check("advancements: a biome tag goes to Core's modern trigger", trig.contains("tagged=ModernTrigger"), trig);
            List<String> notes = PackAdvancements.NOTES.get(NS + ":child");
            check("advancements: notes name what was left out", notes != null
                    // reward functions run through Core's command engine since 1.9.0: no note unless dataPacks.functions is off
                    && notes.toString().contains("reward function") != com.exiledradio.backportcore.CoreConfig.dataPacks.functions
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
            com.google.gson.JsonElement unwarned = jp.parse("{\"nbt\":\"{warden_spawn_tracker:{warning_level:0}}\"}");
            fake.getEntityData().removeTag("wildupdatebackport:warden_spawn_tracker");
            boolean none = com.exiledradio.backportcore.predicate.ModernPredicates.entity(unwarned, fake, null, f121);
            net.minecraft.nbt.NBTTagCompound warned = new net.minecraft.nbt.NBTTagCompound();
            warned.setInteger("warning_level", 2);
            fake.getEntityData().setTag("wildupdatebackport:warden_spawn_tracker", warned);
            boolean two = com.exiledradio.backportcore.predicate.ModernPredicates.entity(unwarned, fake, null, f121);
            fake.getEntityData().removeTag("wildupdatebackport:warden_spawn_tracker");
            check("predicates: a player's warden warning level, 0 before the first", none && !two, none + " " + two);
            check("predicates: a player's Dimension is its name", com.exiledradio.backportcore.predicate.ModernPredicates.entity(
                    jp.parse("{\"nbt\":\"{Dimension:'minecraft:overworld'}\"}"), fake, null, f121), "");
            fluids(fake, jp, f121);
            for (String s : new String[] {"#minecraft:village", "#minecraft:mineshaft", "minecraft:village_plains", "minecraft:fortress",
                    "minecraft:igloo", "minecraft:stronghold", "#minecraft:bcst_none"}) {
                // High above anything that generates: no structure has a piece here.
                fake.setPosition(0.5, 250, 0.5);
                check("predicates: not in a structure above the ground: " + s, !com.exiledradio.backportcore.predicate.ModernPredicates.entity(
                        jp.parse("{\"location\":{\"structures\":\"" + s + "\"}}"), fake, null, f121), s);
            }
            fake.setPosition(0.5, 70, 0.5);
            net.minecraft.util.math.BlockPos probe = new net.minecraft.util.math.BlockPos(5, 60, 5);
            com.exiledradio.backportcore.locate.StructureLocate.inside((w, p) -> p.getX() == 5 ? "bcst:hut" : "", "bcst:hut", "bcst:barn");
            check("predicates: a structure is told from another of its kind",
                    Boolean.TRUE.equals(com.exiledradio.backportcore.locate.StructureLocate.isInside(ws, "bcst:hut", probe))
                            && Boolean.FALSE.equals(com.exiledradio.backportcore.locate.StructureLocate.isInside(ws, "bcst:barn", probe))
                            && Boolean.FALSE.equals(com.exiledradio.backportcore.locate.StructureLocate.isInside(ws, "bcst:hut", probe.east()))
                            && com.exiledradio.backportcore.locate.StructureLocate.isInside(ws, "bcst:nothing", probe) == null, "");
            fake.setPosition(5.5, 60, 5.5);
            check("predicates: in a structure, by its id", com.exiledradio.backportcore.predicate.ModernPredicates.entity(
                    jp.parse("{\"location\":{\"structures\":[\"bcst:barn\",\"bcst:hut\"]}}"), fake, null, f121), "");
            fake.setPosition(0.5, 70, 0.5);
            check("predicates: player type, flags, dimension, 1.20 condition list", com.exiledradio.backportcore.predicate.ModernPredicates.entity(
                    jp.parse("[{\"condition\":\"minecraft:entity_properties\",\"entity\":\"this\",\"predicate\":{\"type\":\"minecraft:player\","
                            + "\"flags\":{\"is_sneaking\":false},\"location\":{\"dimension\":\"minecraft:overworld\"}}}]"), fake, null, f121), "");
            check("predicates: an unknown test is false", !com.exiledradio.backportcore.predicate.ModernPredicates.entity(
                    jp.parse("{\"bcst_nothing\":{\"min\":0}}"), fake, null, f121), "");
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
        then(1, "advancements: triggers Core and backports fire", world -> {
            String[] mine = {"using_item", "thrown_item_picked_up_by_player", "fall_from_height", "killed_by_arrow"};
            StringBuilder got = new StringBuilder();
            boolean all = true;
            for (String t : mine) {
                String to = criterionTrigger(t, "{}");
                got.append(t).append('=').append(to).append(' ');
                all &= "backportcore:modern".equals(to);
            }
            check("advancements: Core fires using_item, thrown pickups, falls and arrow kills", all, got);
            String before = criterionTrigger("bcst_selftest_trigger", "{}");
            com.exiledradio.backportcore.advancement.ModernTrigger.handles("minecraft:bcst_selftest_trigger");
            String after = criterionTrigger("bcst_selftest_trigger", "{}");
            check("advancements: a trigger a backport declares goes to Core's trigger", "minecraft:impossible".equals(before)
                    && "backportcore:modern".equals(after), before + " -> " + after);
            com.exiledradio.backportcore.advancement.ModernTrigger.Instance arrow = com.exiledradio.backportcore.advancement.ModernTrigger.INSTANCE.deserializeInstance(
                    new JsonParser().parse("{\"trigger\":\"minecraft:killed_by_arrow\",\"conditions\":{\"fired_from_weapon\":{\"items\":\"minecraft:crossbow\"}},"
                            + "\"format\":[121,0]}").getAsJsonObject(), null);
            check("advancements: killed_by_arrow's weapon test is not a known condition", !arrow.only("victims", "unique_entity_types"), arrow.conditions);
            StringBuilder own = new StringBuilder();
            boolean ownAll = true;
            for (String t : new String[] {"lightning_strike", "filled_bucket", "ride_entity_in_lava", "fall_after_explosion", "player_generates_container_loot"}) {
                String to = criterionTrigger(t, "{}");
                own.append(t).append('=').append(to).append(' ');
                ownAll &= "backportcore:modern".equals(to);
            }
            check("advancements: Core fires lightning, buckets, lava rides, blasts and container loot", ownAll, own);
            String tagKill = criterionTrigger("player_killed_entity", "{\"entity\":{\"type\":\"#minecraft:skeletons\"}}");
            String plainKill = criterionTrigger("player_killed_entity", "{\"entity\":{\"type\":\"minecraft:zombie\"}}");
            String statInv = criterionTrigger("inventory_changed", "{\"player\":{\"type_specific\":{\"type\":\"player\",\"stats\":"
                    + "[{\"type\":\"minecraft:custom\",\"stat\":\"minecraft:jump\",\"value\":{\"min\":1}}]}}}");
            check("advancements: native triggers 1.12.2 cannot test go to Core, the rest stay 1.12.2's",
                    "backportcore:modern".equals(tagKill) && "minecraft:player_killed_entity".equals(plainKill) && "backportcore:modern".equals(statInv),
                    tagKill + " " + plainKill + " " + statInv);
            com.exiledradio.backportcore.advancement.ModernTrigger.Instance looking = instance("tick",
                    "{\"player\":{\"type_specific\":{\"type\":\"player\",\"looking_at\":{\"type\":\"minecraft:pig\"},\"input\":{\"sneak\":false}}}}");
            check("advancements: looking_at and input on a player looking at nothing", !looking.player(net.minecraftforge.common.util.FakePlayerFactory.getMinecraft((WorldServer) world)), looking.conditions);
            com.exiledradio.backportcore.advancement.ModernTrigger.Instance slide = instance("slide_down_block",
                    "{\"block\":\"minecraft:lever\",\"state\":{\"powered\":\"true\"}}");
            net.minecraft.block.state.IBlockState lever = net.minecraft.init.Blocks.LEVER.getDefaultState();
            check("advancements: a block and its state", slide.block("block", lever.withProperty(net.minecraft.block.BlockLever.POWERED, true))
                    && !slide.block("block", lever) && !slide.block("block", net.minecraft.init.Blocks.STONE.getDefaultState()), slide.conditions);
            com.exiledradio.backportcore.advancement.ModernTrigger.Instance nest = instance("bee_nest_destroyed", "{\"num_bees_inside\":{\"min\":2}}");
            check("advancements: a number range", nest.ints("num_bees_inside", 3) && !nest.ints("num_bees_inside", 1), nest.conditions);
            com.exiledradio.backportcore.advancement.ModernTrigger.Instance hit = instance("channeled_lightning", "{\"victims\":[{\"type\":\"minecraft:pig\"}]}");
            net.minecraftforge.common.util.FakePlayer fake = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft((WorldServer) world);
            net.minecraft.entity.Entity pig = new net.minecraft.entity.passive.EntityPig(world);
            net.minecraft.entity.Entity cow = new net.minecraft.entity.passive.EntityCow(world);
            check("advancements: each victim test holds for some entity", hit.entities("victims", java.util.Arrays.asList(cow, pig), fake)
                    && !hit.entities("victims", java.util.Collections.singletonList(cow), fake), hit.conditions);
        });
        then(1, "loot: item data functions and conditions", world -> {
            WorldServer ws = (WorldServer) world;
            PackFormat f121 = PackFormat.of(121);
            ItemStack sword = one(ws, f121, "minecraft:diamond_sword", "{\"function\":\"minecraft:set_attributes\",\"modifiers\":[{\"attribute\":"
                    + "\"minecraft:attack_damage\",\"operation\":\"add_value\",\"amount\":5,\"id\":\"bcst:dmg\",\"slot\":\"mainhand\"}]},"
                    + "{\"function\":\"minecraft:toggle_tooltips\",\"toggles\":{\"minecraft:attribute_modifiers\":false}}");
            net.minecraft.nbt.NBTTagCompound mod = sword.hasTagCompound() ? sword.getTagCompound().getTagList("AttributeModifiers", 10).getCompoundTagAt(0) : null;
            check("loot: set_attributes writes 1.12.2's modifier", mod != null && "generic.attackDamage".equals(mod.getString("AttributeName"))
                    && mod.getDouble("Amount") == 5.0D && "mainhand".equals(mod.getString("Slot"))
                    && sword.getAttributeModifiers(net.minecraft.inventory.EntityEquipmentSlot.MAINHAND).containsKey("generic.attackDamage")
                    && (sword.getTagCompound().getInteger("HideFlags") & 2) != 0, sword.getTagCompound());
            ItemStack rocket = one(ws, f121, "minecraft:firework_rocket", "{\"function\":\"minecraft:set_fireworks\",\"flight_duration\":2,"
                    + "\"explosions\":{\"values\":[{\"shape\":\"creeper\",\"colors\":[16711680],\"has_trail\":true}],\"mode\":\"append\"}}");
            net.minecraft.nbt.NBTTagCompound fw = rocket.getSubCompound("Fireworks");
            check("loot: set_fireworks", fw != null && fw.getByte("Flight") == 2 && fw.getTagList("Explosions", 10).getCompoundTagAt(0).getByte("Type") == 3
                    && fw.getTagList("Explosions", 10).getCompoundTagAt(0).getBoolean("Trail"), rocket.getTagCompound());
            ItemStack banner = one(ws, f121, "minecraft:white_banner", "{\"function\":\"minecraft:set_banner_pattern\",\"append\":false,"
                    + "\"patterns\":[{\"pattern\":\"minecraft:stripe_bottom\",\"color\":\"light_gray\"}]}");
            net.minecraft.nbt.NBTTagCompound layer = banner.getSubCompound("BlockEntityTag") == null ? null
                    : banner.getSubCompound("BlockEntityTag").getTagList("Patterns", 10).getCompoundTagAt(0);
            check("loot: set_banner_pattern", layer != null && "bs".equals(layer.getString("Pattern")) && layer.getInteger("Color") == 7, banner.getTagCompound());
            ItemStack book = one(ws, f121, "minecraft:written_book", "{\"function\":\"minecraft:set_book_cover\",\"title\":{\"raw\":\"T\"},"
                    + "\"author\":\"A\"},{\"function\":\"minecraft:set_written_book_pages\",\"mode\":\"replace_all\",\"pages\":[\"hello\",{\"text\":\"x\"}]}");
            net.minecraft.nbt.NBTTagCompound bt = book.getTagCompound();
            check("loot: book cover and pages", bt != null && "T".equals(bt.getString("title")) && "A".equals(bt.getString("author"))
                    && bt.getTagList("pages", 8).tagCount() == 2 && bt.getTagList("pages", 8).getStringTagAt(0).contains("hello"), bt);
            ItemStack chest = one(ws, f121, "minecraft:chest", "{\"function\":\"minecraft:set_loot_table\",\"name\":\"minecraft:chests/simple_dungeon\",\"seed\":7}");
            check("loot: set_loot_table", chest.getSubCompound("BlockEntityTag") != null
                    && "minecraft:chests/simple_dungeon".equals(chest.getSubCompound("BlockEntityTag").getString("LootTable"))
                    && chest.getSubCompound("BlockEntityTag").getLong("LootTableSeed") == 7L, chest.getTagCompound());
            net.minecraft.nbt.NBTTagCompound box;
            try {
                box = net.minecraft.nbt.JsonToNBT.getTagFromJson("{id:\"minecraft:chest\",CustomName:\"Box\",Lock:\"k\",Items:[{Slot:0b,id:\"minecraft:stone\",Count:2b,Damage:0s}]}");
            } catch (net.minecraft.nbt.NBTException e) {
                throw new IllegalStateException(e);
            }
            ItemStack named = with(f121, box, "minecraft:chest", "{\"function\":\"minecraft:copy_name\",\"source\":\"block_entity\"},"
                    + "{\"function\":\"minecraft:copy_custom_data\",\"source\":{\"type\":\"minecraft:context\",\"target\":\"block_entity\"},"
                    + "\"ops\":[{\"source\":\"Items[0]\",\"target\":\"bcst.first\",\"op\":\"replace\"},{\"source\":\"Lock\",\"target\":\"bcst.locks\",\"op\":\"append\"}]}");
            net.minecraft.nbt.NBTTagCompound nt = named.getTagCompound();
            check("loot: copy_name and copy_custom_data read the block entity", "Box".equals(named.getDisplayName()) && nt != null
                    && "minecraft:stone".equals(nt.getCompoundTag("bcst").getCompoundTag("first").getString("id"))
                    && nt.getCompoundTag("bcst").getTagList("locks", 8).tagCount() == 1, nt);
            ItemStack copied = with(f121, box, "minecraft:chest", "{\"function\":\"minecraft:copy_components\",\"source\":\"block_entity\","
                    + "\"include\":[\"minecraft:custom_name\",\"minecraft:container\"]}");
            net.minecraft.nbt.NBTTagCompound cbe = copied.getSubCompound("BlockEntityTag");
            check("loot: copy_components copies what it includes", "Box".equals(copied.getDisplayName()) && cbe != null
                    && cbe.getTagList("Items", 10).tagCount() == 1 && !cbe.hasKey("Lock"), copied.getTagCompound());
            ItemStack filled = one(ws, f121, "minecraft:white_shulker_box", "{\"function\":\"minecraft:set_contents\",\"component\":\"minecraft:container\","
                    + "\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:stone\",\"functions\":[{\"function\":\"minecraft:set_count\",\"count\":3}]},"
                    + "{\"type\":\"minecraft:item\",\"name\":\"minecraft:dirt\"}]},{\"function\":\"minecraft:modify_contents\",\"component\":\"minecraft:container\","
                    + "\"modifier\":{\"function\":\"minecraft:set_count\",\"count\":5}}");
            NBTTagListView items = new NBTTagListView(filled.getSubCompound("BlockEntityTag"));
            check("loot: set_contents and modify_contents fill a shulker box", items.size() == 2 && items.count(0) == 5 && items.count(1) == 5
                    && items.slot(1) == 1, filled.getTagCompound());
            List<ItemStack> gone = ModernLoot.roll(new JsonParser().parse(table("minecraft:dirt", "{\"function\":\"minecraft:discard\"}")).getAsJsonObject(),
                    new ModernLoot.Context(new Random(1), null, f121));
            check("loot: discard removes the item", gone.isEmpty(), gone);

            JsonParser jp = new JsonParser();
            net.minecraft.world.storage.loot.LootContext lightning = new net.minecraft.world.storage.loot.LootContext.Builder(ws)
                    .withDamageSource(net.minecraft.util.DamageSource.LIGHTNING_BOLT).build();
            ModernLoot.Context lc = new ModernLoot.Context(new Random(1), lightning, f121);
            check("loot: damage_source_properties reads damage tags and 1.13 flags",
                    ModernLoot.test(jp.parse("{\"condition\":\"minecraft:damage_source_properties\",\"predicate\":{\"tags\":[{\"id\":\"minecraft:is_lightning\",\"expected\":true},"
                            + "{\"id\":\"minecraft:is_fall\",\"expected\":false}]}}"), lc)
                    && !ModernLoot.test(jp.parse("{\"condition\":\"minecraft:damage_source_properties\",\"predicate\":{\"is_fire\":true}}"), lc)
                    && !ModernLoot.test(jp.parse("{\"condition\":\"minecraft:damage_source_properties\",\"predicate\":{\"is_lightning\":true}}"),
                            new ModernLoot.Context(new Random(1), null, f121)), "");
            net.minecraftforge.common.util.FakePlayer fake = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(ws);
            net.minecraft.scoreboard.Scoreboard board = ws.getScoreboard();
            net.minecraft.scoreboard.ScoreObjective obj = board.getObjective("bcst_score");
            if (obj == null) {
                obj = board.addScoreObjective("bcst_score", net.minecraft.scoreboard.IScoreCriteria.DUMMY);
            }
            board.getOrCreateScore(fake.getName(), obj).setScorePoints(4);
            ModernLoot.Context about = new ModernLoot.Context(new Random(1), null, f121).about(fake, ws, null);
            boolean scores = ModernLoot.test(jp.parse("{\"condition\":\"minecraft:entity_scores\",\"entity\":\"this\",\"scores\":{\"bcst_score\":{\"min\":3}}}"), about)
                    && !ModernLoot.test(jp.parse("{\"condition\":\"minecraft:entity_scores\",\"entity\":\"this\",\"scores\":{\"bcst_score\":5}}"), about)
                    && !ModernLoot.test(jp.parse("{\"condition\":\"minecraft:entity_scores\",\"entity\":\"this\",\"scores\":{\"bcst_none\":0}}"), about);
            board.removeObjective(obj);
            check("loot: entity_scores", scores, "");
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

    /** @return the trigger a one-criterion 1.21 advancement of today's trigger becomes */
    private static com.exiledradio.backportcore.advancement.ModernTrigger.Instance instance(String trigger, String conditions) {
        return com.exiledradio.backportcore.advancement.ModernTrigger.INSTANCE.deserializeInstance(new JsonParser().parse(
                "{\"trigger\":\"minecraft:" + trigger + "\",\"conditions\":" + conditions + ",\"format\":[48,0]}").getAsJsonObject(), null);
    }

    private static String criterionTrigger(String trigger, String conditions) {
        JsonObject adv = new JsonParser().parse("{\"criteria\":{\"c\":{\"trigger\":\"minecraft:" + trigger + "\",\"conditions\":" + conditions + "}}}").getAsJsonObject();
        JsonObject legacy = PackAdvancements.convert(adv, PackFormat.of(48), new ArrayList<String>());
        return legacy == null ? "null" : legacy.getAsJsonObject("criteria").getAsJsonObject("c").get("trigger").getAsString();
    }

    /** A shulker box's or chest item's slots, as 1.12.2 saves them. */
    private static final class NBTTagListView {
        private final net.minecraft.nbt.NBTTagList list;

        NBTTagListView(net.minecraft.nbt.NBTTagCompound be) {
            this.list = be == null ? new net.minecraft.nbt.NBTTagList() : be.getTagList("Items", 10);
        }

        int size() {
            return this.list.tagCount();
        }

        int count(int i) {
            return this.list.getCompoundTagAt(i).getByte("Count");
        }

        int slot(int i) {
            return this.list.getCompoundTagAt(i).getByte("Slot");
        }
    }

    /** {@link #one} with a broken block's block entity. */
    private static ItemStack with(PackFormat format, net.minecraft.nbt.NBTTagCompound blockEntity, String item, String functions) {
        List<ItemStack> got = ModernLoot.roll(new JsonParser().parse(table(item, functions)).getAsJsonObject(),
                new ModernLoot.Context(new Random(1), null, format).withBlockEntity(blockEntity));
        return got.size() == 1 ? got.get(0) : ItemStack.EMPTY;
    }

    private static String table(String item, String functions) {
        return "{\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"" + item + "\",\"functions\":[" + functions + "]}]}]}";
    }

    /** @return the one stack a one-entry table with these functions rolls, or EMPTY */
    private static ItemStack one(WorldServer ws, PackFormat format, String item, String functions) {
        List<ItemStack> got = ModernLoot.roll(new JsonParser().parse(table(item, functions)).getAsJsonObject(), new ModernLoot.Context(new Random(1), null, format));
        return got.size() == 1 ? got.get(0) : ItemStack.EMPTY;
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

    /** New in Town's portals are flowing water: {@code source} false. Every level is checked against 26.4's. */
    private static void fluids(net.minecraft.entity.player.EntityPlayer fake, JsonParser jp, PackFormat format) {
        net.minecraft.util.math.BlockPos at = new net.minecraft.util.math.BlockPos(fake);
        net.minecraft.block.state.IBlockState was = fake.world.getBlockState(at);
        StringBuilder wrong = new StringBuilder();
        for (int i = 0; i < 16; i++) {
            fake.world.setBlockState(at, net.minecraft.init.Blocks.WATER.getDefaultState().withProperty(net.minecraft.block.BlockLiquid.LEVEL, i), 2);
            int today = i == 0 || i > 7 ? 8 : 8 - i;
            String[] yes = {"\"source\":\"" + (i == 0) + "\"", "\"falling\":\"" + (i > 7) + "\"", "\"level\":\"" + today + "\"",
                    "\"level\":{\"min\":\"" + today + "\"},\"source\":\"" + (i == 0) + "\""};
            String[] no = {"\"source\":\"" + (i != 0) + "\"", "\"level\":\"" + (today % 8 + 1) + "\"", "\"lit\":\"true\""};
            for (String s : yes) {
                wrong.append(fluid(fake, jp, s, format) ? "" : i + " not " + s + "; ");
            }
            for (String s : no) {
                wrong.append(fluid(fake, jp, s, format) ? i + " is " + s + "; " : "");
            }
        }
        fake.world.setBlockState(at, was, 2);
        check("predicates: the state of the fluid where the player is", wrong.length() == 0 && !fluid(fake, jp, "\"source\":\"true\"", format), wrong);
    }

    private static boolean fluid(net.minecraft.entity.player.EntityPlayer fake, JsonParser jp, String state, PackFormat format) {
        return com.exiledradio.backportcore.predicate.ModernPredicates.entity(
                jp.parse("{\"location\":{\"fluid\":{\"fluids\":\"#minecraft:water\",\"state\":{" + state + "}}}}"), fake, null, format);
    }
}
