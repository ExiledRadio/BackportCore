package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Arrays;

/** Ores: veins of round blobs along a line, and scattered single blocks. */
final class Ores {

    private Ores() {
    }

    /** The blocks to replace and with what. */
    static final class Targets {
        private final Match[] from;
        private final State[] to;

        Targets(JsonArray list, Features f) {
            this.from = new Match[list.size()];
            this.to = new State[list.size()];
            for (int i = 0; i < list.size(); i++) {
                JsonObject o = list.get(i).getAsJsonObject();
                this.from[i] = Match.read(o.get("target"), f);
                this.to[i] = State.read(o.get("state"));
            }
        }

        /** The first target a block meets, or -1. */
        int find(State s, int y, Rng random) {
            for (int i = 0; i < this.from.length; i++) {
                if (this.from[i].test(s, y, random)) {
                    return i;
                }
            }
            return -1;
        }

        State state(int i) {
            return this.to[i];
        }
    }

    static Feature read(String type, JsonObject o, Features f) {
        if (type.equals("replace_single_block")) {
            final Targets targets = new Targets(o.getAsJsonArray(o.has("replacements") ? "replacements" : "targets"), f);
            return new Feature() {
                @Override
                public boolean place(Region r, Rng random, Pos at) {
                    int i = targets.find(r.get(at), at.y, random);
                    if (i >= 0) {
                        r.set(at, targets.state(i));
                    }
                    return true;
                }
            };
        }
        if (!type.equals("ore") && !type.equals("scattered_ore")) {
            return null;
        }
        JsonElement list = o.get("targets");
        if (list == null) {
            // 1.16: one target and its ore.
            JsonArray one = new JsonArray();
            one.add(o);
            list = one;
        }
        Targets targets = new Targets(list.getAsJsonArray(), f);
        int size = o.get("size").getAsInt();
        float discard = o.has("discard_chance_on_air_exposure") ? o.get("discard_chance_on_air_exposure").getAsFloat() : 0.0F;
        return type.equals("ore") ? new Vein(targets, size, discard) : new Scattered(targets, size, discard);
    }

    private static boolean buried(Region r, Rng random, float discard, int x, int y, int z) {
        if (discard <= 0.0F || discard < 1.0F && random.nextFloat() >= discard) {
            return true;
        }
        for (int dir = 0; dir < 6; dir++) {
            if (r.empty(x + Dir.x(dir), y + Dir.y(dir), z + Dir.z(dir))) {
                return false;
            }
        }
        return true;
    }

    private static final class Scattered extends Feature {
        private final Targets targets;
        private final int size;
        private final float discard;

        Scattered(Targets targets, int size, float discard) {
            this.targets = targets;
            this.size = size;
            this.discard = discard;
        }

        private static int off(Rng random, int reach) {
            return Math.round((random.nextFloat() - random.nextFloat()) * (float) reach);
        }

        @Override
        public boolean place(Region r, Rng random, Pos at) {
            int tries = random.nextInt(this.size + 1);
            for (int i = 0; i < tries; i++) {
                int reach = Math.min(i, 7);
                int x = at.x + off(random, reach);
                int y = at.y + off(random, reach);
                int z = at.z + off(random, reach);
                int target = this.targets.find(r.get(x, y, z), y, random);
                if (target >= 0 && buried(r, random, this.discard, x, y, z)) {
                    r.set(x, y, z, this.targets.state(target));
                }
            }
            return true;
        }
    }

    private static final class Vein extends Feature {
        private final Targets targets;
        private final int size;
        private final float discard;

        Vein(Targets targets, int size, float discard) {
            this.targets = targets;
            this.size = size;
            this.discard = discard;
        }

        @Override
        public boolean place(Region r, Rng random, Pos at) {
            float dir = random.nextFloat() * (float) Math.PI;
            float spread = (float) this.size / 8.0F;
            int reach = (int) Math.ceil((double) (((float) this.size / 16.0F * 2.0F + 1.0F) / 2.0F));
            double dx = Math.sin((double) dir) * (double) spread;
            double dz = Math.cos((double) dir) * (double) spread;
            double y0 = (double) (at.y + random.nextInt(3) - 2);
            double y1 = (double) (at.y + random.nextInt(3) - 2);
            int around = (int) Math.ceil((double) spread) + reach;
            int startX = at.x - around;
            int startZ = at.z - around;
            int low = at.y - 2 - reach;
            for (int x = startX; x < startX + 2 * around; x++) {
                for (int z = startZ; z < startZ + 2 * around; z++) {
                    if (r.top(Heightmap.OCEAN_FLOOR_WG, x, z) >= low) {
                        return this.vein(r, random, (double) at.x + dx, (double) at.x - dx, (double) at.z + dz, (double) at.z - dz, y0, y1, startX, startZ,
                                2 * around);
                    }
                }
            }
            return false;
        }

