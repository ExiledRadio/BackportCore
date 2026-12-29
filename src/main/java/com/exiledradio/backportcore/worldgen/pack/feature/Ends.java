package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/** What stands in the End: its pillars, islands, gateways and platforms, chorus plants; and the platform of the void. */
final class Ends {
    private static final State BEDROCK = State.of("minecraft:bedrock");
    private static final State END_STONE = State.of("minecraft:end_stone");
    private static final State OBSIDIAN = State.of("minecraft:obsidian");
    private static final State GATEWAY = State.of("minecraft:end_gateway");
    private static final State PORTAL = State.of("minecraft:end_portal");
    private static final State TORCH = State.of("minecraft:wall_torch");
    private static final State BARS = State.of("minecraft:iron_bars");
    private static final State FIRE = State.of("minecraft:fire");
    private static final State SOUL_FIRE = State.of("minecraft:soul_fire");

    private Ends() {
    }

    static Feature read(String type, JsonObject o, Features f) {
        if (type.equals("end_gateway")) {
            return gateway(o);
        }
        if (type.equals("end_island")) {
            return island();
        }
        if (type.equals("end_platform")) {
            return platform();
        }
        if (type.equals("end_podium")) {
            return podium(yes(o, "active"));
        }
        if (type.equals("end_spike")) {
            return new Pillars(o);
        }
        if (type.equals("chorus_plant")) {
            return new Chorus();
        }
        if (type.equals("void_start_platform")) {
            return voidPlatform();
        }
        return null;
    }

    private static boolean yes(JsonObject o, String name) {
        return o.has(name) && o.get(name).getAsBoolean();
    }

