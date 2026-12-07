package com.exiledradio.backportcore.compat.client;

import com.exiledradio.backportcore.BackportCore;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

import java.lang.reflect.Field;
import java.util.Map;

/**
 * Patch P136 (asm/FbpPlaceLightTransformer): Fancy Block Particles' place animation keeps the placed block's light.
 *
 * <p>FBP animates a placed block by swapping it, on the client only, for its {@code FBPAnimationDummyBlock} until the
 * animation lands (half a second), and it resets the chunk's relight checks. The dummy has no light and no opacity, so
 * a torch goes dark the moment it is placed and lights again when it lands, and a solid block lets light through for
 * that time. With Core's light engine the server's light (the torch lit) also reaches the client during the animation
 * ({@code light.LightUpdates}), so the client flips between the two: the light flickers.
 *
 * <p>The dummy's position-aware light value and opacity answer for the block it stands in for (FBP keeps it in {@code
 * blockNodes}, by position), so the light never changes while the animation runs. Anything unexpected: the dummy's
 * own values, as before.
 */
public final class FbpPlaceLight {

    private static Field nodesField;
    private static Field stateField;
    private static boolean failed;

    private FbpPlaceLight() {
    }

    /** {@code FBPAnimationDummyBlock.getLightValue(IBlockState, IBlockAccess, BlockPos)}. */
    @SuppressWarnings("deprecation")
    public static int lightValue(Block dummy, IBlockState state, IBlockAccess world, BlockPos pos) {
        IBlockState real = real(dummy, pos);
        if (real != null) {
            try {
                return real.getLightValue(world, pos);
            } catch (RuntimeException e) {
                // A block that reads its tile entity, which the dummy's position does not hold the same way.
                return real.getLightValue();
            }
        }
        return dummy.getLightValue(state);
    }

    /** {@code FBPAnimationDummyBlock.getLightOpacity(IBlockState, IBlockAccess, BlockPos)}. */
    @SuppressWarnings("deprecation")
    public static int lightOpacity(Block dummy, IBlockState state, IBlockAccess world, BlockPos pos) {
        IBlockState real = real(dummy, pos);
        if (real != null) {
            try {
                return real.getLightOpacity(world, pos);
            } catch (RuntimeException e) {
                return real.getLightOpacity();
            }
        }
        return dummy.getLightOpacity(state);
    }

    /** The state FBP's dummy stands in for at the position, or null. */
    private static IBlockState real(Block dummy, BlockPos pos) {
        if (failed || pos == null) {
            return null;
        }
        try {
            if (nodesField == null) {
                nodesField = dummy.getClass().getField("blockNodes");
            }
            Object nodes = nodesField.get(dummy);
            if (!(nodes instanceof Map)) {
                return null;
            }
            Object node = ((Map<?, ?>) nodes).get(pos);
            if (node == null) {
                return null;
            }
            if (stateField == null) {
                stateField = node.getClass().getField("state");
            }
            Object state = stateField.get(node);
            if (state instanceof IBlockState && ((IBlockState) state).getBlock() != dummy) {
                return (IBlockState) state;
            }
            return null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            failed = true;
            BackportCore.LOGGER.warn("Fancy Block Particles' place animation: could not read the block it stands in for; "
                    + "its light stays FBP's own", e);
            return null;
        }
    }
}
