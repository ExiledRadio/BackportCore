package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.block.BlockJigsaw;
import com.exiledradio.backportcore.block.CoreBlocks;
import com.exiledradio.backportcore.duplicate.DuplicateBlocks;
import com.exiledradio.backportcore.util.BlockStates;
import com.exiledradio.backportcore.util.ResourceIds;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.structure.template.Template;
import net.minecraft.world.gen.structure.template.TemplateManager;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Structure files in today's format, from 1.12.2's: what today's Java Edition loads with a structure block. Since 1.6.0.
 *
 * <p>When 1.12.2's structure block saves {@code <world>/structures/<path>.nbt} ({@code TemplateManager.writeTemplate},
 * patch P98), a copy goes to {@code <world>/generated/<namespace>/structure/<path>.nbt}, where today's game keeps a
 * world's saved structures. The 1.12.2 file is not touched. {@code /backportcore export-structure} converts files saved
 * before. Off with {@code structure.exportModern} in Core's config.
 *
 * <h2>What the copy holds</h2>
 * <ul>
 * <li>{@code DataVersion} of the newest release Core's tables are from ({@link ModernIds#dataVersion()}, 26.3's 5023),
 * so today's game runs no fixer on it;</li>
 * <li>every block as today's id and properties: Minecraft's Flattening table read forwards (the table
 * {@link ModernPalette} reads backwards), with the properties 1.12.2 works out from neighbors (stair shapes, fence
 * sides, the upper half of a door or a tall flower) taken from the template itself, and the blocks 1.13 split out of a
 * tile entity (bed and banner colors, skull types, flower pot contents, note block notes) named from the tile's data;
 * every property checked against today's block, missing ones given today's defaults;</li>
 * <li>blocks of the backports and other mods as the vanilla block they stand for, where Core's reader would make that
 * block back from it ({@code cavesandcliffsbackport:deepslate} is {@code minecraft:deepslate}); others keep their id,
 * logged;</li>
 * <li>block entities and entities in today's form ({@link ModernNbt}): ids, item stacks with components, sign text,
 * banner patterns, spawner data, jigsaw fields. Entities today's game does not have are left out, logged.</li>
 * </ul>
 * Every block is read back through {@link ModernPalette} as the copy is made; one that would not come back as itself
 * is logged.
 */
public final class ModernExport {

    /** A converted file and what was noticed on the way. */
    public static final class Result {
        public final NBTTagCompound tag;
        /** Blocks kept under a mod's id, entities left out, blocks that would not come back as themselves. */
        public final List<String> notes;

        Result(NBTTagCompound tag, List<String> notes) {
            this.tag = tag;
            this.notes = Collections.unmodifiableList(notes);
        }
    }

    /** One palette entry in today's terms. */
    static final class State {
        final String name;
        final Map<String, String> props;

        State(String name, Map<String, String> props) {
            this.name = name;
            this.props = props;
        }

        String text() {
            if (this.props.isEmpty()) {
                return this.name;
            }
            StringBuilder b = new StringBuilder(this.name).append('[');
            boolean first = true;
            for (Map.Entry<String, String> e : this.props.entrySet()) {
                b.append(first ? "" : ",").append(e.getKey()).append('=').append(e.getValue());
                first = false;
            }
            return b.append(']').toString();
        }

        /** Today's {@code NbtUtils.writeBlockState}: {@code id} and {@code properties} (26.1 renamed {@code Name} and {@code Properties}). */
        NBTTagCompound tag() {
            NBTTagCompound t = new NBTTagCompound();
            t.setString("id", this.name);
            if (!this.props.isEmpty()) {
                NBTTagCompound p = new NBTTagCompound();
                for (Map.Entry<String, String> e : this.props.entrySet()) {
                    p.setString(e.getKey(), e.getValue());
                }
                t.setTag("properties", p);
            }
            return t;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof State && ((State) o).name.equals(this.name) && ((State) o).props.equals(this.props);
        }

