package com.exiledradio.backportcore.worldgen.pack.gen;

import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
import com.exiledradio.backportcore.worldgen.pack.density.Fns;
import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.apache.logging.log4j.LogManager;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** {@code worldgen/carver} (before 26.3 {@code configured_carver}): caves and canyons, and which biomes have them. */
public final class Carvers {
    static final int RANGE = 8;
    private static final int REACH = (4 * 2 - 1) * 16;

    /** Which of a chunk's blocks are carved out. */
    public static final class Mask {
        final int minY;
        final int maxY;
        private final int height;
        private final BitSet set;

        Mask(int minY, int maxY) {
            this.minY = minY;
            this.maxY = maxY;
            this.height = Math.max(maxY - minY + 1, 0);
            this.set = new BitSet(256 * this.height);
        }

        void carve(int x, int y, int z) {
            this.set.set((z + (x << 4)) * this.height + y - this.minY);
        }

        public boolean carved(int x, int y, int z) {
            return y >= this.minY && y <= this.maxY && this.set.get((z + (x << 4)) * this.height + y - this.minY);
        }

        boolean empty() {
            return this.set.isEmpty();
        }
    }

    /** Leaves a block of a hollow in place. */
    private interface Keep {
        boolean keep(double x, double y, double z, int blockY);
    }

    abstract static class Carver {
        float probability;
        Numbers.Height y;

        abstract void carve(Numbers.Heights h, Rng r, int chunkX, int chunkZ, int fromX, int fromZ, Mask mask);
    }

    private final PackData data;
    private final Tags tags;
    private final Map<String, Carver> known = new HashMap<String, Carver>();
    private final Map<PackBiome, List<Carver>> of = new IdentityHashMap<PackBiome, List<Carver>>();

    Carvers(PackData data) {
        this.data = data;
        this.tags = new Tags(data, "worldgen/carver");
    }

    private List<Carver> of(PackBiome biome) {
        List<Carver> out = this.of.get(biome);
        if (out == null) {
            out = new ArrayList<Carver>();
            JsonElement json = biome.json.get("carvers");
            if (json != null && json.isJsonObject()) {
                // Before 1.21.2 there were two kinds, of which "liquid" had been empty since 1.18.
                json = json.getAsJsonObject().get("air");
            }
            for (String id : this.tags.list(json)) {
                Carver c = this.carver(id);
                if (c != null) {
                    out.add(c);
                }
            }
            this.of.put(biome, out);
        }
        return out;
    }

    /** @return null when it can't be read: the pack's dimension goes on without it */
    private Carver carver(String id) {
        Carver c = this.known.get(id);
        if (c == null && !this.known.containsKey(id)) {
            try {
                JsonElement json = this.data.json("carver", id);
                if (json == null) {
                    throw new IllegalArgumentException("no such carver: " + id);
                }
                c = read(json.getAsJsonObject());
            } catch (RuntimeException e) {
                LogManager.getLogger("Backport Core").error("Data packs: carver {} is left out: {}", id, e.getMessage() == null ? e.toString()
                        : e.getMessage());
            }
            this.known.put(id, c);
        }
        return c;
    }

    private static Numbers.Fraction fraction(JsonObject o, String name, float otherwise) {
        return o.has(name) ? Numbers.fraction(o.get(name)) : Numbers.fixed(otherwise);
    }

