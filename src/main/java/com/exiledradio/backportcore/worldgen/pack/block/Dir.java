package com.exiledradio.backportcore.worldgen.pack.block;

import com.exiledradio.backportcore.worldgen.pack.noise.Rng;

/** The six directions as numbers, in the game's order. */
public final class Dir {
    public static final int DOWN = 0;
    public static final int UP = 1;
    public static final int NORTH = 2;
    public static final int SOUTH = 3;
    public static final int WEST = 4;
    public static final int EAST = 5;

    /** The horizontal ones in the order the game goes through them. */
    public static final int[] AROUND = {NORTH, EAST, SOUTH, WEST};

    private static final String[] NAMES = {"down", "up", "north", "south", "west", "east"};
    private static final String[] AXES = {"y", "y", "z", "z", "x", "x"};
    private static final int[] X = {0, 0, 0, 0, -1, 1};
    private static final int[] Y = {-1, 1, 0, 0, 0, 0};
    private static final int[] Z = {0, 0, -1, 1, 0, 0};
    private static final int[] RIGHT = {0, 1, EAST, WEST, NORTH, SOUTH};

    private Dir() {
    }

    public static int x(int dir) {
        return X[dir];
    }

    public static int y(int dir) {
        return Y[dir];
    }

    public static int z(int dir) {
        return Z[dir];
    }

    public static int back(int dir) {
        return dir ^ 1;
    }

    /** A quarter turn clockwise, seen from above. */
    public static int right(int dir) {
        return RIGHT[dir];
    }

    public static int left(int dir) {
        return back(RIGHT[dir]);
    }

    public static boolean flat(int dir) {
        return dir >= 2;
    }

    public static String name(int dir) {
        return NAMES[dir];
    }

    public static String axis(int dir) {
        return AXES[dir];
    }

    public static int of(String name) {
        for (int i = 0; i < 6; i++) {
            if (NAMES[i].equals(name)) {
                return i;
            }
        }
        throw new IllegalArgumentException("no such direction: " + name);
    }

    public static int random(Rng r) {
        return r.nextInt(6);
    }

    public static int randomAround(Rng r) {
        return AROUND[r.nextInt(4)];
    }
}
