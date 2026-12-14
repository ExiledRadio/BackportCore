package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.FreezeTopLayer;
import com.exiledradio.backportcore.structure.StructureGenerators;
import com.exiledradio.backportcore.structure.Structures;
import com.exiledradio.backportcore.structure.TerrainAdaptation;
import com.exiledradio.backportcore.worldgen.pack.gen.Beard;
import com.exiledradio.backportcore.worldgen.pack.world.Level;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkPrimer;
import net.minecraft.world.gen.ChunkGeneratorEnd;
import net.minecraft.world.gen.ChunkGeneratorOverworld;
import net.minecraft.world.gen.MapGenBase;
import net.minecraft.world.gen.structure.MapGenNetherBridge;
import net.minecraft.world.gen.structure.MapGenScatteredFeature;
import net.minecraft.world.gen.structure.MapGenStructure;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.StructureComponent;
import net.minecraft.world.gen.structure.StructureOceanMonument;
import net.minecraft.world.gen.structure.StructureStart;
import net.minecraftforge.event.terraingen.InitMapGenEvent.EventType;
import net.minecraftforge.event.terraingen.TerrainGen;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;

/**
 * The game's own structures in the dimensions packs make: 1.12.2's, or a backport's in their place, on the pack's ground.
 */
final class Structures112 {
    private final WorldServer world;
    private final Set<String> failed = new HashSet<String>();
    private final Map<String, MapGenStructure> all = new LinkedHashMap<String, MapGenStructure>();
    @Nullable
    private MapGenScatteredFeature temples;
    @Nullable
    private StructureOceanMonument monuments;
    @Nullable
    private MapGenNetherBridge fortresses;

    final Starts starts;
    /** Null where another mod builds them. */
    @Nullable
    private Own.Village village;
    @Nullable
    private Own.Stronghold stronghold;

    Structures112(WorldServer world, PackGenerator generator, ExecutorService workers) {
        this.world = world;
        Level level = generator.level();
        this.starts = new Starts(world, level, workers);
        long seed = world.getSeed();
        // Each wherever one of its biomes is, in whatever dimension, as today; looked for in its own also where none is.
        int number = generator.dimension.number;
        if (number == 0 || this.starts.any("mineshaft", "mineshaft_mesa")) {
            this.all.put("Mineshaft", (MapGenStructure) modded(new Own.Mineshaft(this.starts, level), EventType.MINESHAFT));
        }
        if (number == 0 || this.starts.any("village_plains", "village_desert", "village_savanna", "village_snowy", "village_taiga")) {
            Own.Village houses = new Own.Village(this.starts, level);
            this.all.put("Village", StructureGenerators.replace(world, Structures.VILLAGE, (MapGenStructure) modded(houses, EventType.VILLAGE)));
            this.village = this.all.get("Village") == houses ? houses : null;
        }
        if (number == 0 || this.starts.any("stronghold")) {
            Own.Stronghold halls = new Own.Stronghold(this.starts, level);
            this.all.put("Stronghold", (MapGenStructure) modded(halls, EventType.STRONGHOLD));
            this.stronghold = this.all.get("Stronghold") == halls ? halls : null;
        }
        if (number == 0 || this.starts.any("desert_pyramid", "jungle_pyramid", "swamp_hut", "igloo")) {
            this.temples = (MapGenScatteredFeature) modded(new Own.Temple(this.starts, level), EventType.SCATTERED_FEATURE);
            this.all.put("Temple", this.temples);
        }
        if (number == 0 || this.starts.any("monument")) {
            this.monuments = (StructureOceanMonument) modded(new Own.Monument(this.starts), EventType.OCEAN_MONUMENT);
            this.all.put("Monument", this.monuments);
        }
        if (number == 0 || this.starts.any("mansion")) {
            this.all.put("Mansion", (MapGenStructure) modded(new Own.Mansion(this.starts, new Ground(world, seed, level)), EventType.WOODLAND_MANSION));
        }
        if (number == -1 || this.starts.any("fortress")) {
            this.fortresses = (MapGenNetherBridge) modded(new Own.Fortress(this.starts), EventType.NETHER_BRIDGE);
            this.all.put("Fortress", this.fortresses);
        }
        if (number == 1 || this.starts.any("end_city")) {
            this.all.put("EndCity", (MapGenStructure) modded(new Own.EndCity(this.starts, new Islands(world, seed, level)), EventType.END_CITY));
        }
    }

