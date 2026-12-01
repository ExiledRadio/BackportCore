package com.exiledradio.backportcore.wood;

import com.exiledradio.backportcore.waterlog.Waterloggable;

import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.block.Block;
import net.minecraft.block.BlockStandingSign;
import net.minecraft.block.BlockWallSign;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.registry.GameRegistry;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Standing and wall signs of a {@link WoodKind}.
 *
 * <p>Both extend vanilla's sign blocks, so support, rotation, mirroring and the outline behave exactly as an oak
 * sign's. The tile is a {@link Tile}, a {@link TileEntitySign}: vanilla's renderer draws only vanilla's sign texture,
 * so {@code client.WoodSignRenderer} draws these, and every {@code instanceof TileEntitySign} check (editing, other
 * mods' sign dyeing) still holds.
 *
 * <p>Each owner has its own subclass of {@link Tile}, registered as {@code <namespace>:sign}: a tile entity's id is
 * saved with it, and one class can have only one id, so two backports with signs need two classes.
 *
 * <p>{@link WetStanding} and {@link WetWall} are {@link Waterloggable}, as modern signs are (with Fluidlogged API;
 * dry without it).
 */
public final class WoodSign {

    private static final Set<Class<? extends Tile>> REGISTERED = new HashSet<Class<? extends Tile>>();

    private WoodSign() {
    }

    /** Registers an owner's sign tile as {@code <namespace>:sign}, once, whichever of its woods asks first. */
    public static synchronized void registerTile(Class<? extends Tile> tile, String namespace) {
        if (REGISTERED.add(tile)) {
            GameRegistry.registerTileEntity(tile, new ResourceLocation(namespace, "sign"));
        }
    }

    /** @return the wood of a sign block of ours, or null if it is not one */
    @Nullable
    public static WoodKind kindOf(Block block) {
        if (block instanceof Standing) {
            return ((Standing) block).kind;
        }
        if (block instanceof Wall) {
            return ((Wall) block).kind;
        }
        return null;
    }

    public static class Standing extends BlockStandingSign {
        final WoodKind kind;
        private final Supplier<? extends Tile> tile;
        Item item;

        public Standing(WoodKind kind, Supplier<? extends Tile> tile) {
            this.kind = kind;
            this.tile = tile;
            setHardness(1.0F);
            setSoundType(kind.sound);
            disableStats();
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return this.tile.get();
        }

        @Override
        public Item getItemDropped(IBlockState state, Random rand, int fortune) {
            return this.item;
        }

        @Override
        public ItemStack getItem(World world, BlockPos pos, IBlockState state) {
            return new ItemStack(this.item);
        }
    }

    public static class Wall extends BlockWallSign {
        final WoodKind kind;
        private final Supplier<? extends Tile> tile;
        Item item;

        public Wall(WoodKind kind, Supplier<? extends Tile> tile) {
            this.kind = kind;
            this.tile = tile;
            setHardness(1.0F);
            setSoundType(kind.sound);
            disableStats();
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return this.tile.get();
        }

        @Override
        public Item getItemDropped(IBlockState state, Random rand, int fortune) {
            return this.item;
        }

        @Override
        public ItemStack getItem(World world, BlockPos pos, IBlockState state) {
            return new ItemStack(this.item);
        }
    }

    /** A standing sign that holds water. */
    public static final class WetStanding extends Standing implements Waterloggable {
        public WetStanding(WoodKind kind, Supplier<? extends Tile> tile) {
            super(kind, tile);
        }
    }

    /** A wall sign that holds water. */
    public static final class WetWall extends Wall implements Waterloggable {
        public WetWall(WoodKind kind, Supplier<? extends Tile> tile) {
            super(kind, tile);
        }
    }

    /**
     * The sign tile of every wood of one owner; which wood it is comes from its block. Each owner subclasses it once
     * (an empty class) so its tile keeps the owner's id.
     */
    public abstract static class Tile extends TileEntitySign {
    }

    /** The sign item: vanilla's {@code ItemSign} placement with this wood's two blocks; burns for 200 ticks. */
    public static final class SignItem extends Item {
        private final Standing standing;
        private final Wall wall;
        private final int burn;

        public SignItem(Standing standing, Wall wall, int burn) {
            this.standing = standing;
            this.wall = wall;
            this.burn = burn;
            this.maxStackSize = 16;
            standing.item = this;
            wall.item = this;
        }

        @Override
        public int getItemBurnTime(ItemStack stack) {
            return this.burn;
        }

        @Override
        public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing,
                                          float hitX, float hitY, float hitZ) {
            IBlockState clicked = world.getBlockState(pos);
            boolean replaceable = clicked.getBlock().isReplaceable(world, pos);
            if (facing == EnumFacing.DOWN || !(clicked.getMaterial().isSolid() || replaceable)
                    || (replaceable && facing != EnumFacing.UP)) {
                return EnumActionResult.FAIL;
            }
            pos = pos.offset(facing);
            ItemStack stack = player.getHeldItem(hand);
            if (!player.canPlayerEdit(pos, facing, stack) || !this.standing.canPlaceBlockAt(world, pos)) {
                return EnumActionResult.FAIL;
            }
            if (world.isRemote) {
                return EnumActionResult.SUCCESS;
            }
            pos = replaceable ? pos.down() : pos;
            if (facing == EnumFacing.UP) {
                int rotation = MathHelper.floor((player.rotationYaw + 180.0F) * 16.0F / 360.0F + 0.5D) & 15;
                world.setBlockState(pos, this.standing.getDefaultState().withProperty(BlockStandingSign.ROTATION, rotation), 11);
            } else {
                world.setBlockState(pos, this.wall.getDefaultState().withProperty(BlockWallSign.FACING, facing), 11);
            }
            TileEntity tile = world.getTileEntity(pos);
            if (tile instanceof TileEntitySign && !ItemBlock.setTileEntityNBT(world, player, pos, stack)) {
                player.openEditSign((TileEntitySign) tile);
            }
            if (player instanceof EntityPlayerMP) {
                CriteriaTriggers.PLACED_BLOCK.trigger((EntityPlayerMP) player, pos, stack);
            }
            stack.shrink(1);
            return EnumActionResult.SUCCESS;
        }
    }
}
