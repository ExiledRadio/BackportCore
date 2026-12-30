package com.exiledradio.backportcore.selftest.datapack;

import com.exiledradio.backportcore.datapack.NewWorldPacks;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.WorldPacks;
import com.exiledradio.backportcore.locate.StructureLocate;
import com.exiledradio.backportcore.selftest.SelfTestMod;
import com.exiledradio.backportcore.selftest.SelfTestRunner;
import com.exiledradio.backportcore.selftest.mcfunction.FunctionPackTests;
import com.exiledradio.backportcore.structure.DataStructures;
import com.exiledradio.backportcore.supply.SuppliedBlocks;
import com.exiledradio.backportcore.tag.Tags;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.network.rcon.IServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraftforge.fml.common.FMLCommonHandler;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Create New World's data packs ({@link NewWorldPacks}), in two parts. The choice and its files in scratch folders:
 * selecting, order, what is no pack, unpacking a zip, cancel, a copy that fails, Re-Create. Runs in every suite.
 *
 * <p>Group {@code packscreen}, in a world folder that does not exist yet, also does what the Create button does to the
 * test server's own world before it first loads: a world pack (a zip, with a structure, recipe, loot table, function,
 * advancement and tag), two global packs left on and off. Then the world that came of it is looked at, its first
 * chunks included, and what a turned-off pack did at startup is checked to come back when the world closes.
 */
public final class NewWorldPacksTests {

    private static final String ON = "bcst_ps_on";
    private static final String OFF = "bcst_ps_off";
    /** As long as the template files' own namespace, which it takes the place of. */
    private static final String NS = "bcst_worldp";
    private static final String ZIP = "bcst_ps_world.zip";
    private static final String IN_WORLD = "file/bcst_ps_world";
    private static final ResourceLocation LADDER = new ResourceLocation("minecraft", "ladder");
    private static final ResourceLocation OFF_NEW = new ResourceLocation("bcst_ps", "off_new");
    private static final ResourceLocation ON_NEW = new ResourceLocation("bcst_ps", "on_new");
    private static final ResourceLocation WORLD_NEW = new ResourceLocation("bcst_ps", "world_new");
    private static final ResourceLocation DROPIN_SET = new ResourceLocation("bcst_dropin", "towers");
    private static final ResourceLocation WORLD_SET = new ResourceLocation(NS, "towers");

    private static boolean applied;
    private static boolean reopened;
    private static IRecipe packLadder;

    private NewWorldPacksTests() {
    }

    static boolean wanted() {
        return Arrays.asList(System.getProperty("backportcore.selftest.only", "").split(",")).contains("packscreen");
    }

