package com.exiledradio.backportcore.selftest.structure;

import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.block.BlockJigsaw;
import com.exiledradio.backportcore.block.CoreBlocks;
import com.exiledradio.backportcore.block.FrontAndTop;
import com.exiledradio.backportcore.block.TileEntityJigsaw;
import com.exiledradio.backportcore.selftest.SelfTestMod;
import com.exiledradio.backportcore.structure.ModernExport;
import com.exiledradio.backportcore.structure.ModernIds;
import com.exiledradio.backportcore.structure.ModernTemplate;
import com.exiledradio.backportcore.structure.TemplateBlock;
import com.exiledradio.backportcore.structure.TemplatePlacement;
import com.exiledradio.backportcore.supply.SuppliedBlocks;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.BlockSkull;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.BlockStandingSign;
import net.minecraft.block.BlockWallSign;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.init.Blocks;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.init.PotionTypes;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.potion.PotionUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityBanner;
import net.minecraft.tileentity.TileEntityBed;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityFlowerPot;
import net.minecraft.tileentity.TileEntityNote;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.tileentity.TileEntitySkull;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Mirror;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.structure.template.Template;
import net.minecraft.world.gen.structure.template.TemplateManager;
import net.minecraftforge.common.util.Constants;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Today's copy of a saved structure ({@code structure/ModernExport}, patch P98): a 1.12.2 structure block's save of
 * chests (loot and items), a sign, stairs in every facing and half, slabs, a jigsaw, deepslate and copper (Core's
 * supplied copies), a door, a tall flower, a fence, a bed, a potted flower, a skull, a banner, a note block and three
 * entities, checked in today's format block by block; Core reading the copy back to the same blocks; the 1.12.2 file
 * untouched; the config switch and {@code /backportcore export-structure}. Then two of 26.3's own village houses placed
 * by Core and saved again, compared with the originals. The copy's files are left in
 * {@code <world>/generated/minecraft/structure/} for the real-game check (docs/PORTING_STRUCTURES.md).
 */
public final class StructureExportTests {

    // cobbled_deepslate: what supplied deepslate drops (SuppliedTests checks it once deepslate is there).
    private static final String[] SUPPLIED = {"deepslate", "cobbled_deepslate", "copper_block", "cut_copper_stairs", "cut_copper_slab"};

    private StructureExportTests() {
    }

