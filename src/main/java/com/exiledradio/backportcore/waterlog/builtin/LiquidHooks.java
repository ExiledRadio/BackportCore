package com.exiledradio.backportcore.waterlog.builtin;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.NumberInvalidException;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.template.PlacementSettings;
import net.minecraft.world.gen.structure.template.Template;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.BlockFluidBase;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

import javax.annotation.Nullable;

/**
 * What the patches for kept liquids call besides {@link WaterHooks} (P474 to P484, {@code asm.KeptLiquidTransformer}): other
 * mods' fluids, the light of kept lava, entities, fire, redstone, structures and {@code /clone}. Every hook answers as if
 * unpatched where no liquid is kept.
 */
public final class LiquidHooks {

    private LiquidHooks() {
    }

    // ---- P474: other mods' fluids ----

    /** {@code BlockFluidBase}'s static reads, which name no block that asks: the other mod's fluid a block keeps, or the block. */
    public static IBlockState anyFluid(IBlockAccess access, BlockPos pos) {
        IBlockState state = access.getBlockState(pos);
        if (!ChunkWater.anyLiquidKept() || !BuiltinWater.active() || state.getMaterial().isLiquid() || !Holders.holds(state.getBlock())) {
            return state;
        }
        IBlockState kept = BuiltinWater.liquid(access, pos);
        return kept != null && kept.getBlock() instanceof BlockFluidBase ? kept : state;
    }

    /** {@code world.setBlockState(pos, state)} of a fluid's own code. */
    public static boolean set(World world, BlockPos pos, IBlockState state, Block liquid) {
        return LiquidFlow.set(world, pos, state, 3, liquid);
    }

    /** {@code world.setBlockState(pos, state, flags)} of a liquid's own code. */
    public static boolean set(World world, BlockPos pos, IBlockState state, int flags, Block liquid) {
        return LiquidFlow.set(world, pos, state, flags, liquid);
    }

    /** {@code world.setBlockToAir(pos)} of a liquid's own code. */
    public static boolean clear(World world, BlockPos pos, Block liquid) {
        return LiquidFlow.set(world, pos, Blocks.AIR.getDefaultState(), 3, liquid);
    }

    /** {@code world.isAirBlock(pos)} of a liquid's own code. */
    public static boolean isAir(IBlockAccess access, BlockPos pos, Block liquid) {
        IBlockState state = WaterHooks.view(access, pos, liquid);
        return state.getBlock().isAir(state, access, pos);
    }

    // ---- P476: light ----

    /** {@code state.getLightValue(world, pos)} in the light engines: a block that keeps a glowing liquid glows as much. */
    public static int lightValue(IBlockState state, IBlockAccess access, BlockPos pos) {
        int own = state.getLightValue(access, pos);
        IBlockState kept = own < 15 ? keptIn(state, access, pos) : null;
        return kept == null ? own : Math.max(own, kept.getLightValue(access, pos));
    }

    /** {@link #lightValue(IBlockState, IBlockAccess, BlockPos)} where vanilla asks the block. */
    public static int lightValue(Block block, IBlockState state, IBlockAccess access, BlockPos pos) {
        return lightValue(state, access, pos);
    }

    /** @return the liquid other than a water source this block keeps, or null; costs nothing while no block keeps one */
    @Nullable
    private static IBlockState keptIn(IBlockState state, IBlockAccess access, BlockPos pos) {
        if (!ChunkWater.anyLiquidKept() || !BuiltinWater.active() || state.getMaterial().isLiquid() || !Holders.holds(state.getBlock())) {
            return null;
        }
        IBlockState kept = BuiltinWater.liquid(access, pos);
        return kept == LiquidStates.WATER ? null : kept;
    }

    // ---- P477: entities; P478: fire; P480: redstone ----

    /** {@code Entity.doBlockCollisions}: an entity in a block that keeps another mod's fluid is touched by that fluid too. */
    public static void collide(Block block, World world, BlockPos pos, IBlockState state, Entity entity) {
        block.onEntityCollision(world, pos, state, entity);
        IBlockState kept = keptIn(state, world, pos);
        if (kept != null && entity.getEntityBoundingBox().minY < pos.getY() + LiquidFlow.height(world, pos, kept)) {
            kept.getBlock().onEntityCollision(world, pos, kept, entity);
        }
    }

    /** {@code BlockFire}: how well a block burns. One that keeps water or another liquid that is not hot does not. */
    public static int flammability(Block block, IBlockAccess access, BlockPos pos, EnumFacing face) {
        return isSoaked(block, access, pos) ? 0 : block.getFlammability(access, pos, face);
    }

