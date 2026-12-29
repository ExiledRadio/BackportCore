package com.exiledradio.backportcore.compat.dregora;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.WeakHashMap;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.TerrainAdaptation;
import com.exiledradio.backportcore.terrain.WorldHeights;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.DimensionType;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.StructureComponent;
import net.minecraft.world.gen.structure.StructureStart;
import net.minecraft.world.gen.structure.template.TemplateManager;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * The Brutal Tower and the ruined cities of RLCraft Dregora, in its worlds of another world type (Caves &amp; Cliffs):
 * built from the preset's own BO4 files ({@link Bo4}) in the biomes {@link DregoraBiomes} adds, as the OTG preset
 * builds them in its Abyssal Rift and city biomes. One site at most per region, in a spot of its biome; the branch tree
 * is laid out once per site (OTG's rotations, weighted and chance branches; no collision solving, these structures
 * are grids) and each chunk takes its own blocks as it is generated, before it is populated.
 *
 * <p>The tower stands on the world's floor as the preset's stands on its own, and the void under it leads to the
 * Underneath as the preset's DimensionBelow does: falling out of the overworld takes the player there.
 */
public final class DregoraSites {
    enum Kind {
        TOWER("abyssal_tower", DregoraOverlay.REGION, 0x5DEECE66DL),
        CITY("CityGrid", DregoraOverlay.REGION, 0x2545F4914F6CDD1DL);

        final String root;
        final int spacing;
        final long salt;

        Kind(String root, int spacing, long salt) {
            this.root = root;
            this.spacing = spacing;
            this.salt = salt;
        }

        boolean fits(Biome b) {
            return this == TOWER ? DregoraBiomes.isAbyssal(b) : DregoraBiomes.isCity(b);
        }

        /** Where the site's ground is, from its base: the first block above it. */
        int groundAbove() {
            // The city's tiles have their street floors 16 above the base; the tower's basin rim tops out about 64 up.
            return this == TOWER ? 64 : 17;
        }

        /** Blocks over which the land around the site ramps down (or up) to its ground. */
        int margin() {
            return this == TOWER ? 56 : 64;
        }

        /** Caves this far under the ground are filled, so the streets do not open onto them. */
        int depth() {
            return this == TOWER ? 16 : 12;
        }
    }

    /** One branch of a site, placed. */
    static final class Part {
        final String name;
        final int ox;
        final int oy;
        final int oz;
        final int rot;
        final int minX;
        final int maxX;
        final int minZ;
        final int maxZ;

        Part(String name, int ox, int oy, int oz, int rot, Bo4 header) {
            this.name = name;
            this.ox = ox;
            this.oy = oy;
            this.oz = oz;
            this.rot = rot;
            int[] a = rotate(header.minX, header.minZ, rot);
            int[] b = rotate(header.maxX, header.maxZ, rot);
            this.minX = ox + Math.min(a[0], b[0]);
            this.maxX = ox + Math.max(a[0], b[0]);
            this.minZ = oz + Math.min(a[1], b[1]);
            this.maxZ = oz + Math.max(a[1], b[1]);
        }
    }

    static final class Site {
        final Kind kind;
        final long seed;
        final List<Part> parts = new ArrayList<>();
        /** Chunk columns the site covers (key x, z), cleared above {@link #clearFrom}. */
        final Set<Long> columns = new HashSet<>();
        int clearFrom;
        /** The first block above the site's ground (terrain adaptation). */
        int groundY;
        /** The site as a structure start for terrain adaptation, made when first asked for. */
        @Nullable
        StructureStart start;
        int minCX = Integer.MAX_VALUE;
        int maxCX = Integer.MIN_VALUE;
        int minCZ = Integer.MAX_VALUE;
        int maxCZ = Integer.MIN_VALUE;

        Site(Kind kind, long seed) {
            this.kind = kind;
            this.seed = seed;
        }
    }

