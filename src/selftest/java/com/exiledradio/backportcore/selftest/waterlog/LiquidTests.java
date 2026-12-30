package com.exiledradio.backportcore.selftest.waterlog;

import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.asm.Asm;
import com.exiledradio.backportcore.selftest.TestBlocks;
import com.exiledradio.backportcore.selftest.TestFluid;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.backportcore.waterlog.BucketUse;
import com.exiledradio.backportcore.waterlog.KeptLiquids;
import com.exiledradio.backportcore.waterlog.Waterlogging;
import com.exiledradio.backportcore.waterlog.builtin.ChunkWater;
import com.exiledradio.backportcore.waterlog.builtin.Holders;
import com.exiledradio.backportcore.waterlog.builtin.LiquidRules;
import com.exiledradio.backportcore.waterlog.builtin.LiquidStates;
import com.exiledradio.backportcore.waterlog.builtin.WaterStore;

import com.mojang.authlib.GameProfile;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDispenser;
import net.minecraft.block.BlockDirectional;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.BlockPlanks;
import net.minecraft.block.BlockSourceImpl;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.MoverType;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.structure.template.PlacementSettings;
import net.minecraft.world.gen.structure.template.Template;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.player.FillBucketEvent;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fml.common.eventhandler.Event;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Lava, flowing liquids and other mods' fluids in blocks (waterlog/builtin, patches P474 to P484), run without Fluidlogged
 * API, as {@link BuiltinWaterTests}.
 */
public final class LiquidTests {

    private static final IBlockState SLAB = Blocks.STONE_SLAB.getDefaultState();
    private static final IBlockState FENCE = Blocks.OAK_FENCE.getDefaultState();
    private static final IBlockState AIR = Blocks.AIR.getDefaultState();
    private static final IBlockState LAVA = Blocks.LAVA.getDefaultState();

    private static BlockPos base;

    private LiquidTests() {
    }

    private static BlockPos at(int slot) {
        return base.add(0, 0, slot * 5);
    }

    private static void settings(KeptLiquids liquids, boolean flowing) {
        CoreConfig.waterlogging.liquids = liquids;
        CoreConfig.waterlogging.flowingLiquids = flowing;
        Holders.reset();
    }

    private static IBlockState fluid() {
        return TestFluid.block.getDefaultState();
    }

    private static boolean keeps(WorldServer world, BlockPos pos, Block liquid) {
        IBlockState kept = Waterlogging.getLiquid(world, pos);
        return kept != null && kept.getBlock() == liquid && !world.getBlockState(pos).getMaterial().isLiquid();
    }

    /** A glass trough along x, 9 long, one block wide, open above. */
    private static void trough(WorldServer world, BlockPos start) {
        for (int x = -1; x <= 9; x++) {
            for (int z = -1; z <= 1; z++) {
                world.setBlockState(start.add(x, -1, z), Blocks.GLASS.getDefaultState(), 2);
                boolean inside = z == 0 && x >= 0 && x < 9;
                world.setBlockState(start.add(x, 0, z), inside ? AIR : Blocks.GLASS.getDefaultState(), 2);
                world.setBlockState(start.add(x, 1, z), AIR, 2);
            }
        }
    }

    public static void schedule() {
        then(1, "liquids setup", world -> {
            BlockPos spawn = world.getSpawnPoint();
            base = new BlockPos(spawn.getX() + 64, 215, spawn.getZ());
            for (String patch : new String[] {"P474", "P475", "P476", "P477", "P478", "P480", "P481", "P482", "P484"}) {
                check("liquids: " + patch + " applied", "applied".equals(Asm.state(patch)), Asm.state(patch));
            }
            for (int slot = 0; slot < 14; slot++) {
                trough(world, at(slot));
            }
            // A server without players stops its tile entities after 300 ticks, and with them a moving piston.
            world.resetUpdateEntityTick();
            defaults(world);
            settings(KeptLiquids.ALL, false);
            lavaInBlocks(world);
            breaking(world);
            buckets(world);
            containers(world);
            fire(world);
            power(world);
            structures(world);
            rules(world);
            saving(world);
            nether(world);
        });
        flowing();
        then(1, "liquids: settings back", world -> {
            settings(KeptLiquids.WATER, false);
            check("liquids: back at WATER, no block takes lava", !Waterlogging.canHoldLiquid(SLAB, LAVA, world, at(0)));
        });
    }