        private boolean vein(Region r, Rng random, double x0, double x1, double z0, double z1, double y0, double y1, int startX, int startZ, int width) {
            double[] balls = this.balls(random, x0, x1, z0, z1, y0, y1);
            int[] min = new int[width * width];
            int[] max = new int[width * width];
            Arrays.fill(min, Integer.MAX_VALUE);
            Arrays.fill(max, Integer.MIN_VALUE);
            for (int i = 0; i < this.size; i++) {
                double radius = balls[i * 4 + 3];
                if (!(radius < 0.0)) {
                    columns(r, balls, i * 4, startX, startZ, width, min, max);
                }
            }
            int placed = 0;
            for (int i = 0; i < width * width; i++) {
                if (min[i] == Integer.MAX_VALUE) {
                    continue;
                }
                int x = startX + i / width;
                int z = startZ + i % width;
                if (!r.canWrite(x, z)) {
                    continue;
                }
                for (int y = min[i]; y <= max[i]; y++) {
                    int target = this.targets.find(r.get(x, y, z), y, random);
                    if (target >= 0 && buried(r, random, this.discard, x, y, z)) {
                        r.raw(x, y, z, this.targets.state(target));
                        placed++;
                    }
                }
            }
            return placed > 0;
        }

        /** Balls along the line, x, y, z and radius each; one inside another gets radius -1. */
        private double[] balls(Rng random, double x0, double x1, double z0, double z1, double y0, double y1) {
            double[] balls = new double[this.size * 4];
            double largest = 0.0;
            for (int i = 0; i < this.size; i++) {
                float step = (float) i / (float) this.size;
                balls[i * 4] = ModernMath.lerp((double) step, x0, x1);
                balls[i * 4 + 1] = ModernMath.lerp((double) step, y0, y1);
                balls[i * 4 + 2] = ModernMath.lerp((double) step, z0, z1);
                double s = random.nextDouble() * (double) this.size / 16.0;
                double radius = ((double) (ModernMath.sin((double) ((float) Math.PI * step)) + 1.0F) * s + 1.0) / 2.0;
                balls[i * 4 + 3] = radius;
                largest = Math.max(largest, radius);
            }
            double ax = x1 - x0;
            double ay = y1 - y0;
            double az = z1 - z0;
            double gap = Math.sqrt(ax * ax + ay * ay + az * az) / (double) this.size;
            for (int i = 0; i < this.size - 1; i++) {
                double radius = balls[i * 4 + 3];
                if (radius <= 0.0) {
                    continue;
                }
                for (int j = i + 1; j < this.size; j++) {
                    double other = balls[j * 4 + 3];
                    if (other <= 0.0) {
                        continue;
                    }
                    double far = (double) (j - i) * gap;
                    double more = radius - other;
                    if (more * more > far * far) {
                        if (!(more > 0.0)) {
                            balls[i * 4 + 3] = -1.0;
                            break;
                        }
                        balls[j * 4 + 3] = -1.0;
                    }
                    if (far > largest) {
                        break;
                    }
                }
            }
            return balls;
        }

        private static void columns(Region r, double[] balls, int at, int startX, int startZ, int width, int[] min, int[] max) {
            double cx = balls[at];
            double cy = balls[at + 1];
            double cz = balls[at + 2];
            double radius = balls[at + 3];
            double square = radius * radius;
            int x0 = Math.max(ModernMath.floor(cx - radius), startX);
            int z0 = Math.max(ModernMath.floor(cz - radius), startZ);
            int x1 = ModernMath.clamp(ModernMath.floor(cx + radius), x0, startX + width - 1);
            int z1 = ModernMath.clamp(ModernMath.floor(cz + radius), z0, startZ + width - 1);
            for (int x = x0; x <= x1; x++) {
                double dx = (double) x + 0.5 - cx;
                double left = square - dx * dx;
                if (left <= 0.0) {
                    continue;
                }
                for (int z = z0; z <= z1; z++) {
                    double dz = (double) z + 0.5 - cz;
                    double rest = left - dz * dz;
                    if (rest <= 0.0) {
                        continue;
                    }
                    double half = Math.sqrt(rest);
                    int low = Math.max(ModernMath.floor(cy - 0.5 - half) + 1, r.minY);
                    int high = Math.min((int) Math.ceil(cy - 0.5 + half) - 1, r.maxY());
                    if (low <= high) {
                        int i = (x - startX) * width + z - startZ;
                        min[i] = Math.min(min[i], low);
                        max[i] = Math.max(max[i], high);
                    }
                }
            }
        }
    }
}
