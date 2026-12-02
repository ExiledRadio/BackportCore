package com.exiledradio.backportcore.shape;

import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * A block's shape made of any number of boxes: today's {@code VoxelShape} on 1.12.2. Coordinates are in block units
 * (0 to 1 is one block; a shape may reach past that, as today's lectern does). Immutable and safe to share between
 * threads; build shapes once (in a static field or a {@link StateShapes}) and reuse them.
 *
 * <p>Held as a grid: the distinct x, y and z coordinates of its boxes and which cells between them are filled. The
 * grid is always minimal (no coordinate a shape could do without), so two shapes covering the same space are
 * {@link #equals equal} however they were built. {@link #toBoxes()} gives the fewest boxes the greedy merge finds,
 * which is what collision and ray tracing use.
 *
 * <p>Make shapes with {@link Shapes}; this class has the queries and the transforms.
 */
public final class Shape {

    /** Coordinates closer than this are the same (today's {@code Shapes.EPSILON}). */
    static final double EPSILON = 1.0E-7;

    final double[] xs;
    final double[] ys;
    final double[] zs;
    /** Cells, index {@code (x * ny + y) * nz + z}. */
    final boolean[] cells;
    final int nx;
    final int ny;
    final int nz;

    private volatile List<AxisAlignedBB> boxes;
    private final AxisAlignedBB bounds;

    static final Shape EMPTY = new Shape(new double[0], new double[0], new double[0], new boolean[0]);

    private Shape(double[] xs, double[] ys, double[] zs, boolean[] cells) {
        this.xs = xs;
        this.ys = ys;
        this.zs = zs;
        this.cells = cells;
        this.nx = Math.max(0, xs.length - 1);
        this.ny = Math.max(0, ys.length - 1);
        this.nz = Math.max(0, zs.length - 1);
        this.bounds = this.nx == 0 ? null
                : new AxisAlignedBB(xs[0], ys[0], zs[0], xs[this.nx], ys[this.ny], zs[this.nz]);
    }

    /** A grid made minimal: empty outer slabs dropped, equal neighboring slabs merged. */
    static Shape of(double[] xs, double[] ys, double[] zs, boolean[] cells) {
        Grid g = new Grid(xs, ys, zs, cells);
        for (int axis = 0; axis < 3; axis++) {
            g = g.simplify(axis);
            if (g == null) {
                return EMPTY;
            }
        }
        return new Shape(g.c[0], g.c[1], g.c[2], g.cells);
    }

    // ---- queries

    /** True when the shape has no volume (today's {@code isEmpty}). */
    public boolean isEmpty() {
        return this.nx == 0;
    }

    /**
     * The smallest box round the whole shape, in block units; {@code null} (1.12.2's {@code Block.NULL_AABB}) when the
     * shape is empty.
     */
    @Nullable
    public AxisAlignedBB bounds() {
        return this.bounds;
    }

    /** The shape as boxes, in block units: the fewest the greedy merge finds (today's {@code toAabbs}). Unmodifiable. */
    public List<AxisAlignedBB> toBoxes() {
        List<AxisAlignedBB> b = this.boxes;
        if (b == null) {
            b = Collections.unmodifiableList(mergeBoxes());
            this.boxes = b;
        }
        return b;
    }

    /** True when the point (block units) is inside the shape; a point on its surface counts as outside on its max sides. */
    public boolean contains(double x, double y, double z) {
        int i = find(this.xs, x);
        int j = find(this.ys, y);
        int k = find(this.zs, z);
        return i >= 0 && j >= 0 && k >= 0 && filled(i, j, k);
    }

    /** True when the shape covers the whole of the given face of the block (a full, sturdy face). */
    public boolean isFaceFull(EnumFacing face) {
        if (isEmpty()) {
            return false;
        }
        int axis = face.getAxis().ordinal();
        double[] own = coords(axis);
        boolean positive = face.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE;
        if (positive ? Math.abs(own[own.length - 1] - 1.0) > EPSILON : Math.abs(own[0]) > EPSILON) {
            return false;
        }
        for (int other = 0; other < 3; other++) {
            if (other != axis) {
                double[] c = coords(other);
                if (Math.abs(c[0]) > EPSILON || Math.abs(c[c.length - 1] - 1.0) > EPSILON) {
                    return false;
                }
            }
        }
        int slab = positive ? own.length - 2 : 0;
        for (int i = 0; i < this.nx; i++) {
            for (int j = 0; j < this.ny; j++) {
                for (int k = 0; k < this.nz; k++) {
                    int s = axis == 0 ? i : axis == 1 ? j : k;
                    if (s == slab && !filled(i, j, k)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** 1.12.2's face shape for this shape: {@code SOLID} when the face is full, else {@code UNDEFINED}. */
    public BlockFaceShape faceShape(EnumFacing face) {
        return isFaceFull(face) ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
    }

    /**
     * Traces from {@code start} to {@code end} (world coordinates) through this shape placed at {@code pos}: the
     * nearest hit to {@code start}, or {@code null}. Its {@code subHit} is the index of the box hit in
     * {@link #toBoxes()}. As 1.12.2's own block traces, a start already inside a box does not hit that box.
     */
    @Nullable
    public RayTraceResult clip(Vec3d start, Vec3d end, BlockPos pos) {
        if (isEmpty()) {
            return null;
        }
        Vec3d from = start.subtract(pos.getX(), pos.getY(), pos.getZ());
        Vec3d to = end.subtract(pos.getX(), pos.getY(), pos.getZ());
        List<AxisAlignedBB> list = toBoxes();
        RayTraceResult best = null;
        double bestDist = Double.MAX_VALUE;
        int bestIndex = -1;
        for (int n = 0; n < list.size(); n++) {
            RayTraceResult hit = list.get(n).calculateIntercept(from, to);
            if (hit != null) {
                double d = hit.hitVec.squareDistanceTo(from);
                if (d < bestDist) {
                    bestDist = d;
                    best = hit;
                    bestIndex = n;
                }
            }
        }
        if (best == null) {
            return null;
        }
        RayTraceResult result = new RayTraceResult(best.hitVec.add(pos.getX(), pos.getY(), pos.getZ()), best.sideHit, pos);
        result.subHit = bestIndex;
        return result;
    }

    /** Adds this shape's boxes, placed at {@code pos}, that meet {@code area} to {@code out} (1.12.2's collision list). */
    public void addBoxes(BlockPos pos, AxisAlignedBB area, List<AxisAlignedBB> out) {
        for (AxisAlignedBB box : toBoxes()) {
            AxisAlignedBB placed = box.offset(pos);
            if (area.intersects(placed)) {
                out.add(placed);
            }
        }
    }

    /** Receives one outline edge, in block units. */
    public interface EdgeConsumer {
        void accept(double x1, double y1, double z1, double x2, double y2, double z2);
    }

    /**
     * Every edge of the shape's outline, as today's {@code forAllEdges}: where faces meet at an angle, never the lines
     * between two boxes that lie flat against each other. Collinear pieces come joined.
     */
    public void forAllEdges(EdgeConsumer out) {
        if (isEmpty()) {
            return;
        }
        // Lines along x: at each (y, z) grid line, the four cells round it.
        for (int j = 0; j <= this.ny; j++) {
            for (int k = 0; k <= this.nz; k++) {
                int start = -1;
                for (int i = 0; i <= this.nx; i++) {
                    boolean edge = i < this.nx && isEdge(filled(i, j - 1, k - 1), filled(i, j - 1, k), filled(i, j, k - 1), filled(i, j, k));
                    if (edge && start < 0) {
                        start = i;
                    } else if (!edge && start >= 0) {
                        out.accept(this.xs[start], this.ys[j], this.zs[k], this.xs[i], this.ys[j], this.zs[k]);
                        start = -1;
                    }
                }
            }
        }
        // Lines along y.
        for (int i = 0; i <= this.nx; i++) {
            for (int k = 0; k <= this.nz; k++) {
                int start = -1;
                for (int j = 0; j <= this.ny; j++) {
                    boolean edge = j < this.ny && isEdge(filled(i - 1, j, k - 1), filled(i - 1, j, k), filled(i, j, k - 1), filled(i, j, k));
                    if (edge && start < 0) {
                        start = j;
                    } else if (!edge && start >= 0) {
                        out.accept(this.xs[i], this.ys[start], this.zs[k], this.xs[i], this.ys[j], this.zs[k]);
                        start = -1;
                    }
                }
            }
        }
        // Lines along z.
        for (int i = 0; i <= this.nx; i++) {
            for (int j = 0; j <= this.ny; j++) {
                int start = -1;
                for (int k = 0; k <= this.nz; k++) {
                    boolean edge = k < this.nz && isEdge(filled(i - 1, j - 1, k), filled(i - 1, j, k), filled(i, j - 1, k), filled(i, j, k));
                    if (edge && start < 0) {
                        start = k;
                    } else if (!edge && start >= 0) {
                        out.accept(this.xs[i], this.ys[j], this.zs[start], this.xs[i], this.ys[j], this.zs[k]);
                        start = -1;
                    }
                }
            }
        }
    }

    /** The four cells round a grid line, as (a b / c d): an edge unless all match or two side by side are filled. */
    private static boolean isEdge(boolean a, boolean b, boolean c, boolean d) {
        int count = (a ? 1 : 0) + (b ? 1 : 0) + (c ? 1 : 0) + (d ? 1 : 0);
        if (count == 1 || count == 3) {
            return true;
        }
        // Two filled: an edge only when they touch at the line alone (diagonal).
        return count == 2 && a == d;
    }

    // ---- transforms (each returns a new shape)

    /** Moved by the given amounts (today's {@code move}). */
    public Shape move(double dx, double dy, double dz) {
        if (isEmpty()) {
            return this;
        }
        return of(shift(this.xs, dx), shift(this.ys, dy), shift(this.zs, dz), this.cells.clone());
    }

    /** Turned about the block's vertical center line: {@code CLOCKWISE_90} turns a north side to the east, as {@code Rotation} turns facings. */
    public Shape rotate(net.minecraft.util.Rotation rotation) {
        switch (rotation) {
            case CLOCKWISE_90:
                return map(b -> new AxisAlignedBB(1 - b.maxZ, b.minY, b.minX, 1 - b.minZ, b.maxY, b.maxX));
            case CLOCKWISE_180:
                return map(b -> new AxisAlignedBB(1 - b.maxX, b.minY, 1 - b.maxZ, 1 - b.minX, b.maxY, 1 - b.minZ));
            case COUNTERCLOCKWISE_90:
                return map(b -> new AxisAlignedBB(b.minZ, b.minY, 1 - b.maxX, b.maxZ, b.maxY, 1 - b.minX));
            default:
                return this;
        }
    }

    /** Mirrored across the block's center, as {@code Mirror} mirrors facings ({@code LEFT_RIGHT} swaps north and south). */
    public Shape mirror(net.minecraft.util.Mirror mirror) {
        switch (mirror) {
            case LEFT_RIGHT:
                return map(b -> new AxisAlignedBB(b.minX, b.minY, 1 - b.maxZ, b.maxX, b.maxY, 1 - b.minZ));
            case FRONT_BACK:
                return map(b -> new AxisAlignedBB(1 - b.maxX, b.minY, b.minZ, 1 - b.minX, b.maxY, b.maxZ));
            default:
                return this;
        }
    }

    /**
     * Turned so that a shape drawn facing north faces {@code to} (any of the six). Up and down turn about the x axis
     * through the block's center: the north side goes to the top for {@code UP} and to the bottom for {@code DOWN}.
     */
    public Shape facing(EnumFacing to) {
        switch (to) {
            case NORTH:
                return this;
            case EAST:
                return rotate(net.minecraft.util.Rotation.CLOCKWISE_90);
            case SOUTH:
                return rotate(net.minecraft.util.Rotation.CLOCKWISE_180);
            case WEST:
                return rotate(net.minecraft.util.Rotation.COUNTERCLOCKWISE_90);
            case UP:
                return map(b -> new AxisAlignedBB(b.minX, 1 - b.maxZ, b.minY, b.maxX, 1 - b.minZ, b.maxY));
            default:
                return map(b -> new AxisAlignedBB(b.minX, b.minZ, 1 - b.maxY, b.maxX, b.maxZ, 1 - b.minY));
        }
    }

    interface BoxMap {
        AxisAlignedBB apply(AxisAlignedBB box);
    }

    Shape map(BoxMap f) {
        if (isEmpty()) {
            return this;
        }
        List<AxisAlignedBB> mapped = new ArrayList<AxisAlignedBB>();
        for (AxisAlignedBB b : toBoxes()) {
            mapped.add(f.apply(b));
        }
        return Shapes.fromBoxes(mapped);
    }

    // ---- grid access

    boolean filled(int i, int j, int k) {
        return i >= 0 && j >= 0 && k >= 0 && i < this.nx && j < this.ny && k < this.nz && this.cells[(i * this.ny + j) * this.nz + k];
    }

    double[] coords(int axis) {
        return axis == 0 ? this.xs : axis == 1 ? this.ys : this.zs;
    }

    /** The cell index along one axis holding {@code v}, or -1 outside. */
    static int find(double[] c, double v) {
        if (c.length < 2 || v < c[0] || v >= c[c.length - 1]) {
            return -1;
        }
        int lo = 0;
        int hi = c.length - 2;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (c[mid] <= v) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return lo;
    }

    private static double[] shift(double[] c, double d) {
        double[] out = new double[c.length];
        for (int i = 0; i < c.length; i++) {
            out[i] = c[i] + d;
        }
        return out;
    }

    private List<AxisAlignedBB> mergeBoxes() {
        List<AxisAlignedBB> out = new ArrayList<AxisAlignedBB>();
        if (isEmpty()) {
            return out;
        }
        boolean[] used = new boolean[this.cells.length];
        for (int i = 0; i < this.nx; i++) {
            for (int j = 0; j < this.ny; j++) {
                for (int k = 0; k < this.nz; k++) {
                    if (!free(used, i, j, k)) {
                        continue;
                    }
                    int k2 = k + 1;
                    while (k2 < this.nz && free(used, i, j, k2)) {
                        k2++;
                    }
                    int j2 = j + 1;
                    while (j2 < this.ny && rowFree(used, i, j2, k, k2)) {
                        j2++;
                    }
                    int i2 = i + 1;
                    while (i2 < this.nx && layerFree(used, i2, j, j2, k, k2)) {
                        i2++;
                    }
                    for (int a = i; a < i2; a++) {
                        for (int b = j; b < j2; b++) {
                            for (int c = k; c < k2; c++) {
                                used[(a * this.ny + b) * this.nz + c] = true;
                            }
                        }
                    }
                    out.add(new AxisAlignedBB(this.xs[i], this.ys[j], this.zs[k], this.xs[i2], this.ys[j2], this.zs[k2]));
                }
            }
        }
        return out;
    }

    private boolean free(boolean[] used, int i, int j, int k) {
        int n = (i * this.ny + j) * this.nz + k;
        return this.cells[n] && !used[n];
    }

    private boolean rowFree(boolean[] used, int i, int j, int k1, int k2) {
        for (int k = k1; k < k2; k++) {
            if (!free(used, i, j, k)) {
                return false;
            }
        }
        return true;
    }

    private boolean layerFree(boolean[] used, int i, int j1, int j2, int k1, int k2) {
        for (int j = j1; j < j2; j++) {
            if (!rowFree(used, i, j, k1, k2)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Shape)) {
            return false;
        }
        Shape s = (Shape) o;
        return near(this.xs, s.xs) && near(this.ys, s.ys) && near(this.zs, s.zs) && Arrays.equals(this.cells, s.cells);
    }

    private static boolean near(double[] a, double[] b) {
        if (a.length != b.length) {
            return false;
        }
        for (int i = 0; i < a.length; i++) {
            if (Math.abs(a[i] - b[i]) > EPSILON) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(this.cells) * 31 + this.nx * 961 + this.ny * 31 + this.nz;
    }

    @Override
    public String toString() {
        return isEmpty() ? "Shape[empty]" : "Shape" + toBoxes();
    }

    /** A mutable grid while a shape is made minimal. */
    private static final class Grid {
        final double[][] c;
        final boolean[] cells;
        final int[] n;

        Grid(double[] xs, double[] ys, double[] zs, boolean[] cells) {
            this.c = new double[][] {xs, ys, zs};
            this.cells = cells;
            this.n = new int[] {Math.max(0, xs.length - 1), Math.max(0, ys.length - 1), Math.max(0, zs.length - 1)};
        }

        boolean get(int[] at) {
            return this.cells[(at[0] * this.n[1] + at[1]) * this.n[2] + at[2]];
        }

        /** Slab {@code s} along {@code axis} as a list of cell values in a fixed order. */
        boolean[] slab(int axis, int s) {
            int a = (axis + 1) % 3;
            int b = (axis + 2) % 3;
            boolean[] out = new boolean[this.n[a] * this.n[b]];
            int[] at = new int[3];
            at[axis] = s;
            int p = 0;
            for (int u = 0; u < this.n[a]; u++) {
                for (int v = 0; v < this.n[b]; v++) {
                    at[a] = u;
                    at[b] = v;
                    out[p++] = get(at);
                }
            }
            return out;
        }

        /** Drops empty end slabs and merges equal neighbors along {@code axis}; null when nothing is left. */
        @Nullable
        Grid simplify(int axis) {
            int count = this.n[axis];
            if (count == 0 || this.n[0] * this.n[1] * this.n[2] == 0) {
                return null;
            }
            boolean[][] slabs = new boolean[count][];
            for (int s = 0; s < count; s++) {
                slabs[s] = slab(axis, s);
            }
            int first = 0;
            while (first < count && empty(slabs[first])) {
                first++;
            }
            if (first == count) {
                return null;
            }
            int last = count - 1;
            while (empty(slabs[last])) {
                last--;
            }
            List<Integer> kept = new ArrayList<Integer>();
            List<Double> coords = new ArrayList<Double>();
            coords.add(this.c[axis][first]);
            for (int s = first; s <= last; s++) {
                if (!kept.isEmpty() && Arrays.equals(slabs[kept.get(kept.size() - 1)], slabs[s])) {
                    coords.set(coords.size() - 1, this.c[axis][s + 1]);
                } else {
                    kept.add(s);
                    coords.add(this.c[axis][s + 1]);
                }
            }
            if (kept.size() == count) {
                return this;
            }
            double[] nc = new double[coords.size()];
            for (int i = 0; i < nc.length; i++) {
                nc[i] = coords.get(i);
            }
            int[] nn = this.n.clone();
            nn[axis] = kept.size();
            boolean[] cells = new boolean[nn[0] * nn[1] * nn[2]];
            int a = (axis + 1) % 3;
            int b = (axis + 2) % 3;
            int[] at = new int[3];
            for (int s = 0; s < kept.size(); s++) {
                boolean[] slab = slabs[kept.get(s)];
                int p = 0;
                for (int u = 0; u < nn[a]; u++) {
                    for (int v = 0; v < nn[b]; v++) {
                        at[axis] = s;
                        at[a] = u;
                        at[b] = v;
                        cells[(at[0] * nn[1] + at[1]) * nn[2] + at[2]] = slab[p++];
                    }
                }
            }
            double[][] c = this.c.clone();
            c[axis] = nc;
            return new Grid(c[0], c[1], c[2], cells);
        }

        private static boolean empty(boolean[] slab) {
            for (boolean b : slab) {
                if (b) {
                    return false;
                }
            }
            return true;
        }
    }
}
