package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.locate.BiomeLocate;
import com.exiledradio.backportcore.terrain.TerrainHeights;
import com.exiledradio.backportcore.terrain.WorldHeights;
import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.host.PackWorlds;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.structure.StructureBoundingBox;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.IntBinaryOperator;

/**
 * Which structure of a set starts in a chunk, and where: today's {@code ChunkGenerator.createStructures} and
 * {@code JigsawStructure.findGenerationPoint}.
 */
final class DataStructureStarts {

    private DataStructureStarts() {
    }

    /** The world's ground and biomes for one start, sampled lazily; loads no chunk. */
    static final class Probe {
        final World world;
        private TerrainHeights heights;
        private boolean heightsAsked;
        private BiomeLocate.Sampler sampler;
        private boolean samplerAsked;

        Probe(World world) {
            this.world = world;
        }

        @Nullable
        private TerrainHeights heights() {
            if (!this.heightsAsked) {
                this.heightsAsked = true;
                this.heights = TerrainHeights.forWorld(this.world);
            }
            return this.heights;
        }

        /** Today's {@code getFirstFreeHeight} of a heightmap type. */
        int height(@Nullable String heightmap, int x, int z) {
            TerrainHeights h = heights();
            boolean floor = "OCEAN_FLOOR_WG".equals(heightmap) || "OCEAN_FLOOR".equals(heightmap);
            if (h != null) {
                return floor ? h.floor(x, z) : h.height(x, z);
            }
            Chunk c = this.world.getChunkProvider().getLoadedChunk(x >> 4, z >> 4);
            return c == null ? this.world.getSeaLevel() : c.getHeightValue(x & 15, z & 15);
        }

        IntBinaryOperator surface() {
            return (x, z) -> height("WORLD_SURFACE_WG", x, z);
        }

        @Nullable
        String biome(int x, int y, int z) {
            if (!this.samplerAsked) {
                this.samplerAsked = true;
                this.sampler = this.world instanceof WorldServer ? BiomeLocate.sampler((WorldServer) this.world) : null;
            }
            if (this.sampler != null) {
                String id = this.sampler.biome(x, y, z);
                if (id != null) {
                    return id;
                }
            }
            Biome b = this.world.getBiomeProvider().getBiome(new BlockPos(x, y, z), null);
            return b == null ? null : BiomeLocate.id(b);
        }

        /** Today's {@code couldStructureExistInColumn}: some quart of the column has one of the biomes. */
        boolean column(Set<String> biomes, int x, int z, int minY, int maxY) {
            // 1.12.2's biomes have one per column; a generator's own sampler may have more.
            if (biomes.contains(biome(x, 64, z))) {
                return true;
            }
            if (this.sampler == null) {
                return false;
            }
            for (int y = minY; y <= maxY; y += 4) {
                if (biomes.contains(biome(x, y, z))) {
                    return true;
                }
            }
            return false;
        }
    }

    /** The world's heights for the start height ({@code WorldGenerationContext}). */
    static HeightProviders.Context context(World world) {
        int min = WorldHeights.minY(world);
        int max = WorldHeights.maxYExclusive(world);
        boolean exact = false;
        if (PackWorlds.makes(world)) {
            // Those the pack's dimension has, also where this world has fewer: what starts there is the same.
            int[] h = PackWorlds.heights(world.provider.getDimension());
            min = h[0];
            max = h[1];
            exact = true;
        }
        return new HeightProviders.Context(min, max - min, world.getSeaLevel(), exact);
    }

    /** The heights a start or a feature counts from: where data packs make the world, its terrain's and not the dimension's. */
    static HeightProviders.Context terrain(World world) {
        int[] h = PackWorlds.terrain(world);
        return h == null ? context(world) : new HeightProviders.Context(h[0], h[1], h[2], true);
    }

    /** What {@link DataStructures#choose} does. */
    @Nullable
    public static DataStructures.Choice choose(DataStructures.SetDef set, World world, int chunkX, int chunkZ) {
        long seed = world.getSeed();
        if (!set.placement.passesRestrictions(seed, chunkX, chunkZ, DataStructures::placementOf)) {
            return null;
        }
        Probe probe = new Probe(world);
        if (set.members != null) {
            return chooseWithKept(set, world, chunkX, chunkZ, probe);
        }
        if (set.structures.size() == 1) {
            return tryStart(set.structures.get(0), world, chunkX, chunkZ, probe);
        }
        List<DataStructures.JigsawDef> options = new ArrayList<DataStructures.JigsawDef>(set.structures);
        List<Integer> weights = new ArrayList<Integer>(set.weights);
        Random pick = StructureRandoms.start(seed, chunkX, chunkZ);
        int total = 0;
        for (int w : weights) {
            total += w;
        }
        while (!options.isEmpty()) {
            int choice = pick.nextInt(total);
            int index = 0;
            for (int w : weights) {
                choice -= w;
                if (choice < 0) {
                    break;
                }
                index++;
            }
            DataStructures.Choice c = tryStart(options.get(index), world, chunkX, chunkZ, probe);
            if (c != null) {
                return c;
            }
            options.remove(index);
            total -= weights.remove(index);
        }
        return null;
    }

