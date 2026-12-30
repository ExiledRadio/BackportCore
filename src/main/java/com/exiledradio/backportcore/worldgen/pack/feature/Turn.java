package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;

/** Quarter turns clockwise, seen from above, and mirrors: of places, directions and block states. */
public final class Turn {
    public static final int NO_MIRROR = 0;
    /** North for south. */
    public static final int LEFT_RIGHT = 1;
    /** West for east. */
    public static final int FRONT_BACK = 2;

    private static final String[] NAMES = {"none", "clockwise_90", "180", "counterclockwise_90"};
    private static final String[] SIDES = {"north", "east", "south", "west"};

    private Turn() {
    }

    /** The turns a pack's word for a rotation means. */
    public static int of(String name) {
        for (int i = 0; i < 4; i++) {
            if (NAMES[i].equals(name)) {
                return i;
            }
        }
        throw new IllegalArgumentException("no such rotation: " + name);
    }

    public static int dir(int dir, int turns) {
        if (!Dir.flat(dir)) {
            return dir;
        }
        for (int i = turns & 3; i > 0; i--) {
            dir = Dir.right(dir);
        }
        return dir;
    }

    static int mirrored(int dir, int mirror) {
        return mirror == LEFT_RIGHT && (dir == Dir.NORTH || dir == Dir.SOUTH) || mirror == FRONT_BACK && dir >= Dir.WEST ? Dir.back(dir) : dir;
    }

    /** A place of something mirrored and then turned around a pivot. */
    public static Pos place(Pos p, int mirror, int turns, int pivotX, int pivotZ) {
        int x = mirror == FRONT_BACK ? -p.x : p.x;
        int z = mirror == LEFT_RIGHT ? -p.z : p.z;
        switch (turns & 3) {
            case 1:
                return new Pos(pivotX + pivotZ - z, p.y, pivotZ - pivotX + x);
            case 2:
                return new Pos(2 * pivotX - x, p.y, 2 * pivotZ - z);
            case 3:
                return new Pos(pivotX - pivotZ + z, p.y, pivotX + pivotZ - x);
            default:
                return new Pos(x, p.y, z);
        }
    }

    /** Where to put a thing's own corner so that, mirrored and turned, its lowest corner comes to {@code corner}. */
    public static Pos corner(Pos corner, int mirror, int turns, int sizeX, int sizeZ) {
        int dx = mirror == FRONT_BACK ? sizeX - 1 : 0;
        int dz = mirror == LEFT_RIGHT ? sizeZ - 1 : 0;
        switch (turns & 3) {
            case 1:
                return corner.add(sizeZ - 1 - dz, 0, dx);
            case 2:
                return corner.add(sizeX - 1 - dx, 0, sizeZ - 1 - dz);
            case 3:
                return corner.add(dz, 0, sizeX - 1 - dx);
            default:
                return corner.add(dx, 0, dz);
        }
    }

    /** Blocks that know the sides they are joined on but stay as they are: today's fire, chorus. */
    private static boolean stays(State s) {
        return s.is("minecraft:fire") || s.is("minecraft:soul_fire") || s.is("minecraft:chorus_plant");
    }

    public static State state(State s, int turns) {
        turns &= 3;
        if (turns == 0 || s.props.isEmpty() || stays(s)) {
            return s;
        }
        State out = s;
        if (s.has("facing")) {
            out = out.with("facing", Dir.name(dir(Dir.of(s.get("facing")), turns)));
        }
        if (s.has("axis") && turns != 2 && !s.get("axis").equals("y")) {
            out = out.with("axis", s.get("axis").equals("x") ? "z" : "x");
        }
        if (s.has("rotation")) {
            out = out.with("rotation", String.valueOf(s.number("rotation") + turns * 4 & 15));
        }
        if (s.has("north") && s.has("east")) {
            for (int i = 0; i < 4; i++) {
                out = out.with(SIDES[i + turns & 3], s.get(SIDES[i]));
            }
        }
        return words(s, out, turns, NO_MIRROR);
    }

    public static State mirror(State s, int mirror) {
        if (mirror == NO_MIRROR || s.props.isEmpty() || stays(s) || s.block.endsWith("anvil")) {
            return s;
        }
        State out = s;
        if (s.has("facing")) {
            int facing = Dir.of(s.get("facing"));
            int other = mirrored(facing, mirror);
            if (other != facing) {
                out = stairs(out.with("facing", Dir.name(other)), mirror);
            }
        }
        if (s.has("hinge")) {
            out = out.with("hinge", s.get("hinge").equals("left") ? "right" : "left");
        }
        if (s.has("rotation")) {
            out = out.with("rotation", String.valueOf((mirror == LEFT_RIGHT ? 8 : 16) - s.number("rotation") & 15));
        }
        if (s.has("north") && s.has("east")) {
            int a = mirror == LEFT_RIGHT ? 0 : 1;
            out = out.with(SIDES[a], s.get(SIDES[a + 2])).with(SIDES[a + 2], s.get(SIDES[a]));
        }
        return words(s, out, 0, mirror);
    }

    /** The corner of stairs that were just turned about; today's game leaves the inner ones alone from west to east. */
    private static State stairs(State s, int mirror) {
        String shape = s.get("shape");
        if (shape == null || shape.equals("straight") || mirror == FRONT_BACK && shape.startsWith("inner")) {
            return s;
        }
        return s.with("shape", shape.endsWith("left") ? shape.replace("left", "right") : shape.replace("right", "left"));
    }

    private static String word(String side, int turns, int mirror) {
        return Dir.name(dir(mirrored(Dir.of(side), mirror), turns));
    }

    /** Properties whose values are made of two directions: those of rails, jigsaws and crafters. */
    private static State words(State s, State out, int turns, int mirror) {
        if (s.has("orientation")) {
            String[] w = s.get("orientation").split("_");
            return out.with("orientation", word(w[0], turns, mirror) + "_" + word(w[1], turns, mirror));
        }
        String shape = s.get("shape");
        if (shape == null || !s.block.endsWith("rail")) {
            return out;
        }
        String[] w = shape.split("_");
        if (w[0].equals("ascending")) {
            return out.with("shape", "ascending_" + word(w[1], turns, mirror));
        }
        String a = word(w[0], turns, mirror);
        String b = word(w[1], turns, mirror);
        // The straight ones are only north_south and east_west, a corner starts with its north or south.
        boolean first = a.equals("north") && b.equals("south") || a.equals("east") && b.equals("west") || (a.equals("north") || a.equals("south"))
                && Dir.of(b) >= Dir.WEST;
        return out.with("shape", first ? a + "_" + b : b + "_" + a);
    }
}
