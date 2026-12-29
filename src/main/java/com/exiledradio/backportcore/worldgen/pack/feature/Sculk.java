package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/** A patch of sculk: charges that wander off from one place, turn the ground and leave veins behind. */
final class Sculk extends Feature {
    private static final State SCULK = State.of("minecraft:sculk");
    private static final State VEIN = State.of("minecraft:sculk_vein");
    private static final State SENSOR = State.of("minecraft:sculk_sensor");
    private static final State SHRIEKER = State.of("minecraft:sculk_shrieker").with("can_summon", "true");
    private static final State CATALYST = State.of("minecraft:sculk_catalyst");
    private static final Faces VEINS = new Faces(VEIN.block);

    private static final int MOST_CHARGES = 32;
    private static final int REACH = 12;
    private static final int GROWTH_COST = 50;
    private static final int DECAY = 5;
    private static final int MORE_DECAY = 10;
    /** The neighbors a charge can go to, all but the corners, and their numbers. */
    private static final int[][] NEAR = new int[18][];
    private static final int[] NUMBERS = new int[18];

    static {
        int n = 0;
        for (int z = -1; z <= 1; z++) {
            for (int y = -1; y <= 1; y++) {
                for (int x = -1; x <= 1; x++) {
                    int off = Math.abs(x) + Math.abs(y) + Math.abs(z);
                    if (off == 1 || off == 2) {
                        NUMBERS[n] = n;
                        NEAR[n++] = new int[] {x, y, z};
                    }
                }
            }
        }
    }

    private final int charges;
    private final int amount;
    private final int steps;
    private final int growthRounds;
    private final int spreadRounds;
    private final float catalyst;
    private final Numbers.Whole shriekers;

    private Sculk(JsonObject o) {
        this.charges = o.get("charge_count").getAsInt();
        this.amount = o.get("amount_per_charge").getAsInt();
        this.steps = o.get("spread_attempts").getAsInt();
        this.growthRounds = o.get("growth_rounds").getAsInt();
        this.spreadRounds = o.get("spread_rounds").getAsInt();
        // Up to 26.2 the patch put these down itself; today they are features of their own.
        this.catalyst = o.has("catalyst_chance") ? o.get("catalyst_chance").getAsFloat() : -1.0F;
        this.shriekers = o.has("extra_rare_growths") ? Numbers.whole(o.get("extra_rare_growths")) : null;
    }

    static Feature read(String type, JsonObject o) {
        return type.equals("sculk_patch") ? new Sculk(o) : null;
    }

    @Override
    public boolean place(Region r, Rng random, Pos at) {
        if (!starts(r, at)) {
            return false;
        }
        for (int round = 0; round < this.spreadRounds + this.growthRounds; round++) {
            List<Charge> list = new ArrayList<Charge>();
            for (int i = 0; i < Math.min(this.charges, MOST_CHARGES); i++) {
                list.add(new Charge(at, this.amount));
            }
            Spread spread = new Spread(r, random, at, round < this.spreadRounds);
            for (int i = 0; i < this.steps && !list.isEmpty(); i++) {
                List<Charge> left = new ArrayList<Charge>(list.size());
                for (Charge c : list) {
                    spread.step(c);
                    if (c.amount > 0) {
                        left.add(c);
                    }
                }
                list = left;
            }
        }
        if (this.catalyst >= 0.0F || this.shriekers != null) {
            this.extras(r, random, at);
        }
        return true;
    }

    private void extras(Region r, Rng random, Pos at) {
        if (random.nextFloat() <= this.catalyst && r.get(at.down()).fullCollision()) {
            r.set(at, CATALYST);
        }
        int n = this.shriekers == null ? 0 : this.shriekers.pick(random);
        for (int i = 0; i < n; i++) {
            int dx = random.nextInt(5) - 2;
            int dz = random.nextInt(5) - 2;
            Pos p = at.add(dx, 0, dz);
            if (r.empty(p) && r.get(p.down()).sturdy(Dir.UP)) {
                r.set(p, SHRIEKER);
            }
        }
    }

