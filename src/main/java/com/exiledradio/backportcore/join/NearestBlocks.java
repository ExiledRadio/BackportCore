package com.exiledradio.backportcore.join;

import com.exiledradio.backportcore.supply.SuppliedBlocks;
import com.exiledradio.backportcore.supply.SuppliedTable;
import com.exiledradio.backportcore.util.BlockStates;

import net.minecraft.block.Block;
import net.minecraft.block.BlockButton;
import net.minecraft.block.BlockBush;
import net.minecraft.block.BlockCarpet;
import net.minecraft.block.BlockChest;
import net.minecraft.block.BlockDirectional;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockFence;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockFurnace;
import net.minecraft.block.BlockLadder;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.BlockLog;
import net.minecraft.block.BlockPane;
import net.minecraft.block.BlockPressurePlate;
import net.minecraft.block.BlockRailBase;
import net.minecraft.block.BlockRotatedPillar;
import net.minecraft.block.BlockSign;
import net.minecraft.block.BlockSlab;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.BlockTorch;
import net.minecraft.block.BlockTrapDoor;
import net.minecraft.block.BlockVine;
import net.minecraft.block.BlockWall;
import net.minecraft.block.BlockWallSign;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;

import java.util.Map;

/**
 * The vanilla 1.12.2 block state nearest to one a client does not know: the same shape first (a player must not fall
 * through, or be held in the air by, what the server sees), then the same stuff and color. Facings, halves, axes and
 * the rest carry over by name.
 *
 * @since 1.9.0
 */
final class NearestBlocks {

    private static final String[] CARRIED = {"facing", "half", "shape", "open", "hinge", "powered", "axis", "rotation", "in_wall", "level",
            "up", "north", "east", "south", "west", "age", "layers"};

    private NearestBlocks() {
    }

    static IBlockState of(IBlockState state) {
        Block block = state.getBlock();
        String name = block.getRegistryName() == null ? "" : block.getRegistryName().getPath();
        if (name.startsWith("waxed_")) {
            name = name.substring(6);
        }
        SuppliedTable.Row row = SuppliedBlocks.row(block);
        IBlockState near = carry(state, pick(state, name, row == null ? shape(block, name) : row.shape));
        if (walkable(state) && !walkable(near)) {
            // Nothing the server lets a player through may stop them, whatever it looks like.
            return Blocks.AIR.getDefaultState();
        }
        if (!walkable(state) && walkable(near)) {
            return full(state, name);
        }
        return near;
    }

    private static String shape(Block b, String name) {
        return name.endsWith("campfire") ? "campfire" : b instanceof BlockStairs ? "stairs" : b instanceof BlockSlab ? "slab" : b instanceof BlockWall ? "wall"
                : b instanceof BlockFenceGate ? "fence_gate" : b instanceof BlockFence ? "fence" : b instanceof BlockDoor ? "door"
                : b instanceof BlockTrapDoor ? "trapdoor" : b instanceof BlockButton ? "button" : b instanceof BlockPressurePlate ? "pressure_plate"
                : b instanceof BlockPane ? "pane" : b instanceof BlockLeaves ? "leaves" : b instanceof BlockCarpet ? "carpet"
                : b instanceof BlockTorch ? "torch" : b instanceof BlockChest ? "copper_chest" : b instanceof BlockFurnace ? "furnace"
                : b instanceof BlockWallSign ? "wall_sign" : b instanceof BlockSign ? "sign" : b instanceof BlockLadder ? "ladder"
                : b instanceof BlockVine ? "vine" : b instanceof BlockRailBase ? "rail" : b instanceof BlockBush ? "plant"
                : b instanceof BlockLog || b instanceof BlockRotatedPillar ? "pillar" : "cube";
    }

