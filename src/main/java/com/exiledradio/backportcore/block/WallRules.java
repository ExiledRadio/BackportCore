package com.exiledradio.backportcore.block;

import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.presentation.Presentation;

import net.minecraft.block.Block;
import net.minecraft.block.BlockBasePressurePlate;
import net.minecraft.block.BlockBanner;
import net.minecraft.block.BlockSign;
import net.minecraft.block.BlockWall;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import javax.annotation.Nullable;

/**
 * 1.16's rule for a wall's shape ({@code WallBlock.updateShape}), for {@link ModernWall} and, through patch P485, for
 * 1.12.2's {@link BlockWall} and every mod's wall built on it: a side goes up to the block above that covers it, and a wall
 * that runs straight through has a post only for what stands on it. 1.12.2 left a gap of two pixels under a second row and
 * put a post under every block.
 *
 * <p>Sides are bits by {@link EnumFacing#getHorizontalIndex}. A {@code BlockWall} has no property for a tall side, so its
 * state stays 1.12.2's (resource packs and mods read it) and {@link WallState} tells the model alone
 * ({@code client.WallModels}).
 */
public final class WallRules {

    /** The bit for the post, above the four sides'. */
    static final int POST = 16;
    private static final int SIDES = 15;
    private static final int NORTH_SOUTH = bit(EnumFacing.NORTH) | bit(EnumFacing.SOUTH);
    private static final int EAST_WEST = bit(EnumFacing.EAST) | bit(EnumFacing.WEST);

    /** The volume vanilla tests the block above against for the post: the center column. */
    private static final AxisAlignedBB POST_TEST = new AxisAlignedBB(7 / 16.0, 0, 7 / 16.0, 9 / 16.0, 1, 9 / 16.0);

    /** The blocks whose models can show a tall side; filled on a client as models are baked. */
    private static volatile Set<Block> raised = Collections.emptySet();
    private static Boolean since;

    private WallRules() {
    }

    static int bit(EnumFacing side) {
        return 1 << side.getHorizontalIndex();
    }

    /** @return true if 1.12.2's walls take 1.16's shape: with a backport of 1.16 or later, unless the setting is off */
    public static boolean on() {
        if (since == null) {
            since = Presentation.installedNewest().isAtLeast("1.16");
        }
        return since && CoreConfig.rendering.modernWalls;
    }

    /** For the self-tests, which run without a backport of 1.16: on or off, or null to ask for the installed version again. */
    public static void setForTests(@Nullable Boolean modern) {
        since = modern;
    }

    // ------------------------------------------------------------------------------------------------
    // The rule
    // ------------------------------------------------------------------------------------------------

    /** What is above a wall, as the wall sees it. */
    static final class Above {

        final IBlockState state;
        /** The sides, and with {@link #POST} the middle, it covers from above. */
        final int covered;
        /** It is a wall with a post. */
        final boolean wallPost;

        private Above(IBlockState state, int covered, boolean wallPost) {
            this.state = state;
            this.covered = covered;
            this.wallPost = wallPost;
        }
    }

    /** @param outline whether a {@link ModernWall#sideShapeOverride} block counts by its outline (26.4), not its collision */
    static Above above(IBlockAccess world, BlockPos up, boolean outline) {
        IBlockState state = world.getBlockState(up);
        Block block = state.getBlock();
        if (block instanceof ModernWall || block instanceof BlockWall) {
            // Asked once: a wall's own box asks the wall above it again, and in a high wall that would double at each row.
            IBlockState actual = state.getActualState(world, up);
            if (block instanceof ModernWall) {
                return new Above(actual, ModernWall.sides(actual) | POST, actual.getValue(ModernWall.UP));
            }
            if (known(actual)) {
                return new Above(actual, sides(actual) | POST, actual.getValue(BlockWall.UP));
            }
        }
        AxisAlignedBB shape = bottom(state, world, up, outline);
        int covered = 0;
        if (shape != null) {
            for (EnumFacing f : EnumFacing.HORIZONTALS) {
                if (covers(shape, sideTest(f))) {
                    covered |= bit(f);
                }
            }
            if (covers(shape, POST_TEST)) {
                covered |= POST;
            }
        }
        return new Above(state, covered, false);
    }

    /** @return the box of a block that rests on the wall below it, or null for none that is known */
    @Nullable
    private static AxisAlignedBB bottom(IBlockState state, IBlockAccess world, BlockPos pos, boolean outline) {
        if (state.getBlock().isAir(state, world, pos)) {
            return null;
        }
        if (ModernWall.sideShapeOverride(state)) {
            return outline ? state.getBoundingBox(world, pos) : state.getCollisionBoundingBox(world, pos);
        }
        if (state.getBlockFaceShape(world, pos, EnumFacing.DOWN) == BlockFaceShape.SOLID) {
            return Block.FULL_BLOCK_AABB;
        }
        AxisAlignedBB box = state.getCollisionBoundingBox(world, pos);
        // Stairs upside down and many mods' pipes say a full block here and list their parts elsewhere.
        return Block.FULL_BLOCK_AABB.equals(box) && !state.isFullCube() ? null : box;
    }

