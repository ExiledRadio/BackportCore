package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.noise.ModernMath;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;

/** A berg on the sea: a round one or a long one, snow on its top half at times, a bite taken out at others. */
final class Iceberg extends Feature {
    private static final State SNOW = State.of("minecraft:snow_block");
    private static final int WIDEST = 11;

    private final State state;

    Iceberg(State state) {
        this.state = state;
    }

    /** One berg as it is drawn. */
    private static final class Shape {
        Pos at;
        boolean snow;
        boolean oval;
        double angle;
        /** Half the length and half the width of a long one. */
        int length;
        int breadth;
        int width;
        int above;
        int below;
    }

    /** A turned oval around a point: below 0 inside it. */
    private static final class Oval {
        private final double cos;
        private final double sin;
        private final int x;
        private final int z;

        Oval(double angle, int x, int z) {
            this.cos = Math.cos(angle);
            this.sin = Math.sin(angle);
            this.x = x;
            this.z = z;
        }

        double distance(int dx, int dz, int a, int c) {
            double u = ((double) (dx - this.x) * this.cos - (double) (dz - this.z) * this.sin) / (double) a;
            double v = ((double) (dx - this.x) * this.sin + (double) (dz - this.z) * this.cos) / (double) c;
            return u * u + v * v - 1.0D;
        }
    }

    @Override
    public boolean place(Region r, Rng random, Pos origin) {
        Shape s = draw(random, origin.at(r.seaLevel));
        Oval oval = new Oval(s.angle, 0, 0);
        int a = s.oval ? s.length : WIDEST;
        for (int dx = -a; dx < a; dx++) {
            for (int dz = -a; dz < a; dz++) {
                for (int dy = 0; dy < s.above; dy++) {
                    int radius = s.oval ? ovalRadius(dy, s.above, s.width) : roundRadius(random, dy, s.above, s.width);
                    if (s.oval || dx < radius) {
                        this.block(r, random, s, oval, s.above, dx, dy, dz, radius, a);
                    }
                }
            }
        }
        smooth(r, s);
        for (int dx = -a; dx < a; dx++) {
            for (int dz = -a; dz < a; dz++) {
                for (int dy = -1; dy > -s.below; dy--) {
                    int length = s.oval ? ceil((float) a * (1.0F - (float) (dy * dy) / ((float) s.below * 8.0F))) : a;
                    int radius = steepRadius(random, -dy, s.below, s.width);
                    if (dx < radius) {
                        this.block(r, random, s, oval, s.below, dx, dy, dz, radius, length);
                    }
                }
            }
        }
        if (random.nextDouble() > (s.oval ? 0.1D : 0.7D)) {
            bite(r, random, s);
        }
        return true;
    }

    private static Shape draw(Rng random, Pos at) {
        Shape s = new Shape();
        s.at = at;
        s.snow = random.nextDouble() > 0.7D;
        s.angle = random.nextDouble() * 2.0D * Math.PI;
        s.length = 11 - random.nextInt(5);
        s.breadth = 3 + random.nextInt(3);
        s.oval = random.nextDouble() > 0.7D;
        s.above = s.oval ? random.nextInt(6) + 6 : random.nextInt(15) + 3;
        if (!s.oval && random.nextDouble() > 0.9D) {
            s.above += random.nextInt(19) + 7;
        }
        s.below = Math.min(s.above + random.nextInt(11), 18);
        s.width = Math.min(s.above + random.nextInt(7) - random.nextInt(5), WIDEST);
        return s;
    }

    private static int ceil(float v) {
        return (int) Math.ceil((double) v);
    }

    private static int roundRadius(Rng random, int dy, int height, int width) {
        float k = 3.5F - random.nextFloat();
        float size = (1.0F - (float) (dy * dy) / ((float) height * k)) * (float) width;
        if (height > 15 + random.nextInt(5)) {
            int y = dy < 3 + random.nextInt(6) ? dy / 2 : dy;
            size = (1.0F - (float) y / ((float) height * k * 0.4F)) * (float) width;
        }
        return ceil(size / 2.0F);
    }

    private static int ovalRadius(int dy, int height, int width) {
        return ceil((1.0F - (float) (dy * dy) / (float) height) * (float) width / 2.0F);
    }

    private static int steepRadius(Rng random, int dy, int height, int width) {
        float k = 1.0F + random.nextFloat() / 2.0F;
        return ceil((1.0F - (float) dy / ((float) height * k)) * (float) width / 2.0F);
    }

