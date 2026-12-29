package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.component.Nbt;
import com.exiledradio.backportcore.entity.HangingRules;
import com.exiledradio.backportcore.mcfunction.nbt.EntityNbt;
import com.exiledradio.backportcore.supply.tile.ModernTileData;
import com.exiledradio.backportcore.util.BlockStates;
import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.waterlog.Waterloggable;
import com.exiledradio.backportcore.waterlog.Waterlogging;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityHanging;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Mirror;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Random;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * A structure file of 1.13 or any later Minecraft, read into 1.12.2 blocks as it is placed.
 *
 * <h2>Files</h2>
 * Mojang's own {@code .nbt} files, unchanged: drop {@code data/minecraft/structure/shipwreck/*.nbt}
 * from a client jar into {@code assets/<yourmod>/structures/shipwreck/} and
 * {@link #load load("yourmod:shipwreck/rightsideup_full")}. Every format since 1.13 reads: one
 * palette or several ({@code palettes}, as shipwrecks have one per wood), {@code Name}/{@code Properties}
 * or 26.1's {@code id}/{@code properties}, and today's renamed blocks (see {@link ModernPalette}).
 * Files saved by 1.12.2 itself (DataVersion below 1451) read too.
 *
 * <h2>Blocks</h2>
 * Each palette entry becomes a 1.12.2 state through {@link ModernPalette}, once, the first time the
 * template is placed. Three kinds of block never go into the world as themselves:
 * <ul>
 * <li>structure blocks in data mode are {@link #dataMarkers() markers}: the structure's own code
 * decides what goes there (a chest, a drowned). Other structure blocks and structure voids are left
 * out.</li>
 * <li>jigsaw blocks ({@code minecraft:jigsaw}, and Core's {@code backportcore:jigsaw} in a file a 1.12.2 structure
 * block saved) are {@link #jigsaws() connectors}, placed as their final state (or kept: {@link TemplatePlacement#keepJigsaws}).</li>
 * </ul>
 *
 * <h2>Placing</h2>
 * {@link #place} follows today's {@code StructureTemplate.placeInWorld}: mirror, then rotation around
 * the pivot, integrity, processors, tile entities, entities. It is written for world generation: give
 * it the chunk being populated as the {@link TemplatePlacement#clip clip} and it places that chunk's
 * part only, never loading a neighbor. Blocks that pop off without their support (a torch whose wall
 * is in the next chunk) are written in anyway, and no item drops while it places.
 */
public final class ModernTemplate {

    /** How many blocks the loaded templates may have together: about a tenth of the memory the game may use. */
    private static final long MOST_BLOCKS = Math.max(1000000L, Runtime.getRuntime().maxMemory() / 1000L);
    /** The loaded ones, the one asked for longest ago first; it is let go when they have too many blocks together. */
    private static final Map<ResourceLocation, ModernTemplate> CACHE = new LinkedHashMap<ResourceLocation, ModernTemplate>(64, 0.75F, true);
    private static long blocksLoaded;
    /** What laying out a structure needs of each template, kept. */
    private static final Map<ResourceLocation, Frame> FRAMES = new HashMap<ResourceLocation, Frame>();
    /** Templates read from the world's own files, or missing from every jar: read again by the next Generate. */
    private static final Set<ResourceLocation> FROM_WORLD = new LinkedHashSet<ResourceLocation>();

    /** 1.13's first data version (17w47a): the Flattening. Files below it use 1.12.2's names. */
    private static final int FLATTENING = 1451;

    private final ResourceLocation id;
    private final int dataVersion;
    private final BlockPos size;
    /** Palettes: for each, the name and properties of every entry. */
    private final List<String[]> names = new ArrayList<String[]>();
    private final List<List<Map<String, String>>> props = new ArrayList<List<Map<String, String>>>();
    private final PackedBlocks blocks = new PackedBlocks();
    private final List<EntityEntry> entities = new ArrayList<EntityEntry>();
    private final List<DataMarker> markers = new ArrayList<DataMarker>();
    private final List<Jigsaw> jigsaws = new ArrayList<Jigsaw>();
    /** Per palette, its entries resolved; filled on first placement. */
    @Nullable
    private ModernPalette.Resolved[][] resolved;

    /** A template without its blocks: how large it is and where another piece may join on. */
    static final class Frame {
        final BlockPos size;
        /** As today's StructureTemplate keeps blocks with data: by y, then x, then z. */
        final List<Jigsaw> jigsaws;

        Frame(ModernTemplate t) {
            this.size = t.size;
            List<Jigsaw> sorted = new ArrayList<Jigsaw>(t.jigsaws);
            sorted.sort(Comparator.<Jigsaw>comparingInt(j -> j.pos.getY()).thenComparingInt(j -> j.pos.getX()).thenComparingInt(j -> j.pos.getZ()));
            this.jigsaws = Collections.unmodifiableList(sorted);
        }

        StructureBoundingBox box(BlockPos origin, TemplatePlacement placement) {
            return boundingBox(this.size, origin, placement);
        }
    }

    /** @return the frame of a template, reading its file only the first time */
    static Frame frame(ResourceLocation id) {
        synchronized (CACHE) {
            Frame known = FRAMES.get(id);
            if (known != null) {
                return known;
            }
        }
        Frame out = new Frame(load(id));
        synchronized (CACHE) {
            FRAMES.put(id, out);
        }
        return out;
    }

    /** Lets go of the templates asked for longest ago, never of the last one. Call with the lock of {@link #CACHE}. */
    private static void makeRoom() {
        Iterator<ModernTemplate> it = CACHE.values().iterator();
        while (blocksLoaded > MOST_BLOCKS && CACHE.size() > 1 && it.hasNext()) {
            blocksLoaded -= it.next().blocks.size();
            it.remove();
        }
    }

    private static final class Entry {
        final BlockPos pos;
        final int state;
        @Nullable
        final NBTTagCompound nbt;

        Entry(BlockPos pos, int state, @Nullable NBTTagCompound nbt) {
            this.pos = pos;
            this.state = state;
            this.nbt = nbt;
        }
    }

    /**
     * The file's blocks in its order, 12 bytes each, and those with data apart: as objects they took 50, and a pack can
     * have tens of millions.
     */
    private static final class PackedBlocks implements Iterable<Entry> {
        private long[] positions = new long[16];
        private int[] states = new int[16];
        private final Map<Integer, NBTTagCompound> data = new HashMap<Integer, NBTTagCompound>();
        private int size;

        void add(BlockPos pos, int state, @Nullable NBTTagCompound nbt) {
            if (this.size == this.states.length) {
                resize(this.size * 2);
            }
            this.positions[this.size] = pos.toLong();
            this.states[this.size] = state;
            if (nbt != null) {
                this.data.put(this.size, nbt);
            }
            this.size++;
        }

        private void resize(int length) {
            this.positions = Arrays.copyOf(this.positions, length);
            this.states = Arrays.copyOf(this.states, length);
        }

        /** The last block is in. */
        void trim() {
            resize(Math.max(1, this.size));
        }

        int size() {
            return this.size;
        }

        boolean isEmpty() {
            return this.size == 0;
        }

        @Override
        public Iterator<Entry> iterator() {
            return new Iterator<Entry>() {
                private int at;

                @Override
                public boolean hasNext() {
                    return this.at < PackedBlocks.this.size;
                }

                @Override
                public Entry next() {
                    if (this.at >= PackedBlocks.this.size) {
                        throw new NoSuchElementException();
                    }
                    int i = this.at++;
                    return new Entry(BlockPos.fromLong(PackedBlocks.this.positions[i]), PackedBlocks.this.states[i], PackedBlocks.this.data.get(i));
                }
            };
        }
    }

    private static final class EntityEntry {
        final Vec3d pos;
        final BlockPos blockPos;
        final NBTTagCompound nbt;

        EntityEntry(Vec3d pos, BlockPos blockPos, NBTTagCompound nbt) {
            this.pos = pos;
            this.blockPos = blockPos;
            this.nbt = nbt;
        }
    }

    /** A structure block in data mode: a spot the structure's code fills ("chest", "drowned"). */
    public static final class DataMarker {
        /** Position in the template, before rotation. */
        public final BlockPos pos;
        public final String metadata;

        DataMarker(BlockPos pos, String metadata) {
            this.pos = pos;
            this.metadata = metadata;
        }
    }

    /** A jigsaw block: where another piece may join on. Read for jigsaw assembly. */
    public static final class Jigsaw {
        /** Position in the template, before rotation. */
        public final BlockPos pos;
        /** The face that points at the next piece, before rotation. */
        public final EnumFacing front;
        /** Which way is up for the joined piece (1.16+; up for side-facing 1.14 jigsaws), before rotation. */
        public final EnumFacing top;
        public final String name;
        public final String target;
        public final String pool;
        /** "rollable" or "aligned" (1.16+); for older files, "aligned" facing sideways, else "rollable", as today's game reads them. */
        public final String joint;
        /** The block the jigsaw becomes, as today's game writes a state. */
        public final String finalState;
        /** 1.20.3+'s {@code placement_priority} and {@code selection_priority}; 0 in older files. */
        public final int placementPriority;
        public final int selectionPriority;

        Jigsaw(BlockPos pos, EnumFacing front, EnumFacing top, String name, String target, String pool, String joint,
               String finalState, int placementPriority, int selectionPriority) {
            this.pos = pos;
            this.front = front;
            this.top = top;
            this.name = name;
            this.target = target;
            this.pool = pool;
            this.joint = joint;
            this.finalState = finalState;
            this.placementPriority = placementPriority;
            this.selectionPriority = selectionPriority;
        }
    }

    private ModernTemplate(ResourceLocation id, NBTTagCompound tag) {
        this.id = id;
        this.dataVersion = tag.getInteger("DataVersion");
        NBTTagList sizeTag = tag.getTagList("size", Constants.NBT.TAG_INT);
        this.size = sizeTag.tagCount() == 3
                ? new BlockPos(sizeTag.getIntAt(0), sizeTag.getIntAt(1), sizeTag.getIntAt(2)) : BlockPos.ORIGIN;

        if (tag.hasKey("palettes", Constants.NBT.TAG_LIST)) {
            NBTTagList palettes = tag.getTagList("palettes", Constants.NBT.TAG_LIST);
            for (int i = 0; i < palettes.tagCount(); i++) {
                NBTBase palette = palettes.get(i);
                if (palette instanceof NBTTagList) {
                    readPalette((NBTTagList) palette);
                }
            }
        } else {
            readPalette(tag.getTagList("palette", Constants.NBT.TAG_COMPOUND));
        }

        NBTTagList blockList = tag.getTagList("blocks", Constants.NBT.TAG_COMPOUND);
        String[] first = this.names.isEmpty() ? new String[0] : this.names.get(0);
        for (int i = 0; i < blockList.tagCount(); i++) {
            NBTTagCompound b = blockList.getCompoundTagAt(i);
            NBTTagList p = b.getTagList("pos", Constants.NBT.TAG_INT);
            BlockPos pos = new BlockPos(p.getIntAt(0), p.getIntAt(1), p.getIntAt(2));
            int state = b.getInteger("state");
            NBTTagCompound nbt = b.hasKey("nbt", Constants.NBT.TAG_COMPOUND) ? b.getCompoundTag("nbt") : null;
            String name = state >= 0 && state < first.length ? first[state] : "minecraft:air";
            if ("minecraft:structure_void".equals(name)) {
                continue;
            }
            if ("minecraft:structure_block".equals(name)) {
                if (nbt != null && "DATA".equalsIgnoreCase(nbt.getString("mode"))) {
                    this.markers.add(new DataMarker(pos, nbt.getString("metadata")));
                }
                continue;
            }
            if (isJigsaw(name)) {
                this.jigsaws.add(jigsaw(pos, this.props.get(0).get(state), nbt));
                continue;
            }
            this.blocks.add(pos, state, nbt);
        }
        this.blocks.trim();

        NBTTagList entityList = tag.getTagList("entities", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < entityList.tagCount(); i++) {
            NBTTagCompound e = entityList.getCompoundTagAt(i);
            NBTTagList p = e.getTagList("pos", Constants.NBT.TAG_DOUBLE);
            NBTTagList bp = e.getTagList("blockPos", Constants.NBT.TAG_INT);
            if (p.tagCount() != 3 || !e.hasKey("nbt", Constants.NBT.TAG_COMPOUND)) {
                continue;
            }
            Vec3d pos = new Vec3d(p.getDoubleAt(0), p.getDoubleAt(1), p.getDoubleAt(2));
            BlockPos blockPos = bp.tagCount() == 3 ? new BlockPos(bp.getIntAt(0), bp.getIntAt(1), bp.getIntAt(2)) : new BlockPos(pos);
            this.entities.add(new EntityEntry(pos, blockPos, e.getCompoundTag("nbt")));
        }
    }

    private void readPalette(NBTTagList list) {
        String[] palNames = new String[list.tagCount()];
        List<Map<String, String>> palProps = new ArrayList<Map<String, String>>(list.tagCount());
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound entry = list.getCompoundTagAt(i);
            String name = entry.hasKey("Name") ? entry.getString("Name") : entry.getString("id");
            NBTTagCompound p = entry.hasKey("Properties") ? entry.getCompoundTag("Properties") : entry.getCompoundTag("properties");
            Map<String, String> map = new LinkedHashMap<String, String>();
            for (String key : p.getKeySet()) {
                map.put(key, p.getString(key));
            }
            palNames[i] = ResourceIds.full(name);
            palProps.add(map);
        }
        this.names.add(palNames);
        this.props.add(palProps);
    }

    private static Jigsaw jigsaw(BlockPos pos, Map<String, String> props, @Nullable NBTTagCompound nbt) {
        EnumFacing front = EnumFacing.NORTH;
        EnumFacing top = EnumFacing.UP;
        String orientation = props.get("orientation");
        if (orientation != null && orientation.indexOf('_') > 0) {
            EnumFacing f = EnumFacing.byName(orientation.substring(0, orientation.indexOf('_')));
            EnumFacing t = EnumFacing.byName(orientation.substring(orientation.indexOf('_') + 1));
            front = f == null ? front : f;
            top = t == null ? top : t;
        } else if (props.containsKey("facing")) {
            EnumFacing f = EnumFacing.byName(props.get("facing"));
            front = f == null ? front : f;
            top = front.getAxis() == EnumFacing.Axis.Y ? EnumFacing.NORTH : EnumFacing.UP;
        }
        NBTTagCompound n = nbt == null ? new NBTTagCompound() : nbt;
        String name = n.hasKey("name") ? n.getString("name") : n.getString("attachement_type");
        // Today's JigsawBlock.canAttach: a missing or unknown joint is aligned for a side-facing jigsaw.
        String joint = n.getString("joint");
        if (!"rollable".equals(joint) && !"aligned".equals(joint)) {
            joint = front.getAxis().isHorizontal() ? "aligned" : "rollable";
        }
        String finalState = n.hasKey("final_state") ? n.getString("final_state") : "minecraft:air";
        return new Jigsaw(pos, front, top, name, n.getString("target"), n.getString("pool"), joint, finalState,
                n.getInteger("placement_priority"), n.getInteger("selection_priority"));
    }

    // ---- loading

    /**
     * @param id {@code yourmod:shipwreck/rightsideup_full}, read from
     *           {@code assets/yourmod/structures/shipwreck/rightsideup_full.nbt} (or today's folder name,
     *           {@code structure/}), else today's datapack place, {@code data/yourmod/structure/...} (or
     *           {@code structures/}) in a jar or a structure pack ({@link DataPacks})
     * @return the template; an empty one, logged, if the file is missing or unreadable
     */
    public static ModernTemplate load(ResourceLocation id) {
        synchronized (CACHE) {
            ModernTemplate known = CACHE.get(id);
            if (known != null) {
                return known;
            }
        }
        boolean[] fromWorld = {false};
        NBTTagCompound tag = file(id, fromWorld);
        ModernTemplate template;
        if (tag == null) {
            BackportCore.LOGGER.error("Structure {} is missing; it will be left out.", id);
            template = new ModernTemplate(id, new NBTTagCompound());
            fromWorld[0] = true;
        } else {
            template = read(id, tag);
        }
        synchronized (CACHE) {
            ModernTemplate before = CACHE.put(id, template);
            blocksLoaded += template.blocks.size() - (before == null ? 0 : before.blocks.size());
            makeRoom();
            if (fromWorld[0]) {
                FROM_WORLD.add(id);
            }
        }
        return template;
    }

    /** The file {@link #load} reads, or null. @param fromWorld set when it is one of the open world's own */
    @Nullable
    private static NBTTagCompound file(ResourceLocation id, boolean[] fromWorld) {
        for (String place : new String[] {"/assets/%s/structures/", "/assets/%s/structure/", "data/%s/structure/", "data/%s/structures/"}) {
            String path = String.format(place, id.getNamespace()) + id.getPath() + ".nbt";
            // Today's datapack layout (data/) is read from a jar or a structure pack (DataPacks).
            InputStream in = path.startsWith("/") ? ModernTemplate.class.getResourceAsStream(path) : DataPacks.open(path);
            if (in == null) {
                continue;
            }
            try (InputStream closed = in) {
                return CompressedStreamTools.readCompressed(closed);
            } catch (Exception e) {
                BackportCore.LOGGER.error("Could not read structure file {}.", path, e);
            }
            break;
        }
        // A template saved in this world (a 1.12.2 structure block, a world data pack): read for a jigsaw block.
        File file = WorldFiles.template(id);
        if (file != null) {
            try (InputStream in = new FileInputStream(file)) {
                fromWorld[0] = true;
                return CompressedStreamTools.readCompressed(in);
            } catch (Exception e) {
                BackportCore.LOGGER.error("Could not read structure file {}.", file, e);
            }
        }
        return null;
    }

    /**
     * A template's file as JSON with today's block names, for the packs' features. An entity's tag is its SNBT
     * ({@code snbt}) with the file's {@code DataVersion}. Since 1.9.0.
     *
     * @return null for a missing file
     */
    @Nullable
    public static JsonObject today(ResourceLocation id) {
        NBTTagCompound tag = file(id, new boolean[1]);
        if (tag == null) {
            return null;
        }
        ModernTemplate t = read(id, tag);
        JsonObject out = new JsonObject();
        out.add("size", list(t.size.getX(), t.size.getY(), t.size.getZ()));
        JsonArray palettes = new JsonArray();
        for (int p = 0; p < t.names.size(); p++) {
            JsonArray palette = new JsonArray();
            for (int i = 0; i < t.names.get(p).length; i++) {
                palette.add(t.today(t.names.get(p)[i], t.props.get(p).get(i)));
            }
            palettes.add(palette);
        }
        out.add("palettes", palettes);
        JsonArray blocks = new JsonArray();
        NBTTagList in = tag.getTagList("blocks", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < in.tagCount(); i++) {
            NBTTagCompound b = in.getCompoundTagAt(i);
            JsonObject block = new JsonObject();
            block.add("pos", Nbt.toJson(b.getTag("pos")));
            block.addProperty("state", b.getInteger("state"));
            if (b.hasKey("nbt", Constants.NBT.TAG_COMPOUND)) {
                JsonObject data = Nbt.toJson(b.getCompoundTag("nbt")).getAsJsonObject();
                if (t.dataVersion > 0) {
                    data.addProperty("DataVersion", t.dataVersion);
                }
                block.add("nbt", data);
            }
            blocks.add(block);
        }
        out.add("blocks", blocks);
        JsonArray entities = new JsonArray();
        for (EntityEntry e : t.entities) {
            JsonObject entity = new JsonObject();
            JsonArray pos = new JsonArray();
            pos.add(e.pos.x);
            pos.add(e.pos.y);
            pos.add(e.pos.z);
            entity.add("pos", pos);
            entity.add("blockPos", list(e.blockPos.getX(), e.blockPos.getY(), e.blockPos.getZ()));
            JsonObject data = new JsonObject();
            data.addProperty("snbt", e.nbt.toString());
            data.addProperty("DataVersion", t.dataVersion);
            entity.add("nbt", data);
            entities.add(entity);
        }
        out.add("entities", entities);
        return out;
    }

    public static JsonArray list(int x, int y, int z) {
        JsonArray out = new JsonArray();
        out.add(x);
        out.add(y);
        out.add(z);
        return out;
    }

    private JsonObject today(String name, Map<String, String> props) {
        Map<String, String> p = new LinkedHashMap<String, String>(props);
        if (this.dataVersion > 0 && this.dataVersion < FLATTENING) {
            LegacyStates.Modern m = LegacyStates.modern(name, p);
            if (m != null) {
                name = m.name;
                p = m.props;
            }
        } else {
            name = Flattening.upgrade(name, p, this.dataVersion);
        }
        JsonObject out = new JsonObject();
        out.addProperty("id", name);
        JsonObject all = new JsonObject();
        for (Map.Entry<String, String> e : p.entrySet()) {
            all.addProperty(e.getKey(), e.getValue());
        }
        out.add("properties", all);
        return out;
    }

    /** @return a template read from structure NBT you already have (not cached) */
    public static ModernTemplate read(ResourceLocation id, NBTTagCompound tag) {
        return new ModernTemplate(id, tag);
    }

    // ---- what the file holds

    public ResourceLocation id() {
        return this.id;
    }

    /** @return true for a missing file, or one with no blocks and no entities */
    public boolean isEmpty() {
        return this.blocks.isEmpty() && this.entities.isEmpty() && this.markers.isEmpty() && this.jigsaws.isEmpty();
    }

    /** @return the size before rotation */
    public BlockPos size() {
        return this.size;
    }

    public int dataVersion() {
        return this.dataVersion;
    }

    /** @return how many palettes the file has (1 for most; shipwrecks have several) */
    public int palettes() {
        return Math.max(1, this.names.size());
    }

    public List<DataMarker> dataMarkers() {
        return Collections.unmodifiableList(this.markers);
    }

    public List<Jigsaw> jigsaws() {
        return Collections.unmodifiableList(this.jigsaws);
    }

    /** @return every block name of the file that nothing provides here, for tests and logs */
    public Set<String> unresolvedBlocks() {
        Set<String> out = new LinkedHashSet<String>();
        ModernPalette.Resolved[][] all = resolved();
        for (int p = 0; p < all.length; p++) {
            for (int i = 0; i < all[p].length; i++) {
                String name = this.names.get(p)[i];
                if (all[p][i].state == null && !isAir(name) && !isJigsaw(name)
                        && !"minecraft:structure_block".equals(name) && !"minecraft:structure_void".equals(name)) {
                    out.add(name);
                }
            }
        }
        for (Jigsaw jigsaw : this.jigsaws) {
            if (finalState(jigsaw) != null && finalState(jigsaw).state() == null) {
                out.add(jigsaw.finalState);
            }
        }
        return out;
    }

    /**
     * @return the block a palette entry of the given template position becomes, before any
     * processor, or null for a position the file does not fill
     */
    @Nullable
    public TemplateBlock blockAt(BlockPos local, int palette) {
        for (Entry entry : this.blocks) {
            if (entry.pos.equals(local)) {
                return block(entry, Math.min(Math.max(palette, 0), palettes() - 1));
            }
        }
        return null;
    }

    /**
     * Every block of the file in one palette, before any processor: its position in the template and
     * the block. Jigsaw blocks, structure blocks and structure voids are not among them. Since 1.1.0.
     */
    public void forEachBlock(int palette, BiConsumer<BlockPos, TemplateBlock> action) {
        int p = Math.min(Math.max(palette, 0), palettes() - 1);
        for (Entry entry : this.blocks) {
            action.accept(entry.pos, block(entry, p));
        }
    }

    // ---- geometry: today's StructureTemplate.transform

    /** @return where a template position ends up, relative to the origin */
    public static BlockPos transform(BlockPos local, Mirror mirror, Rotation rotation, BlockPos pivot) {
        int x = local.getX();
        int y = local.getY();
        int z = local.getZ();
        boolean mirrored = true;
        switch (mirror) {
            case LEFT_RIGHT:
                z = -z;
                break;
            case FRONT_BACK:
                x = -x;
                break;
            default:
                mirrored = false;
        }
        int px = pivot.getX();
        int pz = pivot.getZ();
        switch (rotation) {
            case COUNTERCLOCKWISE_90:
                return new BlockPos(px - pz + z, y, px + pz - x);
            case CLOCKWISE_90:
                return new BlockPos(px + pz - z, y, pz - px + x);
            case CLOCKWISE_180:
                return new BlockPos(px + px - x, y, pz + pz - z);
            default:
                return mirrored ? new BlockPos(x, y, z) : local;
        }
    }

    /** @return where an entity's template position ends up, relative to the origin */
    public static Vec3d transform(Vec3d local, Mirror mirror, Rotation rotation, BlockPos pivot) {
        double x = local.x;
        double y = local.y;
        double z = local.z;
        boolean mirrored = true;
        switch (mirror) {
            case LEFT_RIGHT:
                z = 1.0D - z;
                break;
            case FRONT_BACK:
                x = 1.0D - x;
                break;
            default:
                mirrored = false;
        }
        int px = pivot.getX();
        int pz = pivot.getZ();
        switch (rotation) {
            case COUNTERCLOCKWISE_90:
                return new Vec3d(px - pz + z, y, px + pz + 1 - x);
            case CLOCKWISE_90:
                return new Vec3d(px + pz + 1 - z, y, pz - px + x);
            case CLOCKWISE_180:
                return new Vec3d(px + px + 1 - x, y, pz + pz + 1 - z);
            default:
                return mirrored ? new Vec3d(x, y, z) : local;
        }
    }

    /** @return a template position in the world */
    public static BlockPos worldPos(BlockPos origin, BlockPos local, TemplatePlacement placement) {
        return transform(local, placement.mirror, placement.rotation, placement.pivot).add(origin);
    }

    /** @return the box this template fills in the world */
    public StructureBoundingBox boundingBox(BlockPos origin, TemplatePlacement placement) {
        return boundingBox(this.size, origin, placement);
    }

    private static StructureBoundingBox boundingBox(BlockPos size, BlockPos origin, TemplatePlacement placement) {
        if (size.getX() <= 0 || size.getY() <= 0 || size.getZ() <= 0) {
            return new StructureBoundingBox(origin, origin);
        }
        BlockPos a = worldPos(origin, BlockPos.ORIGIN, placement);
        BlockPos b = worldPos(origin, size.add(-1, -1, -1), placement);
        return new StructureBoundingBox(a, b);
    }

    // ---- placing

    /**
     * Places the template, or the part of it inside the placement's clip.
     *
     * @param origin where the template's corner (0, 0, 0) goes, before rotation around the pivot
     * @return how many blocks were placed
     */
    public int place(World world, BlockPos origin, TemplatePlacement placement) {
        // Today's StructureTemplate.placeInWorld counts jigsaw blocks among the palette's blocks, so a template
        // of nothing but jigsaws (bastion/blocks/gold, for one) still places their final states.
        if (this.blocks.isEmpty() && this.entities.isEmpty() && this.jigsaws.isEmpty()) {
            return 0;
        }
        int palette = placement.palette >= 0 ? Math.min(placement.palette, palettes() - 1)
                : palettes() == 1 ? 0 : new Random(positionSeed(origin) ^ placement.seed).nextInt(palettes());
        StructureBoundingBox clip = placement.clip;
        int placed = 0;

        boolean restoring = world.restoringBlockSnapshots;
        // No block placed here drops an item: a torch placed before its wall would otherwise pop off as one.
        world.restoringBlockSnapshots = true;
        try {
            for (Entry entry : this.blocks) {
                BlockPos pos = worldPos(origin, entry.pos, placement);
                // Gravity moves a block up or down only: the column decides first, so no other chunk is read.
                if (clip != null && (pos.getX() < clip.minX || pos.getX() > clip.maxX || pos.getZ() < clip.minZ || pos.getZ() > clip.maxZ)) {
                    continue;
                }
                BlockPos at = onSurface(pos, entry.pos, placement);
                if (clip != null && !clip.isVecInside(at)) {
                    continue;
                }
                if (place(world, pos, at, block(entry, palette), placement)) {
                    placed++;
                }
            }
            for (Jigsaw jigsaw : this.jigsaws) {
                BlockPos pos = worldPos(origin, jigsaw.pos, placement);
                // Gravity moves a block up or down only: the column decides first, so no other chunk is read.
                if (clip != null && (pos.getX() < clip.minX || pos.getX() > clip.maxX || pos.getZ() < clip.minZ || pos.getZ() > clip.maxZ)) {
                    continue;
                }
                BlockPos at = onSurface(pos, jigsaw.pos, placement);
                if (clip != null && !clip.isVecInside(at)) {
                    continue;
                }
                TemplateBlock b = placement.keepJigsaws ? kept(jigsaw) : finalState(jigsaw);
                if (b != null && place(world, pos, at, b, placement)) {
                    placed++;
                }
            }
        } finally {
            world.restoringBlockSnapshots = restoring;
        }

        if (placement.entities) {
            spawnAll(world, origin, placement);
        }
        return placed;
    }

    private void spawnAll(World world, BlockPos origin, TemplatePlacement placement) {
        StructureBoundingBox clip = placement.clip;
        for (EntityEntry entry : this.entities) {
            BlockPos blockPos = worldPos(origin, entry.blockPos, placement);
            if (clip != null && !clip.isVecInside(blockPos)) {
                continue;
            }
            Vec3d pos = transform(entry.pos, placement.mirror, placement.rotation, placement.pivot)
                    .add(origin.getX(), origin.getY(), origin.getZ());
            spawn(world, entry.nbt, pos, blockPos, placement);
        }
    }

    /** The blocks of one palette in the order today's game places them, jigsaws among them. */
    private static final class Ordered {
        final BlockPos local;
        @Nullable
        final Entry entry;
        @Nullable
        final Jigsaw jigsaw;

        Ordered(BlockPos local, @Nullable Entry entry, @Nullable Jigsaw jigsaw) {
            this.local = local;
            this.entry = entry;
            this.jigsaw = jigsaw;
        }
    }

    @Nullable
    private volatile Ordered[][] ordered;

    /** Today's {@code buildInfoList}: full blocks, then the others, then those with data; each by y, x, z. */
    private Ordered[] ordered(int palette) {
        Ordered[][] all = this.ordered;
        if (all == null) {
            all = new Ordered[palettes()][];
            this.ordered = all;
        }
        Ordered[] known = all[palette];
        if (known != null) {
            return known;
        }
        List<Ordered> full = new ArrayList<Ordered>();
        List<Ordered> other = new ArrayList<Ordered>();
        List<Ordered> data = new ArrayList<Ordered>();
        for (Entry e : this.blocks) {
            IBlockState state = e.nbt != null ? null : block(e, palette).state();
            (e.nbt != null ? data : state == null || state.isFullCube() ? full : other).add(new Ordered(e.pos, e, null));
        }
        for (Jigsaw j : this.jigsaws) {
            data.add(new Ordered(j.pos, null, j));
        }
        Comparator<Ordered> byPlace = Comparator.<Ordered>comparingInt(o -> o.local.getY())
                .thenComparingInt(o -> o.local.getX()).thenComparingInt(o -> o.local.getZ());
        full.sort(byPlace);
        other.sort(byPlace);
        data.sort(byPlace);
        full.addAll(other);
        full.addAll(data);
        known = full.toArray(new Ordered[0]);
        all[palette] = known;
        return known;
    }

    /** Water a piece was placed into: today's {@code lockedFluids} and {@code toFill}. */
    private static final class Water {
        final Set<BlockPos> locked = new HashSet<BlockPos>();
        final List<BlockPos> toFill = new ArrayList<BlockPos>();
    }

    private static final EnumFacing[] FLOWS_FROM = {EnumFacing.UP, EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST};

    /**
     * 26.4's {@code StructureTemplate.placeInWorld} for a data pack's pool element: every block through the processors
     * in their order, then those that look at the whole piece, then placed, then water let in from beside.
     *
     * @return how many blocks were placed
     */
    int placeElement(World world, BlockPos origin, TemplatePlacement placement, List<ModernProcessors.Step> steps) {
        StructureBoundingBox clip = placement.clip;
        int placed = 0;
        if (!placement.noBlocks) {
            boolean whole = false;
            for (ModernProcessors.Step s : steps) {
                whole |= s.wholePiece();
            }
            int palette = palettes() == 1 ? 0 : new Random(positionSeed(origin)).nextInt(palettes());
            List<ModernProcessors.Placing> all = new ArrayList<ModernProcessors.Placing>();
            for (Ordered o : ordered(palette)) {
                BlockPos pos = worldPos(origin, o.local, placement);
                if (clip != null && !whole && (pos.getX() < clip.minX || pos.getX() > clip.maxX || pos.getZ() < clip.minZ || pos.getZ() > clip.maxZ)) {
                    continue;
                }
                TemplateBlock b = o.entry != null ? block(o.entry, palette) : placement.keepJigsaws ? kept(o.jigsaw) : finalState(o.jigsaw);
                if (b == null) {
                    continue;
                }
                ModernProcessors.Placing p = new ModernProcessors.Placing(o.local, pos, b);
                boolean keep = true;
                for (ModernProcessors.Step s : steps) {
                    if (!s.process(world, p)) {
                        keep = false;
                        break;
                    }
                }
                if (keep) {
                    all.add(p);
                }
            }
            for (ModernProcessors.Step s : steps) {
                s.finish(world, origin, all);
            }
            Water water = placement.keepWater ? new Water() : null;
            boolean restoring = world.restoringBlockSnapshots;
            world.restoringBlockSnapshots = true;
            try {
                for (ModernProcessors.Placing p : all) {
                    if ((clip == null || clip.isVecInside(p.pos)) && !world.isOutsideBuildHeight(p.pos)
                            && set(world, p.pos, p.block, placement, water)) {
                        placed++;
                    }
                }
                if (water != null) {
                    fill(world, water, placement.flags);
                }
            } finally {
                world.restoringBlockSnapshots = restoring;
            }
        }
        if (placement.entities) {
            spawnAll(world, origin, placement);
        }
        return placed;
    }

    /** Blocks that can hold water take it from a source above or beside them, as long as any does. */
    private static void fill(World world, Water water, int flags) {
        boolean filled = true;
        while (filled && !water.toFill.isEmpty()) {
            filled = false;
            for (Iterator<BlockPos> it = water.toFill.iterator(); it.hasNext(); ) {
                BlockPos pos = it.next();
                for (EnumFacing side : FLOWS_FROM) {
                    BlockPos from = pos.offset(side);
                    if (world.isBlockLoaded(from) && !water.locked.contains(from) && Waterlogging.hasWaterSource(world, from)) {
                        Waterlogging.setWater(world, pos, true, flags);
                        filled = true;
                        it.remove();
                        break;
                    }
                }
            }
        }
    }

    /** @return the jigsaw block itself, its data kept (today's {@code keepJigsaws}) */
    private static TemplateBlock kept(Jigsaw jigsaw) {
        Map<String, String> p = new LinkedHashMap<String, String>();
        p.put("orientation", jigsaw.front.getName() + "_" + jigsaw.top.getName());
        ModernPalette.Resolved r = ModernPalette.resolve("minecraft:jigsaw", p, Integer.MAX_VALUE);
        NBTTagCompound tile = new NBTTagCompound();
        tile.setString("name", jigsaw.name);
        tile.setString("target", jigsaw.target);
        tile.setString("pool", jigsaw.pool);
        tile.setString("final_state", jigsaw.finalState);
        tile.setString("joint", jigsaw.joint);
        tile.setInteger("placement_priority", jigsaw.placementPriority);
        tile.setInteger("selection_priority", jigsaw.selectionPriority);
        return new TemplateBlock("minecraft:jigsaw", p, r.state, tile, false);
    }

    /**
     * Today's {@code JigsawReplacementProcessor}: the jigsaw's {@code final_state}, read as today's game writes a state
     * (or as 1.12.2 names a block, for one typed into a jigsaw in this game); a structure void places nothing.
     */
    @Nullable
    private static TemplateBlock finalState(Jigsaw jigsaw) {
        Map<String, String> p = new LinkedHashMap<String, String>();
        String n = ResourceIds.full(Flattening.parse(jigsaw.finalState.trim(), p));
        if ("minecraft:structure_void".equals(n)) {
            return null;
        }
        ModernPalette.Resolved r = ModernPalette.resolve(n, p, Integer.MAX_VALUE);
        if (r.state == null) {
            ModernPalette.Resolved own = legacy(n, p);
            if (own.state != null) {
                r = new ModernPalette.Resolved(own.state, null, r.water);
            }
        }
        return new TemplateBlock(n, p, r.state, r.tile, r.water);
    }

    /** @return true for a jigsaw block: today's, or Core's own as a 1.12.2 structure block saves it */
    static boolean isJigsaw(String name) {
        return "minecraft:jigsaw".equals(name) || "backportcore:jigsaw".equals(name);
    }

    private TemplateBlock block(Entry entry, int palette) {
        ModernPalette.Resolved[][] all = resolved();
        int p = Math.min(palette, all.length - 1);
        String name = entry.state < this.names.get(p).length ? this.names.get(p)[entry.state] : "minecraft:air";
        Map<String, String> props = entry.state < this.props.get(p).size()
                ? this.props.get(p).get(entry.state) : Collections.<String, String>emptyMap();
        if (this.dataVersion >= FLATTENING) {
            // As today's game loads an older file: its processors' rules name a 1.16 file's grass_path dirt_path.
            name = Flattening.upgrade(ResourceIds.full(name), props, this.dataVersion);
        }
        ModernPalette.Resolved r = entry.state < all[p].length ? all[p][entry.state] : new ModernPalette.Resolved(null, null, false);
        NBTTagCompound tile = merge(entry.nbt, r.tile);
        return new TemplateBlock(name, new LinkedHashMap<String, String>(props), r.state, tile, r.water);
    }

    /** Today's gravity processor, where the placement follows the ground: the block's height above it. */
    private static BlockPos onSurface(BlockPos pos, BlockPos local, TemplatePlacement placement) {
        if (placement.surface == null) {
            return pos;
        }
        return new BlockPos(pos.getX(), placement.surface.applyAsInt(pos.getX(), pos.getZ()) + placement.surfaceOffset + local.getY(), pos.getZ());
    }

    /**
     * @param from where the block lands before any gravity: what the processors see, as today's do
     * @param pos where it goes
     */
    private boolean place(World world, BlockPos from, BlockPos pos, TemplateBlock block, TemplatePlacement placement) {
        if (placement.ignoreAir && "minecraft:air".equals(block.name())) {
            return false;
        }
        Random random = new Random(positionSeed(from) ^ placement.seed);
        if (placement.integrity < 1.0F && random.nextFloat() > placement.integrity) {
            return false;
        }
        TemplateBlock b = block;
        for (TemplateProcessor processor : placement.processors) {
            b = processor.process(world, from, b, random);
            if (b == null) {
                return false;
            }
        }
        return set(world, pos, b, placement, null);
    }

    /**
     * @param water the piece's water, for a data pack's piece: a source already there stays in a block that can hold
     *              it, whatever the block was. Null for the older placement, and for {@code ignore_waterlogging}
     */
    private boolean set(World world, BlockPos pos, TemplateBlock b, TemplatePlacement placement, @Nullable Water water) {
        IBlockState base = b.state();
        if (base == null) {
            return false;
        }
        boolean source = water != null && Waterlogging.hasWaterSource(world, pos);
        IBlockState state = base.withMirror(placement.mirror).withRotation(placement.rotation);
        NBTTagCompound tile = b.tile();

        TileEntity old = world.getTileEntity(pos);
        if (old != null) {
            // While a chunk is decorated nothing can drop from it, and a loot chest would roll its loot to be emptied.
            if (old instanceof IInventory && !(world instanceof DecorationRegion)) {
                ((IInventory) old).clear();
            }
            world.setBlockState(pos, Blocks.BARRIER.getDefaultState(), 4 | Waterlogging.REMOVE_WATER);
        }

        Block kind = state.getBlock();
        boolean required = kind instanceof Waterloggable && ((Waterloggable) kind).waterNeed(state) == Waterloggable.Need.REQUIRED;
        boolean wet = b.water() || required || source
                || (water == null && placement.keepWater && old == null && Waterlogging.hasWaterSource(world, pos));
        boolean done = state.getMaterial().isLiquid() || !wet
                ? Waterlogging.placeDry(world, pos, state, placement.flags)
                : Waterlogging.placeWithWater(world, pos, state, placement.flags) || world.getBlockState(pos) == state;
        IBlockState now = world.getBlockState(pos);
        if (now.getBlock() != kind) {
            // It needed support that is not there yet (the next chunk's wall): written in as it stands.
            writeRaw(world, pos, state, now);
            done = true;
        }
        if (!done) {
            return false;
        }
        if (water != null) {
            if (b.water() || required || state.getBlock() instanceof BlockLiquid
                    && state.getValue(BlockLiquid.LEVEL) == 0) {
                water.locked.add(pos);
            } else if (!source && !state.getMaterial().isLiquid() && Waterlogging.canHoldWater(state, world, pos)) {
                water.toFill.add(pos);
            }
        }
        if (tile != null) {
            TileEntity te = world.getTileEntity(pos);
            if (te != null) {
                tile.setInteger("x", pos.getX());
                tile.setInteger("y", pos.getY());
                tile.setInteger("z", pos.getZ());
                if (tile.hasKey("LootTable", Constants.NBT.TAG_STRING)) {
                    tile.setString("LootTable", ModernPalette.lootTable(tile.getString("LootTable")));
                    if (placement.lootSeeds && tile.getLong("LootTableSeed") == 0L) {
                        tile.setLong("LootTableSeed", StructureSteps.lootSeed(world, pos));
                    }
                }
                if (this.dataVersion >= FLATTENING || this.dataVersion <= 0) {
                    BlockNbt.load(te, tile, null, this.dataVersion, false);
                } else {
                    fixItems(tile);
                    ModernTileData.upgrade(tile, te, this.dataVersion);
                    te.readFromNBT(tile);
                }
                te.mirror(placement.mirror);
                te.rotate(placement.rotation);
                te.markDirty();
            }
        }
        if (b.props().containsKey("type")) {
            pairChest(world, pos, b.name(), b.props(), placement.mirror, placement.rotation);
        }
        return true;
    }

    /**
     * Today's chest halves ({@code type}: single, left, right) as Update Aquatic Backport stores them (its
     * {@code ChestPairing}): the direction to the other half, -1 for a single chest. Without it, it would join any two
     * chests side by side, or neither, by which was asked about first. Nothing else reads the tag.
     */
    public static void pairChest(World world, BlockPos pos, String name, Map<String, String> props, Mirror mirror, Rotation rotation) {
        if (!"minecraft:chest".equals(name) && !"minecraft:trapped_chest".equals(name)) {
            return;
        }
        String type = props.containsKey("type") ? props.get("type") : "single";
        TileEntity te = world.getTileEntity(pos);
        if (te == null || te.getClass() != TileEntityChest.class) {
            return;
        }
        byte pair = -1;
        EnumFacing facing = EnumFacing.byName(props.containsKey("facing") ? props.get("facing") : "north");
        if (!"single".equals(type) && facing != null && facing.getAxis().isHorizontal()) {
            EnumFacing other = "left".equals(type) ? facing.rotateY() : facing.rotateYCCW();
            pair = (byte) rotation.rotate(mirror.mirror(other)).getIndex();
        }
        te.getTileData().setByte("UpdateAquaticChestPair", pair);
        te.markDirty();
    }

    private static void writeRaw(World world, BlockPos pos, IBlockState state, IBlockState was) {
        Chunk chunk = world.getChunk(pos);
        ExtendedBlockStorage[] storage = chunk.getBlockStorageArray();
        int section = pos.getY() >> 4;
        if (section < 0 || section >= storage.length) {
            return;
        }
        if (storage[section] == Chunk.NULL_BLOCK_STORAGE) {
            storage[section] = new ExtendedBlockStorage(section << 4, world.provider.hasSkyLight());
        }
        storage[section].set(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state);
        chunk.markDirty();
        world.checkLight(pos);
        world.notifyBlockUpdate(pos, was, state, 2);
    }

    private void spawn(World world, NBTTagCompound original, Vec3d pos, BlockPos blockPos, TemplatePlacement placement) {
        Entity entity = entity(world, original, pos, blockPos, placement.mirror, placement.rotation, this.dataVersion, String.valueOf(this.id));
        if (entity == null) {
            return;
        }
        if (placement.finalizeEntities && entity instanceof EntityLiving) {
            float yaw = entity.rotationYaw;
            EntityNbt.initialSpawn((EntityLiving) entity, original);
            // onInitialSpawn may turn the mob; the structure's facing wins, as today's game keeps it.
            entity.setLocationAndAngles(pos.x, pos.y, pos.z, yaw, entity.rotationPitch);
        }
        world.spawnEntity(entity);
    }

    /**
     * A template's entity in its place, not in the world yet. Since 1.9.0.
     *
     * @param from where it is from, for the log
     * @return null for one this game doesn't have
     */
    @Nullable
    public static Entity entity(World world, NBTTagCompound original, Vec3d pos, BlockPos blockPos, Mirror mirror, Rotation rotation, int dataVersion, String from) {
        NBTTagCompound nbt = original.copy();
        NBTTagList list = new NBTTagList();
        list.appendTag(new NBTTagDouble(pos.x));
        list.appendTag(new NBTTagDouble(pos.y));
        list.appendTag(new NBTTagDouble(pos.z));
        nbt.setTag("Pos", list);
        nbt.removeTag("UUIDMost");
        nbt.removeTag("UUIDLeast");
        nbt.removeTag("UUID");
        if (nbt.hasKey("TileX") || nbt.hasKey("block_pos")) {
            nbt.setInteger("TileX", blockPos.getX());
            nbt.setInteger("TileY", blockPos.getY());
            nbt.setInteger("TileZ", blockPos.getZ());
        }
        if (dataVersion >= FLATTENING || dataVersion <= 0) {
            nbt = EntityNbt.toLegacyMob(nbt);
        } else if (nbt.hasKey("id", Constants.NBT.TAG_STRING)) {
            nbt.setString("id", ModernPalette.entity(nbt.getString("id")));
        }
        fixItems(nbt);
        boolean hanging = HangingRules.handles(ResourceIds.full(original.getString("id")));
        if (hanging) {
            if (!nbt.hasKey("id", Constants.NBT.TAG_STRING)) {
                return null;
            }
            // By the block it is in and the side it faces: its own position is on the edge of two blocks.
            nbt.setInteger("TileX", blockPos.getX());
            nbt.setInteger("TileY", blockPos.getY());
            nbt.setInteger("TileZ", blockPos.getZ());
            HangingRules.setFacing(nbt, rotation.rotate(
                    mirror.mirror(HangingRules.facing(nbt))));
        }
        Entity entity;
        try {
            entity = EntityList.createEntityFromNBT(nbt, world);
        } catch (RuntimeException e) {
            BackportCore.LOGGER.warn("Structure {} has an entity 1.12.2 could not read: {}", from, nbt.getString("id"), e);
            return null;
        }
        // A leash knot hangs too, and faces nowhere: 1.12.2 cannot turn it.
        if (entity == null || hanging || entity instanceof EntityHanging) {
            return entity;
        }
        float yaw = entity.getMirroredYaw(mirror);
        yaw = yaw + (entity.rotationYaw - entity.getRotatedYaw(rotation));
        entity.setLocationAndAngles(pos.x, pos.y, pos.z, yaw, entity.rotationPitch);
        return entity;
    }

    /** Gives a new block entity today's data: its items, signs, bees and mobs put as this game reads them. Since 1.9.0. */
    public static void fill(TileEntity te, NBTTagCompound tag, int dataVersion) {
        fixItems(tag);
        ModernTileData.upgrade(tag, te, dataVersion);
        te.readFromNBT(tag);
    }

    /**
     * Item stacks in tile and entity data: 1.20.5 renamed {@code Count} to {@code count}, and its stacks
     * ({@code id}, {@code count}, {@code components}) are read as 1.12.2's ({@link ModernNbt#toLegacyStack}, since
     * 1.6.0). Stacks of items 1.12.2 does not have come out empty, as any unknown item does.
     */
    private static void fixItems(NBTTagCompound tag) {
        if (tag.hasKey("Items", Constants.NBT.TAG_LIST)) {
            NBTTagList items = tag.getTagList("Items", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < items.tagCount(); i++) {
                fixStack(items.getCompoundTagAt(i));
            }
        }
        if (tag.hasKey("Item", Constants.NBT.TAG_COMPOUND)) {
            fixStack(tag.getCompoundTag("Item"));
        }
    }

    private static void fixStack(NBTTagCompound stack) {
        // Today's id and components (1.13, 1.20.5) to 1.12.2's id, metadata and tag, as ModernExport writes them;
        // then 1.20.5's count and slot and today's item names (ModernTileData).
        ModernNbt.toLegacyStack(stack);
        ModernTileData.stack(stack);
    }

    @Nullable
    private static NBTTagCompound merge(@Nullable NBTTagCompound file, @Nullable NBTTagCompound extra) {
        if (file == null && extra == null) {
            return null;
        }
        NBTTagCompound out = file == null ? new NBTTagCompound() : file.copy();
        if (extra != null) {
            out.merge(extra);
        }
        return out;
    }

    private ModernPalette.Resolved[][] resolved() {
        ModernPalette.Resolved[][] known = this.resolved;
        if (known != null) {
            return known;
        }
        int count = Math.max(1, this.names.size());
        ModernPalette.Resolved[][] out = new ModernPalette.Resolved[count][];
        for (int p = 0; p < count; p++) {
            String[] palNames = p < this.names.size() ? this.names.get(p) : new String[0];
            out[p] = new ModernPalette.Resolved[palNames.length];
            for (int i = 0; i < palNames.length; i++) {
                Map<String, String> palProps = this.props.get(p).get(i);
                out[p][i] = this.dataVersion < FLATTENING && this.dataVersion > 0
                        ? legacy(palNames[i], palProps) : ModernPalette.resolve(palNames[i], palProps, this.dataVersion);
            }
        }
        this.resolved = out;
        return out;
    }

    /** A file 1.12.2 (or earlier) saved: its names are this game's own. */
    private static ModernPalette.Resolved legacy(String name, Map<String, String> props) {
        Block block = Block.getBlockFromName(name);
        if (block == null) {
            return new ModernPalette.Resolved(null, null, false);
        }
        IBlockState state = block.getDefaultState();
        for (Map.Entry<String, String> e : props.entrySet()) {
            state = BlockStates.withOrSame(state, e.getKey(), e.getValue());
        }
        return new ModernPalette.Resolved(state, null, false);
    }

    private static boolean isAir(String name) {
        return "minecraft:air".equals(name) || "minecraft:cave_air".equals(name) || "minecraft:void_air".equals(name);
    }

    /**
     * Today's {@code Mth.getSeed}: a block position's own random seed. Inlined: 1.12.2's
     * {@code MathHelper.getPositionRandom} is client-only.
     */
    static long positionSeed(BlockPos pos) {
        long l = (long) (pos.getX() * 3129871) ^ (long) pos.getZ() * 116129781L ^ (long) pos.getY();
        l = l * l * 42317861L + l * 11L;
        return l >> 16;
    }

    /** Drops every loaded template, so a resource reload or a test reads files again. */
    public static void clearCache() {
        synchronized (CACHE) {
            CACHE.clear();
            FRAMES.clear();
            blocksLoaded = 0L;
            FROM_WORLD.clear();
        }
    }

    /**
     * Drops the templates read from the world's files (and the ones no file had), and the pools, so a jigsaw block's
     * Generate sees structures saved since. Since 1.4.5.
     */
    public static void forgetWorldTemplates() {
        synchronized (CACHE) {
            for (ResourceLocation id : FROM_WORLD) {
                ModernTemplate t = CACHE.remove(id);
                blocksLoaded -= t == null ? 0 : t.blocks.size();
                FRAMES.remove(id);
            }
            FROM_WORLD.clear();
        }
        JigsawPools.clearCache();
    }
}