    private static Feature gateway(JsonObject o) {
        final JsonObject tag;
        if (o.has("exit")) {
            tag = new JsonObject();
            tag.addProperty("Age", 0L);
            tag.add("exit_portal", o.get("exit"));
            if (yes(o, "exact")) {
                tag.addProperty("ExactTeleport", true);
            }
        } else {
            tag = null;
        }
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dy = -2; dy <= 2; dy++) {
                        for (int dx = -1; dx <= 1; dx++) {
                            boolean end = Math.abs(dy) == 2;
                            boolean shell = end ? dx == 0 && dz == 0 : dy != 0 && (dx == 0 || dz == 0);
                            boolean middle = dx == 0 && dy == 0 && dz == 0;
                            r.set(at.add(dx, dy, dz), middle ? GATEWAY : shell ? BEDROCK : State.AIR);
                        }
                    }
                }
                if (tag != null) {
                    r.data(at, tag);
                }
                return true;
            }
        };
    }

    private static Feature island() {
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                float size = (float) random.nextInt(3) + 4.0F;
                for (int y = 0; size > 0.5F; y--) {
                    int out = (int) Math.ceil((double) size);
                    for (int x = -out; x <= out; x++) {
                        for (int z = -out; z <= out; z++) {
                            if ((float) (x * x + z * z) <= (size + 1.0F) * (size + 1.0F)) {
                                r.set(at.add(x, y, z), END_STONE);
                            }
                        }
                    }
                    size -= (float) random.nextInt(2) + 0.5F;
                }
                return true;
            }
        };
    }

    private static Feature platform() {
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                for (int dz = -2; dz <= 2; dz++) {
                    for (int dx = -2; dx <= 2; dx++) {
                        for (int dy = -1; dy < 3; dy++) {
                            put(r, at.add(dx, dy, dz), dy == -1 ? OBSIDIAN : State.AIR);
                        }
                    }
                }
                return true;
            }
        };
    }

    /** Puts a block where it isn't yet. */
    private static void put(Region r, Pos p, State s) {
        if (!r.get(p).block.equals(s.block)) {
            r.set(p, s);
        }
    }

    /** The bowl of the exit portal; an active one leaves alone what is right already. */
    private static Feature podium(final boolean active) {
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                for (int dz = -4; dz <= 4; dz++) {
                    for (int dy = -1; dy <= 32; dy++) {
                        for (int dx = -4; dx <= 4; dx++) {
                            double far = (double) (dx * dx + dy * dy + dz * dz);
                            if (far < 3.5D * 3.5D) {
                                this.part(r, at.add(dx, dy, dz), dy, far < 2.5D * 2.5D);
                            }
                        }
                    }
                }
                for (int y = 0; y < 4; y++) {
                    r.set(at.up(y), BEDROCK);
                }
                for (int dir : Dir.AROUND) {
                    r.set(at.up(2).to(dir), TORCH.with("facing", Dir.name(dir)));
                }
                return true;
            }

            private void part(Region r, Pos p, int dy, boolean inside) {
                if (dy <= 0 && dy < 0 == inside) {
                    r.set(p, BEDROCK);
                    return;
                }
                State s = dy < 0 ? END_STONE : dy == 0 && active ? PORTAL : State.AIR;
                if (active) {
                    put(r, p, s);
                } else {
                    r.set(p, s);
                }
            }
        };
    }

    /** One of the pillars with a crystal on top. */
    private static final class Pillar {
        final int x;
        final int z;
        final int radius;
        final int height;
        final boolean caged;

        Pillar(int x, int z, int radius, int height, boolean caged) {
            this.x = x;
            this.z = z;
            this.radius = radius;
            this.height = height;
            this.caged = caged;
        }
    }

    private static final class Pillars extends Feature {
        private final List<Pillar> given = new ArrayList<Pillar>();
        private final JsonObject crystal = new JsonObject();
        /** The last world's own pillars, and what they were drawn from. */
        private List<Pillar> own;
        private long ownKey = -1L;

        Pillars(JsonObject o) {
            JsonArray list = o.getAsJsonArray("spikes");
            if (list != null) {
                for (JsonElement e : list) {
                    JsonObject p = e.getAsJsonObject();
                    this.given.add(new Pillar(number(p, "centerX"), number(p, "centerZ"), number(p, "radius"), number(p, "height"), yes(p, "guarded")));
                }
            }
            if (o.has("crystal_beam_target")) {
                this.crystal.add("beam_target", o.get("crystal_beam_target"));
            }
            if (yes(o, "crystal_invulnerable")) {
                this.crystal.addProperty("Invulnerable", true);
            }
        }

        private static int number(JsonObject o, String name) {
            return o.has(name) ? o.get(name).getAsInt() : 0;
        }

        /** The ten pillars of a world whose packs name none: a ring, its sizes shuffled by the seed. */
        private synchronized List<Pillar> of(long seed) {
            long key = new Rng.Legacy(seed).nextLong() & 65535L;
            if (this.ownKey != key) {
                List<Integer> sizes = Corals.shuffled(new Rng.Legacy(key), 0, 1, 2, 3, 4, 5, 6, 7, 8, 9);
                List<Pillar> out = new ArrayList<Pillar>();
                for (int i = 0; i < 10; i++) {
                    double angle = 2.0D * (-Math.PI + Math.PI / 10.0D * (double) i);
                    int size = sizes.get(i);
                    out.add(new Pillar(ModernMath.floor(42.0D * Math.cos(angle)), ModernMath.floor(42.0D * Math.sin(angle)), 2 + size / 3, 76 + size * 3,
                            size == 1 || size == 2));
                }
                this.own = out;
                this.ownKey = key;
            }
            return this.own;
        }

        @Override
        public boolean place(Region r, Rng random, Pos at) {
            for (Pillar p : this.given.isEmpty() ? this.of(r.seed) : this.given) {
                if (at.x >> 4 == p.x >> 4 && at.z >> 4 == p.z >> 4) {
                    this.build(r, random, p);
                }
            }
            return true;
        }

        private void build(Region r, Rng random, Pillar p) {
            for (int dz = -p.radius; dz <= p.radius; dz++) {
                for (int y = r.minY; y <= p.height + 10; y++) {
                    for (int dx = -p.radius; dx <= p.radius; dx++) {
                        if (y < p.height && dx * dx + dz * dz <= p.radius * p.radius + 1) {
                            r.set(p.x + dx, y, p.z + dz, OBSIDIAN);
                        } else if (y > 65) {
                            r.set(p.x + dx, y, p.z + dz, State.AIR);
                        }
                    }
                }
            }
            if (p.caged) {
                cage(r, new Pos(p.x, p.height, p.z));
            }
            Pos top = new Pos(p.x, p.height + 1, p.z);
            r.entity("minecraft:end_crystal", (double) p.x + 0.5D, (double) top.y, (double) p.z + 0.5D, random.nextFloat() * 360.0F, this.crystal);
            r.set(top.down(), BEDROCK);
            r.set(top, fire(r, top));
        }

        /** Iron bars on four sides and over the crystal. */
        private static void cage(Region r, Pos at) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    for (int dy = 0; dy <= 3; dy++) {
                        boolean roof = dy == 3;
                        boolean alongZ = Math.abs(dx) == 2 || roof;
                        boolean alongX = Math.abs(dz) == 2 || roof;
                        if (alongX || alongZ) {
                            r.set(at.add(dx, dy, dz), BARS.with("north", String.valueOf(alongZ && dz != -2)).with("south", String.valueOf(alongZ && dz != 2))
                                    .with("west", String.valueOf(alongX && dx != -2)).with("east", String.valueOf(alongX && dx != 2)));
                        }
                    }
                }
            }
        }

        private static State fire(Region r, Pos p) {
            State below = r.get(p.down());
            if (r.in(below, "soul_fire_base_blocks")) {
                return SOUL_FIRE;
            }
            State out = FIRE;
            if (!below.burns() && !below.sturdy(Dir.UP)) {
                for (int dir = 1; dir < 6; dir++) {
                    out = out.with(Dir.name(dir), String.valueOf(r.get(p.to(dir)).burns()));
                }
            }
            return out;
        }
    }

    private static final class Chorus extends Feature {
        private static final State STEM = State.of("minecraft:chorus_plant");
        private static final State FLOWER = State.of("minecraft:chorus_flower").with("age", "5");
        private static final int REACH = 8;

        @Override
        public boolean place(Region r, Rng random, Pos at) {
            if (!r.empty(at) || !r.in(r.get(at.down()), "supports_chorus_plant")) {
                return false;
            }
            stem(r, at);
            grow(r, random, at, at, 0);
            return true;
        }

        /** Puts a stem joined to what is around it. */
        private static void stem(Region r, Pos p) {
            State s = STEM;
            for (int dir = 0; dir < 6; dir++) {
                State side = r.get(p.to(dir));
                boolean joins = side.block.equals(STEM.block) || side.block.equals(FLOWER.block) || dir == Dir.DOWN && r.in(side, "supports_chorus_plant");
                s = s.with(Dir.name(dir), String.valueOf(joins));
            }
            r.set(p, s);
        }

        private static boolean free(Region r, Pos p, int except) {
            for (int dir : Dir.AROUND) {
                if (dir != except && !r.empty(p.to(dir))) {
                    return false;
                }
            }
            return true;
        }

        private static void grow(Region r, Rng random, Pos from, Pos root, int depth) {
            int height = random.nextInt(4) + (depth == 0 ? 2 : 1);
            for (int i = 1; i <= height; i++) {
                Pos p = from.up(i);
                if (!free(r, p, -1)) {
                    return;
                }
                stem(r, p);
                stem(r, p.down());
            }
            Pos top = from.up(height);
            boolean branched = false;
            int tries = depth < 4 ? random.nextInt(4) + (depth == 0 ? 1 : 0) : 0;
            for (int i = 0; i < tries; i++) {
                int dir = Dir.randomAround(random);
                Pos p = top.to(dir);
                if (Math.abs(p.x - root.x) < REACH && Math.abs(p.z - root.z) < REACH && r.empty(p) && r.empty(p.down()) && free(r, p, Dir.back(dir))) {
                    branched = true;
                    stem(r, p);
                    stem(r, top);
                    grow(r, random, p, root, depth + 1);
                }
            }
            if (!branched) {
                r.set(top, FLOWER);
            }
        }
    }

    /** The stone platform of a world of nothing, its middle of cobblestone; only the chunks around 0, 0 have a part of it. */
    private static Feature voidPlatform() {
        final State middle = State.of("minecraft:cobblestone");
        return new Feature() {
            @Override
            public boolean place(Region r, Rng random, Pos at) {
                int x0 = at.x >> 4 << 4;
                int z0 = at.z >> 4 << 4;
                if (Math.max(Math.abs(x0), Math.abs(z0)) > 16) {
                    return true;
                }
                for (int z = z0; z < z0 + 16; z++) {
                    for (int x = x0; x < x0 + 16; x++) {
                        if (Math.max(Math.abs(x - 8), Math.abs(z - 8)) <= 16) {
                            r.set(x, at.y + 3, z, x == 8 && z == 8 ? middle : State.STONE);
                        }
                    }
                }
                return true;
            }
        };
    }
}