    private static IBlockState pick(IBlockState state, String name, String shape) {
        boolean wood = state.getMaterial() == Material.WOOD;
        switch (shape) {
            case "stairs":
                return stairs(family(state, cut(name, "_stairs"))).getDefaultState();
            case "slab":
                return slab(state, family(state, cut(cut(name, "_slab"), "_double")));
            case "wall":
                return Blocks.COBBLESTONE_WALL.getStateFromMeta(name.contains("moss") ? 1 : 0);
            case "fence":
                return (wood ? fence(species(name)) : Blocks.NETHER_BRICK_FENCE).getDefaultState();
            case "fence_gate":
                return gate(species(name)).getDefaultState();
            case "door":
                return (name.contains("iron") ? Blocks.IRON_DOOR : name.contains("copper") ? Blocks.ACACIA_DOOR : door(species(name))).getDefaultState();
            case "trapdoor":
                return (name.contains("iron") ? Blocks.IRON_TRAPDOOR : Blocks.TRAPDOOR).getDefaultState();
            case "shelf":
                return BlockStates.withOrSame(Blocks.TRAPDOOR.getDefaultState(), "open", "true");
            case "button":
                return (wood ? Blocks.WOODEN_BUTTON : Blocks.STONE_BUTTON).getDefaultState();
            case "pressure_plate":
                return (wood ? Blocks.WOODEN_PRESSURE_PLATE : Blocks.STONE_PRESSURE_PLATE).getDefaultState();
            case "pane":
                return (state.getMaterial() == Material.GLASS ? Blocks.GLASS_PANE : Blocks.IRON_BARS).getDefaultState();
            case "chain": {
                String axis = BlockStates.props(state).get("axis");
                return axis == null || "y".equals(axis) ? Blocks.IRON_BARS.getDefaultState()
                        : Blocks.END_ROD.getDefaultState().withProperty(BlockDirectional.FACING,
                                "x".equals(axis) ? EnumFacing.EAST : EnumFacing.SOUTH);
            }
            case "lantern":
                return Blocks.END_ROD.getDefaultState();
            case "torch":
                return Blocks.TORCH.getDefaultState();
            case "sign":
            case "hanging_sign":
                return Blocks.STANDING_SIGN.getDefaultState();
            case "wall_sign":
            case "wall_hanging_sign":
                return Blocks.WALL_SIGN.getDefaultState();
            case "ladder":
                return Blocks.LADDER.getDefaultState();
            case "vine":
                return Blocks.VINE.getDefaultState();
            case "rail":
                return Blocks.RAIL.getDefaultState();
            case "carpet":
                return Blocks.CARPET.getStateFromMeta(name.contains("moss") ? EnumDyeColor.GREEN.getMetadata() : dye(state, Blocks.CARPET).getMetadata());
            case "copper_chest":
                return Blocks.CHEST.getDefaultState();
            case "furnace":
                return ("true".equals(BlockStates.props(state).get("lit")) ? Blocks.LIT_FURNACE : Blocks.FURNACE).getDefaultState();
            case "campfire":
                return Blocks.WOODEN_SLAB.getDefaultState();
            case "lectern":
                return Blocks.ENCHANTING_TABLE.getDefaultState();
            case "chiseled_bookshelf":
                return Blocks.BOOKSHELF.getDefaultState();
            case "beehive":
                return name.equals("bee_nest") ? Blocks.HAY_BLOCK.getDefaultState() : Blocks.PLANKS.getDefaultState();
            case "barrel":
                return log(species(name));
            case "bell":
                return Blocks.GOLD_BLOCK.getDefaultState();
            case "decorated_pot":
                return Blocks.HARDENED_CLAY.getDefaultState();
            case "brushable":
                return (name.contains("gravel") ? Blocks.GRAVEL : Blocks.SAND).getDefaultState();
            case "grate":
                return Blocks.STAINED_GLASS.getStateFromMeta((name.startsWith("oxidized") ? EnumDyeColor.CYAN
                        : name.startsWith("weathered") ? EnumDyeColor.GREEN : name.startsWith("exposed") ? EnumDyeColor.BROWN
                        : EnumDyeColor.ORANGE).getMetadata());
            case "leaves":
                return leaves(name);
            case "plant":
                return plant(state, name);
            case "pillar":
                if (wood) {
                    IBlockState log = log(species(name));
                    return name.endsWith("_wood") || name.endsWith("_hyphae") ? BlockStates.withOrSame(log, "axis", "none") : log;
                }
                return full(state, name);
            default:
                return other(state, name);
        }
    }

