package com.exiledradio.backportcore.spacing;

import com.exiledradio.backportcore.structure.ScatteredPlacement;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.fml.common.IWorldGenerator;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

/**
 * One managed structure set: another mod's structure placed on today's {@code random_spread} grid. The same shape as
 * a structure set file: the grid, {@code frequency}, biomes, dimensions, an {@code exclusion_zone}, and what builds it.
 *
 * <p>A chunk is the set's <em>start</em> when it is the grid's candidate, passes the frequency roll, is in one of the
 * set's dimensions and biomes, and no other set's start wins it within the exclusion zone
 * ({@link StructureSpacing#isStart}).
 *
 * @since 1.8.0
 */
public final class SpacedSet {

    /** Builds the structure in a start chunk, in place of the mod's own generator call. */
    @FunctionalInterface
    public interface Builder {
        /**
         * @param generator the mod's own generator (null for a set with no generator source)
         */
        void build(@Nullable IWorldGenerator generator, Random random, int chunkX, int chunkZ, World world,
                   IChunkGenerator chunkGenerator, IChunkProvider chunkProvider);
    }

    /** Runs the mod's own generator unchanged: the plain gate. */
    public static final Builder RUN = (generator, random, x, z, world, cg, cp) -> {
        if (generator != null) {
            generator.generate(random, x, z, world, cg, cp);
        }
    };

    /** The "other set" that means every managed set, and the family's and vanilla's grid-placed structures. */
    public static final String ALL = "#structurespacing:all";

    final String id;
    final ScatteredPlacement grid;
    final float frequency;
    /** Today's biome ids; empty for any biome. */
    final Set<String> biomes;
    final Set<String> biomesExcluded;
    final Set<Integer> dimensions;
    /** A set's id, {@link #ALL}, or null for no zone. */
    @Nullable
    final String exclusionSet;
    final int exclusionChunks;
    /** The generator class the set takes over, or null for a set built only from code. */
    @Nullable
    final String generatorClass;
    final Builder builder;
    /** Added to the start chunk's corner for {@code /locate} (today's {@code locate_offset}). */
    final int offsetX, offsetY, offsetZ;
    /** Where it came from, for the log and {@code why}. */
    final String origin;
    /** Whether {@link #ALL} names this set: false for a set that should neither keep others away nor be kept away. */
    boolean inAll = true;
    /**
     * The builder runs in every chunk of a managed dimension, not only in starts: for structures built across many
     * chunks, whose builder asks {@link StructureSpacing#startsNear} which starts reach the chunk.
     */
    boolean everyChunk;
    /** A biome check beside the ids (a mod's own biome rules), or null. */
    @Nullable
    Predicate<Biome> biomeTest;
    /** {@code WorldGenerator} classes gated by {@link FeatureGates}: each runs only in this set's starts. */
    List<String> features = Collections.emptyList();

    SpacedSet(String id, ScatteredPlacement grid, float frequency, Set<String> biomes, Set<String> biomesExcluded,
              Set<Integer> dimensions, @Nullable String exclusionSet, int exclusionChunks, @Nullable String generatorClass,
              Builder builder, int offsetX, int offsetY, int offsetZ, String origin) {
        this.id = id;
        this.grid = grid;
        this.frequency = frequency;
        this.biomes = Collections.unmodifiableSet(biomes);
        this.biomesExcluded = Collections.unmodifiableSet(biomesExcluded);
        this.dimensions = Collections.unmodifiableSet(dimensions);
        this.exclusionSet = exclusionSet;
        this.exclusionChunks = exclusionChunks;
        this.generatorClass = generatorClass;
        this.builder = builder;
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.offsetZ = offsetZ;
        this.origin = origin;
    }

    public String id() {
        return this.id;
    }

    public ScatteredPlacement grid() {
        return this.grid;
    }

    public float frequency() {
        return this.frequency;
    }

    public Set<Integer> dimensions() {
        return this.dimensions;
    }

    @Nullable
    /** @return whether {@link #ALL} names this set (false for underground sets that keep out of the shared zones) */
    public boolean inAll() {
        return this.inAll;
    }

    public String generatorClass() {
        return this.generatorClass;
    }

    /** Whether this set's zone keeps it away from {@code other}'s starts. */
    boolean covers(SpacedSet other) {
        return this.exclusionSet != null && this.exclusionChunks > 0
                && (ALL.equals(this.exclusionSet) ? this.inAll && other.inAll : this.exclusionSet.equals(other.id));
    }

    boolean coversAll() {
        return ALL.equals(this.exclusionSet) && this.exclusionChunks > 0 && this.inAll;
    }

    /** Copies what code gave and data cannot: the builder's mode, biome test and features. */
    SpacedSet with(SpacedSet base) {
        this.inAll = base.inAll;
        this.everyChunk = base.everyChunk;
        this.biomeTest = base.biomeTest;
        if (this.features.isEmpty()) {
            this.features = base.features;
        }
        return this;
    }

    @Override
    public String toString() {
        return this.id + " (spacing " + this.grid.spacing() + ", separation " + this.grid.separation() + ", salt "
                + this.grid.salt() + (this.frequency < 1 ? ", frequency " + this.frequency : "")
                + (this.exclusionSet != null ? ", " + this.exclusionChunks + " chunks from " + this.exclusionSet : "") + ")";
    }
}
