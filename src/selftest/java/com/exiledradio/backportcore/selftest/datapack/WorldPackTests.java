package com.exiledradio.backportcore.selftest.datapack;

import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.WorldPackSync;
import com.exiledradio.backportcore.datapack.WorldPacks;
import com.exiledradio.backportcore.recipe.WorldRecipes;
import com.exiledradio.backportcore.selftest.SelfTestRunner;
import com.exiledradio.backportcore.selftest.entity.PoseTests;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.backportcore.tag.WorldTags;

import com.mojang.authlib.GameProfile;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Data packs Phase 9: a world's own pack's recipes and tags ({@code <world>/datapacks/bcst_p9/}, a 1.21 pack), read on
 * a reload: a world tag, a new shapeless recipe that uses it, a vanilla recipe replaced in place, one switched off, a
 * smelting recipe. Then the sync packet: written, through bytes and back, and applied the way a remote client with
 * Core applies it (over Forge's login placeholders, at the server's registry ids), and the recipe book filter (P155)
 * for a client that never heard of a recipe a later reload added. Everything goes again when the pack is removed.
 * Group {@code worldpacks} (also in {@code datapacks}).
 */
public final class WorldPackTests {

    private static final String PACK = "bcst_p9";
    private static final ResourceLocation NEW = new ResourceLocation("bcst", "dirt_diamond_block");
    private static final ResourceLocation LATE = new ResourceLocation("bcst", "late_gold");
    private static final ResourceLocation FLINT = new ResourceLocation("minecraft", "flint_and_steel");
    private static final ResourceLocation JUKEBOX = new ResourceLocation("minecraft", "jukebox");

    private static IRecipe flintBefore;
    private static int flintNumber;
    private static Map<ResourceLocation, Integer> serverIds;
    private static FakePlayer remote;

    private WorldPackTests() {
    }