    /** What has no shape of its own here: liquids, what can be walked through, full blocks. */
    private static IBlockState other(IBlockState state, String name) {
        if (state.getMaterial() == Material.WATER) {
            return Blocks.WATER.getDefaultState();
        }
        if (state.getMaterial() == Material.LAVA) {
            return Blocks.LAVA.getDefaultState();
        }
        if (walkable(state)) {
            return state.getMaterial() == Material.PLANTS || state.getMaterial() == Material.VINE ? plant(state, name) : Blocks.AIR.getDefaultState();
        }
        return full(state, name);
    }

    // ---- full blocks

    /** One long list on purpose: the first line that fits decides, so their order is what matters. */
    private static IBlockState full(IBlockState state, String name) {
        Material m = state.getMaterial();
        if (name.endsWith("_ore")) {
            return (name.contains("gold") ? name.startsWith("nether") ? Blocks.QUARTZ_ORE : Blocks.GOLD_ORE : name.contains("coal") ? Blocks.COAL_ORE
                    : name.contains("lapis") ? Blocks.LAPIS_ORE : name.contains("diamond") ? Blocks.DIAMOND_ORE
                    : name.contains("redstone") ? Blocks.REDSTONE_ORE : name.contains("emerald") ? Blocks.EMERALD_ORE : Blocks.IRON_ORE).getDefaultState();
        }
        if (name.contains("table")) {
            return Blocks.CRAFTING_TABLE.getDefaultState();
        }
        if (name.equals("shroomlight") || name.contains("froglight")) {
            return Blocks.GLOWSTONE.getDefaultState();
        }
        if (name.equals("jigsaw") || name.startsWith("test_")) {
            return Blocks.PURPUR_BLOCK.getDefaultState();
        }
        if (name.contains("nylium")) {
            return Blocks.NETHERRACK.getDefaultState();
        }
        if (name.equals("warped_wart_block")) {
            return wool(EnumDyeColor.CYAN);
        }
        if (name.startsWith("raw_") || name.equals("heavy_core")) {
            return name.contains("gold") ? Blocks.GOLD_BLOCK.getDefaultState() : name.contains("copper") ? clay(EnumDyeColor.ORANGE)
                    : Blocks.IRON_BLOCK.getDefaultState();
        }
        if (name.contains("copper")) {
            return name.startsWith("oxidized") ? Blocks.PRISMARINE.getStateFromMeta(name.contains("cut") ? 1 : 0)
                    : name.startsWith("weathered") ? clay(EnumDyeColor.LIME) : name.startsWith("exposed") ? Blocks.HARDENED_CLAY.getDefaultState()
                    : clay(EnumDyeColor.ORANGE);
        }
        if (name.contains("coral_block")) {
            return name.startsWith("dead") ? concrete(EnumDyeColor.SILVER)
                    : concrete(name.startsWith("tube") ? EnumDyeColor.BLUE : name.startsWith("brain") ? EnumDyeColor.PINK
                    : name.startsWith("bubble") ? EnumDyeColor.PURPLE : name.startsWith("fire") ? EnumDyeColor.RED : EnumDyeColor.YELLOW);
        }
        if (name.contains("moss_block") || name.equals("dried_kelp_block")) {
            return wool(EnumDyeColor.GREEN);
        }
        if (name.equals("soul_soil") || name.equals("rooted_dirt") || name.equals("mud")) {
            return Blocks.DIRT.getStateFromMeta(name.equals("mud") ? 0 : 1);
        }
        if (name.equals("blue_ice")) {
            return Blocks.PACKED_ICE.getDefaultState();
        }
        if (name.equals("target")) {
            return Blocks.HAY_BLOCK.getDefaultState();
        }
        if (name.equals("lodestone")) {
            return Blocks.STONEBRICK.getStateFromMeta(3);
        }
        if (name.startsWith("amethyst") || name.startsWith("budding")) {
            return Blocks.PURPUR_BLOCK.getDefaultState();
        }
        if (m == Material.GLASS || m == Material.ICE) {
            return Blocks.STAINED_GLASS.getStateFromMeta((name.startsWith("tinted") ? EnumDyeColor.BLACK : dye(state, Blocks.STAINED_GLASS)).getMetadata());
        }
        if (m == Material.WOOD) {
            return Blocks.PLANKS.getStateFromMeta(species(name));
        }
        if (m == Material.LEAVES) {
            return leaves(name);
        }
        if (m == Material.CLOTH) {
            return wool(dye(state, Blocks.WOOL));
        }
        if (hardness(state) < 0.0F) {
            return Blocks.BEDROCK.getDefaultState();
        }
        if (hardness(state) >= 20.0F) {
            return Blocks.OBSIDIAN.getDefaultState();
        }
        if (m == Material.SAND || m == Material.GROUND || m == Material.CLAY) {
            return m == Material.SAND ? Blocks.SAND.getDefaultState() : Blocks.DIRT.getDefaultState();
        }
        if (m == Material.GRASS) {
            return wool(EnumDyeColor.GREEN);
        }
        if (name.contains("nether_brick")) {
            return Blocks.NETHER_BRICK.getDefaultState();
        }
        if (name.contains("quartz")) {
            return Blocks.QUARTZ_BLOCK.getDefaultState();
        }
        if (name.equals("mud_bricks") || name.contains("resin_brick")) {
            return Blocks.BRICK_BLOCK.getDefaultState();
        }
        if (name.contains("sulfur")) {
            return Blocks.SANDSTONE.getStateFromMeta(name.startsWith("chiseled") ? 1 : name.equals("sulfur") ? 0 : 2);
        }
        if (name.contains("cinnabar")) {
            return Blocks.RED_SANDSTONE.getStateFromMeta(name.startsWith("chiseled") ? 1 : name.equals("cinnabar") ? 0 : 2);
        }
        if (name.contains("brick") || name.contains("tile")) {
            return Blocks.STONEBRICK.getStateFromMeta(name.contains("moss") ? 1 : name.startsWith("cracked") ? 2 : name.startsWith("chiseled") ? 3 : 0);
        }
        if (name.startsWith("chiseled") && m == Material.ROCK) {
            return Blocks.STONEBRICK.getStateFromMeta(3);
        }
        if (name.contains("cobbled") || name.contains("blackstone") && !name.startsWith("polished")) {
            return Blocks.COBBLESTONE.getDefaultState();
        }
        if (name.contains("tuff") || name.contains("basalt")) {
            return Blocks.STONE.getStateFromMeta(name.startsWith("polished") ? 6 : 5);
        }
        if (name.equals("calcite")) {
            return Blocks.STONE.getStateFromMeta(3);
        }
        if (name.contains("deepslate") || name.contains("blackstone")) {
            return Blocks.STONE.getDefaultState();
        }
        if (m == Material.IRON || m == Material.ANVIL) {
            return Blocks.IRON_BLOCK.getDefaultState();
        }
        MapColor c = color(state);
        return c == MapColor.STONE || c == MapColor.AIR ? Blocks.STONE.getDefaultState() : clay(dye(state, Blocks.STAINED_HARDENED_CLAY));
    }

