package com.exiledradio.backportcore.worldgen.pack.density;

import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;

import java.util.Arrays;

/** A function worked out at the corners of cells only, with the values between made from those. */
final class Upscale extends Ops.Made {

    static final String[] MODES = {"nearest_neighbor", "interpolate_linear", "interpolate_cosine", "interpolate_cubic", "b_spline_cubic"};
    static final int NEAREST = 0;
    static final int LINEAR = 1;
    private static final int COSINE = 2;
    private static final int CUBIC = 3;
    private static final int B_SPLINE = 4;

    /** How one axis is done. */
    static final class Axis {
        final int mode;
        final int cell;
        final int before;
        final int after;
        /** False for the mode that does not pass through its own samples. */
        final boolean exact;
        /** Weights of the samples at each place within a cell, one row each. */
        final float[][] weights;

        private static final Axis[][] MADE = new Axis[5][65];

        static Axis of(int mode, int cell) {
            Axis axis = MADE[mode][cell];
            if (axis == null) {
                axis = MADE[mode][cell] = new Axis(mode, cell);
            }
            return axis;
        }

        private Axis(int mode, int cell) {
            this.mode = mode;
            this.cell = cell;
            this.before = mode >= CUBIC ? 1 : 0;
            this.after = mode == NEAREST ? 0 : mode >= CUBIC ? 2 : 1;
            this.exact = mode != B_SPLINE;
            this.weights = new float[cell][];
            for (int i = 0; i < cell; i++) {
                this.weights[i] = weights(mode, (float) i / (float) cell);
            }
        }

        int samples() {
            return this.before + 1 + this.after;
        }

        private static float cube(float v) {
            return v * v * v;
        }

        private static float[] weights(int mode, float a) {
            switch (mode) {
                case NEAREST:
                    return new float[]{1.0F};
                case LINEAR:
                    return new float[]{1.0F - a, a};
                case COSINE:
                    float eased = -(ModernMath.cos((double) ((float) Math.PI * a)) - 1.0F) / 2.0F;
                    return new float[]{1.0F - eased, eased};
                case CUBIC:
                    return new float[]{-0.5F * cube(a) + a * a - 0.5F * a, 1.5F * cube(a) - 2.5F * (a * a) + 1.0F,
                            -1.5F * cube(a) + 2.0F * (a * a) + 0.5F * a, 0.5F * cube(a) - 0.5F * (a * a)};
                default:
                    return new float[]{cube(1.0F - a) / 6.0F, (3.0F * cube(a) - 6.0F * (a * a) + 4.0F) / 6.0F,
                            (-3.0F * cube(a) + 3.0F * (a * a) + 3.0F * a + 1.0F) / 6.0F, cube(a) / 6.0F};
            }
        }

        Range widen(Range in) {
            Range[] all = new Range[this.cell];
            for (int i = 0; i < this.cell; i++) {
                Range sum = Range.exact(0.0F);
                for (float w : this.weights[i]) {
                    sum = Range.add(sum, Range.mul(Range.exact(w), in));
                }
                all[i] = sum;
            }
            return Range.around(all);
        }

        /** What to sample for one side of a volume; null when the step and the cells don't fit each other. */
        Plan plan(int min, int size, int step) {
            if (size == 1) {
                step = this.cell;
            }
            int max = min + (size - 1) * step;
            if (step % this.cell == 0 && Math.floorMod(min, this.cell) == 0 && this.exact) {
                return new Plan(null, size, min, step, size, 0);
            }
            if (this.cell % step != 0) {
                return null;
            }
            int minCell = Math.floorDiv(min, this.cell);
            int maxCell = Math.floorDiv(max, this.cell);
            int first = minCell - this.before;
            int last = maxCell + Math.max(this.after - (this.exact && Math.floorMod(max, this.cell) == 0 ? 1 : 0), 0);
            int offset = minCell * this.cell - min;
            int inOutput = 1;
            if (step != 1 && size != 1) {
                if (offset % step != 0) {
                    return null;
                }
                offset /= step;
                inOutput = step;
            }
            return new Plan(inOutput == 1 ? this : of(this.mode, this.cell / inOutput), last - first + 1, first * this.cell, this.cell,
                    maxCell - minCell + 1, offset);
        }
    }

    private static final Axis WHOLE = Axis.of(NEAREST, 1);

    /** One side of one volume: which samples, and where the first cell starts in the output. */
    private static final class Plan {
        final Axis axis;
        final boolean aligned;
        final int samples;
        final int sampleMin;
        final int sampleStep;
        final int cells;
        final int start;

        Plan(Axis axis, int samples, int sampleMin, int sampleStep, int cells, int start) {
            this.aligned = axis == null;
            this.axis = axis == null ? WHOLE : axis;
            this.samples = samples;
            this.sampleMin = sampleMin;
            this.sampleStep = sampleStep;
            this.cells = cells;
            this.start = start;
        }
    }