    private static final Site NONE = new Site(Kind.CITY, 0);
    private static final Map<World, Map<Long, Site>> SITES = new WeakHashMap<>();
    private static final Map<String, IBlockState> STATES = new HashMap<>();
    @Nullable
    private static Method ofString;
    @Nullable
    private static Method internalBlock;
    private static boolean materialsLooked;

    private DregoraSites() {
    }

    // ---- rotation, as OTG's BO4s do it

    /** A justified block's x, z turned {@code rot} quarter turns (OTG: x' = z, z' = 15 - x each). */
    static int[] rotate(int x, int z, int rot) {
        for (int i = 0; i < rot; i++) {
            int nx = z;
            z = 15 - x;
            x = nx;
        }
        return new int[] {x, z};
    }

    // ---- the sites

    @Nullable
    private static Site site(World world, Kind kind, int rx, int rz) {
        Map<Long, Site> map;
        synchronized (SITES) {
            map = SITES.computeIfAbsent(world, w -> new HashMap<>());
        }
        long key = ((long) rx << 32 | (rz & 0xFFFFFFFFL)) ^ kind.salt;
        Site s;
        synchronized (map) {
            s = map.get(key);
        }
        if (s == null) {
            s = plan(world, kind, rx, rz);
            if (s != null && !Decisions.of(world).allow(world, key, s)) {
                s = null;
            }
            synchronized (map) {
                map.put(key, s == null ? NONE : s);
            }
        }
        return s == NONE ? null : s;
    }

    @Nullable
    private static Site plan(World world, Kind kind, int rx, int rz) {
        long seed = world.getSeed() ^ rx * 341873128712L ^ rz * 132897987541L ^ kind.salt;
        Random rand = new Random(seed);
        DregoraOverlay.Patch patch = DregoraOverlay.patch(world.getSeed(), rx, rz);
        if (patch == null || !kind.fits(patch.biome)) {
            return null;
        }
        int fx = patch.x >> 4;
        int fz = patch.z >> 4;
        Bo4 root = Bo4.header(kind.root);
        if (root == null) {
            return null;
        }
        Site site = new Site(kind, seed);
        int baseY;
        if (kind == Kind.TOWER) {
            // The preset's tower stands at y 1 on a world whose floor is 0: here on the world's own floor.
            baseY = WorldHeights.minY(world);
            fx -= 4;
            fz -= 4;
        } else {
            baseY = root.minHeight;
        }
        expand(site, root, kind.root, fx * 16, baseY, fz * 16, 0, rand);
        if (site.parts.isEmpty()) {
            return null;
        }
        // Only on land of its biome: over ocean the overlay leaves the ocean (Caves & Cliffs), and a site there would
        // be a dry crater walled by water.
        if (world.getBiomeProvider().getBiome(new BlockPos(patch.x, 64, patch.z), null) != patch.biome) {
            BackportCore.LOGGER.info("Dregora: no {} site at {}, {}: the ground there isn't its biome (ocean?).",
                    kind == Kind.TOWER ? "Brutal Tower" : "city", patch.x, patch.z);
            return null;
        }
        int step = Math.max(1, site.parts.size() / 48);
        for (int i = 0; i < site.parts.size(); i += step) {
            Part p = site.parts.get(i);
            Biome b = world.getBiomeProvider().getBiome(new BlockPos((p.minX + p.maxX) >> 1, 64, (p.minZ + p.maxZ) >> 1), null);
            if (b != patch.biome && (b == null || BiomeDictionary.hasType(b, BiomeDictionary.Type.OCEAN))) {
                BackportCore.LOGGER.info("Dregora: no {} site at {}, {}: part of it would be over the ocean.",
                        kind == Kind.TOWER ? "Brutal Tower" : "city", patch.x, patch.z);
                return null;
            }
        }
        // Above the tower's 256 blocks, and above the city's street level, the site is open sky as in the preset.
        site.clearFrom = kind == Kind.TOWER ? baseY + 256 : baseY + 17;
        site.groundY = baseY + kind.groundAbove();
        BackportCore.LOGGER.info("Dregora: {} site at {}, {} ({} parts, chunks x {}..{} z {}..{}).", kind == Kind.TOWER ? "Brutal Tower" : "city",
                fx * 16, fz * 16, site.parts.size(), site.minCX, site.maxCX, site.minCZ, site.maxCZ);
        return site;
    }