    static Carver read(JsonObject json) {
        String type = ResourceIds.full(json.get("type").getAsString());
        JsonObject o = json.has("config") ? json.getAsJsonObject("config") : json;
        Carver out;
        if (type.equals("minecraft:canyon")) {
            out = new Canyon(o);
        } else if (type.equals("minecraft:cave") || type.equals("minecraft:nether_cave")) {
            Cave c = new Cave();
            boolean nether = type.equals("minecraft:nether_cave");
            c.horizontal = fraction(o, "horizontal_radius_multiplier", 1.0F);
            c.vertical = fraction(o, "vertical_radius_multiplier", 1.0F);
            c.floor = fraction(o, "floor_level", -0.7F);
            if (o.has("count")) {
                c.count = Numbers.whole(o.get("count"));
                c.thickness = Numbers.fraction(o.get("thickness"));
                c.weird = o.has("weird_thickness_bias") && o.get("weird_thickness_bias").getAsBoolean();
                c.room = Numbers.fraction(o.get("room_vertical_radius_multiplier"));
                c.start = fraction(o, "start_vertical_radius_multiplier", 1.0F);
            } else {
                // What the two kinds had in their code before 26.3.
                c.count = Numbers.whole(new JsonParser().parse("{\"type\":\"very_biased_to_bottom\",\"min_inclusive\":0,\"max_inclusive\":"
                        + (nether ? 9 : 14) + "}"));
                c.thickness = Numbers.fraction(new JsonParser().parse(nether ? "{\"type\":\"trapezoid\",\"min\":0,\"max\":6,\"plateau\":2}"
                        : "{\"type\":\"trapezoid\",\"min\":0,\"max\":3,\"plateau\":1}"));
                c.weird = !nether;
                c.room = fraction(o, "yScale", 0.5F);
                c.start = Numbers.fixed(nether ? 5.0F : 1.0F);
            }
            out = c;
        } else {
            throw new IllegalArgumentException("no such carver type: " + type);
        }
        out.probability = o.get("probability").getAsFloat();
        out.y = Numbers.height(o.get("y"));
        return out;
    }

    /** @return the carved blocks of a chunk, or null for none; the world's lowest layer and its top seven are kept. */
    Mask mask(Terrain t, int chunkX, int chunkZ) {
        Numbers.Heights h = t.seeds.heights;
        Rng.Decor random = new Rng.Decor(new Rng.Legacy(0L));
        Mask mask = new Mask(Math.max(h.minY, t.level.minY) + 1, Math.min(h.maxY(), t.level.maxY()) - 7);
        for (int dx = -RANGE; dx <= RANGE; dx++) {
            for (int dz = -RANGE; dz <= RANGE; dz++) {
                int x = chunkX + dx;
                int z = chunkZ + dz;
                int index = 0;
                for (Carver c : this.of(t.carverBiome(x, z))) {
                    random.large(t.seeds.seed + (long) index, x, z);
                    if (random.nextFloat() <= c.probability) {
                        c.carve(h, random, chunkX, chunkZ, x, z, mask);
                    }
                    index++;
                }
            }
        }
        return mask.empty() ? null : mask;
    }

    static boolean reaches(int chunkX, int chunkZ, double x, double z, int step, int steps, float thickness) {
        double dx = x - (double) ((chunkX << 4) + 8);
        double dz = z - (double) ((chunkZ << 4) + 8);
        double left = (double) (steps - step);
        double r = (double) (thickness + 2.0F + 16.0F);
        return dx * dx + dz * dz - left * left <= r * r;
    }

    static void hollow(int chunkX, int chunkZ, double x, double y, double z, double wide, double high, Mask mask, Keep keep) {
        double most = 16.0D + wide * 2.0D;
        if (Math.abs(x - (double) ((chunkX << 4) + 8)) > most || Math.abs(z - (double) ((chunkZ << 4) + 8)) > most) {
            return;
        }
        int ox = chunkX << 4;
        int oz = chunkZ << 4;
        int x0 = Math.max(ModernMath.floor(x - wide) - ox - 1, 0);
        int x1 = Math.min(ModernMath.floor(x + wide) - ox, 15);
        int y0 = Math.max(ModernMath.floor(y - high) - 1, mask.minY);
        int y1 = Math.min(ModernMath.floor(y + high) + 1, mask.maxY);
        int z0 = Math.max(ModernMath.floor(z - wide) - oz - 1, 0);
        int z1 = Math.min(ModernMath.floor(z + wide) - oz, 15);
        for (int ix = x0; ix <= x1; ix++) {
            double dx = ((double) (ox + ix) + 0.5D - x) / wide;
            for (int iz = z0; iz <= z1; iz++) {
                double dz = ((double) (oz + iz) + 0.5D - z) / wide;
                if (dx * dx + dz * dz >= 1.0D) {
                    continue;
                }
                for (int iy = y1; iy > y0; iy--) {
                    double dy = ((double) iy - 0.5D - y) / high;
                    if (!keep.keep(dx, dy, dz, iy)) {
                        mask.carve(ix, iy, iz);
                    }
                }
            }
        }
    }

