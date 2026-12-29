package com.exiledradio.backportcore.supply.tile;

import com.exiledradio.backportcore.supply.SuppliedSounds;
import com.exiledradio.backportcore.waterlog.Waterloggable;

import net.minecraft.block.Block;
import net.minecraft.block.BlockChest;
import net.minecraft.block.BlockContainer;
import net.minecraft.block.BlockDirectional;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.ContainerChest;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.inventory.InventoryLargeChest;
import net.minecraft.inventory.ItemStackHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemFood;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityChest;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.tileentity.TileEntityLockableLoot;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.Mirror;
import net.minecraft.util.NonNullList;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.EnumHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.oredict.OreDictionary;

import javax.annotation.Nullable;
import java.util.Random;

/**
 * Core's barrel, copper chests, smoker and blast furnace: containers with their owners' metadata and tile keys.
 * <ul>
 * <li><b>Barrel</b> (Village &amp; Pillage's layout: facing in the low three bits, open in the fourth): 27 slots,
 * 1.12.2's chest screen, today's open and close sounds, its loot table filled on opening.</li>
 * <li><b>Copper chests</b> (Tricky Trials' layout: vanilla chest facing): 1.12.2's chest with today's copper model,
 * textures and sounds. Two of the same block pair into a double chest. They do not age, and waxing is not
 * possible: the oxidation, the waxing and the copper golem's sorting come with Tricky Trials.</li>
 * <li><b>Smoker and blast furnace</b> (Village &amp; Pillage's layout: facing, lit): 1.12.2's furnace screen and fuel,
 * cooking twice as fast and only food (smoker) or ores and metal (blast furnace), as today's do.</li>
 * </ul>
 *
 * @since 1.6.0
 */
public final class SuppliedContainers {

    private SuppliedContainers() {
    }

    private static void play(World world, BlockPos pos, String sound) {
        SoundEvent e = SuppliedSounds.sound(sound);
        world.playSound(null, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, e, SoundCategory.BLOCKS, 0.5F,
                world.rand.nextFloat() * 0.1F + 0.9F);
    }

    // ---- the barrel

    public static final class Barrel extends BlockContainer {
        public static final PropertyDirection FACING = BlockDirectional.FACING;
        public static final PropertyBool OPEN = PropertyBool.create("open");

