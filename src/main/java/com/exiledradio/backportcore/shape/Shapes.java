package com.exiledradio.backportcore.shape;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Making {@link Shape}s, as today's {@code Shapes} and {@code Block.box}:
 *
 * <pre>{@code
 * static final Shape POST = Shapes.pixels(4, 2, 4, 12, 14, 12);
 * static final Shape BASE = Shapes.pixels(0, 0, 0, 16, 2, 16);
 * static final Shape COMMON = Shapes.or(BASE, POST);
 * static final Map<EnumFacing, Shape> BY_FACING = Shapes.rotateHorizontal(Shapes.or(COMMON, TOP_NORTH));
 * }</pre>
 */
public final class Shapes {

    private Shapes() {
    }

    /** No volume: nothing collides, nothing is drawn or hit. */
    public static Shape empty() {
        return Shape.EMPTY;
    }

    private static final Shape BLOCK = box(0, 0, 0, 1, 1, 1);

    /** The full block (today's {@code Shapes.block()}). */
    public static Shape block() {
        return BLOCK;
    }

    /**
     * A box in block units (0 to 1), today's {@code Shapes.box}. A box thinner than {@code 1.0E-7} on any axis is
     * {@link #empty()}, as today.
     */
    public static Shape box(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        if (maxX - minX < Shape.EPSILON || maxY - minY < Shape.EPSILON || maxZ - minZ < Shape.EPSILON) {
            return Shape.EMPTY;
        }
        return Shape.of(new double[] {minX, maxX}, new double[] {minY, maxY}, new double[] {minZ, maxZ}, new boolean[] {true});
    }

    /** A box in pixels (0 to 16), today's {@code Block.box}. */
    public static Shape pixels(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        return box(minX / 16.0, minY / 16.0, minZ / 16.0, maxX / 16.0, maxY / 16.0, maxZ / 16.0);
    }

    /** 1.12.2's box as a shape. */
    public static Shape of(AxisAlignedBB box) {
        return box(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
    }

    /** The union of the given boxes. */
    public static Shape fromBoxes(Collection<AxisAlignedBB> boxes) {
        List<Shape> parts = new ArrayList<Shape>();
        for (AxisAlignedBB b : boxes) {
            parts.add(of(b));
        }
        return union(parts.toArray(new Shape[0]));
    }

    /** The union of the shapes (today's {@code Shapes.or}). */
    public static Shape or(Shape first, Shape... more) {
        Shape out = first;
        for (Shape s : more) {
            out = join(out, s, BooleanOp.OR);
        }
        return out;
    }

    static Shape union(Shape[] all) {
        if (all.length == 0) {
            return Shape.EMPTY;
        }
        return or(all[0], Arrays.copyOfRange(all, 1, all.length));
    }

    /**
     * The two shapes combined cell by cell with {@code op} (today's {@code Shapes.join}): {@code join(a, b, ONLY_FIRST)}
     * cuts {@code b} out of {@code a}. An op that is true where both are empty would fill all of space, and throws.
     */
    public static Shape join(Shape a, Shape b, BooleanOp op) {
        if (op.apply(false, false)) {
            throw new IllegalArgumentException("join: an op true where both shapes are empty has no bounds");
        }
        double[] xs = merge(a.xs, b.xs);
        double[] ys = merge(a.ys, b.ys);
        double[] zs = merge(a.zs, b.zs);
        int nx = Math.max(0, xs.length - 1);
        int ny = Math.max(0, ys.length - 1);
        int nz = Math.max(0, zs.length - 1);
        if (nx == 0 || ny == 0 || nz == 0) {
            return Shape.EMPTY;
        }
        boolean[] cells = new boolean[nx * ny * nz];
        for (int i = 0; i < nx; i++) {
            double x = (xs[i] + xs[i + 1]) * 0.5;
            for (int j = 0; j < ny; j++) {
                double y = (ys[j] + ys[j + 1]) * 0.5;
                for (int k = 0; k < nz; k++) {
                    double z = (zs[k] + zs[k + 1]) * 0.5;
                    cells[(i * ny + j) * nz + k] = op.apply(a.contains(x, y, z), b.contains(x, y, z));
                }
            }
        }
        return Shape.of(xs, ys, zs, cells);
    }

    /** True when {@code join(a, b, op)} would not be empty (today's {@code Shapes.joinIsNotEmpty}). */
    public static boolean joinIsNotEmpty(Shape a, Shape b, BooleanOp op) {
        return !join(a, b, op).isEmpty();
    }

    /**
     * A shape drawn facing north, turned to each horizontal facing (today's {@code Shapes.rotateHorizontal}): the map
     * holds NORTH, EAST, SOUTH and WEST, and cannot be changed.
     */
    public static Map<EnumFacing, Shape> rotateHorizontal(Shape north) {
        Map<EnumFacing, Shape> out = new EnumMap<EnumFacing, Shape>(EnumFacing.class);
        for (EnumFacing f : EnumFacing.HORIZONTALS) {
            out.put(f, north.facing(f));
        }
        return Collections.unmodifiableMap(out);
    }

    /** A shape drawn facing north, turned to all six facings (today's {@code Shapes.rotateAll}); see {@link Shape#facing}. */
    public static Map<EnumFacing, Shape> rotateAll(Shape north) {
        Map<EnumFacing, Shape> out = new EnumMap<EnumFacing, Shape>(EnumFacing.class);
        for (EnumFacing f : EnumFacing.values()) {
            out.put(f, north.facing(f));
        }
        return Collections.unmodifiableMap(out);
    }

    /** The sorted union of two coordinate lists, values closer than {@code EPSILON} taken as one. */
    private static double[] merge(double[] a, double[] b) {
        double[] all = new double[a.length + b.length];
        System.arraycopy(a, 0, all, 0, a.length);
        System.arraycopy(b, 0, all, a.length, b.length);
        Arrays.sort(all);
        int n = 0;
        for (int i = 0; i < all.length; i++) {
            if (n == 0 || all[i] - all[n - 1] > Shape.EPSILON) {
                all[n++] = all[i];
            }
        }
        return Arrays.copyOf(all, n);
    }
}