        @Override
        public int hashCode() {
            return this.name.hashCode() * 31 + this.props.hashCode();
        }
    }

    /** Notes for one file, each once. */
    static final class Notes {
        private final Set<String> lines = new LinkedHashSet<String>();

        void add(String line) {
            this.lines.add(line);
        }

        List<String> list() {
            return new ArrayList<String>(this.lines);
        }
    }

    private static final String[] DOUBLE_PLANTS = {"sunflower", "sunflower", "syringa", "lilac", "double_grass", "tall_grass",
            "double_fern", "large_fern", "double_rose", "rose_bush", "paeonia", "peony"};
    static final String[] SKULLS = {"skeleton_skull", "wither_skeleton_skull", "zombie_head", "player_head", "creeper_head",
            "dragon_head"};
    static final String[] WALL_SKULLS = {"skeleton_wall_skull", "wither_skeleton_wall_skull", "zombie_wall_head",
            "player_wall_head", "creeper_wall_head", "dragon_wall_head"};

    /** 1.12.2 state text ({@code minecraft:oak_stairs[facing=east,half=bottom,shape=straight]}) to its Flattening entry. */
    private static Map<String, Ref> reverse;
    /** Blocks a backport maps from a vanilla name ({@link ModernPalette#map}), to that name. */
    private static Map<Block, String> mapped;

    private static final class Ref {
        final String modern;
        final Flattening.Entry entry;
        /** The properties whose value differs between the entry's 1.12.2 combinations: worked out from neighbors. */
        final Set<String> varying;

        Ref(String modern, Flattening.Entry entry, Set<String> varying) {
            this.modern = modern;
            this.entry = entry;
            this.varying = varying;
        }
    }

    private ModernExport() {
    }

    // ---- files

    /** @return where today's game keeps a world's saved structure: {@code <world>/generated/<namespace>/structure/<path>.nbt} */
    public static File modernFile(File worldRoot, ResourceLocation id) {
        return new File(worldRoot, "generated/" + id.getNamespace() + "/structure/" + id.getPath() + ".nbt");
    }

    /** The running {@code writeTemplate}'s manager, server and id, from P98's head hook to its return hook. */
    private static final ThreadLocal<Object[]> WRITING = new ThreadLocal<Object[]>();

    /** Patch P98's head hook: remembers what {@code TemplateManager.writeTemplate} was asked to save. */
    public static void beforeWriteTemplate(TemplateManager manager, @Nullable MinecraftServer server, ResourceLocation id) {
        WRITING.set(new Object[] {manager, server, id});
    }

    /** Patch P98's return hook: the save's result, for the call {@link #beforeWriteTemplate} saw start. */
    public static void afterWriteTemplate(boolean saved) {
        Object[] call = WRITING.get();
        WRITING.remove();
        if (call != null) {
            afterWriteTemplate(saved, (TemplateManager) call[0], (MinecraftServer) call[1], (ResourceLocation) call[2]);
        }
    }

    /**
     * Runs after 1.12.2's {@code TemplateManager.writeTemplate}. Writes the modern copy of a template the world's own
     * manager saved (a structure block's Save, Core's tools). Never throws: the 1.12.2 save has happened.
     */
    static void afterWriteTemplate(boolean saved, TemplateManager manager, @Nullable MinecraftServer server, ResourceLocation id) {
        if (!saved || server == null || !CoreConfig.structure.exportModern) {
            return;
        }
        try {
            WorldServer overworld = server.getWorld(0);
            if (overworld == null || overworld.getStructureTemplateManager() != manager) {
                // Another mod's own manager: its files are its business.
                return;
            }
            Template template = manager.get(server, id);
            if (template == null) {
                return;
            }
            export(overworld.getSaveHandler().getWorldDirectory(), id, template.writeToNBT(new NBTTagCompound()));
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("Could not write today's copy of structure {}; the 1.12.2 file is saved.", id, e);
        }
    }

