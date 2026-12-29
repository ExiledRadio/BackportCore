package com.exiledradio.backportcore.selftest.block;

import com.exiledradio.backportcore.asm.Asm;
import com.exiledradio.backportcore.selftest.SelfTestMod;
import com.exiledradio.backportcore.shape.BlockShaped;
import com.exiledradio.backportcore.shape.BooleanOp;
import com.exiledradio.backportcore.shape.Shape;
import com.exiledradio.backportcore.shape.ShapeHooks;
import com.exiledradio.backportcore.shape.Shapes;
import com.exiledradio.backportcore.shape.StateShapes;
import com.exiledradio.backportcore.supply.tile.SuppliedFurniture;

import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.MoverType;
import net.minecraft.entity.passive.EntityChicken;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityTippedArrow;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntityPiston;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.registries.IForgeRegistry;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Core 1.6.0's multi-box block shapes ({@code shape/}): the shape engine (boxes, joins, edges, rotation, against today's
 * numbers), and in the world a stair-like test block ({@link TestShaped}, a {@link BlockShaped}) for collision (an
 * entity landing on each half, a piston's tile), ray traces (the crosshair, each box picked), P99's arrows (through the
 * gap, stuck in the box), a real piston push, and Core's own lectern and bell. {@code -PselftestOnly=shapes}.
 */
public final class ShapeTests {

    public static TestShaped shaped;

    private ShapeTests() {
    }

    /** A stair-like block: a bottom slab and a top half on the side it faces. Collision and outline are one shape. */
    public static final class TestShaped extends BlockShaped {
        static final PropertyDirection FACING = BlockHorizontal.FACING;
        static final Shape NORTH = Shapes.or(Shapes.box(0, 0, 0, 1, 0.5, 1), Shapes.box(0, 0.5, 0, 1, 1, 0.5));
        static final Map<EnumFacing, Shape> BY_FACING = Shapes.rotateHorizontal(NORTH);
        private final StateShapes shapes;

        TestShaped() {
            super(Material.ROCK);
            setRegistryName(SelfTestMod.MOD_ID, "test_shaped");
            setTranslationKey("test_shaped");
            setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
            this.shapes = StateShapes.of(this, s -> BY_FACING.get(s.getValue(FACING)));
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, FACING);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3));
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return state.getValue(FACING).getHorizontalIndex();
        }

        @Override
        public Shape getShape(IBlockState state, IBlockAccess world, BlockPos pos) {
            return this.shapes.get(state);
        }
    }

    public static void blocks(IForgeRegistry<Block> registry) {
        shaped = new TestShaped();
        registry.register(shaped);
    }

    private static BlockPos area(WorldServer world) {
        BlockPos s = world.getSpawnPoint();
        return new BlockPos(s.getX() + 340, 200, s.getZ() - 300);
    }

    private static int edges(Shape s) {
        final int[] n = {0};
        s.forAllEdges((x1, y1, z1, x2, y2, z2) -> n[0]++);
        return n[0];
    }

    private static Set<String> boxSet(Shape s) {
        Set<String> out = new HashSet<String>();
        for (AxisAlignedBB b : s.toBoxes()) {
            out.add(String.format("%.4f,%.4f,%.4f,%.4f,%.4f,%.4f", b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ));
        }
        return out;
    }

    @Nullable
    private static Block find(Class<?> type) {
        for (Block b : ForgeRegistries.BLOCKS.getValuesCollection()) {
            if (type.isInstance(b)) {
                return b;
            }
        }
        return null;
    }

    public static void schedule() {
        then(1, "shapes: the engine", world -> {
            Shape full = Shapes.block();
            check("shapes: two halves make the full block, equal however built",
                    Shapes.or(Shapes.box(0, 0, 0, 1, 0.5, 1), Shapes.box(0, 0.5, 0, 1, 1, 1)).equals(full), full);
            check("shapes: a box with no height is empty, as today", Shapes.pixels(0, 15, 0, 16, 15, 16).isEmpty());
            Shape cut = Shapes.join(full, Shapes.box(0, 0.5, 0, 1, 1, 1), BooleanOp.ONLY_FIRST);
            check("shapes: join ONLY_FIRST cuts the top half away", cut.equals(Shapes.box(0, 0, 0, 1, 0.5, 1)), cut);
            check("shapes: join AND of two halves is empty", Shapes.join(Shapes.box(0, 0, 0, 1, 0.5, 1),
                    Shapes.box(0, 0.5, 0, 1, 1, 1), BooleanOp.AND).isEmpty());
            check("shapes: joinIsNotEmpty", Shapes.joinIsNotEmpty(full, Shapes.box(0.2, 0.2, 0.2, 0.4, 0.4, 0.4), BooleanOp.AND));
            Shape stair = TestShaped.NORTH;
            check("shapes: the stair is two boxes", stair.toBoxes().size() == 2, stair);
            check("shapes: bounds of the stair are the block", stair.bounds().equals(Block.FULL_BLOCK_AABB), stair.bounds());
            check("shapes: the empty shape has no bounds (NULL_AABB)", Shapes.empty().bounds() == null);
            check("shapes: contains", stair.contains(0.5, 0.75, 0.25) && !stair.contains(0.5, 0.75, 0.75) && stair.contains(0.5, 0.25, 0.75));
            check("shapes: a full block has 12 edges", edges(full) == 12, edges(full));
            check("shapes: a stair's outline has 18 edges, none between its boxes", edges(stair) == 18, edges(stair));
            Shape twoCubes = Shapes.or(Shapes.box(0, 0, 0, 0.5, 0.5, 0.5), Shapes.box(0.5, 0.5, 0.5, 1, 1, 1));
            check("shapes: two cubes touching at a corner: 24 edges, the three pairs in line through the corner joined (21)",
                    edges(twoCubes) == 21, edges(twoCubes));
            check("shapes: faces", stair.isFaceFull(EnumFacing.DOWN) && stair.isFaceFull(EnumFacing.NORTH)
                    && !stair.isFaceFull(EnumFacing.UP) && !stair.isFaceFull(EnumFacing.SOUTH)
                    && stair.faceShape(EnumFacing.DOWN) == BlockFaceShape.SOLID);
            check("shapes: move", Shapes.box(0, 0, 0, 1, 1, 1).move(0, 1, 0).equals(Shapes.box(0, 1, 0, 1, 2, 1)));
            check("shapes: subtraction leaves a hole the boxes go round",
                    Shapes.join(full, Shapes.box(0.25, 0, 0.25, 0.75, 1, 0.75), BooleanOp.ONLY_FIRST).toBoxes().size() == 4);
        });
        then(1, "shapes: rotation", world -> {
            Shape north = TestShaped.NORTH;
            check("shapes: four quarter turns come back", north.rotate(Rotation.CLOCKWISE_90).rotate(Rotation.CLOCKWISE_90)
                    .rotate(Rotation.CLOCKWISE_90).rotate(Rotation.CLOCKWISE_90).equals(north));
            check("shapes: clockwise turns north to east (the top half at x 0.5-1)", north.facing(EnumFacing.EAST)
                    .equals(Shapes.or(Shapes.box(0, 0, 0, 1, 0.5, 1), Shapes.box(0.5, 0.5, 0, 1, 1, 1))));
            check("shapes: south and west", north.facing(EnumFacing.SOUTH).equals(Shapes.or(Shapes.box(0, 0, 0, 1, 0.5, 1),
                    Shapes.box(0, 0.5, 0.5, 1, 1, 1))) && north.facing(EnumFacing.WEST).equals(Shapes.or(Shapes.box(0, 0, 0, 1, 0.5, 1),
                    Shapes.box(0, 0.5, 0, 0.5, 1, 1))));
            Shape plate = Shapes.box(0, 0, 0, 1, 1, 0.25);
            check("shapes: up and down (the north side goes to the top, to the bottom)",
                    plate.facing(EnumFacing.UP).equals(Shapes.box(0, 0.75, 0, 1, 1, 1)) && plate.facing(EnumFacing.DOWN).equals(Shapes.box(0, 0, 0, 1, 0.25, 1)));
            check("shapes: mirror", north.mirror(net.minecraft.util.Mirror.LEFT_RIGHT).equals(north.facing(EnumFacing.SOUTH)));
            // Today's LecternBlock.SHAPE_WEST/EAST/SOUTH, as written in its source (turned from north here).
            Shape common = SuppliedFurniture.Lectern.COMMON;
            Map<EnumFacing, Shape> lectern = SuppliedFurniture.Lectern.OUTLINE;
            check("shapes: the lectern turned matches today's SHAPE_WEST", lectern.get(EnumFacing.WEST).equals(Shapes.or(common,
                    Shapes.pixels(1, 10, 0, 5.333333, 14, 16), Shapes.pixels(5.333333, 12, 0, 9.666667, 16, 16),
                    Shapes.pixels(9.666667, 14, 0, 14, 18, 16))), lectern.get(EnumFacing.WEST));
            check("shapes: the lectern turned matches today's SHAPE_EAST", lectern.get(EnumFacing.EAST).equals(Shapes.or(common,
                    Shapes.pixels(10.666667, 10, 0, 15, 14, 16), Shapes.pixels(6.333333, 12, 0, 10.666667, 16, 16),
                    Shapes.pixels(2, 14, 0, 6.333333, 18, 16))), lectern.get(EnumFacing.EAST));
            check("shapes: the lectern turned matches today's SHAPE_SOUTH", lectern.get(EnumFacing.SOUTH).equals(Shapes.or(common,
                    Shapes.pixels(0, 10, 10.666667, 16, 14, 15), Shapes.pixels(0, 12, 6.333333, 16, 16, 10.666667),
                    Shapes.pixels(0, 14, 2, 16, 18, 6.333333))), lectern.get(EnumFacing.SOUTH));
            Shape bell = SuppliedFurniture.Bell.BELL;
            Map<EnumFacing, Shape> toWall = SuppliedFurniture.Bell.TO_WALL;
            check("shapes: the bell's wall bars match today's TO_EAST/TO_SOUTH/TO_WEST",
                    toWall.get(EnumFacing.EAST).equals(Shapes.or(bell, Shapes.pixels(3, 13, 7, 16, 15, 9)))
                            && toWall.get(EnumFacing.SOUTH).equals(Shapes.or(bell, Shapes.pixels(7, 13, 3, 9, 15, 16)))
                            && toWall.get(EnumFacing.WEST).equals(Shapes.or(bell, Shapes.pixels(0, 13, 7, 13, 15, 9))), toWall);
            StateShapes cache = StateShapes.of(shaped, s -> TestShaped.BY_FACING.get(s.getValue(TestShaped.FACING)));
            IBlockState east = shaped.getDefaultState().withProperty(TestShaped.FACING, EnumFacing.EAST);
            check("shapes: the state cache holds every state and hands back the same shape", cache.size() == 4
                    && cache.get(east) == TestShaped.BY_FACING.get(EnumFacing.EAST), cache.size());
        });
        then(1, "shapes: collision and ray traces", world -> {
            BlockPos at = area(world);
            world.getChunk(at);
            world.setBlockState(at, shaped.getDefaultState(), 3);
            double x = at.getX();
            double y = at.getY();
            double z = at.getZ();
            List<AxisAlignedBB> boxes = world.getCollisionBoxes(null, new AxisAlignedBB(at).grow(0.1));
            check("shapes: the world's collision list has both boxes", boxes.size() == 2, boxes);
            check("shapes: getCollisionBoundingBox is the bounds", Block.FULL_BLOCK_AABB.equals(
                    shaped.getDefaultState().getCollisionBoundingBox(world, at)));
            EntityChicken low = new EntityChicken(world);
            low.setPosition(x + 0.5, y + 1.5, z + 0.75);
            low.move(MoverType.SELF, 0, -2, 0);
            check("shapes: a chicken lands on the low half", Math.abs(low.posY - (y + 0.5)) < 1.0E-6 && low.onGround, low.posY - y);
            EntityChicken high = new EntityChicken(world);
            high.setPosition(x + 0.5, y + 1.5, z + 0.25);
            high.move(MoverType.SELF, 0, -2, 0);
            check("shapes: a chicken lands on the high half", Math.abs(high.posY - (y + 1.0)) < 1.0E-6, high.posY - y);
            EntityChicken walker = new EntityChicken(world);
            walker.setPosition(x + 0.5, y + 0.5, z + 1.5);
            walker.move(MoverType.SELF, 0, 0, -1.5);
            check("shapes: a chicken walking north on the low half stops at the high half's face",
                    Math.abs(walker.posZ - (z + 0.5 + walker.width / 2)) < 1.0E-6, walker.posZ - z);
            RayTraceResult down = world.rayTraceBlocks(new Vec3d(x + 0.5, y + 2, z + 0.75), new Vec3d(x + 0.5, y - 1, z + 0.75));
            check("shapes: a ray down onto the low half hits at half height", down != null && at.equals(down.getBlockPos())
                    && Math.abs(down.hitVec.y - (y + 0.5)) < 1.0E-6 && down.sideHit == EnumFacing.UP, down);
            RayTraceResult downHigh = world.rayTraceBlocks(new Vec3d(x + 0.5, y + 2, z + 0.25), new Vec3d(x + 0.5, y - 1, z + 0.25));
            check("shapes: a ray down onto the high half hits the top", downHigh != null && Math.abs(downHigh.hitVec.y - (y + 1)) < 1.0E-6, downHigh);
            check("shapes: subHit names the box hit", down != null && downHigh != null && down.subHit != downHigh.subHit
                    && down.subHit >= 0 && downHigh.subHit >= 0, down == null || downHigh == null ? "" : down.subHit + "/" + downHigh.subHit);
            RayTraceResult side = world.rayTraceBlocks(new Vec3d(x + 0.5, y + 0.75, z + 3), new Vec3d(x + 0.5, y + 0.75, z - 2));
            check("shapes: a ray from the south above the step hits the high half's face, not the block's edge",
                    side != null && Math.abs(side.hitVec.z - (z + 0.5)) < 1.0E-6 && side.sideHit == EnumFacing.SOUTH, side);
            RayTraceResult miss = world.rayTraceBlocks(new Vec3d(x - 1, y + 0.75, z + 0.75), new Vec3d(x + 2, y + 0.75, z + 0.75));
            check("shapes: a ray through the empty quarter misses", miss == null || !at.equals(miss.getBlockPos()), miss);
            world.setBlockState(at, shaped.getDefaultState().withProperty(TestShaped.FACING, EnumFacing.EAST), 3);
            RayTraceResult east = world.rayTraceBlocks(new Vec3d(x + 0.75, y + 2, z + 0.5), new Vec3d(x + 0.75, y - 1, z + 0.5));
            RayTraceResult west = world.rayTraceBlocks(new Vec3d(x + 0.25, y + 2, z + 0.5), new Vec3d(x + 0.25, y - 1, z + 0.5));
            check("shapes: facing east, the high half is east", east != null && west != null && Math.abs(east.hitVec.y - (y + 1)) < 1.0E-6
                    && Math.abs(west.hitVec.y - (y + 0.5)) < 1.0E-6, east + " / " + west);
            check("shapes: the block's faces follow its shape", shaped.getDefaultState().getBlockFaceShape(world, at, EnumFacing.DOWN)
                    == BlockFaceShape.SOLID && world.getBlockState(at).getBlockFaceShape(world, at, EnumFacing.UP) == BlockFaceShape.UNDEFINED);
            world.setBlockToAir(at);
        });
        then(1, "shapes: arrows (P99)", world -> {
            check("shapes: P99 applied", "applied".equals(Asm.state("P99")), Asm.state("P99"));
            BlockPos at = area(world).east(4);
            world.getChunk(at);
            world.setBlockState(at, shaped.getDefaultState(), 3);
            double x = at.getX();
            double y = at.getY();
            double z = at.getZ();
            // Through the empty upper-south quarter: 1.12.2 alone would stop it there (its one box is the whole block).
            EntityArrow through = arrow(world, x - 1.25, y + 0.75, z + 0.75);
            boolean vanillaWouldStick = false;
            for (int i = 0; i < 8; i++) {
                through.onUpdate();
                BlockPos in = new BlockPos(through.posX, through.posY, through.posZ);
                if (in.equals(at)) {
                    vanillaWouldStick |= world.getBlockState(at).getCollisionBoundingBox(world, at).offset(at)
                            .contains(new Vec3d(through.posX, through.posY, through.posZ));
                }
            }
            check("shapes: an arrow flies through the gap (1.12.2's one box would have stopped it)", !inGround(through)
                    && through.posX > x + 1 && vanillaWouldStick, through.posX - x);
            EntityArrow into = arrow(world, x - 1.25, y + 0.75, z + 0.25);
            for (int i = 0; i < 8; i++) {
                into.onUpdate();
            }
            check("shapes: an arrow at the high half sticks in its west face", inGround(into) && Math.abs(into.posX - x) < 0.1, into.posX - x);
            EntityArrow inHigh = arrow(world, x + 0.5, y + 0.75, z + 0.25);
            EntityArrow inGap = arrow(world, x + 0.5, y + 0.75, z + 0.75);
            AxisAlignedBB holding = ShapeHooks.arrowStuckBox(world.getBlockState(at), world, at, inHigh);
            check("shapes: the stuck box is the one box holding the arrow, none in the gap",
                    holding != null && holding.equals(new AxisAlignedBB(0, 0.5, 0, 1, 1, 0.5))
                            && ShapeHooks.arrowStuckBox(world.getBlockState(at), world, at, inGap) == null, holding);
            check("shapes: any other block keeps 1.12.2's box", Block.FULL_BLOCK_AABB.equals(
                    ShapeHooks.arrowStuckBox(Blocks.STONE.getDefaultState(), world, at, inGap)));
            world.setBlockToAir(at);
        });
        then(1, "shapes: pistons", world -> {
            BlockPos at = area(world).east(8);
            world.getChunk(at);
            IBlockState state = shaped.getDefaultState();
            TileEntityPiston tile = new TileEntityPiston(state, EnumFacing.EAST, true, false);
            tile.setWorld(world);
            tile.setPos(at);
            List<AxisAlignedBB> list = new ArrayList<AxisAlignedBB>();
            tile.addCollissionAABBs(world, at, new AxisAlignedBB(at).grow(0.5), list, null);
            check("shapes: a moving block collides with each of its boxes", list.size() == 2, list);
            world.setBlockState(at, state, 3);
            world.setBlockState(at.west(), Blocks.PISTON.getDefaultState().withProperty(net.minecraft.block.BlockPistonBase.FACING, EnumFacing.EAST), 3);
            world.setBlockState(at.west().down(), Blocks.REDSTONE_BLOCK.getDefaultState(), 3);
        });
        then(10, "shapes: pushed", world -> {
            BlockPos at = area(world).east(8);
            IBlockState moved = world.getBlockState(at.east());
            check("shapes: a piston pushes a shaped block, its state kept", moved.getBlock() == shaped
                    && moved.getValue(TestShaped.FACING) == EnumFacing.NORTH, moved);
            check("shapes: the pushed block keeps both collision boxes",
                    world.getCollisionBoxes(null, new AxisAlignedBB(at.east()).shrink(0.01)).size() == 2,
                    world.getCollisionBoxes(null, new AxisAlignedBB(at.east()).shrink(0.01)));
            for (BlockPos p : new BlockPos[] {at.west().down(), at.west(), at, at.east()}) {
                world.setBlockToAir(p);
            }
        });
        then(1, "shapes: Core's lectern and bell", world -> {
            Block lectern = find(SuppliedFurniture.Lectern.class);
            Block bell = find(SuppliedFurniture.Bell.class);
            if (!check("shapes: Core supplies a lectern and a bell here", lectern != null && bell != null, lectern + " " + bell)) {
                return;
            }
            BlockPos at = area(world).east(12);
            world.getChunk(at);
            world.setBlockState(at, lectern.getDefaultState().withProperty(BlockHorizontal.FACING, EnumFacing.WEST), 3);
            double x = at.getX();
            double y = at.getY();
            double z = at.getZ();
            check("shapes: the lectern collides with its base and post only", world.getCollisionBoxes(null, new AxisAlignedBB(at).grow(0.1)).size() == 2);
            // From the east at 15 px: the sloped top's high edge (west facing: x 9.67-14 px, y 14-18 px), not the post behind it.
            RayTraceResult top = world.rayTraceBlocks(new Vec3d(x + 2, y + 15 / 16.0, z + 0.5), new Vec3d(x - 1, y + 15 / 16.0, z + 0.5));
            check("shapes: the lectern's sloped top is picked where it is (west facing: its high side east, at 14 px)",
                    top != null && at.equals(top.getBlockPos()) && Math.abs(top.hitVec.x - (x + 14 / 16.0)) < 1.0E-6
                            && top.sideHit == EnumFacing.EAST, top);
            RayTraceResult beside = world.rayTraceBlocks(new Vec3d(x + 0.1, y + 0.6, z - 1), new Vec3d(x + 0.1, y + 0.6, z + 2));
            check("shapes: beside the lectern's post, at its base's height above, a ray passes", beside == null || !at.equals(beside.getBlockPos()), beside);
            world.setBlockState(at, bell.getDefaultState().withProperty(BlockHorizontal.FACING, EnumFacing.NORTH)
                    .withProperty(SuppliedFurniture.Bell.ATTACHMENT, SuppliedFurniture.Attachment.CEILING), 3);
            List<AxisAlignedBB> bellBoxes = world.getCollisionBoxes(null, new AxisAlignedBB(at).grow(0.1));
            check("shapes: a ceiling bell collides with its body and its chain (3 boxes)", bellBoxes.size() == 3, bellBoxes);
            world.setBlockToAir(at);
        });
    }

    private static EntityArrow arrow(WorldServer world, double x, double y, double z) {
        EntityArrow a = new EntityTippedArrow(world, x, y, z);
        a.setNoGravity(true);
        a.motionX = 0.5;
        a.motionY = 0;
        a.motionZ = 0;
        a.rotationYaw = -90.0F;
        return a;
    }

    private static boolean inGround(Entity arrow) {
        Boolean b = ReflectionHelper.getPrivateValue(EntityArrow.class, (EntityArrow) arrow, "inGround", "field_70254_i");
        return b != null && b;
    }
}