    /**
     * The draw of a set some of whose members their old generators keep: a kept member drawn that may start here (its
     * biome) ends the draw with nothing for Core, as 26.3 would build that member there.
     */
    @Nullable
    private static DataStructures.Choice chooseWithKept(DataStructures.SetDef set, World world, int chunkX, int chunkZ, Probe probe) {
        List<DataStructures.Member> options = new ArrayList<DataStructures.Member>(set.members);
        if (options.size() == 1) {
            DataStructures.Member only = options.get(0);
            return only.def == null ? null : tryStart(only.def, world, chunkX, chunkZ, probe);
        }
        Random pick = StructureRandoms.start(world.getSeed(), chunkX, chunkZ);
        int total = 0;
        for (DataStructures.Member m : options) {
            total += m.weight;
        }
        while (!options.isEmpty()) {
            int choice = pick.nextInt(total);
            int index = 0;
            for (DataStructures.Member m : options) {
                choice -= m.weight;
                if (choice < 0) {
                    break;
                }
                index++;
            }
            DataStructures.Member m = options.get(index);
            if (m.def != null) {
                DataStructures.Choice c = tryStart(m.def, world, chunkX, chunkZ, probe);
                if (c != null) {
                    return c;
                }
            } else if (m.biomes.contains(probe.biome(chunkX << 4, 64, chunkZ << 4))) {
                return null;
            }
            options.remove(index);
            total -= m.weight;
        }
        return null;
    }

    /** What {@link DataStructures#startOf} does. */
    @Nullable
    public static DataStructures.Choice startOf(DataStructures.JigsawDef def, World world, int chunkX, int chunkZ) {
        return tryStart(def, world, chunkX, chunkZ, new Probe(world));
    }

    /** What {@link DataStructures#startAnywhere} does. */
    @Nullable
    public static DataStructures.Choice startAnywhere(DataStructures.JigsawDef def, World world, int chunkX, int chunkZ) {
        return stub(def, world, chunkX, chunkZ, StructureRandoms.start(world.getSeed(), chunkX, chunkZ), new Probe(world), true);
    }

    @Nullable
    private static DataStructures.Choice tryStart(DataStructures.JigsawDef def, World world, int chunkX, int chunkZ, Probe probe) {
        if (def.biomes.isEmpty() || !DataStructures.in(def.dimensions, world)
                || !PackWorlds.canHave(world, def.biomes)) {
            return null;
        }
        // A replacing structure starts only in chunks made under the pack; older ones keep the old generator's (W1).
        if (def.replaces && !ChunkMarks.generatedUnder(world, chunkX, chunkZ, def.id.toString())) {
            return null;
        }
        Random random = StructureRandoms.start(world.getSeed(), chunkX, chunkZ);
        DataStructures.Choice c = stub(def, world, chunkX, chunkZ, random, probe, false);
        if (c == null) {
            return null;
        }
        // Structure.findValidGenerationPoint: the biome at the stub's position.
        String biome = probe.biome(c.position.getX(), c.position.getY(), c.position.getZ());
        return biome != null && def.biomes.contains(biome) ? c : null;
    }