    public static int fireSpreadSpeed(Block block, IBlockAccess access, BlockPos pos, EnumFacing face) {
        return isSoaked(block, access, pos) ? 0 : block.getFireSpreadSpeed(access, pos, face);
    }

    public static boolean flammable(Block block, IBlockAccess access, BlockPos pos, EnumFacing face) {
        return !isSoaked(block, access, pos) && block.isFlammable(access, pos, face);
    }

    private static boolean isSoaked(Block block, IBlockAccess access, BlockPos pos) {
        if (!BuiltinWater.active() || !Holders.holds(block)) {
            return false;
        }
        IBlockState kept = BuiltinWater.liquid(access, pos);
        return kept != null && !LiquidStates.isHot(kept);
    }

    /** End of {@code World.getRedstonePower}: a fluid that gives redstone power gives it from inside a block too. */
    public static int power(int own, World world, BlockPos pos, EnumFacing facing) {
        if (own >= 15 || !ChunkWater.anyLiquidKept()) {
            return own;
        }
        IBlockState kept = keptIn(world.getBlockState(pos), world, pos);
        return kept == null || !kept.canProvidePower() ? own : Math.max(own, kept.getWeakPower(world, pos, facing));
    }

    // ---- P481, P482: structure blocks and /clone ----

    /** The name of the liquids in a saved structure, beside vanilla's own entries. */
    private static final String STRUCTURE_LIQUIDS = "backportcore:liquids";

    /** What each structure's blocks keep, by the position inside it. */
    private static final Map<Template, Map<BlockPos, IBlockState>> STRUCTURES =
            Collections.synchronizedMap(new WeakHashMap<Template, Map<BlockPos, IBlockState>>());

    /** @return every liquid kept in the box, by position */
    private static Map<BlockPos, IBlockState> liquidsIn(World world, BlockPos from, BlockPos to) {
        Map<BlockPos, IBlockState> out = new HashMap<BlockPos, IBlockState>();
        for (int cx = from.getX() >> 4; cx <= to.getX() >> 4; cx++) {
            for (int cz = from.getZ() >> 4; cz <= to.getZ() >> 4; cz++) {
                ChunkWater store = WaterStore.of(world, cx, cz);
                if (store == null || store.isDry()) {
                    continue;
                }
                for (BlockPos pos : store.positions()) {
                    addInside(out, pos, LiquidStates.WATER, from, to);
                }
                for (Map.Entry<BlockPos, IBlockState> e : store.liquids().entrySet()) {
                    addInside(out, e.getKey(), e.getValue(), from, to);
                }
            }
        }
        return out;
    }

    private static void addInside(Map<BlockPos, IBlockState> out, BlockPos pos, IBlockState liquid, BlockPos from, BlockPos to) {
        if (pos.getX() >= from.getX() && pos.getX() <= to.getX() && pos.getY() >= from.getY() && pos.getY() <= to.getY()
                && pos.getZ() >= from.getZ() && pos.getZ() <= to.getZ()) {
            out.put(pos, liquid);
        }
    }

    /** End of {@code Template.takeBlocksFromWorld}: a structure block saves the liquids with the blocks. */
    public static void saved(Template template, World world, BlockPos start, BlockPos size) {
        STRUCTURES.remove(template);
        if (!BuiltinWater.active() || size.getX() < 1 || size.getY() < 1 || size.getZ() < 1) {
            return;
        }
        Map<BlockPos, IBlockState> inside = new HashMap<BlockPos, IBlockState>();
        for (Map.Entry<BlockPos, IBlockState> e : liquidsIn(world, start, start.add(size.getX() - 1, size.getY() - 1, size.getZ() - 1)).entrySet()) {
            inside.put(e.getKey().subtract(start), e.getValue());
        }
        if (!inside.isEmpty()) {
            STRUCTURES.put(template, inside);
        }
    }

    /** End of {@code Template.writeToNBT}. */
    public static NBTTagCompound written(NBTTagCompound nbt, Template template) {
        Map<BlockPos, IBlockState> inside = STRUCTURES.get(template);
        if (inside != null) {
            NBTTagList list = new NBTTagList();
            for (Map.Entry<BlockPos, IBlockState> e : inside.entrySet()) {
                NBTTagCompound tag = new NBTTagCompound();
                tag.setLong("pos", e.getKey().toLong());
                tag.setString("id", String.valueOf(e.getValue().getBlock().getRegistryName()));
                tag.setInteger("meta", e.getValue().getBlock().getMetaFromState(e.getValue()));
                list.appendTag(tag);
            }
            nbt.setTag(STRUCTURE_LIQUIDS, list);
        }
        return nbt;
    }

