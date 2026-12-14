package com.exiledradio.backportcore.supply;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.ModernBlockScan;
import com.exiledradio.backportcore.structure.ModernPalette;

import net.minecraft.block.Block;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemSlab;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Modern blocks Core supplies itself (docs/PLAN_MODERN_BLOCKS.md): decorative copies, {@code backportcore:<name>}, of
 * the blocks the structure files use that nothing else in the game provides.
 *
 * <h2>Which blocks</h2>
 * A row of {@link SuppliedTable} is registered when a structure file names it ({@link ModernBlockScan}) or
 * {@code config/backportcore/supplied_blocks.txt} lists it, and
 * <ul>
 * <li>its owner (the backport the table names) has not registered the block: when the owner has, structures place
 * the owner's block, with its behavior, and Core registers nothing;</li>
 * <li>and, for a block Core has never supplied, no other source gives it ({@link ModernPalette}'s mappings, a family
 * mod's block, 1.12.2's own).</li>
 * </ul>
 * Every block Core registers goes into {@code supplied_blocks.txt} and stays there, so removing a structure pack never
 * removes those blocks from a world.
 *
 * <h2>Names</h2>
 * Core's copies have their owner's metadata layout. When the owner is added to a world, Core's names go missing and
 * become the owner's ({@code backportcore:deepslate} to {@code cavesandcliffsbackport:deepslate}); when the owner is
 * removed, its names become Core's copies, for every block Core registers. Items follow their blocks.
 *
 * <h2>An owner with the feature switched off</h2>
 * It registers nothing, so Core's copies stand in for it in structures and in worlds that hold them. They are in no
 * creative tab (so not in JEI) and have no recipes ({@link #switchedOff}), as the setting says the feature is gone.
 *
 * @since 1.5.0
 */
@Mod.EventBusSubscriber(modid = BackportCore.MOD_ID)
public final class SuppliedBlocks {

    /** Registered this game: name to block (slabs' doubles under their own path). */
    private static final Map<String, Block> BLOCKS = new LinkedHashMap<String, Block>();
    /** Each block's item; a door's is an ItemDoor, which {@code Item.getItemFromBlock} does not know. */
    private static final Map<Block, Item> ITEMS = new java.util.HashMap<Block, Item>();
    /** For the self-test and the log. */
    public static volatile int remapped;

    /** Made for some world this game, by path: the same objects when a world needs them again. */
    private static final Map<String, Block> MADE = new LinkedHashMap<String, Block>();
    private static final Map<String, Item> MADE_ITEMS = new LinkedHashMap<String, Item>();
    /** In {@link #BLOCKS} for the open world (or the server this client is on) only. */
    private static final Set<String> FOR_WORLD = new LinkedHashSet<String>();
    /** The client took them from a server. */
    private static boolean remote;

    private SuppliedBlocks() {
    }

    /** @return Core's registered copy of this block (today's path, or a slab's {@code _double_slab}), or null */
    @Nullable
    public static synchronized Block block(String path) {
        return BLOCKS.get(path);
    }

    /** @return every block Core supplies in this game, by path */
    public static synchronized Map<String, Block> blocks() {
        return Collections.unmodifiableMap(new LinkedHashMap<String, Block>(BLOCKS));
    }

    /** @return the file listing every block Core has supplied in this instance */
    public static File listFile() {
        return new File(Loader.instance().getConfigDir(), "backportcore/supplied_blocks.txt");
    }

    // ---- registering

    /**
     * Since 1.6.0, subscribed from Core's pre-init ({@link #subscribeLate}), after every mod's subscriber classes: at the
     * lowest priority among those, so an owner that registers its blocks at the lowest priority too (Tricky Trials'
     * shelves) has them in before Core asks.
     */
    public static final class Late {
        private Late() {
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void registerBlocks(RegistryEvent.Register<Block> event) {
            SuppliedBlocks.registerBlocks(event);
        }
    }

    /** Called once from Core's pre-init. */
    public static void subscribeLate() {
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(Late.class);
    }

    /** Late, so every other mod's blocks are in and the owners' are known. */
    static synchronized void registerBlocks(RegistryEvent.Register<Block> event) {
        long start = System.nanoTime();
        BLOCKS.clear();
        // Since 1.6.0: every supplied tile's id, in every game (supply/tile/SuppliedTiles).
        com.exiledradio.backportcore.supply.tile.SuppliedTiles.registerTiles();
        Set<String> listed = readList(listFile());
        Set<String> used = ModernBlockScan.uses().keySet();
        Set<String> kept = new LinkedHashSet<String>(listed);
        int owned = 0;
        for (SuppliedTable.Row row : SuppliedTable.rows().values()) {
            boolean wanted = listed.contains(row.name) || used.contains("minecraft:" + row.name) || wantedWith(row, listed, used);
            if (!wanted) {
                continue;
            }
            if (com.exiledradio.backportcore.shared.SharedBlocks.registers(row.name)) {
                // Core has the real block under this very name (shared/SharedBlocks): no copy.
                owned++;
                continue;
            }
            if (ownerHas(row)) {
                owned++;
                continue;
            }
            if (!listed.contains(row.name) && providedElsewhere(row)) {
                continue;
            }
            for (Map.Entry<String, Block> e : create(row).entrySet()) {
                event.getRegistry().register(e.getValue());
                BLOCKS.put(e.getKey(), e.getValue());
            }
            kept.add(row.name);
        }
        if (!kept.equals(listed)) {
            writeList(listFile(), kept, "in this instance", "worlds that hold them keep them");
        }
        if (!BLOCKS.isEmpty() || owned > 0) {
            BackportCore.LOGGER.info("Supplied blocks: {} registered, {} left to their installed backports ({} ms).", BLOCKS.size(), owned,
                    (System.nanoTime() - start) / 1000000);
        }
    }

    /**
     * Since 1.6.0: a block wanted for another's sake. A floor sign goes with its wall sign (the wall sign's item is the
     * floor sign's) and the other way round; a torch with today's wall torch of the same kind, which is the torch with
     * its facing.
     */
    private static boolean wantedWith(SuppliedTable.Row row, Set<String> listed, Set<String> used) {
        String other;
        switch (row.shape) {
            case "sign":
                other = row.name.substring(0, row.name.length() - "_sign".length()) + "_wall_sign";
                break;
            case "hanging_sign":
                other = row.name.substring(0, row.name.length() - "_hanging_sign".length()) + "_wall_hanging_sign";
                break;
            case "wall_sign":
            case "wall_hanging_sign":
                other = row.drop;
                break;
            case "torch":
                other = row.name.substring(0, row.name.length() - "_torch".length()) + "_wall_torch";
                break;
            default:
                return false;
        }
        return listed.contains(other) || used.contains("minecraft:" + other);
    }

    /** A row's block (a slab's double too), by path, named and not registered. */
    private static Map<String, Block> create(SuppliedTable.Row row) {
        Map<String, Block> out = new LinkedHashMap<String, Block>();
        Block block = SuppliedShapes.create(row);
        name(block, row.name);
        out.put(row.name, block);
        if (block instanceof SuppliedShapes.Slab) {
            Block full = SuppliedShapes.doubleSlab(row, (SuppliedShapes.Slab) block);
            name(full, row.doubleSlab());
            out.put(row.doubleSlab(), full);
        }
        if (switchedOff(row)) {
            for (Block b : out.values()) {
                b.setCreativeTab(null);
            }
        }
        return out;
    }

    @SubscribeEvent
    public static synchronized void registerItems(RegistryEvent.Register<Item> event) {
        makeItems(BLOCKS, event.getRegistry()::register);
    }

    // ---- one world's (since 1.9.0)

    /**
     * Server, before the world loads: registers the blocks the structures of its packs use and this game lacks, and
     * those this world had before ({@code <world>/backportcore/supplied_blocks.txt}), until it closes.
     *
     * @param packs false to register only the ones it had (data packs are off)
     */
    public static synchronized void worldOpened(File world, boolean packs) {
        File file = new File(world, "backportcore/supplied_blocks.txt");
        Set<String> listed = readList(file);
        Set<String> used = packs ? ModernBlockScan.packNames(world) : Collections.<String>emptySet();
        if (listed.isEmpty() && used.isEmpty()) {
            return;
        }
        Set<String> kept = new LinkedHashSet<String>(listed);
        Set<String> made = new LinkedHashSet<String>();
        for (SuppliedTable.Row row : SuppliedTable.rows().values()) {
            boolean wanted = listed.contains(row.name) || used.contains("minecraft:" + row.name) || wantedWith(row, listed, used);
            if (wanted && !BLOCKS.containsKey(row.name) && !com.exiledradio.backportcore.shared.SharedBlocks.registers(row.name) && !ownerHas(row)
                    && (listed.contains(row.name) || !providedElsewhere(row))) {
                made.add(row.name);
                kept.add(row.name);
            }
        }
        if (made.isEmpty()) {
            return;
        }
        remote = false;
        prepare(made);
        for (String path : FOR_WORLD) {
            com.exiledradio.backportcore.datapack.WorldEntries.add(ForgeRegistries.BLOCKS, BLOCKS.get(path));
        }
        for (String path : FOR_WORLD) {
            if (MADE_ITEMS.containsKey(path)) {
                com.exiledradio.backportcore.datapack.WorldEntries.add(ForgeRegistries.ITEMS, MADE_ITEMS.get(path));
            }
        }
        // 1.12.2 makes its mined, used and crafted statistics at startup (and again, as here, when a save is read).
        net.minecraft.stats.StatList.reinit();
        if (!kept.equals(listed)) {
            writeList(file, kept, "to this world for its data packs", "the world keeps them");
        }
        BackportCore.LOGGER.info("Supplied blocks: {} registered for this world's data packs.", FOR_WORLD.size());
        if (net.minecraftforge.fml.common.FMLCommonHandler.instance().getSide().isClient()) {
            com.exiledradio.backportcore.supply.client.SuppliedBlocksClient.bakeLater();
        }
    }

    /** Makes (or takes again) the blocks and items of these rows and has {@link #blocks} answer them. */
    private static void prepare(Set<String> rows) {
        com.exiledradio.backportcore.structure.ModernPalette.forget();
        Map<String, Block> fresh = new LinkedHashMap<String, Block>();
        for (String name : rows) {
            SuppliedTable.Row row = SuppliedTable.rows().get(name);
            if (row == null || BLOCKS.containsKey(name)) {
                continue;
            }
            if (!MADE.containsKey(name)) {
                fresh.putAll(create(row));
                MADE.putAll(fresh);
            }
            FOR_WORLD.add(name);
            BLOCKS.put(name, MADE.get(name));
            if ("slab".equals(row.shape)) {
                FOR_WORLD.add(row.doubleSlab());
                BLOCKS.put(row.doubleSlab(), MADE.get(row.doubleSlab()));
            }
        }
        makeItems(fresh, item -> MADE_ITEMS.put(item.getRegistryName().getPath(), item));
    }

    /** @return the paths of the blocks that are here for the open world (or the server this client is on) only */
    public static synchronized Set<String> forWorld() {
        return new LinkedHashSet<String>(FOR_WORLD);
    }

    /** The world closed, or the client left the server. */
    public static synchronized void worldClosed() {
        for (String path : FOR_WORLD) {
            BLOCKS.remove(path);
        }
        if (!FOR_WORLD.isEmpty()) {
            com.exiledradio.backportcore.structure.ModernTemplate.clearCache();
        }
        FOR_WORLD.clear();
        remote = false;
    }

    /** Server: the open world's blocks and their items, with their numbers, for clients. */
    public static synchronized net.minecraft.nbt.NBTTagCompound write() {
        net.minecraft.nbt.NBTTagCompound out = new net.minecraft.nbt.NBTTagCompound();
        for (String path : FOR_WORLD) {
            net.minecraft.nbt.NBTTagCompound n = new net.minecraft.nbt.NBTTagCompound();
            ResourceLocation id = new ResourceLocation(BackportCore.MOD_ID, path);
            n.setInteger("block", ((net.minecraftforge.registries.ForgeRegistry<Block>) ForgeRegistries.BLOCKS).getID(id));
            if (MADE_ITEMS.containsKey(path)) {
                n.setInteger("item", ((net.minecraftforge.registries.ForgeRegistry<Item>) ForgeRegistries.ITEMS).getID(id));
            }
            out.setTag(path, n);
        }
        return out;
    }

    /** Client, before the server's first chunk: its world's blocks at its numbers. */
    public static synchronized void read(net.minecraft.nbt.NBTTagCompound tag) {
        if (tag.getKeySet().isEmpty()) {
            return;
        }
        Set<String> rows = new LinkedHashSet<String>(tag.getKeySet());
        rows.retainAll(SuppliedTable.rows().keySet());
        prepare(rows);
        remote = true;
        for (String path : FOR_WORLD) {
            com.exiledradio.backportcore.datapack.WorldEntries.addRemote(ForgeRegistries.BLOCKS, BLOCKS.get(path), tag.getCompoundTag(path).getInteger("block"));
        }
        for (String path : FOR_WORLD) {
            if (MADE_ITEMS.containsKey(path)) {
                com.exiledradio.backportcore.datapack.WorldEntries.addRemote(ForgeRegistries.ITEMS, MADE_ITEMS.get(path), tag.getCompoundTag(path).getInteger("item"));
            }
        }
        net.minecraft.stats.StatList.reinit();
        com.exiledradio.backportcore.supply.client.SuppliedBlocksClient.bakeLater();
    }

    /** Client: left the server. */
    public static synchronized void clearRemote() {
        if (remote) {
            worldClosed();
        }
    }

    private static void makeItems(Map<String, Block> blocks, java.util.function.Consumer<Item> register) {
        java.util.List<Block[]> walls = new java.util.ArrayList<Block[]>();
        for (Map.Entry<String, Block> e : blocks.entrySet()) {
            Block block = e.getValue();
            Item item;
            SuppliedTable.Row tileRow = row(block);
            Item tileItem = tileRow == null || !com.exiledradio.backportcore.supply.tile.SuppliedTiles.handles(tileRow.shape) ? null
                    : com.exiledradio.backportcore.supply.tile.SuppliedTiles.item(tileRow, block, BLOCKS::get);
            if (tileItem == com.exiledradio.backportcore.supply.tile.SuppliedTiles.NO_ITEM) {
                // A wall sign: its floor sign's item, once that is registered.
                String floor = com.exiledradio.backportcore.supply.tile.SuppliedTiles.floorOf(tileRow);
                if (floor != null && BLOCKS.get(floor) != null) {
                    walls.add(new Block[] {block, BLOCKS.get(floor)});
                }
                continue;
            }
            if (tileItem != null) {
                item = tileItem;
                item.setTranslationKey(block.getTranslationKey().substring("tile.".length()));
            } else if (block instanceof SuppliedShapes.DoubleSlab) {
                continue;
            } else if (block instanceof SuppliedShapes.HalfSlab) {
                SuppliedTable.Row row = ((SuppliedShapes.Slab) block).row;
                item = new ItemSlab(block, (SuppliedShapes.Slab) block, (SuppliedShapes.Slab) BLOCKS.get(row.doubleSlab()));
            } else if (block instanceof SuppliedShapes.Door) {
                item = new SuppliedShapes.DoorItem(block);
                item.setCreativeTab(block.getCreativeTab());
            } else {
                item = new ItemBlock(block);
            }
            item.setRegistryName(block.getRegistryName());
            register.accept(item);
            ITEMS.put(block, item);
        }
        for (Block[] wall : walls) {
            Item floor = ITEMS.get(wall[1]);
            if (floor != null) {
                ITEMS.put(wall[0], floor);
            }
        }
    }

    /** @return the table row of one of Core's copies (a double slab has none), or null */
    @Nullable
    public static SuppliedTable.Row row(Block block) {
        ResourceLocation id = block.getRegistryName();
        return id == null || !BackportCore.MOD_ID.equals(id.getNamespace()) ? null : SuppliedTable.rows().get(id.getPath());
    }

    /** @return the block's item (a door's ItemDoor), or AIR */
    public static Item itemOf(Block block) {
        Item item = ITEMS.get(block);
        return item != null ? item : Item.getItemFromBlock(block);
    }

    /**
     * A structure file's properties in this block's terms: today's {@code face=floor|ceiling} on a button is 1.12.2's
     * {@code facing=up|down}.
     */
    public static Map<String, String> props(Block block, Map<String, String> props) {
        if (!(block instanceof SuppliedShapes.Button)) {
            return props;
        }
        Map<String, String> out = new LinkedHashMap<String, String>(props);
        String face = out.remove("face");
        if ("floor".equals(face)) {
            out.put("facing", "up");
        } else if ("ceiling".equals(face)) {
            out.put("facing", "down");
        }
        return out;
    }

    /**
     * {@code -Dbackportcore.suppliedcheck=true}: once every block is in, Core's copy of each row whose owner is installed
     * is built (not registered) and every state's metadata compared with the owner's state of the same properties. A
     * difference would turn blocks into the wrong state on a rename. Logs each and the total.
     *
     * @return the number of states that differ
     */
    public static int checkLayouts() {
        int rows = 0;
        int states = 0;
        int bad = 0;
        for (SuppliedTable.Row row : SuppliedTable.rows().values()) {
            // Core's own block for a name it shares (shared/SharedBlocks) is what a copy of that name becomes.
            Block owner = com.exiledradio.backportcore.shared.SharedBlocks.registers(row.name)
                    ? registered(new ResourceLocation(BackportCore.MOD_ID, row.name))
                    : row.owner == null ? null : registered(new ResourceLocation(row.owner, row.ownerName));
            if (owner == null) {
                continue;
            }
            rows++;
            int[] r = checkLayout(row, owner);
            states += r[0];
            bad += r[1];
        }
        BackportCore.LOGGER.info("Supplied block layouts: {} rows with their owner installed, {} states, {} differ.", rows, states, bad);
        return bad;
    }

    /**
     * Builds (never registers) Core's copy of one row and compares every stored state's metadata with {@code owner}'s
     * state of the same properties.
     *
     * @return {states compared, states that differ}
     * @since 1.5.1
     */
    public static int[] checkLayout(SuppliedTable.Row row, Block owner) {
        int states = 0;
        int bad = 0;
        Block copy = SuppliedShapes.create(row);
        for (net.minecraft.block.state.IBlockState state : copy.getBlockState().getValidStates()) {
            net.minecraft.block.state.IBlockState mine = copy.getStateFromMeta(copy.getMetaFromState(state));
            if (!mine.equals(state)) {
                // Not stored (a fence's connections): only the stored states are compared.
                continue;
            }
            net.minecraft.block.state.IBlockState theirs = owner.getDefaultState();
            for (Map.Entry<net.minecraft.block.properties.IProperty<?>, Comparable<?>> e : state.getProperties().entrySet()) {
                theirs = com.exiledradio.backportcore.util.BlockStates.withOrSame(theirs, e.getKey().getName(), name(e.getKey(), e.getValue()));
            }
            states++;
            int a = copy.getMetaFromState(state);
            int b = owner.getMetaFromState(theirs);
            if (a != b && !(row.shape.equals("leaves"))) {
                bad++;
                BackportCore.LOGGER.warn("Supplied block layout: {} {} is meta {}, {} has {} ({}).", row.name, state, a, owner.getRegistryName(), b, theirs);
            }
        }
        return new int[] {states, bad};
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String name(net.minecraft.block.properties.IProperty p, Comparable v) {
        return p.getName(v);
    }

    private static void name(Block block, String path) {
        block.setRegistryName(new ResourceLocation(BackportCore.MOD_ID, path));
        block.setTranslationKey(BackportCore.MOD_ID + "." + path);
    }

    /** @return true when the row's owner is installed and registered its block */
    static boolean ownerHas(SuppliedTable.Row row) {
        return row.owner != null && Loader.isModLoaded(row.owner) && registered(new ResourceLocation(row.owner, row.ownerName)) != null;
    }

    /**
     * @return true when the row's owner is installed and did not register its block: the player switched that feature
     *         off. Structures and worlds still get the copy, but no creative tab (nor JEI) lists it and nothing crafts it.
     * @since 1.9.0
     */
    static boolean switchedOff(SuppliedTable.Row row) {
        return row.owner != null && Loader.isModLoaded(row.owner) && !ownerHas(row);
    }

    /** @return true if a structure would get this block from another source today */
    private static boolean providedElsewhere(SuppliedTable.Row row) {
        try {
            ModernPalette.Resolved r = ModernPalette.resolveUpToDate("minecraft:" + row.name, Collections.<String, String>emptyMap());
            return r.via != null && !r.via.startsWith("stand-in") && !"supplied".equals(r.via);
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Nullable
    static Block registered(ResourceLocation id) {
        if (!ForgeRegistries.BLOCKS.containsKey(id)) {
            return null;
        }
        Block b = ForgeRegistries.BLOCKS.getValue(id);
        return b == Blocks.AIR ? null : b;
    }

    // ---- supplied_blocks.txt

    private static Set<String> readList(File f) {
        Set<String> out = new LinkedHashSet<String>();
        if (f.isFile()) {
            try {
                for (String line : Files.readAllLines(f.toPath(), StandardCharsets.UTF_8)) {
                    String n = line.trim();
                    if (!n.isEmpty() && !n.startsWith("#")) {
                        out.add(n.startsWith("minecraft:") ? n.substring("minecraft:".length()) : n);
                    }
                }
            } catch (IOException e) {
                BackportCore.LOGGER.error("Could not read {}.", f, e);
            }
        }
        return out;
    }

    private static void writeList(File f, Set<String> names, String where, String why) {
        f.getParentFile().mkdirs();
        try (PrintWriter w = new PrintWriter(f, "UTF-8")) {
            w.println("# Modern blocks Backport Core has supplied " + where + " (backportcore:<name>). Core keeps registering");
            w.println("# each of them, so " + why + ". Removing a line can remove that block from your worlds.");
            for (String n : names) {
                w.println(n);
            }
        } catch (IOException e) {
            BackportCore.LOGGER.error("Could not write {}.", f, e);
        }
    }

    // ---- renames between Core's copies and their owners'

    /** Core's copy, missing because the owner now has the block, becomes the owner's; the owner's, missing, becomes Core's. */
    @SubscribeEvent
    public static void missingBlocks(RegistryEvent.MissingMappings<Block> event) {
        for (RegistryEvent.MissingMappings.Mapping<Block> m : event.getAllMappings()) {
            if (serverWorlds(m.key)) {
                m.ignore();
                continue;
            }
            ResourceLocation to = target(m.key);
            Block block = to == null ? null : registered(to);
            if (block != null) {
                m.remap(block);
                log(m.key, to);
            }
        }
    }

    @SubscribeEvent
    public static void missingItems(RegistryEvent.MissingMappings<Item> event) {
        for (RegistryEvent.MissingMappings.Mapping<Item> m : event.getAllMappings()) {
            if (serverWorlds(m.key)) {
                m.ignore();
                continue;
            }
            ResourceLocation to = target(m.key);
            Item item = to == null || !ForgeRegistries.ITEMS.containsKey(to) ? null : ForgeRegistries.ITEMS.getValue(to);
            if (item != null) {
                m.remap(item);
                log(m.key, to);
            }
        }
    }

    /**
     * @return true for a block of ours a server has and this client lacks: its world's data packs need it, and the server
     *         names it before its first chunk ({@link com.exiledradio.backportcore.datapack.WorldPackSync})
     */
    private static boolean serverWorlds(ResourceLocation id) {
        return net.minecraftforge.fml.common.FMLCommonHandler.instance().getEffectiveSide().isClient() && BackportCore.MOD_ID.equals(id.getNamespace())
                && (SuppliedTable.rows().containsKey(id.getPath()) || id.getPath().endsWith("_double_slab"));
    }

    /** @return the name a missing one becomes: Core's to the owner's, the owner's to Core's; null for anything else */
    @Nullable
    static ResourceLocation target(ResourceLocation missing) {
        String ns = missing.getNamespace();
        String path = missing.getPath();
        for (SuppliedTable.Row row : SuppliedTable.rows().values()) {
            if (row.owner == null || com.exiledradio.backportcore.shared.SharedBlocks.registers(row.name)) {
                continue;
            }
            boolean slab = "slab".equals(row.shape);
            if (BackportCore.MOD_ID.equals(ns)) {
                if (path.equals(row.name)) {
                    return new ResourceLocation(row.owner, row.ownerName);
                }
                if (slab && path.equals(row.doubleSlab())) {
                    return new ResourceLocation(row.owner, row.ownerDoubleSlab());
                }
            } else if (row.owner.equals(ns) && block(row.name) != null) {
                if (path.equals(row.ownerName)) {
                    return new ResourceLocation(BackportCore.MOD_ID, row.name);
                }
                if (slab && path.equals(row.ownerDoubleSlab())) {
                    return new ResourceLocation(BackportCore.MOD_ID, row.doubleSlab());
                }
            }
        }
        return null;
    }

    private static void log(ResourceLocation from, ResourceLocation to) {
        remapped++;
        BackportCore.LOGGER.info("Supplied blocks: {} is now {}.", from, to);
    }
}
