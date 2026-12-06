package com.exiledradio.backportcore.gametest;

import com.exiledradio.backportcore.block.BlockTestInstance;
import com.exiledradio.backportcore.block.CoreBlocks;
import com.exiledradio.backportcore.block.TileEntityTestInstance;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.structure.StructureBoundingBox;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 1.21.5's {@code StructureUtils}: finding test instance blocks around a position (at the surface, 10 blocks up and
 * down), clearing the space a test takes, and a new empty test. Since Core 1.8.0.
 */
public final class StructureUtils {

    private StructureUtils() {
    }

    public static Rotation rotationForSteps(int steps) {
        switch (steps) {
            case 0: return Rotation.NONE;
            case 1: return Rotation.CLOCKWISE_90;
            case 2: return Rotation.CLOCKWISE_180;
            case 3: return Rotation.COUNTERCLOCKWISE_90;
            default: throw new IllegalArgumentException("rotationSteps must be a value from 0-3. Got value " + steps);
        }
    }

    /** 1.21.5's {@code createNewEmptyTest}: the space cleared, and a test instance block naming the test. */
    public static TileEntityTestInstance createNewEmptyTest(ResourceLocation id, BlockPos pos, BlockPos size, Rotation rotation,
                                                            WorldServer world) {
        StructureBoundingBox box = structureBoundingBox(TileEntityTestInstance.structurePos(pos), size, rotation);
        clearSpaceForStructure(box, world);
        world.setBlockState(pos, CoreBlocks.testInstanceBlock.getDefaultState());
        TileEntityTestInstance te = (TileEntityTestInstance) world.getTileEntity(pos);
        te.set(new TileEntityTestInstance.Data(id, size, rotation, false, TileEntityTestInstance.Status.CLEARED, null));
        return te;
    }

    /** 1.21.5's {@code clearSpaceForStructure}: stone below the structure, air in and above it, no entities but players. */
    public static void clearSpaceForStructure(StructureBoundingBox b, WorldServer world) {
        int floor = b.minY - 1;
        StructureBoundingBox area = new StructureBoundingBox(b.minX - 2, b.minY - 3, b.minZ - 3, b.maxX + 3, b.maxY + 20, b.maxZ + 3);
        IBlockState stone = Blocks.STONE.getDefaultState();
        IBlockState air = Blocks.AIR.getDefaultState();
        for (BlockPos p : BlockPos.getAllInBoxMutable(new BlockPos(area.minX, area.minY, area.minZ), new BlockPos(area.maxX, area.maxY, area.maxZ))) {
            if (world.isOutsideBuildHeight(p)) {
                continue;
            }
            IBlockState state = p.getY() < floor ? stone : air;
            TileEntity te = world.getTileEntity(p);
            if (te instanceof net.minecraft.inventory.IInventory) {
                ((net.minecraft.inventory.IInventory) te).clear();
            }
            BlockPos at = p.toImmutable();
            world.setBlockState(at, state, 2 | 16);
            world.notifyNeighborsOfStateChange(at, state.getBlock(), false);
        }
        clearTicks(world, area);
        AxisAlignedBB box = new AxisAlignedBB(area.minX, area.minY, area.minZ, area.maxX + 1, area.maxY + 1, area.maxZ + 1);
        for (Entity e : world.getEntitiesWithinAABB(Entity.class, box, e -> !(e instanceof EntityPlayer))) {
            e.setDead();
        }
    }

    /** Today's {@code getBlockTicks().clearArea}: the area's scheduled block ticks are dropped. */
    static void clearTicks(WorldServer world, StructureBoundingBox box) {
        world.getPendingBlockUpdates(new StructureBoundingBox(box.minX, box.minY, box.minZ, box.maxX + 1, box.maxY + 1, box.maxZ + 1), true);
    }

    /** Today's {@code getStructureBoundingBox}: the box of a structure of {@code size} at {@code pos}, turned. */
    public static StructureBoundingBox structureBoundingBox(BlockPos pos, BlockPos size, Rotation rotation) {
        boolean quarter = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        int sx = quarter ? size.getZ() : size.getX();
        int sz = quarter ? size.getX() : size.getZ();
        return new StructureBoundingBox(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + sx - 1, pos.getY() + size.getY() - 1,
                pos.getZ() + sz - 1);
    }

