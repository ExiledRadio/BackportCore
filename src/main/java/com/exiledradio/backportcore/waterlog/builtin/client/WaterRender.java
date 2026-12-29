package com.exiledradio.backportcore.waterlog.builtin.client;

import com.exiledradio.backportcore.waterlog.builtin.BuiltinWater;
import com.exiledradio.backportcore.waterlog.builtin.ChunkWater;
import com.exiledradio.backportcore.waterlog.builtin.Holders;
import com.exiledradio.backportcore.waterlog.builtin.WaterHooks;
import com.exiledradio.backportcore.waterlog.builtin.WaterNetwork;
import com.exiledradio.backportcore.waterlog.builtin.WaterStore;

import net.minecraft.block.BlockLeaves;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.BlockRendererDispatcher;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.client.MinecraftForgeClient;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

import java.lang.reflect.Method;

/**
 * The client side of Backport Core's built-in waterlogging: the server's water into the client's chunks, and the
 * water drawn in the blocks that keep it (patches P109 to P111).
 *
 * <p>A block that can hold water is also drawn in the translucent layer (P109, {@code canRenderInLayer}); there
 * {@link #renderBlock} draws still water at the position through the dispatcher, as a water block is drawn. OptiFine
 * tags those quads with water's own block id (its {@code BlockFluidRenderer} pushes the state it draws), so shader
 * packs treat it as water. The block's model is drawn in its own layers as before.
 */
public final class WaterRender {

    private static final ThreadLocal<boolean[]> INSIDE = ThreadLocal.withInitial(() -> new boolean[1]);

    private WaterRender() {
    }

    public static void init() {
        WaterStore.setClientWorld(WaterRender::clientWorld);
        WaterNetwork.setClient(WaterRender::receive);
        MinecraftForge.EVENT_BUS.register(new Connect());
    }

    /** A new server has said nothing yet: until it does (an older Core never does), the water applies. */
    public static final class Connect {
        @SubscribeEvent
        public void connect(FMLNetworkEvent.ClientConnectedToServerEvent event) {
            WaterNetwork.forgetServer();
        }
    }