    private static void defaults(WorldServer world) {
        BlockPos pos = at(0);
        world.setBlockState(pos, LAVA, 3);
        world.setBlockState(pos, SLAB, 3);
        check("liquids default: a slab placed in lava holds none", Waterlogging.getLiquid(world, pos) == null, Waterlogging.getLiquid(world, pos));
        check("liquids default: setLiquid refuses lava", !Waterlogging.setLiquid(world, pos, LAVA, 3));
        check("liquids default: setLiquid takes water", Waterlogging.setLiquid(world, pos, Blocks.WATER.getDefaultState(), 3)
                && Waterlogging.hasWaterSource(world, pos) && Waterlogging.setLiquid(world, pos, null, 3) && !Waterlogging.hasWater(world, pos));
        world.setBlockState(pos, AIR, 3);
    }

    private static void lavaInBlocks(WorldServer world) {
        BlockPos pos = at(0);
        world.setBlockState(pos, LAVA, 3);
        world.setBlockState(pos, SLAB, 3);
        check("liquids: a slab placed in a lava source keeps it", keeps(world, pos, Blocks.LAVA));
        check("liquids: lava is no water", !Waterlogging.hasWater(world, pos) && !Waterlogging.hasWaterSource(world, pos));
        int light = world.getLightFor(EnumSkyBlock.BLOCK, pos);
        int beside = world.getLightFor(EnumSkyBlock.BLOCK, pos.up());
        check("liquids (P476): kept lava glows", light == 15 && beside == 14, light + " " + beside);
        check("liquids: taking the lava out", Waterlogging.setLiquid(world, pos, null, 3) && Waterlogging.getLiquid(world, pos) == null);
        light = world.getLightFor(EnumSkyBlock.BLOCK, pos.up());
        check("liquids (P476): and its light goes", light == 0, light);
        check("liquids: kelp's kind of block takes no lava", !Waterlogging.canHoldLiquid(TestBlocks.required.getDefaultState(), LAVA, world, pos));
        check("liquids: another mod's fluid in a slab", Waterlogging.setLiquid(world, pos, fluid(), 3) && keeps(world, pos, TestFluid.block));
        TestFluid.touched = 0;
        EntityPig pig = new EntityPig(world);
        pig.setPosition(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D);
        pig.move(MoverType.SELF, 0.01D, 0.0D, 0.0D);
        check("liquids (P477): the fluid touches a pig in the slab", TestFluid.touched > 0, TestFluid.touched);
        Waterlogging.setLiquid(world, pos, null, 3);
        world.setBlockState(pos, AIR, 3);
    }

    private static void breaking(WorldServer world) {
        BlockPos pos = at(1);
        world.setBlockState(pos, FENCE, 3);
        Waterlogging.setLiquid(world, pos, LAVA, 3);
        world.setBlockToAir(pos);
        IBlockState left = world.getBlockState(pos);
        check("liquids: a broken block leaves its lava", LiquidStates.isLava(LiquidStates.of(left)) && left.getValue(BlockLiquid.LEVEL) == 0, left);
        world.setBlockState(pos, FENCE, 3);
        check("liquids: and a new one takes it in", keeps(world, pos, Blocks.LAVA));
        world.setBlockState(pos, AIR, 3 | Waterlogging.REMOVE_WATER);
        Waterlogging.setLiquid(world, pos, null, 3);
        check("liquids: REMOVE_WATER removes lava too", world.isAirBlock(pos), world.getBlockState(pos));
        BlockPos piston = at(1).east(4);
        world.setBlockState(piston, Blocks.PISTON.getDefaultState().withProperty(BlockDirectional.FACING, EnumFacing.EAST), 3);
        world.setBlockState(piston.east(), SLAB, 3);
        Waterlogging.setLiquid(world, piston.east(), LAVA, 3);
        world.setBlockState(piston.up(), Blocks.REDSTONE_BLOCK.getDefaultState(), 3);
        then(12, "liquids: piston", w -> check("liquids: a pushed slab carries its lava", w.getBlockState(piston.east(2)).getBlock() == Blocks.STONE_SLAB
                && keeps(w, piston.east(2), Blocks.LAVA), w.getBlockState(piston.east(2)) + " " + Waterlogging.getLiquid(w, piston.east(2))));
    }

