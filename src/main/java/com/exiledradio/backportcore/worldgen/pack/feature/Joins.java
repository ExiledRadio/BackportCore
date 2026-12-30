package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;

/** {@link Neighbors} of what joins its neighbors: fences, walls, panes, stairs, chests, beds, wires. */
final class Joins {

    private Joins() {
    }

    static Neighbors.Rule rule(State s, String id) {
        if (id.endsWith("_bed")) {
            return bed();
        }
        if (id.endsWith("chest") && s.has("type")) {
            return chest(id.contains("copper"));
        }
        if (id.endsWith("_stairs")) {
            return stairs();
        }
        if (id.endsWith("_fence_gate")) {
            return gate();
        }
        if (id.endsWith("_fence")) {
            return fence();
        }
        if (isBars(s)) {
            return bars();
        }
        if (isWall(s)) {
            return wall();
        }
        return Wires.rule(id);
    }

    private static boolean isBars(State s) {
        return s.block.endsWith("_pane") || s.block.endsWith("_bars");
    }

    private static boolean isWall(State s) {
        return s.has("up") && "none,low,tall".contains(String.valueOf(s.get("north")));
    }

    static boolean isStairs(State s) {
        return s.has("shape") && s.has("half");
    }

    /** Full blocks nothing joins all the same. */
    private static boolean apart(Region r, State s) {
        return s.block.endsWith("_leaves") || s.is("minecraft:barrier") || s.is("minecraft:carved_pumpkin") || s.is("minecraft:jack_o_lantern")
                || s.is("minecraft:melon") || s.is("minecraft:pumpkin") || r.in(s, "shulker_boxes");
    }

    /** Whether a gate closes the way a fence runs. */
    private static boolean gateAlong(State s, int dir) {
        return s.block.endsWith("_fence_gate") && Dir.of(s.get("facing")) >= Dir.WEST != dir >= Dir.WEST;
    }