    private static File pack() {
        return new File(DimensionManager.getCurrentSaveRootDirectory(), "datapacks/" + PACK);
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

    private static ItemStack craft(World world, ItemStack... grid) {
        InventoryCrafting inv = new InventoryCrafting(new Container() {
            @Override
            public boolean canInteractWith(EntityPlayer player) {
                return false;
            }
        }, 3, 3);
        for (int i = 0; i < grid.length; i++) {
            inv.setInventorySlotContents(i, grid[i]);
        }
        return CraftingManager.findMatchingResult(inv, world);
    }

    private static ItemStack jukeboxGrid(World world) {
        ItemStack p = new ItemStack(Blocks.PLANKS);
        return craft(world, p, p, p, p, new ItemStack(Items.DIAMOND), p, p, p, p);
    }

    private static ItemStack smelt(ItemStack in) {
        return FurnaceRecipes.instance().getSmeltingResult(in);
    }

    private static MinecraftServer server(World world) {
        return world.getMinecraftServer();
    }

    /** What the pack folders say while a world opens or reloads, when they are read once, is what the disk says. */
    private static void readAhead() throws Exception {
        String[] folders = {"recipe", "recipes", "tags/item", "loot_table", "advancement", "worldgen/template_pool", "predicate"};
        List<String> disk = new ArrayList<String>();
        for (String f : folders) {
            disk.add(ask(f));
        }
        File late = new File(pack(), "data/bcst/predicate/read_ahead.json");
        List<String> ahead = new ArrayList<String>();
        com.exiledradio.backportcore.datapack.PackFolders.<IOException>once(() -> {
            com.exiledradio.backportcore.datapack.PackFolders.<IOException>once(() -> {
                for (String f : folders) {
                    ahead.add(ask(f));
                }
            });
            write(late, "{}");
            File other = new File(DimensionManager.getCurrentSaveRootDirectory(), "bcst_other.json");
            write(other, "{}");
            check("worldpacks: read ahead: one reading for all", !com.exiledradio.backportcore.datapack.PackFolders.isFile(late));
            check("worldpacks: read ahead: other folders are the disk's",
                    com.exiledradio.backportcore.datapack.PackFolders.isFile(other));
            delete(other);
        });
        check("worldpacks: read ahead: the disk's files, in its order", ahead.equals(disk) && disk.get(0).contains("bcst:dirt_diamond_block"), ahead + " / " + disk);
        check("worldpacks: read ahead: and the disk again after", com.exiledradio.backportcore.datapack.PackFolders.isFile(late));
        delete(late);
        // Which blocks the packs' structures use: read, from the cache, and with no cache.
        File save = DimensionManager.getCurrentSaveRootDirectory();
        java.util.Set<String> names = com.exiledradio.backportcore.structure.ModernBlockScan.packNames(null);
        List<java.util.Set<String>> again = new ArrayList<java.util.Set<String>>();
        com.exiledradio.backportcore.datapack.PackFolders.<IOException>once(() -> {
            again.add(com.exiledradio.backportcore.structure.ModernBlockScan.packNames(save));
            again.add(com.exiledradio.backportcore.structure.ModernBlockScan.packNames(save));
        });
        check("worldpacks: the packs' blocks are the same from the cache", names.equals(again.get(0)) && names.equals(again.get(1)), names + " " + again);
        // A file that changes is read again, and one that went is forgotten.
        File drop = new File(PackRepository.globalFolder(), "bcst_scan");
        File list = new File(drop, "data/bcst/worldgen/processor_list/scan.json");
        try {
            write(new File(drop, "pack.mcmeta"), "{\"pack\":{\"pack_format\":48,\"description\":\"scan\"}}");
            write(list, "{\"output_state\":{\"Name\":\"minecraft:bcst_first\"}}");
            java.util.Set<String> first = scanned(save);
            java.util.Set<String> cached = scanned(save);
            write(list, "{\"output_state\":{\"Name\":\"minecraft:bcst_second_one\"}}");
            java.util.Set<String> second = scanned(save);
            check("worldpacks: a changed pack file is looked through again", one(first, "bcst_first") && first.equals(cached)
                    && one(second, "bcst_second_one") && !one(second, "bcst_first"), first + " " + cached + " " + second);
        } finally {
            delete(drop);
        }
        check("worldpacks: and a removed one is forgotten", scanned(save).equals(names));
        streamed();
    }

    /** A structure file read straight through: tags of every type are passed over, and only placed entries count. */
    private static void streamed() throws IOException {
        net.minecraft.nbt.NBTTagCompound extra = new net.minecraft.nbt.NBTTagCompound();
        extra.setByte("a", (byte) 1);
        extra.setShort("b", (short) 2);
        extra.setInteger("c", 3);
        extra.setLong("d", 4);
        extra.setFloat("e", 5);
        extra.setDouble("f", 6);
        extra.setByteArray("g", new byte[40000]);
        extra.setIntArray("h", new int[9000]);
        extra.setTag("i", new net.minecraft.nbt.NBTTagLongArray(new long[500]));
        extra.setString("j", "m\u00fcde");
        extra.setTag("k", new net.minecraft.nbt.NBTTagList());
        net.minecraft.nbt.NBTTagCompound jigsaw = extra.copy();
        jigsaw.setTag("more", extra.copy());
        jigsaw.setString("final_state", "minecraft:bcst_final[lit=true]");
        net.minecraft.nbt.NBTTagList palette = new net.minecraft.nbt.NBTTagList();
        for (String name : new String[] {"bcst_one", "bcst_unused", "bcst_two"}) {
            net.minecraft.nbt.NBTTagCompound entry = new net.minecraft.nbt.NBTTagCompound();
            net.minecraft.nbt.NBTTagCompound props = new net.minecraft.nbt.NBTTagCompound();
            props.setString("axis", "x");
            entry.setTag("Properties", props);
            entry.setString("Name", "minecraft:" + name);
            palette.appendTag(entry);
        }
        net.minecraft.nbt.NBTTagList blocks = new net.minecraft.nbt.NBTTagList();
        for (int i = 0; i < 200; i++) {
            net.minecraft.nbt.NBTTagCompound b = new net.minecraft.nbt.NBTTagCompound();
            b.setInteger("state", i % 2 * 2);
            b.setTag("nbt", i == 7 ? jigsaw.copy() : extra.copy());
            b.setTag("pos", new net.minecraft.nbt.NBTTagIntArray(new int[] {i, 0, 0}));
            blocks.appendTag(b);
        }
        for (boolean several : new boolean[] {false, true}) {
            net.minecraft.nbt.NBTTagCompound file = extra.copy();
            file.setInteger("DataVersion", 3955);
            file.setTag("blocks", blocks);
            if (several) {
                net.minecraft.nbt.NBTTagList all = new net.minecraft.nbt.NBTTagList();
                all.appendTag(palette);
                all.appendTag(palette.copy());
                file.setTag("palettes", all);
            } else {
                file.setTag("palette", palette);
            }
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            net.minecraft.nbt.CompressedStreamTools.writeCompressed(file, bytes);
            java.util.Set<String> read = com.exiledradio.backportcore.structure.ModernBlockScan.names("a.nbt",
                    new java.io.ByteArrayInputStream(bytes.toByteArray()));
            check("worldpacks: a structure's blocks, read straight through" + (several ? ", several palettes" : ""),
                    read.equals(new java.util.HashSet<String>(java.util.Arrays.asList("minecraft:bcst_one", "minecraft:bcst_two", "minecraft:bcst_final"))), read);
        }
    }

    private static boolean one(java.util.Set<String> names, String part) {
        return names.stream().anyMatch(n -> n.contains(part));
    }

    private static java.util.Set<String> scanned(File save) throws IOException {
        List<java.util.Set<String>> out = new ArrayList<java.util.Set<String>>();
        com.exiledradio.backportcore.datapack.PackFolders.<IOException>once(() -> {
            com.exiledradio.backportcore.structure.DataPacks.scanDropIns();
            out.add(com.exiledradio.backportcore.structure.ModernBlockScan.packNames(save));
        });
        return out.get(0);
    }

    private static String ask(String folder) throws IOException {
        StringBuilder out = new StringBuilder();
        for (Map.Entry<ResourceLocation, File> e : com.exiledradio.backportcore.structure.WorldFiles.list(folder, ".json").entrySet()) {
            com.exiledradio.backportcore.structure.WorldFiles.Sourced s = com.exiledradio.backportcore.structure.WorldFiles.dataSourced(folder, e.getKey(), ".json");
            out.append(e.getKey()).append(' ').append(s == null ? null : s.file + " " + s.format).append('\n');
        }
        return out.toString();
    }

    public static void schedule() {
        SelfTestRunner.then(5, "worldpacks rules", world -> {
            java.util.List<String> wrong = com.exiledradio.backportcore.worldgen.pack.host.PackRulesCheck.all();
            SelfTestRunner.check("worldpacks: biome numbers, old names and village templates", wrong.isEmpty(), wrong);
            wrong = com.exiledradio.backportcore.worldgen.WideBiomesCheck.all(world);
            SelfTestRunner.check("worldpacks: biome numbers past 255, and chunks Roughly Enough IDs saved", wrong.isEmpty(), wrong);
            String kinds = com.exiledradio.backportcore.worldgen.pack.host.PackWorldCheck.waterKinds();
            SelfTestRunner.check("worldpacks: pack mobs spawn only in a kind whose cap counts them", kinds == null, kinds);
            String others = com.exiledradio.backportcore.worldgen.pack.host.PackWorldCheck.otherMobs();
            SelfTestRunner.check("worldpacks: other mods' mobs join a pack biome's", others == null, others);
            String snow = com.exiledradio.backportcore.worldgen.pack.host.PackWorldCheck.snow(world);
            SelfTestRunner.check("worldpacks: snow on ice in a new chunk goes one by one", snow == null, snow);
        });
        then(1, "worldpacks: a world pack's recipes and tags", world -> {
            check("worldpacks: P155 applied", "applied".equals(com.exiledradio.backportcore.asm.Asm.state("P155")),
                    com.exiledradio.backportcore.asm.Asm.state("P155"));
            check("worldpacks: data packs on", PackRepository.active());
            flintBefore = CraftingManager.getRecipe(FLINT);
            flintNumber = CraftingManager.REGISTRY.getIDForObject(flintBefore);
            check("worldpacks: before: jukebox crafts", jukeboxGrid(world).getItem() == Item(Blocks.JUKEBOX), jukeboxGrid(world));
            File p = pack();
            write(new File(p, "pack.mcmeta"), "{\"pack\":{\"pack_format\":48,\"description\":\"phase 9\"}}");
            write(new File(p, "data/bcst/tags/item/world_rocks.json"), "{\"values\":[\"minecraft:cobblestone\"]}");
            write(new File(p, "data/bcst/recipe/dirt_diamond_block.json"), "{\"type\":\"minecraft:crafting_shapeless\","
                    + "\"ingredients\":[\"#bcst:world_rocks\",\"minecraft:dirt\"],\"result\":{\"id\":\"minecraft:diamond_block\"}}");
            write(new File(p, "data/minecraft/recipe/flint_and_steel.json"), "{\"type\":\"minecraft:crafting_shapeless\","
                    + "\"ingredients\":[\"minecraft:flint\",\"minecraft:gravel\"],\"result\":{\"id\":\"minecraft:flint_and_steel\"}}");
            write(new File(p, "data/minecraft/recipe/jukebox.json"), "{\"type\":\"minecraft:crafting_shaped\","
                    + "\"neoforge:conditions\":[{\"type\":\"neoforge:false\"}],\"pattern\":[\"#\"],\"key\":{\"#\":\"minecraft:dirt\"},"
                    + "\"result\":{\"id\":\"minecraft:jukebox\"}}");
            write(new File(p, "data/bcst/recipe/clay_emerald.json"), "{\"type\":\"minecraft:smelting\","
                    + "\"ingredient\":\"minecraft:clay_ball\",\"result\":{\"id\":\"minecraft:emerald\"},\"experience\":1.0}");
            write(new File(p, "data/bcst/recipe/stone_cut.json"), "{\"type\":\"minecraft:stonecutting\","
                    + "\"ingredient\":\"minecraft:stone\",\"result\":{\"id\":\"minecraft:stone_bricks\",\"count\":4}}");
            PackRepository.reload();
            WorldPacks.reload(server(world));

            check("worldpacks: world tag read", Tags.item("bcst:world_rocks").contains(new ItemStack(Blocks.COBBLESTONE)) && WorldTags.files() >= 1,
                    Tags.item("bcst:world_rocks").stacks());
            check("worldpacks: new recipe in the registry", CraftingManager.getRecipe(NEW) != null, WorldRecipes.ids());
            ItemStack made = craft(world, new ItemStack(Blocks.COBBLESTONE), new ItemStack(Blocks.DIRT));
            check("worldpacks: it crafts, through the world tag", made.getItem() == Item(Blocks.DIAMOND_BLOCK), made);
            IRecipe flint = CraftingManager.getRecipe(FLINT);
            check("worldpacks: a vanilla recipe replaced in place (same registry id)", flint != flintBefore
                    && CraftingManager.REGISTRY.getIDForObject(flint) == flintNumber, flint + " #" + CraftingManager.REGISTRY.getIDForObject(flint));
            check("worldpacks: the replacement crafts", craft(world, new ItemStack(Items.FLINT), new ItemStack(Blocks.GRAVEL)).getItem() == Items.FLINT_AND_STEEL);
            check("worldpacks: the old shape no longer does", craft(world, new ItemStack(Items.IRON_INGOT), new ItemStack(Items.FLINT)).isEmpty());
            check("worldpacks: a recipe switched off", jukeboxGrid(world).isEmpty(), jukeboxGrid(world));
            check("worldpacks: smelting", smelt(new ItemStack(Items.CLAY_BALL)).getItem() == Items.EMERALD, smelt(new ItemStack(Items.CLAY_BALL)));
            check("worldpacks: a machine recipe is read too", !WorldRecipes.SKIPPED.toString().contains("stone_cut")
                    && com.exiledradio.backportcore.recipe.MachineRecipes.ids().contains(new ResourceLocation("bcst", "stone_cut")),
                    WorldRecipes.SKIPPED + " " + com.exiledradio.backportcore.recipe.MachineRecipes.ids());
            check("worldpacks: counts", WorldRecipes.added() == 1 && WorldRecipes.replaced() == 1 && WorldRecipes.removed() == 1 && WorldRecipes.smelting() == 1,
                    WorldRecipes.added() + "/" + WorldRecipes.replaced() + "/" + WorldRecipes.removed() + "/" + WorldRecipes.smelting());
            serverIds = WorldRecipes.ids();

            // Files packs ask for many times a tick are read once, until the packs are read again.
            String[] predicates = {"predicate", "predicates"};
            readAhead();
            check("worldpacks: no such file", com.exiledradio.backportcore.datapack.PackFiles.find(predicates, "bcst:later") == null);
            write(new File(p, "data/bcst/predicate/later.json"), "{\"condition\":\"minecraft:random_chance\",\"chance\":1}");
            check("worldpacks: a file added is not seen before a reload", com.exiledradio.backportcore.datapack.PackFiles.find(predicates, "bcst:later") == null);
            PackRepository.reload();
            Object found = com.exiledradio.backportcore.datapack.PackFiles.find(predicates, "bcst:later");
            check("worldpacks: but after one, and then read once", found != null && found == com.exiledradio.backportcore.datapack.PackFiles.find(predicates, "bcst:later"));
            check("worldpacks: in the old folder's name too", com.exiledradio.backportcore.datapack.PackFiles.find(new String[] {"predicates", "predicate"}, "bcst:later") != null);
        });

        then(1, "worldpacks: the same ids after /reload", world -> {
            WorldPacks.reload(server(world));
            check("worldpacks: reload gives the same registry ids", WorldRecipes.ids().equals(serverIds), WorldRecipes.ids() + " vs " + serverIds);
            check("worldpacks: and no doubled smelting entry", smelt(new ItemStack(Items.CLAY_BALL)).getItem() == Items.EMERALD
                    && WorldRecipes.smelting() == 1);
            net.minecraft.entity.player.EntityPlayerMP p = PoseTests.player((net.minecraft.world.WorldServer) world, "Book");
            p.getRecipeBook().unlock(CraftingManager.getRecipe(NEW));
            p.getRecipeBook().markNew(CraftingManager.getRecipe(NEW));
            String threw = "";
            try {
                WorldRecipes.sendBook(p);
            } catch (Throwable t) {
                threw = t.toString();
            }
            check("worldpacks: a player's unlocked world recipes are sent on a dedicated server", threw.isEmpty(), threw);
        });

        then(1, "worldpacks: sync packet, as a remote client with Core applies it", world -> {
            WorldPackSync.Sync sync = WorldPackSync.build();
            ByteBuf buf = Unpooled.buffer();
            sync.toBytes(buf);
            WorldPackSync.Sync back = new WorldPackSync.Sync();
            back.fromBytes(buf);
            NBTTagCompound root = back.root;
            NBTTagList recipes = root.getCompoundTag("recipes").getTagList("recipes", 10);
            NBTTagList tags = root.getCompoundTag("tags").getTagList("files", 10);
            check("worldpacks: packet round trip", root.getInteger("gen") == WorldPackSync.generation() && recipes.tagCount() == 3
                    && tags.tagCount() >= 1, "gen " + root.getInteger("gen") + ", " + recipes.tagCount() + " recipes, " + tags.tagCount()
                    + " tag files, " + sync.size() + " bytes");

            // The client: the registry as Forge's login list leaves it (the world's new recipe a placeholder at the
            // server's id, replaced ones the client's own), and no world tags.
            MinecraftServer server = server(world);
            WorldRecipes.unload(server);
            WorldTags.clear();
            check("worldpacks: server state gone", CraftingManager.getRecipe(NEW) == null && CraftingManager.getRecipe(FLINT) == flintBefore
                    && !jukeboxGrid(world).isEmpty() && smelt(new ItemStack(Items.CLAY_BALL)).getItem() == Items.BRICK);
            int placeholder = WorldRecipes.placeholderAt(NEW, serverIds.get(NEW));
            check("worldpacks: placeholder at the server's id", placeholder == serverIds.get(NEW), placeholder + " vs " + serverIds.get(NEW));
            WorldPackSync.applyClient(root, null);
            check("worldpacks: client ids are the server's", WorldRecipes.ids().equals(serverIds), WorldRecipes.ids() + " vs " + serverIds);
            check("worldpacks: client has the world tag", Tags.item("bcst:world_rocks").contains(new ItemStack(Blocks.COBBLESTONE)));
            check("worldpacks: client recipe over the placeholder crafts",
                    craft(world, new ItemStack(Blocks.DIRT), new ItemStack(Blocks.COBBLESTONE)).getItem() == Item(Blocks.DIAMOND_BLOCK));
            check("worldpacks: client replacement and switch-off", craft(world, new ItemStack(Items.FLINT), new ItemStack(Blocks.GRAVEL)).getItem()
                    == Items.FLINT_AND_STEEL && jukeboxGrid(world).isEmpty());

            // The client leaves: Forge puts its registry back (here: Core's undo, then the placeholder goes).
            WorldRecipes.forgetClient(null);
            check("worldpacks: client undo puts the placeholder and the originals back", CraftingManager.getRecipe(NEW) instanceof WorldRecipes.Disabled
                    && CraftingManager.getRecipe(FLINT) == flintBefore && !jukeboxGrid(world).isEmpty());
            WorldRecipes.removeFromRegistry(NEW);
            WorldPackSync.clearClient();
            check("worldpacks: client tags gone", !Tags.item("bcst:world_rocks").contains(new ItemStack(Blocks.COBBLESTONE)));

            // The server again.
            WorldPacks.reload(server);
            check("worldpacks: server back, same ids", WorldRecipes.ids().equals(serverIds), WorldRecipes.ids() + " vs " + serverIds);
        });

        then(1, "worldpacks: recipe book filter for a client that never heard of a recipe (P155)", world -> {
            MinecraftServer server = server(world);
            remote = FakePlayerFactory.get(world, new GameProfile(UUID.fromString("0e9b0000-0000-4000-8000-0000000000a9"), "[BCSTRemote]"));
            new NetHandlerPlayServer(server, new NetworkManager(EnumPacketDirection.SERVERBOUND), remote);
            new WorldPackSync.Events().onLogin(new PlayerEvent.PlayerLoggedInEvent(remote));
            IRecipe dirt = CraftingManager.getRecipe(NEW);
            List<IRecipe> asked = new ArrayList<IRecipe>(Arrays.asList(dirt, CraftingManager.getRecipe(FLINT)));
            check("worldpacks: a recipe it joined with is sent", WorldRecipes.visible(remote.connection, asked).size() == 2);
            try {
                write(new File(pack(), "data/bcst/recipe/late_gold.json"), "{\"type\":\"minecraft:crafting_shapeless\","
                        + "\"ingredients\":[\"minecraft:gold_nugget\",\"minecraft:dirt\"],\"result\":{\"id\":\"minecraft:gold_ingot\"}}");
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
            WorldPacks.reload(server);
            IRecipe late = CraftingManager.getRecipe(LATE);
            List<IRecipe> both = new ArrayList<IRecipe>(Arrays.asList(CraftingManager.getRecipe(NEW), late));
            List<IRecipe> seen = WorldRecipes.visible(remote.connection, both);
            check("worldpacks: a recipe added after it joined is left out", late != null && seen.size() == 1 && seen.get(0) == CraftingManager.getRecipe(NEW),
                    seen);
            WorldPackSync.answered(remote, WorldPackSync.generation());
            check("worldpacks: after its client answered a sync, it is sent", WorldRecipes.visible(remote.connection, both).size() == 2);
            check("worldpacks: Core version check", WorldPackSync.readsSince("1.9.0") && WorldPackSync.readsSince("1.10.2")
                    && !WorldPackSync.readsSince("1.8.1") && !WorldPackSync.readsSince(null) && WorldPackSync.readsSince("dev"));
            new WorldPackSync.Events().onLogout(new PlayerEvent.PlayerLoggedOutEvent(remote));
        });

        then(1, "worldpacks: structure templates on /reload", world -> {
            ResourceLocation piece = new ResourceLocation("bcst", "reload_piece");
            com.exiledradio.backportcore.structure.ModernTemplate.clearCache();
            template(2);
            server(world).getCommandManager().executeCommand(server(world), "reload");
            check("worldpacks: a new template is found after /reload", width(piece) == 2, width(piece));
            template(3);
            check("worldpacks: a changed one waits for /reload", width(piece) == 2, width(piece));
            server(world).getCommandManager().executeCommand(server(world), "reload");
            check("worldpacks: and is read then", width(piece) == 3, width(piece));
            check("worldpacks: the piece is gone", new File(pack(), "data/bcst/structure/reload_piece.nbt").delete());
            server(world).getCommandManager().executeCommand(server(world), "reload");
            check("worldpacks: a removed one goes", width(piece) == 0, width(piece));
        });

        then(1, "worldpacks: the pack removed", world -> {
            delete(pack());
            PackRepository.reload();
            WorldPacks.reload(server(world));
            check("worldpacks: everything back", CraftingManager.getRecipe(NEW) == null && CraftingManager.getRecipe(LATE) == null
                    && CraftingManager.getRecipe(FLINT) == flintBefore && !jukeboxGrid(world).isEmpty()
                    && smelt(new ItemStack(Items.CLAY_BALL)).getItem() == Items.BRICK
                    && !Tags.item("bcst:world_rocks").contains(new ItemStack(Blocks.COBBLESTONE)), WorldRecipes.ids());
            check("worldpacks: registry ids freed", CraftingManager.REGISTRY.getObjectById(serverIds.get(NEW)) == null, serverIds);
        });
    }

    private static int width(ResourceLocation id) {
        return com.exiledradio.backportcore.structure.ModernTemplate.load(id).size().getX();
    }

    /** A row of that many stone blocks. */
    private static void template(int width) throws IOException {
        template(new File(pack(), "data/bcst/structure/reload_piece.nbt"), width);
    }

    public static void template(File f, int width) throws IOException {
        NBTTagCompound t = new NBTTagCompound();
        t.setInteger("DataVersion", 3955);
        NBTTagList size = new NBTTagList();
        for (int i : new int[] {width, 1, 1}) {
            size.appendTag(new net.minecraft.nbt.NBTTagInt(i));
        }
        t.setTag("size", size);
        NBTTagCompound stone = new NBTTagCompound();
        stone.setString("Name", "minecraft:stone");
        NBTTagList palette = new NBTTagList();
        palette.appendTag(stone);
        t.setTag("palette", palette);
        NBTTagList blocks = new NBTTagList();
        for (int x = 0; x < width; x++) {
            NBTTagCompound b = new NBTTagCompound();
            b.setInteger("state", 0);
            NBTTagList pos = new NBTTagList();
            for (int i : new int[] {x, 0, 0}) {
                pos.appendTag(new net.minecraft.nbt.NBTTagInt(i));
            }
            b.setTag("pos", pos);
            blocks.appendTag(b);
        }
        t.setTag("blocks", blocks);
        t.setTag("entities", new NBTTagList());
        f.getParentFile().mkdirs();
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(f)) {
            net.minecraft.nbt.CompressedStreamTools.writeCompressed(t, out);
        }
    }

    private static net.minecraft.item.Item Item(net.minecraft.block.Block b) {
        return net.minecraft.item.Item.getItemFromBlock(b);
    }
}