    /** @return whether every chunk of the box is loaded (today's game also waits for its entities to tick) */
    static boolean loaded(WorldServer world, StructureBoundingBox box) {
        for (int cx = box.minX >> 4; cx <= box.maxX >> 4; cx++) {
            for (int cz = box.minZ >> 4; cz <= box.maxZ >> 4; cz++) {
                if (!world.getChunkProvider().chunkExists(cx, cz)) {
                    return false;
                }
            }
        }
        return true;
    }

    public static Optional<BlockPos> findTestContainingPos(BlockPos pos, int radius, WorldServer world) {
        for (BlockPos p : findTestBlocks(pos, radius, world)) {
            TileEntity te = world.getTileEntity(p);
            if (te instanceof TileEntityTestInstance && ((TileEntityTestInstance) te).getStructureBoundingBox().isVecInside(pos)) {
                return Optional.of(p);
            }
        }
        return Optional.empty();
    }

    public static Optional<BlockPos> findNearestTest(BlockPos pos, int radius, WorldServer world) {
        return findTestBlocks(pos, radius, world).stream()
                .min(Comparator.comparingInt(p -> Math.abs(p.getX() - pos.getX()) + Math.abs(p.getY() - pos.getY()) + Math.abs(p.getZ() - pos.getZ())));
    }

    /**
     * 1.21.5's {@code findTestBlocks}: test instance blocks within {@code radius} on x and z and 10 up and down from
     * the surface above {@code pos}. Only loaded chunks are looked at (today's game would load the others).
     */
    public static List<BlockPos> findTestBlocks(BlockPos pos, int radius, WorldServer world) {
        BlockPos ground = new BlockPos(pos.getX(), world.getHeight(pos).getY(), pos.getZ());
        int minY = Math.max(0, ground.getY() - 10);
        int maxY = Math.min(world.getHeight() - 1, ground.getY() + 10);
        List<BlockPos> out = new ArrayList<BlockPos>();
        int minX = ground.getX() - radius;
        int maxX = ground.getX() + radius;
        int minZ = ground.getZ() - radius;
        int maxZ = ground.getZ() + radius;
        // Today's betweenClosedStream order (x fastest, then y, then z), read through the loaded chunks' tile
        // entities: a test instance block always has one.
        for (TileEntity te : new ArrayList<TileEntity>(world.loadedTileEntityList)) {
            if (!(te instanceof TileEntityTestInstance) || te.isInvalid()) {
                continue;
            }
            BlockPos p = te.getPos();
            if (p.getX() >= minX && p.getX() <= maxX && p.getY() >= minY && p.getY() <= maxY && p.getZ() >= minZ && p.getZ() <= maxZ
                    && world.getBlockState(p).getBlock() instanceof BlockTestInstance) {
                out.add(p.toImmutable());
            }
        }
        out.sort(Comparator.<BlockPos>comparingInt(BlockPos::getZ).thenComparingInt(BlockPos::getY).thenComparingInt(BlockPos::getX));
        return out;
    }

    /** 1.21.5's {@code lookedAtTestPos}: the nearest test whose structure the entity's look (200 blocks) passes through. */
    public static List<BlockPos> lookedAtTestPos(BlockPos pos, Entity entity, WorldServer world) {
        Vec3d eye = entity.getPositionEyes(1.0F);
        Vec3d end = eye.add(entity.getLookVec().scale(200.0));
        List<BlockPos> out = new ArrayList<BlockPos>();
        for (BlockPos p : findTestBlocks(pos, 200, world)) {
            TileEntity te = world.getTileEntity(p);
            if (te instanceof TileEntityTestInstance && ((TileEntityTestInstance) te).getStructureBounds().calculateIntercept(eye, end) != null) {
                out.add(p);
            }
        }
        out.sort(Comparator.comparingDouble(p -> p.distanceSq(pos)));
        return out.isEmpty() ? out : new ArrayList<BlockPos>(out.subList(0, 1));
    }
}
