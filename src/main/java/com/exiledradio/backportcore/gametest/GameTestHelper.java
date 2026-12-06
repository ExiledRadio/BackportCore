package com.exiledradio.backportcore.gametest;

import com.exiledradio.backportcore.block.TileEntityTestBlock;

import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.WorldServer;

import java.util.function.Consumer;

/**
 * The part of 1.21.5's {@code GameTestHelper} that block-based and built-in tests use: positions relative to the
 * test's start corner, {@code succeed}, {@code fail}, {@code onEachTick} and {@code forEveryBlockInStructure}. Since
 * Core 1.8.0.
 */
public final class GameTestHelper {

    private final GameTestInfo info;

    GameTestHelper(GameTestInfo info) {
        this.info = info;
    }

    public WorldServer getLevel() {
        return this.info.getLevel();
    }

    public BlockPos absolutePos(BlockPos relative) {
        BlockPos origin = this.info.getTestOrigin();
        BlockPos rotated = rotate(relative, this.info.getRotation());
        return origin.add(rotated);
    }

    private static BlockPos rotate(BlockPos p, net.minecraft.util.Rotation r) {
        switch (r) {
            case CLOCKWISE_90: return new BlockPos(-p.getZ(), p.getY(), p.getX());
            case CLOCKWISE_180: return new BlockPos(-p.getX(), p.getY(), -p.getZ());
            case COUNTERCLOCKWISE_90: return new BlockPos(p.getZ(), p.getY(), -p.getX());
            default: return p;
        }
    }

    public IBlockState getBlockState(BlockPos relative) {
        return getLevel().getBlockState(absolutePos(relative));
    }

    /** 1.21.5's {@code getBlockEntity(pos, TestBlockEntity.class)}: fails the test when there is none. */
    public TileEntityTestBlock getTestBlock(BlockPos relative) {
        TileEntity te = getLevel().getTileEntity(absolutePos(relative));
        if (!(te instanceof TileEntityTestBlock)) {
            throw new GameTestException.Assert(new net.minecraft.util.text.TextComponentTranslation("test.error.wrong_block_entity",
                    te == null ? "null" : String.valueOf(TileEntity.getKey(te.getClass()))), this.info.getTick());
        }
        return (TileEntityTestBlock) te;
    }

    public void succeed() {
        this.info.succeed();
    }

    public void fail(ITextComponent message) {
        throw new GameTestException.Assert(message, this.info.getTick());
    }

    public void fail(String message) {
        fail(new TextComponentString(message));
    }

    /** 1.21.5's {@code onEachTick}: the action on every tick from now until the timeout. */
    public void onEachTick(Runnable action) {
        for (long t = this.info.getTick(); t < this.info.getTimeoutTicks(); t++) {
            this.info.setRunAtTickTime(t, action);
        }
    }

    /**
     * 1.21.5's {@code forEveryBlockInStructure}: every relative position of the structure (x fastest, then y, then z;
     * the relative box's {@code contract(1, 1, 1)} only takes its far faces back to the last block).
     */
    public void forEveryBlockInStructure(Consumer<BlockPos> action) {
        AxisAlignedBB box = this.info.getStructureBounds();
        int sx = (int) Math.round(box.maxX - box.minX);
        int sy = (int) Math.round(box.maxY - box.minY);
        int sz = (int) Math.round(box.maxZ - box.minZ);
        net.minecraft.util.Rotation r = this.info.getRotation();
        if (r == net.minecraft.util.Rotation.CLOCKWISE_90 || r == net.minecraft.util.Rotation.COUNTERCLOCKWISE_90) {
            int t = sx;
            sx = sz;
            sz = t;
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int z = 0; z < sz; z++) {
            for (int y = 0; y < sy; y++) {
                for (int x = 0; x < sx; x++) {
                    action.accept(p.setPos(x, y, z));
                }
            }
        }
    }
}
