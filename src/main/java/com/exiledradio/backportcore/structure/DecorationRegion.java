package com.exiledradio.backportcore.structure;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeProvider;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.storage.loot.LootTableManager;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Today's {@code WorldGenRegion}: the chunks a generator is decorating, as a world, before they are 1.12.2 chunks. A
 * generator that decorates chunks ahead of 1.12.2's populate (Caves &amp; Cliffs Backport's) gives a {@link Target};
 * structures and the features their pieces name are placed through this, so the trees and plants of later steps find
 * them standing ({@link StructureSteps}).
 *
 * <p>Blocks go to the target as they are set. Tile entities are kept here while a step runs and handed over as data
 * ({@link #flush}). Nothing updates, ticks, lights or spawns, as in today's region, and no 1.12.2 chunk is loaded, so
 * it is safe on whichever thread decorates (Multi-Core's included). One thread uses one region.
 *
 * @since 1.9.0
 */
public final class DecorationRegion extends World {

    /** The chunks being decorated. Every y is the world's. */
    public interface Target {
        int minY();

        int maxYExclusive();

        /** @return true if the column can be read */
        boolean readable(int x, int z);

        IBlockState get(int x, int y, int z);

        /** @return true if a still water source stands there, or in the block there */
        boolean water(int x, int y, int z);

        /**
         * @param water the block holds a water source
         * @param tile  the block's tile entity data ({@code x}, {@code y}, {@code z} left out), or null for a new one's
         * @return false where this chunk's decoration may not write
         */
        boolean set(int x, int y, int z, IBlockState state, boolean water, @Nullable NBTTagCompound tile);

        /** @return one above the column's top block of a heightmap type (today's names, {@code WORLD_SURFACE_WG}) */
        int height(String heightmap, int x, int z);

        /**
         * A tree grew right over a dirt path, which becomes dirt: today in the tick it schedules, once the chunk's
         * decoration is over (a later tree does not root in it). A target that can't wait makes it dirt at once.
         */
        default void treeOverPath(int x, int y, int z) {
            set(x, y, z, Blocks.DIRT.getDefaultState(), false, null);
        }

        /** @return whether the air here is a cave's, which today's game tells from the sky's. Since 1.9.0. */
        default boolean caveAir(int x, int y, int z) {
            return false;
        }

        /** An entity of the game's own structures, to come into the world with its chunk. @return false where none can */
        default boolean entity(Entity entity) {
            return false;
        }

        /** @return the decoration random, set as {@code setFeatureSeed(decorationSeed, index, step)} sets it */
        Random random(int index, int step);
    }

    private final WorldServer real;
    private final EmptyProvider chunks = new EmptyProvider();
    private Target target;
    private final Map<BlockPos, TileEntity> tiles = new HashMap<BlockPos, TileEntity>();
    /** Positions placed since the last {@link #flush}: only their tiles are handed over, the others' were looked at. */
    private final Set<BlockPos> placed = new HashSet<BlockPos>();
    /** True while a structure written for 1.12.2's populate builds here: it asks for chunks, light and mobs. */
    private boolean building;
    private boolean dry;
    private final Map<Long, Chunk> views = new HashMap<Long, Chunk>();

    public DecorationRegion(WorldServer real, Target target) {
        super(real.getSaveHandler(), real.getWorldInfo(), real.provider, real.profiler, false);
        this.real = real;
        this.target = target;
        this.chunkProvider = this.chunks;
    }

    /** @return the world a region stands for, or the world itself */
    public static World real(World world) {
        return world instanceof DecorationRegion ? ((DecorationRegion) world).real : world;
    }

    /**
     * The ground before anything was built or grown on it, as today's structures ask for it.
     *
     * @param heightmap {@code WORLD_SURFACE_WG} or {@code OCEAN_FLOOR_WG}
     * @return one above the highest block, the world's lowest y where this region does not reach. Since 1.9.0.
     */
    public int ground(String heightmap, int x, int z) {
        return this.target.readable(x, z) ? this.target.height(heightmap, x, z) : this.target.minY();
    }

    /** @return whether a block of air is today's {@code cave_air}. Since 1.9.0. */
    public boolean caveAir(BlockPos pos) {
        return !isOutsideBuildHeight(pos) && this.target.readable(pos.getX(), pos.getZ()) && this.target.caveAir(pos.getX(), pos.getY(), pos.getZ());
    }

    /** @param on whether water and lava read as stone, for pieces 1.12.2 does not build where they touch any */
    void dry(boolean on) {
        this.dry = on;
    }

    void building(boolean on) {
        this.building = on;
    }

    /** Makes this region stand for other chunks of its world: making a world for every chunk costs (mods work on each one). */
    void aim(Target target) {
        this.target = target;
        this.building = false;
        this.views.clear();
        this.tiles.clear();
        this.placed.clear();
    }

    public Target target() {
        return this.target;
    }

    /** Places a block, with or without a water source in it. */
    public boolean place(BlockPos pos, IBlockState state, boolean water) {
        if (isOutsideBuildHeight(pos) || !this.target.readable(pos.getX(), pos.getZ())) {
            return false;
        }
        BlockPos at = pos.toImmutable();
        if (!this.target.set(at.getX(), at.getY(), at.getZ(), state, water, null)) {
            return false;
        }
        this.tiles.remove(at);
        this.placed.add(at);
        return true;
    }

    public boolean hasWaterSource(BlockPos pos) {
        return !isOutsideBuildHeight(pos) && this.target.readable(pos.getX(), pos.getZ())
                && this.target.water(pos.getX(), pos.getY(), pos.getZ());
    }

    /** Hands the tile entities placed since the last call to the target, as data. */
    public void flush() {
        List<Map.Entry<BlockPos, TileEntity>> all = new ArrayList<Map.Entry<BlockPos, TileEntity>>(this.tiles.entrySet());
        for (Map.Entry<BlockPos, TileEntity> e : all) {
            BlockPos p = e.getKey();
            if (!this.placed.contains(p)) {
                continue;
            }
            IBlockState state = getBlockState(p);
            NBTTagCompound tag = data(e.getValue());
            TileEntity blank = state.getBlock().hasTileEntity(state) ? state.getBlock().createTileEntity(this, state) : null;
            if (tag == null || blank == null || tag.equals(data(blank))) {
                continue;
            }
            this.target.set(p.getX(), p.getY(), p.getZ(), state, this.target.water(p.getX(), p.getY(), p.getZ()), tag);
        }
        this.tiles.clear();
        this.placed.clear();
    }

    /** A tile's data without its place. A loot seed is left out: {@link StructureSteps#tile} makes it from the place. */
    @Nullable
    private static NBTTagCompound data(TileEntity te) {
        NBTTagCompound tag;
        try {
            tag = te.writeToNBT(new NBTTagCompound());
        } catch (RuntimeException e) {
            return null;
        }
        tag.removeTag("x");
        tag.removeTag("y");
        tag.removeTag("z");
        if (tag.hasKey("LootTable")) {
            tag.removeTag("LootTableSeed");
        }
        return tag;
    }

    // ---- blocks

    @Override
    public IBlockState getBlockState(BlockPos pos) {
        if (isOutsideBuildHeight(pos) || !this.target.readable(pos.getX(), pos.getZ())) {
            return Blocks.AIR.getDefaultState();
        }
        IBlockState state = this.target.get(pos.getX(), pos.getY(), pos.getZ());
        return this.dry && state.getMaterial().isLiquid() ? Blocks.STONE.getDefaultState() : state;
    }

    @Override
    public boolean setBlockState(BlockPos pos, IBlockState state, int flags) {
        return place(pos, state, false);
    }

    @Override
    public boolean isOutsideBuildHeight(BlockPos pos) {
        if (this.target == null) {
            // World's constructor is still running, and a mod in it asks (Caves & Cliffs Backport's extended height).
            return super.isOutsideBuildHeight(pos);
        }
        return pos.getY() < this.target.minY() || pos.getY() >= this.target.maxYExclusive();
    }

    @Override
    public boolean isBlockLoaded(BlockPos pos, boolean allowEmpty) {
        return this.target.readable(pos.getX(), pos.getZ());
    }

    @Override
    public boolean isBlockLoaded(BlockPos pos) {
        return this.target.readable(pos.getX(), pos.getZ());
    }

    @Override
    protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) {
        return this.target.readable(x << 4, z << 4);
    }

    @Override
    public boolean isSideSolid(BlockPos pos, EnumFacing side, boolean fallback) {
        return getBlockState(pos).isSideSolid(this, pos, side);
    }

    @Nullable
    @Override
    public TileEntity getTileEntity(BlockPos pos) {
        BlockPos at = pos.toImmutable();
        TileEntity te = this.tiles.get(at);
        if (te == null) {
            IBlockState state = getBlockState(at);
            if (!state.getBlock().hasTileEntity(state)) {
                return null;
            }
            te = state.getBlock().createTileEntity(this, state);
            if (te == null) {
                return null;
            }
            te.setWorld(this);
            te.setPos(at);
            this.tiles.put(at, te);
        }
        return te;
    }

    @Override
    public void setTileEntity(BlockPos pos, @Nullable TileEntity te) {
        if (te != null) {
            BlockPos at = pos.toImmutable();
            te.setWorld(this);
            te.setPos(at);
            this.tiles.put(at, te);
            this.placed.add(at);
        }
    }

    @Override
    public boolean addTileEntity(TileEntity te) {
        return true;
    }

    @Override
    public void removeTileEntity(BlockPos pos) {
        this.tiles.remove(pos);
    }

    @Override
    public void markChunkDirty(BlockPos pos, TileEntity te) {
    }

    // ---- heights, light, biomes: what today's region answers while a chunk is decorated

    @Override
    public int getHeight(int x, int z) {
        return this.target.readable(x, z) ? this.target.height("MOTION_BLOCKING", x, z) : this.target.minY();
    }

    @Override
    public BlockPos getHeight(BlockPos pos) {
        return new BlockPos(pos.getX(), getHeight(pos.getX(), pos.getZ()), pos.getZ());
    }

    @Override
    public BlockPos getPrecipitationHeight(BlockPos pos) {
        return getHeight(pos);
    }

    @Override
    public BlockPos getTopSolidOrLiquidBlock(BlockPos pos) {
        int y = this.target.readable(pos.getX(), pos.getZ())
                ? this.target.height("MOTION_BLOCKING_NO_LEAVES", pos.getX(), pos.getZ()) : this.target.minY();
        return new BlockPos(pos.getX(), y, pos.getZ());
    }

    @Override
    public boolean canSeeSky(BlockPos pos) {
        return pos.getY() >= getHeight(pos.getX(), pos.getZ());
    }

    @Override
    public int getLight(BlockPos pos) {
        return 15;
    }

    @Override
    public int getLight(BlockPos pos, boolean checkNeighbors) {
        return 15;
    }

    @Override
    public int getLightFor(EnumSkyBlock type, BlockPos pos) {
        if (this.building && type == EnumSkyBlock.SKY) {
            // 1.12.2's pieces ask whether they are inside by it; today's by the ground's height.
            return pos.getY() >= ground("OCEAN_FLOOR_WG", pos.getX(), pos.getZ()) ? 15 : 0;
        }
        return type == EnumSkyBlock.SKY ? 15 : 0;
    }

    @Override
    public boolean checkLight(BlockPos pos) {
        return true;
    }

    @Override
    public boolean checkLightFor(EnumSkyBlock type, BlockPos pos) {
        return true;
    }

    @Override
    public Biome getBiome(BlockPos pos) {
        return this.real.getBiomeProvider().getBiome(pos, Biomes.PLAINS);
    }

    @Override
    public Biome getBiomeForCoordsBody(BlockPos pos) {
        return getBiome(pos);
    }

    // ---- everything else: nothing, or the world's own

    @Override
    public void notifyBlockUpdate(BlockPos pos, IBlockState was, IBlockState now, int flags) {
    }

    @Override
    public void markAndNotifyBlock(BlockPos pos, @Nullable Chunk chunk, IBlockState was, IBlockState now, int flags) {
    }

    @Override
    public void notifyNeighborsRespectDebug(BlockPos pos, Block block, boolean observers) {
    }

    @Override
    public void notifyNeighborsOfStateChange(BlockPos pos, Block block, boolean observers) {
    }

    @Override
    public void notifyNeighborsOfStateExcept(BlockPos pos, Block block, EnumFacing skip) {
    }

    @Override
    public void neighborChanged(BlockPos pos, Block block, BlockPos from) {
    }

    @Override
    public void updateObservingBlocksAt(BlockPos pos, Block block) {
    }

    @Override
    public void updateComparatorOutputLevel(BlockPos pos, Block block) {
    }

    @Override
    public boolean spawnEntity(Entity entity) {
        return this.building && this.target.entity(entity);
    }

    @Nullable
    @Override
    public MinecraftServer getMinecraftServer() {
        return this.real.getMinecraftServer();
    }

    @Override
    public LootTableManager getLootTableManager() {
        return this.real.getLootTableManager();
    }

    @Override
    protected IChunkProvider createChunkProvider() {
        return this.chunks;
    }

    /** Chunks asked for as such (by a mod's feature) are empty ones that keep nothing. */
    private final class EmptyProvider implements IChunkProvider {
        @Nullable
        @Override
        public Chunk getLoadedChunk(int x, int z) {
            return null;
        }

        @Override
        public Chunk provideChunk(int x, int z) {
            if (DecorationRegion.this.building) {
                Chunk view = DecorationRegion.this.views.get(ChunkPos.asLong(x, z));
                if (view == null) {
                    view = new View(x, z);
                    DecorationRegion.this.views.put(ChunkPos.asLong(x, z), view);
                }
                return view;
            }
            return new Chunk(DecorationRegion.this, new ChunkPrimer(), x, z);
        }

        @Override
        public boolean tick() {
            return false;
        }

        @Override
        public String makeString() {
            return "DecorationRegion";
        }

        @Override
        public boolean isChunkGeneratedAt(int x, int z) {
            return false;
        }
    }

    /** A chunk of this region, for the pieces that read and write blocks through one. */
    private final class View extends Chunk {
        View(int x, int z) {
            super(DecorationRegion.this, x, z);
        }

        @Override
        public IBlockState getBlockState(int x, int y, int z) {
            return DecorationRegion.this.getBlockState(new BlockPos(this.x << 4 | x & 15, y, this.z << 4 | z & 15));
        }

        @Nullable
        @Override
        public IBlockState setBlockState(BlockPos pos, IBlockState state) {
            IBlockState was = DecorationRegion.this.getBlockState(pos);
            return DecorationRegion.this.place(pos, state, false) ? was : null;
        }

        @Nullable
        @Override
        public TileEntity getTileEntity(BlockPos pos, EnumCreateEntityType mode) {
            return DecorationRegion.this.getTileEntity(pos);
        }

        @Override
        public int getHeightValue(int x, int z) {
            return DecorationRegion.this.getHeight(this.x << 4 | x & 15, this.z << 4 | z & 15);
        }

        @Override
        public BlockPos getPrecipitationHeight(BlockPos pos) {
            return DecorationRegion.this.getPrecipitationHeight(pos);
        }

        @Override
        public int getTopFilledSegment() {
            return DecorationRegion.this.target.maxYExclusive() - 16;
        }

        @Override
        public int getLightFor(EnumSkyBlock type, BlockPos pos) {
            return DecorationRegion.this.getLightFor(type, pos);
        }

        @Override
        public Biome getBiome(BlockPos pos, BiomeProvider provider) {
            return DecorationRegion.this.getBiome(pos);
        }
    }
}
