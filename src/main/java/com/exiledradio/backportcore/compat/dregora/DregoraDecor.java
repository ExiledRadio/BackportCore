package com.exiledradio.backportcore.compat.dregora;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.NoiseGeneratorPerlin;
import net.minecraft.world.gen.feature.WorldGenLakes;

/**
 * A blight biome's look from its OTG biome config (the preset's .bc file): its surface (SurfaceAndGroundControl,
 * ReplacedBlocks, StoneBlock) on a freshly generated chunk, and its resources as decoration (Tree, CustomObject,
 * Plant, Grass, Cactus, Reed, SmallLake, AboveWaterRes) run the way OTG runs them.
 */
final class DregoraDecor {
    /** A config read from the preset. */
    static final class Config {
        final List<String[]> resources = new ArrayList<>();
        @Nullable
        IBlockState stone;
        final List<Object[]> surfaces = new ArrayList<>(); // surface, ground, Double threshold
        final List<Object[]> replaced = new ArrayList<>(); // Bo3.Matcher from, IBlockState to, int min, int max
    }

    private DregoraDecor() {
    }

    // ---- reading a .bc

    @Nullable
    static Config read(String fileName) {
        String path = Bo4.config(fileName);
        if (path == null) {
            BackportCore.LOGGER.warn("Dregora: no biome config {} in the preset.", fileName);
            return null;
        }
        Config c = new Config();
        try (InputStream in = Bo4.open(path);
             BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.charAt(0) == '#') {
                    continue;
                }
                int paren = line.indexOf('(');
                int colon = line.indexOf(':');
                if (colon > 0 && (paren < 0 || colon < paren)) {
                    setting(c, line.substring(0, colon).trim(), line.substring(colon + 1).trim());
                } else if (paren > 0 && line.endsWith(")")) {
                    String name = line.substring(0, paren);
                    String[] a = line.substring(paren + 1, line.length() - 1).split(",");
                    String[] all = new String[a.length + 1];
                    all[0] = name;
                    for (int i = 0; i < a.length; i++) {
                        all[i + 1] = a[i].trim();
                    }
                    c.resources.add(all);
                }
            }
        } catch (IOException e) {
            BackportCore.LOGGER.warn("Dregora: could not read {}.", path, e);
            return null;
        }
        return c;
    }

    private static void setting(Config c, String key, String value) {
        if ("StoneBlock".equals(key)) {
            IBlockState s = DregoraSites.state(value);
            c.stone = s != null && s.getBlock() != Blocks.STONE ? s : null;
        } else if ("SurfaceAndGroundControl".equals(key) && !value.isEmpty()) {
            String[] a = value.split(",");
            for (int i = 0; i + 2 < a.length; i += 3) {
                IBlockState top = DregoraSites.state(a[i].trim());
                IBlockState ground = DregoraSites.state(a[i + 1].trim());
                try {
                    c.surfaces.add(new Object[] {top, ground, Double.parseDouble(a[i + 2].trim())});
                } catch (NumberFormatException ignored) {
                    // Skipped.
                }
            }
        } else if ("ReplacedBlocks".equals(key) && value.startsWith("(")) {
            for (String part : value.split("\\)\\s*,\\s*\\(")) {
                String[] a = part.replace("(", "").replace(")", "").split(",");
                if (a.length < 2) {
                    continue;
                }
                IBlockState to = DregoraSites.state(a[1].trim());
                if (to == null) {
                    continue;
                }
                int min = 0;
                int max = 255;
                try {
                    if (a.length >= 4) {
                        min = Integer.parseInt(a[2].trim());
                        max = Integer.parseInt(a[3].trim());
                    }
                } catch (NumberFormatException ignored) {
                    // Whole height.
                }
                c.replaced.add(new Object[] {Bo3.Matcher.of(new String[] {a[0].trim()}, 0), to, min, max});
            }
        }
    }

    /** A text file (entity data) next to an object. */
    @Nullable
    static String text(String objectPath, String relative) {
        String dir = objectPath.substring(0, objectPath.lastIndexOf('/') + 1);
        String path = normalize(dir + relative.replace('\\', '/'));
        try (InputStream in = Bo4.open(path)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    private static String normalize(String path) {
        List<String> parts = new ArrayList<>();
        for (String p : path.split("/")) {
            if (p.isEmpty() || ".".equals(p)) {
                continue;
            }
            if ("..".equals(p)) {
                if (!parts.isEmpty()) {
                    parts.remove(parts.size() - 1);
                }
            } else {
                parts.add(p);
            }
        }
        return String.join("/", parts);
    }

    // ---- heights as OTG reads them

    /** One above the highest block that isn't air (OTG's getHighestBlockAboveYAt). */
    static int aboveAny(World world, int x, int z) {
        return world.getHeight(x, z);
    }

    /** One above the highest solid block, leaves not counted (OTG's getBlockAboveSolidHeight). */
    static int aboveSolid(World world, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, world.getHeight(x, z), z);
        while (p.getY() > 0) {
            p.setY(p.getY() - 1);
            IBlockState s = world.getBlockState(p);
            Material m = s.getMaterial();
            if (m.isSolid() && m != Material.LEAVES && m != Material.PLANTS && m != Material.VINE) {
                return p.getY() + 1;
            }
        }
        return -1;
    }

    // ---- the surface of a fresh chunk

    private static NoiseGeneratorPerlin noise;
    private static long noiseSeed;

    private static synchronized double noise(long seed, int x, int z) {
        if (noise == null || noiseSeed != seed) {
            noise = new NoiseGeneratorPerlin(new Random(seed ^ 0x6A09E667F3BCC909L), 4);
            noiseSeed = seed;
        }
        return noise.getValue(x * 0.0625D, z * 0.0625D);
    }

    /** The column's surface variants, stone and replaced blocks, written straight into a fresh chunk. */
    static void surface(World world, Chunk chunk) {
        long seed = world.getSeed();
        int x0 = chunk.x << 4;
        int z0 = chunk.z << 4;
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                DregoraBiomes.Blight b = DregoraOverlay.blight(seed, x0 + dx, z0 + dz);
                if (b == null || b.config == null) {
                    continue;
                }
                column(world, chunk, b, dx, dz, noise(seed, x0 + dx, z0 + dz));
            }
        }
    }

    private static void column(World world, Chunk chunk, DregoraBiomes.Blight b, int dx, int dz, double n) {
        Config c = b.config;
        int top = Math.min(chunk.getHeightValue(dx, dz) + 1, 255);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int x = (chunk.x << 4) + dx;
        int z = (chunk.z << 4) + dz;
        // The surface: the first solid ground block from the top, if it is the biome's top or ground.
        if (!c.surfaces.isEmpty()) {
            int y = top;
            for (; y > 0; y--) {
                IBlockState s = chunk.getBlockState(dx, y, dz);
                Material m = s.getMaterial();
                if (m.isSolid() && m != Material.LEAVES && m != Material.WOOD) {
                    break;
                }
            }
            IBlockState s = chunk.getBlockState(dx, y, dz);
            if (y > 0 && (s == b.topBlock || s == b.fillerBlock || s.getBlock() == Blocks.GRASS || s.getBlock() == Blocks.DIRT
                    || s.getBlock() == Blocks.SAND || s.getBlock() == Blocks.GRAVEL || s.getBlock() == Blocks.SNOW)) {
                for (Object[] v : c.surfaces) {
                    if (n < (Double) v[2]) {
                        IBlockState surf = (IBlockState) v[0];
                        IBlockState ground = (IBlockState) v[1];
                        if (surf != null) {
                            chunk.setBlockState(p.setPos(x, y, z), surf);
                        }
                        for (int k = 1; k <= 3 && ground != null; k++) {
                            IBlockState below = chunk.getBlockState(dx, y - k, dz);
                            if (below == b.fillerBlock || below.getBlock() == Blocks.DIRT || below.getBlock() == Blocks.SAND
                                    || below.getBlock() == Blocks.GRAVEL || below.getBlock() == Blocks.SANDSTONE) {
                                chunk.setBlockState(p.setPos(x, y - k, z), ground);
                            }
                        }
                        break;
                    }
                }
            }
        }
        if (c.stone == null && c.replaced.isEmpty()) {
            return;
        }
        for (int y = 0; y <= top; y++) {
            IBlockState s = chunk.getBlockState(dx, y, dz);
            if (s.getBlock() == Blocks.AIR) {
                continue;
            }
            IBlockState to = null;
            if (c.stone != null && s.getBlock() == Blocks.STONE && s.getBlock().getMetaFromState(s) == 0) {
                to = c.stone;
            }
            for (Object[] r : c.replaced) {
                if (y >= (Integer) r[2] && y <= (Integer) r[3] && ((Bo3.Matcher) r[0]).matches(to != null ? to : s)) {
                    to = (IBlockState) r[1];
                }
            }
            if (to != null && to != s) {
                chunk.setBlockState(p.setPos(x, y, z), to);
            }
        }
    }

    // ---- decoration

    /** The biome's resources for the chunk at {@code pos} (its corner), as OTG runs them. */
    static void decorate(World world, Random rand, BlockPos pos, Config c) {
        int x0 = pos.getX() + 8;
        int z0 = pos.getZ() + 8;
        for (String[] r : c.resources) {
            try {
                resource(world, rand, x0, z0, r);
            } catch (RuntimeException e) {
                BackportCore.LOGGER.debug("Dregora: resource {} failed.", r[0], e);
            }
        }
    }

    private static int i(String s, int fallback) {
        try {
            return (int) Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static double d(String s, double fallback) {
        try {
            return Double.parseDouble(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static void resource(World world, Random rand, int x0, int z0, String[] r) {
        String kind = r[0];
        switch (kind) {
            case "Tree": {
                int freq = Math.max(1, Math.min(100, i(r[1], 1)));
                for (int n = 0; n < freq; n++) {
                    for (int t = 2; t + 1 < r.length; t += 2) {
                        if (rand.nextInt(100) < Math.max(1, Math.min(100, i(r[t + 1], 100)))) {
                            int x = x0 + rand.nextInt(16);
                            int z = z0 + rand.nextInt(16);
                            Bo3 o = Bo3.get(r[t]);
                            if (o != null && o.spawnAsTree(world, rand, x, z, x0, z0)) {
                                break;
                            }
                        }
                    }
                }
                return;
            }
            case "CustomObject":
                for (int t = 1; t < r.length; t++) {
                    Bo3 o = Bo3.get(r[t]);
                    if (o != null) {
                        o.process(world, rand, x0, z0);
                    }
                }
                return;
            case "Plant":
                if (r.length >= 6) {
                    Plant plant = Plant.of(r[1]);
                    Bo3.Matcher src = sources(r, 6);
                    int freq = i(r[2], 1);
                    double rarity = d(r[3], 100);
                    int min = i(r[4], 0);
                    int max = i(r[5], 255);
                    for (int n = 0; n < freq; n++) {
                        if (rand.nextDouble() * 100.0D <= rarity && plant != null) {
                            int x = x0 + rand.nextInt(16);
                            int z = z0 + rand.nextInt(16);
                            int y = min + rand.nextInt(Math.max(1, max - min + 1));
                            for (int k = 0; k < 64; k++) {
                                BlockPos p = new BlockPos(x + rand.nextInt(8) - rand.nextInt(8), y + rand.nextInt(4) - rand.nextInt(4),
                                        z + rand.nextInt(8) - rand.nextInt(8));
                                if (inArea(p, x0, z0) && world.isAirBlock(p) && src.matches(world.getBlockState(p.down()))) {
                                    plant.place(world, p);
                                }
                            }
                        }
                    }
                }
                return;
            case "Grass":
                if (r.length >= 5) {
                    Plant plant = Plant.of(r[1]);
                    boolean grouped = "Grouped".equalsIgnoreCase(r[2]);
                    int freq = i(r[3], 1);
                    double rarity = d(r[4], 100);
                    Bo3.Matcher src = sources(r, 5);
                    if (plant == null) {
                        return;
                    }
                    if (grouped) {
                        if (rand.nextDouble() * 100.0D <= rarity) {
                            int cx = x0 + rand.nextInt(16);
                            int cz = z0 + rand.nextInt(16);
                            int cy = ground(world, cx, cz);
                            for (int n = 0; n < freq * 4; n++) {
                                BlockPos p = new BlockPos(cx + rand.nextInt(8) - rand.nextInt(8), cy + rand.nextInt(4) - rand.nextInt(4),
                                        cz + rand.nextInt(8) - rand.nextInt(8));
                                if (inArea(p, x0, z0) && world.isAirBlock(p) && src.matches(world.getBlockState(p.down()))) {
                                    plant.place(world, p);
                                }
                            }
                        }
                    } else {
                        for (int n = 0; n < freq; n++) {
                            if (rand.nextInt(100) < rarity) {
                                int x = x0 + rand.nextInt(16);
                                int z = z0 + rand.nextInt(16);
                                BlockPos p = new BlockPos(x, ground(world, x, z), z);
                                if (world.isAirBlock(p) && src.matches(world.getBlockState(p.down()))) {
                                    plant.place(world, p);
                                }
                            }
                        }
                    }
                }
                return;
            case "Cactus":
                if (r.length >= 6) {
                    IBlockState cactus = DregoraSites.state(r[1]);
                    Bo3.Matcher src = sources(r, 6);
                    int freq = i(r[2], 1);
                    double rarity = d(r[3], 100);
                    int min = i(r[4], 0);
                    int max = i(r[5], 255);
                    for (int n = 0; n < freq && cactus != null; n++) {
                        if (rand.nextDouble() * 100.0D <= rarity) {
                            int x = x0 + rand.nextInt(16);
                            int z = z0 + rand.nextInt(16);
                            int y = min + rand.nextInt(Math.max(1, max - min + 1));
                            for (int k = 0; k < 10; k++) {
                                BlockPos p = new BlockPos(x + rand.nextInt(8) - rand.nextInt(8), y + rand.nextInt(4) - rand.nextInt(4),
                                        z + rand.nextInt(8) - rand.nextInt(8));
                                if (inArea(p, x0, z0) && world.isAirBlock(p) && src.matches(world.getBlockState(p.down()))) {
                                    int h = 1 + rand.nextInt(rand.nextInt(3) + 1);
                                    for (int j = 0; j < h && world.isAirBlock(p.up(j)); j++) {
                                        world.setBlockState(p.up(j), cactus, 2);
                                    }
                                }
                            }
                        }
                    }
                }
                return;
            case "Reed":
                if (r.length >= 6) {
                    IBlockState reed = DregoraSites.state(r[1]);
                    Bo3.Matcher src = sources(r, 6);
                    int freq = i(r[2], 1);
                    double rarity = d(r[3], 100);
                    int min = i(r[4], 0);
                    int max = i(r[5], 255);
                    for (int n = 0; n < freq && reed != null; n++) {
                        if (rand.nextDouble() * 100.0D <= rarity) {
                            int x = x0 + rand.nextInt(16);
                            int z = z0 + rand.nextInt(16);
                            BlockPos p = new BlockPos(x, aboveAny(world, x, z), z);
                            if (p.getY() < min || p.getY() > max || !world.isAirBlock(p) || !src.matches(world.getBlockState(p.down()))) {
                                continue;
                            }
                            BlockPos d = p.down();
                            if (world.getBlockState(d.west()).getMaterial() != Material.WATER
                                    && world.getBlockState(d.east()).getMaterial() != Material.WATER
                                    && world.getBlockState(d.north()).getMaterial() != Material.WATER
                                    && world.getBlockState(d.south()).getMaterial() != Material.WATER) {
                                continue;
                            }
                            int h = 1 + rand.nextInt(rand.nextInt(3) + 1);
                            for (int j = 0; j < h && world.isAirBlock(p.up(j)); j++) {
                                world.setBlockState(p.up(j), reed, 2);
                            }
                        }
                    }
                }
                return;
            case "SmallLake":
                if (r.length >= 6) {
                    IBlockState liquid = DregoraSites.state(r[1]);
                    int freq = i(r[2], 1);
                    double rarity = d(r[3], 100);
                    int min = i(r[4], 0);
                    int max = i(r[5], 255);
                    for (int n = 0; n < freq && liquid != null; n++) {
                        if (rand.nextDouble() * 100.0D <= rarity) {
                            int x = x0 + rand.nextInt(16);
                            int z = z0 + rand.nextInt(16);
                            int y = min + rand.nextInt(Math.max(1, max - min + 1));
                            new WorldGenLakes(liquid.getBlock()).generate(world, rand, new BlockPos(x, y, z));
                        }
                    }
                }
                return;
            case "AboveWaterRes":
                if (r.length >= 4) {
                    Plant plant = Plant.of(r[1]);
                    int freq = i(r[2], 1);
                    double rarity = d(r[3], 100);
                    for (int n = 0; n < freq && plant != null; n++) {
                        if (rand.nextDouble() * 100.0D <= rarity) {
                            int x = x0 + rand.nextInt(16);
                            int z = z0 + rand.nextInt(16);
                            BlockPos p = new BlockPos(x, aboveAny(world, x, z), z);
                            if (world.isAirBlock(p) && world.getBlockState(p.down()).getMaterial() == Material.WATER) {
                                plant.place(world, p);
                            }
                        }
                    }
                }
                return;
            default:
                return;
        }
    }

    /** OTG's grass height: down through air and leaves from the top, then one up. */
    private static int ground(World world, int x, int z) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, aboveAny(world, x, z), z);
        while (p.getY() > 0) {
            IBlockState s = world.getBlockState(p);
            if (s.getMaterial() != Material.AIR && s.getMaterial() != Material.LEAVES) {
                break;
            }
            p.setY(p.getY() - 1);
        }
        return p.getY() + 1;
    }

    private static boolean inArea(BlockPos p, int x0, int z0) {
        return p.getX() >= x0 && p.getX() < x0 + 32 && p.getZ() >= z0 && p.getZ() < z0 + 32 && p.getY() > 0 && p.getY() < 255;
    }

    private static Bo3.Matcher sources(String[] r, int from) {
        return from < r.length ? Bo3.Matcher.of(r, from) : Bo3.Matcher.ALL;
    }

    /** A plant as OTG names it: its own names (Tallgrass, DoubleTallgrass, ...) or a block. */
    static final class Plant {
        final IBlockState lower;
        @Nullable
        final IBlockState upper;

        private Plant(IBlockState lower, @Nullable IBlockState upper) {
            this.lower = lower;
            this.upper = upper;
        }

        @Nullable
        @SuppressWarnings("deprecation")
        static Plant of(String name) {
            switch (name.toLowerCase(Locale.ROOT)) {
                case "tallgrass":
                    return new Plant(Blocks.TALLGRASS.getStateFromMeta(1), null);
                case "fern":
                    return new Plant(Blocks.TALLGRASS.getStateFromMeta(2), null);
                case "deadbush":
                    return new Plant(Blocks.DEADBUSH.getDefaultState(), null);
                case "dandelion":
                    return new Plant(Blocks.YELLOW_FLOWER.getDefaultState(), null);
                case "poppy":
                case "rose":
                    return new Plant(Blocks.RED_FLOWER.getDefaultState(), null);
                case "redmushroom":
                    return new Plant(Blocks.RED_MUSHROOM.getDefaultState(), null);
                case "brownmushroom":
                    return new Plant(Blocks.BROWN_MUSHROOM.getDefaultState(), null);
                case "sunflower":
                    return twoTall(0);
                case "lilac":
                    return twoTall(1);
                case "doubletallgrass":
                    return twoTall(2);
                case "largefern":
                    return twoTall(3);
                case "rosebush":
                    return twoTall(4);
                case "peony":
                    return twoTall(5);
                default:
                    break;
            }
            IBlockState s = DregoraSites.state(name);
            if (s == null || s.getBlock() == Blocks.AIR) {
                return null;
            }
            return new Plant(s, null);
        }

        @SuppressWarnings("deprecation")
        private static Plant twoTall(int meta) {
            Block b = Blocks.DOUBLE_PLANT;
            return new Plant(b.getStateFromMeta(meta), b.getStateFromMeta(8));
        }

        void place(World world, BlockPos p) {
            if (this.upper != null) {
                if (!world.isAirBlock(p.up())) {
                    return;
                }
                world.setBlockState(p, this.lower, 2);
                world.setBlockState(p.up(), this.upper, 2);
            } else {
                world.setBlockState(p, this.lower, 2);
            }
        }
    }
}