    private static IBlockState wool(EnumDyeColor c) {
        return Blocks.WOOL.getStateFromMeta(c.getMetadata());
    }

    private static IBlockState clay(EnumDyeColor c) {
        return Blocks.STAINED_HARDENED_CLAY.getStateFromMeta(c.getMetadata());
    }

    private static IBlockState concrete(EnumDyeColor c) {
        return Blocks.CONCRETE.getStateFromMeta(c.getMetadata());
    }

    // ---- wood and plants

    /** @return vanilla's plank metadata of a wood: oak 0, spruce 1, birch 2, jungle 3, acacia 4, dark oak 5 */
    static int species(String name) {
        String n = name.startsWith("stripped_") ? name.substring(9) : name;
        return n.startsWith("dark_oak") || n.startsWith("crimson") ? 5 : n.startsWith("pale_oak") || n.startsWith("birch") || n.startsWith("cherry")
                || n.startsWith("bamboo") ? 2
                : n.startsWith("spruce") || n.startsWith("warped") ? 1 : n.startsWith("jungle") ? 3 : n.startsWith("acacia")
                || n.startsWith("mangrove") ? 4 : 0;
    }

    private static IBlockState log(int species) {
        return species < 4 ? Blocks.LOG.getStateFromMeta(species) : Blocks.LOG2.getStateFromMeta(species - 4);
    }