    /** Before the registry events: the supplied copies this test builds with, as a game whose structures named them. */
    public static void preInit() {
        File f = SuppliedBlocks.listFile();
        try {
            List<String> have = f.isFile() ? Files.readAllLines(f.toPath()) : new ArrayList<String>();
            f.getParentFile().mkdirs();
            try (PrintWriter w = new PrintWriter(new java.io.FileWriter(f, true))) {
                for (String name : SUPPLIED) {
                    if (!have.contains(name)) {
                        w.println(name);
                    }
                }
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static BlockPos base(WorldServer world) {
        BlockPos spawn = world.getSpawnPoint();
        return new BlockPos(spawn.getX() + 112, 180, spawn.getZ() - 112);
    }

    private static boolean save(WorldServer world, String name, BlockPos origin, BlockPos size, boolean entities) {
        MinecraftServer server = world.getMinecraftServer();
        TemplateManager manager = world.getStructureTemplateManager();
        ResourceLocation id = new ResourceLocation(name);
        Template t = manager.getTemplate(server, id);
        t.takeBlocksFromWorld(world, origin, size, entities, Blocks.STRUCTURE_VOID);
        t.setAuthor("selftest");
        return manager.writeTemplate(server, id);
    }

    private static File root(WorldServer world) {
        return world.getSaveHandler().getWorldDirectory();
    }

    private static NBTTagCompound read(File f) throws Exception {
        try (InputStream in = new FileInputStream(f)) {
            return CompressedStreamTools.readCompressed(in);
        }
    }

    /** Position to {name[props], nbt} of a structure file's first palette. */
    private static Map<BlockPos, Object[]> blocks(NBTTagCompound root) {
        NBTTagList palette = root.getTagList("palette", Constants.NBT.TAG_COMPOUND);
        if (palette.tagCount() == 0 && root.hasKey("palettes")) {
            palette = (NBTTagList) root.getTagList("palettes", Constants.NBT.TAG_LIST).get(0);
        }
        List<String> states = new ArrayList<String>();
        for (int i = 0; i < palette.tagCount(); i++) {
            NBTTagCompound e = palette.getCompoundTagAt(i);
            Map<String, String> props = new TreeMap<String, String>();
            NBTTagCompound p = e.hasKey("properties") ? e.getCompoundTag("properties") : e.getCompoundTag("Properties");
            for (String k : p.getKeySet()) {
                props.put(k, p.getString(k));
            }
            states.add((e.hasKey("id") ? e.getString("id") : e.getString("Name")) + (props.isEmpty() ? "" : props.toString().replace('{', '[').replace('}', ']').replace(" ", "")));
        }
        Map<BlockPos, Object[]> out = new HashMap<BlockPos, Object[]>();
        NBTTagList blocks = root.getTagList("blocks", Constants.NBT.TAG_COMPOUND);
        for (int i = 0; i < blocks.tagCount(); i++) {
            NBTTagCompound b = blocks.getCompoundTagAt(i);
            NBTTagList pos = b.getTagList("pos", Constants.NBT.TAG_INT);
            out.put(new BlockPos(pos.getIntAt(0), pos.getIntAt(1), pos.getIntAt(2)),
                    new Object[] {states.get(b.getInteger("state")), b.hasKey("nbt") ? b.getCompoundTag("nbt") : null});
        }
        return out;
    }

    private static String state(Map<BlockPos, Object[]> blocks, int x, int y, int z) {
        Object[] b = blocks.get(new BlockPos(x, y, z));
        return b == null ? null : (String) b[0];
    }

    private static NBTTagCompound nbt(Map<BlockPos, Object[]> blocks, int x, int y, int z) {
        Object[] b = blocks.get(new BlockPos(x, y, z));
        return b == null || b[1] == null ? new NBTTagCompound() : (NBTTagCompound) b[1];
    }

    private static void clear(WorldServer world, BlockPos from, BlockPos to) {
        for (BlockPos p : BlockPos.getAllInBox(from, to)) {
            world.setBlockState(p, Blocks.AIR.getDefaultState(), 2);
        }
        for (net.minecraft.entity.Entity e : world.getEntitiesWithinAABB(net.minecraft.entity.Entity.class, new AxisAlignedBB(from, to.add(1, 1, 1)))) {
            if (!(e instanceof net.minecraft.entity.player.EntityPlayer)) {
                e.setDead();
            }
        }
    }

    public static void schedule() {
        then(1, "structexport: build", StructureExportTests::build);
        then(5, "structexport: save and check", StructureExportTests::saved);
        then(1, "structexport: switch and command", StructureExportTests::command);
        then(1, "structexport: today's files through Core", StructureExportTests::modernRoundTrip);
    }

    private static void build(WorldServer world) {
        BlockPos o = base(world);
        clear(world, o.add(-1, -1, -1), o.add(9, 3, 9));
        // z=0: stairs a block apart, four facings bottom (y=0) and top (y=1); x=8: two fences. z=2, x=5,6: an outer corner.
        EnumFacing[] facings = {EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST};
        for (int i = 0; i < 4; i++) {
            world.setBlockState(o.add(2 * i, 0, 0), Blocks.OAK_STAIRS.getDefaultState().withProperty(BlockStairs.FACING, facings[i]), 2);
            world.setBlockState(o.add(2 * i, 1, 0), Blocks.OAK_STAIRS.getDefaultState().withProperty(BlockStairs.FACING, facings[i])
                    .withProperty(BlockStairs.HALF, BlockStairs.EnumHalf.TOP), 2);
        }
        world.setBlockState(o.add(5, 0, 2), Blocks.STONE_BRICK_STAIRS.getDefaultState().withProperty(BlockStairs.FACING, EnumFacing.EAST), 2);
        world.setBlockState(o.add(6, 0, 2), Blocks.STONE_BRICK_STAIRS.getDefaultState().withProperty(BlockStairs.FACING, EnumFacing.NORTH), 2);
        world.setBlockState(o.add(8, 0, 0), Blocks.OAK_FENCE.getDefaultState(), 2);
        world.setBlockState(o.add(8, 0, 1), Blocks.OAK_FENCE.getDefaultState(), 2);
        // z=2: slabs (stone bottom, stone top, double stone, oak top).
        world.setBlockState(o.add(0, 0, 2), Blocks.STONE_SLAB.getDefaultState(), 2);
        world.setBlockState(o.add(1, 0, 2), Blocks.STONE_SLAB.getStateFromMeta(8), 2);
        world.setBlockState(o.add(2, 0, 2), Blocks.DOUBLE_STONE_SLAB.getDefaultState(), 2);
        world.setBlockState(o.add(3, 0, 2), Blocks.WOODEN_SLAB.getStateFromMeta(8), 2);
        // z=3: a loot chest, a chest of items, a sign, a jigsaw.
        world.setBlockState(o.add(0, 0, 3), Blocks.CHEST.getDefaultState(), 2);
        ((TileEntityChest) world.getTileEntity(o.add(0, 0, 3))).setLootTable(new ResourceLocation("minecraft:chests/simple_dungeon"), 42L);
        world.setBlockState(o.add(2, 0, 3), Blocks.CHEST.getDefaultState(), 2);
        TileEntityChest chest = (TileEntityChest) world.getTileEntity(o.add(2, 0, 3));
        chest.setInventorySlotContents(0, new ItemStack(Blocks.WOOL, 3, EnumDyeColor.RED.getMetadata()));
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.setItemDamage(10);
        sword.addEnchantment(Enchantments.SHARPNESS, 5);
        sword.setStackDisplayName("Blade");
        chest.setInventorySlotContents(1, sword);
        chest.setInventorySlotContents(2, PotionUtils.addPotionToItemStack(new ItemStack(Items.POTIONITEM), PotionTypes.STRONG_HEALING));
        chest.setInventorySlotContents(3, new ItemStack(Items.DYE, 7, EnumDyeColor.BLUE.getDyeDamage()));
        world.setBlockState(o.add(4, 0, 3), Blocks.STANDING_SIGN.getDefaultState().withProperty(BlockStandingSign.ROTATION, 4), 2);
        TileEntitySign sign = (TileEntitySign) world.getTileEntity(o.add(4, 0, 3));
        sign.signText[0] = new TextComponentString("Hello");
        TextComponentString world2 = new TextComponentString("World");
        world2.getStyle().setBold(true).setColor(TextFormatting.RED);
        sign.signText[1] = world2;
        sign.signText[2] = new TextComponentString("");
        sign.signText[3] = new TextComponentString("line 4");
        world.setBlockState(o.add(5, 0, 3), Blocks.WALL_SIGN.getDefaultState().withProperty(BlockWallSign.FACING, EnumFacing.SOUTH), 2);
        world.setBlockState(o.add(6, 0, 3), CoreBlocks.jigsaw.getDefaultState().withProperty(BlockJigsaw.ORIENTATION, FrontAndTop.EAST_UP), 2);
        TileEntityJigsaw jigsaw = (TileEntityJigsaw) world.getTileEntity(o.add(6, 0, 3));
        jigsaw.setName("bc:a");
        jigsaw.setTarget("bc:b");
        jigsaw.setPool("minecraft:empty");
        jigsaw.setFinalState("minecraft:planks[variant=birch]");
        jigsaw.setJoint(TileEntityJigsaw.Joint.ALIGNED);
        jigsaw.setPlacementPriority(2);
        jigsaw.setSelectionPriority(1);
        jigsaw.markDirty();
        // z=5: Core's supplied deepslate and copper.
        Block deepslate = SuppliedBlocks.block("deepslate");
        Block copper = SuppliedBlocks.block("copper_block");
        Block copperStairs = SuppliedBlocks.block("cut_copper_stairs");
        Block copperSlab = SuppliedBlocks.block("cut_copper_slab");
        Block copperDouble = SuppliedBlocks.block("cut_copper_double_slab");
        check("structexport: Core supplies deepslate and copper here", deepslate != null && copper != null && copperStairs != null
                && copperSlab != null && copperDouble != null, SuppliedBlocks.blocks().keySet());
        if (deepslate != null) {
            world.setBlockState(o.add(0, 0, 5), deepslate.getStateFromMeta(4), 2);
        }
        if (copper != null) {
            world.setBlockState(o.add(1, 0, 5), copper.getDefaultState(), 2);
        }
        if (copperStairs != null) {
            world.setBlockState(o.add(2, 0, 5), copperStairs.getDefaultState().withProperty(BlockStairs.FACING, EnumFacing.SOUTH), 2);
        }
        if (copperSlab != null) {
            world.setBlockState(o.add(3, 0, 5), copperSlab.getStateFromMeta(8), 2);
        }
        if (copperDouble != null) {
            world.setBlockState(o.add(4, 0, 5), copperDouble.getDefaultState(), 2);
        }
        // z=7: a door, a rose bush, a bed, a potted allium, a wither skull, a banner, a note block.
        IBlockState door = Blocks.OAK_DOOR.getDefaultState().withProperty(BlockDoor.FACING, EnumFacing.EAST);
        world.setBlockState(o.add(0, 0, 7), door.withProperty(BlockDoor.HALF, BlockDoor.EnumDoorHalf.LOWER), 2);
        world.setBlockState(o.add(0, 1, 7), door.withProperty(BlockDoor.HALF, BlockDoor.EnumDoorHalf.UPPER)
                .withProperty(BlockDoor.HINGE, BlockDoor.EnumHingePosition.RIGHT), 2);
        world.setBlockState(o.add(1, -1, 7), Blocks.GRASS.getDefaultState(), 2);
        world.setBlockState(o.add(1, 0, 7), Blocks.DOUBLE_PLANT.getDefaultState()
                .withProperty(BlockDoublePlant.VARIANT, BlockDoublePlant.EnumPlantType.ROSE), 2);
        world.setBlockState(o.add(1, 1, 7), Blocks.DOUBLE_PLANT.getDefaultState()
                .withProperty(BlockDoublePlant.HALF, BlockDoublePlant.EnumBlockHalf.UPPER), 2);
        IBlockState bed = Blocks.BED.getDefaultState().withProperty(net.minecraft.block.BlockBed.FACING, EnumFacing.SOUTH);
        world.setBlockState(o.add(2, 0, 7), bed.withProperty(net.minecraft.block.BlockBed.PART, net.minecraft.block.BlockBed.EnumPartType.FOOT), 2);
        world.setBlockState(o.add(2, 0, 8), bed.withProperty(net.minecraft.block.BlockBed.PART, net.minecraft.block.BlockBed.EnumPartType.HEAD), 2);
        for (int z = 7; z <= 8; z++) {
            TileEntity te = world.getTileEntity(o.add(2, 0, z));
            if (te instanceof TileEntityBed) {
                ((TileEntityBed) te).setColor(EnumDyeColor.BLUE);
            }
        }
        world.setBlockState(o.add(3, 0, 7), Blocks.FLOWER_POT.getDefaultState(), 2);
        ((TileEntityFlowerPot) world.getTileEntity(o.add(3, 0, 7))).setItemStack(new ItemStack(Blocks.RED_FLOWER, 1, 2));
        world.setBlockState(o.add(4, 0, 7), Blocks.SKULL.getDefaultState().withProperty(BlockSkull.FACING, EnumFacing.UP), 2);
        TileEntitySkull skull = (TileEntitySkull) world.getTileEntity(o.add(4, 0, 7));
        skull.setType(1);
        skull.setSkullRotation(6);
        world.setBlockState(o.add(5, 0, 7), Blocks.STANDING_BANNER.getDefaultState(), 2);
        NBTTagCompound banner = world.getTileEntity(o.add(5, 0, 7)).writeToNBT(new NBTTagCompound());
        banner.setInteger("Base", EnumDyeColor.LIME.getDyeDamage());
        NBTTagList patterns = new NBTTagList();
        NBTTagCompound stripe = new NBTTagCompound();
        stripe.setString("Pattern", "bs");
        stripe.setInteger("Color", EnumDyeColor.RED.getDyeDamage());
        patterns.appendTag(stripe);
        banner.setTag("Patterns", patterns);
        ((TileEntityBanner) world.getTileEntity(o.add(5, 0, 7))).readFromNBT(banner);
        world.setBlockState(o.add(6, 0, 7), Blocks.NOTEBLOCK.getDefaultState(), 2);
        ((TileEntityNote) world.getTileEntity(o.add(6, 0, 7))).note = 5;
        // Entities: an armor stand with a helmet, an item frame with an item, and a pig.
        // Support for what today's game would break on placement (a standing sign, a banner, a door over air).
        world.setBlockState(o.add(4, -1, 3), Blocks.STONE.getDefaultState(), 2);
        world.setBlockState(o.add(5, -1, 7), Blocks.STONE.getDefaultState(), 2);
        world.setBlockState(o.add(0, -1, 7), Blocks.STONE.getDefaultState(), 2);
        world.setBlockState(o.add(7, -1, 5), Blocks.STONE.getDefaultState(), 2);
        world.setBlockState(o.add(7, -1, 3), Blocks.STONE.getDefaultState(), 2);
        EntityArmorStand stand = new EntityArmorStand(world, o.getX() + 7.5, o.getY(), o.getZ() + 5.5);
        stand.setItemStackToSlot(EntityEquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        world.spawnEntity(stand);
        world.setBlockState(o.add(8, 0, 8), Blocks.STONE.getDefaultState(), 2);
        EntityItemFrame frame = new EntityItemFrame(world, o.add(8, 0, 7), EnumFacing.NORTH);
        frame.setDisplayedItem(new ItemStack(Items.COMPASS));
        world.spawnEntity(frame);
        EntityPig pig = new EntityPig(world);
        pig.setLocationAndAngles(o.getX() + 7.5, o.getY(), o.getZ() + 3.5, 0, 0);
        pig.setNoAI(true);
        world.spawnEntity(pig);
    }

    private static void saved(WorldServer world) throws Exception {
        BlockPos o = base(world);
        boolean was = CoreConfig.structure.exportModern;
        CoreConfig.structure.exportModern = true;
        File modern = ModernExport.modernFile(root(world), new ResourceLocation("bcse_all"));
        modern.delete();
        check("structexport: the structure block saves bcse_all", save(world, "bcse_all", o.add(0, -1, 0), new BlockPos(9, 3, 9), true), o);
        CoreConfig.structure.exportModern = was;

        File legacyFile = new File(new File(root(world), "structures"), "bcse_all.nbt");
        check("structexport: today's copy is written to generated/minecraft/structure/", modern.isFile(), modern);
        check("P98 applied (today's copy of a saved structure)", "applied".equals(com.exiledradio.backportcore.asm.Asm.state("P98")),
                com.exiledradio.backportcore.asm.Asm.state("P98"));
        if (!modern.isFile()) {
            return;
        }
        NBTTagCompound legacy = read(legacyFile);
        Template template = world.getStructureTemplateManager().get(world.getMinecraftServer(), new ResourceLocation("bcse_all"));
        check("structexport: the 1.12.2 file is 1.12.2's own save, unchanged", template != null
                && legacy.equals(template.writeToNBT(new NBTTagCompound())) && legacy.getInteger("DataVersion") == 1343, legacy.getInteger("DataVersion"));
        NBTTagCompound root = read(modern);
        check("structexport: DataVersion is 26.3's", root.getInteger("DataVersion") == ModernIds.dataVersion() && ModernIds.dataVersion() == 5023,
                root.getInteger("DataVersion"));
        check("structexport: no author, as today's game writes none", !root.hasKey("author"), root.getKeySet());

        // Every palette entry is one of today's block states, with every property it has.
        NBTTagList palette = root.getTagList("palette", Constants.NBT.TAG_COMPOUND);
        List<String> bad = new ArrayList<String>();
        for (int i = 0; i < palette.tagCount(); i++) {
            NBTTagCompound e = palette.getCompoundTagAt(i);
            Map<String, String> props = new TreeMap<String, String>();
            for (String k : e.getCompoundTag("properties").getKeySet()) {
                props.put(k, e.getCompoundTag("properties").getString(k));
            }
            String name = e.getString("id");
            if (e.hasKey("Name") || e.hasKey("Properties")) {
                bad.add("1.12.2 keys in " + e);
            }
            if (!ModernIds.hasBlock(name) || !ModernIds.normalize(name, props).equals(props)) {
                bad.add(name + props);
            }
        }
        check("structexport: every palette entry is a 26.3 block with all its properties", bad.isEmpty() && palette.tagCount() > 20, bad);

        Map<BlockPos, Object[]> b = blocks(root);
        String[] facings = {"north", "east", "south", "west"};
        boolean stairs = true;
        for (int i = 0; i < 4; i++) {
            stairs &= ("minecraft:oak_stairs[facing=" + facings[i] + ",half=bottom,shape=straight,waterlogged=false]").equals(state(b, 2 * i, 1, 0));
            stairs &= ("minecraft:oak_stairs[facing=" + facings[i] + ",half=top,shape=straight,waterlogged=false]").equals(state(b, 2 * i, 2, 0));
        }
        check("structexport: oak stairs in every facing and half", stairs, state(b, 0, 1, 0) + " " + state(b, 6, 2, 0));
        String corner = world.getBlockState(o.add(5, 0, 2)).getActualState(world, o.add(5, 0, 2)).getValue(BlockStairs.SHAPE).getName();
        check("structexport: a stair's shape is 1.12.2's own (" + corner + ")",
                ("minecraft:stone_brick_stairs[facing=east,half=bottom,shape=" + corner + ",waterlogged=false]").equals(state(b, 5, 1, 2))
                        && !"straight".equals(corner), state(b, 5, 1, 2));
        check("structexport: fences carry their sides", "minecraft:oak_fence[east=false,north=false,south=true,waterlogged=false,west=false]"
                .equals(state(b, 8, 1, 0)), state(b, 8, 1, 0));
        check("structexport: slabs: smooth stone bottom, top, double; oak top",
                "minecraft:smooth_stone_slab[type=bottom,waterlogged=false]".equals(state(b, 0, 1, 2))
                        && "minecraft:smooth_stone_slab[type=top,waterlogged=false]".equals(state(b, 1, 1, 2))
                        && "minecraft:smooth_stone_slab[type=double,waterlogged=false]".equals(state(b, 2, 1, 2))
                        && "minecraft:oak_slab[type=top,waterlogged=false]".equals(state(b, 3, 1, 2)),
                state(b, 0, 1, 2) + " " + state(b, 1, 1, 2) + " " + state(b, 2, 1, 2) + " " + state(b, 3, 1, 2));

        NBTTagCompound loot = nbt(b, 0, 1, 3);
        check("structexport: a loot chest keeps its table and seed, no position",
                "minecraft:chest".equals(loot.getString("id")) && "minecraft:chests/simple_dungeon".equals(loot.getString("LootTable"))
                        && loot.getLong("LootTableSeed") == 42L && !loot.hasKey("x") && state(b, 0, 1, 3).startsWith("minecraft:chest[facing="), loot);
        NBTTagList items = nbt(b, 2, 1, 3).getTagList("Items", Constants.NBT.TAG_COMPOUND);
        NBTTagCompound wool = items.getCompoundTagAt(0);
        NBTTagCompound blade = items.getCompoundTagAt(1);
        NBTTagCompound potion = items.getCompoundTagAt(2);
        NBTTagCompound lapis = items.getCompoundTagAt(3);
        check("structexport: chest items in today's ids and counts", items.tagCount() == 4 && "minecraft:red_wool".equals(wool.getString("id"))
                && wool.getTagId("count") == Constants.NBT.TAG_INT && wool.getInteger("count") == 3 && wool.getByte("Slot") == 0
                && !wool.hasKey("Count") && !wool.hasKey("Damage") && "minecraft:lapis_lazuli".equals(lapis.getString("id"))
                && lapis.getInteger("count") == 7, items);
        NBTTagCompound bc = blade.getCompoundTag("components");
        check("structexport: a sword's damage, enchantment and name as components", "minecraft:diamond_sword".equals(blade.getString("id"))
                && bc.getInteger("minecraft:damage") == 10 && bc.getCompoundTag("minecraft:enchantments").getInteger("minecraft:sharpness") == 5
                && "Blade".equals(bc.getString("minecraft:custom_name")) && !bc.hasKey("minecraft:custom_data"), blade);
        check("structexport: a potion's contents", "minecraft:potion".equals(potion.getString("id"))
                && "minecraft:strong_healing".equals(potion.getCompoundTag("components").getCompoundTag("minecraft:potion_contents").getString("potion")), potion);

        NBTTagCompound signTag = nbt(b, 4, 1, 3);
        NBTTagList lines = signTag.getCompoundTag("front_text").getTagList("messages", Constants.NBT.TAG_COMPOUND);
        NBTTagCompound line1 = lines.getCompoundTagAt(1);
        check("structexport: sign text in today's front_text, as NBT text",
                "minecraft:sign".equals(signTag.getString("id")) && lines.tagCount() == 4 && "Hello".equals(lines.getCompoundTagAt(0).getString("text"))
                        && "World".equals(line1.getString("text")) && line1.getBoolean("bold") && "red".equals(line1.getString("color"))
                        && "line 4".equals(lines.getCompoundTagAt(3).getString("text")) && signTag.hasKey("back_text") && signTag.hasKey("is_waxed")
                        && !signTag.hasKey("Text1") && "minecraft:oak_sign[rotation=4,waterlogged=false]".equals(state(b, 4, 1, 3)), signTag);
        check("structexport: a wall sign", "minecraft:oak_wall_sign[facing=south,waterlogged=false]".equals(state(b, 5, 1, 3)), state(b, 5, 1, 3));
        NBTTagCompound j = nbt(b, 6, 1, 3);
        check("structexport: a jigsaw in today's names", "minecraft:jigsaw[orientation=east_up]".equals(state(b, 6, 1, 3))
                && "minecraft:jigsaw".equals(j.getString("id")) && "bc:a".equals(j.getString("name")) && "bc:b".equals(j.getString("target"))
                && "minecraft:empty".equals(j.getString("pool")) && "minecraft:birch_planks".equals(j.getString("final_state"))
                && "aligned".equals(j.getString("joint")) && j.getInteger("placement_priority") == 2 && j.getInteger("selection_priority") == 1, j);

        check("structexport: Core's deepslate and copper as vanilla's", "minecraft:deepslate[axis=x]".equals(state(b, 0, 1, 5))
                && "minecraft:copper_block".equals(state(b, 1, 1, 5))
                && "minecraft:cut_copper_stairs[facing=south,half=bottom,shape=straight,waterlogged=false]".equals(state(b, 2, 1, 5))
                && "minecraft:cut_copper_slab[type=top,waterlogged=false]".equals(state(b, 3, 1, 5))
                && "minecraft:cut_copper_slab[type=double,waterlogged=false]".equals(state(b, 4, 1, 5)),
                state(b, 0, 1, 5) + " " + state(b, 1, 1, 5) + " " + state(b, 2, 1, 5) + " " + state(b, 3, 1, 5) + " " + state(b, 4, 1, 5));
        check("structexport: a door's halves both have facing and hinge",
                "minecraft:oak_door[facing=east,half=lower,hinge=right,open=false,powered=false]".equals(state(b, 0, 1, 7))
                        && "minecraft:oak_door[facing=east,half=upper,hinge=right,open=false,powered=false]".equals(state(b, 0, 2, 7)),
                state(b, 0, 1, 7) + " " + state(b, 0, 2, 7));
        check("structexport: a rose bush's upper half is a rose bush", "minecraft:rose_bush[half=lower]".equals(state(b, 1, 1, 7))
                && "minecraft:rose_bush[half=upper]".equals(state(b, 1, 2, 7)), state(b, 1, 1, 7) + " " + state(b, 1, 2, 7));
        check("structexport: a blue bed, no block entity", "minecraft:blue_bed[facing=south,occupied=false,part=foot]".equals(state(b, 2, 1, 7))
                && "minecraft:blue_bed[facing=south,occupied=false,part=head]".equals(state(b, 2, 1, 8))
                && b.get(new BlockPos(2, 1, 7))[1] == null, state(b, 2, 1, 7));
        check("structexport: a potted allium", "minecraft:potted_allium".equals(state(b, 3, 1, 7)) && b.get(new BlockPos(3, 1, 7))[1] == null,
                state(b, 3, 1, 7));
        check("structexport: a wither skeleton skull with its rotation", "minecraft:wither_skeleton_skull[powered=false,rotation=6]".equals(state(b, 4, 1, 7))
                && "minecraft:skull".equals(nbt(b, 4, 1, 7).getString("id")) && !nbt(b, 4, 1, 7).hasKey("SkullType"), state(b, 4, 1, 7));
        NBTTagCompound bannerTag = nbt(b, 5, 1, 7);
        NBTTagCompound layer = bannerTag.getTagList("patterns", Constants.NBT.TAG_COMPOUND).getCompoundTagAt(0);
        check("structexport: a lime banner with a red bottom stripe", "minecraft:lime_banner[rotation=0]".equals(state(b, 5, 1, 7))
                && "minecraft:stripe_bottom".equals(layer.getString("pattern")) && "red".equals(layer.getString("color")) && !bannerTag.hasKey("Base"),
                state(b, 5, 1, 7) + " " + bannerTag);
        check("structexport: a note block's note", "minecraft:note_block[instrument=harp,note=5,powered=false]".equals(state(b, 6, 1, 7))
                && b.get(new BlockPos(6, 1, 7))[1] == null, state(b, 6, 1, 7));
        check("structexport: water stays water, grass is grass_block", "minecraft:grass_block[snowy=false]".equals(state(b, 1, 0, 7)), state(b, 1, 0, 7));

        NBTTagList entities = root.getTagList("entities", Constants.NBT.TAG_COMPOUND);
        Map<String, NBTTagCompound> byId = new HashMap<String, NBTTagCompound>();
        for (int i = 0; i < entities.tagCount(); i++) {
            NBTTagCompound e = entities.getCompoundTagAt(i).getCompoundTag("nbt");
            byId.put(e.getString("id"), e);
        }
        NBTTagCompound standTag = byId.get("minecraft:armor_stand");
        NBTTagCompound frameTag = byId.get("minecraft:item_frame");
        check("structexport: entities: an armor stand's helmet in equipment, a frame's item and facing, a pig with a UUID",
                entities.tagCount() == 3 && standTag != null && "minecraft:iron_helmet".equals(standTag.getCompoundTag("equipment").getCompoundTag("head").getString("id"))
                        && !standTag.hasKey("ArmorItems") && frameTag != null && "minecraft:compass".equals(frameTag.getCompoundTag("Item").getString("id"))
                        && frameTag.getByte("Facing") == 2 && frameTag.hasKey("block_pos") && byId.containsKey("minecraft:pig")
                        && byId.get("minecraft:pig").getIntArray("UUID").length == 4 && !byId.get("minecraft:pig").hasKey("UUIDMost"), byId.keySet());

        ModernExport.Result again = ModernExport.convert(legacy);
        check("structexport: nothing to note for this structure", again.notes.isEmpty(), again.notes);

        // Core reads the copy back: the same 1.12.2 block (and metadata) at every position.
        ModernTemplate t = ModernTemplate.read(new ResourceLocation("bcse_all"), root);
        List<String> differ = new ArrayList<String>();
        t.forEachBlock(0, (pos, block) -> {
            IBlockState want = world.getBlockState(o.add(0, -1, 0).add(pos));
            IBlockState have = block.state();
            if (!same(want, have)) {
                differ.add(pos + " " + want + " -> " + have);
            }
        });
        check("structexport: Core reads today's copy back to the same blocks", differ.isEmpty() && t.unresolvedBlocks().isEmpty()
                && t.jigsaws().size() == 1 && "minecraft:birch_planks".equals(t.jigsaws().get(0).finalState), differ + " " + t.unresolvedBlocks());
        // Placed by Core: the chest's items, the sign's text, the bed's color come back too.
        BlockPos p = o.add(0, -1, 20);
        clear(world, p.add(-1, -1, -1), p.add(9, 3, 9));
        t.place(world, p, TemplatePlacement.of(Rotation.NONE, Mirror.NONE));
        TileEntity c2 = world.getTileEntity(p.add(2, 1, 3));
        ItemStack s0 = c2 instanceof TileEntityChest ? ((TileEntityChest) c2).getStackInSlot(0) : ItemStack.EMPTY;
        ItemStack s1 = c2 instanceof TileEntityChest ? ((TileEntityChest) c2).getStackInSlot(1) : ItemStack.EMPTY;
        check("structexport: placed by Core, the chest holds red wool x3 and the named, damaged, enchanted sword",
                s0.getItem() == net.minecraft.item.Item.getItemFromBlock(Blocks.WOOL) && s0.getMetadata() == EnumDyeColor.RED.getMetadata() && s0.getCount() == 3
                        && s1.getItem() == Items.DIAMOND_SWORD && s1.getItemDamage() == 10 && "Blade".equals(s1.getDisplayName())
                        && net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(Enchantments.SHARPNESS, s1) == 5, s0 + " " + s1);
        TileEntity s2 = world.getTileEntity(p.add(4, 1, 3));
        check("structexport: placed by Core, the sign reads Hello / World", s2 instanceof TileEntitySign
                && "Hello".equals(((TileEntitySign) s2).signText[0].getUnformattedText())
                && "World".equals(((TileEntitySign) s2).signText[1].getUnformattedText())
                && ((TileEntitySign) s2).signText[1].getStyle().getBold(), s2);
        TileEntity bedTe = world.getTileEntity(p.add(2, 1, 7));
        check("structexport: placed by Core, the bed is blue", bedTe instanceof TileEntityBed && ((TileEntityBed) bedTe).getColor() == EnumDyeColor.BLUE, bedTe);
    }

    private static void command(WorldServer world) throws Exception {
        BlockPos o = base(world);
        MinecraftServer server = world.getMinecraftServer();
        boolean was = CoreConfig.structure.exportModern;
        CoreConfig.structure.exportModern = false;
        File off = ModernExport.modernFile(root(world), new ResourceLocation("bcse_off"));
        off.delete();
        save(world, "bcse_off", o, new BlockPos(4, 2, 1), false);
        check("structexport: switched off, no copy is written", !off.exists() && new File(new File(root(world), "structures"), "bcse_off.nbt").isFile(), off);
        CoreConfig.structure.exportModern = was;

        server.getCommandManager().executeCommand(server, "backportcore export-structure bcse_off");
        check("structexport: /backportcore export-structure writes it", off.isFile(), off);
        File all = ModernExport.modernFile(root(world), new ResourceLocation("bcse_all"));
        byte[] before = Files.readAllBytes(all.toPath());
        all.delete();
        server.getCommandManager().executeCommand(server, "backportcore export-structure *");
        check("structexport: /backportcore export-structure * converts every saved file, the same as the save did", all.isFile()
                && read(all).equals(CompressedStreamTools.readCompressed(new java.io.ByteArrayInputStream(before))), all);
        File named = ModernExport.modernFile(root(world), new ResourceLocation("bcse", "bcse_off"));
        server.getCommandManager().executeCommand(server, "backportcore export-structure bcse:bcse_off");
        check("structexport: a namespace picks the folder", named.isFile(), named);
    }

    /**
     * 26.3's own village houses: read by Core, placed in 1.12.2, saved by the structure block, compared with the original
     * position by position. What may differ is listed in docs/PORTING_STRUCTURES.md ("Saving for today's game").
     */
    private static void modernRoundTrip(WorldServer world) throws Exception {
        BlockPos o = base(world).add(0, -20, 40);
        for (String house : new String[] {"plains_small_house_1", "plains_library_1"}) {
            ResourceLocation id = new ResourceLocation(SelfTestMod.MOD_ID, "export/" + house);
            NBTTagCompound original;
            try (InputStream in = StructureExportTests.class.getResourceAsStream("/assets/" + SelfTestMod.MOD_ID + "/structures/export/" + house + ".nbt")) {
                original = CompressedStreamTools.readCompressed(in);
            }
            ModernTemplate t = ModernTemplate.load(id);
            BlockPos size = t.size();
            clear(world, o.add(-1, -1, -1), o.add(size.getX() + 1, size.getY() + 1, size.getZ() + 1));
            t.place(world, o, TemplatePlacement.of(Rotation.NONE, Mirror.NONE).keepJigsaws(true));
            CoreConfig.structure.exportModern = true;
            save(world, "bcse_" + house, o, size, false);
            NBTTagCompound copy = read(ModernExport.modernFile(root(world), new ResourceLocation("bcse_" + house)));
            Map<BlockPos, Object[]> a = blocks(original);
            Map<BlockPos, Object[]> b = blocks(copy);
            int same = 0;
            Map<String, Integer> differences = new TreeMap<String, Integer>();
            for (Map.Entry<BlockPos, Object[]> e : a.entrySet()) {
                Object[] there = b.get(e.getKey());
                String want = (String) e.getValue()[0];
                String have = there == null ? "(nothing)" : (String) there[0];
                if (want.equals(have)) {
                    same++;
                } else {
                    String key = want + " -> " + have;
                    differences.put(key, differences.containsKey(key) ? differences.get(key) + 1 : 1);
                }
            }
            int tilesSame = 0;
            int tiles = 0;
            List<String> tileDiffs = new ArrayList<String>();
            for (Map.Entry<BlockPos, Object[]> e : a.entrySet()) {
                String name = (String) e.getValue()[0];
                if (e.getValue()[1] == null || t.unresolvedBlocks().contains(name.indexOf('[') < 0 ? name : name.substring(0, name.indexOf('[')))) {
                    continue;
                }
                tiles++;
                NBTTagCompound want = ((NBTTagCompound) e.getValue()[1]).copy();
                // Mojang's shipped files leave out a jigsaw's priorities when 0; today's saveAdditional always writes them.
                if ("minecraft:jigsaw".equals(want.getString("id"))) {
                    for (String key : new String[] {"placement_priority", "selection_priority"}) {
                        if (!want.hasKey(key)) {
                            want.setInteger(key, 0);
                        }
                    }
                }
                Object[] there = b.get(e.getKey());
                NBTTagCompound have = there == null ? null : (NBTTagCompound) there[1];
                if (want.equals(have)) {
                    tilesSame++;
                } else {
                    tileDiffs.add(e.getKey() + " " + want + " -> " + have);
                }
            }
            com.exiledradio.backportcore.BackportCore.LOGGER.info("SELFTEST structexport {}: {} of {} blocks the same, {} of {} block entities; differences: {}",
                    house, same, a.size(), tilesSame, tiles, differences);
            check("structexport: " + house + " (26.3) through Core and back: every position, the same size", b.keySet().equals(a.keySet())
                    && copy.getTagList("size", 3).equals(original.getTagList("size", 3)), a.size() + " vs " + b.size());
            check("structexport: " + house + ": block entities come back the same", tilesSame == tiles && tiles > 0, tilesSame + "/" + tiles + " " + tileDiffs);
            check("structexport: " + house + ": blocks the same but the documented differences", knownOnly(differences, t.unresolvedBlocks()), differences + " unresolved " + t.unresolvedBlocks());
            o = o.add(0, 0, 24);
        }
    }

    /**
     * The same 1.12.2 block and metadata; the upper half of a tall plant keeps only that it is one (its metadata's facing
     * is whatever placed it, and shows nowhere).
     */
    private static boolean same(IBlockState want, @javax.annotation.Nullable IBlockState have) {
        if (have == null || have.getBlock() != want.getBlock()) {
            return false;
        }
        if (want.getBlock() == Blocks.DOUBLE_PLANT && want.getValue(BlockDoublePlant.HALF) == BlockDoublePlant.EnumBlockHalf.UPPER) {
            return have.getValue(BlockDoublePlant.HALF) == BlockDoublePlant.EnumBlockHalf.UPPER;
        }
        return have.getBlock().getMetaFromState(have) == want.getBlock().getMetaFromState(want);
    }

    /**
     * The differences docs/PORTING_STRUCTURES.md lists: 1.12.2 keeps no water in a block, so {@code waterlogged=true}
     * comes back false; a block nothing in this game provides ({@code unresolved}) is left out, so the air the house was
     * placed in is saved there.
     */
    private static boolean knownOnly(Map<String, Integer> differences, java.util.Set<String> unresolved) {
        for (String d : differences.keySet()) {
            String[] parts = d.split(" -> ");
            if (parts.length != 2) {
                return false;
            }
            if (parts[0].replace("waterlogged=true", "waterlogged=false").equals(parts[1])) {
                continue;
            }
            String name = parts[0].indexOf('[') < 0 ? parts[0] : parts[0].substring(0, parts[0].indexOf('['));
            if ("minecraft:air".equals(parts[1]) && unresolved.contains(name)) {
                continue;
            }
            return false;
        }
        return true;
    }
}