    private static final class Cave extends Carver {
        Numbers.Whole count;
        Numbers.Fraction thickness;
        boolean weird;
        Numbers.Fraction room;
        Numbers.Fraction horizontal;
        Numbers.Fraction vertical;
        Numbers.Fraction start;
        Numbers.Fraction floor;

        @Override
        void carve(Numbers.Heights h, Rng r, int chunkX, int chunkZ, int fromX, int fromZ, Mask mask) {
            int caves = this.count.pick(r);
            for (int i = 0; i < caves; i++) {
                double x = (double) ((fromX << 4) + r.nextInt(16));
                double y = (double) this.y.pick(r, h);
                double z = (double) ((fromZ << 4) + r.nextInt(16));
                double wide = (double) this.horizontal.pick(r);
                double high = (double) this.vertical.pick(r);
                double startHigh = (double) this.start.pick(r);
                final double floor = (double) this.floor.pick(r);
                Keep keep = new Keep() {
                    @Override
                    public boolean keep(double dx, double dy, double dz, int blockY) {
                        return dy <= floor || dx * dx + dy * dy + dz * dz >= 1.0D;
                    }
                };
                int tunnels = 1;
                if (r.nextInt(4) == 0) {
                    double scale = (double) this.room.pick(r);
                    float thick = 1.0F + r.nextFloat() * 6.0F;
                    double radius = 1.5D + (double) (ModernMath.sin((double) ((float) Math.PI / 2.0F)) * thick);
                    hollow(chunkX, chunkZ, x + 1.0D, y, z, radius, radius * scale, mask, keep);
                    tunnels += r.nextInt(4);
                }
                for (int j = 0; j < tunnels; j++) {
                    float turn = r.nextFloat() * ((float) Math.PI * 2.0F);
                    float tilt = (r.nextFloat() - 0.5F) / 4.0F;
                    float thick = this.thickness.pick(r);
                    if (this.weird && r.nextInt(10) == 0) {
                        float a = r.nextFloat();
                        thick *= a * r.nextFloat() * 3.0F + 1.0F;
                    }
                    int steps = REACH - r.nextInt(REACH / 4);
                    this.tunnel(chunkX, chunkZ, r.nextLong(), x, y, z, wide, high, thick, turn, tilt, 0, steps, startHigh, mask, keep);
                }
            }
        }

        private void tunnel(int chunkX, int chunkZ, long seed, double x, double y, double z, double wide, double high, float thick, float turn,
                            float tilt, int from, int steps, double scale, Mask mask, Keep keep) {
            Rng r = new Rng.Legacy(seed);
            int split = r.nextInt(steps / 2) + steps / 4;
            boolean steep = r.nextInt(6) == 0;
            float turning = 0.0F;
            float tilting = 0.0F;
            for (int i = from; i < steps; i++) {
                double radius = 1.5D + (double) (ModernMath.sin((double) ((float) Math.PI * (float) i / (float) steps)) * thick);
                double tall = radius * scale;
                float flat = ModernMath.cos((double) tilt);
                x += (double) (ModernMath.cos((double) turn) * flat);
                y += (double) ModernMath.sin((double) tilt);
                z += (double) (ModernMath.sin((double) turn) * flat);
                tilt *= steep ? 0.92F : 0.7F;
                tilt += tilting * 0.1F;
                turn += turning * 0.1F;
                tilting *= 0.9F;
                turning *= 0.75F;
                tilting += (r.nextFloat() - r.nextFloat()) * r.nextFloat() * 2.0F;
                turning += (r.nextFloat() - r.nextFloat()) * r.nextFloat() * 4.0F;
                if (i == split && thick > 1.0F) {
                    for (int side = -1; side <= 1; side += 2) {
                        long next = r.nextLong();
                        this.tunnel(chunkX, chunkZ, next, x, y, z, wide, high, r.nextFloat() * 0.5F + 0.5F,
                                side < 0 ? turn - (float) Math.PI / 2.0F : turn + (float) Math.PI / 2.0F, tilt / 3.0F, i, steps, 1.0D, mask, keep);
                    }
                    return;
                }
                if (r.nextInt(4) != 0) {
                    if (!reaches(chunkX, chunkZ, x, z, i, steps, thick)) {
                        return;
                    }
                    hollow(chunkX, chunkZ, x, y, z, radius * wide, tall * high, mask, keep);
                }
            }
        }
    }

