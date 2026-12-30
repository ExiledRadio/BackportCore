package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;

/** Whether a block can stay where it is: a flower on dirt, a torch on a post, vines on a wall. */
public final class Survival {
    private static final String[] SIDES = {"down", "up", "north", "south", "west", "east"};

    private Survival() {
    }

    public static boolean can(Region r, State s, Pos p) {
        return can(r, s, p.x, p.y, p.z);
    }

    public static boolean can(Region r, State s, int x, int y, int z) {
        String rule = s.ground;
        if (rule.equals("always")) {
            return true;
        }
        if (rule.startsWith("double ")) {
            if (s.get("half").equals("upper")) {
                return lowerHalf(r, s, x, y, z);
            }
            rule = rule.substring(7);
        }
        State below = r.get(x, y - 1, z);
        if (rule.startsWith("on:")) {
            return r.in(below, rule.substring(3));
        }
        switch (rule) {
            case "floor":
                return below.sturdy(Dir.UP);
            case "solid":
                return below.solid();
            case "center":
                return center(below, Dir.UP);
            case "rigid":
                return below.sturdyRigid(Dir.UP);
            case "plate":
                return below.sturdyRigid(Dir.UP) || below.sturdyCenter(Dir.UP);
            case "any":
                return !below.air;
            case "behind": {
                int facing = Dir.of(s.get("facing"));
                return at(r, x, y, z, Dir.back(facing)).sturdy(facing);
            }
            case "behind_solid":
                return at(r, x, y, z, Dir.back(Dir.of(s.get("facing")))).solid();
            case "hung":
                return r.get(x, y + 1, z).sturdy(Dir.DOWN);
            case "hung_center":
                return r.get(x, y + 1, z).sturdyCenter(Dir.DOWN);
            case "lantern":
                return s.yes("hanging") ? center(r, r.get(x, y + 1, z), Dir.DOWN) : center(below, Dir.UP);
            case "spore_blossom":
                return center(r, r.get(x, y + 1, z), Dir.DOWN) && !r.get(x, y, z).isWater();
            case "lever":
                return lever(r, s, x, y, z);
            case "bell":
                return bell(r, s, x, y, z);
            case "wire":
                return below.sturdy(Dir.UP) || below.is("minecraft:hopper");
            case "door":
                return s.get("half").equals("lower") ? below.sturdy(Dir.UP) : below.block.equals(s.block);
            case "bubbles":
                return below.block.equals(s.block) || r.in(below, "enables_bubble_column_push_up") || r.in(below, "enables_bubble_column_drag_down");
            case "faces":
                return faces(r, s, x, y, z);
            case "snow":
                return !r.in(below, "cannot_support_snow_layer") && (r.in(below, "support_override_snow_layer") || below.fullTop()
                        || below.block.equals(s.block) && below.get("layers").equals("8"));
            case "speleothem":
                return speleothem(r, s, x, y, z);
            case "farmland": {
                State top = r.get(x, y + 1, z);
                return !top.solid() || r.in(top, "maintains_farmland");
            }
            case "path": {
                State top = r.get(x, y + 1, z);
                return !top.solid() || top.block.endsWith("_fence_gate");
            }
            case "fire":
                return fire(r, below, x, y, z);
            case "scaffolding":
                return scaffold(r, x, y, z) < 7;
            case "piston_head":
                return false;
            default:
                return plant(rule, r, s, below, x, y, z);
        }
    }

