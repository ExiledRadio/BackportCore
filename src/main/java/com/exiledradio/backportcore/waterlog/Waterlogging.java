package com.exiledradio.backportcore.waterlog;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.structure.DecorationRegion;
import com.exiledradio.backportcore.util.ModIds;
import com.exiledradio.backportcore.waterlog.builtin.BuiltinWater;
import com.exiledradio.backportcore.waterlog.builtin.LiquidStates;
import com.exiledradio.backportcore.waterlog.builtin.WaterNetwork;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.versioning.ComparableVersion;

import java.util.Map;

import javax.annotation.Nullable;

/**
 * Reading and setting a position's water, for generation, tests and the blocks themselves.
 *
 * <p>"Water" means vanilla's water block (or a block of water material), or water Fluidlogged API keeps beside
 * a block (a waterlogged block). Fluidlogged API is optional: without it Core's own waterlogging does the work ({@code
 * builtin}). With neither ({@code waterlogging.builtIn} off), no block holds water, and every method here answers as
 * 1.12.2 would ({@link #isAvailable()} is false, {@link #hasWater} is true for water blocks only,
 * {@link #setWater} never adds any). Every method is safe on any block: one that cannot hold water just answers
 * false. Server thread, on loaded positions.
 */
public final class Waterlogging {

    /** Fluidlogged API's mod id. */
    public static final String FLUIDLOGGED_API = ModIds.FLUIDLOGGED_API;

    /**
     * Fluidlogged API's extra block flag: setting a block with it removes any water kept there, where
     * Fluidlogged API would otherwise keep it with a block that can hold it. Without Fluidlogged API it is
     * never passed on.
     */
    public static final int REMOVE_WATER = 32;

    private static volatile WaterBackend backend;

    private Waterlogging() {
    }

    /**
     * @return true when blocks can hold water, through Fluidlogged API or Core's own waterlogging; false when every
     * {@link Waterloggable} block is as dry as before 1.13
     */
    public static boolean isAvailable() {
        return backend() != WaterBackend.NONE;
    }

    private static WaterBackend backend() {
        WaterBackend b = backend;
        if (b == null) {
            synchronized (Waterlogging.class) {
                b = backend;
                if (b == null) {
                    if (Loader.isModLoaded(FLUIDLOGGED_API)) {
                        b = load("fluidlogged.FluidloggedWater");
                    } else if (CoreConfig.waterlogging.builtIn && !olderFamilyMod()) {
                        b = new BuiltinWater();
                        BuiltinWater.start();
                    } else {
                        b = WaterBackend.NONE;
                    }
                    backend = b;
                }
            }
        }
        return b;
    }

    /**
     * Family releases that read {@link #isAvailable()} as "Fluidlogged API is installed" and then reach its classes:
     * mod id, then the first release that does not. With one of them older than that, the built-in waterlogging stays
     * off (as with {@code builtIn} false), so it never crashes them.
     */
    private static final String[][] FLUIDLOGGED_ONLY = {
            {ModIds.UPDATE_AQUATIC, "Update Aquatic Backport", "1.5.0"},
    };

    /** @return true (and logs why) when an installed family mod predates the built-in waterlogging */
    private static boolean olderFamilyMod() {
        Map<String, ModContainer> mods = Loader.instance().getIndexedModList();
        for (String[] gate : FLUIDLOGGED_ONLY) {
            ModContainer mod = mods.get(gate[0]);
            if (mod == null) {
                continue;
            }
            String version = mod.getVersion();
            if (version == null || version.isEmpty() || !Character.isDigit(version.charAt(0))) {
                continue;
            }
            if (new ComparableVersion(version)
                    .compareTo(new ComparableVersion(gate[2])) < 0) {
                BackportCore.LOGGER.warn("Backport Core's own waterlogging is off: {} {} expects Fluidlogged API whenever "
                        + "waterlogging is available and would crash without it. Update {} to {} or later.",
                        gate[1], version, gate[1], gate[2]);
                return true;
            }
        }
        return false;
    }

    /** Fluidlogged API's side is reached by name only, so this class loads without it. */
    private static WaterBackend load(String name) {
        try {
            return (WaterBackend) Class.forName(Waterlogging.class.getPackage().getName() + "." + name).newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Backport Core could not reach Fluidlogged API", e);
        }
    }