    private static FakePlayer player(WorldServer world) {
        return FakePlayerFactory.get(world, new GameProfile(UUID.fromString("41C82C87-7AfB-4024-BA57-13D2C99CAE78"), "[bcst_liquid]"));
    }

    /** A bucket used on the top of a block, as {@code ItemBucket} posts it. */
    private static ItemStack use(WorldServer world, FakePlayer player, BlockPos pos, ItemStack bucket) {
        player.setPositionAndRotation(pos.getX() + 0.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D, 0.0F, 90.0F);
        RayTraceResult hit = new RayTraceResult(new Vec3d(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D), EnumFacing.UP, pos);
        FillBucketEvent event = new FillBucketEvent(player, bucket, world, hit);
        MinecraftForge.EVENT_BUS.post(event);
        return event.getResult() == Event.Result.ALLOW ? event.getFilledBucket() : ItemStack.EMPTY;
    }

    private static void buckets(WorldServer world) {
        BlockPos pos = at(2);
        FakePlayer player = player(world);
        world.setBlockState(pos, SLAB, 3);
        use(world, player, pos, new ItemStack(Items.LAVA_BUCKET));
        check("liquids: a lava bucket fills a slab", keeps(world, pos, Blocks.LAVA));
        ItemStack out = use(world, player, pos, new ItemStack(Items.BUCKET));
        check("liquids: an empty bucket takes the lava back", out.getItem() == Items.LAVA_BUCKET && Waterlogging.getLiquid(world, pos) == null, out);
        ItemStack modBucket = FluidUtil.getFilledBucket(new FluidStack(TestFluid.block.getFluid(), Fluid.BUCKET_VOLUME));
        use(world, player, pos, modBucket);
        check("liquids: another mod's bucket fills a slab", keeps(world, pos, TestFluid.block), modBucket);
        out = use(world, player, pos, new ItemStack(Items.BUCKET));
        FluidStack inside = FluidUtil.getFluidContained(out);
        check("liquids: and an empty one takes it back", inside != null && inside.getFluid() == TestFluid.block.getFluid()
                && Waterlogging.getLiquid(world, pos) == null, out);
        CoreConfig.waterlogging.bucketUse = BucketUse.SNEAKING;
        use(world, player, pos, new ItemStack(Items.WATER_BUCKET));
        boolean dry = !Waterlogging.hasWater(world, pos);
        player.setSneaking(true);
        use(world, player, pos, new ItemStack(Items.WATER_BUCKET));
        check("liquids: bucketUse SNEAKING fills only for one who sneaks", dry && Waterlogging.hasWater(world, pos), dry);
        player.setSneaking(false);
        CoreConfig.waterlogging.bucketUse = BucketUse.ALWAYS;
        Waterlogging.setWater(world, pos, false, 3);

        BlockPos dispenser = pos.east(4);
        world.setBlockState(dispenser, Blocks.DISPENSER.getDefaultState().withProperty(BlockDispenser.FACING, EnumFacing.EAST), 3);
        world.setBlockState(dispenser.east(), SLAB, 3);
        BlockSourceImpl source = new BlockSourceImpl(world, dispenser);
        out = BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.getObject(Items.LAVA_BUCKET).dispense(source, new ItemStack(Items.LAVA_BUCKET));
        check("liquids: a dispensed lava bucket fills a slab", out.getItem() == Items.BUCKET && keeps(world, dispenser.east(), Blocks.LAVA), out);
        out = BlockDispenser.DISPENSE_BEHAVIOR_REGISTRY.getObject(Items.BUCKET).dispense(source, new ItemStack(Items.BUCKET));
        check("liquids: a dispensed empty bucket takes it", out.getItem() == Items.LAVA_BUCKET
                && Waterlogging.getLiquid(world, dispenser.east()) == null, out);
    }

