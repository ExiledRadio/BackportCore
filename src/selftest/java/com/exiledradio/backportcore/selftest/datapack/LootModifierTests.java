package com.exiledradio.backportcore.selftest.datapack;

import com.exiledradio.backportcore.loot.ItemMatch;
import com.exiledradio.backportcore.loot.LootModifiers;
import com.exiledradio.backportcore.loot.ModernConditions;
import com.exiledradio.backportcore.selftest.SelfTestMod;
import com.exiledradio.backportcore.selftest.entity.PoseTests;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.loot.LootContext;
import net.minecraft.world.storage.loot.LootTableList;
import net.minecraft.world.storage.loot.RandomValueRange;
import net.minecraft.world.storage.loot.conditions.LootCondition;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Core 1.6.0's loot modifiers ({@code loot/}): a chest table, a mob kill (through its table and through the drop
 * event), block breaks with and without the matching tool, fishing, the data files in
 * {@code data/bcst_data/loot_modifiers/} and a pack in {@code config/backportcore/loot_modifiers/}.
 */
public final class LootModifierTests {

    private static final BlockPos AT = new BlockPos(1600, 200, -1600);

    private LootModifierTests() {
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation("bcst_data", path);
    }

    public static void schedule() {
        then(1, "loot modifiers: setup", world -> {
            // Code modifiers. They run before the data files.
            LootModifiers.register(new ResourceLocation(SelfTestMod.MOD_ID, "zombie_star"), LootTableList.ENTITIES_ZOMBIE,
                    LootModifiers.addItem(new ItemStack(Items.NETHER_STAR)));
            // Two rotten flesh for the data file's replace_item to turn into emeralds.
            LootModifiers.register(new ResourceLocation(SelfTestMod.MOD_ID, "zombie_flesh"), LootTableList.ENTITIES_ZOMBIE,
                    LootModifiers.addItem(new ItemStack(Items.ROTTEN_FLESH, 2)));
            LootModifiers.register(new ResourceLocation(SelfTestMod.MOD_ID, "stone_triple"), new ResourceLocation("minecraft", "blocks/stone"),
                    LootModifiers.multiplyCount(ItemMatch.of(Item.getItemFromBlock(Blocks.COBBLESTONE)), 3.0F));
            LootModifiers.register(new ResourceLocation(SelfTestMod.MOD_ID, "igloo_plus_dungeon"), LootTableList.CHESTS_IGLOO_CHEST,
                    LootModifiers.addTable(LootTableList.CHESTS_SIMPLE_DUNGEON, 1));
            LootModifiers.register(new ResourceLocation(SelfTestMod.MOD_ID, "rod_blaze"),
                    new LootCondition[] {new ModernConditions.TableId("minecraft:gameplay/fishing*")},
                    LootModifiers.addItem(new ItemStack(Items.BLAZE_ROD), new RandomValueRange(1), 1.0F));
            LootModifiers.reload();
            List<ResourceLocation> ids = LootModifiers.ids();
            check("loot modifiers: data files from the jar load", ids.contains(id("dungeon_egg")) && ids.contains(id("zombie_flesh"))
                    && ids.contains(id("stone_gold")), ids);
            check("loot modifiers: code ones run first", ids.indexOf(new ResourceLocation(SelfTestMod.MOD_ID, "zombie_star")) < ids.indexOf(id("dungeon_egg")), ids);
            check("loot modifiers: a switched-off file is left out", !ids.contains(id("switched_off")), ids);
            check("loot modifiers: an unknown type is reported", String.valueOf(LootModifiers.failed()).contains("bcst_data:unknown_type"),
                    LootModifiers.failed());
        });

        then(1, "loot modifiers: chest", world -> {
            BlockPos pos = AT;
            world.setBlockState(pos, Blocks.CHEST.getDefaultState());
            TileEntityChest chest = (TileEntityChest) world.getTileEntity(pos);
            chest.setLootTable(LootTableList.CHESTS_SIMPLE_DUNGEON, 1234L);
            List<ItemStack> got = new ArrayList<ItemStack>();
            for (int i = 0; i < chest.getSizeInventory(); i++) {
                ItemStack s = chest.getStackInSlot(i);
                if (!s.isEmpty()) {
                    got.add(s);
                }
            }
            check("loot modifiers: a dungeon chest gets two dragon eggs", count(got, Item.getItemFromBlock(Blocks.DRAGON_EGG), -1) == 2, got);
            check("loot modifiers: today's item name (red_wool) resolves", count(got, Item.getItemFromBlock(Blocks.WOOL),
                    EnumDyeColor.RED.getMetadata()) == 1, got);
            chest.clear();
            world.setBlockToAir(pos);

            List<ItemStack> igloo = world.getLootTableManager().getLootTableFromLocation(LootTableList.CHESTS_IGLOO_CHEST)
                    .generateLootForPools(new Random(5), new LootContext.Builder(world).build());
            check("loot modifiers: add_table adds the dungeon's loot unmodified (no eggs)",
                    count(igloo, Items.GOLDEN_APPLE, -1) >= 1 && count(igloo, Item.getItemFromBlock(Blocks.DRAGON_EGG), -1) == 0, igloo);
        });

        then(1, "loot modifiers: mob kill", world -> {
            EntityPlayerMP player = PoseTests.player(world, "loot");
            player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            List<ItemStack> drops = kill(world, AT.add(8, 0, 0), null, player);
            check("loot modifiers: a zombie killed through its table drops the code's nether star", count(drops, Items.NETHER_STAR, -1) == 1, drops);
            check("loot modifiers: its rotten flesh became emeralds", count(drops, Items.ROTTEN_FLESH, -1) == 0
                    && count(drops, Items.EMERALD, -1) >= 2, drops);

            List<ItemStack> noTable = kill(world, AT.add(12, 0, 0), "bcst_data:entities/missing", player);
            check("loot modifiers: a zombie without its table still gets the star (drop event)",
                    count(noTable, Items.NETHER_STAR, -1) == 1 && count(noTable, Items.EMERALD, -1) == 2, noTable);
        });

        then(1, "loot modifiers: block break", world -> {
            FakePlayer player = FakePlayerFactory.getMinecraft(world);
            player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.GOLDEN_PICKAXE));
            List<ItemStack> gold = breakBlock(world, AT.add(0, 0, 8), Blocks.STONE.getDefaultState(), player);
            check("loot modifiers: stone broken with a golden pickaxe gives three gold", count(gold, Items.GOLD_INGOT, -1) == 3
                    && count(gold, Item.getItemFromBlock(Blocks.COBBLESTONE), -1) == 0, gold);

            player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.WOODEN_PICKAXE));
            List<ItemStack> cobble = breakBlock(world, AT.add(0, 0, 10), Blocks.STONE.getDefaultState(), player);
            check("loot modifiers: with a wooden pickaxe, match_tool fails and the code's tripling stays",
                    count(cobble, Item.getItemFromBlock(Blocks.COBBLESTONE), -1) == 3 && count(cobble, Items.GOLD_INGOT, -1) == 0, cobble);
        });

        then(1, "loot modifiers: fishing", world -> {
            FakePlayer player = FakePlayerFactory.getMinecraft(world);
            player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.FISHING_ROD));
            player.setPosition(AT.getX(), AT.getY(), AT.getZ());
            EntityFishHook hook = new EntityFishHook(world, player);
            player.fishEntity = null;
            int blaze = 0;
            for (int i = 0; i < 5; i++) {
                List<ItemStack> fish = world.getLootTableManager().getLootTableFromLocation(LootTableList.GAMEPLAY_FISHING)
                        .generateLootForPools(new Random(i), new LootContext.Builder(world).withPlayer(player).withLootedEntity(hook).build());
                blaze += count(fish, Items.BLAZE_ROD, -1);
            }
            check("loot modifiers: each catch gets one blaze rod (its nested fish/junk/treasure table adds none)", blaze == 5, blaze);
        });

        then(1, "loot modifiers: drop-in pack", world -> {
            File pack = new File(LootModifiers.dropInFolder(), "bcst_pack");
            File sand = new File(pack, "data/bcst_dropin/loot_modifiers/no_sand.json");
            File off = new File(pack, "data/bcst_data/loot_modifiers/dungeon_wool.json");
            sand.getParentFile().mkdirs();
            off.getParentFile().mkdirs();
            Files.write(sand.toPath(), ("{\"type\": \"backportcore:remove_item\", \"conditions\": [{\"condition\": "
                    + "\"minecraft:block_state_property\", \"block\": \"minecraft:sand\", \"properties\": {\"variant\": \"sand\"}}],"
                    + " \"match\": \"minecraft:sand\"}").getBytes(StandardCharsets.UTF_8));
            Files.write(off.toPath(), "{\"enabled\": false, \"type\": \"backportcore:none\"}".getBytes(StandardCharsets.UTF_8));
            try {
                LootModifiers.reload();
                List<ResourceLocation> ids = LootModifiers.ids();
                check("loot modifiers: a pack's file loads", ids.contains(new ResourceLocation("bcst_dropin", "no_sand")), ids);
                check("loot modifiers: a pack's file switches off the jar's file of its id", !ids.contains(id("dungeon_wool")), ids);
                FakePlayer player = FakePlayerFactory.getMinecraft(world);
                player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.IRON_SHOVEL));
                List<ItemStack> sandDrops = breakBlock(world, AT.add(0, 0, 12), Blocks.SAND.getDefaultState(), player);
                check("loot modifiers: sand drops nothing (block_state_property matched)", sandDrops.isEmpty(), sandDrops);
                List<ItemStack> redSand = breakBlock(world, AT.add(0, 0, 14), Blocks.SAND.getStateFromMeta(1), player);
                check("loot modifiers: red sand still drops (its variant differs)", count(redSand, Item.getItemFromBlock(Blocks.SAND), 1) == 1, redSand);
            } finally {
                deleteTree(pack);
                LootModifiers.reload();
            }
            check("loot modifiers: removing the pack brings the jar's file back", LootModifiers.ids().contains(id("dungeon_wool")));
        });

        then(1, "loot modifiers: cleanup", world -> {
            for (String n : new String[] {"zombie_star", "zombie_flesh", "stone_triple", "igloo_plus_dungeon", "rod_blaze"}) {
                LootModifiers.unregister(new ResourceLocation(SelfTestMod.MOD_ID, n));
            }
            check("loot modifiers: code ones unregister", !LootModifiers.ids().contains(new ResourceLocation(SelfTestMod.MOD_ID, "zombie_star")));
        });
    }

    private static int count(List<ItemStack> stacks, Item item, int meta) {
        int n = 0;
        for (ItemStack s : stacks) {
            if (s.getItem() == item && (meta < 0 || s.getMetadata() == meta)) {
                n += s.getCount();
            }
        }
        return n;
    }

    /** Kills an adult zombie by the player and collects what it dropped. */
    private static List<ItemStack> kill(WorldServer world, BlockPos pos, String deathTable, EntityPlayerMP player) {
        world.setBlockState(pos.down(), Blocks.STONE.getDefaultState());
        EntityZombie zombie = new EntityZombie(world);
        zombie.setChild(false);
        zombie.setLocationAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        if (deathTable != null) {
            NBTTagCompound tag = new NBTTagCompound();
            zombie.writeEntityToNBT(tag);
            tag.setString("DeathLootTable", deathTable);
            zombie.readEntityFromNBT(tag);
        }
        world.spawnEntity(zombie);
        zombie.onDeath(DamageSource.causePlayerDamage(player));
        zombie.setDead();
        List<ItemStack> out = collect(world, pos);
        world.setBlockToAir(pos.down());
        return out;
    }

    /** Breaks the block as the player harvesting it and collects what it dropped. */
    private static List<ItemStack> breakBlock(WorldServer world, BlockPos pos, IBlockState state, FakePlayer player) {
        world.setBlockState(pos, state);
        IBlockState placed = world.getBlockState(pos);
        world.setBlockToAir(pos);
        placed.getBlock().harvestBlock(world, player, pos, placed, null, player.getHeldItemMainhand());
        return collect(world, pos);
    }

    private static List<ItemStack> collect(WorldServer world, BlockPos pos) {
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (EntityItem e : world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(pos).grow(2.0))) {
            if (e.isDead) {
                continue;
            }
            out.add(e.getItem());
            e.setDead();
        }
        return out;
    }

    private static void deleteTree(File f) {
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) {
                deleteTree(c);
            }
        }
        f.delete();
    }
}
