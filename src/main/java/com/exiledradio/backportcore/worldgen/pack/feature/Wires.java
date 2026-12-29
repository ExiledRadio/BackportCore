package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** {@link Neighbors} of redstone dust, repeaters and tripwire. */
final class Wires {
    /** Full blocks that don't carry a signal on, and the two lower ones that do. */
    private static final Set<String> CUTS = new HashSet<String>(Arrays.asList("beacon", "observer", "piston", "sticky_piston", "redstone_block", "tnt",
            "glowstone", "sea_lantern", "chorus_flower"));
    private static final Set<String> SOURCES = new HashSet<String>(Arrays.asList("redstone_block", "lever", "comparator", "daylight_detector",
            "detector_rail", "target", "tripwire_hook", "trapped_chest", "lectern", "jukebox", "redstone_torch", "redstone_wall_torch", "sculk_sensor",
            "calibrated_sculk_sensor"));

    private Wires() {
    }

    static Neighbors.Rule rule(String id) {
        return id.equals("redstone_wire") ? dust() : id.equals("repeater") ? repeater() : id.equals("tripwire") ? tripwire() : null;
    }

    private static String id(State s) {
        return s.block.substring(s.block.indexOf(':') + 1);
    }

    private static boolean carries(State s) {
        String id = id(s);
        if (id.equals("mud") || id.equals("soul_sand")) {
            return true;
        }
        return s.fullCollision() && (s.opaque() || id.endsWith("shulker_box")) && !CUTS.contains(id) && !id.endsWith("copper_bulb")
                && !id.endsWith("copper_grate");
    }

    /** Whether dust runs to a block; {@code dir} -1 for one a step up or down. */
    private static boolean joins(State s, int dir) {
        String id = id(s);
        if (id.equals("redstone_wire")) {
            return true;
        }
        if (dir < 0) {
            return false;
        }
        if (id.equals("repeater")) {
            return Dir.of(s.get("facing")) >> 1 == dir >> 1;
        }
        if (id.equals("observer")) {
            return Dir.of(s.get("facing")) == dir;
        }
        return SOURCES.contains(id) || id.endsWith("_button") || id.endsWith("_pressure_plate") || id.endsWith("lightning_rod");
    }

    private static boolean carriesDust(State s) {
        return s.sturdy(Dir.UP) || s.is("minecraft:hopper");
    }

    private static String side(Region r, Pos p, int dir) {
        Pos q = p.to(dir);
        State s = r.get(q);
        if (!carries(r.get(p.up())) && (s.block.endsWith("_trapdoor") || carriesDust(s)) && joins(r.get(q.up()), -1)) {
            return s.sturdy(Dir.back(dir)) ? "up" : "side";
        }
        return joins(s, dir) || !carries(s) && joins(r.get(q.down()), -1) ? "side" : "none";
    }

    private static boolean none(State s, int dir) {
        return s.get(Dir.name(dir)).equals("none");
    }

    private static int ends(State s) {
        int n = 0;
        for (int dir : Dir.AROUND) {
            n += none(s, dir) ? 0 : 1;
        }
        return n;
    }

    /** Dust with every end looked up anew: one end alone goes through to the other side, none is a cross. */
    private static State joined(Region r, State s, Pos p) {
        State out = State.of(s.block).with("power", s.get("power"));
        for (int dir : Dir.AROUND) {
            out = out.with(Dir.name(dir), side(r, p, dir));
        }
        if (ends(s) == 0 && ends(out) == 0) {
            return out;
        }
        State was = out;
        for (int dir : Dir.AROUND) {
            if (none(was, dir) && none(was, Dir.left(dir)) && none(was, Dir.right(dir))) {
                out = out.with(Dir.name(dir), "side");
            }
        }
        return out;
    }

    private static Neighbors.Rule dust() {
        return new Neighbors.Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                if (dir == Dir.DOWN) {
                    return carriesDust(side) ? s : State.AIR;
                }
                if (dir == Dir.UP) {
                    return joined(r, s, p);
                }
                String how = side(r, p, dir);
                if (how.equals("none") == none(s, dir) && ends(s) < 4) {
                    return s.with(Dir.name(dir), how);
                }
                State cross = State.of(s.block).with("power", s.get("power"));
                for (int d : Dir.AROUND) {
                    cross = cross.with(Dir.name(d), d == dir ? how : "side");
                }
                return joined(r, cross, p);
            }
        };
    }

    private static Neighbors.Rule repeater() {
        return new Neighbors.Rule() {
            private boolean powers(State s, int dir) {
                return (s.is("minecraft:repeater") || s.is("minecraft:comparator")) && s.yes("powered") && Dir.of(s.get("facing")) == dir;
            }

            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                if (dir == Dir.DOWN) {
                    if (!side.sturdyRigid(Dir.UP)) {
                        return State.AIR;
                    }
                }
                int facing = Dir.of(s.get("facing"));
                if (dir >> 1 == facing >> 1) {
                    return s;
                }
                int a = Dir.right(facing);
                int b = Dir.left(facing);
                return s.with("locked", String.valueOf(this.powers(r.get(p.to(a)), a) || this.powers(r.get(p.to(b)), b)));
            }
        };
    }

    private static Neighbors.Rule tripwire() {
        return new Neighbors.Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                if (!Dir.flat(dir)) {
                    return s;
                }
                boolean joins = side.is("minecraft:tripwire_hook") ? Dir.of(side.get("facing")) == Dir.back(dir) : side.block.equals(s.block);
                return s.with(Dir.name(dir), String.valueOf(joins));
            }
        };
    }
}
