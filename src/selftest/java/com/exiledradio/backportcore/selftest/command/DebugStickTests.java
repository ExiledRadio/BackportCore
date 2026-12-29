package com.exiledradio.backportcore.selftest.command;

import com.exiledradio.backportcore.item.DebugStick;
import com.exiledradio.backportcore.item.ItemDebugStick;
import com.exiledradio.backportcore.selftest.structure.JigsawBlockTests;

import net.minecraft.block.BlockFurnace;
import net.minecraft.block.BlockOldLog;
import net.minecraft.block.BlockPlanks;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * 1.13's debug stick ({@code item.DebugStick}, moved from Update Aquatic Backport in Core 1.5.1): one stick registered,
 * operator-only, attacking selects a property per block type, using it steps the value, and only stored properties are
 * offered. A world's {@code updateaquaticbackport:debug_stick} becoming Core's is checked by loading a world saved with
 * Update Aquatic Backport 1.3.0 (the release check).
 */
public final class DebugStickTests {

    private DebugStickTests() {
    }

    private static BlockPos base(WorldServer world) {
        BlockPos spawn = world.getSpawnPoint();
        return new BlockPos(spawn.getX() + 96, 170, spawn.getZ() - 96);
    }

    private static void attack(JigsawBlockTests.Player player, BlockPos pos) {
        PlayerInteractEvent.LeftClickBlock event = new PlayerInteractEvent.LeftClickBlock(player, pos, EnumFacing.UP, new Vec3d(pos));
        MinecraftForge.EVENT_BUS.post(event);
        check("debug stick: an attack with it is cancelled (nothing breaks)", event.isCanceled());
    }

    private static void use(JigsawBlockTests.Player player, WorldServer world, BlockPos pos) {
        player.getHeldItemMainhand().onItemUse(player, world, pos, EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 1.0F, 0.5F);
    }

    public static void schedule() {
        then(1, "debug stick", world -> {
            Item legacy = ForgeRegistries.ITEMS.getValue(DebugStick.LEGACY_ID);
            boolean legacyRegistered = legacy != null && DebugStick.LEGACY_ID.equals(legacy.getRegistryName());
            ItemDebugStick stick = DebugStick.coreItem();
            if (stick == null) {
                check("debug stick: Core registers none only beside an older Update Aquatic's", legacyRegistered && DebugStick.item() == legacy);
                return;
            }
            check("debug stick: one registered, Core's", !legacyRegistered && ForgeRegistries.ITEMS.getValue(DebugStick.ID) == stick
                    && DebugStick.item() == stick, legacy);
            check("debug stick: in no 1.12.2 tab, stacks to 1", stick.getCreativeTab() == null && stick.getItemStackLimit() == 1);
            check("debug stick: translation key", "item.backportcore.debug_stick".equals(stick.getTranslationKey()), stick.getTranslationKey());

            BlockPos p = base(world);
            world.getChunk(p);
            world.setBlockState(p, Blocks.FURNACE.getDefaultState().withProperty(BlockFurnace.FACING, EnumFacing.NORTH), 3);
            JigsawBlockTests.Player non = new JigsawBlockTests.Player(world, "[BCStickCreative]", false);
            JigsawBlockTests.Player op = new JigsawBlockTests.Player(world, "[BCStickOp]", true);

            non.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(stick));
            use(non, world, p);
            check("debug stick: a player who may not use command blocks changes nothing",
                    world.getBlockState(p).getValue(BlockFurnace.FACING) == EnumFacing.NORTH);

            ItemStack held = new ItemStack(stick);
            op.setHeldItem(EnumHand.MAIN_HAND, held);
            attack(op, p);
            NBTTagCompound tag = held.getSubCompound("DebugProperty");
            check("debug stick: attacking selects the property", tag != null && "facing".equals(tag.getString("minecraft:furnace")), tag);
            use(op, world, p);
            check("debug stick: using it cycles north -> south", world.getBlockState(p).getValue(BlockFurnace.FACING) == EnumFacing.SOUTH,
                    world.getBlockState(p));
            op.setSneaking(true);
            use(op, world, p);
            op.setSneaking(false);
            check("debug stick: sneaking cycles back", world.getBlockState(p).getValue(BlockFurnace.FACING) == EnumFacing.NORTH,
                    world.getBlockState(p));

            BlockPos log = p.east(3);
            world.setBlockState(log, Blocks.LOG.getDefaultState(), 3);
            attack(op, log);
            attack(op, log);
            check("debug stick: two attacks select the second property", "variant".equals(held.getSubCompound("DebugProperty").getString("minecraft:log")),
                    held.getSubCompound("DebugProperty"));
            use(op, world, log);
            check("debug stick: using it steps that one, oak -> spruce",
                    world.getBlockState(log).getValue(BlockOldLog.VARIANT) == BlockPlanks.EnumType.SPRUCE, world.getBlockState(log));
            check("debug stick: each block type keeps its own selection", "facing".equals(held.getSubCompound("DebugProperty").getString("minecraft:furnace")));

            // /give through the server's own command, by an operator.
            JigsawBlockTests.Player giver = new JigsawBlockTests.Player(world, "[BCStickGive]", true);
            int given = world.getMinecraftServer().getCommandManager().executeCommand(giver, "give @s backportcore:debug_stick");
            check("debug stick: /give backportcore:debug_stick works", given == 1 && giver.inventory.hasItemStack(new ItemStack(stick)), given);

            check("debug stick: a fence's connections are not stored, so none are offered",
                    ItemDebugStick.storedProperties(Blocks.OAK_FENCE.getDefaultState()).isEmpty());
            check("debug stick: a lever's two properties are both stored", ItemDebugStick.storedProperties(Blocks.LEVER.getDefaultState()).size() == 2);
            world.setBlockToAir(log);
            world.setBlockToAir(p);
        });
    }
}