        public Barrel() {
            super(Material.WOOD, MapColor.WOOD);
            setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP).withProperty(OPEN, false));
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, FACING, OPEN);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(FACING, EnumFacing.byIndex(meta & 7)).withProperty(OPEN, (meta & 8) != 0);
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return state.getValue(FACING).getIndex() | (state.getValue(OPEN) ? 8 : 0);
        }

        @Override
        public EnumBlockRenderType getRenderType(IBlockState state) {
            return EnumBlockRenderType.MODEL;
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return new BarrelTile();
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                        EnumFacing facing, float hitX, float hitY, float hitZ) {
            if (!world.isRemote) {
                TileEntity tile = world.getTileEntity(pos);
                if (tile instanceof BarrelTile) {
                    player.displayGUIChest((BarrelTile) tile);
                }
            }
            return true;
        }

        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ,
                                                int meta, EntityLivingBase placer) {
            return getDefaultState().withProperty(FACING, EnumFacing.getDirectionFromEntityLiving(pos, placer));
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity tile = world.getTileEntity(pos);
            if (tile instanceof IInventory) {
                InventoryHelper.dropInventoryItems(world, pos, (IInventory) tile);
                world.updateComparatorOutputLevel(pos, this);
            }
            super.breakBlock(world, pos, state);
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean hasComparatorInputOverride(IBlockState state) {
            return true;
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) {
            return Container.calcRedstone(world.getTileEntity(pos));
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withRotation(IBlockState state, Rotation rotation) {
            return state.withProperty(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withMirror(IBlockState state, Mirror mirror) {
            return state.withRotation(mirror.toRotation(state.getValue(FACING)));
        }
    }

    /** Village &amp; Pillage's keys: {@code Items}, or {@code LootTable} and {@code LootTableSeed}, and {@code CustomName}. */
    public static final class BarrelTile extends TileEntityLockableLoot {
        private NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
        private int viewers;

        @Override
        public int getSizeInventory() {
            return 27;
        }

        @Override
        public boolean isEmpty() {
            for (ItemStack s : this.items) {
                if (!s.isEmpty()) {
                    return false;
                }
            }
            return true;
        }

        @Override
        protected NonNullList<ItemStack> getItems() {
            return this.items;
        }

        @Override
        public int getInventoryStackLimit() {
            return 64;
        }

        @Override
        public String getName() {
            return hasCustomName() ? this.customName : "tile.backportcore.barrel.name";
        }

        @Override
        public Container createContainer(InventoryPlayer inventory, EntityPlayer player) {
            fillWithLoot(player);
            return new ContainerChest(inventory, this, player);
        }

        @Override
        public String getGuiID() {
            return "minecraft:chest";
        }

        @Override
        public void openInventory(EntityPlayer player) {
            if (!player.isSpectator()) {
                this.viewers = Math.max(0, this.viewers) + 1;
                if (this.viewers == 1) {
                    setOpen(true);
                }
            }
        }

        @Override
        public void closeInventory(EntityPlayer player) {
            if (!player.isSpectator()) {
                this.viewers--;
                if (this.viewers <= 0) {
                    this.viewers = 0;
                    setOpen(false);
                }
            }
        }

        private void setOpen(boolean open) {
            IBlockState state = this.world.getBlockState(this.pos);
            if (state.getBlock() instanceof Barrel && state.getValue(Barrel.OPEN) != open) {
                this.world.setBlockState(this.pos, state.withProperty(Barrel.OPEN, open), 3);
                play(this.world, this.pos, open ? "block.barrel.open" : "block.barrel.close");
            }
        }

        @Override
        public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
            return oldState.getBlock() != newState.getBlock();
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.items = NonNullList.withSize(27, ItemStack.EMPTY);
            if (!checkLootAndRead(tag)) {
                ItemStackHelper.loadAllItems(tag, this.items);
            }
            if (tag.hasKey("CustomName", 8)) {
                this.customName = tag.getString("CustomName");
            }
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            if (!checkLootAndWrite(tag)) {
                ItemStackHelper.saveAllItems(tag, this.items);
            }
            if (hasCustomName()) {
                tag.setString("CustomName", this.customName);
            }
            return tag;
        }
    }

    // ---- copper chests

    private static BlockChest.Type copperType;

    /** Core's own chest type: copper chests pair with copper chests, never with 1.12.2's chests. */
    static synchronized BlockChest.Type copperType() {
        if (copperType == null) {
            copperType = EnumHelper.addEnum(BlockChest.Type.class, "BACKPORTCORE_COPPER", new Class<?>[0]);
        }
        return copperType;
    }

    /** Today's names' stage: 0 copper, 1 exposed, 2 weathered, 3 oxidized; waxed or not. */
    public static int stage(String path) {
        return path.contains("oxidized") ? 3 : path.contains("weathered") ? 2 : path.contains("exposed") ? 1 : 0;
    }

    public static final class CopperChest extends BlockChest implements Waterloggable {
        public final int stage;
        private final MapColor color;

        public CopperChest(int stage, MapColor color) {
            super(copperType());
            this.stage = stage;
            this.color = color;
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return new CopperChestTile();
        }

        @Override
        @SuppressWarnings("deprecation")
        public MapColor getMapColor(IBlockState state, IBlockAccess world, BlockPos pos) {
            return this.color;
        }

        /** A pickaxe, as today's copper chest needs (1.12.2's chest material needs no tool). */
        @Override
        public boolean canHarvestBlock(IBlockAccess world, BlockPos pos, EntityPlayer player) {
            ItemStack held = player.getHeldItemMainhand();
            IBlockState state = world.getBlockState(pos);
            if (state.getBlock() != this) {
                state = getDefaultState();
            }
            return !held.isEmpty() && held.getItem().getHarvestLevel(held, "pickaxe", player, state) >= getHarvestLevel(state);
        }

        @Override
        @SuppressWarnings("deprecation")
        public float getPlayerRelativeBlockHardness(IBlockState state, EntityPlayer player, World world, BlockPos pos) {
            float hardness = state.getBlockHardness(world, pos);
            if (hardness < 0.0F) {
                return 0.0F;
            }
            return player.getDigSpeed(state, pos) / hardness / (canHarvestBlock(world, pos, player) ? 30.0F : 100.0F);
        }
    }

    /**
     * Tricky Trials' copper chest tile: 1.12.2's chest and its keys ({@code Items}, {@code LootTable},
     * {@code CustomName}), with today's copper sounds instead of the wooden chest's.
     */
    public static final class CopperChestTile extends TileEntityChest {
        private int sinceSync;

        @Override
        public String getName() {
            return hasCustomName() ? super.getName() : getBlockType().getTranslationKey() + ".name";
        }

        private String sound(boolean open) {
            int stage = getBlockType() instanceof CopperChest ? ((CopperChest) getBlockType()).stage : 0;
            String kind = stage == 3 ? "copper_chest_oxidized" : stage == 2 ? "copper_chest_weathered" : "copper_chest";
            return "block." + kind + (open ? ".open" : ".close");
        }

        /** 1.12.2's {@code TileEntityChest.update}, with this chest's sounds. */
        @Override
        public void update() {
            checkForAdjacentChests();
            int i = this.pos.getX();
            int j = this.pos.getY();
            int k = this.pos.getZ();
            this.sinceSync++;
            if (!this.world.isRemote && this.numPlayersUsing != 0 && (this.sinceSync + i + j + k) % 200 == 0) {
                this.numPlayersUsing = 0;
                for (EntityPlayer p : this.world.getEntitiesWithinAABB(EntityPlayer.class,
                        new AxisAlignedBB(i - 5.0F, j - 5.0F, k - 5.0F, i + 6.0F, j + 6.0F, k + 6.0F))) {
                    if (p.openContainer instanceof ContainerChest) {
                        IInventory inv = ((ContainerChest) p.openContainer).getLowerChestInventory();
                        if (inv == this || inv instanceof InventoryLargeChest && ((InventoryLargeChest) inv).isPartOfLargeChest(this)) {
                            this.numPlayersUsing++;
                        }
                    }
                }
            }
            this.prevLidAngle = this.lidAngle;
            if (this.numPlayersUsing > 0 && this.lidAngle == 0.0F && this.adjacentChestZNeg == null && this.adjacentChestXNeg == null) {
                playAt(i, j, k, sound(true));
            }
            if (this.numPlayersUsing == 0 && this.lidAngle > 0.0F || this.numPlayersUsing > 0 && this.lidAngle < 1.0F) {
                float before = this.lidAngle;
                this.lidAngle = Math.min(1.0F, this.lidAngle + (this.numPlayersUsing > 0 ? 0.1F : -0.1F));
                if (this.lidAngle < 0.5F && before >= 0.5F && this.adjacentChestZNeg == null && this.adjacentChestXNeg == null) {
                    playAt(i, j, k, sound(false));
                }
                if (this.lidAngle < 0.0F) {
                    this.lidAngle = 0.0F;
                }
            }
        }

        private void playAt(int i, int j, int k, String sound) {
            double x = i + 0.5D + (this.adjacentChestXPos != null ? 0.5D : 0.0D);
            double z = k + 0.5D + (this.adjacentChestZPos != null ? 0.5D : 0.0D);
            this.world.playSound(null, x, j + 0.5D, z, SuppliedSounds.sound(sound), SoundCategory.BLOCKS, 0.5F,
                    this.world.rand.nextFloat() * 0.1F + 0.9F);
        }
    }

    // ---- smoker and blast furnace

    public static final class Furnace extends BlockContainer {
        public static final PropertyDirection FACING = BlockHorizontal.FACING;
        public static final PropertyBool LIT = PropertyBool.create("lit");
        final boolean smoker;

        public Furnace(boolean smoker) {
            super(Material.ROCK, MapColor.STONE);
            this.smoker = smoker;
            setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(LIT, false));
        }

        @Override
        protected BlockStateContainer createBlockState() {
            return new BlockStateContainer(this, FACING, LIT);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) {
            return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3)).withProperty(LIT, (meta & 4) != 0);
        }

        @Override
        public int getMetaFromState(IBlockState state) {
            return state.getValue(FACING).getHorizontalIndex() | (state.getValue(LIT) ? 4 : 0);
        }

        @Override
        public EnumBlockRenderType getRenderType(IBlockState state) {
            return EnumBlockRenderType.MODEL;
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getLightValue(IBlockState state) {
            return state.getValue(LIT) ? 13 : 0;
        }

        @Override
        public int getLightValue(IBlockState state, IBlockAccess world, BlockPos pos) {
            return getLightValue(state);
        }

        @Override
        public TileEntity createNewTileEntity(World world, int meta) {
            return this.smoker ? new SmokerTile() : new BlastFurnaceTile();
        }

        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ,
                                                int meta, EntityLivingBase placer) {
            return getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                        EnumFacing facing, float hitX, float hitY, float hitZ) {
            if (!world.isRemote) {
                TileEntity tile = world.getTileEntity(pos);
                if (tile instanceof FurnaceTile) {
                    player.displayGUIChest((FurnaceTile) tile);
                }
            }
            return true;
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity tile = world.getTileEntity(pos);
            if (tile instanceof IInventory) {
                InventoryHelper.dropInventoryItems(world, pos, (IInventory) tile);
                world.updateComparatorOutputLevel(pos, this);
            }
            super.breakBlock(world, pos, state);
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean hasComparatorInputOverride(IBlockState state) {
            return true;
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) {
            return Container.calcRedstone(world.getTileEntity(pos));
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withRotation(IBlockState state, Rotation rotation) {
            return state.withProperty(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withMirror(IBlockState state, Mirror mirror) {
            return state.withRotation(mirror.toRotation(state.getValue(FACING)));
        }

        /** Today's smoke and sounds: a smoker's above it, a blast furnace's at its front. */
        @Override
        @SideOnly(Side.CLIENT)
        public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random rand) {
            if (!state.getValue(LIT)) {
                return;
            }
            double x = pos.getX() + 0.5D;
            double y = pos.getY();
            double z = pos.getZ() + 0.5D;
            if (rand.nextDouble() < 0.1D) {
                world.playSound(x, y, z, SuppliedSounds.sound(this.smoker ? "block.smoker.smoke" : "block.blastfurnace.fire_crackle"),
                        SoundCategory.BLOCKS, 1.0F, 1.0F, false);
            }
            if (this.smoker) {
                world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, x, y + 1.1D, z, 0.0D, 0.0D, 0.0D);
            } else {
                EnumFacing f = state.getValue(FACING);
                double side = rand.nextDouble() * 0.6D - 0.3D;
                double dx = f.getAxis() == EnumFacing.Axis.X ? f.getXOffset() * 0.52D : side;
                double dz = f.getAxis() == EnumFacing.Axis.Z ? f.getZOffset() * 0.52D : side;
                world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, x + dx, y + rand.nextDouble() * 9.0D / 16.0D, z + dz, 0.0D, 0.0D, 0.0D);
            }
        }
    }

    /**
     * Village &amp; Pillage's furnace tile: 1.12.2's furnace and its keys ({@code Items}, {@code BurnTime}, {@code CookTime},
     * {@code CookTimeTotal}, {@code CustomName}), cooking in 100 ticks and only what this kind of furnace takes. The
     * tick is its own: 1.12.2's swaps the block for a lit furnace.
     */
    public abstract static class FurnaceTile extends TileEntityFurnace {
        private static final int INPUT = 0;
        private static final int FUEL = 1;
        private static final int OUTPUT = 2;

        abstract boolean accepts(ItemStack input, ItemStack result);

        ItemStack result(ItemStack input) {
            ItemStack r = input.isEmpty() ? ItemStack.EMPTY : FurnaceRecipes.instance().getSmeltingResult(input);
            return !r.isEmpty() && accepts(input, r) ? r : ItemStack.EMPTY;
        }

        @Override
        public int getCookTime(ItemStack stack) {
            return 100;
        }

        @Override
        public String getName() {
            return hasCustomName() ? super.getName() : getBlockType().getTranslationKey() + ".name";
        }

        @Override
        public boolean isItemValidForSlot(int index, ItemStack stack) {
            return index == INPUT ? !result(stack).isEmpty() : super.isItemValidForSlot(index, stack);
        }

        @Override
        public void update() {
            boolean wasBurning = isBurning();
            boolean changed = false;
            if (isBurning()) {
                setField(0, getField(0) - 1);
            }
            if (!this.world.isRemote) {
                ItemStack fuel = getStackInSlot(FUEL);
                if (isBurning() || !fuel.isEmpty() && !getStackInSlot(INPUT).isEmpty()) {
                    if (!isBurning() && canSmelt()) {
                        int burn = getItemBurnTime(fuel);
                        if (burn > 0) {
                            setField(0, burn);
                            setField(1, burn);
                            changed = true;
                            Item item = fuel.getItem();
                            fuel.shrink(1);
                            if (fuel.isEmpty()) {
                                setInventorySlotContents(FUEL, item.getContainerItem(fuel));
                            }
                        }
                    }
                    if (isBurning() && canSmelt()) {
                        setField(2, getField(2) + 1);
                        if (getField(2) >= getField(3)) {
                            setField(2, 0);
                            setField(3, getCookTime(getStackInSlot(INPUT)));
                            smelt();
                            changed = true;
                        }
                    } else {
                        setField(2, 0);
                    }
                } else if (getField(2) > 0) {
                    setField(2, MathHelper.clamp(getField(2) - 2, 0, getField(3)));
                }
                if (wasBurning != isBurning()) {
                    changed = true;
                    IBlockState state = this.world.getBlockState(this.pos);
                    if (state.getBlock() instanceof Furnace) {
                        this.world.setBlockState(this.pos, state.withProperty(Furnace.LIT, isBurning()), 3);
                    }
                }
            }
            if (changed) {
                markDirty();
            }
        }

        private boolean canSmelt() {
            ItemStack r = result(getStackInSlot(INPUT));
            if (r.isEmpty()) {
                return false;
            }
            ItemStack out = getStackInSlot(OUTPUT);
            if (out.isEmpty()) {
                return true;
            }
            if (!out.isItemEqual(r)) {
                return false;
            }
            int total = out.getCount() + r.getCount();
            return total <= getInventoryStackLimit() && total <= out.getMaxStackSize();
        }

        private void smelt() {
            ItemStack input = getStackInSlot(INPUT);
            ItemStack r = result(input);
            ItemStack out = getStackInSlot(OUTPUT);
            if (out.isEmpty()) {
                setInventorySlotContents(OUTPUT, r.copy());
            } else {
                out.grow(r.getCount());
            }
            input.shrink(1);
        }

        @Override
        public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
            return oldState.getBlock() != newState.getBlock();
        }
    }

    /** Food only: {@code villagerbackport:smoker}. */
    public static final class SmokerTile extends FurnaceTile {
        @Override
        boolean accepts(ItemStack input, ItemStack result) {
            return result.getItem() instanceof ItemFood;
        }
    }

    /** Ores, raw metal and metal pieces: {@code villagerbackport:blast_furnace}. */
    public static final class BlastFurnaceTile extends FurnaceTile {
        @Override
        boolean accepts(ItemStack input, ItemStack result) {
            return named(input, "ore", "raw", "dust", "crushed") || named(result, "ingot", "nugget", "gem");
        }

        private static boolean named(ItemStack stack, String... prefixes) {
            if (stack.isEmpty()) {
                return false;
            }
            for (int id : OreDictionary.getOreIDs(stack)) {
                String n = OreDictionary.getOreName(id);
                for (String p : prefixes) {
                    if (n.startsWith(p)) {
                        return true;
                    }
                }
            }
            return false;
        }
    }
}