    /** What grows, each by its own rule. */
    private static boolean plant(String rule, Region r, State s, State below, int x, int y, int z) {
        switch (rule) {
            case "crop":
                return light(r, x, y, z) && r.in(below, "supports_crops");
            case "pitcher_crop":
                if (s.get("half").equals("upper")) {
                    return lowerHalf(r, s, x, y, z);
                }
                return light(r, x, y, z) && r.in(below, "supports_crops");
            case "cactus":
                return cactus(r, s, below, x, y, z);
            case "cactus_flower":
                return r.in(below, "support_override_cactus_flower") || below.sturdyCenter(Dir.UP);
            case "sugar_cane":
                return sugarCane(r, s, below, x, y, z);
            case "big_dripleaf":
                return below.block.equals(s.block) || below.is("minecraft:big_dripleaf_stem") || r.in(below, "supports_big_dripleaf");
            case "big_dripleaf_stem":
                return bigDripleafStem(r, s, below, x, y, z);
            case "small_dripleaf":
                return smallDripleaf(r, s, below, x, y, z);
            case "chorus_flower":
                return chorusFlower(r, below, x, y, z);
            case "chorus_plant":
                return chorusPlant(r, s, below, x, y, z);
            case "cocoa":
                return r.in(at(r, x, y, z, Dir.of(s.get("facing"))), "supports_cocoa");
            case "propagule":
                return s.yes("hanging") ? r.in(r.get(x, y + 1, z), "supports_hanging_mangrove_propagule") : r.in(below, "supports_mangrove_propagule");
            case "grow":
                return grow(r, s, x, y, z);
            case "moss": {
                State top = r.get(x, y + 1, z);
                return top.holds(Dir.DOWN) || top.block.equals(s.block);
            }
            case "moss_carpet":
                return s.yes("bottom") ? !below.air : below.block.equals(s.block) && below.yes("bottom");
            case "vine":
                return vine(r, s, x, y, z);
            case "lily_pad": {
                return (below.source() && r.fluidIn(below, "minecraft:supports_lily_pad") || r.in(below, "supports_lily_pad")) && r.get(x, y, z).dry();
            }
            case "frogspawn":
                return (below.source() && r.fluidIn(below, "minecraft:supports_frogspawn") || r.in(below, "supports_frogspawn")) && r.get(x, y, z).dry();
            case "pickle":
                return below.someTop() || below.sturdy(Dir.UP);
            case "seagrass":
                return below.sturdy(Dir.UP) && !r.in(below, "cannot_support_seagrass");
            case "tall_seagrass":
                return tallSeagrass(r, s, below, x, y, z);
            default:
                throw new IllegalStateException("what " + s.block + " stands on: " + rule);
        }
    }

    /** On its ground with nothing solid beside it and no liquid above. */
    private static boolean cactus(Region r, State s, State below, int x, int y, int z) {
        for (int dir : Dir.AROUND) {
            State side = at(r, x, y, z, dir);
            if (side.solid() || side.isLava()) {
                return false;
            }
        }
        State over = r.get(x, y + 1, z);
        return (below.block.equals(s.block) || r.in(below, "supports_cactus")) && !over.water && !over.lava;
    }

    /** On itself, or on its ground beside water. */
    private static boolean sugarCane(Region r, State s, State below, int x, int y, int z) {
        if (below.block.equals(s.block)) {
            return true;
        }
        if (r.in(below, "supports_sugar_cane")) {
            for (int dir : Dir.AROUND) {
                State side = at(r, x, y - 1, z, dir);
                if (r.fluidIn(side, "minecraft:supports_sugar_cane_adjacently") || r.in(side, "supports_sugar_cane_adjacently")) {
                    return true;
                }
            }
        }
        return false;
    }

    /** A block that clings: every side it shows holds, and it shows one. */
    private static boolean faces(Region r, State s, int x, int y, int z) {
        boolean any = false;
        for (int dir = 0; dir < 6; dir++) {
            if (s.yes(SIDES[dir])) {
                if (!holds(r, x, y, z, dir)) {
                    return false;
                }
                any = true;
            }
        }
        return any;
    }

    /** On firm ground, or beside something that burns. */
    private static boolean fire(Region r, State below, int x, int y, int z) {
        if (below.sturdy(Dir.UP)) {
            return true;
        }
        for (int dir = 0; dir < 6; dir++) {
            if (at(r, x, y, z, dir).burns()) {
                return true;
            }
        }
        return false;
    }

    /** Where a bell hangs or stands. */
    private static boolean bell(Region r, State s, int x, int y, int z) {
        String how = s.get("attachment");
        if (how.equals("ceiling")) {
            return center(r, r.get(x, y + 1, z), Dir.DOWN);
        }
        int to = how.equals("floor") ? Dir.DOWN : Dir.of(s.get("facing"));
        return at(r, x, y, z, to).sturdy(Dir.back(to));
    }

    /** The side a lever or button is on. */
    private static boolean lever(Region r, State s, int x, int y, int z) {
        String face = s.get("face");
        int out = face.equals("ceiling") ? Dir.DOWN : face.equals("floor") ? Dir.UP : Dir.of(s.get("facing"));
        return at(r, x, y, z, Dir.back(out)).sturdy(out);
    }

    /** In full water on firm ground; its upper half on its lower. */
    private static boolean tallSeagrass(Region r, State s, State below, int x, int y, int z) {
        if (s.get("half").equals("upper")) {
            return lowerHalf(r, s, x, y, z);
        }
        State here = r.get(x, y, z);
        return below.sturdy(Dir.UP) && !r.in(below, "cannot_support_seagrass") && here.isWater() && here.fluidAmount == 8;
    }

    /** On clay or moss, or on dirt under still water. */
    private static boolean smallDripleaf(Region r, State s, State below, int x, int y, int z) {
        if (s.get("half").equals("upper")) {
            return lowerHalf(r, s, x, y, z);
        }
        return r.in(below, "supports_small_dripleaf") || r.get(x, y, z).isWater() && r.get(x, y, z).source() && r.in(below, "supports_vegetation");
    }

