package com.exiledradio.backportcore.selftest.datapack;

import com.exiledradio.backportcore.catalog.Catalog;
import com.exiledradio.backportcore.catalog.Entry;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.PackFormats;
import com.exiledradio.backportcore.datapack.PackMeta;
import com.exiledradio.backportcore.datapack.PackReport;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.codec.DecodeException;
import com.exiledradio.backportcore.datapack.dump.Dumps;
import com.exiledradio.backportcore.presentation.GameVersion;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.tag.Tags;

import com.google.gson.JsonParser;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.FMLCommonHandler;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Data packs, phase 0 ({@code datapack/}): pack.mcmeta in its three shapes, overlays picked at the format Core claims,
 * a filter hiding a lower pack's file, the old {@code structures/} folder as an alias, switching packs off,
 * {@code /datapack}, the report, codec error paths and the format table. Group {@code datapacks}.
 *
 * <p>{@link #scheduleDump()}: every dump kind written, not empty, and the same when made twice. Group {@code dump}
 * ({@code -Pselftest=dump}).
 */
public final class DataPackTests {

    private static final String NS = "bcst_dp";

    private DataPackTests() {
    }

    private static File global() {
        return PackRepository.globalFolder();
    }

    private static File alias() {
        return DataPacks.dropInFolder();
    }

    private static void write(File f, String text) throws IOException {
        File dir = f.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) {
            throw new IOException("could not make " + dir);
        }
        Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    private static String tag(String... values) {
        StringBuilder sb = new StringBuilder("{\"values\":[");
        for (int i = 0; i < values.length; i++) {
            sb.append(i > 0 ? "," : "").append('"').append(values[i]).append('"');
        }
        return sb.append("]}").toString();
    }

    private static boolean globalStateExisted;

    private static File globalState() {
        return new File(global().getParentFile(), "datapacks.json");
    }

    public static void schedule() {
        then(1, "datapacks: setup", world -> {
            globalStateExisted = globalState().isFile();
            // A: format 15, two overlays (one for 1.12.2's format 3 only, one for 4 on), a recipe and a loot table.
            File a = new File(global(), "bcst_dp_a");
            write(new File(a, "pack.mcmeta"), "{\"pack\":{\"pack_format\":15,\"description\":\"A\"},\"overlays\":{\"entries\":["
                    + "{\"formats\":[3,3],\"directory\":\"ov_old\"},"
                    + "{\"formats\":{\"min_inclusive\":4,\"max_inclusive\":200},\"directory\":\"ov_new\"}]}}");
            write(new File(a, "data/" + NS + "/tags/item/a.json"), tag("minecraft:stone"));
            write(new File(a, "ov_new/data/" + NS + "/tags/item/a.json"), tag("minecraft:dirt"));
            write(new File(a, "ov_old/data/" + NS + "/tags/item/old.json"), tag("minecraft:gravel"));
            write(new File(a, "ov_new/data/" + NS + "/tags/item/new.json"), tag("minecraft:sand"));
            write(new File(a, "data/" + NS + "/tags/item/hidden_one.json"), tag("minecraft:clay"));
            write(new File(a, "data/" + NS + "/advancement/x.json"), "{\"criteria\":{}}");
            write(new File(a, "data/" + NS + "/function/f.mcfunction"), "say hi");
            write(new File(a, "data/" + NS + "/loot_table/y.json"), "{\"pools\":[]}");
            write(new File(a, "data/" + NS + "/worldgen/template_pool/order.json"), "{\"pack\":\"a\"}");
            // B: zipped inside one top folder, 1.21.9's min/max_format, a filter hiding A's hidden_* tags.
            File b = new File(global(), "bcst_dp_b.zip");
            try (ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(b))) {
                zip.putNextEntry(new ZipEntry("Inner/pack.mcmeta"));
                zip.write(("{\"pack\":{\"min_format\":[88,0],\"max_format\":[121,0],\"description\":{\"text\":\"B\"}},"
                        + "\"filter\":{\"block\":[{\"namespace\":\"" + NS + "\",\"path\":\"tags/item/hidden.*\"}]}}").getBytes(StandardCharsets.UTF_8));
                zip.putNextEntry(new ZipEntry("Inner/data/" + NS + "/tags/item/c.json"));
                zip.write(tag("minecraft:glass").getBytes(StandardCharsets.UTF_8));
                // The same file as A's: the later pack's is the one read.
                zip.putNextEntry(new ZipEntry("Inner/data/" + NS + "/worldgen/template_pool/order.json"));
                zip.write("{\"pack\":\"b\"}".getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            // A pack.mcmeta that does not read, and a pack in the old folder.
            write(new File(global(), "bcst_dp_bad/pack.mcmeta"), "{\"pack\":{\"pack_format\":\"x\"}}");
            write(new File(global(), "bcst_dp_bad/data/" + NS + "/tags/item/bad.json"), tag("minecraft:stone"));
            write(new File(alias(), "bcst_dp_alias/data/" + NS + "/tags/item/alias.json"), tag("minecraft:cobblestone"));
            // Phase 1: a 1.20 pack's tags name blocks and items as 1.20 does.
            File m = new File(global(), "bcst_dp_modern");
            write(new File(m, "pack.mcmeta"), "{\"pack\":{\"pack_format\":15}}");
            write(new File(m, "data/" + NS + "/tags/block/modern.json"), tag("minecraft:grass", "minecraft:stone", "minecraft:oak_planks", "minecraft:oak_log"));
            write(new File(m, "data/" + NS + "/tags/item/modern.json"), tag("minecraft:stone", "minecraft:oak_planks", "minecraft:white_wool"));
            // Phase 2: a 1.20 pack's loot tables (loot_tables/, 1.20's folder).
            File l = new File(global(), "bcst_dp_loot");
            write(new File(l, "pack.mcmeta"), "{\"pack\":{\"pack_format\":15}}");
            write(new File(l, "data/minecraft/loot_tables/chests/simple_dungeon.json"), "{\"pools\":[{\"rolls\":1,\"entries\":["
                    + "{\"type\":\"minecraft:item\",\"name\":\"minecraft:diamond\",\"functions\":[{\"function\":\"minecraft:set_count\",\"count\":5}]}]}]}");
            write(new File(l, "data/" + NS + "/loot_tables/modern.json"), "{\"pools\":["
                    // grass in a 1.20 pack is short grass: 1.12.2's tall grass, metadata 1
                    + "{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:grass\"}]},"
                    // an item no mod has drops out of the pool; alternatives takes the first child that holds
                    + "{\"rolls\":{\"type\":\"minecraft:uniform\",\"min\":3,\"max\":3},\"entries\":[{\"type\":\"minecraft:alternatives\",\"children\":["
                    + "{\"type\":\"minecraft:item\",\"name\":\"minecraft:no_such_item\"},"
                    + "{\"type\":\"minecraft:item\",\"name\":\"minecraft:oak_planks\",\"conditions\":[{\"condition\":\"minecraft:random_chance\",\"chance\":1.0}]}]}]},"
                    // a referenced table, and a set_name and enchant on a book
                    + "{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:loot_table\",\"name\":\"" + NS + ":sub\"}]}]}");
            write(new File(l, "data/" + NS + "/loot_tables/sub.json"), "{\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:book\","
                    + "\"functions\":[{\"function\":\"minecraft:enchant_randomly\",\"enchantments\":[\"minecraft:sharpness\"]},"
                    + "{\"function\":\"minecraft:set_name\",\"name\":\"{\\\"text\\\":\\\"Named\\\"}\"}]}]}]}");
            // Block drops: a 1.21 pack's stone drops a diamond, or itself with silk touch.
            write(new File(l, "data/minecraft/loot_tables/blocks/stone.json"), "{\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:alternatives\",\"children\":["
                    + "{\"type\":\"minecraft:item\",\"name\":\"minecraft:stone\",\"conditions\":[{\"condition\":\"minecraft:match_tool\",\"predicate\":"
                    + "{\"enchantments\":[{\"enchantment\":\"minecraft:silk_touch\",\"levels\":{\"min\":1}}]}}]},"
                    + "{\"type\":\"minecraft:item\",\"name\":\"minecraft:diamond\"}]}]}]}");
            // A world pack.
            File worldPack = new File(DimensionManager.getCurrentSaveRootDirectory(), "datapacks/bcst_world");
            write(new File(worldPack, "pack.mcmeta"), "{\"pack\":{\"pack_format\":48}}");
            // 1.21's loot_table folder, in the world's pack; the global pack's sub.json is under it.
            write(new File(worldPack, "data/" + NS + "/loot_table/sub.json"), "{\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:emerald\"}]}]}");
            write(new File(worldPack, "data/" + NS + "/worldgen/template_pool/p.json"), "{\"elements\":[]}");
            DataPacks.scanDropIns();
            Tags.filesChanged();
        });
        then(1, "datapacks: packs and formats", world -> {
            PackFormat claimed = PackFormats.claimed();
            check("datapacks: Core claims the newest backport's format", claimed.equals(PackFormats.of(com.exiledradio.backportcore.presentation.Presentation.installedNewest())), claimed);
            PackRepository.Pack a = PackRepository.find("global/bcst_dp_a");
            PackRepository.Pack b = PackRepository.find("global/bcst_dp_b.zip");
            PackRepository.Pack bad = PackRepository.find("global/bcst_dp_bad");
            PackRepository.Pack al = PackRepository.find("structures/bcst_dp_alias");
            if (!check("datapacks: all four drop-in packs found", a != null && b != null && bad != null && al != null, PackRepository.globalPacks())) {
                return;
            }
            check("datapacks: pack_format read", a.baseFormat().equals(PackFormat.of(15)), a.baseFormat());
            check("datapacks: min_format [88,0] read", b.baseFormat().equals(new PackFormat(88, 0)) && !b.formatGuessed(), b.baseFormat());
            check("datapacks: zip with one top folder", "Inner/".equals(b.base), b.base);
            check("datapacks: description component", "B".equals(b.meta.descriptionText()), b.meta.descriptionText());
            check("datapacks: bad pack.mcmeta names its path", bad.metaProblem != null && bad.metaProblem.startsWith("pack.pack_format"), bad.metaProblem);
            check("datapacks: bad pack's format guessed", bad.formatGuessed(), bad.baseFormat());
            boolean oldOn = PackFormat.of(3).equals(claimed);
            check("datapacks: overlays picked at the claimed format", a.overlays().size() == 1
                    && a.overlays().get(0).directory.equals(oldOn ? "ov_old" : "ov_new"), a.overlays() + " at " + claimed);
            Map<ResourceLocation, String> tags = DataPacks.list("tags/item", ".json");
            check("datapacks: overlay file read", tags.containsKey(new ResourceLocation(NS, oldOn ? "old" : "new")) && !tags.containsKey(new ResourceLocation(NS, oldOn ? "new" : "old")), tags.keySet());
            net.minecraft.item.Item stone = net.minecraft.item.Item.getItemFromBlock(net.minecraft.init.Blocks.STONE);
            net.minecraft.item.Item dirt = net.minecraft.item.Item.getItemFromBlock(net.minecraft.init.Blocks.DIRT);
            boolean hasStone = Tags.item(NS + ":a").contains(stone);
            boolean hasDirt = Tags.item(NS + ":a").contains(dirt);
            check("datapacks: an applied overlay's file replaces the base's", oldOn ? hasStone && !hasDirt : hasDirt && !hasStone,
                    Tags.item(NS + ":a").values());
            check("datapacks: filter hides a lower pack's file", !tags.containsKey(new ResourceLocation(NS, "hidden_one")), tags.keySet());
            check("datapacks: filter hides it from open() too", !DataPacks.exists("data/" + NS + "/tags/item/hidden_one.json"));
            com.google.gson.JsonElement both = DataPacks.json("data/" + NS + "/worldgen/template_pool/order.json");
            check("datapacks: of two packs' copies of a file the later pack's is read", both != null && "b".equals(both.getAsJsonObject().get("pack").getAsString()), both);
            check("datapacks: zipped pack's file read", tags.containsKey(new ResourceLocation(NS, "c")), tags.keySet());
            check("datapacks: structures/ still read", tags.containsKey(new ResourceLocation(NS, "alias")), tags.keySet());
            net.minecraft.block.Block tall = net.minecraft.init.Blocks.TALLGRASS;
            com.exiledradio.backportcore.tag.BlockTag mb = Tags.block(NS + ":modern");
            check("datapacks: a 1.20 pack's grass is short grass, not the grass block",
                    mb.contains(tall, 1) && !mb.contains(net.minecraft.init.Blocks.GRASS), mb.values() + " missing " + mb.missing());
            check("datapacks: a 1.20 pack's stone is not granite", mb.contains(net.minecraft.init.Blocks.STONE, 0)
                    && !mb.contains(net.minecraft.init.Blocks.STONE, 1), "");
            check("datapacks: a 1.20 pack's oak planks and every oak log axis", mb.contains(net.minecraft.init.Blocks.PLANKS, 0)
                    && !mb.contains(net.minecraft.init.Blocks.PLANKS, 1) && mb.contains(net.minecraft.init.Blocks.LOG, 0)
                    && mb.contains(net.minecraft.init.Blocks.LOG, 4) && mb.contains(net.minecraft.init.Blocks.LOG, 8), "");
            com.exiledradio.backportcore.tag.ItemTag mi = Tags.item(NS + ":modern");
            check("datapacks: a 1.20 pack's items", mi.contains(new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.STONE, 1, 0))
                    && !mi.contains(new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.STONE, 1, 1))
                    && mi.contains(new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.WOOL, 1, 0))
                    && !mi.contains(new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.WOOL, 1, 14)), mi.stacks() + " missing " + mi.missing());
            check("datapacks: world pack found, on", PackRepository.find("file/bcst_world") != null && PackRepository.find("file/bcst_world").enabled(), PackRepository.worldPacks());
            check("datapacks: format table", PackFormats.of(GameVersion.parse("1.20.1")).equals(PackFormat.of(15))
                    && PackFormats.of(GameVersion.parse("1.21.11")).equals(new PackFormat(94, 1))
                    && PackFormats.of(GameVersion.parse("26.3")).equals(new PackFormat(121, 0))
                    && PackFormats.of(GameVersion.BASE).equals(PackFormat.of(3))
                    && PackFormats.of(GameVersion.parse("1.16.1")).equals(PackFormat.of(5)), PackFormats.of(GameVersion.parse("1.21.11")));
            try {
                PackMeta.CODEC.decode(new JsonParser().parse("{\"pack\":{\"pack_format\":15},\"overlays\":{\"entries\":[{\"formats\":[1,2]}]}}"), "");
                check("datapacks: codec error path", false, "no error");
            } catch (DecodeException e) {
                check("datapacks: codec error path", "overlays.entries[0].directory".equals(e.path()), e.getMessage());
            }
        });
        then(1, "datapacks: switching off", world -> {
            PackRepository.Pack a = PackRepository.find("global/bcst_dp_a");
            PackRepository.setEnabled(a, false);
            DataPacks.scanDropIns();
            Tags.filesChanged();
            Map<ResourceLocation, String> tags = DataPacks.list("tags/item", ".json");
            check("datapacks: a pack switched off is not read", !tags.containsKey(new ResourceLocation(NS, "a")), tags.keySet());
            check("datapacks: and stays off after a reload", !PackRepository.find("global/bcst_dp_a").enabled());
            PackRepository.Pack mod = PackRepository.modPacks().isEmpty() ? null : PackRepository.modPacks().get(0);
            check("datapacks: a mod's data cannot be switched off", mod == null || !PackRepository.setEnabled(mod, false), mod);
            PackRepository.setEnabled(PackRepository.find("global/bcst_dp_a"), true);
            DataPacks.scanDropIns();
            check("datapacks: back on", DataPacks.list("tags/item", ".json").containsKey(new ResourceLocation(NS, "a")));
        });
        then(1, "datapacks: command and report", world -> {
            MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
            int r = server.getCommandManager().executeCommand(server, "datapack disable file/bcst_world");
            check("datapacks: /datapack disable", r > 0 && !PackRepository.find("file/bcst_world").enabled(), r);
            File state = new File(DimensionManager.getCurrentSaveRootDirectory(), "backportcore/datapacks.json");
            check("datapacks: world state saved", state.isFile() && new String(Files.readAllBytes(state.toPath()), StandardCharsets.UTF_8).contains("file/bcst_world"));
            r = server.getCommandManager().executeCommand(server, "datapack enable bcst_world");
            check("datapacks: /datapack enable by bare name", r > 0 && PackRepository.find("file/bcst_world").enabled(), r);
            r = server.getCommandManager().executeCommand(server, "datapack list");
            check("datapacks: /datapack list", r > 0, r);
            r = server.getCommandManager().executeCommand(server, "datapack report global/bcst_dp_a");
            File report = new File(server.getDataDirectory(), "backportcore/datapack-report.txt");
            String text = report.isFile() ? new String(Files.readAllBytes(report.toPath()), StandardCharsets.UTF_8) : "";
            check("datapacks: /datapack report written", r > 0 && text.contains("global/bcst_dp_a"), report);
            check("datapacks: report counts functions as read", !text.contains("not read yet: data/" + NS + "/function/f.mcfunction"), "");
            check("datapacks: report reads advancements", text.contains("read: data/" + NS + "/advancement/x.json"), "");
            check("datapacks: report marks hidden files", text.contains("hidden by a filter: data/" + NS + "/tags/item/hidden_one.json"), "");
            check("datapacks: report reads world template pools", text.contains("read: data/" + NS + "/worldgen/template_pool/p.json"), "");
            PackReport rep = PackReport.of(PackRepository.all());
            PackReport.Entry bad = rep.entry(PackRepository.find("global/bcst_dp_bad"));
            check("datapacks: report notes a bad pack.mcmeta", bad != null && bad.notes.get(0).startsWith("pack.mcmeta does not read"), bad == null ? null : bad.notes);
        });
        then(1, "datapacks: pack loot tables", world -> {
            com.exiledradio.backportcore.loot.PackLootTables.Found modern = com.exiledradio.backportcore.loot.PackLootTables.find(NS + ":modern");
            if (!check("datapacks: pack loot table found", modern != null && PackFormat.of(15).equals(modern.format), modern == null ? null : modern.path)) {
                return;
            }
            WorldServer ws = (WorldServer) world;
            net.minecraft.world.storage.loot.LootContext lctx = new net.minecraft.world.storage.loot.LootContext.Builder(ws).build();
            List<net.minecraft.item.ItemStack> got = com.exiledradio.backportcore.loot.ModernLoot.roll(modern.json,
                    new com.exiledradio.backportcore.loot.ModernLoot.Context(new java.util.Random(1), lctx, modern.format));
            StringBuilder seen = new StringBuilder();
            int planks = 0;
            boolean grass = false;
            boolean book = false;
            for (net.minecraft.item.ItemStack s : got) {
                seen.append(s).append(s.hasDisplayName() ? "(" + s.getDisplayName() + ")" : "").append(' ');
                grass |= s.getItem() == net.minecraft.item.Item.getItemFromBlock(net.minecraft.init.Blocks.TALLGRASS) && s.getMetadata() == 1;
                if (s.getItem() == net.minecraft.item.Item.getItemFromBlock(net.minecraft.init.Blocks.PLANKS) && s.getMetadata() == 0) {
                    planks += s.getCount();
                }
                book |= s.getItem() == net.minecraft.init.Items.ENCHANTED_BOOK && "Named".equals(s.getDisplayName());
            }
            check("datapacks: loot grass is a 1.20 pack's short grass", grass, seen);
            check("datapacks: loot alternatives skip a missing item, uniform rolls", planks == 3, seen);
            check("datapacks: a world pack's table is above a global pack's", seen.indexOf("emerald") >= 0 && !book, seen);
            com.exiledradio.backportcore.loot.PackLootTables.Found worldSub = com.exiledradio.backportcore.loot.PackLootTables.find(NS + ":sub");
            check("datapacks: world pack table read at its format", worldSub != null && PackFormat.of(48).equals(worldSub.format), worldSub == null ? null : worldSub.path);
            ws.getLootTableManager().reloadLootTables();
            List<String> warned = java.util.Collections.synchronizedList(new java.util.ArrayList<String>());
            org.apache.logging.log4j.core.appender.AbstractAppender missing = new org.apache.logging.log4j.core.appender.AbstractAppender("bcst_loot_warnings", null, null) {
                @Override
                public void append(org.apache.logging.log4j.core.LogEvent event) {
                    String text = event.getMessage().getFormattedMessage();
                    if (text.contains("Couldn't find resource table")) {
                        warned.add(text);
                    }
                }
            };
            missing.start();
            org.apache.logging.log4j.core.Logger root = (org.apache.logging.log4j.core.Logger) org.apache.logging.log4j.LogManager.getRootLogger();
            root.addAppender(missing);
            try {
                ws.getLootTableManager().getLootTableFromLocation(new ResourceLocation(NS, "modern"));
                ws.getLootTableManager().getLootTableFromLocation(new ResourceLocation(NS, "sub"));
                ws.getLootTableManager().getLootTableFromLocation(new ResourceLocation(NS, "nobody_has_this"));
            } finally {
                root.removeAppender(missing);
            }
            check("datapacks: no warning for a pack's loot table, one for a table nobody has", warned.size() == 1 && warned.get(0).endsWith(NS + ":nobody_has_this"), warned);
            net.minecraft.world.storage.loot.LootTable dungeon = ws.getLootTableManager().getLootTableFromLocation(
                    net.minecraft.world.storage.loot.LootTableList.CHESTS_SIMPLE_DUNGEON);
            List<net.minecraft.item.ItemStack> chest = dungeon.generateLootForPools(new java.util.Random(2), lctx);
            // P142: an id 1.12.2 has no file for.
            net.minecraft.world.storage.loot.LootTable mine = ws.getLootTableManager().getLootTableFromLocation(new ResourceLocation(NS, "modern"));
            check("datapacks: a pack table 1.12.2 has no file for loads (P142)", mine != net.minecraft.world.storage.loot.LootTable.EMPTY_LOOT_TABLE
                    && !mine.generateLootForPools(new java.util.Random(3), lctx).isEmpty(), com.exiledradio.backportcore.asm.Asm.state("P142"));
            // Block drops.
            net.minecraft.util.math.BlockPos pos = new net.minecraft.util.math.BlockPos(0, 250, 0);
            net.minecraftforge.common.util.FakePlayer fake = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(ws);
            fake.setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND, new net.minecraft.item.ItemStack(net.minecraft.init.Items.DIAMOND_PICKAXE));
            net.minecraft.util.NonNullList<net.minecraft.item.ItemStack> drops = net.minecraft.util.NonNullList.create();
            drops.add(new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.COBBLESTONE));
            net.minecraftforge.event.ForgeEventFactory.fireBlockHarvesting(drops, ws, pos, net.minecraft.init.Blocks.STONE.getDefaultState(), 0, 1.0F, false, fake);
            check("datapacks: a pack's block table gives stone's drops", drops.size() == 1 && drops.get(0).getItem() == net.minecraft.init.Items.DIAMOND, drops);
            net.minecraft.item.ItemStack silk = new net.minecraft.item.ItemStack(net.minecraft.init.Items.DIAMOND_PICKAXE);
            silk.addEnchantment(net.minecraft.init.Enchantments.SILK_TOUCH, 1);
            fake.setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND, silk);
            drops.clear();
            net.minecraftforge.event.ForgeEventFactory.fireBlockHarvesting(drops, ws, pos, net.minecraft.init.Blocks.STONE.getDefaultState(), 0, 1.0F, true, fake);
            check("datapacks: match_tool silk touch in a block table", drops.size() == 1 && drops.get(0).getItem() == net.minecraft.item.Item.getItemFromBlock(net.minecraft.init.Blocks.STONE), drops);
            drops.clear();
            drops.add(new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.DIRT));
            net.minecraftforge.event.ForgeEventFactory.fireBlockHarvesting(drops, ws, pos, net.minecraft.init.Blocks.DIRT.getDefaultState(), 0, 1.0F, false, fake);
            check("datapacks: a block no pack names drops as before", drops.size() == 1 && drops.get(0).getItem() == net.minecraft.item.Item.getItemFromBlock(net.minecraft.init.Blocks.DIRT), drops);
            fake.setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND, net.minecraft.item.ItemStack.EMPTY);
            check("datapacks: a pack replaces 1.12.2's dungeon chest", chest.size() >= 1 && chest.get(0).getItem() == net.minecraft.init.Items.DIAMOND
                    && chest.get(0).getCount() == 5, chest);

            // A mod's own tables and functions (Tricky Trials' trial tables).
            net.minecraft.item.ItemStack grown = com.exiledradio.backportcore.loot.ModernLoot.modify(new com.google.gson.JsonParser().parse("[{\"function\":\"minecraft:set_count\",\"count\":0},"
                    + "{\"function\":\"minecraft:set_name\",\"name\":\"Kept\"},{\"function\":\"minecraft:set_count\",\"count\":3,\"add\":true}]"),
                    new net.minecraft.item.ItemStack(net.minecraft.init.Items.DIAMOND), ws, null, null, null);
            check("loot: a count of none so far can still grow, and keeps its name", grown.getCount() == 3
                    && grown.getItem() == net.minecraft.init.Items.DIAMOND && "Kept".equals(grown.getDisplayName()), grown);
            com.exiledradio.backportcore.loot.ModernLoot.registerTableSource(id -> "bcst:own".equals(id) ? new com.google.gson.JsonParser().parse(
                    "{\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:arrow\",\"functions\":["
                    + "{\"function\":\"minecraft:set_count\",\"count\":80},{\"function\":\"minecraft:set_potion\",\"id\":\"minecraft:strong_slowness\"},"
                    + "{\"function\":\"bcst:mark\"}]}]}]}") : null);
            com.exiledradio.backportcore.loot.ModernLoot.registerFunction("bcst:mark", (fn, stack, ctx) -> {
                stack.setStackDisplayName("marked");
                return stack;
            });
            List<net.minecraft.item.ItemStack> own = com.exiledradio.backportcore.loot.ModernLoot.roll(ws, "bcst:own", new java.util.Random(1), 0.0F);
            check("datapacks: a mod's table source and function, split stacks, arrow made tipped", own.size() == 2
                    && own.get(0).getItem() == net.minecraft.init.Items.TIPPED_ARROW && own.get(0).getCount() == 64
                    && "marked".equals(own.get(0).getDisplayName())
                    && !net.minecraft.potion.PotionUtils.getEffectsFromStack(own.get(0)).isEmpty(), own + " " + (own.isEmpty() ? "" : own.get(0).getDisplayName() + " " + own.get(0).getTagCompound()));
            List<net.minecraft.item.ItemStack> fallback = com.exiledradio.backportcore.loot.ModernLoot.roll(ws, "minecraft:chests/simple_dungeon", new java.util.Random(1), 0.0F);
            com.exiledradio.backportcore.loot.ModernLoot.registerFunction("bcst:mark", (fn, stack, ctx) -> com.exiledradio.backportcore.loot.ModernLoot.PASS);
            List<net.minecraft.item.ItemStack> passed = com.exiledradio.backportcore.loot.ModernLoot.roll(ws, "bcst:own", new java.util.Random(1), 0.0F);
            check("datapacks: a function that passes leaves it to the one before", !passed.isEmpty() && "marked".equals(passed.get(0).getDisplayName()), passed);
            List<net.minecraft.item.ItemStack> map = com.exiledradio.backportcore.loot.ModernLoot.roll(new com.google.gson.JsonParser().parse(
                    "{\"pools\":[{\"rolls\":1,\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:map\",\"modifier\":"
                    + "{\"type\":\"minecraft:exploration_map\",\"destination\":\"#minecraft:on_ocean_explorer_maps\",\"decoration\":\"monument\"},"
                    + "\"condition\":{\"type\":\"minecraft:random_chance\",\"chance\":1.0}}]}]}").getAsJsonObject(),
                    new com.exiledradio.backportcore.loot.ModernLoot.Context(new java.util.Random(1), new net.minecraft.world.storage.loot.LootContext.Builder(ws).build(), null).at(new net.minecraft.util.math.BlockPos(0, 64, 0)));
            check("datapacks: 26.3 modifier and condition keys, ocean explorer map", map.size() == 1
                    && (map.get(0).getItem() == net.minecraft.init.Items.FILLED_MAP || ws.findNearestStructure("Monument", new net.minecraft.util.math.BlockPos(0, 64, 0), true) == null), map);
            check("datapacks: roll by id reads a pack table first", fallback.size() >= 1 && fallback.get(0).getItem() == net.minecraft.init.Items.DIAMOND, fallback);
        });
        then(1, "datapacks: cleanup", world -> {
            deleteTree(new File(global(), "bcst_dp_a"));
            deleteTree(new File(global(), "bcst_dp_b.zip"));
            deleteTree(new File(global(), "bcst_dp_bad"));
            deleteTree(new File(global(), "bcst_dp_modern"));
            deleteTree(new File(global(), "bcst_dp_loot"));
            deleteTree(new File(alias(), "bcst_dp_alias"));
            deleteTree(new File(DimensionManager.getCurrentSaveRootDirectory(), "datapacks/bcst_world"));
            deleteTree(new File(DimensionManager.getCurrentSaveRootDirectory(), "backportcore/datapacks.json"));
            if (!globalStateExisted) {
                deleteTree(globalState());
            }
            DataPacks.scanDropIns();
            Tags.filesChanged();
            world.getLootTableManager().reloadLootTables();
            check("datapacks: cleaned up", PackRepository.find("global/bcst_dp_a") == null);
        });
    }

    public static void scheduleDump() {
        then(1, "dump: every kind", world -> {
            MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
            for (String kind : Dumps.KINDS) {
                File f = Dumps.write(server, kind);
                List<String> lines = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
                check("dump: " + kind + " written", lines.size() > 1, lines.size() + " lines in " + f);
                List<String> again = Dumps.lines(server, kind);
                int diff = -1;
                for (int i = 0; i < Math.max(lines.size(), again.size()); i++) {
                    if (i >= lines.size() || i >= again.size() || !lines.get(i).equals(again.get(i))) {
                        diff = i;
                        break;
                    }
                }
                check("dump: " + kind + " the same twice", diff < 0, diff < 0 ? "" : "first difference at line " + (diff + 1)
                        + ": " + (diff < lines.size() ? lines.get(diff) : "(end)") + " / " + (diff < again.size() ? again.get(diff) : "(end)"));
            }
            List<String> recipes = Dumps.lines(server, "recipes");
            check("dump: recipes hold vanilla's", recipes.stream().anyMatch(l -> l.startsWith("minecraft:crafting_table |")), "");
            check("dump: smelting listed", recipes.stream().anyMatch(l -> l.startsWith("minecraft:iron_ore@* -> minecraft:iron_ingot@0")), "");
            List<String> loot = Dumps.lines(server, "loot");
            check("dump: loot holds the dungeon chest with rolls", loot.contains("== minecraft:chests/simple_dungeon") && loot.stream().anyMatch(l -> l.startsWith("  minecraft:saddle@0 ")), "");
            Set<String> blockTags = Tags.ids(com.exiledradio.backportcore.tag.TagRegistry.BLOCK);
            check("dump: tags listed", Dumps.lines(server, "tags").size() > blockTags.size(), blockTags.size());
            check("dump: advancements listed", Dumps.lines(server, "advancements").stream().anyMatch(l -> l.startsWith("minecraft:story/root |")), "");
        });
        then(1, "catalog: lookups", world -> {
            check("catalog: versions loaded", Catalog.versions().size() == 25, Catalog.versions().size());
            check("catalog: blocks and items loaded", Catalog.blocks().size() > 1200 && Catalog.items().size() > 1600,
                    Catalog.blocks().size() + " blocks, " + Catalog.items().size() + " items");
            Entry cherry = Catalog.block("cherry_planks");
            check("catalog: cherry planks owned by T&T", cherry != null && cherry.owner().equals("trailsandtalesbackport"),
                    cherry == null ? "missing" : cherry.owner());
            Entry stone = Catalog.block("minecraft:stone");
            check("catalog: stone is a cube with 1.12.2's stone", stone != null && stone.shape().equals("cube")
                    && stone.legacy().equals("minecraft:stone[variant=stone]"), stone == null ? "missing" : stone.row());
            check("catalog: 1.20 pack format", Catalog.versionOf(PackFormat.of(15)).text.equals("1.20"), Catalog.versionOf(PackFormat.of(15)).text);
            Entry grass = Catalog.at(PackFormat.of(15)).block("minecraft:grass");
            check("catalog: a 1.20 pack's grass is short_grass", grass != null && grass.id.equals("minecraft:short_grass"),
                    grass == null ? "missing" : grass.id);
            Entry oldGrass = Catalog.at(PackFormat.of(48)).block("minecraft:grass");
            check("catalog: a 1.21 pack has no grass block", oldGrass == null, oldGrass == null ? "" : oldGrass.id);
            check("catalog: 1.16 logs tag holds oak_log", Catalog.at(PackFormat.of(5)).tag("block", "minecraft:logs").contains("minecraft:oak_log"), "");
            check("catalog: dump lists every row", Dumps.lines(FMLCommonHandler.instance().getMinecraftServerInstance(), "catalog").size()
                    == Catalog.versions().size() + Catalog.blocks().size() + Catalog.items().size() + Catalog.renames().size(), "");
        });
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