    private static MapGenBase modded(MapGenBase own, EventType type) {
        return TerrainGen.getModdedMapGen(own, type);
    }

    /** Finds the structures that reach a chunk. */
    void begin(int x, int z) {
        for (MapGenStructure s : this.all.values()) {
            s.generate(this.world, x, z, null);
        }
    }

    /** What the structures near a chunk add to its ground, or null. Lays out those that are not laid out yet. */
    @Nullable
    Beard beard(int x, int z) {
        Beard beard = new Beard(x, z);
        List<TerrainAdaptation.Entry> registered = TerrainAdaptation.registered();
        if (this.village != null) {
            this.village.beard(this.world, x, z, beard);
        } else {
            for (TerrainAdaptation.Entry e : registered) {
                if (e.kind.equals(Structures.VILLAGE)) {
                    this.plan(e, x, z, beard);
                }
            }
        }
        if (this.stronghold != null) {
            this.stronghold.near(this.world, x, z, start -> add(start, Beard.BURY, beard));
        }
        for (TerrainAdaptation.Entry e : registered) {
            if (this.village != null || !e.kind.equals(Structures.VILLAGE)) {
                this.plan(e, x, z, beard);
            }
        }
        return beard.empty() ? null : beard;
    }

    private static int shape(TerrainAdaptation.Kind kind) {
        switch (kind) {
            case BURY:
                return Beard.BURY;
            case BEARD_THIN:
                return Beard.THIN;
            case BEARD_BOX:
                return Beard.BOX;
            case ENCAPSULATE:
                return Beard.ENCAPSULATE;
            default:
                return 0;
        }
    }

    private void plan(TerrainAdaptation.Entry e, int x, int z, Beard beard) {
        int shape = shape(e.adaptation);
        if (shape == 0) {
            return;
        }
        try {
            e.planner.startsNear(this.world, x, z, start -> add(start, shape, beard));
        } catch (RuntimeException ex) {
            if (this.failed.add(e.kind)) {
                BackportCore.LOGGER.error("Laying out {} near chunk {}, {} stopped; the ground does not follow it there.", e.kind, x, z, ex);
            }
        }
    }

    private static void add(StructureStart start, int shape, Beard beard) {
        for (StructureComponent c : start.getComponents()) {
            StructureBoundingBox b = c.getBoundingBox();
            if (!beard.near(b.minX, b.minZ, b.maxX, b.maxZ)) {
                continue;
            }
            if (!(c instanceof TerrainAdaptation.AdaptingPiece)) {
                beard.box(shape, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, 0);
                continue;
            }
            TerrainAdaptation.AdaptingPiece a = (TerrainAdaptation.AdaptingPiece) c;
            if (a.rigid()) {
                beard.box(shape, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, a.groundLevelDelta());
            }
            int[] j = a.junctions();
            for (int i = 0; j != null && i < j.length; i += 3) {
                beard.joint(j[i], j[i + 1], j[i + 2]);
            }
        }
    }

    private static final Map<String, String[]> IDS = new java.util.HashMap<String, String[]>();

    static {
        IDS.put("Mineshaft", new String[] {"mineshaft", "mineshaft_mesa"});
        IDS.put("Village", new String[] {"village_plains", "village_desert", "village_savanna", "village_snowy", "village_taiga"});
        IDS.put("Stronghold", new String[] {"stronghold"});
        IDS.put("Temple", new String[] {"desert_pyramid", "jungle_pyramid", "swamp_hut", "igloo"});
        IDS.put("Monument", new String[] {"monument"});
        IDS.put("Mansion", new String[] {"mansion"});
        IDS.put("Fortress", new String[] {"fortress"});
        IDS.put("EndCity", new String[] {"end_city"});
    }

    @Nullable
    private Map<MapGenStructure, java.util.function.Function<StructureStart, String>> named;

    /** Each with what names a start of its. */
    Map<MapGenStructure, java.util.function.Function<StructureStart, String>> named() {
        if (this.named == null) {
            Map<MapGenStructure, java.util.function.Function<StructureStart, String>> out =
                    new LinkedHashMap<MapGenStructure, java.util.function.Function<StructureStart, String>>();
            for (Map.Entry<String, MapGenStructure> e : this.all.entrySet()) {
                Starts.Kind kind = this.starts.kind(IDS.get(e.getKey()));
                String first = IDS.get(e.getKey())[0];
                out.put(e.getValue(), start -> {
                    String id = kind.at(start.getChunkPosX(), start.getChunkPosZ());
                    return id == null ? first : id;
                });
            }
            this.named = out;
        }
        return this.named;
    }