    private static void write(File f, String text) throws IOException {
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    private static void delete(File f) {
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) {
                delete(c);
            }
        }
        f.delete();
    }

    private static String shapeless(String result, String... in) {
        StringBuilder sb = new StringBuilder("{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[");
        for (int i = 0; i < in.length; i++) {
            sb.append(i == 0 ? "\"" : ",\"").append(in[i]).append('"');
        }
        return sb + "],\"result\":{\"id\":\"" + result + "\"}}";
    }

    /** Before Core reads the global packs. */
    public static void preInit() {
        File on = new File(PackRepository.globalFolder(), ON);
        File off = new File(PackRepository.globalFolder(), OFF);
        delete(on);
        delete(off);
        if (!wanted()) {
            return;
        }
        try {
            write(new File(on, "pack.mcmeta"), "{\"pack\":{\"pack_format\":61,\"description\":\"on\"}}");
            write(new File(on, "data/bcst_ps/recipe/on_new.json"), shapeless("minecraft:emerald", "minecraft:dirt", "minecraft:sand"));
            write(new File(off, "pack.mcmeta"), "{\"pack\":{\"pack_format\":61,\"description\":\"off\"}}");
            write(new File(off, "data/bcst_ps/recipe/off_new.json"), shapeless("minecraft:emerald", "minecraft:dirt", "minecraft:gravel"));
            write(new File(off, "data/minecraft/recipe/ladder.json"), shapeless("minecraft:ladder", "minecraft:stick", "minecraft:dirt"));
            write(new File(off, "data/bcst_ps/recipe/off_smelt.json"), "{\"type\":\"minecraft:smelting\","
                    + "\"ingredient\":\"minecraft:soul_sand\",\"result\":{\"id\":\"minecraft:emerald\"}}");
            write(new File(off, "data/bcst_ps/tags/item/off.json"), "{\"values\":[\"minecraft:dirt\"]}");
        } catch (IOException e) {
            SelfTestRunner.fail("packscreen: the global packs written", e);
        }
    }

    /**
     * Before the registry events: the block of the world's structure is not one Core supplies from startup. An earlier run
     * of another group in this folder (supplied) may have listed it, and a listed block stays for good.
     */
    public static void unlistBlock() {
        File list = SuppliedBlocks.listFile();
        if (!wanted() || !list.isFile()) {
            return;
        }
        try {
            List<String> names = new ArrayList<String>(Files.readAllLines(list.toPath(), StandardCharsets.UTF_8));
            if (names.remove(WorldContentTests.BLOCK)) {
                Files.write(list.toPath(), names, StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            SelfTestRunner.fail("packscreen: its block off the list", e);
        }
    }

    private static byte[] bytes(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    /** The drop-in test tower under this test's namespace, close together in every overworld biome, and the rest. */
    public static File worldZip(File folder) throws IOException {
        Map<String, byte[]> files = new LinkedHashMap<String, byte[]>();
        String res = "/assets/" + SelfTestMod.MOD_ID + "/dropin/dropin_folder/data/bcst_dropin/";
        for (String f : new String[] {"structure/tiny/base.nbt", "structure/tiny/middle.nbt", "structures/tiny/top.nbt",
                "worldgen/template_pool/tiny/base.json", "worldgen/template_pool/tiny/middle.json", "worldgen/template_pool/tiny/top.json"}) {
            try (InputStream raw = NewWorldPacksTests.class.getResourceAsStream(res + f)) {
                boolean nbt = f.endsWith(".nbt");
                byte[] b = bytes(nbt ? new GZIPInputStream(raw) : raw);
                b = new String(b, StandardCharsets.ISO_8859_1).replace("bcst_dropin", NS)
                        // A block of 1.21 in the structure: as long a name.
                        .replace("minecraft:emerald_block", "minecraft:polished_tuff").getBytes(StandardCharsets.ISO_8859_1);
                if (nbt) {
                    ByteArrayOutputStream packed = new ByteArrayOutputStream();
                    try (OutputStream gz = new GZIPOutputStream(packed)) {
                        gz.write(b);
                    }
                    b = packed.toByteArray();
                }
                files.put("data/" + NS + "/" + f, b);
            }
        }
        Map<String, String> text = new LinkedHashMap<String, String>();
        text.put("pack.mcmeta", "{\"pack\":{\"pack_format\":61,\"description\":\"world\"}}");
        text.put("data/" + NS + "/worldgen/structure/tower.json", "{\"type\":\"minecraft:jigsaw\",\"biomes\":\"#minecraft:is_overworld\","
                + "\"max_distance_from_center\":32,\"project_start_to_heightmap\":\"WORLD_SURFACE_WG\",\"size\":3,\"spawn_overrides\":{},"
                + "\"start_height\":{\"absolute\":0},\"start_pool\":\"" + NS + ":tiny/base\",\"step\":\"surface_structures\",\"use_expansion_hack\":false}");
        text.put("data/" + NS + "/worldgen/structure_set/towers.json", "{\"placement\":{\"type\":\"minecraft:random_spread\",\"salt\":77,"
                + "\"separation\":1,\"spacing\":3},\"structures\":[{\"structure\":\"" + NS + ":tower\",\"weight\":1}]}");
        text.put("data/bcst_ps/recipe/world_new.json", shapeless("minecraft:emerald", "minecraft:dirt", "minecraft:clay_ball"));
        text.put("data/bcst_ps/recipe/world_cut.json", "{\"type\":\"minecraft:stonecutting\",\"ingredient\":\"minecraft:stone\","
                + "\"result\":{\"id\":\"minecraft:stone_bricks\",\"count\":4}}");
        text.put("data/bcst_ps/tags/item/world.json", "{\"values\":[\"minecraft:dirt\"]}");
        text.put("data/minecraft/loot_table/chests/simple_dungeon.json", "{\"type\":\"minecraft:chest\",\"pools\":[{\"rolls\":1,"
                + "\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:nether_star\"}]}]}");
        text.put("data/minecraft/tags/function/load.json", "{\"values\":[\"bcst_ps:load\"]}");
        text.put("data/bcst_ps/function/load.mcfunction", "scoreboard objectives add bcst_ps dummy\nscoreboard players set #loaded bcst_ps 1\n");
        text.put("data/bcst_ps/advancement/root.json", "{\"criteria\":{\"never\":{\"trigger\":\"minecraft:impossible\"}}}");
        WorldContentTests.files(text);
        for (Map.Entry<String, String> e : text.entrySet()) {
            files.put(e.getKey(), e.getValue().getBytes(StandardCharsets.UTF_8));
        }
        folder.mkdirs();
        File zip = new File(folder, ZIP);
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(zip))) {
            for (Map.Entry<String, byte[]> e : files.entrySet()) {
                out.putNextEntry(new ZipEntry(e.getKey()));
                out.write(e.getValue());
                out.closeEntry();
            }
        }
        return zip;
    }

    /** What the Create button does, to the test server's world before it first loads. */
    public static void init() {
        if (!wanted() || !FMLCommonHandler.instance().getSide().isServer()) {
            return;
        }
        WorldContentTests.before();
        File world = worldFolder();
        if (numbers().isFile()) {
            // The same world in a new game (a second run with the same level-name).
            reopened = true;
            return;
        }
        if (!check("packscreen: the test server's world is new", !world.exists(), world.getAbsolutePath())) {
            return;
        }
        File scratch = new File("packscreen_scratch");
        try {
            NewWorldPacks packs = new NewWorldPacks();
            packs.add(worldZip(scratch));
            packs.rescan();
            PackRepository.Pack own = packs.find("file/" + ZIP);
            if (check("packscreen: the zip is available", own != null && packs.available().contains(own), packs.available())) {
                packs.select(own);
            }
            packs.unselect(packs.find("global/" + OFF));
            packs.unselect(packs.find("structures/selftest_folder"));
            packs.apply(world);
            packs.close();
            applied = true;
        } catch (Exception e) {
            SelfTestRunner.fail("packscreen: applied to the new world", e);
        } finally {
            delete(scratch);
        }
        packLadder = CraftingManager.getRecipe(LADDER);
    }

    private static List<String> strings(File json, String key) throws IOException {
        JsonObject o = new JsonParser().parse(new String(Files.readAllBytes(json.toPath()), StandardCharsets.UTF_8)).getAsJsonObject();
        List<String> out = new ArrayList<String>();
        for (JsonElement e : o.has(key) ? o.getAsJsonArray(key) : new JsonArray()) {
            out.add(e.getAsString());
        }
        return out;
    }

    private static List<String> ids(List<PackRepository.Pack> packs, String prefix) {
        List<String> out = new ArrayList<String>();
        for (PackRepository.Pack p : packs) {
            if (p.id.startsWith(prefix)) {
                out.add(p.id);
            }
        }
        return out;
    }

    public static File pack(File folder, String name, String mcmeta) throws IOException {
        File f = new File(folder, name);
        write(new File(f, "pack.mcmeta"), mcmeta);
        write(new File(f, "data/bcst_m/tags/item/x.json"), "{\"values\":[\"minecraft:dirt\"]}");
        return f;
    }

    private static String meta(int format) {
        return "{\"pack\":{\"pack_format\":" + format + ",\"description\":{\"text\":\"words\",\"color\":\"red\"}}}";
    }

    public static void schedule() {
        then(1, "packscreen: the choice", world -> {
            File scratch = new File("packscreen_model");
            delete(scratch);
            try {
                model(scratch);
            } finally {
                delete(scratch);
            }
        });
        if (wanted()) {
            then(1, "packscreen: the world made with it", NewWorldPacksTests::made);
            if (System.getProperty("backportcore.selftest.only", "").endsWith(",hold")) {
                then(1, "packscreen: a client joins", NewWorldPacksTests::hold);
                return;
            }
            then(1, "packscreen: closing the world", NewWorldPacksTests::closed);
        }
    }

    private static void model(File scratch) throws IOException {
        File src = new File(scratch, "src");
        File a = pack(src, "a", meta(61));
        File b = pack(src, "b", meta(61));
        File old = pack(src, "old", meta(3));
        File future = pack(src, "future", meta(9999));
        File broken = pack(src, "broken", "{nope");
        for (String id : new String[] {"bcst_m/worldgen/biome/hills/high", "minecraft/worldgen/biome/plains", "bcst_m/worldgen/feature/x",
                // one of every kind a world's pack may hold, none of which needs the folder for every world
                "bcst_m/tags/worldgen/structure/x", "bcst_m/tags/worldgen/feature/x", "bcst_m/tags/worldgen/biome/x", "bcst_m/tags/block/x",
                "bcst_m/tags/item/x", "bcst_m/tags/entity_type/x", "bcst_m/tags/fluid/x", "bcst_m/tags/enchantment/x", "bcst_m/tags/damage_type/x",
                "bcst_m/tags/function/x", "bcst_m/tags/dialog/x", "bcst_m/worldgen/structure/x", "bcst_m/worldgen/structure_set/x",
                "bcst_m/worldgen/template_pool/x", "bcst_m/worldgen/processor_list/x", "bcst_m/dimension/x", "bcst_m/dimension_type/x",
                "bcst_m/loot_table/x", "bcst_m/loot_modifiers/x", "bcst_m/recipe/x", "bcst_m/advancement/x", "bcst_m/predicate/x",
                "bcst_m/item_modifier/x", "bcst_m/enchantment/x", "bcst_m/dialog/x"}) {
            write(new File(a, "data/" + id + ".json"), "{}");
        }
        NewWorldPacks packs = new NewWorldPacks();
        check("packscreen: no folder before it is needed", packs.madeFolder() == null);
        check("packscreen: the global packs that are on are chosen", packs.selected().size() == PackRepository.enabledGlobalPacks().size()
                && !packs.selected().isEmpty(), packs.selected());
        check("packscreen: nothing chosen, nothing to save", !packs.changesGlobal());
        File untouched = new File(scratch, "untouched");
        packs.apply(untouched);
        check("packscreen: an untouched choice writes nothing", !untouched.exists());

        for (File f : new File[] {a, b, old, future, broken}) {
            packs.add(f);
        }
        write(new File(packs.folder(), "notes.txt"), "no pack");
        packs.rescan();
        check("packscreen: packs put in the folder are available, not on", ids(packs.available(), "file/").size() == 5
                && ids(packs.selected(), "file/").isEmpty(), packs.available());
        check("packscreen: what is no pack is named", packs.notPacks().equals(Arrays.asList("notes.txt")), packs.notPacks());
        PackRepository.Pack pa = packs.find("file/a");
        PackRepository.Pack pb = packs.find("file/b");
        NewWorldPacks.Biomes biomes = NewWorldPacks.Biomes.of(pa);
        check("packscreen: a pack's biomes, new and changed", biomes.added.equals(Arrays.asList("bcst_m:hills/high"))
                && biomes.changed.equals(Arrays.asList("minecraft:plains")), biomes.added + " / " + biomes.changed);
        check("packscreen: a pack without any", NewWorldPacks.Biomes.of(pb).isEmpty());
        List<String> startup = com.exiledradio.backportcore.datapack.StartupOnly.of(pa);
        check("packscreen: no kind of file needs a restart of the game", startup.isEmpty(), startup);
        String[][] presets = {{"cavesandcliffs", "", "normal"}, {"cavesandcliffs", "amplified", "amplified"},
                {"cavesandcliffs", "{\"preset\":\"large_biomes\",\"moddedShare\":5}", "large_biomes"},
                {"cavesandcliffs", "{\"regionSize\":3}", "normal"}, {"cavesandcliffs", "{nope", "normal"}, {"default", "amplified", "normal"}};
        for (String[] p : presets) {
            Object is;
            try {
                java.lang.reflect.Method of = Class.forName("com.exiledradio.backportcore.worldgen.pack.host.Presets")
                        .getDeclaredMethod("of", String.class, String.class);
                of.setAccessible(true);
                is = of.invoke(null, p[0], p[1]);
            } catch (ReflectiveOperationException e) {
                is = e;
            }
            check("packscreen: the preset of " + p[0] + " " + p[1], ("minecraft:" + p[2]).equals(is), is);
        }
        check("packscreen: only a broken pack is marked, no version is", NewWorldPacks.compatibility(pa) == NewWorldPacks.Compatibility.COMPATIBLE
                && NewWorldPacks.compatibility(packs.find("file/old")) == NewWorldPacks.Compatibility.COMPATIBLE
                && NewWorldPacks.compatibility(packs.find("file/future")) == NewWorldPacks.Compatibility.COMPATIBLE
                && NewWorldPacks.compatibility(packs.find("file/broken")) == NewWorldPacks.Compatibility.UNKNOWN,
                NewWorldPacks.compatibility(packs.find("file/broken")));
        check("packscreen: name and description", "a".equals(NewWorldPacks.name(pa))
                && "words".equals(NewWorldPacks.description(pa).getUnformattedText()), NewWorldPacks.description(pa));
        packs.select(pa);
        packs.select(pb);
        check("packscreen: a chosen pack goes on top", packs.selected().get(packs.selected().size() - 1) == pb, packs.selected());
        check("packscreen: the top one cannot go up, nor a world's pack under the global ones", !packs.canMove(pb, 1) && packs.canMove(pb, -1)
                && !packs.canMove(pa, -1));
        packs.move(pb, -1);
        packs.rescan();
        check("packscreen: moved, and a rescan keeps the order", ids(packs.selected(), "file/").equals(Arrays.asList("file/b", "file/a")), packs.selected());
        PackRepository.Pack global = packs.selected().get(0);
        packs.unselect(global);
        check("packscreen: a global pack can be turned off", packs.changesGlobal() && packs.available().contains(global));
        check("packscreen: that leaves the game's own choice alone", PackRepository.find(global.id).enabled());

        File world = new File(scratch, "new");
        packs.apply(world);
        File json = new File(world, "backportcore/datapacks.json");
        check("packscreen: every pack is copied, on or off", new File(world, "datapacks/a/pack.mcmeta").isFile()
                && new File(world, "datapacks/old/data/bcst_m/tags/item/x.json").isFile());
        List<String> on = strings(json, "Enabled");
        List<String> off = strings(json, "Disabled");
        check("packscreen: the choice is saved, in order", on.containsAll(Arrays.asList("file/b", "file/a")) && on.indexOf("file/b") < on.indexOf("file/a")
                && off.contains("file/old") && off.contains(global.id) && !on.contains(global.id), on + " / " + off);

        // Re-Create World.
        File temp = packs.folder();

        // Dropped on the screen.
        NewWorldPacks drop = new NewWorldPacks();
        File text = new File(scratch, "readme.txt");
        write(text, "words");
        List<File> wrong = drop.add(Arrays.asList(a, text));
        drop.rescan();
        check("packscreen: dropped files: the pack is copied, the other is given back", wrong.equals(Arrays.asList(text)) && drop.find("file/a") != null
                && a.isDirectory() && drop.notPacks().isEmpty(), wrong);
        boolean twice = false;
        try {
            drop.add(Arrays.asList(a));
        } catch (IOException e) {
            twice = true;
        }
        check("packscreen: a second pack of one name does not replace the first", twice && new File(drop.folder(), "a/pack.mcmeta").isFile());
        drop.close();

        NewWorldPacks again = NewWorldPacks.fromWorld(world);
        check("packscreen: Re-Create has the old world's packs and choice", ids(again.selected(), "file/").equals(Arrays.asList("file/b", "file/a"))
                && again.find("file/old") != null && again.available().contains(again.find(global.id)), again.selected() + " / " + again.available());
        File temp2 = again.madeFolder();
        check("packscreen: in a folder of its own", temp2 != null && !temp2.equals(temp) && new File(temp2, "a/pack.mcmeta").isFile(), temp2);
        again.close();

        // A copy that fails leaves nothing.
        File zip = new File(packs.folder(), "bad.zip");
        Files.write(zip.toPath(), "not a zip".getBytes(StandardCharsets.UTF_8));
        File failed = new File(scratch, "failed");
        boolean threw = false;
        try {
            packs.apply(failed);
        } catch (IOException e) {
            threw = true;
        }
        check("packscreen: a pack that cannot be copied stops it, and leaves no half-made world", threw && !failed.exists());
        File evil = new File(packs.folder(), "bad.zip");
        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(evil))) {
            out.putNextEntry(new ZipEntry("../../../packscreen_escaped.txt"));
            out.write(1);
            out.closeEntry();
        }
        threw = false;
        try {
            packs.apply(failed);
        } catch (IOException e) {
            threw = true;
        }
        check("packscreen: a zip cannot write outside its folder", threw && !failed.exists() && !new File(scratch, "packscreen_escaped.txt").exists()
                && !new File("packscreen_escaped.txt").exists());

        // Cancel.
        packs.close();
        check("packscreen: cancel deletes the temporary folders", !temp.exists() && !temp2.exists() && packs.madeFolder() == null, temp);
    }

    private static int near(WorldServer world, net.minecraft.block.Block block) {
        // The chunks the server made before its first tick, as they are.
        int n = 0;
        ChunkPos spawn = new ChunkPos(world.getSpawnPoint());
        for (int x = -8; x <= 8; x++) {
            for (int z = -8; z <= 8; z++) {
                Chunk c = world.getChunkProvider().getLoadedChunk(spawn.x + x, spawn.z + z);
                for (int i = 0; c != null && i < 256 * 128; i++) {
                    n += c.getBlockState(new BlockPos(i & 15, 32 + (i >> 8), i >> 4 & 15)).getBlock() == block ? 1 : 0;
                }
            }
        }
        return n;
    }

    private static File numbers() {
        return new File(worldFolder(), "bcst_ps_numbers.txt");
    }

    /** The folder of the test server's world. The server itself takes the name from its settings only after the mods' init. */
    private static File worldFolder() {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        String name = server.getFolderName();
        return new File(name != null ? name : ((IServer) server).getStringProperty("level-name", "world"));
    }

    private static void made(WorldServer world) {
        Block tuff = SuppliedBlocks.block(WorldContentTests.BLOCK);
        String now = WorldContentTests.enchantmentNumber() + " " + WorldContentTests.blockNumber();
        if (reopened) {
            check("world content: a restart later: all of it is in the game", WorldContentTests.wrong(true).isEmpty(), WorldContentTests.state());
            try {
                String then = new String(Files.readAllBytes(numbers().toPath()), StandardCharsets.UTF_8);
                check("world content: a restart later: with the same numbers", now.equals(then), now + ", was " + then);
            } catch (IOException e) {
                SelfTestRunner.fail("world content: the numbers file", e);
            }
            int built = tuff == null ? 0 : near(world, tuff);
            check("world content: a restart later: its blocks stand", built > 0, built);
            return;
        }
        if (!check("packscreen: applied before the world loaded", applied)) {
            return;
        }
        check("packscreen: the zip is unpacked in the world", new File(world.getSaveHandler().getWorldDirectory(), "datapacks/bcst_ps_world/pack.mcmeta").isFile());
        PackRepository.Pack own = PackRepository.find(IN_WORLD);
        check("packscreen: the world's pack is on", own != null && own.enabled(), PackRepository.worldPacks());
        check("packscreen: this world has its own choice of global packs", PackRepository.worldChoosesGlobal()
                && !PackRepository.find("global/" + OFF).enabled() && PackRepository.find("global/" + ON).enabled(), PackRepository.enabledGlobalPacks());

        check("packscreen: its structure is in the game", DataStructures.sets().containsKey(WORLD_SET) && StructureLocate.known(NS + ":tower"),
                DataStructures.sets().keySet() + " " + DataStructures.skipped());
        int diamond = near(world, Blocks.DIAMOND_BLOCK);
        check("packscreen: and in the world's first chunks", diamond >= 9, diamond + " blocks of it");
        check("packscreen: a turned-off global pack's structure is not", !DataStructures.sets().containsKey(DROPIN_SET)
                && !StructureLocate.known("bcst_dropin:tower"), DataStructures.sets().keySet());
        check("packscreen: another global pack's still is", DataStructures.sets().containsKey(new ResourceLocation("bcst_dropzip", "towers")));

        check("packscreen: its recipe", CraftingManager.getRecipe(WORLD_NEW) != null);
        check("packscreen: the recipe of the global pack left on", CraftingManager.getRecipe(ON_NEW) != null);
        IRecipe offNew = CraftingManager.getRecipe(OFF_NEW);
        check("packscreen: the turned-off pack's recipe is gone", offNew == null || offNew.getRecipeOutput().isEmpty(), offNew);
        IRecipe ladder = CraftingManager.getRecipe(LADDER);
        check("packscreen: vanilla's recipe is back where it replaced one", ladder != null && ladder != packLadder
                && ladder.getRecipeOutput().getCount() == 3 && packLadder != null && packLadder.getRecipeOutput().getCount() == 1, ladder + " " + packLadder);
        check("packscreen: its smelting recipe is gone", FurnaceRecipes.instance().getSmeltingResult(new ItemStack(Blocks.SOUL_SAND)).isEmpty());

        check("packscreen: its tag, and none of the turned-off pack's", !Tags.item("bcst_ps:world").stacks().isEmpty()
                && Tags.item("bcst_ps:off").stacks().isEmpty(), Tags.item("bcst_ps:off").stacks());
        List<ItemStack> loot = world.getLootTableManager().getLootTableFromLocation(new ResourceLocation("minecraft", "chests/simple_dungeon"))
                .generateLootForPools(new Random(1), new LootContext.Builder(world).build());
        boolean star = false;
        for (ItemStack s : loot) {
            star |= s.getItem() == Items.NETHER_STAR;
        }
        check("packscreen: its loot table", star, loot);
        check("packscreen: its load function ran", Integer.valueOf(1).equals(FunctionPackTests.score(world.getScoreboard(), "#loaded", "bcst_ps")));
        check("packscreen: its advancement", world.getMinecraftServer().getAdvancementManager().getAdvancement(new ResourceLocation("bcst_ps", "root")) != null);

        WorldContentTests.made(world, tuff == null ? 0 : near(world, tuff));

        try {
            write(numbers(), now);
        } catch (IOException e) {
            SelfTestRunner.fail("world content: the numbers file", e);
        }

        // Nothing of it needs the folder for every world any more.
        NewWorldPacks packs = new NewWorldPacks();
        try {
            packs.add(own.file);
            packs.rescan();
            PackRepository.Pack p = packs.find(IN_WORLD);
            packs.select(p);
            List<String> list = packs.notFollowing(p);
            for (int i = 0; i < 200 && list == null; i++) {
                Thread.sleep(25);
                list = packs.notFollowing(p);
            }
            check("packscreen: nothing needs the global folder", packs.concerns(p) && list != null && list.isEmpty(), list);
        } catch (Exception e) {
            SelfTestRunner.fail("packscreen: what a world pack cannot do", e);
        } finally {
            packs.close();
        }
    }

    private static int held;
    private static boolean joined;

    /** Keeps the server up until a client ({@code ClientPackScreenShots}' other mode) joined and left, ten minutes at most. */
    private static void hold(WorldServer world) {
        List<net.minecraft.entity.player.EntityPlayerMP> players = world.getMinecraftServer().getPlayerList().getPlayers();
        if (held == 0) {
            com.exiledradio.backportcore.BackportCore.LOGGER.info("SELFTEST HOLD waiting for a client");
        }
        if (!joined && !players.isEmpty()) {
            joined = true;
            ItemStack pick = new ItemStack(Items.IRON_PICKAXE);
            pick.addEnchantment(net.minecraftforge.fml.common.registry.ForgeRegistries.ENCHANTMENTS.getValue(WorldContentTests.ZAP), 2);
            players.get(0).setHeldItem(net.minecraft.util.EnumHand.MAIN_HAND, pick);
        }
        if (joined ? !players.isEmpty() : ++held < 12000) {
            held = Math.max(1, held);
            SelfTestRunner.again();
            return;
        }
        check("packscreen: a client joined, and left", joined, held);
    }

    /** What happens between two worlds of one game: the startup state is back; then this world's again. */
    private static void closed(WorldServer world) {
        if (!applied) {
            return;
        }
        WorldPacks.serverStopped();
        check("packscreen: closed: the global pack is on again", !PackRepository.worldChoosesGlobal() && PackRepository.find("global/" + OFF).enabled());
        check("packscreen: closed: startup's structures are back, the world's are gone", DataStructures.sets().containsKey(DROPIN_SET)
                && !DataStructures.sets().containsKey(WORLD_SET) && !StructureLocate.known(NS + ":tower"), DataStructures.sets().keySet());
        IRecipe ladder = CraftingManager.getRecipe(LADDER);
        IRecipe offNew = CraftingManager.getRecipe(OFF_NEW);
        check("packscreen: closed: startup's recipes are back", ladder == packLadder && offNew != null && !offNew.getRecipeOutput().isEmpty()
                && CraftingManager.getRecipe(WORLD_NEW) == null, ladder + " " + offNew);
        check("packscreen: closed: and its smelting recipe", FurnaceRecipes.instance().getSmeltingResult(new ItemStack(Blocks.SOUL_SAND)).getItem() == Items.EMERALD);
        check("packscreen: closed: and its tag", !Tags.item("bcst_ps:off").stacks().isEmpty() && Tags.item("bcst_ps:world").stacks().isEmpty());
        WorldContentTests.closed();
        WorldPacks.serverAboutToStart(world.getMinecraftServer());
        WorldPacks.serverStarting(world.getMinecraftServer());
        // Without this the pack folders stay as they were read here, for every group that writes packs after this one.
        WorldPacks.serverStarted();
        check("packscreen: opened again: this world's choice holds", DataStructures.sets().containsKey(WORLD_SET)
                && !DataStructures.sets().containsKey(DROPIN_SET) && CraftingManager.getRecipe(WORLD_NEW) != null
                && CraftingManager.getRecipe(LADDER) != packLadder, DataStructures.sets().keySet());
        WorldContentTests.again();
    }
}