    /**
     * @return true when Fluidlogged API is installed and its waterlogging is the one in use; false with Backport Core's
     * own (or none). Only reach Fluidlogged API's classes when this is true.
     */
    public static boolean isFluidloggedApi() {
        return Loader.isModLoaded(FLUIDLOGGED_API);
    }

    /** @return true when Backport Core's own waterlogging is in use (Fluidlogged API not installed, setting on) */
    public static boolean isBuiltIn() {
        return backend() instanceof BuiltinWater;
    }

    /**
     * @return the fluid at the position as a block state: water kept beside a block reads as still water, any other
     * position as its own block
     */
    public static IBlockState fluidOrReal(IBlockAccess world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        if (state.getMaterial() != Material.WATER && hasWaterSource(world, pos)
                && !(state.getBlock() instanceof BlockLiquid)) {
            return Blocks.WATER.getDefaultState();
        }
        return state;
    }

    /** @return true if the position holds water: a water block, or a block with water kept beside it */
    public static boolean hasWater(IBlockAccess world, BlockPos pos) {
        if (world instanceof DecorationRegion) {
            return ((DecorationRegion) world).hasWaterSource(pos)
                    || world.getBlockState(pos).getMaterial() == Material.WATER;
        }
        return backend().hasWater(world, pos);
    }

    /**
     * @return true if the position's water is a still source, as ocean water and the water of a
     * waterlogged block are
     */
    public static boolean hasWaterSource(IBlockAccess world, BlockPos pos) {
        if (world instanceof DecorationRegion) {
            return ((DecorationRegion) world).hasWaterSource(pos);
        }
        return backend().hasWaterSource(world, pos);
    }

    /**
     * @return true if this state can hold water at the position (asks Fluidlogged API, configs included);
     * always false without Fluidlogged API
     */
    public static boolean canHoldWater(IBlockState state, World world, BlockPos pos) {
        return backend().canHoldWater(state, world, pos);
    }

    /**
     * Adds a water source to the block at the position, or removes its water.
     *
     * <p>With block flag 1 the new water is live at once, as a bucket's is: it flows into open space
     * beside it. Without it (generation) it stays still until something next to it changes, as
     * generated water does.
     *
     * @param flags block flags, as {@code World.setBlockState} takes them (2: tell clients, 1: update)
     * @return false if the block cannot hold water (adding; always, without Fluidlogged API), is a fluid itself
     * (removing), or the world refused the change (water vaporizes in the Nether)
     */
    public static boolean setWater(World world, BlockPos pos, boolean water, int flags) {
        if (world instanceof DecorationRegion) {
            IBlockState state = world.getBlockState(pos);
            return (!water || backend().canHoldWater(state, world, pos)) && ((DecorationRegion) world).place(pos, state, water);
        }
        return backend().setWater(world, pos, water, flags);
    }

    /**
     * @return the liquid at the position as a block state: a liquid block's own (as its still block, with the level), or the
     * one kept beside another block; null for none
     * @since 1.9.6
     */
    @Nullable
    public static IBlockState getLiquid(IBlockAccess world, BlockPos pos) {
        if (world instanceof DecorationRegion) {
            IBlockState own = LiquidStates.of(world.getBlockState(pos));
            return own != null ? own : ((DecorationRegion) world).hasWaterSource(pos) ? LiquidStates.WATER : null;
        }
        return backend().getLiquid(world, pos);
    }

    /**
     * @param liquid a liquid's block state, such as {@code Blocks.LAVA.getDefaultState()} or another mod's fluid block
     * @return true if this state can hold this liquid at the position, by the block, the rules of data packs and the
     * settings (unless a server allows more, a water source only)
     * @since 1.9.6
     */
    public static boolean canHoldLiquid(IBlockState state, IBlockState liquid, World world, BlockPos pos) {
        return backend().canHoldLiquid(state, liquid, world, pos);
    }

    /**
     * Puts a liquid into the block at the position, or takes out the one it holds.
     *
     * @param liquid a liquid's block state, or null for none
     * @param flags  as for {@link #setWater(World, BlockPos, boolean, int)}
     * @return false if the block cannot hold it (or is a liquid itself), or the liquid boils away in this world
     * @since 1.9.6
     */
    public static boolean setLiquid(World world, BlockPos pos, @Nullable IBlockState liquid, int flags) {
        if (world instanceof DecorationRegion) {
            return (liquid == null || LiquidStates.of(liquid) == LiquidStates.WATER) && setWater(world, pos, liquid != null, flags);
        }
        return !world.getBlockState(pos).getMaterial().isLiquid() && backend().setLiquid(world, pos, liquid, flags);
    }