    /** End of {@code Template.read}. */
    public static void read(Template template, NBTTagCompound nbt) {
        STRUCTURES.remove(template);
        NBTTagList list = nbt.getTagList(STRUCTURE_LIQUIDS, Constants.NBT.TAG_COMPOUND);
        Map<BlockPos, IBlockState> inside = new HashMap<BlockPos, IBlockState>();
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            IBlockState liquid = LiquidStates.read(tag.getString("id"), tag.getInteger("meta"));
            if (liquid != null) {
                inside.put(BlockPos.fromLong(tag.getLong("pos")), liquid);
            }
        }
        if (!inside.isEmpty()) {
            STRUCTURES.put(template, inside);
        }
    }

    /** End of {@code Template.addBlocksToWorld}: the blocks it placed get the liquids they were saved with. */
    public static void placed(Template template, World world, BlockPos origin, PlacementSettings placement, int flags) {
        Map<BlockPos, IBlockState> inside = STRUCTURES.get(template);
        if (inside == null || !BuiltinWater.active(world)) {
            return;
        }
        StructureBoundingBox box = placement.getBoundingBox();
        for (Map.Entry<BlockPos, IBlockState> e : inside.entrySet()) {
            BlockPos pos = Template.transformedBlockPos(placement, e.getKey()).add(origin);
            if (box == null || box.isVecInside(pos)) {
                give(world, pos, e.getValue(), flags);
            }
        }
    }

    private static void give(World world, BlockPos pos, IBlockState liquid, int flags) {
        if (!world.getBlockState(pos).getMaterial().isLiquid() && BuiltinWater.liquid(world, pos) != liquid) {
            WaterBuckets.Backend.INSTANCE.setLiquid(world, pos, liquid, flags);
        }
    }

    /** The liquids {@code /clone} is copying on this thread, or none. */
    private static final ThreadLocal<Copied> COPYING = new ThreadLocal<Copied>();

    /** What {@code /clone} is about to copy, taken before it runs: a move clears the source first. */
    private static final class Copied {
        private final Map<BlockPos, IBlockState> liquids;
        private final Map<BlockPos, IBlockState> blocks = new HashMap<BlockPos, IBlockState>();
        private final BlockPos offset;

        Copied(World world, Map<BlockPos, IBlockState> liquids, BlockPos offset) {
            this.liquids = liquids;
            this.offset = offset;
            for (BlockPos pos : liquids.keySet()) {
                this.blocks.put(pos, world.getBlockState(pos));
            }
        }
    }

    /** Head of {@code CommandClone.execute}: remembers the liquids for {@link #cloned}. */
    public static void beforeClone(ICommandSender sender, String[] args) {
        COPYING.remove();
        if (!BuiltinWater.active() || args.length < 9) {
            return;
        }
        try {
            BlockPos one = CommandBase.parseBlockPos(sender, args, 0, false);
            BlockPos two = CommandBase.parseBlockPos(sender, args, 3, false);
            BlockPos target = CommandBase.parseBlockPos(sender, args, 6, false);
            BlockPos from = new BlockPos(Math.min(one.getX(), two.getX()), Math.min(one.getY(), two.getY()), Math.min(one.getZ(), two.getZ()));
            BlockPos to = new BlockPos(Math.max(one.getX(), two.getX()), Math.max(one.getY(), two.getY()), Math.max(one.getZ(), two.getZ()));
            Map<BlockPos, IBlockState> liquids = liquidsIn(sender.getEntityWorld(), from, to);
            if (!liquids.isEmpty()) {
                COPYING.set(new Copied(sender.getEntityWorld(), liquids, target.subtract(from)));
            }
        } catch (NumberInvalidException e) {
            // The command itself says what is wrong with its arguments.
            COPYING.remove();
        }
    }

    /** The end of {@code CommandClone.execute}: the copies get the liquids of the blocks they were made from. */
    public static void cloned(ICommandSender sender) {
        Copied copied = COPYING.get();
        COPYING.remove();
        if (copied == null) {
            return;
        }
        World world = sender.getEntityWorld();
        for (Map.Entry<BlockPos, IBlockState> e : copied.liquids.entrySet()) {
            BlockPos pos = e.getKey().add(copied.offset);
            if (world.getBlockState(pos) == copied.blocks.get(e.getKey())) {
                give(world, pos, e.getValue(), 2);
            }
        }
    }
}
