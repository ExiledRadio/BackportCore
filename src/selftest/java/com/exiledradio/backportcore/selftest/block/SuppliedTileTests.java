package com.exiledradio.backportcore.selftest.block;

import java.io.File;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;

import com.exiledradio.backportcore.selftest.SelfTestRunner;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.structure.ModernTemplate;
import com.exiledradio.backportcore.structure.TemplatePlacement;
import com.exiledradio.backportcore.supply.SuppliedBlocks;
import com.exiledradio.backportcore.supply.SuppliedTable;
import com.exiledradio.backportcore.supply.tile.SuppliedArchaeology;
import com.exiledradio.backportcore.supply.tile.SuppliedBell;
import com.exiledradio.backportcore.supply.tile.SuppliedBookshelf;
import com.exiledradio.backportcore.supply.tile.SuppliedContainers;
import com.exiledradio.backportcore.supply.tile.SuppliedHive;
import com.exiledradio.backportcore.supply.tile.SuppliedLectern;
import com.exiledradio.backportcore.supply.tile.SuppliedLights;
import com.exiledradio.backportcore.supply.tile.SuppliedShelf;
import com.exiledradio.backportcore.supply.tile.SuppliedSigns;
import com.exiledradio.backportcore.supply.tile.SuppliedTiles;
import com.exiledradio.backportcore.supply.tile.TileIds;

import net.minecraft.block.Block;
import net.minecraft.block.BlockTorch;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.Loader;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;

/**
 * Core 1.6.0's supplied blocks with a tile entity, and torches (supply/tile): placed from a structure template with
 * today's block-entity data, the data checked in the tile, loot filled on opening, sign text on both sides, torches'
 * facing, light and support; the tile id renames (P97) in both directions. With an owner installed
 * ({@code -PwithMods}) its rows resolve to its blocks and Core's tile ids load as the owner's.
 */
public final class SuppliedTileTests {

    /** Rows this group places, listed in supplied_blocks.txt before the registry events so the full suite has them too. */
    private static final String[] PLACED = {"barrel", "spruce_sign", "spruce_wall_sign", "oak_hanging_sign", "oak_wall_hanging_sign",
            "decorated_pot", "suspicious_sand", "suspicious_gravel", "lectern", "bell", "beehive", "chiseled_bookshelf", "oak_shelf",
            "copper_chest", "smoker", "soul_campfire", "soul_torch", "copper_torch", "cherry_sign", "birch_sign", "blast_furnace",
            "bee_nest", "pale_oak_sign", "pale_oak_hanging_sign", "crimson_sign", "mangrove_sign", "poplar_sign", "cherry_hanging_sign",
            "crimson_hanging_sign", "bamboo_hanging_sign", "oxidized_copper_chest", "weathered_copper_chest", "spruce_shelf",
            // Those whose only states are ones the model does not show: the details group looks at them.
            "cherry_leaves", "pale_oak_leaves", "mangrove_leaves", "azalea_leaves", "flowering_azalea_leaves", "red_poplar_leaves",
            "orange_poplar_leaves", "yellow_poplar_leaves", "cherry_sapling", "pale_oak_sapling", "poplar_sapling", "target",
            "deepslate_redstone_ore", "heavy_core", "hanging_roots"};

    private SuppliedTileTests() {
    }