    /**
     * {@code JigsawStructure.findGenerationPoint} and {@code JigsawPlacement.addPieces} up to the stub.
     *
     * @param anyBiome whether every biome will do ({@code /place}), so none of the column's is asked for
     */
    @Nullable
    private static DataStructures.Choice stub(DataStructures.JigsawDef def, World world, int chunkX, int chunkZ, Random random, Probe probe,
            boolean anyBiome) {
        HeightProviders.Context terrain = terrain(world);
        // Counted from the ground it is no height of the world: three blocks down is not moved up with today's deep ones.
        int height = def.startHeight.sample(random, def.heightmap == null ? terrain
                : new HeightProviders.Context(terrain.minY, terrain.height, terrain.seaLevel, true));
        HeightProviders.Context ctx = context(world);
        BlockPos position = new BlockPos(chunkX << 4, height, chunkZ << 4);
        Map<String, String> aliases = def.aliases.resolve(world.getSeed(), position);
        Rotation rotation = Rotation.values()[random.nextInt(Rotation.values().length)];
        String poolName = ResourceIds.full(def.startPool.toString());
        String aliased = aliases.get(poolName);
        // 26.3 takes the alias's pool where it exists, else the start pool itself.
        JigsawPools.Pool pool = aliased == null ? null : JigsawPools.pool(new ResourceLocation(aliased));
        if (pool == null) {
            pool = JigsawPools.pool(new ResourceLocation(poolName));
        }
        if (pool == null || pool.size() == 0) {
            if (DataStructures.REPORTED.add("pool " + def.id)) {
                BackportCore.LOGGER.error("Structure {}: start pool {} is missing or empty.", def.id, poolName);
            }
            return null;
        }
        JigsawElement element = pool.random(random);
        if (element.isEmpty()) {
            return null;
        }
        BlockPos anchored = position;
        if (def.startJigsawName != null) {
            BlockPos anchor = ModernJigsaw.namedJoint(element, position, rotation, random, def.startJigsawName);
            if (anchor == null) {
                if (DataStructures.REPORTED.add("anchor " + def.id)) {
                    BackportCore.LOGGER.error("No starting jigsaw {} found in start pool {}", def.startJigsawName, poolName);
                }
                return null;
            }
            anchored = anchor;
        }
        BlockPos local = anchored.subtract(position);
        BlockPos adjusted = position.subtract(local);
        DataStructures.Piece start = new DataStructures.Piece(element, adjusted, element.groundLevelDelta(), rotation, element.box(adjusted, rotation),
                def.applyWaterlogging);
        StructureBoundingBox box = start.getBoundingBox();
        int centerX = (box.maxX + box.minX) / 2;
        int centerZ = (box.maxZ + box.minZ) / 2;
        int bottomY;
        int minY = ctx.minY;
        int maxY = ctx.minY + ctx.height - 1;
        if (def.heightmap == null) {
            bottomY = adjusted.getY();
        } else {
            if (!anyBiome && !probe.column(def.biomes, centerX, centerZ, minY, maxY)) {
                return null;
            }
            bottomY = position.getY() + probe.height(def.heightmap, centerX, centerZ);
        }
        int oldGround = box.minY + start.groundLevelDelta();
        start.offset(0, bottomY - oldGround, 0);
        if (def.paddingBottom != 0 || def.paddingTop != 0) {
            StructureBoundingBox b = start.getBoundingBox();
            int bottom = padding(def.paddingBottom, ctx, world);
            int top = padding(def.paddingTop, ctx, world);
            if (b.minY < minY + bottom || b.maxY > maxY - top) {
                return null;
            }
        }
        int centerY = bottomY + local.getY();
        return new DataStructures.Choice(def, new BlockPos(centerX, centerY, centerZ), start, random, aliases);
    }

    /**
     * A {@code dimension_padding} in this world. Packs write it for today's 384-block overworld (y -64 to 319); a world
     * that does not reach y -64 (1.12.2's 256 blocks) scales it, as {@link HeightProviders.Context#absolute} moves heights.
     */
    static int padding(int padding, HeightProviders.Context ctx, World world) {
        return ctx.minY <= -64 || PackWorlds.makes(world) ? padding : padding * ctx.height / 384;
    }

    /** What {@link DataStructures#assemble} does. */
    public static List<DataStructures.Piece> assemble(DataStructures.Choice c, World world) {
        DataStructures.JigsawDef def = c.def;
        HeightProviders.Context ctx = context(world);
        BlockPos p = c.position;
        int h = def.maxHorizontal;
        int v = def.maxVertical;
        int low = Math.max(p.getY() - v, ctx.minY + padding(def.paddingBottom, ctx, world));
        int highExclusive = Math.min(p.getY() + v + 1, ctx.minY + ctx.height - padding(def.paddingTop, ctx, world));
        StructureBoundingBox bounds = new StructureBoundingBox(p.getX() - h, low, p.getZ() - h, p.getX() + h, highExclusive - 1, p.getZ() + h);
        return ModernJigsaw.<DataStructures.Piece>of((e, pos, g, r, b) -> new DataStructures.Piece(e, pos, g, r, b, def.applyWaterlogging))
                .maxDepth(def.size).expansionHack(def.expansionHack).priorities(true).namelessFeatures(true)
                .aliases(c.aliases).surface(new Probe(world).surface())
                .assemble(c.start, bounds, c.random);
    }
}