    /**
     * Converts a 1.12.2 template and writes it to {@link #modernFile}. Logs what it noticed.
     *
     * @return the result, or null if the file could not be written
     */
    @Nullable
    public static Result export(File worldRoot, ResourceLocation id, NBTTagCompound legacy) {
        Result result = convert(legacy);
        File out = modernFile(worldRoot, id);
        try {
            File dir = out.getParentFile();
            if (!dir.isDirectory() && !dir.mkdirs()) {
                throw new IOException("could not make " + dir);
            }
            try (OutputStream stream = new FileOutputStream(out)) {
                CompressedStreamTools.writeCompressed(result.tag, stream);
            }
        } catch (Exception e) {
            BackportCore.LOGGER.error("Could not write today's copy of structure {} to {}.", id, out, e);
            return null;
        }
        // A jigsaw block's Generate reads the world's files: let it see this one.
        ModernTemplate.forgetWorldTemplates();
        if (result.notes.isEmpty()) {
            BackportCore.LOGGER.info("Structure {}: wrote today's copy ({} {}) to {}.", id, ModernIds.version(), ModernIds.dataVersion(), out);
        } else {
            BackportCore.LOGGER.warn("Structure {}: wrote today's copy ({} {}) to {}, with {} note(s):", id, ModernIds.version(),
                    ModernIds.dataVersion(), out, result.notes.size());
            for (String note : result.notes) {
                BackportCore.LOGGER.warn("  {}", note);
            }
        }
        return result;
    }

    /**
     * Converts every 1.12.2 file in {@code <world>/structures/} whose name matches.
     *
     * @param name a path ({@code house}, {@code town/house}), {@code *} for all, or a folder ending in {@code /*}
     * @param namespace the namespace today's copies go under ({@code minecraft}, as a structure block names them)
     * @param report one line per file
     * @return how many files were written
     */
    public static int exportSaved(File worldRoot, String name, String namespace, List<String> report) {
        File folder = new File(worldRoot, "structures");
        List<String> paths = savedNames(worldRoot);
        int written = 0;
        for (String path : paths) {
            if (!matches(name, path)) {
                continue;
            }
            ResourceLocation id = new ResourceLocation(namespace, path);
            NBTTagCompound legacy;
            try (InputStream in = new FileInputStream(new File(folder, path + ".nbt"))) {
                legacy = CompressedStreamTools.readCompressed(in);
            } catch (Exception e) {
                report.add(path + ": could not be read (" + e.getMessage() + ")");
                continue;
            }
            if (legacy.getInteger("DataVersion") > 1343) {
                report.add(path + ": already in a newer format (DataVersion " + legacy.getInteger("DataVersion") + "), left alone");
                continue;
            }
            Result r = export(worldRoot, id, legacy);
            if (r == null) {
                report.add(path + ": could not be written");
            } else {
                written++;
                report.add(path + " -> generated/" + namespace + "/structure/" + path + ".nbt"
                        + (r.notes.isEmpty() ? "" : " (" + r.notes.size() + " note(s), see the log)"));
            }
        }
        return written;
    }

    /** @return the paths of every 1.12.2 file in {@code <world>/structures/}, sorted */
    public static List<String> savedNames(File worldRoot) {
        List<String> paths = new ArrayList<String>();
        collect(new File(worldRoot, "structures"), "", paths);
        Collections.sort(paths);
        return paths;
    }

    private static boolean matches(String name, String path) {
        if ("*".equals(name)) {
            return true;
        }
        if (name.endsWith("/*")) {
            return path.startsWith(name.substring(0, name.length() - 1));
        }
        return name.equals(path);
    }