    private static void containers(WorldServer world) {
        BlockPos pos = at(3);
        FluidUtil.getFluidHandler(world, pos, EnumFacing.UP);
        check("liquids: P479 applied", "applied".equals(Asm.state("P479")), Asm.state("P479"));
        world.setBlockState(pos, SLAB, 3);
        FluidStack lava = new FluidStack(FluidRegistry.LAVA, Fluid.BUCKET_VOLUME);
        check("liquids (P479): FluidUtil empties a bucket into a slab", FluidUtil.tryPlaceFluid(null, world, pos, new ItemStack(Items.LAVA_BUCKET), lava)
                .isSuccess() && keeps(world, pos, Blocks.LAVA));
        IFluidHandler handler = FluidUtil.getFluidHandler(world, pos, EnumFacing.UP);
        FluidStack seen = handler == null ? null : handler.drain(Integer.MAX_VALUE, false);
        check("liquids (P479): a pump sees a bucket of lava", seen != null && seen.isFluidStackIdentical(lava), seen);
        ItemStack filled = FluidUtil.tryPickUpFluid(new ItemStack(Items.BUCKET), null, world, pos, EnumFacing.UP).getResult();
        check("liquids (P479): FluidUtil fills a bucket from a slab", filled.getItem() == Items.LAVA_BUCKET
                && Waterlogging.getLiquid(world, pos) == null, filled);
        check("liquids (P479): a dry slab has no handler", FluidUtil.getFluidHandler(world, pos, EnumFacing.UP) == null);
    }

    private static void fire(WorldServer world) {
        BlockPos pos = at(4);
        world.setBlockState(pos, FENCE, 3);
        boolean dry = Blocks.FIRE.canCatchFire(world, pos, EnumFacing.UP);
        Waterlogging.setWater(world, pos, true, 3);
        boolean wet = Blocks.FIRE.canCatchFire(world, pos, EnumFacing.UP);
        Waterlogging.setLiquid(world, pos, null, 3);
        Waterlogging.setLiquid(world, pos, LAVA, 3);
        boolean hot = Blocks.FIRE.canCatchFire(world, pos, EnumFacing.UP);
        check("liquids (P478): water in a fence keeps fire off, lava does not", dry && !wet && hot, dry + " " + wet + " " + hot);
        Waterlogging.setLiquid(world, pos, null, 3);
    }

    private static void power(WorldServer world) {
        BlockPos pos = at(4).east(4);
        world.setBlockState(pos, SLAB, 3);
        int dry = world.getRedstonePower(pos, EnumFacing.UP);
        Waterlogging.setLiquid(world, pos, fluid(), 3);
        int full = world.getRedstonePower(pos, EnumFacing.UP);
        check("liquids (P480): a fluid's redstone power out of a slab", dry == 0 && full == TestFluid.POWER, dry + " " + full);
        Waterlogging.setLiquid(world, pos, null, 3);
    }

