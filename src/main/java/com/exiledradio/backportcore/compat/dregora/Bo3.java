package com.exiledradio.backportcore.compat.dregora;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTException;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * One of RLCraft Dregora's OTG BO3 objects (its trees, plants, city loot and wear, encounters), spawned as OTG's
 * {@code BO3.spawnAsTree} does: rotation, SpawnHeight, BlockCheck / BlockCheckNot / LightCheck, the source-block rule,
 * blocks only inside the area being populated, tile data and entities. No extrusion and no BO3 branches.
 */
final class Bo3 {
    final String path;
    int frequency = 1;
    double rarity = 100;
    boolean rotateRandomly;
    String spawnHeight = "highestBlock";
    int offset;
    int variance;
    int minHeight;
    int maxHeight = 255;
    Matcher sourceBlocks = Matcher.ALL;
    int maxOutside = 100;
    boolean dontPlace;

    final List<int[]> blocks = new ArrayList<>(); // x, y, z, first option
    final List<String> optMat = new ArrayList<>();
    final List<String> optNbt = new ArrayList<>();
    final List<Integer> optChance = new ArrayList<>();
    final List<Check> checks = new ArrayList<>();
    final List<Object[]> entities = new ArrayList<>(); // int[]{x,y,z,count}, name, nbt file

    static final class Check {
        int x;
        int y;
        int z;
        boolean not;
        boolean light;
        int min;
        int max;
        Matcher matcher;
    }

    private Bo3(String path) {
        this.path = path;
    }

    // ---- loading