    /**
     * Which sites a world builds, kept with the world. A site is decided the first time it is planned: it is built only
     * if none of its chunks exist yet, so a world explored before (an older version, or before Dregora's sites) never
     * gets a tower or city cut off by ground that was already there. Once allowed it stays allowed, as its chunks fill
     * in over later sessions.
     */
    public static final class Decisions extends WorldSavedData {
        static final String NAME = "backportcore_dregora_sites";
        private static final int MARGIN = 4;
        private final Set<Long> allowed = new HashSet<>();
        private final Set<Long> refused = new HashSet<>();

        public Decisions(String name) {
            super(name);
        }

        static Decisions of(World world) {
            MapStorage storage = world.getPerWorldStorage();
            Decisions d = (Decisions) storage.getOrLoadData(Decisions.class, NAME);
            if (d == null) {
                d = new Decisions(NAME);
                storage.setData(NAME, d);
            }
            return d;
        }

        synchronized boolean allow(World world, long key, Site site) {
            if (this.allowed.contains(key)) {
                return true;
            }
            if (this.refused.contains(key)) {
                return false;
            }
            boolean fresh = true;
            if (world instanceof WorldServer) {
                ChunkProviderServer p = ((WorldServer) world).getChunkProvider();
                // The site and the ground around it that blends it in (up to four chunks out).
                outer:
                for (int cx = site.minCX - MARGIN; cx <= site.maxCX + MARGIN; cx++) {
                    for (int cz = site.minCZ - MARGIN; cz <= site.maxCZ + MARGIN; cz++) {
                        // A chunk generating right now is loaded but not yet populated: it doesn't count.
                        Chunk loaded = p.getLoadedChunk(cx, cz);
                        if (loaded != null ? loaded.isTerrainPopulated() : p.isChunkGeneratedAt(cx, cz)) {
                            fresh = false;
                            break outer;
                        }
                    }
                }
            }
            (fresh ? this.allowed : this.refused).add(key);
            markDirty();
            if (!fresh) {
                BackportCore.LOGGER.info("Dregora: skipped a {} site at chunks x {}..{} z {}..{}: part of it was already generated.",
                        site.kind == Kind.TOWER ? "Brutal Tower" : "city", site.minCX, site.maxCX, site.minCZ, site.maxCZ);
            }
            return fresh;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            for (long k : longs(nbt, "allowed")) {
                this.allowed.add(k);
            }
            for (long k : longs(nbt, "refused")) {
                this.refused.add(k);
            }
        }

        private static long[] longs(NBTTagCompound nbt, String key) {
            NBTTagList list = nbt.getTagList(key + "L", 4);
            long[] out = new long[list.tagCount()];
            for (int i = 0; i < out.length; i++) {
                out[i] = ((NBTTagLong) list.get(i)).getLong();
            }
            return out;
        }

        @Override
        public synchronized NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            nbt.setTag("allowedL", list(this.allowed));
            nbt.setTag("refusedL", list(this.refused));
            return nbt;
        }

