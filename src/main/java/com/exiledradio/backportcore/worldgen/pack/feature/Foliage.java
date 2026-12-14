package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.gen.Numbers;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;
import com.google.gson.JsonObject;

/** The leaves around the ends of a tree's trunk and branches: a {@code foliage_placer} of a pack. */
abstract class Foliage {
    private final Numbers.Whole radius;
    private final Numbers.Whole offset;

    Foliage(JsonObject o) {
        this.radius = Numbers.whole(o.get("radius"));
        this.offset = Numbers.whole(o.get("offset"));
    }

    abstract int height(Rng random, int treeHeight);

    int radius(Rng random, int trunkHeight) {
        return this.radius.pick(random);
    }

    final void place(Growth g, Growth.Crown c, int height, int radius) {
        this.place(g, c, height, radius, this.offset.pick(g.random));
    }

    abstract void place(Growth g, Growth.Crown c, int height, int radius, int offset);

    /** Whether a place of a layer stays empty. {@code dx} and {@code dz} count from the trunk, whichever side. */
    abstract boolean skips(Rng random, int dx, int y, int dz, int radius, boolean wide);

    /** The same, with the side in their signs. */
    boolean skipsSide(Rng random, int dx, int y, int dz, int radius, boolean wide) {
        int x = wide ? Math.min(Math.abs(dx), Math.abs(dx - 1)) : Math.abs(dx);
        int z = wide ? Math.min(Math.abs(dz), Math.abs(dz - 1)) : Math.abs(dz);
        return this.skips(random, x, y, z, radius, wide);
    }

    final void layer(Growth g, Pos at, int radius, int y, boolean wide) {
        int end = wide ? radius + 1 : radius;
        for (int dx = -radius; dx <= end; dx++) {
            for (int dz = -radius; dz <= end; dz++) {
                if (!this.skipsSide(g.random, dx, y, dz, radius, wide)) {
                    g.leaf(at.add(dx, y, dz));
                }
            }
        }
    }

    static Foliage read(JsonObject o) {
        String type = Features.type(o);
        if (type.equals("blob_foliage_placer") || type.equals("bush_foliage_placer") || type.equals("fancy_foliage_placer")) {
            return blob(type, o);
        }
        if (type.equals("acacia_foliage_placer")) {
            return acacia(o);
        }
        if (type.equals("dark_oak_foliage_placer")) {
            return darkOak(o);
        }
        if (type.equals("spruce_foliage_placer")) {
            return spruce(o);
        }
        if (type.equals("pine_foliage_placer")) {
            return pine(o);
        }
        Foliage out = Foliages.read(type, o);
        if (out == null) {
            throw new IllegalArgumentException("no such foliage placer: " + type);
        }
        return out;
    }

    private static Foliage blob(String type, JsonObject o) {
        final int tall = o.get("height").getAsInt();
        final boolean bush = type.equals("bush_foliage_placer");
        final boolean round = type.equals("fancy_foliage_placer");
        return new Foliage(o) {
            @Override
            int height(Rng random, int treeHeight) {
                return tall;
            }

            @Override
            void place(Growth g, Growth.Crown c, int height, int radius, int offset) {
                for (int y = offset; y >= offset - height; y--) {
                    int n;
                    if (round) {
                        n = radius + (y != offset && y != offset - height ? 1 : 0);
                    } else {
                        n = bush ? radius + c.wider - 1 - y : Math.max(radius + c.wider - 1 - y / 2, 0);
                    }
                    this.layer(g, c.at, n, y, c.wide());
                }
            }

            @Override
            boolean skips(Rng random, int dx, int y, int dz, int radius, boolean wide) {
                if (round) {
                    float x = (float) dx + 0.5F;
                    float z = (float) dz + 0.5F;
                    return x * x + z * z > (float) (radius * radius);
                }
                return dx == radius && dz == radius && (random.nextInt(2) == 0 || !bush && y == 0);
            }
        };
    }