    private static boolean isVein(State s) {
        return s.block.equals(VEIN.block);
    }

    private static boolean starts(Region r, Pos at) {
        State s = r.get(at);
        if (s == SCULK || isVein(s)) {
            return true;
        }
        if (!s.air && !(s.water && s.source())) {
            return false;
        }
        for (int dir = 0; dir < 6; dir++) {
            if (r.get(at.to(dir)).fullCollision()) {
                return true;
            }
        }
        return false;
    }

    /** Some charge on its way. */
    private static final class Charge {
        Pos at;
        int amount;
        int wait;
        /** How many more steps it lasts off sculk. */
        int lasts = 1;
        /** The sides covered by the sculk it came to, a bit each; -1 before it has moved. */
        int sides = -1;

        Charge(Pos at, int amount) {
            this.at = at;
            this.amount = amount;
        }
    }

    /** The charges of one round, and the world they change. */
    private static final class Spread {
        private final Region r;
        private final Rng random;
        private final Pos origin;
        private final boolean veins;

        Spread(Region r, Rng random, Pos origin, boolean veins) {
            this.r = r;
            this.random = random;
            this.origin = origin;
            this.veins = veins;
        }

        void step(Charge c) {
            if (c.wait > 0) {
                c.wait--;
                return;
            }
            State s = this.r.get(c.at);
            if (this.veins && this.growVeins(c, s) && s != SCULK) {
                s = this.r.get(c.at);
            }
            boolean onSculk = s == SCULK || isVein(s);
            c.amount = s == SCULK ? this.feedGrowth(c) : onSculk ? this.feedVein(c) : c.lasts > 0 ? c.amount : 0;
            Pos to = c.amount > 0 ? this.next(c.at) : null;
            this.leave(s, c.at);
            if (to == null) {
                c.amount = 0;
                return;
            }
            c.at = to;
            State there = this.r.get(to);
            if (there == SCULK || isVein(there)) {
                c.sides = 0;
                for (int dir = 0; dir < 6; dir++) {
                    c.sides |= there.yes(Dir.name(dir)) ? 1 << dir : 0;
                }
            }
            c.lasts = onSculk ? 1 : Math.max(c.lasts - 1, 0);
            c.wait = 1;
        }

        private boolean growVeins(Charge c, State s) {
            if (s == SCULK || isVein(s) || c.sides == 0) {
                return VEINS.creepAll(this.r, s, c.at, false);
            }
            if (c.sides < 0) {
                return VEINS.creepAll(this.r, s, c.at, true);
            }
            return (s.air || s.isWater() && s.source()) && this.regrow(c, s);
        }

        /** Puts back a vein the charge had come along, where it still holds. */
        private boolean regrow(Charge c, State was) {
            State s = VEIN;
            for (int dir = 0; dir < 6; dir++) {
                if ((c.sides >> dir & 1) != 0 && Survival.holds(this.r, c.at.x, c.at.y, c.at.z, dir)) {
                    s = s.with(Dir.name(dir), "true");
                }
            }
            if (s == VEIN) {
                return false;
            }
            this.r.set(c.at, was.dry() ? s : s.with("waterlogged", "true"));
            return true;
        }

        /** On sculk a charge pays for a sensor or a shrieker, or fades the more the further it is. */
        private int feedGrowth(Charge c) {
            if (this.random.nextInt(DECAY) != 0) {
                return c.amount;
            }
            boolean home = c.at.equals(this.origin);
            if (!home && this.roomForGrowth(c.at)) {
                if (this.random.nextInt(GROWTH_COST) < c.amount) {
                    Pos up = c.at.up();
                    State s = this.random.nextInt(11) == 0 ? SHRIEKER : SENSOR;
                    this.r.set(up, this.r.get(up).dry() ? s : s.with("waterlogged", "true"));
                }
                return Math.max(0, c.amount - GROWTH_COST);
            }
            if (this.random.nextInt(MORE_DECAY) != 0) {
                return c.amount;
            }
            if (home) {
                return c.amount - 1;
            }
            float out = (float) Math.sqrt(c.at.square(this.origin)) - 1.0F;
            float far = Math.min(1.0F, out * out / 529.0F);
            return c.amount - Math.max(1, (int) ((float) c.amount * far * 0.5F));
        }

