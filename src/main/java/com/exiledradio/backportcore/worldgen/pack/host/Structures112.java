package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.structure.FreezeTopLayer;
import com.exiledradio.backportcore.structure.StructureGenerators;
import com.exiledradio.backportcore.structure.Structures;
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
import net.minecraft.world.gen.structure.MapGenEndCity;
import net.minecraft.world.gen.structure.MapGenMineshaft;
import net.minecraft.world.gen.structure.MapGenNetherBridge;
import net.minecraft.world.gen.structure.MapGenScatteredFeature;
import net.minecraft.world.gen.structure.MapGenStronghold;
import net.minecraft.world.gen.structure.MapGenStructure;
import net.minecraft.world.gen.structure.MapGenVillage;
import net.minecraft.world.gen.structure.StructureOceanMonument;
import net.minecraft.world.gen.structure.WoodlandMansion;
import net.minecraftforge.event.terraingen.InitMapGenEvent.EventType;
import net.minecraftforge.event.terraingen.TerrainGen;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * The game's own structures in the overworld, the nether and the end when a pack makes their terrain: 1.12.2's, or a
 * backport's in their place, on the pack's ground.
 */
final class Structures112 {
    private final WorldServer world;
    private final Map<String, MapGenStructure> all = new LinkedHashMap<String, MapGenStructure>();
    @Nullable
    private MapGenScatteredFeature temples;
    @Nullable
    private StructureOceanMonument monuments;
    @Nullable
    private MapGenNetherBridge fortresses;

    Structures112(WorldServer world, PackGenerator generator) {
        this.world = world;
        Level level = generator.level();
        long seed = world.getSeed();
        switch (generator.dimension.number) {
            case 0:
                this.all.put("Mineshaft", (MapGenStructure) modded(new MapGenMineshaft(), EventType.MINESHAFT));
                this.all.put("Village", StructureGenerators.replace(world, Structures.VILLAGE, (MapGenStructure) modded(new MapGenVillage(), EventType.VILLAGE)));
                this.all.put("Stronghold", (MapGenStructure) modded(new MapGenStronghold(), EventType.STRONGHOLD));
                this.temples = (MapGenScatteredFeature) modded(new MapGenScatteredFeature(), EventType.SCATTERED_FEATURE);
                this.all.put("Temple", this.temples);
                this.monuments = (StructureOceanMonument) modded(new StructureOceanMonument(), EventType.OCEAN_MONUMENT);
                this.all.put("Monument", this.monuments);
                this.all.put("Mansion", (MapGenStructure) modded(new WoodlandMansion(new Ground(world, seed, level)), EventType.WOODLAND_MANSION));
                break;
            case -1:
                this.fortresses = (MapGenNetherBridge) modded(new MapGenNetherBridge(), EventType.NETHER_BRIDGE);
                this.all.put("Fortress", this.fortresses);
                break;
            case 1:
                this.all.put("EndCity", (MapGenStructure) modded(new MapGenEndCity(new Islands(world, seed, level)), EventType.END_CITY));
                break;
            default:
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

    /** @return whether a village is here */
    boolean build(Random random, int x, int z) {
        boolean village = false;
        ChunkPos at = new ChunkPos(x, z);
        for (Map.Entry<String, MapGenStructure> e : this.all.entrySet()) {
            boolean built = e.getValue().generateStructure(this.world, random, at);
            if (built && this.world.provider.getDimension() == 0 && !e.getKey().equals("Mineshaft")) {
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
