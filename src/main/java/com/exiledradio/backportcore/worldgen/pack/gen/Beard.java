package com.exiledradio.backportcore.worldgen.pack.gen;

import com.exiledradio.backportcore.worldgen.pack.density.Ctx;
import com.exiledradio.backportcore.worldgen.pack.density.Sampler;
import com.exiledradio.backportcore.worldgen.pack.density.Volume;

import java.util.Arrays;

/**
 * What the structures near a chunk add to its ground: earth under a house and air over it, rock around a stronghold.
 * Today's {@code minecraft:beardifier}.
 */
public final class Beard extends Sampler {
    public static final int BURY = 1;
    public static final int THIN = 2;
    public static final int BOX = 3;
    public static final int ENCAPSULATE = 4;

    private static final int REACH = 12;
    private static final int SIDE = 2 * REACH;
    private static final float[] KERNEL = new float[SIDE * SIDE * SIDE];

    static {
        int i = 0;
        for (int z = -REACH; z < REACH; z++) {
            for (int x = -REACH; x < REACH; x++) {
                for (int y = -REACH; y < REACH; y++) {
                    double h = y + 0.5D;
                    KERNEL[i++] = (float) Math.pow(Math.E, -((double) (x * x) + h * h + (double) (z * z)) / 16.0D);
                }
            }
        }
    }

    private final int blockX;
    private final int blockZ;
    /** Seven numbers each: the box, then the ground in it. */
    private int[] boxes = new int[7 * 8];
    private int[] kinds = new int[8];
    private int boxCount;
    /** Three numbers each. */
    private int[] joints = new int[3 * 16];
    private int jointCount;
    private int minX = Integer.MAX_VALUE;
    private int minY = Integer.MAX_VALUE;
    private int minZ = Integer.MAX_VALUE;
    private int maxX = Integer.MIN_VALUE;
    private int maxY = Integer.MIN_VALUE;
    private int maxZ = Integer.MIN_VALUE;

    public Beard(int chunkX, int chunkZ) {
        this.blockX = chunkX << 4;
        this.blockZ = chunkZ << 4;
    }

    public boolean empty() {
        return this.boxCount + this.jointCount == 0;
    }

    /** @return whether a box is near enough to count */
    public boolean near(int x0, int z0, int x1, int z1) {
        return x1 >= this.blockX - REACH && x0 <= this.blockX + 15 + REACH && z1 >= this.blockZ - REACH && z0 <= this.blockZ + 15 + REACH;
    }

    /** @param ground how far the ground is above the box's floor */
    public void box(int kind, int x0, int y0, int z0, int x1, int y1, int z1, int ground) {
        if (this.boxCount == this.kinds.length) {
            this.kinds = Arrays.copyOf(this.kinds, this.boxCount * 2);
            this.boxes = Arrays.copyOf(this.boxes, this.boxCount * 14);
        }
        int i = this.boxCount * 7;
        this.kinds[this.boxCount++] = kind;
        this.boxes[i] = x0;
        this.boxes[i + 1] = y0;
        this.boxes[i + 2] = z0;
        this.boxes[i + 3] = x1;
        this.boxes[i + 4] = y1;
        this.boxes[i + 5] = z1;
        this.boxes[i + 6] = y0 + ground;
        this.around(x0, y0, z0, x1, y1, z1);
    }

    /** A place two pieces meet, if it is near enough to count. */
    public void joint(int x, int y, int z) {
        if (x <= this.blockX - REACH || z <= this.blockZ - REACH || x >= this.blockX + 15 + REACH || z >= this.blockZ + 15 + REACH) {
            return;
        }
        if (this.jointCount * 3 == this.joints.length) {
            this.joints = Arrays.copyOf(this.joints, this.joints.length * 2);
        }
        int i = this.jointCount++ * 3;
        this.joints[i] = x;
        this.joints[i + 1] = y;
        this.joints[i + 2] = z;
        this.around(x, y, z, x, y, z);
    }