    private static IBlockState leaves(String name) {
        int s = name.startsWith("mangrove") ? 3 : name.contains("azalea") ? 0 : species(name);
        // 4: never decays.
        return s < 4 ? Blocks.LEAVES.getStateFromMeta(s | 4) : Blocks.LEAVES2.getStateFromMeta(s - 4 | 4);
    }

    private static Block fence(int s) {
        return new Block[] {Blocks.OAK_FENCE, Blocks.SPRUCE_FENCE, Blocks.BIRCH_FENCE, Blocks.JUNGLE_FENCE, Blocks.ACACIA_FENCE, Blocks.DARK_OAK_FENCE}[s];
    }

    private static Block gate(int s) {
        return new Block[] {Blocks.OAK_FENCE_GATE, Blocks.SPRUCE_FENCE_GATE, Blocks.BIRCH_FENCE_GATE, Blocks.JUNGLE_FENCE_GATE, Blocks.ACACIA_FENCE_GATE,
                Blocks.DARK_OAK_FENCE_GATE}[s];
    }

    private static Block door(int s) {
        return new Block[] {Blocks.OAK_DOOR, Blocks.SPRUCE_DOOR, Blocks.BIRCH_DOOR, Blocks.JUNGLE_DOOR, Blocks.ACACIA_DOOR, Blocks.DARK_OAK_DOOR}[s];
    }

    private static IBlockState plant(IBlockState state, String name) {
        if (name.endsWith("_sapling")) {
            return Blocks.SAPLING.getStateFromMeta(species(name));
        }
        if (name.contains("fungus") || name.contains("mushroom")) {
            return (name.startsWith("crimson") ? Blocks.RED_MUSHROOM : Blocks.BROWN_MUSHROOM).getDefaultState();
        }
        if (name.contains("dry") || name.contains("hanging_roots") || name.equals("red_shrub")) {
            return Blocks.DEADBUSH.getDefaultState();
        }
        if (name.equals("torchflower") || name.equals("open_eyeblossom")) {
            return Blocks.RED_FLOWER.getStateFromMeta(5);
        }
        if (name.equals("cornflower")) {
            return Blocks.RED_FLOWER.getStateFromMeta(1);
        }
        if (name.equals("lily_of_the_valley")) {
            return Blocks.RED_FLOWER.getStateFromMeta(6);
        }
        if (name.equals("wither_rose")) {
            return Blocks.RED_FLOWER.getDefaultState();
        }
        if (name.equals("cactus_flower")) {
            return Blocks.RED_FLOWER.getStateFromMeta(7);
        }
        if (name.equals("closed_eyeblossom")) {
            return Blocks.RED_FLOWER.getStateFromMeta(3);
        }
        if (name.contains("dandelion")) {
            return Blocks.YELLOW_FLOWER.getDefaultState();
        }
        return Blocks.TALLGRASS.getStateFromMeta(name.contains("roots") || name.contains("fern") ? 2 : 1);
    }