    private void block(Region r, Rng random, Shape s, Oval oval, int height, int dx, int dy, int dz, int radius, int length) {
        double in;
        if (s.oval) {
            int left = height - dy;
            in = oval.distance(dx, dz, length, dy > 0 && left <= 3 ? s.breadth - (4 - left) : s.breadth);
        } else {
            float rough = 10.0F * ModernMath.clamp(random.nextFloat(), 0.2F, 0.8F) / (float) radius;
            in = (double) rough + (double) (dx * dx) + (double) (dz * dz) - (double) (radius * radius);
        }
        if (!(in < 0.0D)) {
            return;
        }
        double edge = s.oval ? -0.5D : (double) (-6 - random.nextInt(3));
        if (in > edge && random.nextDouble() > 0.9D) {
            return;
        }
        this.put(r, random, s, s.at.add(dx, dy, dz), height - dy, height);
    }

    private void put(Region r, Rng random, Shape s, Pos p, int down, int height) {
        State was = r.get(p);
        if (!was.air && was != SNOW && !was.is("minecraft:ice") && !was.water) {
            return;
        }
        boolean even = !s.oval || random.nextDouble() > 0.05D;
        boolean white = s.snow && !was.water && (double) down <= (double) random.nextInt(Math.max(1, height / (s.oval ? 3 : 2))) + (double) height * 0.6D
                && even;
        r.set(p, white ? SNOW : this.state);
    }

    private static boolean ice(State s) {
        return s.is("minecraft:packed_ice") || s == SNOW || s.is("minecraft:blue_ice");
    }

    /** Takes away what hangs in the air or sticks out alone. */
    private static void smooth(Region r, Shape s) {
        int a = s.oval ? s.length : s.width / 2;
        for (int dx = -a; dx <= a; dx++) {
            for (int dz = -a; dz <= a; dz++) {
                for (int dy = 0; dy <= s.above; dy++) {
                    Pos p = s.at.add(dx, dy, dz);
                    State here = r.get(p);
                    boolean ice = ice(here);
                    if (!ice && !here.is("minecraft:snow")) {
                        continue;
                    }
                    if (r.empty(p.down())) {
                        r.set(p, State.AIR);
                        r.set(p.up(), State.AIR);
                    } else if (ice) {
                        int open = 0;
                        for (int dir : Dir.AROUND) {
                            open += ice(r.get(p.to(dir))) ? 0 : 1;
                        }
                        if (open >= 3) {
                            r.set(p, State.AIR);
                        }
                    }
                }
            }
        }
    }

    private static int aside(Rng random, int width) {
        int out = random.nextInt(Math.max(width / 2 - 2, 1));
        return random.nextBoolean() ? width / 2 + 1 - random.nextInt(Math.max(width - width / 2 - 1, 1)) : out;
    }

    private static void bite(Region r, Rng random, Shape s) {
        int signX = random.nextBoolean() ? -1 : 1;
        int signZ = random.nextBoolean() ? -1 : 1;
        int x = aside(random, s.width);
        int z = aside(random, s.width);
        if (s.oval) {
            x = random.nextInt(Math.max(s.length - 5, 1));
            z = x;
        }
        double angle = s.oval ? s.angle + Math.PI / 2.0D : random.nextDouble() * 2.0D * Math.PI;
        Oval oval = new Oval(angle, signX * x, signZ * z);
        for (int dy = 0; dy < s.above - 3; dy++) {
            carve(r, s, oval, roundRadius(random, dy, s.above, s.width), dy);
        }
        // How deep it goes is drawn anew for every layer.
        for (int dy = -1; dy > -s.above + random.nextInt(5); dy--) {
            carve(r, s, oval, steepRadius(random, -dy, s.above, s.width), dy);
        }
    }

    private static void carve(Region r, Shape s, Oval oval, int radius, int dy) {
        int a = radius + 1 + s.length / 3;
        int c = Math.min(radius - 3, 3) + s.breadth / 2 - 1;
        for (int dx = -a; dx < a; dx++) {
            for (int dz = -a; dz < a; dz++) {
                Pos p = s.at.add(dx, dy, dz);
                if (!(oval.distance(dx, dz, a, c) < 0.0D) || !ice(r.get(p))) {
                    continue;
                }
                r.set(p, dy < 0 ? State.WATER : State.AIR);
                if (dy >= 0 && r.get(p.up()).is("minecraft:snow")) {
                    r.set(p.up(), State.AIR);
                }
            }
        }
    }
}
