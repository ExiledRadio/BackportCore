package com.exiledradio.backportcore.worldgen.pack.density;

/** A box of evenly spaced points a density function is worked out for at once. Values are in x, z, y order. */
public final class Volume {
    public final int sizeX;
    public final int sizeY;
    public final int sizeZ;
    public final int minX;
    public final int minY;
    public final int minZ;
    public final int stepX;
    public final int stepY;
    public final int stepZ;
    public final int size;

    public Volume(int sizeX, int sizeY, int sizeZ, int minX, int minY, int minZ, int stepX, int stepY, int stepZ) {
        if (sizeX <= 0 || sizeY <= 0 || sizeZ <= 0 || stepX <= 0 || stepY <= 0 || stepZ <= 0) {
            throw new IllegalArgumentException("a volume of " + sizeX + "x" + sizeY + "x" + sizeZ + " by " + stepX + ", " + stepY + ", " + stepZ);
        }
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.stepX = stepX;
        this.stepY = stepY;
        this.stepZ = stepZ;
        this.size = Math.multiplyExact(Math.multiplyExact(sizeX, sizeY), sizeZ);
    }

    public Volume(int sizeX, int sizeY, int sizeZ, int minX, int minY, int minZ) {
        this(sizeX, sizeY, sizeZ, minX, minY, minZ, 1, 1, 1);
    }

    public int index(int x, int y, int z) {
        return y + (z + x * this.sizeZ) * this.sizeY;
    }

    public int x(int i) {
        return this.minX + i * this.stepX;
    }

    public int y(int i) {
        return this.minY + i * this.stepY;
    }

    public int z(int i) {
        return this.minZ + i * this.stepZ;
    }

    public int maxX() {
        return this.x(this.sizeX - 1);
    }

    public int maxY() {
        return this.y(this.sizeY - 1);
    }

    public int maxZ() {
        return this.z(this.sizeZ - 1);
    }

    boolean onGrid(int cellX, int cellY, int cellZ) {
        return (this.sizeX == 1 || this.stepX % cellX == 0) && (this.sizeY == 1 || this.stepY % cellY == 0)
                && (this.sizeZ == 1 || this.stepZ % cellZ == 0) && Math.floorMod(this.minX, cellX) == 0
                && Math.floorMod(this.minY, cellY) == 0 && Math.floorMod(this.minZ, cellZ) == 0;
    }

    /** The index of a block's value, or -1 when it is not one of the points. */
    int indexOf(int x, int y, int z) {
        int rx = x - this.minX;
        int ry = y - this.minY;
        int rz = z - this.minZ;
        if (rx < 0 || ry < 0 || rz < 0 || rx >= this.sizeX * this.stepX || ry >= this.sizeY * this.stepY || rz >= this.sizeZ * this.stepZ
                || rx % this.stepX != 0 || ry % this.stepY != 0 || rz % this.stepZ != 0) {
            return -1;
        }
        return this.index(rx / this.stepX, ry / this.stepY, rz / this.stepZ);
    }

    boolean same(Volume o) {
        return o == this || o != null && this.sizeX == o.sizeX && this.sizeY == o.sizeY && this.sizeZ == o.sizeZ && this.minX == o.minX
                && this.minY == o.minY && this.minZ == o.minZ && this.stepX == o.stepX && this.stepY == o.stepY && this.stepZ == o.stepZ;
    }
}
