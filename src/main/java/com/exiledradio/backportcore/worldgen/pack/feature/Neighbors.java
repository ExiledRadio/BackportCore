package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What a block turns into when one next to it changes: fences join, stairs turn corners, torches fall off. Only what a
 * template or a tree asks for goes through here, features don't. What today's game does a tick later (cactus breaking,
 * sand falling) is not done; water that has to flow is marked.
 */
final class Neighbors {
    /** The order a block goes through its neighbors in. */
    private static final int[] ORDER = {Dir.WEST, Dir.EAST, Dir.NORTH, Dir.SOUTH, Dir.DOWN, Dir.UP};
    /** Blocks one can get into, or stands a little lower on, with the outline of a whole one. */
    private static final Set<String> WHOLE = new HashSet<String>(Arrays.asList("cobweb", "end_gateway", "firefly_bush", "honey_block", "kelp_plant", "mud",
            "powder_snow", "sculk_shrieker", "soul_sand"));
    private static final int ANY = 6;
    private static final int BEHIND = 7;

    /** What one kind of block does. */
    abstract static class Rule {
        abstract State next(Region r, State s, Pos p, int dir, State side);
    }

    private static final Rule STAYS = new Rule() {
        @Override
        State next(Region r, State s, Pos p, int dir, State side) {
            return s;
        }
    };
    private static final Map<String, Rule> RULES = new ConcurrentHashMap<String, Rule>();

    private Neighbors() {
    }

    /** @param side the block now next to it in the direction {@code dir} */
    static State next(Region r, State s, Pos p, int dir, State side) {
        if (s.air) {
            return s;
        }
        Rule rule = RULES.get(s.block);
        if (rule == null) {
            rule = rule(s, s.block.substring(s.block.indexOf(':') + 1));
            RULES.put(s.block, rule);
        }
        State out = rule.next(r, s, p, dir, side);
        boolean flows = s.water || s.lava ? s.source() || side.source() : s.isWater() && !s.ground.equals("tall_seagrass")
                && (out.block.equals(s.block) || !out.air && !s.ground.equals("grow") || waits(s));
        if (flows && r.canWrite(p.x, p.z)) {
            r.flow(p);
        }
        return out;
    }

    /** Blocks whose water moves though they themselves are gone. */
    private static boolean waits(State s) {
        String id = s.block.substring(s.block.indexOf(':') + 1);
        return s.ground.equals("faces") || s.ground.equals("lantern") || s.ground.equals("propagule") || id.equals("small_dripleaf")
                || id.startsWith("amethyst") || id.endsWith("amethyst_bud") || id.equals("ice_crystal") || id.startsWith("dead_");
    }

    /** The block after looking at all six around it. */
    static State settled(Region r, State s, Pos p) {
        for (int dir : ORDER) {
            s = next(r, s, p, dir, r.get(p.to(dir)));
        }
        return s;
    }

    /** Whether the outline of a block is the whole cube. */
    static boolean fills(State s) {
        String id = s.block.substring(s.block.indexOf(':') + 1);
        if (s.ground.startsWith("double ")) {
            return !s.ground.equals("double crop");
        }
        if (s.ground.equals("faces") || id.equals("vine")) {
            for (int dir = 0; dir < 6; dir++) {
                if (s.yes(Dir.name(dir))) {
                    return false;
                }
            }
            return true;
        }
        if (id.equals("pale_moss_carpet")) {
            return !s.yes("bottom") && s.get("north").equals("none") && s.get("east").equals("none") && s.get("south").equals("none")
                    && s.get("west").equals("none");
        }
        if (id.equals("snow")) {
            return s.get("layers").equals("8");
        }
        if (id.equals("sweet_berry_bush") || id.equals("wheat")) {
            return s.get("age").equals(id.equals("wheat") ? "7" : "3");
        }
        return WHOLE.contains(id) || s.fullCollision();
    }

    private static Rule rule(State s, String id) {
        Rule joins = Joins.rule(s, id);
        if (joins != null) {
            return joins;
        }
        Rule plants = Sprouts.rule(s, id);
        if (plants != null) {
            return plants;
        }
        if (s.ground.equals("door")) {
            return door();
        }
        if (s.ground.startsWith("double ") || s.ground.equals("small_dripleaf") || s.ground.equals("tall_seagrass") || s.ground.equals("pitcher_crop")) {
            return tall();
        }
        if (id.equals("nether_portal")) {
            return Doorways.rule();
        }
        if (id.equals("bell")) {
            return bell();
        }
        if (id.equals("piston_head")) {
            return piston();
        }
        if (id.endsWith("campfire")) {
            return new Rule() {
                @Override
                State next(Region r, State s, Pos p, int dir, State side) {
                    return dir == Dir.DOWN ? s.with("signal_fire", String.valueOf(side.is("minecraft:hay_block"))) : s;
                }
            };
        }
        if (id.endsWith("concrete_powder")) {
            return concrete(State.of(s.block.replace("_powder", "")));
        }
        if (id.equals("jukebox")) {
            return new Rule() {
                @Override
                State next(Region r, State s, Pos p, int dir, State side) {
                    State above = r.get(p.up());
                    boolean plays = r.in(above, "jukebox_containers") && above.hasTile()
                            && (!above.block.endsWith("chest") || "single".equals(above.get("type")));
                    return s.with("playlist_mode", String.valueOf(plays));
                }
            };
        }
        if (id.equals("potent_sulfur")) {
            return sulfur();
        }
        if (s.has("snowy")) {
            return new Rule() {
                @Override
                State next(Region r, State s, Pos p, int dir, State side) {
                    return dir == Dir.UP ? s.with("snowy", String.valueOf(r.in(side, "snow"))) : s;
                }
            };
        }
        if (id.endsWith("_mushroom") && !s.has("facing") || id.equals("leaf_litter")) {
            return drops(ANY);
        }
        int from = id.endsWith("rail") || id.endsWith("candle") ? -1 : support(s.ground, id);
        return from < 0 ? STAYS : drops(from);
    }