    private static void structures(WorldServer world) {
        BlockPos from = at(5);
        world.setBlockState(from, SLAB, 2);
        Waterlogging.setLiquid(world, from, LAVA, 2);
        world.setBlockState(from.east(), SLAB, 2);
        Waterlogging.setWater(world, from.east(), true, 2);
        world.setBlockState(from.east(2), SLAB, 2);
        Template template = new Template();
        template.takeBlocksFromWorld(world, from, new BlockPos(3, 1, 1), false, null);
        Template read = new Template();
        read.read(template.writeToNBT(new NBTTagCompound()));
        BlockPos to = at(6);
        read.addBlocksToWorld(world, to, new PlacementSettings(), 2);
        check("liquids (P481): a structure block keeps lava, water and dry blocks", keeps(world, to, Blocks.LAVA)
                && Waterlogging.hasWaterSource(world, to.east()) && Waterlogging.getLiquid(world, to.east(2)) == null,
                Waterlogging.getLiquid(world, to) + " " + Waterlogging.getLiquid(world, to.east()) + " " + Waterlogging.getLiquid(world, to.east(2)));
        BlockPos copy = at(6).east(5);
        String area = from.getX() + " " + from.getY() + " " + from.getZ() + " " + (from.getX() + 2) + " " + from.getY() + " " + from.getZ();
        world.getMinecraftServer().getCommandManager().executeCommand(world.getMinecraftServer(),
                "clone " + area + " " + copy.getX() + " " + copy.getY() + " " + copy.getZ());
        check("liquids (P482): /clone keeps them too", keeps(world, copy, Blocks.LAVA) && Waterlogging.hasWaterSource(world, copy.east())
                && Waterlogging.getLiquid(world, copy.east(2)) == null && world.getBlockState(copy.east(2)).getBlock() == Blocks.STONE_SLAB,
                Waterlogging.getLiquid(world, copy) + " " + Waterlogging.getLiquid(world, copy.east()));
        for (BlockPos pos : BlockPos.getAllInBox(from, from.east(8))) {
            Waterlogging.setLiquid(world, pos, null, 2);
        }
    }

    private static void rules(WorldServer world) {
        File pack = new File(DataPacks.dropInFolder(), "bcst_liquids");
        BlockPos pos = at(7);
        IBlockState cauldron = Blocks.CAULDRON.getDefaultState();
        boolean before = Waterlogging.canHoldLiquid(cauldron, LAVA, world, pos);
        int count = LiquidRules.count();
        try {
            FileUtils.write(new File(pack, "data/bcst/" + LiquidRules.FOLDER + "/a.json"), "[{\"blocks\": [\"minecraft:cauldron\"], \"states\": "
                    + "{\"level\": [0]}, \"liquids\": [\"minecraft:lava\"], \"open_sides\": false},"
                    + "{\"blocks\": [\"minecraft:birch_fence\", \"minecraft:oak_fence\", \"minecraft:oak_slab\"], \"liquids\": [\"minecraft:lava\"], \"allow\": false}]", StandardCharsets.UTF_8);
            Tags.reload();
            check("liquids: a data pack's rules are read", LiquidRules.count() == count + 2, count + " " + LiquidRules.count());
            check("liquids: its rule lets an empty cauldron hold lava, not water", !before && Waterlogging.canHoldLiquid(cauldron, LAVA, world, pos)
                    && !Waterlogging.canHoldWater(cauldron, world, pos));
            check("liquids: and no other state of it", !Waterlogging.canHoldLiquid(cauldron.withProperty(net.minecraft.block.BlockCauldron.LEVEL, 2), LAVA, world, pos));
            IBlockState birch = Blocks.BIRCH_FENCE.getDefaultState();
            check("liquids: allow false keeps lava out of a fence, not water", !Waterlogging.canHoldLiquid(birch, LAVA, world, pos)
                    && Waterlogging.canHoldWater(birch, world, pos));
            check("liquids: a rule knows today's names (oak_fence)", !Waterlogging.canHoldLiquid(FENCE, LAVA, world, pos)
                    && Waterlogging.canHoldWater(FENCE, world, pos));
            IBlockState oak = Blocks.WOODEN_SLAB.getDefaultState();
            check("liquids: and only the states a name stands for (oak_slab)", !Waterlogging.canHoldLiquid(oak, LAVA, world, pos)
                    && Waterlogging.canHoldLiquid(oak.withProperty(BlockPlanks.VARIANT, BlockPlanks.EnumType.BIRCH), LAVA, world, pos));
            FileUtils.deleteDirectory(pack);
        } catch (IOException e) {
            check("liquids: the test pack could be written", false, e);
        }
        Tags.reload();
        check("liquids: without the pack all is as before", !Waterlogging.canHoldLiquid(cauldron, LAVA, world, pos) && LiquidRules.count() == count);
    }

