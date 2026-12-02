package com.exiledradio.backportcore.shape;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraftforge.common.property.IExtendedBlockState;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * A shape for every state of one block, worked out once (today's per-state shape cache, as {@code getShapeForEachState}).
 * Every state the block's container holds is computed when it is made, so lookups never build a shape and never write;
 * safe from any thread. Make it once the block's state container exists (in the constructor, after
 * {@code setDefaultState}, or lazily on first use).
 *
 * <pre>{@code
 * private final StateShapes shapes = StateShapes.of(this, s -> BY_FACING.get(s.getValue(FACING)));
 * public Shape getShape(IBlockState s, IBlockAccess w, BlockPos p) { return shapes.get(s); }
 * }</pre>
 */
public final class StateShapes {

    private final Map<IBlockState, Shape> shapes;
    private final Function<IBlockState, Shape> compute;

    private StateShapes(Map<IBlockState, Shape> shapes, Function<IBlockState, Shape> compute) {
        this.shapes = shapes;
        this.compute = compute;
    }

    /** {@code compute} for every state of {@code block} (actual-state properties included: they are states too). */
    public static StateShapes of(Block block, Function<IBlockState, Shape> compute) {
        Map<IBlockState, Shape> map = new IdentityHashMap<IBlockState, Shape>();
        for (IBlockState state : block.getBlockState().getValidStates()) {
            Shape s = compute.apply(state);
            map.put(state, s == null ? Shapes.empty() : s);
        }
        return new StateShapes(map, compute);
    }

    /** The state's shape. An extended state uses its clean state; a state of another block is computed (not stored). */
    public Shape get(IBlockState state) {
        Shape s = this.shapes.get(state);
        if (s != null) {
            return s;
        }
        if (state instanceof IExtendedBlockState) {
            s = this.shapes.get(((IExtendedBlockState) state).getClean());
            if (s != null) {
                return s;
            }
        }
        s = this.compute.apply(state);
        return s == null ? Shapes.empty() : s;
    }

    /** How many states are stored. */
    public int size() {
        return this.shapes.size();
    }
}