        private boolean roomForGrowth(Pos p) {
            State above = this.r.get(p.up());
            if (!above.air && !(above.water && above.source())) {
                return false;
            }
            int n = 0;
            for (int y = 0; y <= 2; y++) {
                for (int z = -4; z <= 4; z++) {
                    for (int x = -4; x <= 4; x++) {
                        if (this.r.in(this.r.get(p.x + x, p.y + y, p.z + z), "sculk_growth_inhibitors") && ++n > 2) {
                            return false;
                        }
                    }
                }
            }
            return true;
        }

        private int feedVein(Charge c) {
            if (this.veins && this.turnGround(c.at)) {
                return c.amount - 1;
            }
            return this.random.nextInt(DECAY) == 0 ? ModernMath.floor((float) c.amount * 0.5F) : c.amount;
        }

        /** Turns one block a vein covers into sculk, and covers what is around that. */
        private boolean turnGround(Pos p) {
            State s = this.r.get(p);
            for (int side : Faces.shuffled(this.random)) {
                Pos on = p.to(side);
                if (s.yes(Dir.name(side)) && this.r.in(this.r.get(on), "sculk_replaceable_world_gen")) {
                    this.r.set(on, SCULK);
                    VEINS.creepAll(this.r, SCULK, on, false);
                    for (int dir = 0; dir < 6; dir++) {
                        if (dir != Dir.back(side)) {
                            this.leave(this.r.get(on.to(dir)), on.to(dir));
                        }
                    }
                    return true;
                }
            }
            return false;
        }

        /** Takes a vein off the sides that are sculk by now. */
        private void leave(State s, Pos p) {
            if (!isVein(s)) {
                return;
            }
            boolean any = false;
            for (int dir = 0; dir < 6; dir++) {
                String side = Dir.name(dir);
                if (s.yes(side)) {
                    if (this.r.get(p.to(dir)) == SCULK) {
                        s = s.with(side, "false");
                    } else {
                        any = true;
                    }
                }
            }
            this.r.set(p, any ? s : this.r.get(p).dry() ? State.AIR : State.WATER);
        }

        /** The neighbor with sculk to go to: the first that has more ground to turn, or the last of the others. */
        private Pos next(Pos p) {
            Pos out = null;
            for (int i : Faces.shuffled(NUMBERS, this.random)) {
                int[] by = NEAR[i];
                Pos to = p.add(by[0], by[1], by[2]);
                int dx = this.origin.x - to.x;
                int dz = this.origin.z - to.z;
                if (dx * dx + dz * dz <= REACH * REACH) {
                    State s = this.r.get(to);
                    if ((s == SCULK || isVein(s)) && this.way(p, by)) {
                        out = to;
                        if (this.hasGround(s, to)) {
                            break;
                        }
                    }
                }
            }
            return out;
        }

        private boolean hasGround(State s, Pos p) {
            for (int dir = 0; dir < 6 && isVein(s); dir++) {
                if (s.yes(Dir.name(dir)) && this.r.in(this.r.get(p.to(dir)), "sculk_replaceable")) {
                    return true;
                }
            }
            return false;
        }

        /** Whether the next block touches this one, or one of the two ways around the corner is open. */
        private boolean way(Pos p, int[] by) {
            return Math.abs(by[0]) + Math.abs(by[1]) + Math.abs(by[2]) == 1
                    || by[0] != 0 && this.open(p, by[0] < 0 ? Dir.WEST : Dir.EAST)
                    || by[1] != 0 && this.open(p, by[1] < 0 ? Dir.DOWN : Dir.UP)
                    || by[2] != 0 && this.open(p, by[2] < 0 ? Dir.NORTH : Dir.SOUTH);
        }

        private boolean open(Pos p, int dir) {
            return !this.r.get(p.to(dir)).sturdy(Dir.back(dir));
        }
    }
}