    /** The client's world, on the client's main thread and its chunk render threads only (never the integrated server's). */
    private static World clientWorld() {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.isCallingFromMinecraftThread() || Thread.currentThread().getName().startsWith("Chunk Batcher")) {
            return mc.world;
        }
        return null;
    }

    private static void receive(final IMessage message) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.addScheduledTask(() -> apply(message));
    }

    private static Method heightMap;

    /** {@code Chunk.generateHeightMap} (protected): the client's heightmap, from the blocks and their kept water. */
    private static void rebuildHeightMap(Chunk chunk) {
        try {
            if (heightMap == null) {
                heightMap = ObfuscationReflectionHelper.findMethod(Chunk.class, "func_76590_a", void.class);
            }
            heightMap.invoke(chunk);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // Leaves the heightmap as the chunk packet built it.
        }
    }

    private static void apply(IMessage message) {
        WorldClient world = Minecraft.getMinecraft().world;
        if (world == null) {
            return;
        }
        if (message instanceof WaterNetwork.ChunkData) {
            WaterNetwork.ChunkData data = (WaterNetwork.ChunkData) message;
            Chunk chunk = world.getChunkProvider().getLoadedChunk(data.chunkX, data.chunkZ);
            ChunkWater water = chunk == null ? null : WaterStore.of(chunk);
            if (water != null) {
                data.applyTo(water);
                // The chunk packet built the heightmap before its water arrived: seagrass at the surface read as
                // see-through. Build it again now that kept water dims light there.
                rebuildHeightMap(chunk);
                int x = data.chunkX << 4;
                int z = data.chunkZ << 4;
                world.markBlockRangeForRenderUpdate(x, ChunkWater.MIN_Y, z, x + 15, ChunkWater.MAX_Y - 1, z + 15);
            }
        } else if (message instanceof WaterNetwork.Change) {
            WaterNetwork.Change change = (WaterNetwork.Change) message;
            BlockPos pos = BlockPos.fromLong(change.pos);
            Chunk chunk = world.getChunkProvider().getLoadedChunk(pos.getX() >> 4, pos.getZ() >> 4);
            ChunkWater water = chunk == null ? null : WaterStore.of(chunk);
            if (water != null && water.fromServer(pos, change.water)) {
                world.markBlockRangeForRenderUpdate(pos.add(-1, -1, -1), pos.add(1, 1, 1));
            }
        }
    }

    /**
     * P110, head of {@code BlockRendererDispatcher.renderBlock}: in the translucent layer, draws the kept water of a
     * block that can hold some, then the block's own model only if it is translucent itself.
     *
     * @return -1 to draw as unpatched, 0 or 1 to return false or true
     */
    public static int renderBlock(BlockRendererDispatcher dispatcher, IBlockState state, BlockPos pos, IBlockAccess world,
                                  BufferBuilder buffer) {
        if (!BuiltinWater.activeClient() || MinecraftForgeClient.getRenderLayer() != BlockRenderLayer.TRANSLUCENT
                || !Holders.holds(state.getBlock())) {
            return -1;
        }
        boolean[] inside = INSIDE.get();
        if (inside[0]) {
            return -1;
        }
        inside[0] = true;
        try {
            boolean drew = false;
            if (WaterStore.has(world, pos)) {
                drew = dispatcher.renderBlock(WaterHooks.WATER, pos, world, buffer);
            }
            if (WaterHooks.ownTranslucent(state) && state.getRenderType() != EnumBlockRenderType.INVISIBLE) {
                drew |= dispatcher.renderBlock(state, pos, world, buffer);
            }
            return drew ? 1 : 0;
        } finally {
            inside[0] = false;
        }
    }

    /**
     * P111, head of {@code BlockLiquid.shouldSideBeRendered}: water kept in a block draws no face where the block's
     * own face hides it ({@link #occludesOwnWater}), and no water draws a face against kept water.
     *
     * @return -1 to answer as unpatched, 0 for false
     */
    public static int liquidSide(IBlockState water, IBlockAccess world, BlockPos pos, EnumFacing side) {
        if (side != EnumFacing.UP && occludedByNeighbor(world, pos.offset(side), side)) {
            return 0;
        }
        if (!BuiltinWater.activeClient()) {
            return -1;
        }
        IBlockState here = world.getBlockState(pos);
        if (WaterHooks.waterlogged(world, pos, here) && occludesOwnWater(here, world, pos, side)) {
            return 0;
        }
        BlockPos next = pos.offset(side);
        if (water.getMaterial() == WaterHooks.WATER.getMaterial() && WaterHooks.waterlogged(world, next, world.getBlockState(next))) {
            return 0;
        }
        return -1;
    }

    /**
     * 26.3's {@code isFaceOccludedByNeighbor}: no liquid face draws against a neighbor's solid face. 1.12.2 asks
     * {@code isOpaqueCube} instead, which pistons, stairs and slabs never are, so water drew its sides over them. Blocks
     * that occlude nothing in 26.3 (glass, ice, leaves and other see-through blocks: any not drawn in the solid layer)
     * still show the water's face. The top face is left to 1.12.2 (a liquid's surface sits below the block's top).
     */
    static boolean occludedByNeighbor(IBlockAccess world, BlockPos next, EnumFacing side) {
        IBlockState there = world.getBlockState(next);
        if (there.getMaterial().isLiquid() || there.getBlock().getRenderLayer() != BlockRenderLayer.SOLID
                || there.getBlock() instanceof BlockLeaves) {
            return false;
        }
        return there.getBlockFaceShape(world, next, side.getOpposite()) == BlockFaceShape.SOLID;
    }

    /**
     * 26.3's {@code isFaceOccludedBySelf}: a solid face hides the water kept behind it, except for blocks that occlude
     * nothing (26.3's {@code noOcclusion}): leaves, vanilla's and every mod's {@code BlockLeaves}, which show their water
     * through their gaps with fancy graphics. With fast graphics the opaque leaf faces cover it, as in current Java
     * (the water's sides sit just inside the block's).
     */
    static boolean occludesOwnWater(IBlockState here, IBlockAccess world, BlockPos pos, EnumFacing side) {
        if (here.getBlock() instanceof BlockLeaves) {
            return false;
        }
        return here.getBlockFaceShape(world, pos, side) == BlockFaceShape.SOLID;
    }

    /**
     * P112, the render type {@code RenderChunk.rebuildChunk} checks before drawing a block: a block that holds water
     * but draws no model itself (a sign) is still drawn in the translucent layer, for its water.
     */
    public static EnumBlockRenderType renderType(IBlockState state) {
        EnumBlockRenderType type = state.getRenderType();
        if (type == EnumBlockRenderType.INVISIBLE && BuiltinWater.activeClient()
                && MinecraftForgeClient.getRenderLayer() == BlockRenderLayer.TRANSLUCENT && Holders.holds(state.getBlock())) {
            return EnumBlockRenderType.MODEL;
        }
        return type;
    }
}