        private static NBTTagList list(Set<Long> set) {
            NBTTagList l = new NBTTagList();
            for (long k : set) {
                l.appendTag(new NBTTagLong(k));
            }
            return l;
        }
    }

    private static final class Node {
        final Bo4 bo4;
        final String name;
        final int x;
        final int y;
        final int z;
        final int rot;

        Node(Bo4 bo4, String name, int x, int y, int z, int rot) {
            this.bo4 = bo4;
            this.name = name;
            this.x = x;
            this.y = y;
            this.z = z;
            this.rot = rot;
        }
    }

    private static void expand(Site site, Bo4 root, String rootName, int x, int y, int z, int rot, Random rand) {
        ArrayDeque<Node> queue = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        queue.add(new Node(root, rootName, x, y, z, rot));
        int budget = 6000;
        while (!queue.isEmpty() && budget-- > 0) {
            Node n = queue.poll();
            if (!seen.add(n.name.toLowerCase() + '@' + n.x + ',' + n.y + ',' + n.z)) {
                continue;
            }
            if (n.bo4.minX <= n.bo4.maxX) {
                Part p = new Part(n.name, n.x, n.y, n.z, n.rot, n.bo4);
                site.parts.add(p);
                for (int cx = p.minX >> 4; cx <= p.maxX >> 4; cx++) {
                    for (int cz = p.minZ >> 4; cz <= p.maxZ >> 4; cz++) {
                        site.columns.add(chunkKey(cx, cz));
                        site.minCX = Math.min(site.minCX, cx);
                        site.maxCX = Math.max(site.maxCX, cx);
                        site.minCZ = Math.min(site.minCZ, cz);
                        site.maxCZ = Math.max(site.maxCZ, cz);
                    }
                }
            }
            for (Bo4.BranchLine l : n.bo4.branches) {
                int pick = choose(l, rand);
                if (pick < 0) {
                    continue;
                }
                int bx = l.x;
                int bz = l.z;
                for (int i = 0; i < n.rot; i++) {
                    int nx = bz;
                    bz = -bx;
                    bx = nx;
                }
                String name = l.names.get(pick);
                Bo4 child = Bo4.header(name);
                if (child == null) {
                    continue;
                }
                queue.add(new Node(child, name, n.x + bx, n.y + l.y, n.z + bz, (n.rot + l.rotations.get(pick)) & 3));
            }
        }
    }

    /** The branch a line spawns, or -1: a weighted line draws one by weight, a plain one takes the first that rolls. */
    private static int choose(Bo4.BranchLine l, Random rand) {
        if (l.weighted) {
            double sum = 0;
            for (double c : l.chances) {
                sum += c;
            }
            double total = l.total > 0 ? Math.max(l.total, sum) : sum;
            double r = rand.nextDouble() * total;
            double acc = 0;
            for (int i = 0; i < l.chances.size(); i++) {
                acc += l.chances.get(i);
                if (r < acc) {
                    return i;
                }
            }
            return -1;
        }
        for (int i = 0; i < l.chances.size(); i++) {
            if (rand.nextDouble() * 100.0D < l.chances.get(i)) {
                return i;
            }
        }
        return -1;
    }

    private static long chunkKey(int cx, int cz) {
        return (long) cx << 32 | (cz & 0xFFFFFFFFL);
    }

    // ---- terrain adaptation

    /**
     * Caves &amp; Cliffs' 1.18 terrain levels itself to the sites as it is filled ({@link TerrainAdaptation.Kind#PLATEAU}):
     * flat ground at the city's street level and at the tower's basin rim, ramping back to the land around over a wide
     * margin, in place of the square pits and cut walls the sites leave in terrain made without them in mind.
     */
    static void registerTerrainAdaptation() {
        for (final Kind kind : Kind.values()) {
            TerrainAdaptation.register(kind == Kind.TOWER ? "dregora:brutal_tower" : "dregora:city", TerrainAdaptation.Kind.PLATEAU,
                    (world, cx, cz, out) -> {
                        if (world.provider.getDimension() != 0 || !DregoraWorlds.otherWorldType(world) || DregoraBiomes.abyssalRift == null) {
                            return;
                        }
                        int reach = (kind.margin() + 15) >> 4;
                        int s = kind.spacing;
                        int rx0 = Math.floorDiv(cx, s);
                        int rz0 = Math.floorDiv(cz, s);
                        for (int rx = rx0 - 1; rx <= rx0 + 1; rx++) {
                            for (int rz = rz0 - 1; rz <= rz0 + 1; rz++) {
                                Site site = site(world, kind, rx, rz);
                                if (site != null && cx >= site.minCX - reach && cx <= site.maxCX + reach
                                        && cz >= site.minCZ - reach && cz <= site.maxCZ + reach) {
                                    out.accept(start(site));
                                }
                            }
                        }
                    });
        }
    }

    private static StructureStart start(Site site) {
        synchronized (site) {
            if (site.start == null) {
                SiteStart start = new SiteStart();
                for (Part p : site.parts) {
                    start.add(new SitePiece(p.minX, p.minZ, p.maxX, p.maxZ, site.groundY, site.kind));
                }
                site.start = start;
            }
            return site.start;
        }
    }

    /** A site's parts, for terrain adaptation only (the site builds itself: {@link #build(World, Chunk)}). */
    private static final class SiteStart extends StructureStart {
        void add(StructureComponent c) {
            this.components.add(c);
            if (this.boundingBox == null) {
                this.boundingBox = new StructureBoundingBox(c.getBoundingBox());
            } else {
                this.boundingBox.expandTo(c.getBoundingBox());
            }
        }
    }

    /** One part's footprint, levelled at the site's ground. */
    private static final class SitePiece extends StructureComponent implements TerrainAdaptation.PlateauPiece {
        private final int ground;
        private final Kind kind;

        SitePiece(int minX, int minZ, int maxX, int maxZ, int ground, Kind kind) {
            super(0);
            this.ground = ground;
            this.kind = kind;
            this.boundingBox = new StructureBoundingBox(minX, ground - Math.max(1, kind.depth()), minZ, maxX, ground, maxZ);
        }

        @Override
        public int groundY() {
            return ground;
        }

        @Override
        public int margin() {
            return kind.margin();
        }

        @Override
        public int depth() {
            return kind.depth();
        }

        @Override
        protected void writeStructureToNBT(NBTTagCompound tag) {
        }

        @Override
        protected void readStructureFromNBT(NBTTagCompound tag, TemplateManager templates) {
        }

        @Override
        public boolean addComponentParts(World world, Random random, StructureBoundingBox box) {
            return true;
        }
    }

    // ---- building a chunk

    static void build(World world, Chunk chunk) {
        for (Kind kind : Kind.values()) {
            int s = kind.spacing;
            int rx0 = Math.floorDiv(chunk.x, s);
            int rz0 = Math.floorDiv(chunk.z, s);
            for (int rx = rx0 - 1; rx <= rx0 + 1; rx++) {
                for (int rz = rz0 - 1; rz <= rz0 + 1; rz++) {
                    Site site = site(world, kind, rx, rz);
                    if (site != null && site.columns.contains(chunkKey(chunk.x, chunk.z))) {
                        build(world, chunk, site);
                    }
                }
            }
        }
    }

    private static void build(World world, Chunk chunk, Site site) {
        int x0 = chunk.x << 4;
        int z0 = chunk.z << 4;
        int minY = WorldHeights.minY(world);
        int maxY = WorldHeights.maxYExclusive(world);
        ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
        int[] slot = new int[(maxY - minY) >> 4];
        for (int i = 0; i < slot.length; i++) {
            slot[i] = WorldHeights.storageIndex(world, minY + (i << 4));
        }
        boolean sky = world.provider.hasSkyLight();
        IBlockState air = Blocks.AIR.getDefaultState();
        // Open sky above the site, as the preset's terrain is there.
        for (int y = Math.max(site.clearFrom, minY); y < maxY; y++) {
            ExtendedBlockStorage sec = section(sections, slot, minY, y, sky, false);
            if (sec == null) {
                y |= 15;
                continue;
            }
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    if (sec.get(x, y & 15, z) != air) {
                        sec.set(x, y & 15, z, air);
                    }
                }
            }
        }
        Map<BlockPos, TileEntity> tiles = chunk.getTileEntityMap();
        for (int pi = 0; pi < site.parts.size(); pi++) {
            Part p = site.parts.get(pi);
            if (p.maxX < x0 || p.minX > x0 + 15 || p.maxZ < z0 || p.minZ > z0 + 15) {
                continue;
            }
            Bo4 b = Bo4.get(p.name);
            if (b == null) {
                continue;
            }
            Random rand = new Random(site.seed ^ pi * 0x9E3779B97F4A7C15L ^ chunkKey(chunk.x, chunk.z));
            for (int i = 0; i < b.count; i++) {
                int[] xz = rotate(b.bx[i], b.bz[i], p.rot);
                int wx = p.ox + xz[0];
                int wz = p.oz + xz[1];
                if (wx < x0 || wx > x0 + 15 || wz < z0 || wz > z0 + 15) {
                    continue;
                }
                int wy = p.oy + b.by[i];
                if (wy < minY || wy >= maxY) {
                    continue;
                }
                int opt = -1;
                for (int o = b.first[i]; o < b.first[i + 1]; o++) {
                    if (b.optChance[o] >= 100 || rand.nextInt(100) < b.optChance[o]) {
                        opt = o;
                        break;
                    }
                }
                if (opt < 0) {
                    continue;
                }
                IBlockState state = state(b.mats.get(b.optMat[opt]));
                if (state == null) {
                    continue;
                }
                for (int r = 0; r < p.rot; r++) {
                    state = state.withRotation(Rotation.COUNTERCLOCKWISE_90);
                }
                ExtendedBlockStorage sec = section(sections, slot, minY, wy, sky, state != air);
                if (sec == null) {
                    continue;
                }
                BlockPos pos = new BlockPos(wx, wy, wz);
                if (tiles.containsKey(pos)) {
                    chunk.removeTileEntity(pos);
                }
                sec.set(wx & 15, wy & 15, wz & 15, state);
                if (state.getBlock().hasTileEntity(state)) {
                    tile(world, chunk, pos, state, b.optNbt[opt] < 0 ? null : Bo4.nbt(b.path, b.nbts.get(b.optNbt[opt])));
                }
            }
        }
        chunk.generateSkylightMap();
        chunk.setModified(true);
    }

    @Nullable
    private static ExtendedBlockStorage section(ExtendedBlockStorage[] sections, int[] slot, int minY, int y, boolean sky, boolean create) {
        int i = (y - minY) >> 4;
        if (i < 0 || i >= slot.length || slot[i] < 0 || slot[i] >= sections.length) {
            return null;
        }
        ExtendedBlockStorage sec = sections[slot[i]];
        if (sec == null && create) {
            sec = new ExtendedBlockStorage(y & ~15, sky);
            sections[slot[i]] = sec;
        }
        return sec;
    }

    private static void tile(World world, Chunk chunk, BlockPos pos, IBlockState state, @Nullable NBTTagCompound tag) {
        TileEntity te = state.getBlock().createTileEntity(world, state);
        if (te == null) {
            return;
        }
        te.setWorld(world);
        te.setPos(pos);
        if (tag != null) {
            tag.setInteger("x", pos.getX());
            tag.setInteger("y", pos.getY());
            tag.setInteger("z", pos.getZ());
            try {
                te.readFromNBT(tag);
            } catch (RuntimeException e) {
                BackportCore.LOGGER.debug("Dregora: tile data at {} did not load.", pos, e);
            }
        }
        chunk.addTileEntity(pos, te);
    }

    /** A material as the preset writes it (OTG's names, ids and metadata), through OTG's own reader; null to skip. */
    @Nullable
    static IBlockState state(String material) {
        synchronized (STATES) {
            if (STATES.containsKey(material)) {
                return STATES.get(material);
            }
        }
        IBlockState state = null;
        if (!materialsLooked) {
            materialsLooked = true;
            try {
                Class<?> c = Class.forName("com.pg85.otg.forge.materials.ForgeMaterialData");
                ofString = c.getMethod("ofString", String.class);
                internalBlock = c.getMethod("internalBlock");
            } catch (ReflectiveOperationException e) {
                BackportCore.LOGGER.warn("Dregora: OTG's material reader not found; reading materials by name only.");
            }
        }
        if (ofString != null) {
            try {
                Object data = ofString.invoke(null, material);
                Object s = data == null ? null : internalBlock.invoke(data);
                if (s instanceof IBlockState) {
                    state = (IBlockState) s;
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                state = null;
            }
        }
        if (state == null && !"BLANK".equalsIgnoreCase(material)) {
            state = byName(material);
        }
        synchronized (STATES) {
            STATES.put(material, state);
        }
        return state;
    }

    @Nullable
    @SuppressWarnings("deprecation")
    private static IBlockState byName(String material) {
        String name = material;
        int meta = 0;
        int colon = material.lastIndexOf(':');
        if (colon > 0) {
            try {
                meta = Integer.parseInt(material.substring(colon + 1));
                name = material.substring(0, colon);
            } catch (NumberFormatException ignored) {
                // A plain namespaced id.
            }
        }
        Block block = Block.getBlockFromName(name.toLowerCase());
        if (block == null || block == Blocks.AIR && !"air".equalsIgnoreCase(name) && !"minecraft:air".equalsIgnoreCase(name)) {
            return null;
        }
        try {
            return block.getStateFromMeta(meta);
        } catch (RuntimeException e) {
            return block.getDefaultState();
        }
    }

    // ---- the void under the overworld

    private static int underneath = Integer.MIN_VALUE;
    @Nullable
    private static Method teleport;

    private static int underneath() {
        if (underneath != Integer.MIN_VALUE) {
            return underneath;
        }
        int found = -1;
        for (int id : DimensionManager.getStaticDimensionIDs()) {
            DimensionType t = DimensionManager.isDimensionRegistered(id) ? DimensionManager.getProviderType(id) : null;
            if (t != null && "underneath".equalsIgnoreCase(t.getName())) {
                found = id;
                break;
            }
        }
        if (found < 0 && DimensionManager.isDimensionRegistered(3)) {
            found = 3;
        }
        try {
            teleport = Class.forName("com.pg85.otg.forge.dimensions.OTGTeleporter").getMethod("changeDimension", int.class,
                    EntityPlayerMP.class, boolean.class, boolean.class);
        } catch (ReflectiveOperationException e) {
            teleport = null;
        }
        underneath = found;
        BackportCore.LOGGER.info("Dregora: the void under the overworld leads to dimension {}.", found);
        return found;
    }

    public static final class Events {
        @SubscribeEvent
        public void chunk(ChunkEvent.Load event) {
            World world = event.getWorld();
            if (world.isRemote || world.provider.getDimension() != 0 || event.getChunk().isTerrainPopulated()
                    || !DregoraWorlds.otherWorldType(world) || DregoraBiomes.abyssalRift == null) {
                return;
            }
            try {
                DregoraDecor.surface(world, event.getChunk());
                build(world, event.getChunk());
            } catch (RuntimeException e) {
                BackportCore.LOGGER.warn("Dregora: a site's chunk {}, {} failed.", event.getChunk().x, event.getChunk().z, e);
            }
        }

        @SubscribeEvent
        public void unload(WorldEvent.Unload event) {
            synchronized (SITES) {
                SITES.remove(event.getWorld());
            }
        }

        @SubscribeEvent
        public void tick(TickEvent.PlayerTickEvent event) {
            if (event.phase != TickEvent.Phase.END || !(event.player instanceof EntityPlayerMP) || event.player.dimension != 0) {
                return;
            }
            EntityPlayerMP player = (EntityPlayerMP) event.player;
            World world = player.world;
            if (player.posY >= WorldHeights.minY(world) - 4 || !(world instanceof WorldServer) || !DregoraWorlds.otherWorldType(world)) {
                return;
            }
            int dim = underneath();
            if (dim < 0 || teleport == null) {
                return;
            }
            try {
                player.fallDistance = 0;
                teleport.invoke(null, dim, player, false, false);
            } catch (ReflectiveOperationException | RuntimeException e) {
                BackportCore.LOGGER.warn("Dregora: could not take a player to the Underneath.", e);
                teleport = null;
            }
        }
    }
}
