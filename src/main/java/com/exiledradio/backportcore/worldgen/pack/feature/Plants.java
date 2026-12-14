package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;

/** Blocks that go into the world as more than one, or change with what is around them. */
final class Plants {
    private static final State CARPET = State.of("minecraft:pale_moss_carpet");

    private Plants() {
    }

    /** A plant of two halves. */
    static boolean isTall(State s) {
        return s.ground.startsWith("double ") || s.ground.equals("small_dripleaf") || s.ground.equals("tall_seagrass") || s.ground.equals("pitcher_crop");
    }

    static State wetAsHere(Region r, Pos p, State s) {
        return s.with("waterlogged", String.valueOf(r.get(p).isWater()));
    }

    static void tall(Region r, State s, Pos p) {
        r.set(p, wetAsHere(r, p, s.with("half", "lower")));
        Pos up = p.up();
        r.set(up, wetAsHere(r, up, s.with("half", "upper")));
    }

    static boolean isCarpet(State s) {
        return s.block.equals(CARPET.block);
    }

    static void carpet(Region r, Pos p, Rng random) {
        State low = sides(r, CARPET, p);
        r.set(p, low);
        State top = topper(r, p, random);
        if (top != null) {
            r.set(p.up(), top);
            r.set(p, sides(r, low, p));
        }
    }

    private static State sides(Region r, State s, Pos p) {
        boolean base = s.yes("bottom");
        State above = r.get(p.up());
        State below = r.get(p.down());
        for (int dir : Dir.AROUND) {
            String name = Dir.name(dir);
            String side = Survival.holds(r, p.x, p.y, p.z, dir) ? "low" : "none";
            if (side.equals("low")) {
                if (isCarpet(above) && !above.get(name).equals("none") && !above.yes("bottom")) {
                    side = "tall";
                }
                if (!base && isCarpet(below) && below.get(name).equals("none")) {
                    side = "none";
                }
            }
            s = s.with(name, side);
        }
        return s;
    }

    /** The part that climbs the walls one block up, or null. */
    private static State topper(Region r, Pos p, Rng random) {
        Pos up = p.up();
        State was = r.get(up);
        if (isCarpet(was) ? was.yes("bottom") : !was.replaceable()) {
            return null;
        }
        State s = sides(r, CARPET.with("bottom", "false"), up);
        boolean any = false;
        for (int dir : Dir.AROUND) {
            String name = Dir.name(dir);
            if (!s.get(name).equals("none")) {
                if (random.nextBoolean()) {
                    any = true;
                } else {
                    s = s.with(name, "none");
                }
            }
        }
        return any && s != was ? s : null;
    }
}