    private static void saving(WorldServer world) {
        BlockPos pos = at(7).east(3);
        world.setBlockState(pos, SLAB, 2);
        Waterlogging.setLiquid(world, pos, LAVA, 2);
        ChunkWater store = WaterStore.of(world, pos);
        ChunkWater read = new ChunkWater(pos.getX() >> 4, pos.getZ() >> 4);
        read.deserialize(store.serialize());
        check("liquids: lava is saved with the chunk", LiquidStates.isLava(read.get(pos)) && read.liquidCount() == store.liquidCount(), read.get(pos));
        settings(KeptLiquids.WATER, false);
        ChunkWater waterOnly = new ChunkWater(pos.getX() >> 4, pos.getZ() >> 4);
        waterOnly.deserialize(store.serialize());
        ChunkWater again = new ChunkWater(pos.getX() >> 4, pos.getZ() >> 4);
        NBTTagCompound kept = (NBTTagCompound) waterOnly.serialize();
        settings(KeptLiquids.ALL, false);
        again.deserialize(kept);
        check("liquids: a world opened with liquids WATER keeps the lava for later", waterOnly.get(pos) == null && LiquidStates.isLava(again.get(pos)),
                waterOnly.get(pos) + " " + again.get(pos));
        Waterlogging.setLiquid(world, pos, null, 2);
    }

    private static void nether(WorldServer world) {
        WorldServer nether = world.getMinecraftServer().getWorld(-1);
        BlockPos pos = new BlockPos(8, 100, 8);
        nether.setBlockState(pos, SLAB, 2);
        boolean water = Waterlogging.setLiquid(nether, pos, Blocks.WATER.getDefaultState(), 2);
        boolean lava = Waterlogging.setLiquid(nether, pos, LAVA, 2);
        check("liquids: in the Nether water boils away, lava stays", !water && lava && keeps(nether, pos, Blocks.LAVA), water + " " + lava);
        Waterlogging.setLiquid(nether, pos, null, 2);
        nether.setBlockState(pos, AIR, 2);
    }