    // ---- stairs and slabs

    private enum Family { OAK, SPRUCE, BIRCH, JUNGLE, ACACIA, DARK_OAK, COBBLE, STONE, STONE_BRICK, BRICK, NETHER_BRICK, SANDSTONE, RED_SANDSTONE,
            QUARTZ, PURPUR }

    private static Family family(IBlockState state, String name) {
        if (state.getMaterial() == Material.WOOD) {
            return Family.values()[species(name)];
        }
        if (name.contains("red_sandstone") || name.contains("cinnabar")) {
            return Family.RED_SANDSTONE;
        }
        if (name.contains("sandstone") || name.contains("sulfur") || name.contains("end_stone")) {
            return Family.SANDSTONE;
        }
        if (name.contains("copper")) {
            return name.startsWith("oxidized") || name.startsWith("weathered") ? Family.STONE_BRICK : Family.RED_SANDSTONE;
        }
        if (name.contains("nether_brick")) {
            return Family.NETHER_BRICK;
        }
        if (name.contains("mud_brick") || name.contains("resin") || name.contains("granite")) {
            return Family.BRICK;
        }
        if (name.contains("quartz") || name.contains("diorite") || name.contains("calcite")) {
            return Family.QUARTZ;
        }
        if (name.contains("purpur")) {
            return Family.PURPUR;
        }
        if (name.contains("cobble") || name.equals("blackstone") || name.equals("andesite")) {
            return Family.COBBLE;
        }
        return name.contains("brick") || name.contains("tile") || name.contains("prismarine") ? Family.STONE_BRICK : Family.STONE;
    }

    private static Block stairs(Family f) {
        switch (f) {
            case OAK:
                return Blocks.OAK_STAIRS;
            case SPRUCE:
                return Blocks.SPRUCE_STAIRS;
            case BIRCH:
                return Blocks.BIRCH_STAIRS;
            case JUNGLE:
                return Blocks.JUNGLE_STAIRS;
            case ACACIA:
                return Blocks.ACACIA_STAIRS;
            case DARK_OAK:
                return Blocks.DARK_OAK_STAIRS;
            case STONE_BRICK:
                return Blocks.STONE_BRICK_STAIRS;
            case BRICK:
                return Blocks.BRICK_STAIRS;
            case NETHER_BRICK:
                return Blocks.NETHER_BRICK_STAIRS;
            case SANDSTONE:
                return Blocks.SANDSTONE_STAIRS;
            case RED_SANDSTONE:
                return Blocks.RED_SANDSTONE_STAIRS;
            case QUARTZ:
                return Blocks.QUARTZ_STAIRS;
            case PURPUR:
                return Blocks.PURPUR_STAIRS;
            default:
                return Blocks.STONE_STAIRS;
        }
    }

    private static IBlockState slab(IBlockState state, Family f) {
        boolean twice = state.getBlock() instanceof BlockSlab && ((BlockSlab) state.getBlock()).isDouble();
        if (f.ordinal() < 6) {
            return (twice ? Blocks.DOUBLE_WOODEN_SLAB : Blocks.WOODEN_SLAB).getStateFromMeta(f.ordinal());
        }
        if (f == Family.RED_SANDSTONE) {
            return (twice ? Blocks.DOUBLE_STONE_SLAB2 : Blocks.STONE_SLAB2).getDefaultState();
        }
        if (f == Family.PURPUR) {
            return (twice ? Blocks.PURPUR_DOUBLE_SLAB : Blocks.PURPUR_SLAB).getDefaultState();
        }
        int meta = f == Family.SANDSTONE ? 1 : f == Family.COBBLE ? 3 : f == Family.BRICK ? 4 : f == Family.STONE_BRICK ? 5
                : f == Family.NETHER_BRICK ? 6 : f == Family.QUARTZ ? 7 : 0;
        return (twice ? Blocks.DOUBLE_STONE_SLAB : Blocks.STONE_SLAB).getStateFromMeta(meta);
    }

