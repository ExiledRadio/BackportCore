package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;

/** {@link Neighbors} of what grows: vines, bamboo, coral, mushroom blocks, dripstone, fire. */
final class Sprouts {
    private static final State BAMBOO = State.of("minecraft:bamboo");
    private static final State FIRE = State.of("minecraft:fire");
    private static final State SOUL_FIRE = State.of("minecraft:soul_fire");

    private Sprouts() {
    }

    static Neighbors.Rule rule(State s, String id) {
        if (id.endsWith("vines") || id.endsWith("vines_plant") || id.startsWith("kelp")) {
            return s.ground.equals("grow") ? climbing(s, id) : null;
        }
        if (id.contains("coral") && !id.startsWith("dead_")) {
            return coral(id);
        }
        if (s.ground.equals("faces")) {
            return faces();
        }
        if (s.ground.equals("speleothem")) {
            return speleothem();
        }
        if (id.equals("vine") || id.equals("pale_moss_carpet")) {
            return id.equals("vine") ? vine() : moss();
        }
        if (id.equals("pale_hanging_moss")) {
            return new Neighbors.Rule() {
                @Override
                State next(Region r, State s, Pos p, int dir, State side) {
                    return s.with("tip", String.valueOf(!r.get(p.down()).block.equals(s.block)));
                }
            };
        }
        if (id.equals("bamboo") || id.equals("bamboo_sapling") || id.equals("big_dripleaf")) {
            return stalks();
        }
        if (id.equals("fire") || id.equals("soul_fire")) {
            return fire();
        }
        if (id.endsWith("mushroom_block") || id.equals("mushroom_stem")) {
            return new Neighbors.Rule() {
                @Override
                State next(Region r, State s, Pos p, int dir, State side) {
                    return side.block.equals(s.block) ? s.with(Dir.name(dir), "false") : s;
                }
            };
        }
        if (id.equals("chorus_plant")) {
            return new Neighbors.Rule() {
                @Override
                State next(Region r, State s, Pos p, int dir, State side) {
                    if (!Survival.can(r, s, p)) {
                        return s;
                    }
                    boolean joins = side.block.equals(s.block) || side.is("minecraft:chorus_flower") || dir == Dir.DOWN && r.in(side, "supports_chorus_plant");
                    return s.with(Dir.name(dir), String.valueOf(joins));
                }
            };
        }
        if (id.startsWith("attached_")) {
            return attached(id);
        }
        return null;
    }

    private static State dies(Region r, State s, Pos p) {
        return Survival.can(r, s, p) ? s : State.AIR;
    }