    /** Liquids that move, over many ticks. */
    private static void flowing() {
        then(1, "liquids: flow out of blocks", world -> {
            // Slot 8: lava in a fence, flowing liquids off. Slot 9: the other mod's fluid. Slot 10: water beside lava.
            world.setBlockState(at(8), FENCE, 3);
            Waterlogging.setLiquid(world, at(8), LAVA, 3);
            CoreConfig.waterlogging.lavaBurnsBlocks = false;
            world.setBlockState(at(8).east(2), FENCE, 3);
            world.setBlockState(at(9), FENCE, 3);
            Waterlogging.setLiquid(world, at(9), fluid(), 3);
            world.setBlockState(at(10), FENCE, 3);
            Waterlogging.setLiquid(world, at(10), LAVA, 3);
            world.setBlockState(at(10).east(), Blocks.WATER.getDefaultState(), 3);
            world.setBlockState(at(7).east(2), FENCE, 3);
            check("liquids: a fluid that hardens goes into a fence", Waterlogging.setLiquid(world, at(7).east(2), TestFluid.hardening.getDefaultState(), 3));
        });
        then(80, "liquids: flowed", world -> {
            IBlockState beside = world.getBlockState(at(8).east());
            check("liquids: lava flows out of a fence", LiquidStates.isLava(LiquidStates.of(beside)) && beside.getValue(BlockLiquid.LEVEL) == 2, beside);
            check("liquids (P474): a fluid that hardens leaves the block it is in", world.getBlockState(at(7).east(2)).getBlock() == Blocks.OAK_FENCE
                    && Waterlogging.getLiquid(world, at(7).east(2)) == null, world.getBlockState(at(7).east(2)));
            check("liquids: lava stays in the fence it flows out of", keeps(world, at(8), Blocks.LAVA));
            check("liquids: with flowingLiquids off, a fence stops it", Waterlogging.getLiquid(world, at(8).east(2)) == null
                    && world.isAirBlock(at(8).east(3)), Waterlogging.getLiquid(world, at(8).east(2)));
            check("liquids: another mod's fluid flows out of a fence", world.getBlockState(at(9).east()).getBlock() == TestFluid.block,
                    world.getBlockState(at(9).east()));
            check("liquids: water cools the lava in a block away, the block stays", world.getBlockState(at(10)).getBlock() == Blocks.OAK_FENCE
                    && !keeps(world, at(10), Blocks.LAVA), world.getBlockState(at(10)) + " " + Waterlogging.getLiquid(world, at(10)));
            settings(KeptLiquids.ALL, true);
            for (int slot = 11; slot < 13; slot++) {
                for (int x = 2; x < 4; x++) {
                    world.setBlockState(at(slot).east(x), FENCE, 3);
                }
            }
            world.setBlockState(at(11), Blocks.FLOWING_WATER.getDefaultState(), 3);
            world.setBlockState(at(12), fluid(), 3);
            world.setBlockState(at(13), Blocks.FLOWING_WATER.getDefaultState(), 3);
            IBlockState closed = Blocks.SPRUCE_DOOR.getDefaultState();
            world.setBlockState(at(13).east(2), Blocks.GLASS.getDefaultState(), 3);
            check("liquids: a door is no holder by default", !Waterlogging.canHoldWater(closed, world, at(13).east(2)));
        });
        then(120, "liquids: flowing into blocks", world -> {
            IBlockState in = Waterlogging.getLiquid(world, at(11).east(3));
            check("liquids: water runs into fences at its own level", LiquidStates.isWater(in) && in.getValue(BlockLiquid.LEVEL) == 3
                    && world.getBlockState(at(11).east(3)).getBlock() == Blocks.OAK_FENCE, in);
            IBlockState past = LiquidStates.of(world.getBlockState(at(11).east(4)));
            check("liquids: and out behind them", LiquidStates.isWater(past) && past.getValue(BlockLiquid.LEVEL) == 4, past);
            check("liquids: hasWater there, but no source", Waterlogging.hasWater(world, at(11).east(3)) && !Waterlogging.hasWaterSource(world, at(11).east(3)));
            IBlockState mod = Waterlogging.getLiquid(world, at(12).east(3));
            check("liquids: another mod's fluid runs through fences", mod != null && mod.getBlock() == TestFluid.block
                    && world.getBlockState(at(12).east(4)).getBlock() == TestFluid.block, mod + " " + world.getBlockState(at(12).east(4)));
            world.setBlockState(at(11), AIR, 3);
            world.setBlockState(at(12), AIR, 3);
        });
        then(200, "liquids: running dry", world -> {
            for (int slot = 11; slot < 13; slot++) {
                StringBuilder left = new StringBuilder();
                for (int x = 0; x < 9; x++) {
                    IBlockState liquid = Waterlogging.getLiquid(world, at(slot).east(x));
                    left.append(liquid == null ? "" : x + "=" + liquid + " ");
                }
                check("liquids: without its source it runs dry, in blocks too (slot " + slot + ")", left.length() == 0, left);
            }
            check("liquids: the fences are still there", world.getBlockState(at(11).east(3)).getBlock() == Blocks.OAK_FENCE);
            CoreConfig.waterlogging.lavaBurnsBlocks = true;
            for (int x = 0; x < 9; x++) {
                Waterlogging.setLiquid(world, at(11).east(x), null, 3);
                world.setBlockState(at(11).east(x), FENCE, 2);
                Waterlogging.setLiquid(world, at(11).east(x), LAVA, 2);
            }
        });
        then(300, "liquids: lava burns its block", world -> {
            int gone = 0;
            for (int x = 0; x < 9; x++) {
                gone += LiquidStates.isLava(LiquidStates.of(world.getBlockState(at(11).east(x)))) ? 1 : 0;
            }
            check("liquids: lava burns wooden fences away and stays", gone > 0, gone + " of 9");
        });
    }
}