    /** The half of the center strip on one side, which the block above must cover for that side to be tall. */
    private static AxisAlignedBB sideTest(EnumFacing f) {
        double lo = 7 / 16.0;
        double hi = 9 / 16.0;
        switch (f) {
            case NORTH:
                return new AxisAlignedBB(lo, 0, 0, hi, 1, hi);
            case SOUTH:
                return new AxisAlignedBB(lo, 0, lo, hi, 1, 1);
            case WEST:
                return new AxisAlignedBB(0, 0, lo, hi, 1, hi);
            default:
                return new AxisAlignedBB(lo, 0, lo, 1, 1, hi);
        }
    }

    /** @return true when {@code shape}'s bottom face (a box resting on y 0) covers {@code test} seen from below */
    private static boolean covers(AxisAlignedBB shape, AxisAlignedBB test) {
        return shape.minY <= 0 && shape.maxY > 0
                && shape.minX <= test.minX && shape.maxX >= test.maxX && shape.minZ <= test.minZ && shape.maxZ >= test.maxZ;
    }

    /** @return true for connections with nothing to either side, or that run straight on: only these can lack a post */
    static boolean straight(int connected) {
        return connected == NORTH_SOUTH || connected == EAST_WEST || connected == SIDES;
    }

    /** 1.16's {@code shouldRaisePost}. */
    static boolean post(int connected, int tall, Above above, boolean needed) {
        if (above.wallPost || !straight(connected)) {
            return true;
        }
        if ((tall & NORTH_SOUTH) == NORTH_SOUTH || (tall & EAST_WEST) == EAST_WEST) {
            return false;
        }
        return needed || (above.covered & POST) != 0;
    }

    /** @return true for what stands on a wall's post without covering it: 1.16's {@code #wall_post_override}, and lanterns */
    static boolean needsPost(IBlockState above) {
        Block b = above.getBlock();
        if (b == Blocks.TORCH || b == Blocks.REDSTONE_TORCH || b == Blocks.UNLIT_REDSTONE_TORCH || b == Blocks.TRIPWIRE
                || b == Blocks.END_ROD || b instanceof BlockSign || b instanceof BlockBanner || b instanceof BlockBasePressurePlate) {
            return true;
        }
        String path = b.getRegistryName() == null ? "" : b.getRegistryName().getPath();
        return path.endsWith("lantern") || path.endsWith("_torch") || path.equals("torch");
    }

    // ------------------------------------------------------------------------------------------------
    // 1.12.2's walls (patch P485)
    // ------------------------------------------------------------------------------------------------

    /** @return true if a wall's state has vanilla's properties (a mod's own may not) */
    private static boolean known(IBlockState state) {
        Collection<IProperty<?>> keys = state.getPropertyKeys();
        return keys.contains(BlockWall.UP) && keys.contains(BlockWall.NORTH) && keys.contains(BlockWall.EAST)
                && keys.contains(BlockWall.SOUTH) && keys.contains(BlockWall.WEST);
    }

    private static int sides(IBlockState actual) {
        return (actual.getValue(BlockWall.NORTH) ? bit(EnumFacing.NORTH) : 0) | (actual.getValue(BlockWall.EAST) ? bit(EnumFacing.EAST) : 0)
                | (actual.getValue(BlockWall.SOUTH) ? bit(EnumFacing.SOUTH) : 0) | (actual.getValue(BlockWall.WEST) ? bit(EnumFacing.WEST) : 0);
    }

    /** P485, {@code BlockWall.getActualState}: 1.12.2's answer with 1.16's post. */
    public static IBlockState actual(IBlockState actual, IBlockAccess world, BlockPos pos) {
        if (!on() || !known(actual)) {
            return actual;
        }
        int connected = sides(actual);
        if (!straight(connected)) {
            return actual;
        }
        Above above = above(world, pos.up(), ModernWall.sideShapeOutline());
        return actual.withProperty(BlockWall.UP, post(connected, connected & above.covered, above, needsPost(above.state)));
    }

    /** P485, {@code BlockWall.getBoundingBox}: the outline goes up with a tall side. */
    public static AxisAlignedBB outline(AxisAlignedBB box, IBlockState state, IBlockAccess world, BlockPos pos) {
        if (box.maxY >= 1.0D || !on()) {
            return box;
        }
        return tall(state.getActualState(world, pos), world, pos) == 0 ? box
                : new AxisAlignedBB(box.minX, box.minY, box.minZ, box.maxX, 1.0D, box.maxZ);
    }

    /** P485, {@code BlockWall.getExtendedState}: for a model that can show them, the state with its tall sides. */
    public static IBlockState extended(IBlockState extended, IBlockState actual, IBlockAccess world, BlockPos pos) {
        if (!raised.contains(actual.getBlock()) || !on()) {
            return extended;
        }
        int tall = tall(actual, world, pos);
        return tall == 0 ? extended : new WallState(actual, tall);
    }

    /** @return the tall sides of a {@code BlockWall} in its actual state */
    public static int tall(IBlockState actual, IBlockAccess world, BlockPos pos) {
        if (!known(actual)) {
            return 0;
        }
        int connected = sides(actual);
        return connected == 0 ? 0 : connected & above(world, pos.up(), ModernWall.sideShapeOutline()).covered;
    }

    /** Client: the walls whose models show tall sides, from {@code client.WallModels}. */
    public static void setRaised(Collection<Block> blocks) {
        Set<Block> set = Collections.newSetFromMap(new IdentityHashMap<Block, Boolean>());
        set.addAll(blocks);
        raised = set;
    }
}