    // ---- helpers

    private static IBlockState carry(IBlockState from, IBlockState to) {
        if (to.getBlock() == Blocks.AIR) {
            return to;
        }
        Map<String, String> props = BlockStates.props(from);
        IBlockState out = to;
        for (String key : CARRIED) {
            String v = props.get(key);
            // A log laid bare on every side has no axis to carry.
            if (v != null && !("axis".equals(key) && "none".equals(BlockStates.props(to).get("axis")))) {
                try {
                    out = BlockStates.withOrSame(out, key, v);
                } catch (RuntimeException e) {
                    // A value the nearest block does not have.
                }
            }
        }
        return out;
    }

    private static String cut(String name, String end) {
        return name.endsWith(end) ? name.substring(0, name.length() - end.length()) : name;
    }

    private static float hardness(IBlockState state) {
        try {
            return state.getBlockHardness(null, BlockPos.ORIGIN);
        } catch (RuntimeException e) {
            return 1.5F;
        }
    }

    private static MapColor color(IBlockState state) {
        try {
            return state.getMapColor(new Alone(state), BlockPos.ORIGIN);
        } catch (RuntimeException e) {
            return state.getMaterial().getMaterialMapColor();
        }
    }

    /** @return the dye in which a colored block is closest on a map */
    private static EnumDyeColor dye(IBlockState state, Block colored) {
        int want = color(state).colorValue;
        EnumDyeColor best = EnumDyeColor.SILVER;
        int distance = Integer.MAX_VALUE;
        for (EnumDyeColor c : EnumDyeColor.values()) {
            int have = color(colored.getStateFromMeta(c.getMetadata())).colorValue;
            int r = (have >> 16 & 255) - (want >> 16 & 255);
            int g = (have >> 8 & 255) - (want >> 8 & 255);
            int b = (have & 255) - (want & 255);
            int d = r * r + g * g + b * b;
            if (d < distance) {
                distance = d;
                best = c;
            }
        }
        return best;
    }

    /** @return true when a player walks through it */
    static boolean walkable(IBlockState state) {
        try {
            AxisAlignedBB box = state.getCollisionBoundingBox(new Alone(state), BlockPos.ORIGIN);
            return box == null || box.maxY - box.minY <= 0.0D;
        } catch (RuntimeException e) {
            return !state.getMaterial().blocksMovement();
        }
    }

    /** A world of one block, for questions about a state alone. */
    private static final class Alone implements IBlockAccess {
        private final IBlockState state;

        Alone(IBlockState state) {
            this.state = state;
        }

        @Override
        public TileEntity getTileEntity(BlockPos pos) {
            return null;
        }

        @Override
        public int getCombinedLight(BlockPos pos, int light) {
            return 0;
        }

        @Override
        public IBlockState getBlockState(BlockPos pos) {
            return BlockPos.ORIGIN.equals(pos) ? this.state : Blocks.AIR.getDefaultState();
        }

        @Override
        public boolean isAirBlock(BlockPos pos) {
            return !BlockPos.ORIGIN.equals(pos);
        }

        @Override
        public Biome getBiome(BlockPos pos) {
            return Biomes.PLAINS;
        }

        @Override
        public int getStrongPower(BlockPos pos, EnumFacing direction) {
            return 0;
        }

        @Override
        public WorldType getWorldType() {
            return WorldType.DEFAULT;
        }

        @Override
        public boolean isSideSolid(BlockPos pos, EnumFacing side, boolean fallback) {
            return fallback;
        }
    }
}
