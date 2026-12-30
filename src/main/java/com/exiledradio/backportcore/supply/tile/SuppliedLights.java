package com.exiledradio.backportcore.supply.tile;

import com.exiledradio.backportcore.shared.campfire.BlockCampfire;
import com.exiledradio.backportcore.shared.campfire.TileEntityCampfire;
import com.exiledradio.backportcore.supply.SuppliedBlocks;
import com.exiledradio.backportcore.supply.tile.client.SuppliedTilesClient;

import net.minecraft.block.Block;
import net.minecraft.block.BlockTorch;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.Random;

/**
 * Core's soul and copper torches and soul campfire.
 * <ul>
 * <li><b>Torches</b>: 1.12.2's torch with today's light (soul 10, copper 14), model and flame. One block for the floor
 * and the wall, as 1.12.2's torch and the family's soul and copper torches are: today's {@code soul_wall_torch} and
 * {@code copper_wall_torch} are this block with their facing ({@code ModernPalette}). So it is placed facing the way
 * the structure says, gives light and pops off without support, all 1.12.2's torch code.</li>
 * <li><b>Soul campfire</b> (Nether Update's layout: facing, lit, signal fire; its tile keys {@code Items},
 * {@code CookingTimes}, {@code CookingTotalTimes}): Core's campfire (shared/campfire, every behavior of it) with
 * light 10, two points of fire damage and today's soul look; drops soul soil when some mod has it.</li>
 * </ul>
 *
 * @since 1.6.0
 */
public final class SuppliedLights {

    private SuppliedLights() {
    }

    public static final class Torch extends BlockTorch {
        /** True for the soul torch's flame, false for the copper torch's. */
        public final boolean soul;

        public Torch(boolean soul) {
            this.soul = soul;
            setHardness(0.0F);
            setSoundType(SoundType.WOOD);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random rand) {
            EnumFacing facing = state.getValue(FACING);
            double x = pos.getX() + 0.5D;
            double y = pos.getY() + 0.7D;
            double z = pos.getZ() + 0.5D;
            if (facing.getAxis().isHorizontal()) {
                EnumFacing back = facing.getOpposite();
                x += 0.27D * back.getXOffset();
                y += 0.22D;
                z += 0.27D * back.getZOffset();
            }
            world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, x, y, z, 0.0D, 0.0D, 0.0D);
            SuppliedTilesClient.flame(world, x, y, z, this.soul);
        }
    }

    public static final class SoulCampfire extends BlockCampfire {
        @Override
        @SuppressWarnings("deprecation")
        public int getLightValue(IBlockState state) {
            return state.getValue(LIT) ? 10 : 0;
        }

        @Override
        public int getLightValue(IBlockState state, IBlockAccess world, BlockPos pos) {
            return getLightValue(state);
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return new SoulCampfireTile();
        }

        @Override
        public void onEntityCollision(World world, BlockPos pos, IBlockState state, Entity entity) {
            if (!entity.isImmuneToFire() && state.getValue(LIT) && entity instanceof EntityLivingBase
                    && !EnchantmentHelper.hasFrostWalkerEnchantment((EntityLivingBase) entity)) {
                entity.attackEntityFrom(DamageSource.IN_FIRE, 2.0F);
            }
        }

        /** Today's: one soul soil, Core's or a backport's, when this game has it. */
        @Override
        public void getDrops(NonNullList<ItemStack> drops, IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
            Block soil = SuppliedBlocks.block("soul_soil");
            if (soil == null) {
                ResourceLocation nu = new ResourceLocation("netherupdatebackport", "soul_soil");
                soil = ForgeRegistries.BLOCKS.containsKey(nu) ? ForgeRegistries.BLOCKS.getValue(nu) : null;
            }
            Item item = soil == null ? null : Item.getItemFromBlock(soil);
            if (item != null && item != Items.AIR) {
                drops.add(new ItemStack(item));
            }
        }

        @Override
        protected ItemStack getSilkTouchDrop(IBlockState state) {
            return new ItemStack(this);
        }

        @Override
        public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos,
                                      EntityPlayer player) {
            return new ItemStack(this);
        }
    }

    /** Nether Update's {@code soul_campfire} tile: Core's campfire tile, which has the same keys. */
    public static final class SoulCampfireTile extends TileEntityCampfire {
    }
}