    private static Foliage acacia(JsonObject o) {
        return new Foliage(o) {
            @Override
            int height(Rng random, int treeHeight) {
                return 0;
            }

            @Override
            void place(Growth g, Growth.Crown c, int height, int radius, int offset) {
                Pos at = c.at.up(offset);
                this.layer(g, at, radius + c.wider, -1 - height, c.wide());
                this.layer(g, at, radius - 1, -height, c.wide());
                this.layer(g, at, radius + c.wider - 1, 0, c.wide());
            }

            @Override
            boolean skips(Rng random, int dx, int y, int dz, int radius, boolean wide) {
                return y == 0 ? (dx > 1 || dz > 1) && dx != 0 && dz != 0 : corner(dx, dz, radius);
            }
        };
    }

    private static Foliage darkOak(JsonObject o) {
        return new Foliage(o) {
            @Override
            int height(Rng random, int treeHeight) {
                return 4;
            }

            @Override
            void place(Growth g, Growth.Crown c, int height, int radius, int offset) {
                Pos at = c.at.up(offset);
                this.layer(g, at, radius + 2, -1, c.wide());
                this.layer(g, at, radius + (c.wide() ? 3 : 1), 0, c.wide());
                if (c.wide()) {
                    this.layer(g, at, radius + 2, 1, true);
                    if (g.random.nextBoolean()) {
                        this.layer(g, at, radius, 2, true);
                    }
                }
            }

            @Override
            boolean skipsSide(Rng random, int dx, int y, int dz, int radius, boolean wide) {
                if (wide && y == 0 && (dx == -radius || dx >= radius) && (dz == -radius || dz >= radius)) {
                    return true;
                }
                return super.skipsSide(random, dx, y, dz, radius, wide);
            }

            @Override
            boolean skips(Rng random, int dx, int y, int dz, int radius, boolean wide) {
                if (y == -1 && !wide) {
                    return dx == radius && dz == radius;
                }
                return y == 1 && dx + dz > radius * 2 - 2;
            }
        };
    }

    private static boolean corner(int dx, int dz, int radius) {
        return dx == radius && dz == radius && radius > 0;
    }

    private static Foliage spruce(JsonObject o) {
        final Numbers.Whole bare = Numbers.whole(o.get("trunk_height"));
        return new Foliage(o) {
            @Override
            int height(Rng random, int treeHeight) {
                return Math.max(4, treeHeight - bare.pick(random));
            }

            @Override
            void place(Growth g, Growth.Crown c, int height, int radius, int offset) {
                int n = g.random.nextInt(2);
                int max = 1;
                int min = 0;
                for (int y = offset; y >= -height; y--) {
                    this.layer(g, c.at, n, y, c.wide());
                    if (n >= max) {
                        n = min;
                        min = 1;
                        max = Math.min(max + 1, radius + c.wider);
                    } else {
                        n++;
                    }
                }
            }

            @Override
            boolean skips(Rng random, int dx, int y, int dz, int radius, boolean wide) {
                return corner(dx, dz, radius);
            }
        };
    }

    private static Foliage pine(JsonObject o) {
        final Numbers.Whole heights = Numbers.whole(o.get("height"));
        return new Foliage(o) {
            @Override
            int height(Rng random, int treeHeight) {
                return heights.pick(random);
            }

            @Override
            int radius(Rng random, int trunkHeight) {
                return super.radius(random, trunkHeight) + random.nextInt(Math.max(trunkHeight + 1, 1));
            }

            @Override
            void place(Growth g, Growth.Crown c, int height, int radius, int offset) {
                int n = 0;
                for (int y = offset; y >= offset - height; y--) {
                    this.layer(g, c.at, n, y, c.wide());
                    if (n >= 1 && y == offset - height + 1) {
                        n--;
                    } else if (n < radius + c.wider) {
                        n++;
                    }
                }
            }

            @Override
            boolean skips(Rng random, int dx, int y, int dz, int radius, boolean wide) {
                return corner(dx, dz, radius);
            }
        };
    }
}
