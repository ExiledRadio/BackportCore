package com.exiledradio.backportcore.waterlog.builtin;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.tag.BlockTag;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.backportcore.waterlog.Waterloggable;

import net.minecraft.block.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraftforge.fluids.IFluidBlock;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModContainer;
import net.minecraftforge.fml.common.versioning.ArtifactVersion;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Which blocks hold water with the built-in waterlogging: the same rules Backport Core gives Fluidlogged API
 * ({@code fluidlogged.WaterRules}), without it.
 *
 * <ul>
 *   <li>A {@link Waterloggable} block: by its own answers (a water source only, unless it accepts flowing water).</li>
 *   <li>Another block of the backports' family: never (their dry blocks are dry on purpose).</li>
 *   <li>Vanilla's classes current Java waterlogs, other mods' subclasses included: stairs, slabs (not double),
 *       walls, fences, panes and bars, trapdoors, signs, chests, ender chests, ladders, rails and leaves. With the
 *       setting {@code waterlogging.vanillaBlocks} ALWAYS, also the classes Fluidlogged API's list adds (doors, fence
 *       gates, buttons, pressure plates and the rest).</li>
 *   <li>Anything a mod adds with {@link #allow}.</li>
 *   <li>What a data pack or Core's list for other mods' blocks says ({@link LiquidRules}).</li>
 * </ul>
 */
public final class Holders {

    static final Class<?>[] VANILLA_WET = {
            BlockStairs.class, BlockSlab.class, BlockWall.class, BlockFence.class, BlockPane.class,
            BlockTrapDoor.class, BlockSign.class, BlockChest.class, BlockEnderChest.class, BlockLadder.class,
            BlockRailBase.class, BlockLeaves.class,
    };

    static final Class<?>[] VANILLA_DRY = {
            BlockDoor.class, BlockFenceGate.class, BlockButton.class, BlockBasePressurePlate.class, BlockAnvil.class,
            BlockBanner.class, BlockBeacon.class, BlockBrewingStand.class, BlockDaylightDetector.class,
            BlockDragonEgg.class, BlockEndPortalFrame.class, BlockEnchantmentTable.class, BlockEndRod.class,
            BlockFlowerPot.class, BlockLever.class, BlockPistonBase.class, BlockPistonExtension.class,
            BlockRedstoneDiode.class, BlockRedstoneTorch.class, BlockRedstoneWire.class, BlockSkull.class,
            BlockTripWireHook.class, BlockTripWire.class, BlockHopper.class, BlockMobSpawner.class,
    };

    private static final Map<Block, Boolean> CACHE = new ConcurrentHashMap<Block, Boolean>();
    private static final Map<String, Boolean> FAMILY = new ConcurrentHashMap<String, Boolean>();
    private static final List<Predicate<Block>> EXTRA = new CopyOnWriteArrayList<Predicate<Block>>();

    private Holders() {
    }

    /** Lets more blocks hold a water source (a mod's own rule). Call in pre-init or init. */
    public static void allow(Predicate<Block> rule) {
        EXTRA.add(rule);
        CACHE.clear();
    }

    /** Forgets every answer, after the setting changed. */
    public static void reset() {
        LiquidRules.forget();
        CACHE.clear();
    }

    /** @return whether any state of this block may hold water (fast: asked for every block drawn) */
    public static boolean holds(Block block) {
        int generation = Tags.generation();
        if (generation != cacheGeneration) {
            CACHE.clear();
            cacheGeneration = generation;
        }
        Boolean known = CACHE.get(block);
        if (known == null) {
            known = decide(block);
            CACHE.put(block, known);
        }
        return known;
    }

    /** Tags data packs and mods fill (modern tag files, {@code data/<ns>/tags/block/}): blocks that hold water. */
    public static final String TAG = "backportcore:waterloggable";
    /** Blocks that never hold water, whatever else says so (not a {@link Waterloggable} block's own answer). */
    public static final String NEVER_TAG = "backportcore:never_waterloggable";

    private static volatile int cacheGeneration = -1;

    private static boolean tagged(String tag, Block block) {
        BlockTag t = Tags.block(tag);
        return t != null && t.exists() && t.contains(block);
    }

    private static boolean decide(Block block) {
        if (block instanceof BlockLiquid || block instanceof IFluidBlock || block == null) {
            return false;
        }
        if (block instanceof Waterloggable) {
            return true;
        }
        if (tagged(NEVER_TAG, block)) {
            return false;
        }
        if (tagged(TAG, block)) {
            return true;
        }
        if (isGroundRock(block) || LiquidRules.anyAllows(block)) {
            return true;
        }
        for (Predicate<Block> rule : EXTRA) {
            if (rule.test(block)) {
                return true;
            }
        }
        if (isFamily(block)) {
            return false;
        }
        if (isAny(block, VANILLA_WET)) {
            return true;
        }
        return CoreConfig.waterlogging.vanillaBlocks == CoreConfig.WaterloggingMode.ALWAYS && isAny(block, VANILLA_DRY);
    }

    /** @return whether this state may hold a water source at the position */
    public static boolean canHold(IBlockState state, IBlockAccess world, BlockPos pos) {
        Block block = state.getBlock();
        if (!holds(block)) {
            return false;
        }
        if (block instanceof Waterloggable) {
            return ((Waterloggable) block).canHoldWater(state, world, pos);
        }
        if (tagged(TAG, block)) {
            // A tag entry may name some states only (metadata), as Core's tag files allow.
            return Tags.block(TAG).contains(state);
        }
        return bySettings(state, LiquidStates.WATER);
    }

    /** The rules for a block that is neither the backports' own nor in Core's tag: the data packs' first, then its class. */
    private static boolean bySettings(IBlockState state, IBlockState liquid) {
        Block block = state.getBlock();
        LiquidRules.Rule rule = LiquidRules.find(state, liquid);
        if (rule != null) {
            return rule.allow;
        }
        if (block instanceof BlockSlab && ((BlockSlab) block).isDouble()) {
            return false;
        }
        if (!LiquidRules.anyAllows(block)) {
            return true;
        }
        // A rule made this block a holder, but not in this state or not for this liquid.
        return !isFamily(block) && (isAny(block, VANILLA_WET)
                || CoreConfig.waterlogging.vanillaBlocks == CoreConfig.WaterloggingMode.ALWAYS && isAny(block, VANILLA_DRY));
    }

    /**
     * @param liquid as {@link LiquidStates#of} gives it
     * @return whether this state may hold this liquid at the position, whatever the settings say about the liquid
     */
    public static boolean canHold(IBlockState state, IBlockState liquid, IBlockAccess world, BlockPos pos) {
        if (LiquidStates.isWater(liquid)) {
            return canHold(state, world, pos);
        }
        Block block = state.getBlock();
        if (!holds(block)) {
            return false;
        }
        if (block instanceof Waterloggable) {
            return ((Waterloggable) block).canHoldLiquid(state, liquid, world, pos);
        }
        if (tagged(TAG, block) && !Tags.block(TAG).contains(state)) {
            return false;
        }
        return bySettings(state, liquid);
    }

    /** @return whether flowing water (not only a source) may run into this state */
    public static boolean acceptsFlowing(IBlockState state) {
        Block block = state.getBlock();
        return block instanceof Waterloggable && ((Waterloggable) block).acceptsFlowingWater(state);
    }

    /**
     * Other mods' small ground rocks, which current Java's look-alikes (pointed dripstone, small amethyst buds) hold
     * water like: No Tree Punching's loose rocks ({@code notreepunching:loose_rock/*}), which RLCraft Dregora scatters
     * on ocean floors, where they left an air hole in the water. Water sources only. Only matches when No Tree
     * Punching is installed (by registry name, no class of it is loaded).
     */
    public static boolean isGroundRock(Block block) {
        ResourceLocation name = block == null ? null : block.getRegistryName();
        return name != null && "notreepunching".equals(name.getNamespace()) && name.getPath().startsWith("loose_rock");
    }

    /**
     * @return whether world generation's placement of this block keeps or takes water: our own blocks (seagrass, kelp,
     * dripstone and lichen in flooded caves, which their features place wet) and ground rocks (No Tree Punching puts
     * its rocks in place of seagrass). Other blocks a generator places into water are dry, as a 26.3 feature or
     * structure sets them without {@code waterlogged=true}.
     */
    public static boolean wetInWorldGen(Block block) {
        return block instanceof Waterloggable || isGroundRock(block);
    }

    /** @return whether a block of this state needs water to exist */
    public static boolean required(IBlockState state) {
        Block block = state.getBlock();
        return block instanceof Waterloggable && ((Waterloggable) block).waterNeed(state) == Waterloggable.Need.REQUIRED;
    }

    private static boolean isAny(Block block, Class<?>[] classes) {
        for (Class<?> c : classes) {
            if (c.isInstance(block)) {
                return true;
            }
        }
        return false;
    }

    /** @return true for a block registered by Backport Core or by a mod that requires it */
    static boolean isFamily(Block block) {
        ResourceLocation name = block.getRegistryName();
        if (name == null) {
            return false;
        }
        String mod = name.getNamespace();
        Boolean known = FAMILY.get(mod);
        if (known == null) {
            known = requiresCore(mod);
            FAMILY.put(mod, known);
        }
        return known;
    }

    private static boolean requiresCore(String modId) {
        if (BackportCore.MOD_ID.equals(modId)) {
            return true;
        }
        ModContainer mod = Loader.instance().getIndexedModList().get(modId);
        if (mod == null) {
            return false;
        }
        for (ArtifactVersion v : mod.getRequirements()) {
            if (BackportCore.MOD_ID.equals(v.getLabel())) {
                return true;
            }
        }
        for (ArtifactVersion v : mod.getDependencies()) {
            if (BackportCore.MOD_ID.equals(v.getLabel())) {
                return true;
            }
        }
        return false;
    }
}