    /** The side on which a block that can't stay notices it, {@link #ANY}, {@link #BEHIND} or -1 for one that waits a tick. */
    private static int support(String ground, String id) {
        if (ground.startsWith("behind") || ground.equals("lever") || ground.equals("lantern") || ground.equals("cocoa")) {
            return BEHIND;
        }
        if (ground.equals("hung") || ground.equals("hung_center") || ground.equals("spore_blossom")) {
            return Dir.UP;
        }
        if (ground.startsWith("on:") || ground.equals("any") && id.endsWith("carpet")) {
            return ANY;
        }
        switch (ground) {
            case "crop":
            case "lily_pad":
            case "cactus_flower":
            case "frogspawn":
            case "pickle":
            case "seagrass":
            case "snow":
            case "propagule":
                return ANY;
            case "floor":
            case "solid":
            case "center":
            case "rigid":
            case "plate":
            case "any":
                return Dir.DOWN;
            default:
                return -1;
        }
    }

    private static int behind(State s) {
        if (s.has("hanging")) {
            return s.yes("hanging") ? Dir.UP : Dir.DOWN;
        }
        String face = s.get("face");
        if (face != null && !face.equals("wall")) {
            return face.equals("ceiling") ? Dir.UP : Dir.DOWN;
        }
        int facing = Dir.of(s.get("facing"));
        return s.ground.equals("cocoa") ? facing : Dir.back(facing);
    }

    private static Rule drops(final int from) {
        return new Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                boolean looks = from == ANY || dir == (from == BEHIND ? behind(s) : from);
                return looks && !Survival.can(r, s, p) ? State.AIR : s;
            }
        };
    }

    private static Rule door() {
        return new Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                boolean lower = s.get("half").equals("lower");
                if (dir == (lower ? Dir.UP : Dir.DOWN)) {
                    return side.ground.equals("door") && !side.get("half").equals(s.get("half")) ? side.with("half", s.get("half")) : State.AIR;
                }
                return lower && dir == Dir.DOWN && !Survival.can(r, s, p) ? State.AIR : s;
            }
        };
    }

    /** Plants of two halves, which live and die together. */
    private static Rule tall() {
        return new Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                boolean whole = !s.is("minecraft:pitcher_crop") || s.number("age") >= 3;
                boolean other = dir == (s.get("half").equals("lower") ? Dir.UP : Dir.DOWN);
                if (whole && other && !(side.block.equals(s.block) && !side.get("half").equals(s.get("half")))) {
                    return State.AIR;
                }
                return Survival.can(r, s, p) ? s : State.AIR;
            }
        };
    }

    private static Rule bell() {
        return new Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                String how = s.get("attachment");
                int facing = Dir.of(s.get("facing"));
                int on = how.equals("floor") ? Dir.DOWN : how.equals("ceiling") ? Dir.UP : facing;
                boolean both = how.equals("double_wall");
                if (dir == on && !both && !Survival.can(r, s, p)) {
                    return State.AIR;
                }
                if (dir == facing || dir == Dir.back(facing)) {
                    if (both && !side.sturdy(dir)) {
                        return s.with("attachment", "single_wall").with("facing", Dir.name(Dir.back(dir)));
                    }
                    if (how.equals("single_wall") && dir == Dir.back(facing) && side.sturdy(facing)) {
                        return s.with("attachment", "double_wall");
                    }
                }
                return s;
            }
        };
    }

    private static Rule piston() {
        return new Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                if (dir != Dir.back(Dir.of(s.get("facing")))) {
                    return s;
                }
                String base = s.get("type").equals("normal") ? "minecraft:piston" : "minecraft:sticky_piston";
                State on = r.get(p.to(dir));
                boolean fits = on.is(base) && on.yes("extended") || on.is("minecraft:moving_piston");
                return fits && on.get("facing").equals(s.get("facing")) ? s : State.AIR;
            }
        };
    }

    private static Rule concrete(final State hard) {
        return new Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                for (int d = Dir.UP; d < 6; d++) {
                    State near = r.get(p.to(d));
                    if (near.isWater() && !near.sturdy(Dir.back(d))) {
                        return hard;
                    }
                }
                return s;
            }
        };
    }

    /** Potent sulfur under water bubbles, or erupts when what it lies on is hot. */
    private static Rule sulfur() {
        return new Rule() {
            @Override
            State next(Region r, State s, Pos p, int dir, State side) {
                String name = "potent_sulfur_state";
                State above = r.get(p.up());
                if (!above.isWater() || !above.source()) {
                    return s.with(name, "dry");
                }
                State below = r.get(p.down());
                boolean calm = below.dry() || below.source();
                if (calm && r.in(below, "causes_continuous_geyser_eruptions")) {
                    return s.with(name, "continuous");
                }
                if (calm && r.in(below, "causes_periodic_geyser_eruptions")) {
                    return s.get(name).equals("erupting") ? s : s.with(name, "dormant");
                }
                return s.with(name, "wet");
            }
        };
    }
}