    private static Neighbors.Rule fence() {
        return new Neighbors.Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                if (!Dir.flat(dir)) {
                    return s;
                }
                boolean same = r.in(side, "fences") && r.in(side, "wooden_fences") == r.in(s, "wooden_fences");
                boolean joins = same || gateAlong(side, dir) || side.sturdy(Dir.back(dir)) && !apart(r, side);
                return s.with(Dir.name(dir), String.valueOf(joins));
            }
        };
    }

    private static Neighbors.Rule bars() {
        return new Neighbors.Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                if (!Dir.flat(dir)) {
                    return s;
                }
                boolean joins = isBars(side) || r.in(side, "walls") || side.sturdy(Dir.back(dir)) && !apart(r, side);
                return s.with(Dir.name(dir), String.valueOf(joins));
            }
        };
    }

    private static Neighbors.Rule gate() {
        return new Neighbors.Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                if (!Dir.flat(dir) || !gateAlong(s, dir)) {
                    return s;
                }
                return s.with("in_wall", String.valueOf(r.in(side, "walls") || r.in(r.get(p.to(Dir.back(dir))), "walls")));
            }
        };
    }

    private static Neighbors.Rule wall() {
        return new Neighbors.Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                if (dir == Dir.DOWN) {
                    return s;
                }
                State above = dir == Dir.UP ? side : r.get(p.up());
                int covers = covers(above, p);
                boolean[] joined = new boolean[6];
                boolean[] tall = new boolean[6];
                for (int d : Dir.AROUND) {
                    String name = Dir.name(d);
                    if (d == dir) {
                        joined[d] = r.in(side, "walls") || isBars(side) || gateAlong(side, d) || side.sturdy(Dir.back(d)) && !apart(r, side);
                    } else {
                        joined[d] = !s.get(name).equals("none");
                    }
                    tall[d] = joined[d] && (covers >> d & 1) != 0;
                    s = s.with(name, tall[d] ? "tall" : joined[d] ? "low" : "none");
                }
                return s.with("up", String.valueOf(this.post(r, above, joined, tall, (covers & 1) != 0)));
            }

            private boolean post(Region r, State above, boolean[] joined, boolean[] tall, boolean covered) {
                if (isWall(above) && above.yes("up")) {
                    return true;
                }
                boolean ends = joined[Dir.NORTH] != joined[Dir.SOUTH] || joined[Dir.WEST] != joined[Dir.EAST];
                if (ends || !joined[Dir.NORTH] && !joined[Dir.WEST]) {
                    return true;
                }
                if (tall[Dir.NORTH] && tall[Dir.SOUTH] || tall[Dir.WEST] && tall[Dir.EAST]) {
                    return false;
                }
                return covered || r.in(above, "wall_post_override");
            }
        };
    }

    /**
     * Which parts of a wall the block above lies on: bit 0 the post, bit {@code dir} the arm of a direction. By the box
     * a body runs into, not the one things stand on.
     */
    static int covers(State s, Pos p) {
        int all = 1 | 1 << Dir.NORTH | 1 << Dir.SOUTH | 1 << Dir.WEST | 1 << Dir.EAST;
        if (s.block.endsWith("_leaves") || s.is("minecraft:chorus_flower")) {
            return all;
        }
        if (s.block.endsWith("hanging_sign") || s.is("minecraft:snow") && s.get("layers").equals("1")) {
            return 0;
        }
        if (s.sturdy(Dir.DOWN)) {
            return all;
        }
        int out = s.sturdyCenter(Dir.DOWN) ? 1 : 0;
        if (s.block.endsWith("_fence") || isBars(s) || isWall(s)) {
            for (int d : Dir.AROUND) {
                String side = s.get(Dir.name(d));
                out |= side.equals("false") || side.equals("none") ? 0 : 1 << d;
            }
            return out;
        }
        if (s.ground.equals("speleothem") && !s.is("minecraft:icicle") && s.get("thickness").equals("base")) {
            int x = aside(p) & 15;
            int z = aside(p) >> 8 & 15;
            return out | (x < 4 ? 1 << Dir.WEST : x > 11 ? 1 << Dir.EAST : 0) | (z < 4 ? 1 << Dir.NORTH : z > 11 ? 1 << Dir.SOUTH : 0);
        }
        if (s.is("minecraft:bamboo")) {
            int x = aside(p) & 15;
            int z = aside(p) >> 8 & 15;
            return (x == 7 || x == 8) && (z == 7 || z == 8) ? 1 : 0;
        }
        if (!s.has("facing")) {
            return out;
        }
        int facing = Dir.of(s.get("facing"));
        if (s.block.endsWith("_fence_gate")) {
            return s.yes("open") ? out : 1 | 1 << Dir.left(facing) | 1 << Dir.right(facing);
        }
        if (s.is("minecraft:bell") && s.get("attachment").equals("floor")) {
            return out | 1 << Dir.left(facing) | 1 << Dir.right(facing);
        }
        if (s.block.endsWith("piston") && s.yes("extended") && Dir.flat(facing)) {
            return all & ~(1 << facing);
        }
        if (s.block.endsWith("chest") && s.has("type") && !s.get("type").equals("single")) {
            return out | 1 << other(s);
        }
        return out;
    }

    /** How far off the middle of its place a bamboo or a dripstone stands: the low four bits for x, bits 8 to 11 for z. */
    private static int aside(Pos p) {
        long mix = (long) (p.x * 3129871) ^ (long) p.z * 116129781L;
        return (int) (mix * mix * 42317861L + mix * 11L >> 16) & 0xFFF;
    }

    private static Neighbors.Rule stairs() {
        return new Neighbors.Rule() {
            private boolean turns(Region r, State s, Pos p, State o, int blocked) {
                int facing = Dir.of(s.get("facing"));
                if (!isStairs(o) || !o.get("half").equals(s.get("half")) || Dir.of(o.get("facing")) >> 1 == facing >> 1) {
                    return false;
                }
                State beside = r.get(p.to(blocked));
                return !isStairs(beside) || !beside.get("facing").equals(s.get("facing")) || !beside.get("half").equals(s.get("half"));
            }

            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                if (!Dir.flat(dir)) {
                    return s;
                }
                int facing = Dir.of(s.get("facing"));
                State back = r.get(p.to(facing));
                if (isStairs(back)) {
                    int to = Dir.of(back.get("facing"));
                    if (this.turns(r, s, p, back, Dir.back(to))) {
                        return s.with("shape", to == Dir.left(facing) ? "outer_left" : "outer_right");
                    }
                }
                State front = r.get(p.to(Dir.back(facing)));
                if (isStairs(front)) {
                    int to = Dir.of(front.get("facing"));
                    if (this.turns(r, s, p, front, to)) {
                        return s.with("shape", to == Dir.left(facing) ? "inner_left" : "inner_right");
                    }
                }
                return s.with("shape", "straight");
            }
        };
    }

    /** Where the other half of a double chest is. */
    private static int other(State s) {
        int facing = Dir.of(s.get("facing"));
        return s.get("type").equals("left") ? Dir.right(facing) : Dir.left(facing);
    }

    private static Neighbors.Rule chest(final boolean copper) {
        return new Neighbors.Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                boolean fits = copper ? r.in(side, "copper_chests") && side.has("type") : side.block.equals(s.block);
                State out = s;
                if (fits && Dir.flat(dir)) {
                    String type = side.get("type");
                    if (s.get("type").equals("single") && !type.equals("single") && s.get("facing").equals(side.get("facing"))
                            && other(side) == Dir.back(dir)) {
                        out = s.with("type", type.equals("left") ? "right" : "left");
                    }
                } else if (other(s) == dir) {
                    out = s.with("type", "single");
                }
                // Two copper chests of one pair are as old as each other.
                return copper && fits && !out.get("type").equals("single") && other(out) == dir ? State.of(side.block).like(out) : out;
            }
        };
    }

    private static Neighbors.Rule bed() {
        return new Neighbors.Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                int facing = Dir.of(s.get("facing"));
                if (dir != (s.get("part").equals("foot") ? facing : Dir.back(facing))) {
                    return s;
                }
                return side.block.equals(s.block) && !side.get("part").equals(s.get("part")) ? s.with("occupied", side.get("occupied")) : State.AIR;
            }
        };
    }
}