    /** The stem of a melon or pumpkin that is gone lets go. */
    private static Neighbors.Rule attached(String id) {
        final String fruit = "minecraft:" + id.substring(9, id.length() - 5);
        final State stem = State.of(fruit + "_stem").with("age", "7");
        return new Neighbors.Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                return !side.is(fruit) && dir == Dir.of(s.get("facing")) ? stem : dies(r, s, p);
            }
        };
    }

    /** Vines and kelp that grow from their tip: the last one is the head, the others the body. */
    private static Neighbors.Rule climbing(State s, String id) {
        final boolean isBody = id.endsWith("_plant");
        final String head = isBody ? s.block.substring(0, s.block.length() - 6) : s.block;
        final String body = head + "_plant";
        final int tip = id.startsWith("weeping") || id.startsWith("cave") ? Dir.DOWN : Dir.UP;
        return new Neighbors.Rule() {
            private boolean same(State o) {
                return o.is(head) || o.is(body);
            }

            private State as(String block, State s) {
                State out = State.of(block);
                return s.has("berries") ? out.with("berries", s.get("berries")) : out;
            }

            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                if (isBody) {
                    return dir == tip && !this.same(side) ? this.as(head, s).with("age", String.valueOf(r.own.nextInt(25))) : s;
                }
                if (dir == Dir.back(tip) && Survival.can(r, s, p) && this.same(r.get(p.to(tip))) || dir == tip && this.same(side)) {
                    return this.as(body, s);
                }
                return s;
            }
        };
    }

    /** Coral out of water is going to die, and draws how soon. */
    private static Neighbors.Rule coral(String id) {
        final boolean block = id.endsWith("_block");
        final boolean wall = id.endsWith("wall_fan");
        return new Neighbors.Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                if (!block && dir == (wall ? Dir.back(Dir.of(s.get("facing"))) : Dir.DOWN) && !Survival.can(r, s, p)) {
                    return State.AIR;
                }
                boolean wet = s.yes("waterlogged");
                for (int d = 0; d < 6 && !wet; d++) {
                    wet = r.get(p.to(d)).isWater();
                }
                if (!wet) {
                    r.own.nextInt(40);
                }
                return s;
            }
        };
    }

    /** Lichen and the like let go of what is no longer there. */
    private static Neighbors.Rule faces() {
        return new Neighbors.Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                State out = s.yes(Dir.name(dir)) && !side.holds(Dir.back(dir)) ? s.with(Dir.name(dir), "false") : s;
                for (int d = 0; d < 6; d++) {
                    if (out.yes(Dir.name(d))) {
                        return out;
                    }
                }
                return State.AIR;
            }
        };
    }

    private static Neighbors.Rule vine() {
        return new Neighbors.Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                if (dir == Dir.DOWN) {
                    return s;
                }
                State above = r.get(p.up());
                // As in Survival: today's game asks for the top of the block above.
                boolean any = s.yes("up") && above.holds(Dir.UP);
                State out = s.with("up", String.valueOf(any));
                for (int d : Dir.AROUND) {
                    String name = Dir.name(d);
                    if (s.yes(name)) {
                        boolean holds = Survival.holds(r, p.x, p.y, p.z, d) || above.block.equals(s.block) && above.yes(name);
                        out = out.with(name, String.valueOf(holds));
                        any |= holds;
                    }
                }
                return any ? out : State.AIR;
            }
        };
    }

    private static Neighbors.Rule moss() {
        return new Neighbors.Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                if (!Survival.can(r, s, p)) {
                    return State.AIR;
                }
                boolean base = s.yes("bottom");
                boolean any = base;
                State above = r.get(p.up());
                State below = r.get(p.down());
                for (int d : Dir.AROUND) {
                    String name = Dir.name(d);
                    String how = !Survival.holds(r, p.x, p.y, p.z, d) ? "none" : base ? "low" : s.get(name);
                    if (how.equals("low")) {
                        if (above.block.equals(s.block) && !above.get(name).equals("none") && !above.yes("bottom")) {
                            how = "tall";
                        }
                        if (!base && below.block.equals(s.block) && below.get(name).equals("none")) {
                            how = "none";
                        }
                    }
                    any |= !how.equals("none");
                    s = s.with(name, how);
                }
                return any ? s : State.AIR;
            }
        };
    }

    private static Neighbors.Rule stalks() {
        return new Neighbors.Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                if (s.is("minecraft:bamboo")) {
                    return dir == Dir.UP && side.block.equals(s.block) && side.number("age") > s.number("age") ? s.with("age", "1") : s;
                }
                if (s.is("minecraft:bamboo_sapling")) {
                    return !Survival.can(r, s, p) ? State.AIR : dir == Dir.UP && side.is("minecraft:bamboo") ? BAMBOO : s;
                }
                if (dir == Dir.DOWN && !Survival.can(r, s, p)) {
                    return State.AIR;
                }
                return dir == Dir.UP && side.block.equals(s.block) ? State.of("minecraft:big_dripleaf_stem").like(s) : s;
            }
        };
    }

    private static Neighbors.Rule fire() {
        return new Neighbors.Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                if (!Survival.can(r, s, p)) {
                    return State.AIR;
                }
                State below = r.get(p.down());
                if (s.is("minecraft:soul_fire") || r.in(below, "soul_fire_base_blocks")) {
                    return SOUL_FIRE;
                }
                State out = FIRE.with("age", s.get("age"));
                if (!below.burns() && !below.sturdy(Dir.UP)) {
                    for (int d = Dir.UP; d < 6; d++) {
                        out = out.with(Dir.name(d), String.valueOf(r.get(p.to(d)).burns()));
                    }
                }
                return out;
            }
        };
    }

    private static boolean points(Region r, State s, int tip) {
        return s.ground.equals("speleothem") && r.in(s, "speleothems") && Dir.of(s.get("vertical_direction")) == tip;
    }

    private static Neighbors.Rule speleothem() {
        return new Neighbors.Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                int tip = Dir.of(s.get("vertical_direction"));
                if (Dir.flat(dir) || dir == Dir.back(tip) && !Survival.can(r, s, p)) {
                    return s;
                }
                return s.with("thickness", this.thickness(r, s, p, tip));
            }

            private String thickness(Region r, State s, Pos p, int tip) {
                State ahead = r.get(p.to(tip));
                if (ahead.block.equals(s.block) && points(r, ahead, Dir.back(tip))) {
                    return s.get("thickness").equals("tip_merge") || ahead.get("thickness").equals("tip_merge") ? "tip_merge" : "tip";
                }
                if (!points(r, ahead, tip)) {
                    return "tip";
                }
                if (ahead.get("thickness").startsWith("tip")) {
                    return "frustum";
                }
                return points(r, r.get(p.to(Dir.back(tip))), tip) ? "middle" : "base";
            }
        };
    }
}