    private static final Map<String, Bo3> CACHE = Collections.synchronizedMap(new LinkedHashMap<String, Bo3>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Bo3> eldest) {
            return size() > 256;
        }
    });
    private static final Bo3 MISSING = new Bo3("");

    @Nullable
    static Bo3 get(String name) {
        String path = Bo4.bo3s().get(name.toLowerCase(Locale.ROOT));
        if (path == null) {
            return null;
        }
        Bo3 b = CACHE.get(path);
        if (b == null) {
            try {
                b = parse(path);
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.warn("Dregora: could not read {}.", path, e);
                b = MISSING;
            }
            CACHE.put(path, b);
        }
        return b == MISSING ? null : b;
    }

    private static Bo3 parse(String path) throws IOException {
        Bo3 b = new Bo3(path);
        try (InputStream in = Bo4.open(path);
             BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8), 1 << 16)) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.charAt(0) == '#') {
                    continue;
                }
                int paren = line.indexOf('(');
                int colon = line.indexOf(':');
                if (paren > 0 && (colon < 0 || paren < colon || line.endsWith(")"))) {
                    String fn = line.substring(0, paren).toLowerCase(Locale.ROOT);
                    String[] a = args(line);
                    switch (fn) {
                        case "block":
                        case "b":
                            b.block(a, false);
                            break;
                        case "randomblock":
                        case "rb":
                            b.block(a, true);
                            break;
                        case "blockcheck":
                        case "bc":
                            b.check(a, false);
                            break;
                        case "blockchecknot":
                        case "bcn":
                            b.check(a, true);
                            break;
                        case "lightcheck":
                        case "lc":
                            b.light(a);
                            break;
                        case "entity":
                        case "e":
                            b.entity(a);
                            break;
                        default:
                            break;
                    }
                } else if (colon > 0) {
                    b.setting(line.substring(0, colon).trim(), line.substring(colon + 1).trim());
                }
            }
        }
        return b;
    }

    private static String[] args(String line) {
        int open = line.indexOf('(');
        int close = line.lastIndexOf(')');
        String inner = close > open ? line.substring(open + 1, close) : line.substring(open + 1);
        String[] a = inner.split(",");
        for (int i = 0; i < a.length; i++) {
            a[i] = a[i].trim();
        }
        return a;
    }

    private void setting(String key, String value) {
        try {
            switch (key.toLowerCase(Locale.ROOT)) {
                case "frequency":
                    this.frequency = Integer.parseInt(value);
                    break;
                case "rarity":
                    this.rarity = Double.parseDouble(value);
                    break;
                case "rotaterandomly":
                    this.rotateRandomly = Boolean.parseBoolean(value);
                    break;
                case "spawnheight":
                    this.spawnHeight = value;
                    break;
                case "spawnheightoffset":
                    this.offset = Integer.parseInt(value);
                    break;
                case "spawnheightvariance":
                    this.variance = Integer.parseInt(value);
                    break;
                case "minheight":
                    this.minHeight = Integer.parseInt(value);
                    break;
                case "maxheight":
                    this.maxHeight = Integer.parseInt(value);
                    break;
                case "sourceblocks":
                    this.sourceBlocks = Matcher.of(value.split(","), 0);
                    break;
                case "maxpercentageoutsidesourceblock":
                    this.maxOutside = Integer.parseInt(value);
                    break;
                case "outsidesourceblock":
                    this.dontPlace = "dontplace".equalsIgnoreCase(value);
                    break;
                default:
                    break;
            }
        } catch (NumberFormatException ignored) {
            // A malformed setting keeps its default, as OTG's reader does.
        }
    }

    private void block(String[] a, boolean random) {
        if (a.length < 4) {
            return;
        }
        int[] pos;
        try {
            pos = new int[] {Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]), this.optMat.size()};
        } catch (NumberFormatException e) {
            return;
        }
        int i = 3;
        int start = this.optMat.size();
        while (i < a.length) {
            String mat = a[i++];
            String nbt = null;
            if (i < a.length && a[i].toLowerCase(Locale.ROOT).endsWith(".nbt")) {
                nbt = a[i++];
            }
            int chance = 100;
            if (random) {
                if (i >= a.length) {
                    break;
                }
                try {
                    chance = (int) Double.parseDouble(a[i++]);
                } catch (NumberFormatException e) {
                    break;
                }
            }
            this.optMat.add(mat);
            this.optNbt.add(nbt);
            this.optChance.add(chance);
            if (!random) {
                break;
            }
        }
        if (this.optMat.size() > start) {
            this.blocks.add(pos);
        }
    }

    private void check(String[] a, boolean not) {
        if (a.length < 4) {
            return;
        }
        try {
            Check c = new Check();
            c.x = Integer.parseInt(a[0]);
            c.y = Integer.parseInt(a[1]);
            c.z = Integer.parseInt(a[2]);
            c.not = not;
            c.matcher = Matcher.of(a, 3);
            this.checks.add(c);
        } catch (NumberFormatException ignored) {
            // Skipped, as OTG skips a malformed check.
        }
    }

    private void light(String[] a) {
        if (a.length < 5) {
            return;
        }
        try {
            Check c = new Check();
            c.x = Integer.parseInt(a[0]);
            c.y = Integer.parseInt(a[1]);
            c.z = Integer.parseInt(a[2]);
            c.light = true;
            c.min = Integer.parseInt(a[3]);
            c.max = Integer.parseInt(a[4]);
            this.checks.add(c);
        } catch (NumberFormatException ignored) {
            // Skipped.
        }
    }

    private void entity(String[] a) {
        if (a.length < 5) {
            return;
        }
        try {
            int[] p = {Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[4])};
            this.entities.add(new Object[] {p, a[3], a.length > 5 ? a[5] : null});
        } catch (NumberFormatException ignored) {
            // Skipped.
        }
    }

    // ---- spawning

    private static int[] turn(int x, int z, int rot) {
        for (int i = 0; i < rot; i++) {
            int nx = z;
            z = -x;
            x = nx;
        }
        return new int[] {x, z};
    }

    /** OTG's spawnAsTree, for the chunk whose population area starts at block x0, z0 (chunk x * 16 + 8). */
    boolean spawnAsTree(World world, Random random, int x, int z, int x0, int z0) {
        int rot = this.rotateRandomly ? random.nextInt(4) : 0;
        int baseY = 0;
        String h = this.spawnHeight.toLowerCase(Locale.ROOT);
        if ("randomy".equals(h)) {
            baseY = this.minHeight == this.maxHeight ? this.minHeight
                    : this.minHeight + random.nextInt(Math.max(1, this.maxHeight - this.minHeight + 1));
        } else if ("highestsolidblock".equals(h)) {
            baseY = DregoraDecor.aboveSolid(world, x, z);
        } else {
            baseY = DregoraDecor.aboveAny(world, x, z);
        }
        int y = baseY + this.offset + (this.variance == 0 ? 0 : random.nextInt(Math.abs(this.variance) + 1) * Integer.signum(this.variance));
        if (y < this.minHeight || y > this.maxHeight || y < 0 || y >= 256) {
            return false;
        }
        if (!checksPass(world, x, baseY, z, rot, x0, z0)) {
            return false;
        }
        int n = this.blocks.size();
        int maxOut = (int) Math.ceil(n * (this.maxOutside / 100.0D));
        int out = 0;
        boolean[] skip = new boolean[n];
        for (int i = 0; i < n; i++) {
            int[] b = this.blocks.get(i);
            int[] t = turn(b[0], b[2], rot);
            int bx = x + t[0];
            int by = y + b[1];
            int bz = z + t[1];
            if (by < 0 || by >= 256 || !inArea(bx, bz, x0, z0)) {
                return false;
            }
            if ((this.maxOutside < 100 && out <= maxOut || this.dontPlace)
                    && !this.sourceBlocks.matches(world.getBlockState(new BlockPos(bx, by, bz)))) {
                if (++out > maxOut) {
                    return false;
                }
                skip[i] = this.dontPlace;
            }
        }
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int i = 0; i < n; i++) {
            if (skip[i]) {
                continue;
            }
            int[] b = this.blocks.get(i);
            int first = b[3];
            int last = i + 1 < n ? this.blocks.get(i + 1)[3] : this.optMat.size();
            int opt = -1;
            for (int o = first; o < last; o++) {
                int ch = this.optChance.get(o);
                if (ch >= 100 || random.nextInt(100) < ch) {
                    opt = o;
                    break;
                }
            }
            if (opt < 0) {
                continue;
            }
            IBlockState state = DregoraSites.state(this.optMat.get(opt));
            if (state == null) {
                continue;
            }
            for (int r = 0; r < rot; r++) {
                state = state.withRotation(Rotation.COUNTERCLOCKWISE_90);
            }
            int[] t = turn(b[0], b[2], rot);
            m.setPos(x + t[0], y + b[1], z + t[1]);
            world.setBlockState(m, state, 2 | 16);
            fillTile(world, m, state, this.optNbt.get(opt));
        }
        for (Object[] e : this.entities) {
            int[] p = (int[]) e[0];
            int[] t = turn(p[0], p[2], rot);
            spawnEntity(world, (String) e[1], (String) e[2], x + t[0] + 0.5D, y + p[1], z + t[1] + 0.5D, Math.max(1, p[3]));
        }
        return true;
    }

    /** Whether every block and light check holds where it would stand. */
    private boolean checksPass(World world, int x, int baseY, int z, int rot, int x0, int z0) {
        for (Check c : this.checks) {
            int[] t = turn(c.x, c.z, rot);
            BlockPos p = new BlockPos(x + t[0], baseY + c.y, z + t[1]);
            if (!inArea(p.getX(), p.getZ(), x0, z0)) {
                return false;
            }
            if (c.light) {
                int l = world.getLight(p);
                if (l < c.min || l > c.max) {
                    return false;
                }
            } else if (c.matcher.matches(world.getBlockState(p)) == c.not) {
                return false;
            }
        }
        return true;
    }

    /** Puts the data the file gives a block into its tile entity. */
    private void fillTile(World world, BlockPos m, IBlockState state, @Nullable String nbt) {
        if (nbt != null && state.getBlock().hasTileEntity(state)) {
            NBTTagCompound tag = Bo4.nbt(this.path, nbt);
            TileEntity te = world.getTileEntity(m);
            if (tag != null && te != null) {
                tag.setInteger("x", m.getX());
                tag.setInteger("y", m.getY());
                tag.setInteger("z", m.getZ());
                try {
                    te.readFromNBT(tag);
                    te.markDirty();
                } catch (RuntimeException e) {
                    BackportCore.LOGGER.debug("Dregora: tile data at {} did not load.", m, e);
                }
            }
        }
    }

    /** OTG's CustomObject resource: Frequency tries at Rarity, each as a tree in the chunk. */
    void process(World world, Random random, int x0, int z0) {
        for (int i = 0; i < this.frequency; i++) {
            if (this.rarity > random.nextDouble() * 100.0D) {
                spawnAsTree(world, random, x0 + random.nextInt(16), z0 + random.nextInt(16), x0, z0);
            }
        }
    }

    private static boolean inArea(int x, int z, int x0, int z0) {
        return x >= x0 && x < x0 + 32 && z >= z0 && z < z0 + 32;
    }

    private void spawnEntity(World world, String name, @Nullable String nbtFile, double x, double y, double z, int count) {
        NBTTagCompound tag = null;
        if (nbtFile != null) {
            String text = DregoraDecor.text(this.path, nbtFile);
            if (text != null) {
                try {
                    tag = JsonToNBT.getTagFromJson(text.trim());
                } catch (NBTException e) {
                    BackportCore.LOGGER.debug("Dregora: entity data {} did not parse.", nbtFile);
                }
            }
        }
        ResourceLocation id = name.indexOf(':') < 0 ? new ResourceLocation("minecraft", name.toLowerCase(Locale.ROOT))
                : new ResourceLocation(name.toLowerCase(Locale.ROOT));
        for (int i = 0; i < count; i++) {
            Entity entity;
            if (tag != null) {
                NBTTagCompound t = tag.copy();
                if (!t.hasKey("id")) {
                    t.setString("id", id.toString());
                }
                entity = EntityList.createEntityFromNBT(t, world);
            } else {
                entity = EntityList.createEntityByIDFromName(id, world);
            }
            if (entity == null) {
                return;
            }
            entity.setLocationAndAngles(x, y, z, world.rand.nextFloat() * 360.0F, 0.0F);
            if (entity instanceof EntityLiving) {
                ((EntityLiving) entity).enablePersistence();
            }
            world.spawnEntity(entity);
        }
    }

    // ---- block lists as OTG reads them

    /** A set of materials: names with or without metadata, and OTG's Solid / NonSolid / All. */
    static final class Matcher {
        static final Matcher ALL = new Matcher();
        boolean all;
        boolean solid;
        boolean nonSolid;
        final Map<Block, List<Integer>> blocks = new HashMap<>();

        static Matcher of(String[] names, int from) {
            Matcher m = new Matcher();
            for (int i = from; i < names.length; i++) {
                String n = names[i].trim();
                if (n.isEmpty()) {
                    continue;
                }
                String lower = n.toLowerCase(Locale.ROOT);
                if ("all".equals(lower)) {
                    m.all = true;
                    continue;
                }
                if ("solid".equals(lower)) {
                    m.solid = true;
                    continue;
                }
                if ("nonsolid".equals(lower)) {
                    m.nonSolid = true;
                    continue;
                }
                IBlockState s = DregoraSites.state(n);
                if (s == null) {
                    continue;
                }
                boolean meta = hasMeta(n);
                List<Integer> metas = m.blocks.computeIfAbsent(s.getBlock(), k -> new ArrayList<>());
                // -1: any metadata.
                metas.add(meta ? s.getBlock().getMetaFromState(s) : -1);
            }
            return m;
        }

        private static boolean hasMeta(String n) {
            int c = n.lastIndexOf(':');
            if (c < 0) {
                return false;
            }
            String tail = n.substring(c + 1);
            if (tail.isEmpty()) {
                return false;
            }
            for (int i = 0; i < tail.length(); i++) {
                if (!Character.isDigit(tail.charAt(i))) {
                    return false;
                }
            }
            // "81" alone is an id, "STEP:8" and "mod:block:3" have metadata.
            return true;
        }

        boolean matches(IBlockState state) {
            if (this.all) {
                return true;
            }
            if (this.solid && state.getMaterial().isSolid() || this.nonSolid && !state.getMaterial().isSolid()) {
                return true;
            }
            List<Integer> metas = this.blocks.get(state.getBlock());
            if (metas == null) {
                return state.getBlock() == Blocks.AIR && this.blocks.containsKey(Blocks.AIR);
            }
            int meta = -2;
            for (int v : metas) {
                if (v == -1) {
                    return true;
                }
                if (meta == -2) {
                    meta = state.getBlock().getMetaFromState(state);
                }
                if (v == meta) {
                    return true;
                }
            }
            return false;
        }
    }
}