    public static void preInit() {
        File f = SuppliedBlocks.listFile();
        try {
            List<String> have = f.isFile() ? java.nio.file.Files.readAllLines(f.toPath()) : new ArrayList<String>();
            f.getParentFile().mkdirs();
            try (PrintWriter w = new PrintWriter(new java.io.FileWriter(f, true))) {
                for (String n : PLACED) {
                    if (!have.contains(n)) {
                        w.println(n);
                    }
                }
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public static void schedule() {
        SelfTestRunner.then(1, "supplied tiles: table and ids", SuppliedTileTests::table);
        SelfTestRunner.then(1, "supplied tiles: placed from a template", SuppliedTileTests::placed);
        SelfTestRunner.then(1, "supplied tiles: renames", SuppliedTileTests::renames);
    }

    private static boolean ownerHas(SuppliedTable.Row row) {
        return row.owner != null && Loader.isModLoaded(row.owner)
                && net.minecraftforge.fml.common.registry.ForgeRegistries.BLOCKS.containsKey(new ResourceLocation(row.owner, row.ownerName));
    }

    private static void table(WorldServer world) {
        int tiles = 0;
        for (SuppliedTable.Row row : SuppliedTable.rows().values()) {
            if (!SuppliedTiles.handles(row.shape)) {
                continue;
            }
            tiles++;
            Block mine = SuppliedBlocks.block(row.name);
            if (ownerHas(row)) {
                check("supplied tiles: " + row.name + " is left to " + row.owner, mine == null);
                continue;
            }
            if (mine == null) {
                continue;
            }
            SuppliedTiles.Kind kind = SuppliedTiles.kindOf(row);
            if (kind != null) {
                TileEntity te = mine.createTileEntity(world, mine.getDefaultState());
                check("supplied tiles: " + row.name + " makes its owner kind's tile", te != null && te.getClass() == kind.tile,
                        te == null ? null : te.getClass().getSimpleName());
                check("supplied tiles: " + row.name + "'s tile has Core's id", te != null
                        && kind.core.equals(TileEntity.getKey(te.getClass())), te == null ? null : TileEntity.getKey(te.getClass()));
            }
            check("supplied tiles: " + row.name + " has an item", SuppliedBlocks.itemOf(mine) != Items.AIR);
            check("supplied tiles: " + row.name + " keeps its meta", mine.getStateFromMeta(mine.getMetaFromState(mine.getDefaultState()))
                    .equals(mine.getDefaultState()) || "hanging_sign".equals(row.shape) || "beehive".equals(row.shape)
                    || "chiseled_bookshelf".equals(row.shape) || "shelf".equals(row.shape));
        }
        check("supplied tiles: the table has the tile rows", tiles >= 85, tiles);
        Block wall = SuppliedBlocks.block("spruce_wall_sign");
        Block floor = SuppliedBlocks.block("spruce_sign");
        if (wall != null && floor != null) {
            check("supplied tiles: a wall sign's item is its floor sign's", SuppliedBlocks.itemOf(wall) == SuppliedBlocks.itemOf(floor));
            check("supplied tiles: a wall sign drops the sign", wall.getItemDropped(wall.getDefaultState(), world.rand, 0) == SuppliedBlocks.itemOf(floor));
        }
        check("supplied tiles: the soul wall torch is the soul torch with its facing",
                SuppliedBlocks.block("soul_torch") == null || ModernPalette.resolve("minecraft:soul_wall_torch[facing=east]").state
                        == SuppliedBlocks.block("soul_torch").getDefaultState().withProperty(BlockTorch.FACING, EnumFacing.EAST),
                ModernPalette.resolve("minecraft:soul_wall_torch[facing=east]").state);
    }

    // ---- the template

    static NBTTagCompound nbt(String snbt) {
        try {
            return JsonToNBT.getTagFromJson(snbt);
        } catch (Exception e) {
            throw new IllegalArgumentException(snbt, e);
        }
    }

    private static NBTTagList ints(int... values) {
        NBTTagList list = new NBTTagList();
        for (int v : values) {
            list.appendTag(new NBTTagInt(v));
        }
        return list;
    }

    public static final class Builder {
        final NBTTagList palette = new NBTTagList();
        final NBTTagList blocks = new NBTTagList();
        final List<String> keys = new ArrayList<String>();
        final int dataVersion;
        int width;

        public Builder(int dataVersion) {
            this.dataVersion = dataVersion;
        }

        public Builder put(int x, int y, int z, String state, String nbt) {
            if (!this.keys.contains(state)) {
                this.keys.add(state);
                NBTTagCompound e = new NBTTagCompound();
                java.util.Map<String, String> props = new java.util.LinkedHashMap<String, String>();
                String name = state;
                int b = state.indexOf('[');
                if (b >= 0) {
                    name = state.substring(0, b);
                    for (String kv : state.substring(b + 1, state.length() - 1).split(",")) {
                        String[] p = kv.split("=");
                        props.put(p[0], p[1]);
                    }
                }
                e.setString("Name", name);
                NBTTagCompound p = new NBTTagCompound();
                for (java.util.Map.Entry<String, String> kv : props.entrySet()) {
                    p.setString(kv.getKey(), kv.getValue());
                }
                e.setTag("Properties", p);
                this.palette.appendTag(e);
            }
            NBTTagCompound block = new NBTTagCompound();
            block.setTag("pos", ints(x, y, z));
            block.setInteger("state", this.keys.indexOf(state));
            if (nbt != null) {
                block.setTag("nbt", nbt(nbt));
            }
            this.blocks.appendTag(block);
            this.width = Math.max(this.width, x + 1);
            return this;
        }

        public ModernTemplate build(String name) {
            return build(name, 3, 3);
        }

        public ModernTemplate build(String name, int height, int depth) {
            NBTTagCompound root = new NBTTagCompound();
            root.setInteger("DataVersion", this.dataVersion);
            root.setTag("size", ints(this.width, height, depth));
            root.setTag("palette", this.palette);
            root.setTag("blocks", this.blocks);
            root.setTag("entities", new NBTTagList());
            return ModernTemplate.read(new ResourceLocation("backportcore", "selftest/" + name), root);
        }
    }

    private static final String STONE = "minecraft:stone";

    private static ModernTemplate today() {
        Builder b = new Builder(4671);
        for (int x = 0; x < 48; x++) {
            b.put(x, 0, 1, STONE, null);
        }
        b.put(0, 1, 1, "minecraft:barrel[facing=up,open=false]", "{LootTable:\"minecraft:chests/simple_dungeon\",LootTableSeed:5L}");
        b.put(2, 1, 1, "minecraft:barrel[facing=north,open=false]",
                "{Items:[{Slot:0b,id:\"minecraft:oak_planks\",count:3},{Slot:5b,id:\"minecraft:emerald\"}]}");
        b.put(4, 1, 1, "minecraft:spruce_sign[rotation=4,waterlogged=false]",
                "{front_text:{messages:[\"hello\",\"\",\"\",\"\"],color:\"blue\",has_glowing_text:1b},"
                        + "back_text:{messages:[{text:\"back\",color:\"red\"},{text:\"\"},{text:\"\"},{text:\"\"}],color:\"red\"},is_waxed:1b}");
        b.put(6, 1, 2, STONE, null);
        // 1.21.5 wraps each entry of a mixed list as {"": entry}; 1.12.2's SNBT cannot write an empty key.
        b.put(6, 1, 1, "minecraft:spruce_wall_sign[facing=north,waterlogged=false]", "{front_text:{messages:[]}}");
        NBTTagList wrapped = new NBTTagList();
        for (String line : new String[] {"wall", "", "", ""}) {
            NBTTagCompound w = new NBTTagCompound();
            w.setString("", line);
            wrapped.appendTag(w);
        }
        b.blocks.getCompoundTagAt(b.blocks.tagCount() - 1).getCompoundTag("nbt").getCompoundTag("front_text").setTag("messages", wrapped);
        b.put(8, 2, 1, STONE, null);
        b.put(8, 1, 1, "minecraft:oak_hanging_sign[attached=true,rotation=8,waterlogged=false]",
                "{front_text:{messages:[\"hang\",\"\",\"\",\"\"]},back_text:{messages:[\"other\",\"\",\"\",\"\"]}}");
        b.put(11, 1, 1, STONE, null);
        b.put(10, 1, 1, "minecraft:oak_wall_hanging_sign[facing=north,waterlogged=false]", "{front_text:{messages:[\"wall hang\",\"\",\"\",\"\"]}}");
        b.put(12, 1, 1, "minecraft:decorated_pot[cracked=false,facing=north,waterlogged=false]",
                "{sherds:[\"minecraft:brick\",\"minecraft:archer_pottery_sherd\",\"minecraft:brick\",\"minecraft:skull_pottery_sherd\"],"
                        + "item:{id:\"minecraft:emerald\",count:2}}");
        b.put(14, 1, 1, "minecraft:suspicious_sand[dusted=0]", "{LootTable:\"minecraft:chests/simple_dungeon\",LootTableSeed:1L}");
        b.put(16, 1, 1, "minecraft:suspicious_gravel[dusted=1]", "{item:{id:\"minecraft:diamond\",count:1},hit_direction:2}");
        b.put(18, 1, 1, "minecraft:lectern[facing=north,has_book=true,powered=false]",
                "{Book:{id:\"minecraft:writable_book\",count:1},Page:0}");
        b.put(20, 1, 1, "minecraft:bell[attachment=floor,facing=north,powered=false]", null);
        b.put(22, 1, 1, "minecraft:beehive[facing=south,honey_level=5]",
                "{bees:[{entity_data:{id:\"minecraft:bee\"},ticks_in_hive:10,min_ticks_in_hive:600}],flower_pos:[I;1,2,3]}");
        b.put(24, 1, 1, "minecraft:chiseled_bookshelf[facing=north,slot_0_occupied=true,slot_1_occupied=false,slot_2_occupied=false,"
                        + "slot_3_occupied=false,slot_4_occupied=true,slot_5_occupied=false]",
                "{Items:[{Slot:0b,id:\"minecraft:book\",count:1},{Slot:4b,id:\"minecraft:enchanted_book\",count:1}],last_interacted_slot:4}");
        b.put(26, 1, 1, "minecraft:oak_shelf[facing=north,powered=false,side_chain=unconnected,waterlogged=false]",
                "{Items:[{Slot:1b,id:\"minecraft:apple\",count:1}],align_items_to_bottom:1b}");
        b.put(28, 1, 1, "minecraft:copper_chest[facing=west,type=single,waterlogged=false]",
                "{LootTable:\"minecraft:chests/simple_dungeon\",LootTableSeed:7L}");
        b.put(30, 1, 1, "minecraft:smoker[facing=north,lit=false]", "{Items:[{Slot:0b,id:\"minecraft:beef\",count:4}]}");
        b.put(32, 1, 1, "minecraft:soul_campfire[facing=east,lit=true,signal_fire=false,waterlogged=false]",
                "{Items:[{Slot:0b,id:\"minecraft:beef\",count:1}],CookingTimes:[I;5,0,0,0],CookingTotalTimes:[I;600,0,0,0]}");
        b.put(34, 1, 1, "minecraft:soul_torch", null);
        b.put(35, 1, 1, STONE, null);
        b.put(36, 1, 1, "minecraft:soul_wall_torch[facing=east]", null);
        b.put(38, 1, 0, STONE, null);
        b.put(38, 1, 1, "minecraft:copper_wall_torch[facing=south]", null);
        b.put(41, 1, 1, STONE, null);
        b.put(40, 1, 1, "minecraft:wall_torch[facing=west]", null);
        b.put(42, 1, 2, STONE, null);
        b.put(42, 1, 1, "minecraft:redstone_wall_torch[facing=north,lit=true]", null);
        b.put(44, 1, 1, "minecraft:oak_sign[rotation=0,waterlogged=false]", "{front_text:{messages:[\"vanilla\",\"\",\"\",\"\"],color:\"green\"}}");
        b.put(46, 1, 1, "minecraft:copper_torch", null);
        return b.build("tiles_today");
    }

    /** 1.20.1's JSON sign text, and 1.19's {@code Text1} and {@code Color}. */
    private static ModernTemplate older(int dataVersion) {
        Builder b = new Builder(dataVersion);
        b.put(0, 0, 1, STONE, null);
        b.put(2, 0, 1, STONE, null);
        if (dataVersion >= 3463) {
            b.put(0, 1, 1, "minecraft:cherry_sign[rotation=0,waterlogged=false]",
                    "{front_text:{messages:[\"{\\\"text\\\":\\\"old json\\\"}\",\"\\\"\\\"\",\"\\\"\\\"\",\"\\\"\\\"\"]}}");
        } else {
            b.put(2, 1, 1, "minecraft:birch_sign[rotation=0,waterlogged=false]",
                    "{Text1:\"{\\\"text\\\":\\\"nineteen\\\"}\",Text2:\"\\\"\\\"\",Text3:\"\\\"\\\"\",Text4:\"\\\"\\\"\",Color:\"red\",GlowingText:1b}");
        }
        return b.build("tiles_" + dataVersion);
    }

    private static Block expected(String name) {
        SuppliedTable.Row row = SuppliedTable.rows().get(name);
        return row == null || ownerHas(row) ? null : SuppliedBlocks.block(name);
    }

    private static void placed(WorldServer world) throws Exception {
        BlockPos origin = world.getSpawnPoint().add(200, 150 - world.getSpawnPoint().getY(), 40);
        // Light is only worked out where the 17 blocks around are loaded.
        for (int x = -32; x < 84; x += 16) {
            for (int z = -32; z < 48; z += 16) {
                world.getChunk(origin.add(x, 0, z));
            }
        }
        today().place(world, origin, new TemplatePlacement());
        older(3465).place(world, origin.add(0, 0, 6), new TemplatePlacement());
        older(3120).place(world, origin.add(0, 0, 6), new TemplatePlacement());

        // Barrel: the loot table kept, filled when opened.
        TileEntity barrel = world.getTileEntity(origin.add(0, 1, 1));
        if (expected("barrel") != null) {
            check("supplied tiles: the barrel is Core's", barrel instanceof SuppliedContainers.BarrelTile, barrel);
            check("supplied tiles: the barrel faces up", world.getBlockState(origin.add(0, 1, 1)).getValue(SuppliedContainers.Barrel.FACING) == EnumFacing.UP);
            NBTTagCompound saved = barrel.writeToNBT(new NBTTagCompound());
            check("supplied tiles: the barrel keeps its loot table", "minecraft:chests/simple_dungeon".equals(saved.getString("LootTable"))
                    && saved.getLong("LootTableSeed") == 5L, saved);
            int filled = 0;
            for (int i = 0; i < ((IInventory) barrel).getSizeInventory(); i++) {
                filled += ((IInventory) barrel).getStackInSlot(i).isEmpty() ? 0 : 1;
            }
            check("supplied tiles: the barrel's loot table fills on opening", filled > 0, filled);
            TileEntity items = world.getTileEntity(origin.add(2, 1, 1));
            ItemStack planks = items instanceof IInventory ? ((IInventory) items).getStackInSlot(0) : ItemStack.EMPTY;
            ItemStack emerald = items instanceof IInventory ? ((IInventory) items).getStackInSlot(5) : ItemStack.EMPTY;
            check("supplied tiles: today's item names and counts arrive", planks.getItem() == net.minecraft.item.Item.getItemFromBlock(Blocks.PLANKS)
                    && planks.getMetadata() == 0 && planks.getCount() == 3 && emerald.getItem() == Items.EMERALD && emerald.getCount() == 1,
                    planks + " " + emerald);
        }

        // Signs, both sides, every kind.
        TileEntity sign = world.getTileEntity(origin.add(4, 1, 1));
        if (expected("spruce_sign") != null) {
            check("supplied tiles: the spruce sign is Core's", sign instanceof SuppliedSigns.TileVillage, sign);
            SuppliedSigns.Tile s = (SuppliedSigns.Tile) sign;
            check("supplied tiles: the sign keeps its rotation", world.getBlockState(origin.add(4, 1, 1)).getValue(net.minecraft.block.BlockStandingSign.ROTATION) == 4);
            check("supplied tiles: front text", "hello".equals(s.signText[0].getUnformattedText()), s.signText[0]);
            check("supplied tiles: back text and color", "back".equals(s.backText[0].getUnformattedText()) && "red".equals(s.backColor()),
                    s.backText[0] + " " + s.backColor());
            check("supplied tiles: front color and glow", "blue".equals(s.frontColor()) && s.glowing(true) && !s.glowing(false));
            NBTTagCompound saved = s.writeToNBT(new NBTTagCompound());
            check("supplied tiles: both sides are saved in Trails & Tales' form", saved.getCompoundTag("ForgeCaps")
                    .getCompoundTag(SuppliedSigns.SIDES_KEY).getBoolean("is_waxed"), saved);
            TileEntity wall = world.getTileEntity(origin.add(6, 1, 1));
            check("supplied tiles: a wall sign, text as wrapped components", wall instanceof SuppliedSigns.Tile
                    && "wall".equals(((TileEntitySign) wall).signText[0].getUnformattedText())
                    && world.getBlockState(origin.add(6, 1, 1)).getBlock() == SuppliedBlocks.block("spruce_wall_sign"), wall);
        }
        if (expected("oak_hanging_sign") != null) {
            TileEntity hang = world.getTileEntity(origin.add(8, 1, 1));
            check("supplied tiles: a hanging sign, attached, both sides", hang instanceof SuppliedSigns.TileHanging
                    && ((SuppliedSigns.TileHanging) hang).attached() && "hang".equals(((TileEntitySign) hang).signText[0].getUnformattedText())
                    && "other".equals(((SuppliedSigns.Tile) hang).backText[0].getUnformattedText()), hang);
            IBlockState st = world.getBlockState(origin.add(8, 1, 1));
            check("supplied tiles: its rotation, and attached in the actual state", st.getValue(SuppliedSigns.Ceiling.ROTATION) == 8
                    && st.getActualState(world, origin.add(8, 1, 1)).getValue(SuppliedSigns.Ceiling.ATTACHED), st);
            TileEntity wh = world.getTileEntity(origin.add(10, 1, 1));
            check("supplied tiles: a wall hanging sign", wh instanceof SuppliedSigns.TileHanging
                    && "wall hang".equals(((TileEntitySign) wh).signText[0].getUnformattedText())
                    && world.getBlockState(origin.add(10, 1, 1)).getValue(SuppliedSigns.WallHanging.FACING) == EnumFacing.NORTH, wh);
        }
        TileEntity oak = world.getTileEntity(origin.add(44, 1, 1));
        check("supplied tiles: a vanilla oak sign reads today's front text", oak instanceof TileEntitySign
                && "vanilla".equals(((TileEntitySign) oak).signText[0].getUnformattedText())
                && "green".equals(oak.getTileData().getString(SuppliedSigns.COLOR_KEY)), oak);
        if (expected("cherry_sign") != null) {
            TileEntity old = world.getTileEntity(origin.add(0, 1, 7));
            check("supplied tiles: 1.20.1's JSON lines", old instanceof SuppliedSigns.TileTrails
                    && "old json".equals(((TileEntitySign) old).signText[0].getUnformattedText()), old);
        }
        if (expected("birch_sign") != null) {
            TileEntity nineteen = world.getTileEntity(origin.add(2, 1, 7));
            check("supplied tiles: 1.19's Text1 and Color", nineteen instanceof SuppliedSigns.TileVillage
                    && "nineteen".equals(((TileEntitySign) nineteen).signText[0].getUnformattedText())
                    && "red".equals(((SuppliedSigns.Tile) nineteen).frontColor()), nineteen);
        }

        // The decorated pot.
        if (expected("decorated_pot") != null) {
            TileEntity pot = world.getTileEntity(origin.add(12, 1, 1));
            check("supplied tiles: the pot keeps its sherds and item", pot instanceof SuppliedArchaeology.PotTile
                    && "minecraft:archer_pottery_sherd".equals(((SuppliedArchaeology.PotTile) pot).sherds[1])
                    && "minecraft:skull_pottery_sherd".equals(((SuppliedArchaeology.PotTile) pot).sherds[3])
                    && ((SuppliedArchaeology.PotTile) pot).item.getItem() == Items.EMERALD && ((SuppliedArchaeology.PotTile) pot).item.getCount() == 2,
                    pot);
            ItemStack drop = SuppliedArchaeology.potItem(net.minecraft.item.Item.getItemFromBlock(SuppliedBlocks.block("decorated_pot")),
                    ((SuppliedArchaeology.PotTile) pot).sherds);
            check("supplied tiles: the pot's item keeps its faces", "minecraft:archer_pottery_sherd".equals(SuppliedArchaeology.sherds(drop)[1]), drop.getTagCompound());
        }

        // Suspicious sand and gravel: data kept; broken, the loot comes out.
        if (expected("suspicious_sand") != null) {
            TileEntity sand = world.getTileEntity(origin.add(14, 1, 1));
            check("supplied tiles: suspicious sand keeps its loot table", sand instanceof SuppliedArchaeology.BrushableTile
                    && ((SuppliedArchaeology.BrushableTile) sand).lootTable() != null, sand);
            TileEntity gravel = world.getTileEntity(origin.add(16, 1, 1));
            check("supplied tiles: suspicious gravel keeps its item and dusting", gravel instanceof SuppliedArchaeology.BrushableTile
                    && ((SuppliedArchaeology.BrushableTile) gravel).item.getItem() == Items.DIAMOND
                    && world.getBlockState(origin.add(16, 1, 1)).getValue(SuppliedArchaeology.Brushable.DUSTED) == 1, gravel);
            world.destroyBlock(origin.add(16, 1, 1), true);
            List<EntityItem> drops = world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(origin.add(16, 1, 1)).grow(1.5D));
            boolean diamond = false;
            for (EntityItem e : drops) {
                diamond |= e.getItem().getItem() == Items.DIAMOND;
                e.setDead();
            }
            check("supplied tiles: broken suspicious gravel drops its item", diamond, drops.size());
            world.destroyBlock(origin.add(14, 1, 1), true);
            drops = world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(origin.add(14, 1, 1)).grow(1.5D));
            check("supplied tiles: broken suspicious sand drops its loot", !drops.isEmpty(), drops.size());
            for (EntityItem e : drops) {
                e.setDead();
            }
        }

        // The lectern, bell, hive, bookshelf, shelf.
        if (expected("lectern") != null) {
            TileEntity l = world.getTileEntity(origin.add(18, 1, 1));
            check("supplied tiles: the lectern holds its book", l instanceof SuppliedLectern.Tile
                    && ((SuppliedLectern.Tile) l).book.getItem() == Items.WRITABLE_BOOK
                    && world.getBlockState(origin.add(18, 1, 1)).getValue(SuppliedLectern.HAS_BOOK), l);
        }
        if (expected("bell") != null) {
            check("supplied tiles: the bell is Core's", world.getTileEntity(origin.add(20, 1, 1)) instanceof SuppliedBell.Tile
                    && world.getBlockState(origin.add(20, 1, 1)).getValue(SuppliedBell.ATTACHMENT) == SuppliedBell.Attachment.FLOOR);
        }
        if (expected("beehive") != null) {
            TileEntity h = world.getTileEntity(origin.add(22, 1, 1));
            NBTTagCompound saved = h == null ? new NBTTagCompound() : h.writeToNBT(new NBTTagCompound());
            check("supplied tiles: the hive keeps its bee in Buzzy Bees' form", h instanceof SuppliedHive.Tile
                    && saved.getTagList("Bees", 10).tagCount() == 1
                    && saved.getTagList("Bees", 10).getCompoundTagAt(0).getInteger("MinOccupationTicks") == 600
                    && saved.getCompoundTag("FlowerPos").getInteger("Z") == 3, saved);
            IBlockState hs = world.getBlockState(origin.add(22, 1, 1));
            check("supplied tiles: the hive's honey level from today's state", saved.getInteger("HoneyLevel") == 5
                    && hs.getActualState(world, origin.add(22, 1, 1)).getValue(SuppliedHive.HONEY_LEVEL) == 5
                    && hs.getValue(SuppliedHive.FACING) == EnumFacing.SOUTH, hs);
        }
        if (expected("chiseled_bookshelf") != null) {
            TileEntity bs = world.getTileEntity(origin.add(24, 1, 1));
            check("supplied tiles: the bookshelf holds its books", bs instanceof SuppliedBookshelf.Tile
                    && ((SuppliedBookshelf.Tile) bs).items.get(0).getItem() == Items.BOOK
                    && ((SuppliedBookshelf.Tile) bs).items.get(4).getItem() == Items.ENCHANTED_BOOK, bs);
            NBTTagCompound saved = bs == null ? new NBTTagCompound() : bs.writeToNBT(new NBTTagCompound());
            check("supplied tiles: saved as Trails & Tales' item handler", saved.getCompoundTag("Items").getInteger("Size") == 6
                    && saved.getCompoundTag("Items").getTagList("Items", 10).tagCount() == 2, saved);
            IBlockState a = world.getBlockState(origin.add(24, 1, 1)).getActualState(world, origin.add(24, 1, 1));
            check("supplied tiles: the slots show", a.getValue(SuppliedBookshelf.SLOTS[0]) && a.getValue(SuppliedBookshelf.SLOTS[4])
                    && !a.getValue(SuppliedBookshelf.SLOTS[1]), a);
        }
        if (expected("oak_shelf") != null) {
            TileEntity sh = world.getTileEntity(origin.add(26, 1, 1));
            check("supplied tiles: the shelf holds its item", sh instanceof SuppliedShelf.Tile
                    && ((SuppliedShelf.Tile) sh).items.get(1).getItem() == Items.APPLE && ((SuppliedShelf.Tile) sh).alignToBottom, sh);
        }
        if (expected("copper_chest") != null) {
            TileEntity cc = world.getTileEntity(origin.add(28, 1, 1));
            check("supplied tiles: the copper chest is Core's", cc instanceof SuppliedContainers.CopperChestTile, cc);
            int filled = 0;
            for (int i = 0; cc instanceof IInventory && i < ((IInventory) cc).getSizeInventory(); i++) {
                filled += ((IInventory) cc).getStackInSlot(i).isEmpty() ? 0 : 1;
            }
            check("supplied tiles: the copper chest's loot fills on opening", filled > 0, filled);
            check("supplied tiles: the copper chest faces west", world.getBlockState(origin.add(28, 1, 1)).getValue(net.minecraft.block.BlockChest.FACING) == EnumFacing.WEST);
        }
        if (expected("smoker") != null) {
            TileEntity sm = world.getTileEntity(origin.add(30, 1, 1));
            check("supplied tiles: the smoker keeps its input", sm instanceof SuppliedContainers.SmokerTile
                    && ((IInventory) sm).getStackInSlot(0).getItem() == Items.BEEF && ((IInventory) sm).getStackInSlot(0).getCount() == 4, sm);
        }
        if (expected("soul_campfire") != null) {
            TileEntity cf = world.getTileEntity(origin.add(32, 1, 1));
            check("supplied tiles: the soul campfire is Core's campfire with Nether Update's id", cf instanceof SuppliedLights.SoulCampfireTile
                    && cf.writeToNBT(new NBTTagCompound()).getIntArray("CookingTimes").length == 4, cf);
            check("supplied tiles: the soul campfire's light", world.getBlockState(origin.add(32, 1, 1)).getLightValue(world, origin.add(32, 1, 1)) == 10);
        }

        // Torches: facing, light, support.
        Block soul = expected("soul_torch");
        if (soul != null) {
            IBlockState floor = world.getBlockState(origin.add(34, 1, 1));
            IBlockState onWall = world.getBlockState(origin.add(36, 1, 1));
            check("supplied tiles: the soul torch stands", floor.getBlock() == soul && floor.getValue(BlockTorch.FACING) == EnumFacing.UP, floor);
            check("supplied tiles: the soul wall torch faces east", onWall.getBlock() == soul && onWall.getValue(BlockTorch.FACING) == EnumFacing.EAST, onWall);
            check("supplied tiles: the soul torch lights 10", world.getLightFor(EnumSkyBlock.BLOCK, origin.add(34, 1, 1)) == 10,
                    world.getLightFor(EnumSkyBlock.BLOCK, origin.add(34, 1, 1)));
            world.setBlockToAir(origin.add(35, 1, 1));
            check("supplied tiles: the wall torch pops off without its wall", world.getBlockState(origin.add(36, 1, 1)).getBlock() != soul,
                    world.getBlockState(origin.add(36, 1, 1)));
        }
        Block copper = expected("copper_torch");
        if (copper != null) {
            IBlockState c = world.getBlockState(origin.add(38, 1, 1));
            check("supplied tiles: the copper wall torch faces south", c.getBlock() == copper && c.getValue(BlockTorch.FACING) == EnumFacing.SOUTH, c);
            check("supplied tiles: the copper torch lights 14", world.getLightFor(EnumSkyBlock.BLOCK, origin.add(46, 1, 1)) == 14,
                    world.getLightFor(EnumSkyBlock.BLOCK, origin.add(46, 1, 1)));
        }
        check("supplied tiles: (1.12.2's wall torch lights 14 there)", world.getLightFor(EnumSkyBlock.BLOCK, origin.add(40, 1, 1)) == 14,
                world.getLightFor(EnumSkyBlock.BLOCK, origin.add(40, 1, 1)));
        IBlockState wt = world.getBlockState(origin.add(40, 1, 1));
        check("supplied tiles: today's wall torch is 1.12.2's torch facing west", wt.getBlock() == Blocks.TORCH && wt.getValue(BlockTorch.FACING) == EnumFacing.WEST, wt);
        IBlockState rt = world.getBlockState(origin.add(42, 1, 1));
        check("supplied tiles: today's lit redstone wall torch", rt.getBlock() == Blocks.REDSTONE_TORCH && rt.getValue(BlockTorch.FACING) == EnumFacing.NORTH, rt);

        // The owner's block, when it is installed.
        for (String n : new String[] {"barrel", "spruce_sign", "decorated_pot", "copper_chest", "soul_torch", "beehive"}) {
            SuppliedTable.Row row = SuppliedTable.rows().get(n);
            if (row != null && ownerHas(row)) {
                IBlockState s = ModernPalette.resolveUpToDate("minecraft:" + n, java.util.Collections.<String, String>emptyMap()).state;
                check("supplied tiles: with " + row.owner + " installed, " + n + " is its block", s != null
                        && row.owner.equals(s.getBlock().getRegistryName().getNamespace()), s);
            }
        }
    }

    // ---- renames

    private static void renames(WorldServer world) {
        for (SuppliedTiles.Kind k : SuppliedTiles.kinds().values()) {
            if ("backportcore".equals(k.owner.getNamespace())) {
                check("supplied tiles: " + k.core + " is never renamed", !TileIds.renames().containsKey(k.core.toString())
                        && !TileIds.renames().containsValue(k.core.toString()));
                continue;
            }
            boolean ownerTile = Loader.isModLoaded(k.owner.getNamespace()) && TileEntity.create(world, idOnly(k.owner)) != null
                    && TileEntity.create(world, idOnly(k.owner)).getClass() != k.tile;
            String mapped = TileIds.renames().get(k.owner.toString());
            if (!ownerTile) {
                check("supplied tiles: " + k.owner + " loads as Core's", k.core.toString().equals(mapped), mapped);
                TileEntity te = TileEntity.create(world, idOnly(k.owner));
                check("supplied tiles: P97 makes " + k.owner + " Core's " + k.tile.getSimpleName(), te != null && te.getClass() == k.tile, te);
            }
        }
        // A barrel saved by Village & Pillage, loaded without it: Core's barrel, contents and all.
        if (!Loader.isModLoaded("villagerbackport")) {
            NBTTagCompound saved = nbt("{id:\"villagerbackport:barrel\",x:0,y:0,z:0,Items:[{Slot:3b,id:\"minecraft:diamond\",Count:5b,Damage:0s}]}");
            TileEntity te = TileEntity.create(world, saved);
            check("supplied tiles: Village & Pillage's barrel keeps its contents as Core's", te instanceof SuppliedContainers.BarrelTile
                    && ((IInventory) te).getStackInSlot(3).getCount() == 5, te);
            NBTTagCompound again = te == null ? new NBTTagCompound() : te.writeToNBT(new NBTTagCompound());
            check("supplied tiles: and is saved under Core's id", "backportcore:supplied/villagerbackport/barrel".equals(again.getString("id")), again.getString("id"));
        }
        // A Trails & Tales hanging sign saved with both sides.
        if (!Loader.isModLoaded("trailsandtalesbackport")) {
            NBTTagCompound saved = nbt("{id:\"trailsandtalesbackport:hanging_sign\",x:0,y:0,z:0,Text1:\"\\\"front\\\"\",Text2:\"\\\"\\\"\","
                    + "Text3:\"\\\"\\\"\",Text4:\"\\\"\\\"\",Attached:1b,ForgeCaps:{\"trailsandtalesbackport:sign\":{back_text:{messages:"
                    + "[\"\\\"rear\\\"\",\"\\\"\\\"\",\"\\\"\\\"\",\"\\\"\\\"\"],color:\"black\",has_glowing_text:0b},front_text:{has_glowing_text:1b},is_waxed:0b}}}");
            TileEntity te = TileEntity.create(world, saved);
            check("supplied tiles: Trails & Tales' hanging sign keeps both sides as Core's", te instanceof SuppliedSigns.TileHanging
                    && "front".equals(((TileEntitySign) te).signText[0].getUnformattedText())
                    && "rear".equals(((SuppliedSigns.Tile) te).backText[0].getUnformattedText()) && ((SuppliedSigns.TileHanging) te).attached()
                    && ((SuppliedSigns.Tile) te).glowing(true), te);
            NBTTagCompound again = te == null ? new NBTTagCompound() : te.writeToNBT(new NBTTagCompound());
            check("supplied tiles: and writes its back side back for Trails & Tales", "\"rear\"".equals(again.getCompoundTag("ForgeCaps")
                    .getCompoundTag(SuppliedSigns.SIDES_KEY).getCompoundTag("back_text").getTagList("messages", 8).getStringTagAt(0)), again);
        }
        check("supplied tiles: other ids are left alone", TileEntity.create(world, idOnly(new ResourceLocation("minecraft", "chest")))
                instanceof net.minecraft.tileentity.TileEntityChest);
    }

    private static NBTTagCompound idOnly(ResourceLocation id) {
        NBTTagCompound t = new NBTTagCompound();
        t.setString("id", id.toString());
        return t;
    }
}
