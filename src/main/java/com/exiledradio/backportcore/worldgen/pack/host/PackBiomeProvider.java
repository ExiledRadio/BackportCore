package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.locate.BiomeLocate;
import com.exiledradio.backportcore.worldgen.pack.biome.PackBiome;
import com.exiledradio.backportcore.worldgen.pack.world.Level;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeProvider;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** A pack dimension's biomes for who asks before a chunk is there: those at the height its surface is likely at. */
final class PackBiomeProvider extends BiomeProvider {
    private final Level level;
    private final Biome[] known;
    private int changes = PackBiomes.changes;
    private Set<String> ids;
    /** The last answers: other mods ask about the same places again and again. Safe without a lock. */
    private final Spot[] spots = new Spot[1 << 14];

    private static final class Spot {
        final int x;
        final int z;
        final Biome biome;

        Spot(int x, int z, Biome biome) {
            this.x = x;
            this.z = z;
            this.biome = biome;
        }
    }

    PackBiomeProvider(Level level) {
        this.level = level;
        this.known = new Biome[level.biomes.all().size()];
    }

    Biome of(PackBiome b) {
        if (this.changes != PackBiomes.changes) {
            this.changes = PackBiomes.changes;
            Arrays.fill(this.known, null);
            Arrays.fill(this.spots, null);
        }
        if (b.index >= this.known.length) {
            return PackBiomes.biome(b.id);
        }
        Biome out = this.known[b.index];
        if (out == null) {
            out = PackBiomes.biome(b.id);
            this.known[b.index] = out;
        }
        return out;
    }

    /** The biome of the step of four blocks that holds a column's surface. */
    private Biome surface(int x, int z) {
        int qx = x >> 2;
        int qz = z >> 2;
        int slot = (qx * 31 + qz) * -1640531527 >>> 18;
        Spot s = this.spots[slot];
        if (s == null || s.x != qx || s.z != qz) {
            s = new Spot(qx, qz, this.of(this.level.coarse(qx, this.level.surface(qx << 2, qz << 2) >> 2, qz)));
            this.spots[slot] = s;
        }
        return s.biome;
    }

    @Override
    public Biome getBiome(BlockPos pos, Biome other) {
        return this.surface(pos.getX(), pos.getZ());
    }

    @Override
    public float getTemperatureAtHeight(float temperature, int height) {
        return temperature;
    }

    @Override
    public Biome[] getBiomesForGeneration(@Nullable Biome[] out, int x, int z, int width, int depth) {
        out = out == null || out.length < width * depth ? new Biome[width * depth] : out;
        for (int i = 0; i < width * depth; i++) {
            out[i] = this.surface(x + i % width << 2, z + i / width << 2);
        }
        return out;
    }

    @Override
    public Biome[] getBiomes(@Nullable Biome[] out, int x, int z, int width, int depth) {
        return this.getBiomes(out, x, z, width, depth, true);
    }

    @Override
    public Biome[] getBiomes(@Nullable Biome[] out, int x, int z, int width, int depth, boolean cached) {
        out = out == null || out.length < width * depth ? new Biome[width * depth] : out;
        for (int i = 0; i < width * depth; i++) {
            out[i] = this.surface(x + i % width, z + i / width);
        }
        return out;
    }

    @Override
    public boolean areBiomesViable(int x, int z, int radius, List<Biome> allowed) {
        for (int qx = x - radius >> 2; qx <= x + radius >> 2; qx++) {
            for (int qz = z - radius >> 2; qz <= z + radius >> 2; qz++) {
                if (!allowed.contains(this.surface(qx << 2, qz << 2))) {
                    return false;
                }
            }
        }
        return true;
    }

    @Nullable
    @Override
    public BlockPos findBiomePosition(int x, int z, int range, List<Biome> wanted, Random random) {
        BlockPos found = null;
        int count = 0;
        for (int qz = z - range >> 2; qz <= z + range >> 2; qz++) {
            for (int qx = x - range >> 2; qx <= x + range >> 2; qx++) {
                if (wanted.contains(this.surface(qx << 2, qz << 2)) && (found == null || random.nextInt(count + 1) == 0)) {
                    found = new BlockPos(qx << 2, 0, qz << 2);
                    count++;
                }
            }
        }
        return found;
    }

    @Override
    public void cleanupCache() {
    }

    @Override
    public boolean isFixedBiome() {
        return this.level.possible().size() == 1;
    }

    @Override
    public Biome getFixedBiome() {
        return this.isFixedBiome() ? this.of(this.level.possible().iterator().next()) : null;
    }

    // ---- /locate biome

    private synchronized Set<String> ids() {
        if (this.ids == null) {
            this.ids = new HashSet<String>();
            for (PackBiome b : this.level.possible()) {
                this.ids.add(b.id);
            }
        }
        return this.ids;
    }

    static void locate() {
        BiomeLocate.source(new BiomeLocate.SamplerFactory() {
            @Override
            public BiomeLocate.Sampler forWorld(WorldServer world) {
                if (!(world.getBiomeProvider() instanceof PackBiomeProvider)) {
                    return null;
                }
                final PackBiomeProvider p = (PackBiomeProvider) world.getBiomeProvider();
                return new BiomeLocate.Sampler() {
                    @Override
                    public String biome(int x, int y, int z) {
                        return p.level.coarse(x >> 2, y >> 2, z >> 2).id;
                    }

                    @Override
                    public Set<String> possible() {
                        return p.ids();
                    }
                };
            }
        });
    }
}