    /** @return whether a village is here */
    boolean build(Random random, int x, int z) {
        if (com.exiledradio.backportcore.structure.StructureSteps.placesAll(this.world)) {
            // Built as the chunk was decorated.
            MapGenStructure village = this.all.get("Village");
            return village != null && village.isInsideStructure(new BlockPos((x << 4) + 16, 64, (z << 4) + 16));
        }
        boolean village = false;
        ChunkPos at = new ChunkPos(x, z);
        for (Map.Entry<String, MapGenStructure> e : this.all.entrySet()) {
            boolean built = e.getValue().generateStructure(this.world, random, at);
            if (built && !e.getKey().equals("Mineshaft") && !e.getKey().equals("Fortress") && !e.getKey().equals("EndCity")) {
                // The snow came with the features, before these.
                FreezeTopLayer.afterBuilding(this.world, e.getValue(), x, z);
            }
            village |= built && e.getKey().equals("Village");
        }
        return village;
    }

    boolean later(Chunk chunk, Random random, int x, int z) {
        return this.monuments != null && chunk.getInhabitedTime() < 3600L && this.monuments.generateStructure(this.world, random, new ChunkPos(x, z));
    }

    /** @return the mobs of the structure there, or null */
    @Nullable
    List<Biome.SpawnListEntry> mobs(EnumCreatureType type, BlockPos pos) {
        if (type != EnumCreatureType.MONSTER) {
            return null;
        }
        if (this.temples != null && this.temples.isSwampHut(pos)) {
            return this.temples.getMonsters();
        }
        if (this.monuments != null && this.monuments.isPositionInStructure(this.world, pos)) {
            return this.monuments.getMonsters();
        }
        if (this.fortresses != null && (this.fortresses.isInsideStructure(pos) || this.fortresses.isPositionInStructure(this.world, pos)
                && this.world.getBlockState(pos.down()).getBlock() == Blocks.NETHER_BRICK)) {
            return this.fortresses.getSpawnList();
        }
        return null;
    }

    @Nullable
    BlockPos nearest(String name, BlockPos pos, boolean unexplored) {
        MapGenStructure s = this.all.get(name);
        return s == null ? null : s.getNearestStructurePos(this.world, pos, unexplored);
    }

    boolean inside(String name, BlockPos pos) {
        MapGenStructure s = this.all.get(name);
        return s != null && s.isInsideStructure(pos);
    }

    /** The columns a mansion or an end city looks at for its height: three by three, five blocks apart. */
    private static void columns(Level level, int x, int z, ChunkPrimer into) {
        for (int dx = 2; dx <= 12; dx += 5) {
            for (int dz = 2; dz <= 12; dz += 5) {
                int top = Math.min(255, level.bare((x << 4) + dx, (z << 4) + dz)[0] - 1);
                if (top >= 0) {
                    into.setBlockState(dx, top, dz, Blocks.STONE.getDefaultState());
                }
            }
        }
    }

    private static final class Ground extends ChunkGeneratorOverworld {
        private final Level level;

        Ground(WorldServer world, long seed, Level level) {
            super(world, seed, true, null);
            this.level = level;
        }

        @Override
        public void setBlocksInChunk(int x, int z, ChunkPrimer into) {
            columns(this.level, x, z, into);
        }
    }

    private static final class Islands extends ChunkGeneratorEnd {
        private final Level level;

        Islands(WorldServer world, long seed, Level level) {
            super(world, true, seed, world.provider.getSpawnCoordinate());
            this.level = level;
        }

        @Override
        public void setBlocksInChunk(int x, int z, ChunkPrimer into) {
            columns(this.level, x, z, into);
        }

        @Override
        public boolean isIslandChunk(int x, int z) {
            String biome = this.level.biome((x << 4) + 8, 64, (z << 4) + 8).id;
            return (long) x * x + (long) z * z > 4096L && (biome.equals("minecraft:end_highlands") || biome.equals("minecraft:end_midlands"));
        }
    }
}