    /**
     * Places a block and keeps the water that was there: kelp into the sea, a reef block over
     * seagrass, a sea pickle on the floor. Where the new block cannot hold water (or without Fluidlogged API), it
     * replaces the water as any block would.
     *
     * @return true if the block was placed
     */
    public static boolean placeKeepingWater(World world, BlockPos pos, IBlockState state, int flags) {
        if (world instanceof DecorationRegion) {
            DecorationRegion region = (DecorationRegion) world;
            return region.place(pos, state, region.hasWaterSource(pos) && backend().canHoldWater(state, world, pos));
        }
        return backend().placeKeepingWater(world, pos, state, flags);
    }

    /**
     * Places a block with a water source, whatever was there: a structure's waterlogged stairs, kelp
     * planted in a pocket of air.
     *
     * @return true if the block was placed with its water; false if it was not placed, or was placed
     * dry because it cannot hold water here (always dry without Fluidlogged API)
     */
    public static boolean placeWithWater(World world, BlockPos pos, IBlockState state, int flags) {
        if (world instanceof DecorationRegion) {
            boolean holds = backend().canHoldWater(state, world, pos);
            return ((DecorationRegion) world).place(pos, state, holds) && holds;
        }
        return backend().placeWithWater(world, pos, state, flags);
    }

    /**
     * Places a block with no water, whatever was there.
     *
     * @return true if the block was placed
     */
    public static boolean placeDry(World world, BlockPos pos, IBlockState state, int flags) {
        if (world instanceof DecorationRegion) {
            return ((DecorationRegion) world).place(pos, state, false);
        }
        return backend().placeDry(world, pos, state, flags);
    }

    /**
     * Lets the water kept in a block flow out at once, as a fluid tick with no delay (a generated chunk's marked fluids).
     * The block stays. Nothing where the position is not a block with water in it.
     *
     * @since 1.9.0
     */
    public static void flow(World world, BlockPos pos) {
        if (!(world.getBlockState(pos).getBlock() instanceof BlockLiquid) && hasWaterSource(world, pos)) {
            backend().flow(world, pos);
        }
    }

    /**
     * For terrain generation that fills a {@link ChunkPrimer} (before decoration): gives the block at
     * these chunk-local coordinates a water source, or takes it away. The block itself is set on the
     * primer as usual. Fluidlogged API moves the water into the chunk with the blocks; without it, nothing.
     */
    public static void setWater(ChunkPrimer primer, int x, int y, int z, boolean water) {
        backend().setWater(primer, x, y, z, water);
    }

    /**
     * Backport Core's own pre-init calls this; nothing else should. With Fluidlogged API: the family's water
     * rules, source forming's checks and the stored-property conversions. Without it: older worlds' Fluidlogged
     * API water is carried through every save untouched ({@link KeptWater}), for when it is installed again.
     */
    public static void init() {
        if (!isFluidloggedApi()) {
            // The water channels and the login message, whatever the setting (server and client may differ).
            WaterNetwork.init();
        }
        if (isBuiltIn()) {
            WaterlogMigration.listen();
        } else if (isAvailable()) {
            try {
                Class.forName(Waterlogging.class.getPackage().getName() + ".fluidlogged.WaterRules")
                        .getMethod("register").invoke(null);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Backport Core could not reach Fluidlogged API", e);
            }
            WaterlogMigration.listen();
        } else {
            BackportCore.LOGGER.info("Waterlogging is off (no Fluidlogged API, and waterlogging.builtIn false or an older backport, see above): the "
                    + "backports' blocks will not hold water.");
            MinecraftForge.EVENT_BUS.register(new KeptWater());
        }
    }

    /**
     * One-time move of a released block's stored {@code waterlogged} property into Fluidlogged API
     * water, for a block that shipped its own waterlogging before this library had any.
     *
     * <p>Keep the property in the block's state, and its bit in the metadata, while older worlds may
     * still hold it. Each chunk is checked once, when it loads, and every state of {@code block} with
     * the property true becomes the same state with it false plus a water source. New placements
     * should never set it. Call in pre-init or init. Without Fluidlogged API nothing is converted (and
     * nothing is marked checked), so the property waits for it.
     */
    public static void migrateStoredProperty(Block block, IProperty<Boolean> waterlogged) {
        WaterlogMigration.register(block, waterlogged);
    }
}
