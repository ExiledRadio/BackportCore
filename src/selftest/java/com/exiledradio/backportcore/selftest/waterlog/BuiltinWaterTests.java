package com.exiledradio.backportcore.selftest.waterlog;

import com.exiledradio.backportcore.asm.Asm;
import com.exiledradio.backportcore.selftest.SelfTestRunner;
import com.exiledradio.backportcore.selftest.TestBlocks;
import com.exiledradio.backportcore.waterlog.SolidFaces;
import com.exiledradio.backportcore.waterlog.Waterlogging;
import com.exiledradio.backportcore.waterlog.builtin.ChunkWater;
import com.exiledradio.backportcore.waterlog.builtin.WaterTicks;
import com.exiledradio.backportcore.waterlog.builtin.WaterStore;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDirectional;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.Event;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Backport Core's built-in waterlogging (waterlog/builtin), run without Fluidlogged API:
 * {@code gradlew runServer -x getAssets -Pselftest -PselftestOnly=builtinwater -PnoFluidlogged}.
 */
public final class BuiltinWaterTests {

    private static BlockPos base;

    private BuiltinWaterTests() {
    }

    private static BlockPos at(int slot) {
        return base.add(0, 0, slot * 16);
    }

    private static void floor(WorldServer world, BlockPos center) {
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                world.setBlockState(center.add(dx, -1, dz), Blocks.GLASS.getDefaultState(), 2);
            }
        }
    }

    private static boolean water(WorldServer world, BlockPos pos) {
        return world.getBlockState(pos).getMaterial() == Material.WATER;
    }

    /** The next run: what step 10 left is still there (saved and loaded under Fluidlogged API's key). */
    public static void scheduleReload() {
        then(1, "builtin water reload", world -> {
            BlockPos spawn = world.getSpawnPoint();
            base = new BlockPos(spawn.getX() + 64, 200, spawn.getZ());
            check("builtin 10: a waterlogged block keeps its water across a restart",
                    world.getBlockState(at(7)).getBlock() == TestBlocks.optional && Waterlogging.hasWaterSource(world, at(7)));
            check("builtin 10: a dry fence stays dry", world.getBlockState(at(7).east()).getBlock() == Blocks.OAK_FENCE
                    && !Waterlogging.hasWater(world, at(7).east()), world.getBlockState(at(7).east()));
            BlockPos lavaAt = at(12);
            if (Waterlogging.isFluidloggedApi()) {
                check("builtin 15: Fluidlogged API reads the lava Core kept", FlCheck.lava(world, lavaAt));
            } else {
                ChunkWater store = WaterStore.of(world, lavaAt);
                check("builtin 15: Core still keeps the lava entry", store != null && store.keptCount() >= 1
                        && !Waterlogging.hasWater(world, lavaAt), store == null ? null : store.serialize());
            }
            if (com.exiledradio.backportcore.terrain.WorldHeights.isCavesAndCliffsExtended(world)) {
                BlockPos low = new BlockPos(at(13).getX(), -60, at(13).getZ());
                BlockPos high = new BlockPos(at(13).getX(), 300, at(13).getZ());
                check("builtin 16: y -60 and 300 keep their water across a restart (" + (Waterlogging.isFluidloggedApi()
                        ? "Fluidlogged API + P20" : "built in") + ")", Waterlogging.hasWaterSource(world, low)
                        && Waterlogging.hasWaterSource(world, high));
            }
        });
    }

    /** Only loaded with Fluidlogged API installed. */
    static final class FlCheck {
        static boolean lava(WorldServer world, BlockPos pos) {
            git.jbredwards.fluidlogged_api.api.util.FluidState fluid =
                    git.jbredwards.fluidlogged_api.api.util.FluidloggedUtils.getFluidState(world, pos, world.getBlockState(pos));
            return !fluid.isEmpty() && fluid.getFluid() == net.minecraftforge.fluids.FluidRegistry.LAVA;
        }
    }

    private static boolean waiting(ChunkWater store, BlockPos pos) {
        for (net.minecraft.nbt.NBTBase t : ((NBTTagCompound) store.serialize()).getTagList(ChunkWater.TICKS, 4)) {
            if (((net.minecraft.nbt.NBTTagLong) t).getLong() == pos.toLong()) {
                return true;
            }
        }
        return false;
    }

    /** Another mod's small block that says nothing of its faces: 1.12.2 then calls all of them solid. */
    private static final class Crystal extends Block {

        Crystal() {
            super(Material.ROCK);
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
            return new AxisAlignedBB(0.125, 0, 0.125, 0.875, 0.5, 0.875);
        }

        @Override
        public boolean isOpaqueCube(IBlockState state) {
            return false;
        }
    }

    /** Which faces close a block to its water: its box has a say, not only what 1.12.2 answers for every block. */
    private static void faces(WorldServer world) {
        IBlockState crystal = new Crystal().getDefaultState();
        boolean open = true;
        for (EnumFacing side : EnumFacing.VALUES) {
            open &= !SolidFaces.closed(crystal, world, BlockPos.ORIGIN, side);
        }
        check("builtin: a small block of another mod closes no side to water", open);
        IBlockState slab = Blocks.STONE_SLAB.getDefaultState();
        check("builtin: a lower slab closes its bottom only", SolidFaces.closed(slab, world, BlockPos.ORIGIN, EnumFacing.DOWN)
                && !SolidFaces.closed(slab, world, BlockPos.ORIGIN, EnumFacing.UP) && !SolidFaces.closed(slab, world, BlockPos.ORIGIN, EnumFacing.NORTH));
        check("builtin: stone closes every side", SolidFaces.closed(Blocks.STONE.getDefaultState(), world, BlockPos.ORIGIN, EnumFacing.UP));
    }

    public static void schedule() {
        then(1, "builtin water setup", world -> {
            faces(world);
            BlockPos spawn = world.getSpawnPoint();
            base = new BlockPos(spawn.getX() + 64, 200, spawn.getZ());
            check("builtin: no Fluidlogged API", !Loader.isModLoaded(Waterlogging.FLUIDLOGGED_API));
            check("builtin: the built-in backend is used", Waterlogging.isBuiltIn() && !Waterlogging.isFluidloggedApi());
            check("builtin: Waterlogging.isAvailable()", Waterlogging.isAvailable());
            for (String patch : new String[] {"P106", "P107", "P107c", "P108", "P113", "P114"}) {
                check("builtin: " + patch + " applied", "applied".equals(Asm.state(patch)), Asm.state(patch));
            }
            for (int slot = 0; slot < 16; slot++) {
                floor(world, at(slot));
            }
            // A server without players stops its tile entities after 300 ticks, and with them a moving piston.
            world.resetUpdateEntityTick();

            // 1. a Waterloggable block placed with water
            BlockPos a = at(0);
            TestBlocks.CHANGES.clear();
            check("builtin 1: placeWithWater", Waterlogging.placeWithWater(world, a, TestBlocks.optional.getDefaultState(), 3));
            check("builtin 1: the block is there", world.getBlockState(a).getBlock() == TestBlocks.optional);
            check("builtin 1: hasWater / hasWaterSource", Waterlogging.hasWater(world, a) && Waterlogging.hasWaterSource(world, a));
            check("builtin 1: onWaterChanged(true)", TestBlocks.CHANGES.contains("optional@" + a.getX() + "," + a.getY() + "," + a.getZ() + "=true"),
                    TestBlocks.CHANGES);
            AxisAlignedBB box = new AxisAlignedBB(a).shrink(0.1D);
            check("builtin 1 (P108): isMaterialInBB(water)", world.isMaterialInBB(box, Material.WATER));
            check("builtin 1 (P108): containsAnyLiquid", world.containsAnyLiquid(box));
            check("builtin 1: fluidOrReal is water", Waterlogging.fluidOrReal(world, a).getBlock() == Blocks.WATER);
            check("builtin 1: a non-holder cannot hold water", !Waterlogging.canHoldWater(TestBlocks.dry.getDefaultState(), world, a));

            // 2. vanilla holders
            BlockPos b = at(1);
            world.setBlockState(b, Blocks.WATER.getDefaultState(), 3);
            world.setBlockState(b, Blocks.OAK_STAIRS.getDefaultState(), 3);
            check("builtin 2: stairs placed into a water source keep it", Waterlogging.hasWater(world, b));
            IBlockState slab = Blocks.STONE_SLAB.getDefaultState().withProperty(BlockSlab.HALF, BlockSlab.EnumBlockHalf.BOTTOM);
            check("builtin 2: a slab can hold water", Waterlogging.canHoldWater(slab, world, b));
            check("builtin 2: a double slab cannot", !Waterlogging.canHoldWater(Blocks.DOUBLE_STONE_SLAB.getDefaultState(), world, b));
            check("builtin 2: a door cannot (setting VANILLA)", !Waterlogging.canHoldWater(Blocks.OAK_DOOR.getDefaultState(), world, b));

            // 2b. tag rules: backportcore:waterloggable adds a block, never_waterloggable removes one
            check("builtin 2b: a block in backportcore:waterloggable holds water (torch)",
                    Waterlogging.canHoldWater(Blocks.TORCH.getDefaultState(), world, b));
            check("builtin 2b: a block in backportcore:never_waterloggable does not (spruce stairs)",
                    !Waterlogging.canHoldWater(Blocks.SPRUCE_STAIRS.getDefaultState(), world, b));

            // 3. dry placement
            BlockPos c = at(2);
            Waterlogging.placeDry(world, c, TestBlocks.optional.getDefaultState(), 3);
            check("builtin 3: placeDry has no water", !Waterlogging.hasWater(world, c));

            // 4. buckets
            BlockPos d = at(3);
            Waterlogging.placeWithWater(world, d, TestBlocks.optional.getDefaultState(), 3);
            FakePlayer player = FakePlayerFactory.getMinecraft(world);
            FillBucketEvent empty = new FillBucketEvent(player, new ItemStack(Items.BUCKET), world,
                    new RayTraceResult(new Vec3d(d).add(0.5, 0.5, 0.5), EnumFacing.UP, d));
            MinecraftForge.EVENT_BUS.post(empty);
            check("builtin 4: an empty bucket takes the water", empty.getResult() == Event.Result.ALLOW
                    && empty.getFilledBucket().getItem() == Items.WATER_BUCKET && !Waterlogging.hasWater(world, d)
                    && world.getBlockState(d).getBlock() == TestBlocks.optional, empty.getResult());
            FillBucketEvent full = new FillBucketEvent(player, new ItemStack(Items.WATER_BUCKET), world,
                    new RayTraceResult(new Vec3d(d).add(0.5, 0.5, 0.5), EnumFacing.UP, d));
            MinecraftForge.EVENT_BUS.post(full);
            check("builtin 4: a water bucket gives it back", full.getResult() == Event.Result.ALLOW && Waterlogging.hasWater(world, d)
                    && full.getFilledBucket().getItem() == Items.BUCKET, full.getResult());

            // 5. sponge
            BlockPos e = at(4);
            Waterlogging.placeWithWater(world, e, TestBlocks.optional.getDefaultState(), 3);
            Waterlogging.placeWithWater(world, e.east(), TestBlocks.required.getDefaultState(), 3);
            world.setBlockState(e.up(), Blocks.SPONGE.getDefaultState(), 3);
            check("builtin 5 (P113): a sponge drains a waterlogged block and keeps it", !Waterlogging.hasWater(world, e)
                    && world.getBlockState(e).getBlock() == TestBlocks.optional);
            check("builtin 5 (P113): a block needing water breaks", world.getBlockState(e.east()).getBlock() != TestBlocks.required,
                    world.getBlockState(e.east()));
            check("builtin 5 (P113): the sponge is wet", world.getBlockState(e.up()).getValue(net.minecraft.block.BlockSponge.WET));

            // 6. piston (checked below)
            BlockPos g = at(5);
            world.setBlockState(g, Blocks.PISTON.getDefaultState().withProperty(BlockDirectional.FACING, EnumFacing.EAST), 3);
            Waterlogging.placeWithWater(world, g.east(), TestBlocks.optional.getDefaultState(), 3);
            world.setBlockState(g.west(), Blocks.REDSTONE_BLOCK.getDefaultState(), 3);

            // 7. lily pad and glass bottle over a waterlogged slab
            BlockPos h = at(6);
            Waterlogging.placeWithWater(world, h, slab, 3);
            check("builtin 7 (P106): a lily pad stays on a waterlogged slab",
                    ((net.minecraft.block.BlockBush) Blocks.WATERLILY).canBlockStay(world, h.up(), Blocks.WATERLILY.getDefaultState()));
            FakePlayer drinker = FakePlayerFactory.get(world, new com.mojang.authlib.GameProfile(
                    java.util.UUID.fromString("41C82C87-7AfB-4024-BA57-13D2C99CAE77"), "[bcst_bottle]"));
            drinker.setPositionAndRotation(h.getX() + 0.5D, h.getY() + 0.6D, h.getZ() + 0.5D, 0.0F, 90.0F);
            drinker.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE));
            ActionResult<ItemStack> bottle = Items.GLASS_BOTTLE.onItemRightClick(world, drinker, EnumHand.MAIN_HAND);
            boolean potion = bottle.getResult().getItem() == Items.POTIONITEM
                    || drinker.inventory.hasItemStack(new ItemStack(Items.POTIONITEM));
            check("builtin 7 (P106): a glass bottle fills from a waterlogged slab", potion, bottle.getType() + " " + bottle.getResult());

            // 8. saving: the chunk capability under Fluidlogged API's key, and Fluidlogged API's own formats
            Chunk chunk = world.getChunk(a);
            NBTTagCompound caps = chunk.getCapabilities() == null ? new NBTTagCompound() : chunk.getCapabilities().serializeNBT();
            NBTBase saved = caps.getTag(WaterStore.KEY.toString());
            ChunkWater loaded = new ChunkWater(chunk.x, chunk.z);
            loaded.deserialize(saved);
            check("builtin 8: saved under fluidlogged_api:fluid_states and read back", saved != null && loaded.has(a), caps.getKeySet());
            NBTTagCompound fl = new NBTTagCompound();
            NBTTagList list = new NBTTagList();
            NBTTagCompound entry = new NBTTagCompound();
            entry.setShort("pos", (short) ((a.getY() << 8) | ((a.getZ() & 15) << 4) | (a.getX() & 15)));
            entry.setString("id", "minecraft:water");
            list.appendTag(entry);
            NBTTagCompound lava = new NBTTagCompound();
            lava.setLong("pos", a.up().toLong());
            lava.setString("id", "minecraft:lava");
            list.appendTag(lava);
            fl.setTag("data", list);
            fl.setInteger("version", 2);
            ChunkWater flData = new ChunkWater(chunk.x, chunk.z);
            flData.deserialize(fl);
            check("builtin 8: Fluidlogged API's char positions read", flData.has(a) && flData.size() == 1, flData.positions());
            check("builtin 8: another fluid is kept for Fluidlogged API", flData.keptCount() == 1
                    && ((NBTTagCompound) flData.serialize()).getTagList("data", 10).tagCount() == 2);

            // 10. kept across a restart: the "builtinwaterreload" group checks it in the next run
            Waterlogging.placeWithWater(world, at(7), TestBlocks.optional.getDefaultState(), 3);
            Waterlogging.placeDry(world, at(7).east(), Blocks.OAK_FENCE.getDefaultState(), 3);
            world.setBlockState(at(7).east().up(), Blocks.GLASS.getDefaultState(), 3);

            // 11. dispensers
            BlockPos disp = at(8);
            world.setBlockState(disp, Blocks.DISPENSER.getDefaultState().withProperty(net.minecraft.block.BlockDispenser.FACING, EnumFacing.EAST), 3);
            Waterlogging.placeWithWater(world, disp.east(), TestBlocks.optional.getDefaultState(), 3);
            net.minecraft.dispenser.IBlockSource source = new net.minecraft.block.BlockSourceImpl(world, disp);
            ItemStack out = net.minecraft.block.BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.getObject(Items.BUCKET)
                    .dispense(source, new ItemStack(Items.BUCKET));
            check("builtin 11: a dispensed empty bucket takes kept water", out.getItem() == Items.WATER_BUCKET
                    && !Waterlogging.hasWater(world, disp.east()) && world.getBlockState(disp.east()).getBlock() == TestBlocks.optional, out);
            out = net.minecraft.block.BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.getObject(Items.WATER_BUCKET)
                    .dispense(source, new ItemStack(Items.WATER_BUCKET));
            check("builtin 11: a dispensed water bucket waterlogs the block", out.getItem() == Items.BUCKET
                    && Waterlogging.hasWater(world, disp.east()), out);
            world.setBlockState(disp.east(), Blocks.AIR.getDefaultState(), 3 | Waterlogging.REMOVE_WATER);
            out = net.minecraft.block.BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.getObject(Items.WATER_BUCKET)
                    .dispense(source, new ItemStack(Items.WATER_BUCKET));
            check("builtin 11: into air, vanilla's behavior (a water block)", world.getBlockState(disp.east()).getMaterial() == Material.WATER, out);

            // 12. mob pathfinding (P115)
            try {
                java.lang.reflect.Method raw = net.minecraftforge.fml.relauncher.ReflectionHelper.findMethod(
                        net.minecraft.pathfinding.WalkNodeProcessor.class, "getPathNodeTypeRaw", "func_189553_b",
                        net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class);
                net.minecraft.world.ChunkCache cache = new net.minecraft.world.ChunkCache(world, a.add(-8, -8, -8), a.add(8, 8, 8), 0);
                Object wet = raw.invoke(new net.minecraft.pathfinding.WalkNodeProcessor(), cache, a.getX(), a.getY(), a.getZ());
                Object dryNode = raw.invoke(new net.minecraft.pathfinding.WalkNodeProcessor(), cache, c.getX(), c.getY(), c.getZ());
                check("builtin 12 (P115): a passable block keeping water is WATER to pathfinding", wet == net.minecraft.pathfinding.PathNodeType.WATER, wet);
                check("builtin 12 (P115): the same block dry is OPEN", dryNode == net.minecraft.pathfinding.PathNodeType.OPEN, dryNode);
            } catch (ReflectiveOperationException ex) {
                check("builtin 12 (P115): pathfinding", false, ex);
            }

            // 13. a cancelled placement (Forge's block snapshots) gives the water back
            BlockPos snap = at(9);
            Waterlogging.placeWithWater(world, snap, slab, 3);
            world.captureBlockSnapshots = true;
            world.setBlockState(snap, Blocks.DOUBLE_STONE_SLAB.getDefaultState(), 3);
            world.captureBlockSnapshots = false;
            boolean dryWhilePlaced = !Waterlogging.hasWater(world, snap);
            java.util.List<net.minecraftforge.common.util.BlockSnapshot> snaps =
                    new java.util.ArrayList<net.minecraftforge.common.util.BlockSnapshot>(world.capturedBlockSnapshots);
            world.capturedBlockSnapshots.clear();
            java.util.Collections.reverse(snaps);
            for (net.minecraftforge.common.util.BlockSnapshot sn : snaps) {
                world.restoringBlockSnapshots = true;
                sn.restore(true, false);
                world.restoringBlockSnapshots = false;
            }
            check("builtin 13: a double slab holds no water", dryWhilePlaced);
            check("builtin 13: the undone placement leaves the waterlogged slab", world.getBlockState(snap).getBlock() == Blocks.STONE_SLAB
                    && Waterlogging.hasWater(world, snap), world.getBlockState(snap));

            // 14. a structure template placed into water: its blocks that can hold water keep it
            BlockPos from = at(10);
            BlockPos into = at(11);
            world.setBlockState(from, Blocks.OAK_FENCE.getDefaultState(), 2);
            net.minecraft.world.gen.structure.template.Template template = new net.minecraft.world.gen.structure.template.Template();
            template.takeBlocksFromWorld(world, from, new BlockPos(1, 1, 1), false, null);
            world.setBlockState(into, Blocks.WATER.getDefaultState(), 2);
            template.addBlocksToWorld(world, into, new net.minecraft.world.gen.structure.template.PlacementSettings());
            check("builtin 14: a template's fence placed into water keeps it", world.getBlockState(into).getBlock() == Blocks.OAK_FENCE
                    && Waterlogging.hasWater(world, into), world.getBlockState(into));

            // 14b. a modern structure file's waterlogged=true: water kept in the block, false stays dry
            NBTTagCompound file = new NBTTagCompound();
            NBTTagList size = new NBTTagList();
            size.appendTag(new net.minecraft.nbt.NBTTagInt(2));
            size.appendTag(new net.minecraft.nbt.NBTTagInt(1));
            size.appendTag(new net.minecraft.nbt.NBTTagInt(1));
            file.setTag("size", size);
            NBTTagList palette = new NBTTagList();
            for (String wetFlag : new String[] {"true", "false"}) {
                NBTTagCompound entryState = new NBTTagCompound();
                entryState.setString("Name", "minecraft:oak_slab");
                NBTTagCompound props = new NBTTagCompound();
                props.setString("type", "bottom");
                props.setString("waterlogged", wetFlag);
                entryState.setTag("Properties", props);
                palette.appendTag(entryState);
            }
            file.setTag("palette", palette);
            NBTTagList blocks = new NBTTagList();
            for (int i = 0; i < 2; i++) {
                NBTTagCompound blk = new NBTTagCompound();
                NBTTagList bp = new NBTTagList();
                bp.appendTag(new net.minecraft.nbt.NBTTagInt(i));
                bp.appendTag(new net.minecraft.nbt.NBTTagInt(0));
                bp.appendTag(new net.minecraft.nbt.NBTTagInt(0));
                blk.setTag("pos", bp);
                blk.setInteger("state", i);
                blocks.appendTag(blk);
            }
            file.setTag("blocks", blocks);
            file.setTag("entities", new NBTTagList());
            file.setInteger("DataVersion", 3465);
            BlockPos modern = at(14);
            com.exiledradio.backportcore.structure.ModernTemplate.read(new net.minecraft.util.ResourceLocation("bcst", "wet_slabs"), file)
                    .place(world, modern, com.exiledradio.backportcore.structure.TemplatePlacement.of(
                            net.minecraft.util.Rotation.NONE, net.minecraft.util.Mirror.NONE));
            check("builtin 14b: a modern file's waterlogged=true slab keeps water", world.getBlockState(modern).getBlock() == Blocks.WOODEN_SLAB
                    && Waterlogging.hasWaterSource(world, modern), world.getBlockState(modern));
            check("builtin 14b: its waterlogged=false slab is dry", world.getBlockState(modern.east()).getBlock() == Blocks.WOODEN_SLAB
                    && !Waterlogging.hasWater(world, modern.east()), world.getBlockState(modern.east()));

            // 14c. cancellable fill and drain events
            BlockPos ev = at(15);
            final BlockPos evAt = ev.east();
            final java.util.List<String> seen = new java.util.ArrayList<String>();
            final boolean[] cancel = {true};
            EventProbe listener = new EventProbe(evAt, seen, cancel);
            MinecraftForge.EVENT_BUS.register(listener);
            try {
                world.setBlockState(ev, Blocks.DISPENSER.getDefaultState().withProperty(net.minecraft.block.BlockDispenser.FACING, EnumFacing.EAST), 3);
                Waterlogging.placeWithWater(world, evAt, TestBlocks.optional.getDefaultState(), 3);
                check("builtin 14c: the API's own calls fire no event", seen.isEmpty(), seen);
                net.minecraft.dispenser.IBlockSource evSource = new net.minecraft.block.BlockSourceImpl(world, ev);
                ItemStack evOut = net.minecraft.block.BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.getObject(Items.BUCKET)
                        .dispense(evSource, new ItemStack(Items.BUCKET));
                check("builtin 14c: a cancelled dispenser drain keeps the water", Waterlogging.hasWater(world, evAt)
                        && evOut.getItem() == Items.BUCKET && seen.contains("drain DISPENSER"), seen + " " + evOut);
                FillBucketEvent evBucket = new FillBucketEvent(player, new ItemStack(Items.BUCKET), world,
                        new RayTraceResult(new Vec3d(evAt).add(0.5, 0.5, 0.5), EnumFacing.UP, evAt));
                MinecraftForge.EVENT_BUS.post(evBucket);
                check("builtin 14c: a cancelled bucket drain keeps the water and cancels the bucket", Waterlogging.hasWater(world, evAt)
                        && evBucket.isCanceled() && seen.contains("drain BUCKET"), seen);
                cancel[0] = false;
                evOut = net.minecraft.block.BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.getObject(Items.BUCKET)
                        .dispense(evSource, new ItemStack(Items.BUCKET));
                check("builtin 14c: an uncancelled drain goes ahead", !Waterlogging.hasWater(world, evAt)
                        && evOut.getItem() == Items.WATER_BUCKET, evOut);
                cancel[0] = true;
                evBucket = new FillBucketEvent(player, new ItemStack(Items.WATER_BUCKET), world,
                        new RayTraceResult(new Vec3d(evAt).add(0.5, 0.5, 0.5), EnumFacing.UP, evAt));
                MinecraftForge.EVENT_BUS.post(evBucket);
                evOut = net.minecraft.block.BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.getObject(Items.WATER_BUCKET)
                        .dispense(evSource, new ItemStack(Items.WATER_BUCKET));
                check("builtin 14c: cancelled bucket and dispenser fills leave it dry", !Waterlogging.hasWater(world, evAt)
                        && evBucket.isCanceled() && evOut.getItem() == Items.WATER_BUCKET
                        && seen.contains("fill BUCKET") && seen.contains("fill DISPENSER"), seen + " " + evOut);
                cancel[0] = false;
                evOut = net.minecraft.block.BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.getObject(Items.WATER_BUCKET)
                        .dispense(evSource, new ItemStack(Items.WATER_BUCKET));
                check("builtin 14c: an uncancelled fill goes ahead", Waterlogging.hasWater(world, evAt) && evOut.getItem() == Items.BUCKET, evOut);
                // sponges: a cancelled drain leaves the block (no endless re-absorbing), an allowed one dries it
                cancel[0] = true;
                world.setBlockState(evAt.up(), Blocks.SPONGE.getDefaultState(), 3);
                check("builtin 14c: a cancelled sponge drain keeps the water", Waterlogging.hasWater(world, evAt)
                        && seen.contains("drain SPONGE"), seen);
                check("builtin 14c: a sponge that drained nothing stays dry",
                        !world.getBlockState(evAt.up()).getValue(net.minecraft.block.BlockSponge.WET), world.getBlockState(evAt.up()));
                int spongeEvents = java.util.Collections.frequency(seen, "drain SPONGE");
                world.neighborChanged(evAt.up(), Blocks.STONE, evAt);
                check("builtin 14c: the refused block is not asked again in the same tick",
                        java.util.Collections.frequency(seen, "drain SPONGE") == spongeEvents, seen);
                world.setBlockState(evAt.up(), Blocks.AIR.getDefaultState(), 3);
                final BlockPos evAt2 = evAt.west(2);
                java.util.List<String> seen2 = new java.util.ArrayList<String>();
                EventProbe allow = new EventProbe(evAt2, seen2, new boolean[] {false});
                MinecraftForge.EVENT_BUS.register(allow);
                try {
                    world.setBlockState(evAt2, Blocks.AIR.getDefaultState(), 3 | Waterlogging.REMOVE_WATER);
                    Waterlogging.placeWithWater(world, evAt2, TestBlocks.optional.getDefaultState(), 3);
                    world.setBlockState(evAt2.up(), Blocks.SPONGE.getDefaultState(), 3);
                    check("builtin 14c: an allowed sponge drain dries the block and wets the sponge", !Waterlogging.hasWater(world, evAt2)
                            && seen2.contains("drain SPONGE") && world.getBlockState(evAt2.up()).getValue(net.minecraft.block.BlockSponge.WET),
                            seen2 + " " + world.getBlockState(evAt2.up()));
                    world.setBlockState(evAt2.up(), Blocks.AIR.getDefaultState(), 3);
                } finally {
                    MinecraftForge.EVENT_BUS.unregister(allow);
                }
            } finally {
                MinecraftForge.EVENT_BUS.unregister(listener);
            }

            // 14d. a Fluidlogged API whitelist moved to Core's tag rules
            try {
                String jsonc = "// a pack's whitelist\n[\n"
                        + "  { \"blockId\": [\"minecraft:hopper\", \"bcst:gone\"], \"allowMissing\": true }, // two\n"
                        + "  { \"blockId\": \"minecraft:lever\", \"states\": {\"powered\": [false, true], \"facing\": \"north\"} },\n"
                        + "  /* doors by class */ { \"classId\": \"net.minecraft.block.BlockDoor\", \"canFluidFlow\": true },\n"
                        + "  { \"classId\": \"no.such.Block\" },\n"
                        + "  { \"blockId\": \"minecraft:cauldron\", \"fluids\": [\"lava\"] },\n"
                        + "]\n";
                IBlockState door = Blocks.OAK_DOOR.getDefaultState();
                boolean before = Waterlogging.canHoldWater(door, world, at(15).up(3));
                com.exiledradio.backportcore.waterlog.builtin.FluidloggedImport.Result imported =
                        com.exiledradio.backportcore.waterlog.builtin.FluidloggedImport.read(jsonc);
                check("builtin 14d: whitelist entries read (comments, trailing comma)", imported.read == 5
                        && imported.entries.contains("minecraft:hopper") && imported.entries.contains("bcst:gone")
                        && imported.entries.contains("minecraft:lever[powered=false,facing=north]")
                        && imported.entries.contains("minecraft:lever[powered=true,facing=north]")
                        && imported.entries.contains("minecraft:wooden_door") && imported.entries.contains("minecraft:iron_door")
                        && !imported.entries.contains("minecraft:cauldron"), imported.entries);
                String skipped = imported.skipped.toString();
                check("builtin 14d: an unknown class is reported, lava and canFluidFlow become rules", skipped.contains("no.such.Block")
                        && !skipped.contains("canFluidFlow") && imported.rules.size() == 5
                        && imported.rules.toString().contains("minecraft:lava") && imported.rules.toString().contains("open_sides"),
                        skipped + " " + imported.rules);
                java.io.File tagFile = com.exiledradio.backportcore.waterlog.builtin.FluidloggedImport.target();
                com.exiledradio.backportcore.waterlog.builtin.FluidloggedImport.write(imported, tagFile);
                com.exiledradio.backportcore.tag.Tags.reload();
                boolean after = Waterlogging.canHoldWater(door, world, at(15).up(3));
                java.io.File pack = tagFile.getParentFile().getParentFile().getParentFile().getParentFile().getParentFile();
                org.apache.commons.io.FileUtils.deleteDirectory(pack);
                com.exiledradio.backportcore.tag.Tags.reload();
                boolean undone = Waterlogging.canHoldWater(door, world, at(15).up(3));
                check("builtin 14d: imported doors hold water, and not once the pack is gone", !before && after && !undone,
                        before + " " + after + " " + undone + " " + pack);
            } catch (java.io.IOException ex) {
                check("builtin 14d: import threw", false, ex);
            }

            // 15. another fluid kept for Fluidlogged API: written raw here, read by the reload runs
            BlockPos lavaAt = at(12);
            world.setBlockState(lavaAt, TestBlocks.optional.getDefaultState(), 3);
            ChunkWater lavaStore = WaterStore.of(world, lavaAt);
            NBTTagCompound now = (NBTTagCompound) lavaStore.serialize();
            NBTTagCompound lavaEntry = new NBTTagCompound();
            lavaEntry.setLong("pos", lavaAt.toLong());
            lavaEntry.setString("id", "minecraft:lava");
            now.getTagList("data", 10).appendTag(lavaEntry);
            lavaStore.deserialize(now);
            world.getChunk(lavaAt).markDirty();
            check("builtin 15: a lava entry is kept, not used", lavaStore.keptCount() >= 1 && !Waterlogging.hasWater(world, lavaAt));

            // 16. extended height (Caves & Cliffs Backport's extended world only)
            if (com.exiledradio.backportcore.terrain.WorldHeights.isCavesAndCliffsExtended(world)) {
                BlockPos low = new BlockPos(at(13).getX(), -60, at(13).getZ());
                BlockPos high = new BlockPos(at(13).getX(), 300, at(13).getZ());
                for (BlockPos center : new BlockPos[] {low, high}) {
                    for (BlockPos clear : BlockPos.getAllInBox(center.add(-4, 0, -4), center.add(4, 2, 4))) {
                        world.setBlockState(clear, Blocks.AIR.getDefaultState(), 2 | Waterlogging.REMOVE_WATER);
                    }
                    floor(world, center);
                }
                check("builtin 16: waterlogged at y -60", Waterlogging.placeWithWater(world, low, TestBlocks.optional.getDefaultState(), 3)
                        && Waterlogging.hasWaterSource(world, low));
                check("builtin 16: waterlogged at y 300", Waterlogging.placeWithWater(world, high, TestBlocks.optional.getDefaultState(), 3)
                        && Waterlogging.hasWaterSource(world, high));
                check("builtin 16 (P108): swimming reads it at y -60", world.isMaterialInBB(new AxisAlignedBB(low).shrink(0.1D), Material.WATER));
            } else {
                SelfTestRunner.check("builtin 16: not an extended world, extended checks skipped", true);
            }

            // 9. extended heights
            ChunkWater deep = new ChunkWater(0, 0);
            deep.set(new BlockPos(1, -50, 2), true);
            deep.set(new BlockPos(3, 300, 4), true);
            deep.set(new BlockPos(5, 64, 6), true);
            NBTTagCompound deepNbt = (NBTTagCompound) deep.serialize();
            ChunkWater deepBack = new ChunkWater(0, 0);
            deepBack.deserialize(deepNbt);
            check("builtin 9: y -50 and 300 kept apart from Fluidlogged API's data", deepNbt.getTagList("data", 10).tagCount() == 1
                    && deepNbt.getTagList(ChunkWater.EXTENDED, 10).tagCount() == 2, deepNbt);
            check("builtin 9: extended heights read back", deepBack.has(new BlockPos(1, -50, 2)) && deepBack.has(new BlockPos(3, 300, 4))
                    && deepBack.has(new BlockPos(5, 64, 6)) && deepBack.size() == 3);
            // 26.3 saves the fluid ticks still waiting and wakes nothing else when a chunk loads: a structure's
            // waterlogged block with an open side (an ancient city's sculk sensor) does not start to leak.
            BlockPos still = at(40);
            world.setBlockState(still.down(), Blocks.STONE.getDefaultState(), 2);
            Waterlogging.placeWithWater(world, still, TestBlocks.optional.getDefaultState(), 2 | 16);
            net.minecraft.world.chunk.Chunk home = world.getChunk(still);
            ChunkWater store = WaterStore.of(home);
            WaterTicks ticks = new WaterTicks();
            ticks.chunkLoad(new net.minecraftforge.event.world.ChunkEvent.Load(home));
            check("builtin 17: a loaded chunk's water stays still", store.has(still) && !waiting(store, still), store.serialize());
            Waterlogging.setWater(world, still, false, 2 | 16);
            Waterlogging.setWater(world, still, true, 3);
            ChunkWater again = new ChunkWater(home.x, home.z);
            again.deserialize(store.serialize());
            check("builtin 17: water still to flow is saved with its chunk", waiting(store, still) && waiting(again, still),
                    again.serialize());
        });
        then(12, "builtin water: flow, breaking, pistons", world -> {
            if (com.exiledradio.backportcore.terrain.WorldHeights.isCavesAndCliffsExtended(world)) {
                BlockPos low = new BlockPos(at(13).getX(), -60, at(13).getZ());
                check("builtin 16: water flows out at y -60", water(world, low.east()), world.getBlockState(low.east()));
            }
            BlockPos a = at(0);
            check("builtin 1: water flows out of a waterlogged block", water(world, a.east()) && water(world, a.down().down()) == false,
                    world.getBlockState(a.east()));
            check("builtin 1: the block still holds its source", Waterlogging.hasWaterSource(world, a));
            BlockPos c = at(2);
            check("builtin 3: no water around a dry block", !water(world, c.east()));
            BlockPos b = at(1);
            world.setBlockToAir(b);
            IBlockState left = world.getBlockState(b);
            check("builtin 2: breaking a waterlogged block leaves its water source", left.getMaterial() == Material.WATER
                    && left.getValue(net.minecraft.block.BlockLiquid.LEVEL) == 0, left);
            BlockPos g = at(5);
            check("builtin 6 (P114): the pushed block moved", world.getBlockState(g.east(2)).getBlock() == TestBlocks.optional,
                    world.getBlockState(g.east(2)));
            check("builtin 6 (P114): its water moved with it", Waterlogging.hasWater(world, g.east(2)));
            check("builtin 6 (P114): no water kept where it was", !Waterlogging.hasWater(world, g.east()), world.getBlockState(g.east()));
            BlockPos d = at(3);
            Waterlogging.setWater(world, d, false, 3);
            check("builtin: setWater(false)", !Waterlogging.hasWater(world, d));
            net.minecraft.server.MinecraftServer server = world.getMinecraftServer();
            String at0 = at(0).getX() + " " + at(0).getY() + " " + at(0).getZ();
            check("builtin: /backportcore water get", server.getCommandManager().executeCommand(server, "backportcore water get " + at0) == 1);
            check("builtin: /backportcore water dump", server.getCommandManager().executeCommand(server, "backportcore water dump " + at0) == 1);
            check("builtin: /backportcore water count", server.getCommandManager().executeCommand(server, "backportcore water count 16") == 1);
            check("builtin: /backportcore water set", server.getCommandManager().executeCommand(server, "backportcore water set " + at0 + " false") == 1
                    && !Waterlogging.hasWater(world, at(0)));
        });
        // 16. trapdoors (play-test fix): 26.3's shapes decide where water crosses. Closed: a plate at the bottom (or top),
        // that face closed; open: a plate against the hinge side, that face closed. A trapdoor holds water either way.
        then(1, "builtin water: trapdoor setup", world -> {
            net.minecraft.block.state.IBlockState closed = Blocks.TRAPDOOR.getDefaultState()
                    .withProperty(net.minecraft.block.BlockTrapDoor.FACING, EnumFacing.NORTH)
                    .withProperty(net.minecraft.block.BlockTrapDoor.OPEN, false)
                    .withProperty(net.minecraft.block.BlockTrapDoor.HALF, net.minecraft.block.BlockTrapDoor.DoorHalf.BOTTOM);
            for (int slot = 16; slot < 20; slot++) {
                floor(world, at(slot));
                for (int dy = 0; dy < 5; dy++) {
                    for (int dx = -3; dx <= 3; dx++) {
                        for (int dz = -3; dz <= 3; dz++) {
                            world.setBlockState(at(slot).add(dx, dy, dz), Blocks.AIR.getDefaultState(), 2 | Waterlogging.REMOVE_WATER);
                        }
                    }
                }
            }
            // T1: closed bottom trapdoor holding water, glass on three sides, east open
            BlockPos t1 = at(16).up(2);
            Waterlogging.placeWithWater(world, t1, closed, 3);
            for (EnumFacing side : new EnumFacing[] {EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.WEST}) {
                world.setBlockState(t1.offset(side), Blocks.GLASS.getDefaultState(), 3);
            }
            // T2: open trapdoor (facing north: the plate is against its south face) holding water, glass east, west, north
            BlockPos t2 = at(17).up(2);
            Waterlogging.placeWithWater(world, t2, closed.withProperty(net.minecraft.block.BlockTrapDoor.OPEN, true), 3);
            for (EnumFacing side : new EnumFacing[] {EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.WEST}) {
                world.setBlockState(t2.offset(side), Blocks.GLASS.getDefaultState(), 3);
            }
            // T3: a dry closed trapdoor under a water source
            BlockPos t3 = at(18).up(2);
            Waterlogging.placeDry(world, t3, closed, 3);
            world.setBlockState(t3.up(), Blocks.WATER.getDefaultState(), 3);
            // T4: closed, walled in on all four sides, to be opened in the next step
            BlockPos t4 = at(19).up(2);
            Waterlogging.placeWithWater(world, t4, closed, 3);
            for (EnumFacing side : EnumFacing.Plane.HORIZONTAL) {
                world.setBlockState(t4.offset(side), Blocks.GLASS.getDefaultState(), 3);
            }
            check("builtin 16: a closed trapdoor and an open one hold water", Waterlogging.hasWaterSource(world, t1)
                    && Waterlogging.hasWaterSource(world, t2) && Waterlogging.hasWaterSource(world, t4));
            // P118: the liquid below a closed trapdoor does not see its water; the liquid beside it does
            com.exiledradio.backportcore.waterlog.builtin.WaterHooks.enterLiquid(t1.down());
            IBlockState fromBelow = com.exiledradio.backportcore.waterlog.builtin.WaterHooks.view(world, t1, Blocks.FLOWING_WATER);
            com.exiledradio.backportcore.waterlog.builtin.WaterHooks.leaveLiquid();
            com.exiledradio.backportcore.waterlog.builtin.WaterHooks.enterLiquid(t1.east());
            IBlockState fromSide = com.exiledradio.backportcore.waterlog.builtin.WaterHooks.view(world, t1, Blocks.FLOWING_WATER);
            com.exiledradio.backportcore.waterlog.builtin.WaterHooks.leaveLiquid();
            check("builtin 16 (P118): water below a closed trapdoor does not see its water, water beside it does",
                    fromBelow.getBlock() == Blocks.TRAPDOOR && fromSide.getMaterial() == Material.WATER, fromBelow + " / " + fromSide);
            check("builtin 16 (P118): applied", "applied".equals(Asm.state("P118")), Asm.state("P118"));
        });
        then(40, "builtin water: trapdoors, closed and open", world -> {
            BlockPos t1 = at(16).up(2);
            BlockPos t2 = at(17).up(2);
            BlockPos t3 = at(18).up(2);
            BlockPos t4 = at(19).up(2);
            check("builtin 16: no water under a closed trapdoor holding water", !water(world, t1.down()), world.getBlockState(t1.down()));
            check("builtin 16: a closed trapdoor's water flows out of its open side", water(world, t1.east()), world.getBlockState(t1.east()));
            check("builtin 16: an open trapdoor's water flows down", water(world, t2.down()), world.getBlockState(t2.down()));
            check("builtin 16: not through the face its plate covers", !water(world, t2.south()), world.getBlockState(t2.south()));
            check("builtin 16: water above a closed trapdoor does not come through", !water(world, t3.down())
                    && !Waterlogging.hasWater(world, t3), world.getBlockState(t3.down()));
            check("builtin 16: a walled-in closed trapdoor keeps its water to itself", !water(world, t4.down())
                    && Waterlogging.hasWaterSource(world, t4), world.getBlockState(t4.down()));
            world.setBlockState(t4, world.getBlockState(t4).withProperty(net.minecraft.block.BlockTrapDoor.OPEN, true), 3);
            check("builtin 16: opening it keeps its water", Waterlogging.hasWaterSource(world, t4));
        });
        then(40, "builtin water: an opened trapdoor", world -> {
            BlockPos t4 = at(19).up(2);
            check("builtin 16: once opened, its water flows down", water(world, t4.down()), world.getBlockState(t4.down()));
            world.setBlockState(t4, world.getBlockState(t4).withProperty(net.minecraft.block.BlockTrapDoor.OPEN, false), 3);
            check("builtin 16: closed again, it still holds water", Waterlogging.hasWaterSource(world, t4));
        });
        then(40, "builtin water: a closed-again trapdoor", world -> {
            BlockPos t4 = at(19).up(2);
            check("builtin 16: closed again, the water under it drains away", !water(world, t4.down()), world.getBlockState(t4.down()));
        });
    }

    /** Records and cancels the waterlogging events at one position (a public class, as Forge's event bus needs). */
    public static final class EventProbe {
        private final BlockPos at;
        private final java.util.List<String> seen;
        private final boolean[] cancel;

        EventProbe(BlockPos at, java.util.List<String> seen, boolean[] cancel) {
            this.at = at;
            this.seen = seen;
            this.cancel = cancel;
        }

        @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void fill(com.exiledradio.backportcore.waterlog.WaterloggingEvent.Fill event) {
            if (event.getPos().equals(this.at)) {
                this.seen.add("fill " + event.getCause());
                event.setCanceled(this.cancel[0]);
            }
        }

        @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void drain(com.exiledradio.backportcore.waterlog.WaterloggingEvent.Drain event) {
            if (event.getPos().equals(this.at)) {
                this.seen.add("drain " + event.getCause());
                event.setCanceled(this.cancel[0]);
            }
        }
    }
}