    private void around(int x0, int y0, int z0, int x1, int y1, int z1) {
        this.minX = Math.min(this.minX, x0 - SIDE);
        this.minY = Math.min(this.minY, y0 - SIDE);
        this.minZ = Math.min(this.minZ, z0 - SIDE);
        this.maxX = Math.max(this.maxX, x1 + SIDE);
        this.maxY = Math.max(this.maxY, y1 + SIDE);
        this.maxZ = Math.max(this.maxZ, z1 + SIDE);
    }

    @Override
    public void fill(Ctx c, float[] out, Volume v) {
        int i = 0;
        for (int ix = 0; ix < v.sizeX; ix++) {
            int x = v.x(ix);
            for (int iz = 0; iz < v.sizeZ; iz++) {
                int z = v.z(iz);
                boolean in = x >= this.minX && x <= this.maxX && z >= this.minZ && z <= this.maxZ;
                for (int iy = 0; iy < v.sizeY; iy++) {
                    int y = v.y(iy);
                    out[i++] = in && y >= this.minY && y <= this.maxY ? this.sum(x, y, z) : 0.0F;
                }
            }
        }
    }

    @Override
    public float at(Ctx c, int x, int y, int z) {
        return x >= this.minX && x <= this.maxX && y >= this.minY && y <= this.maxY && z >= this.minZ && z <= this.maxZ ? this.sum(x, y, z) : 0.0F;
    }

    private static int outside(int at, int from, int to) {
        return Math.max(0, Math.max(from - at, at - to));
    }

    private float sum(int x, int y, int z) {
        float sum = 0.0F;
        int[] b = this.boxes;
        for (int n = 0, i = 0; n < this.boxCount; n++, i += 7) {
            int dx = outside(x, b[i], b[i + 3]);
            int dz = outside(z, b[i + 2], b[i + 5]);
            int ground = b[i + 6];
            switch (this.kinds[n]) {
                case BURY:
                    sum += rock((float) dx, (float) (y - ground) / 2.0F, (float) dz);
                    break;
                case THIN:
                    sum += earth(dx, y - ground, dz, y - ground) * 0.8F;
                    break;
                case BOX:
                    sum += earth(dx, outside(y, ground, b[i + 4]), dz, y - ground) * 0.8F;
                    break;
                case ENCAPSULATE:
                    sum += rock((float) dx / 2.0F, (float) outside(y, b[i + 1], b[i + 4]) / 2.0F, (float) dz / 2.0F) * 0.8F;
                    break;
                default:
            }
        }
        int[] j = this.joints;
        for (int n = 0, i = 0; n < this.jointCount; n++, i += 3) {
            int dy = y - j[i + 1];
            sum += earth(x - j[i], dy, z - j[i + 2], dy) * 0.4F;
        }
        return sum;
    }

    private static float rock(float dx, float dy, float dz) {
        float d = dx * dx + dy * dy + dz * dz;
        return d >= 36.0F ? 0.0F : 1.0F - (float) Math.sqrt((double) d) / 6.0F;
    }

    private static float earth(int dx, int dy, int dz, int above) {
        int x = dx + REACH;
        int y = dy + REACH;
        int z = dz + REACH;
        if (x < 0 || x >= SIDE || y < 0 || y >= SIDE || z < 0 || z >= SIDE) {
            return 0.0F;
        }
        float h = (float) above + 0.5F;
        float d = (float) dx * (float) dx + h * h + (float) dz * (float) dz;
        float slope = -h * (float) inverseRoot((double) (d / 2.0F)) / 2.0F;
        return slope * KERNEL[(z * SIDE + x) * SIDE + y];
    }

    /** One over the square root, as near as the game takes it. */
    private static double inverseRoot(double d) {
        double half = 0.5D * d;
        double guess = Double.longBitsToDouble(6910469410427058090L - (Double.doubleToRawLongBits(d) >> 1));
        return guess * (1.5D - half * guess * guess);
    }
}
