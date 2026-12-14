package com.exiledradio.backportcore.worldgen.pack.block;

/** A block's place. Its hash is today's, which the order of sets of places depends on. */
public final class Pos implements Comparable<Pos> {
    public final int x;
    public final int y;
    public final int z;

    public Pos(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public Pos add(int dx, int dy, int dz) {
        return dx == 0 && dy == 0 && dz == 0 ? this : new Pos(this.x + dx, this.y + dy, this.z + dz);
    }

    public Pos at(int y) {
        return new Pos(this.x, y, this.z);
    }

    public Pos up() {
        return this.add(0, 1, 0);
    }

    public Pos up(int n) {
        return this.add(0, n, 0);
    }

    public Pos down() {
        return this.add(0, -1, 0);
    }

    public Pos down(int n) {
        return this.add(0, -n, 0);
    }

    public Pos to(int dir) {
        return this.to(dir, 1);
    }

    public Pos to(int dir, int n) {
        return this.add(Dir.x(dir) * n, Dir.y(dir) * n, Dir.z(dir) * n);
    }

    /** The square of the distance, corner to corner. */
    public double square(Pos o) {
        double dx = (double) this.x - (double) o.x;
        double dy = (double) this.y - (double) o.y;
        double dz = (double) this.z - (double) o.z;
        return dx * dx + dy * dy + dz * dz;
    }

    public int blocks(Pos o) {
        return Math.abs(this.x - o.x) + Math.abs(this.y - o.y) + Math.abs(this.z - o.z);
    }

    @Override
    public int compareTo(Pos o) {
        return this.y != o.y ? this.y - o.y : this.z != o.z ? this.z - o.z : this.x - o.x;
    }

    @Override
    public boolean equals(Object o) {
        return o == this || o instanceof Pos && ((Pos) o).x == this.x && ((Pos) o).y == this.y && ((Pos) o).z == this.z;
    }

    @Override
    public int hashCode() {
        return (this.y + this.z * 31) * 31 + this.x;
    }

    @Override
    public String toString() {
        return this.x + " " + this.y + " " + this.z;
    }
}
