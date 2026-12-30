package com.exiledradio.backportcore.entity;

import net.minecraft.block.BlockDoor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

/**
 * Doors as mobs see them.
 *
 * <p>A door that opens by hand is a wooden door to them, whatever it is made of ({@link HandOpenedDoor}; P186 for their
 * path, P187 for the tasks that open and break doors). 1.12.2 goes by the material.
 *
 * <p>An open door is open for a mob's path (patch P186). 1.12.2 keeps "open" in a door's lower half only, and its path
 * search reads the upper half as a closed door: a mob that cannot open doors never walks through an open one (a zombie
 * stands outside a house with its door wide open). Both halves have said it since 1.13.
 *
 * @since 1.9.0
 */
public final class DoorPath {

    /** Off for a self-test's comparison with 1.12.2. */
    private static volatile boolean on = true;

    private DoorPath() {
    }

    /** @return whether mobs may open or break this door: today's {@code DoorBlock.isWoodenDoor} */
    public static boolean opensByHand(IBlockState state) {
        return state.getBlock() instanceof BlockDoor && material(state) == Material.WOOD;
    }

    /** P186 and P187: the material a mob judges a block by, wood for a {@link HandOpenedDoor}. */
    public static Material material(IBlockState state) {
        return on && state.getBlock() instanceof HandOpenedDoor ? Material.WOOD : state.getMaterial();
    }

    /** P186, {@code WalkNodeProcessor.getPathNodeTypeRaw}: an upper half as open as its lower one. */
    public static IBlockState state(IBlockState state, IBlockAccess world, int x, int y, int z) {
        if (state.getBlock() instanceof BlockDoor && on && state.getValue(BlockDoor.HALF) == BlockDoor.EnumDoorHalf.UPPER) {
            IBlockState lower = world.getBlockState(new BlockPos(x, y - 1, z));
            if (lower.getBlock() == state.getBlock()) {
                return state.withProperty(BlockDoor.OPEN, lower.getValue(BlockDoor.OPEN));
            }
        }
        return state;
    }

    public static void setOn(boolean value) {
        on = value;
    }
}