    private final Axis x;
    private final Axis y;
    private final Axis z;

    Upscale(Fn in, Axis x, Axis y, Axis z) {
        super(in);
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    Fn with(Fn[] of) {
        return new Upscale(of[0], this.x, this.y, this.z);
    }

    @Override
    Range findRange() {
        return this.y.widen(this.x.widen(this.z.widen(this.of[0].range())));
    }

    @Override
    Sampler compile(Compiler c) {
        Sampler in = c.compile(this.of[0]);
        if (this.x.mode == NEAREST && this.y.mode == NEAREST && this.z.mode == NEAREST) {
            return new Nearest(in, this.x.cell, this.y.cell, this.z.cell);
        }
        return new Smooth(in, this.x, this.y, this.z);
    }

    private static final class Nearest extends Sampler {
        final Sampler in;
        final int cx;
        final int cy;
        final int cz;

        Nearest(Sampler in, int cx, int cy, int cz) {
            this.in = in;
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
        }

        @Override
        public void fill(Ctx c, float[] out, Volume v) {
            if (v.onGrid(this.cx, this.cy, this.cz)) {
                this.in.fill(c, out, v);
                return;
            }
            int x0 = Math.floorDiv(v.minX, this.cx);
            int y0 = Math.floorDiv(v.minY, this.cy);
            int z0 = Math.floorDiv(v.minZ, this.cz);
            Volume cells = new Volume(Math.floorDiv(v.maxX(), this.cx) - x0 + 1, Math.floorDiv(v.maxY(), this.cy) - y0 + 1,
                    Math.floorDiv(v.maxZ(), this.cz) - z0 + 1, x0 * this.cx, y0 * this.cy, z0 * this.cz, this.cx, this.cy, this.cz);
            float[] from = c.take(cells.size);
            this.in.fill(c, from, cells);
            int i = 0;
            for (int ix = 0; ix < v.sizeX; ix++) {
                int x = Math.floorDiv(v.x(ix), this.cx) - x0;
                for (int iz = 0; iz < v.sizeZ; iz++) {
                    int column = cells.index(x, 0, Math.floorDiv(v.z(iz), this.cz) - z0);
                    for (int iy = 0; iy < v.sizeY; iy++) {
                        out[i++] = from[column + Math.floorDiv(v.y(iy), this.cy) - y0];
                    }
                }
            }
            c.give(from);
        }

        @Override
        public float at(Ctx c, int x, int y, int z) {
            return this.in.at(c, Math.floorDiv(x, this.cx) * this.cx, Math.floorDiv(y, this.cy) * this.cy, Math.floorDiv(z, this.cz) * this.cz);
        }
    }

    private static final class Smooth extends Sampler {
        final Sampler in;
        final Axis x;
        final Axis y;
        final Axis z;

        Smooth(Sampler in, Axis x, Axis y, Axis z) {
            this.in = in;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public void fill(Ctx c, float[] out, Volume v) {
            Plan px = this.x.plan(v.minX, v.sizeX, v.stepX);
            Plan py = this.y.plan(v.minY, v.sizeY, v.stepY);
            Plan pz = this.z.plan(v.minZ, v.sizeZ, v.stepZ);
            if (px != null && py != null && pz != null) {
                this.fill(c, out, v, px, py, pz);
                return;
            }
            Volume blocks = new Volume((v.sizeX - 1) * v.stepX + 1, (v.sizeY - 1) * v.stepY + 1, (v.sizeZ - 1) * v.stepZ + 1, v.minX, v.minY, v.minZ);
            float[] all = c.take(blocks.size);
            this.fill(c, all, blocks, this.x.plan(v.minX, blocks.sizeX, 1), this.y.plan(v.minY, blocks.sizeY, 1), this.z.plan(v.minZ, blocks.sizeZ, 1));
            int i = 0;
            for (int ix = 0; ix < v.sizeX; ix++) {
                for (int iz = 0; iz < v.sizeZ; iz++) {
                    for (int iy = 0; iy < v.sizeY; iy++) {
                        out[i++] = all[blocks.index(ix * v.stepX, iy * v.stepY, iz * v.stepZ)];
                    }
                }
            }
            c.give(all);
        }

        private void fill(Ctx c, float[] out, Volume v, Plan px, Plan py, Plan pz) {
            if (px.aligned && py.aligned && pz.aligned) {
                this.in.fill(c, out, v);
                return;
            }
            Volume cells = new Volume(px.samples, py.samples, pz.samples, px.sampleMin, py.sampleMin, pz.sampleMin,
                    px.sampleStep, py.sampleStep, pz.sampleStep);
            float[] from = c.take(cells.size);
            this.in.fill(c, from, cells);
            spread(out, v, from, cells, px, py, pz);
            c.give(from);
        }

        private static float weigh(float[] w, float[] from, int at, int stride) {
            switch (w.length) {
                case 1:
                    return from[at];
                case 2:
                    return w[0] * from[at] + w[1] * from[at + stride];
                default:
                    return w[0] * from[at] + w[1] * from[at + stride] + w[2] * from[at + 2 * stride] + w[3] * from[at + 3 * stride];
            }
        }

        private static void spread(float[] out, Volume v, float[] from, Volume cells, Plan px, Plan py, Plan pz) {
            Axis x = px.axis;
            Axis y = py.axis;
            Axis z = pz.axis;
            int nx = x.samples();
            int ny = y.samples();
            int nz = z.samples();
            int strideX = nz * ny;
            float[] near = new float[nx * strideX];
            float[] atX = new float[strideX];
            float[] atZ = new float[ny];
            float inverseY = 1.0F / (float) y.cell;
            float inverseZ = 1.0F / (float) z.cell;
            boolean straightZ = z.mode == LINEAR && y.mode == NEAREST;
            for (int cz = 0; cz < pz.cells; cz++) {
                int startZ = pz.start + cz * z.cell;
                int z0 = Math.max(0, -startZ);
                int z1 = Math.min(z.cell, v.sizeZ - startZ);
                for (int cx = 0; cx < px.cells; cx++) {
                    int startX = px.start + cx * x.cell;
                    int x0 = Math.max(0, -startX);
                    int x1 = Math.min(x.cell, v.sizeX - startX);
                    for (int cy = 0; cy < py.cells; cy++) {
                        for (int sx = 0; sx < nx; sx++) {
                            int ix = Math.min(cx + sx, cells.sizeX - 1);
                            for (int sz = 0; sz < nz; sz++) {
                                int column = cells.index(ix, 0, Math.min(cz + sz, cells.sizeZ - 1));
                                int to = sx * strideX + sz * ny;
                                for (int sy = 0; sy < ny; sy++) {
                                    near[to + sy] = from[column + Math.min(cy + sy, cells.sizeY - 1)];
                                }
                            }
                        }
                        int startY = py.start + cy * y.cell;
                        int y0 = Math.max(0, -startY);
                        int y1 = Math.min(y.cell, v.sizeY - startY);
                        for (int bx = x0; bx < x1; bx++) {
                            float[] wx = x.weights[bx];
                            for (int i = 0; i < strideX; i++) {
                                atX[i] = weigh(wx, near, i, strideX);
                            }
                            for (int bz = z0; bz < z1; bz++) {
                                if (straightZ) {
                                    atZ[0] = atX[0] + (atX[1] - atX[0]) * inverseZ * (float) bz;
                                } else {
                                    float[] wz = z.weights[bz];
                                    for (int i = 0; i < ny; i++) {
                                        atZ[i] = weigh(wz, atX, i, ny);
                                    }
                                }
                                int to = v.index(startX + bx, startY + y0, startZ + bz);
                                if (y.mode == NEAREST) {
                                    Arrays.fill(out, to, to + y1 - y0, atZ[0]);
                                } else if (y.mode == LINEAR) {
                                    float low = atZ[0];
                                    float rise = (atZ[1] - low) * inverseY;
                                    for (int by = y0; by < y1; by++) {
                                        out[to++] = low + rise * (float) by;
                                    }
                                } else {
                                    for (int by = y0; by < y1; by++) {
                                        out[to++] = weigh(y.weights[by], atZ, 0, 1);
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        @Override
        public float at(Ctx c, int x, int y, int z) {
            int bx = Math.floorMod(x, this.x.cell);
            int by = Math.floorMod(y, this.y.cell);
            int bz = Math.floorMod(z, this.z.cell);
            if (bx == 0 && by == 0 && bz == 0 && this.x.exact && this.y.exact && this.z.exact) {
                return this.in.at(c, x, y, z);
            }
            int ny = this.y.samples();
            int nz = this.z.samples();
            Volume around = new Volume(this.x.samples(), ny, nz, x - bx - this.x.before * this.x.cell, y - by - this.y.before * this.y.cell,
                    z - bz - this.z.before * this.z.cell, this.x.cell, this.y.cell, this.z.cell);
            float[] from = c.take(around.size);
            this.in.fill(c, from, around);
            float[] atX = new float[nz * ny];
            for (int i = 0; i < atX.length; i++) {
                atX[i] = weigh(this.x.weights[bx], from, i, atX.length);
            }
            c.give(from);
            float[] atZ = new float[ny];
            for (int i = 0; i < ny; i++) {
                atZ[i] = weigh(this.z.weights[bz], atX, i, ny);
            }
            return weigh(this.y.weights[by], atZ, 0, 1);
        }
    }
}