    /** Behind its tip: firm, or another that points the same way. */
    private static boolean speleothem(Region r, State s, int x, int y, int z) {
        int tip = Dir.of(s.get("vertical_direction"));
        State behind = at(r, x, y, z, Dir.back(tip));
        return behind.sturdy(tip) || behind.block.equals(s.block) && s.get("vertical_direction").equals(behind.get("vertical_direction"));
    }

    /** Between its ground and its leaf. */
    private static boolean bigDripleafStem(Region r, State s, State below, int x, int y, int z) {
        State top = r.get(x, y + 1, z);
        return (below.block.equals(s.block) || r.in(below, "supports_big_dripleaf")) && (top.block.equals(s.block) || top.is("minecraft:big_dripleaf"));
    }

    static State at(Region r, int x, int y, int z, int dir) {
        return r.get(x + Dir.x(dir), y + Dir.y(dir), z + Dir.z(dir));
    }

    private static boolean center(State s, int side) {
        return s.sturdyCenter(side);
    }

    private static boolean center(Region r, State s, int side) {
        return !(side == Dir.DOWN && r.in(s, "unstable_bottom_center")) && s.sturdyCenter(side);
    }

    /** Before its light is worked out a chunk is as bright as day. */
    private static boolean light(Region r, int x, int y, int z) {
        return true;
    }

    private static boolean lowerHalf(Region r, State s, int x, int y, int z) {
        State below = r.get(x, y - 1, z);
        return below.block.equals(s.block) && below.get("half").equals("lower");
    }

    /** Whether vines, lichen and moss hold on to the neighbor in a direction. */
    public static boolean holds(Region r, int x, int y, int z, int dir) {
        return at(r, x, y, z, dir).holds(Dir.back(dir));
    }

    private static boolean grow(Region r, State s, int x, int y, int z) {
        String id = s.block;
        int up = id.equals("minecraft:weeping_vines") || id.equals("minecraft:weeping_vines_plant") || id.startsWith("minecraft:cave_vines") ? Dir.DOWN
                : Dir.UP;
        State on = at(r, x, y, z, Dir.back(up));
        if (id.startsWith("minecraft:kelp") && r.in(on, "cannot_support_kelp")) {
            return false;
        }
        String head = id.endsWith("_plant") ? id.substring(0, id.length() - 6) : id;
        return on.block.equals(head) || on.block.equals(head + "_plant") || on.sturdy(up);
    }

    private static boolean chorusFlower(Region r, State below, int x, int y, int z) {
        if (below.is("minecraft:chorus_plant") || r.in(below, "supports_chorus_flower")) {
            return true;
        }
        if (!below.air) {
            return false;
        }
        boolean one = false;
        for (int dir : Dir.AROUND) {
            State side = at(r, x, y, z, dir);
            if (side.is("minecraft:chorus_plant")) {
                if (one) {
                    return false;
                }
                one = true;
            } else if (!side.air) {
                return false;
            }
        }
        return one;
    }

    private static boolean chorusPlant(Region r, State s, State below, int x, int y, int z) {
        boolean between = !r.get(x, y + 1, z).air && !below.air;
        for (int dir : Dir.AROUND) {
            if (at(r, x, y, z, dir).block.equals(s.block)) {
                if (between) {
                    return false;
                }
                State under = at(r, x, y - 1, z, dir);
                if (under.block.equals(s.block) || r.in(under, "supports_chorus_plant")) {
                    return true;
                }
            }
        }
        return below.block.equals(s.block) || r.in(below, "supports_chorus_plant");
    }

    private static boolean vine(Region r, State s, int x, int y, int z) {
        State above = r.get(x, y + 1, z);
        // Today's game asks for the wrong side of the block above here, its top.
        if (s.yes("up") && above.holds(Dir.UP)) {
            return true;
        }
        for (int dir : Dir.AROUND) {
            if (s.yes(SIDES[dir]) && (holds(r, x, y, z, dir) || above.block.equals(s.block) && above.yes(SIDES[dir]))) {
                return true;
            }
        }
        return false;
    }

    private static int scaffold(Region r, int x, int y, int z) {
        State below = r.get(x, y - 1, z);
        int out = 7;
        if (below.is("minecraft:scaffolding")) {
            out = below.number("distance");
        } else if (below.sturdy(Dir.UP)) {
            return 0;
        }
        for (int dir : Dir.AROUND) {
            State side = at(r, x, y, z, dir);
            if (side.is("minecraft:scaffolding")) {
                out = Math.min(out, side.number("distance") + 1);
            }
        }
        return out;
    }
}