    private static final class Canyon extends Carver {
        final Numbers.Fraction tilt;
        final Numbers.Fraction scale;
        final Numbers.Fraction distance;
        final Numbers.Fraction thickness;
        final Numbers.Fraction wide;
        final int smooth;
        final float high;
        final float highMiddle;

        Canyon(JsonObject o) {
            JsonObject shape = o.getAsJsonObject("shape");
            this.tilt = Numbers.fraction(o.get("vertical_rotation"));
            this.scale = Numbers.fraction(shape.has("y_scale") ? shape.get("y_scale") : o.get("yScale"));
            this.distance = Numbers.fraction(shape.get("distance_factor"));
            this.thickness = Numbers.fraction(shape.get("thickness"));
            this.wide = Numbers.fraction(shape.get("horizontal_radius_factor"));
            this.smooth = shape.get("width_smoothness").getAsInt();
            this.high = shape.get("vertical_radius_default_factor").getAsFloat();
            this.highMiddle = shape.get("vertical_radius_center_factor").getAsFloat();
        }

        @Override
        void carve(final Numbers.Heights h, Rng from, int chunkX, int chunkZ, int fromX, int fromZ, Mask mask) {
            double x = (double) ((fromX << 4) + from.nextInt(16));
            double y = (double) this.y.pick(from, h);
            double z = (double) ((fromZ << 4) + from.nextInt(16));
            float turn = from.nextFloat() * ((float) Math.PI * 2.0F);
            float tilt = this.tilt.pick(from);
            double scale = (double) this.scale.pick(from);
            float thick = this.thickness.pick(from);
            int steps = (int) ((float) REACH * this.distance.pick(from));
            Rng r = new Rng.Legacy(from.nextLong());
            final float[] widths = new float[h.height];
            float width = 1.0F;
            for (int i = 0; i < widths.length; i++) {
                if (i == 0 || r.nextInt(this.smooth) == 0) {
                    float a = r.nextFloat();
                    width = 1.0F + a * r.nextFloat();
                }
                widths[i] = width * width;
            }
            Keep keep = new Keep() {
                @Override
                public boolean keep(double dx, double dy, double dz, int blockY) {
                    return (dx * dx + dz * dz) * (double) widths[blockY - h.minY - 1] + dy * dy / 6.0D >= 1.0D;
                }
            };
            float turning = 0.0F;
            float tilting = 0.0F;
            for (int i = 0; i < steps; i++) {
                double radius = 1.5D + (double) (ModernMath.sin((double) ((float) i * (float) Math.PI / (float) steps)) * thick);
                double tall = radius * scale;
                radius *= (double) this.wide.pick(r);
                float middle = 1.0F - Math.abs(0.5F - (float) i / (float) steps) * 2.0F;
                tall = (double) (this.high + this.highMiddle * middle) * tall * (double) (r.nextFloat() * (1.0F - 0.75F) + 0.75F);
                float flat = ModernMath.cos((double) tilt);
                float rise = ModernMath.sin((double) tilt);
                x += (double) (ModernMath.cos((double) turn) * flat);
                y += (double) rise;
                z += (double) (ModernMath.sin((double) turn) * flat);
                tilt *= 0.7F;
                tilt += tilting * 0.05F;
                turn += turning * 0.05F;
                tilting *= 0.8F;
                turning *= 0.5F;
                tilting += (r.nextFloat() - r.nextFloat()) * r.nextFloat() * 2.0F;
                turning += (r.nextFloat() - r.nextFloat()) * r.nextFloat() * 4.0F;
                if (r.nextInt(4) != 0) {
                    if (!reaches(chunkX, chunkZ, x, z, i, steps, thick)) {
                        return;
                    }
                    hollow(chunkX, chunkZ, x, y, z, radius, tall, mask, keep);
                }
            }
        }
    }
}