    private static void collect(File dir, String prefix, List<String> out) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            if (f.isDirectory()) {
                collect(f, prefix + f.getName() + "/", out);
            } else if (f.getName().endsWith(".nbt")) {
                out.add(prefix + f.getName().substring(0, f.getName().length() - 4));
            }
        }
    }

    // ---- conversion

    /** Converts a template 1.12.2 wrote ({@code Template.writeToNBT}) to today's format. */
    public static Result convert(NBTTagCompound legacy) {
        Notes notes = new Notes();
        NBTTagCompound out = new NBTTagCompound();

        NBTTagList legacyPalette = legacy.getTagList("palette", Constants.NBT.TAG_COMPOUND);
        IBlockState[] palette = new IBlockState[legacyPalette.tagCount()];
        for (int i = 0; i < palette.length; i++) {
            palette[i] = NBTUtil.readBlockState(legacyPalette.getCompoundTagAt(i));
        }

        NBTTagList blocks = legacy.getTagList("blocks", Constants.NBT.TAG_COMPOUND);
        Map<BlockPos, IBlockState> states = new HashMap<BlockPos, IBlockState>();
        List<BlockPos> order = new ArrayList<BlockPos>();
        Map<BlockPos, NBTTagCompound> tiles = new HashMap<BlockPos, NBTTagCompound>();
        for (int i = 0; i < blocks.tagCount(); i++) {
            NBTTagCompound b = blocks.getCompoundTagAt(i);
            NBTTagList p = b.getTagList("pos", Constants.NBT.TAG_INT);
            BlockPos pos = new BlockPos(p.getIntAt(0), p.getIntAt(1), p.getIntAt(2));
            int index = b.getInteger("state");
            IBlockState state = index >= 0 && index < palette.length ? palette[index] : Blocks.AIR.getDefaultState();
            if (!states.containsKey(pos)) {
                order.add(pos);
            }
            states.put(pos, state);
            if (b.hasKey("nbt", Constants.NBT.TAG_COMPOUND)) {
                tiles.put(pos, b.getCompoundTag("nbt"));
            }
        }

        TemplateAccess access = new TemplateAccess(states);
        Map<State, Integer> ids = new LinkedHashMap<State, Integer>();
        Map<IBlockState, Boolean> checked = new IdentityHashMap<IBlockState, Boolean>();
        NBTTagList outBlocks = new NBTTagList();
        for (BlockPos pos : order) {
            IBlockState stored = states.get(pos);
            NBTTagCompound tile = tiles.get(pos);
            IBlockState actual = access.actual(stored, pos);
            State state = state(stored, actual, tile, notes);
            if (tile == null && !checked.containsKey(stored)) {
                checked.put(stored, Boolean.TRUE);
                check(stored, state, null, notes);
            } else if (tile != null) {
                check(stored, state, tile, notes);
            }
            Integer id = ids.get(state);
            if (id == null) {
                id = ids.size();
                ids.put(state, id);
            }
            NBTTagCompound b = new NBTTagCompound();
            b.setTag("pos", ints(pos.getX(), pos.getY(), pos.getZ()));
            b.setInteger("state", id);
            if (tile != null) {
                NBTTagCompound modern = ModernNbt.blockEntity(state.name, tile, notes);
                if (modern != null) {
                    b.setTag("nbt", modern);
                }
            }
            outBlocks.appendTag(b);
        }
        NBTTagList outPalette = new NBTTagList();
        for (State s : ids.keySet()) {
            outPalette.appendTag(s.tag());
        }

        NBTTagList entities = legacy.getTagList("entities", Constants.NBT.TAG_COMPOUND);
        NBTTagList outEntities = new NBTTagList();
        for (int i = 0; i < entities.tagCount(); i++) {
            NBTTagCompound e = entities.getCompoundTagAt(i);
            NBTTagCompound nbt = ModernNbt.entity(e.getCompoundTag("nbt"), notes);
            if (nbt == null) {
                continue;
            }
            NBTTagCompound o = new NBTTagCompound();
            o.setTag("pos", e.getTag("pos").copy());
            o.setTag("blockPos", e.getTag("blockPos").copy());
            o.setTag("nbt", nbt);
            outEntities.appendTag(o);
        }

        // Today's StructureTemplate.save order: blocks, palette, entities, size, DataVersion.
        out.setTag("blocks", outBlocks);
        out.setTag("palette", outPalette);
        out.setTag("entities", outEntities);
        out.setTag("size", legacy.getTagList("size", Constants.NBT.TAG_INT).copy());
        out.setInteger("DataVersion", ModernIds.dataVersion());
        return new Result(out, notes.list());
    }

    /** @return a block state as today's commands write it, for a 1.12.2 one written the same way; unchanged if 1.12.2 has no such block */
    public static String stateText(String legacyText) {
        Map<String, String> props = new LinkedHashMap<String, String>();
        String name = Flattening.parse(legacyText.trim(), props);
        Block block = Block.getBlockFromName(name);
        if (block == null || (block == Blocks.AIR && !"minecraft:air".equals(ResourceIds.full(name)))) {
            return legacyText;
        }
        IBlockState state = block.getDefaultState();
        for (Map.Entry<String, String> e : props.entrySet()) {
            state = BlockStates.withOrSame(state, e.getKey(), e.getValue());
        }
        return state(state, state, null, new Notes()).text();
    }

    /** @return today's block id for a 1.12.2 block state ({@code minecraft:granite} for stone's metadata 1). Since 1.8.0. */
    public static String modernName(IBlockState state) {
        return state(state, state, null, new Notes()).name;
    }

    /**
     * @param actual the state with its neighbors read ({@code getActualState}), for stairs' shape and the like
     * @return today's block id and properties for a 1.12.2 block state ({@code minecraft:oak_stairs[facing=east,...]}).
     *         For the command engine's block predicates. Since 1.9.0.
     */
    public static String modernStateText(IBlockState stored, IBlockState actual) {
        return state(stored, actual, null, new Notes()).text();
    }

    /** Today's palette entry for a 1.12.2 block. */
    static State state(IBlockState stored, IBlockState actual, @Nullable NBTTagCompound tile, Notes notes) {
        Block block = stored.getBlock();
        ResourceLocation rl = block.getRegistryName();
        if (rl == null) {
            return new State("minecraft:air", Collections.<String, String>emptyMap());
        }
        if (CoreBlocks.JIGSAW_ID.equals(rl)) {
            Map<String, String> p = new TreeMap<String, String>();
            p.put("orientation", stored.getValue(BlockJigsaw.ORIENTATION).getName());
            return new State("minecraft:jigsaw", p);
        }
        if ("minecraft".equals(rl.getNamespace())) {
            State special = special(rl.getPath(), stored, actual, tile);
            if (special != null) {
                return new State(special.name, ModernIds.normalize(special.name, special.props));
            }
            State flat = flattened(rl.toString(), stored, actual);
            if (flat != null) {
                return flat;
            }
        } else {
            State modded = modded(block, rl, stored, actual);
            if (modded != null) {
                return modded;
            }
        }
        notes.add("Block " + rl + " has no counterpart in " + ModernIds.version() + ": kept under its own id");
        return new State(rl.toString(), new TreeMap<String, String>(BlockStates.props(stored)));
    }

    /** Blocks 1.13 split or renamed by data the Flattening table does not hold. */
    @Nullable
    private static State special(String path, IBlockState stored, IBlockState actual, @Nullable NBTTagCompound tile) {
        Map<String, String> sp = BlockStates.props(stored);
        Map<String, String> ap = BlockStates.props(actual);
        Map<String, String> p = new TreeMap<String, String>();
        NBTTagCompound t = tile == null ? new NBTTagCompound() : tile;
        switch (path) {
            case "flowing_water":
            case "flowing_lava":
                p.put("level", sp.get("level"));
                return new State(path.equals("flowing_water") ? "minecraft:water" : "minecraft:lava", p);
            case "double_plant": {
                String variant = ap.containsKey("variant") ? ap.get("variant") : sp.get("variant");
                for (int i = 0; i < DOUBLE_PLANTS.length; i += 2) {
                    if (DOUBLE_PLANTS[i].equals(variant)) {
                        p.put("half", sp.get("half"));
                        return new State("minecraft:" + DOUBLE_PLANTS[i + 1], p);
                    }
                }
                return null;
            }
            case "pumpkin_stem":
            case "melon_stem": {
                String facing = ap.get("facing");
                if (facing == null || "up".equals(facing)) {
                    return null;
                }
                p.put("facing", facing);
                return new State("minecraft:attached_" + path, p);
            }
            case "bed": {
                State base = flattened("minecraft:bed", stored, actual);
                if (base == null) {
                    return null;
                }
                EnumDyeColor color = EnumDyeColor.byMetadata(t.hasKey("color") ? t.getInteger("color") : EnumDyeColor.RED.getMetadata());
                return new State("minecraft:" + ModernNbt.color(color) + "_bed", base.props);
            }
            case "standing_banner":
            case "wall_banner": {
                EnumDyeColor color = EnumDyeColor.byDyeDamage(t.getInteger("Base"));
                if (path.equals("standing_banner")) {
                    p.put("rotation", sp.get("rotation"));
                    return new State("minecraft:" + ModernNbt.color(color) + "_banner", p);
                }
                p.put("facing", horizontal(sp.get("facing")));
                return new State("minecraft:" + ModernNbt.color(color) + "_wall_banner", p);
            }
            case "skull": {
                int type = Math.max(0, Math.min(SKULLS.length - 1, t.getByte("SkullType")));
                String facing = sp.get("facing");
                if (facing == null || "up".equals(facing) || "down".equals(facing)) {
                    p.put("rotation", String.valueOf(t.getByte("Rot") & 15));
                    return new State("minecraft:" + SKULLS[type], p);
                }
                p.put("facing", facing);
                return new State("minecraft:" + WALL_SKULLS[type], p);
            }
            case "flower_pot":
                return new State(ModernNbt.pottedName(t), p);
            case "noteblock":
                p.put("note", String.valueOf(Math.max(0, Math.min(24, t.getByte("note")))));
                return new State("minecraft:note_block", p);
            default:
                return null;
        }
    }

    private static String horizontal(@Nullable String facing) {
        return facing == null || "up".equals(facing) || "down".equals(facing) ? "north" : facing;
    }

    /** A 1.12.2 block through the Flattening table, properties worked out from neighbors taken from {@code actual}. */
    @Nullable
    private static State flattened(String legacyName, IBlockState stored, IBlockState actual) {
        Map<String, Ref> index = reverse();
        Ref ref = index.get(text(legacyName, BlockStates.props(actual)));
        if (ref == null) {
            ref = index.get(text(legacyName, BlockStates.props(stored)));
        }
        if (ref == null) {
            return null;
        }
        Map<String, String> props = new TreeMap<String, String>(ref.entry.modern);
        Map<String, String> ap = BlockStates.props(actual);
        for (String key : ref.varying) {
            if (props.containsKey(key) && ap.containsKey(key)) {
                props.put(key, ap.get(key));
            }
        }
        return new State(ref.modern, ModernIds.normalize(ref.modern, props));
    }

    /** A mod's block as the vanilla block it stands for, when Core's reader makes this block from that name. */
    @Nullable
    private static State modded(Block block, ResourceLocation rl, IBlockState stored, IBlockState actual) {
        Map<String, String> props = new TreeMap<String, String>(BlockStates.props(actual));
        String path = rl.getPath();
        List<String> names = new ArrayList<String>();
        String byMapping = mapped().get(block);
        if (byMapping != null) {
            names.add(byMapping);
        }
        if (stored.getPropertyKeys().contains(BlockSlab.HALF)) {
            props.put("type", stored.getValue(BlockSlab.HALF) == BlockSlab.EnumBlockHalf.TOP ? "top" : "bottom");
            props.remove("half");
        }
        if (path.endsWith("_double_slab")) {
            names.add("minecraft:" + path.substring(0, path.length() - "_double_slab".length()) + "_slab");
            props.put("type", "double");
        }
        names.add("minecraft:" + path);
        Block want = DuplicateBlocks.preferred(block);
        for (String name : names) {
            if (!ModernIds.hasBlock(name)) {
                continue;
            }
            Map<String, String> modern = ModernIds.normalize(name, props);
            ModernPalette.Resolved back = ModernPalette.resolveUpToDate(name, modern);
            if (back.state != null && DuplicateBlocks.preferred(back.state.getBlock()) == want) {
                return new State(name, modern);
            }
        }
        return null;
    }

    /** Logs a block that Core's reader would not make back from its copy. */
    private static void check(IBlockState stored, State state, @Nullable NBTTagCompound tile, Notes notes) {
        if (ModernTemplate.isJigsaw(state.name) || "minecraft:structure_block".equals(state.name)
                || "minecraft:structure_void".equals(state.name) || !ModernIds.hasBlock(state.name)) {
            return;
        }
        ModernPalette.Resolved back = ModernPalette.resolveUpToDate(state.name, state.props);
        String problem = roundTrip(stored, back, tile);
        if (problem != null) {
            notes.add("Block " + stored + " is written as " + state.text() + ", which reads back as " + problem);
        }
    }

    /** @return null if {@code back} is {@code stored} again (same block, same metadata, same split-out tile data), else what it is */
    @Nullable
    static String roundTrip(IBlockState stored, ModernPalette.Resolved back, @Nullable NBTTagCompound tile) {
        if (back.state == null) {
            return "nothing";
        }
        Block a = DuplicateBlocks.preferred(stored.getBlock());
        Block b = DuplicateBlocks.preferred(back.state.getBlock());
        boolean upperPlant = a == Blocks.DOUBLE_PLANT && b == a && stored.getValue(BlockDoublePlant.HALF)
                == BlockDoublePlant.EnumBlockHalf.UPPER && back.state.getValue(BlockDoublePlant.HALF)
                == BlockDoublePlant.EnumBlockHalf.UPPER;
        // A tall plant's upper half shows the plant below it; its metadata's facing is whatever placed it.
        if (a != b || (!upperPlant && a.getMetaFromState(stored) != b.getMetaFromState(back.state))) {
            return back.state.toString();
        }
        if (back.tile != null && tile != null) {
            for (String key : back.tile.getKeySet()) {
                if (!tile.hasKey(key)) {
                    continue;
                }
                String want = String.valueOf(tile.getTag(key));
                String have = String.valueOf(back.tile.getTag(key));
                if ("Item".equals(key)) {
                    want = ResourceIds.full(tile.getString(key));
                    have = ResourceIds.full(back.tile.getString(key));
                }
                if (!numeric(want).equals(numeric(have))) {
                    return back.state + " with " + key + " " + have + " (was " + want + ")";
                }
            }
        }
        return null;
    }

    /** {@code 3b}, {@code 3s} and {@code 3} alike. */
    private static String numeric(String nbt) {
        return nbt.matches("-?\\d+[bsL]?") ? nbt.replaceAll("[bsL]$", "") : nbt;
    }

    private static String text(String name, Map<String, String> props) {
        if (props.isEmpty()) {
            return name;
        }
        StringBuilder b = new StringBuilder(name).append('[');
        boolean first = true;
        for (Map.Entry<String, String> e : new TreeMap<String, String>(props).entrySet()) {
            b.append(first ? "" : ",").append(e.getKey()).append('=').append(e.getValue());
            first = false;
        }
        return b.append(']').toString();
    }

    private static synchronized Map<String, Ref> reverse() {
        if (reverse == null) {
            Map<String, Ref> out = new HashMap<String, Ref>();
            for (Map.Entry<String, List<Flattening.Entry>> e : new TreeMap<String, List<Flattening.Entry>>(Flattening.all()).entrySet()) {
                for (Flattening.Entry entry : e.getValue()) {
                    Set<String> varying = new LinkedHashSet<String>();
                    Map<String, String> first = entry.legacy.isEmpty() ? Collections.<String, String>emptyMap() : entry.legacy.get(0);
                    for (Map<String, String> combo : entry.legacy) {
                        for (Map.Entry<String, String> kv : combo.entrySet()) {
                            if (!kv.getValue().equals(first.get(kv.getKey()))) {
                                varying.add(kv.getKey());
                            }
                        }
                    }
                    Ref ref = new Ref(e.getKey(), entry, varying);
                    for (Map<String, String> combo : entry.legacy) {
                        String key = text(entry.legacyName, combo);
                        if (!out.containsKey(key)) {
                            out.put(key, ref);
                        }
                    }
                }
            }
            reverse = out;
        }
        return reverse;
    }

    private static synchronized Map<Block, String> mapped() {
        if (mapped == null) {
            Map<Block, String> out = new IdentityHashMap<Block, String>();
            for (String name : new TreeSet<String>(ModernPalette.mappedNames())) {
                ModernPalette.Resolved r;
                try {
                    r = ModernPalette.resolveUpToDate(name, ModernIds.normalize(name, Collections.<String, String>emptyMap()));
                } catch (RuntimeException e) {
                    continue;
                }
                if (r.state != null && !out.containsKey(r.state.getBlock())) {
                    out.put(r.state.getBlock(), name);
                }
            }
            mapped = out;
        }
        return mapped;
    }

    static NBTTagList ints(int... values) {
        NBTTagList list = new NBTTagList();
        for (int v : values) {
            list.appendTag(new NBTTagInt(v));
        }
        return list;
    }

    static NBTTagList strings(String... values) {
        NBTTagList list = new NBTTagList();
        for (String v : values) {
            list.appendTag(new NBTTagString(v));
        }
        return list;
    }

    /** The template's own blocks, air around them: what 1.12.2's {@code getActualState} sees. */
    private static final class TemplateAccess implements IBlockAccess {
        private final Map<BlockPos, IBlockState> states;

        TemplateAccess(Map<BlockPos, IBlockState> states) {
            this.states = states;
        }

        IBlockState actual(IBlockState state, BlockPos pos) {
            try {
                return state.getActualState(this, pos);
            } catch (RuntimeException e) {
                // A block that wants its tile entity or a real world: its stored state is what there is.
                return state;
            }
        }

        @Nullable
        @Override
        public TileEntity getTileEntity(BlockPos pos) {
            return null;
        }

        @Override
        public int getCombinedLight(BlockPos pos, int lightValue) {
            return 15 << 20 | 15 << 4;
        }

        @Override
        public IBlockState getBlockState(BlockPos pos) {
            IBlockState s = this.states.get(pos);
            return s == null ? Blocks.AIR.getDefaultState() : s;
        }

        @Override
        public boolean isAirBlock(BlockPos pos) {
            IBlockState s = getBlockState(pos);
            return s.getBlock().isAir(s, this, pos);
        }

        @Override
        public Biome getBiome(BlockPos pos) {
            return Biomes.PLAINS;
        }

        @Override
        public int getStrongPower(BlockPos pos, EnumFacing direction) {
            return 0;
        }

        @Override
        public WorldType getWorldType() {
            return WorldType.DEFAULT;
        }

        @Override
        public boolean isSideSolid(BlockPos pos, EnumFacing side, boolean _default) {
            IBlockState s = getBlockState(pos);
            return s.isSideSolid(this, pos, side);
        }
    }
}
