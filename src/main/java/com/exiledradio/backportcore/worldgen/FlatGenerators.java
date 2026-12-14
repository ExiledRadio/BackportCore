package com.exiledradio.backportcore.worldgen;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.ConcentricRings;
import com.exiledradio.backportcore.structure.DataPlacement;
import com.exiledradio.backportcore.structure.DataStructures;
import com.exiledradio.backportcore.structure.FreezeTopLayer;
import com.exiledradio.backportcore.structure.StructureRandoms;
import com.exiledradio.backportcore.terrain.FlatTerrain;

import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraft.world.gen.MapGenBase;
import net.minecraft.world.gen.feature.WorldGenLakes;
import net.minecraft.world.gen.structure.MapGenMineshaft;
import net.minecraft.world.gen.structure.MapGenScatteredFeature;
import net.minecraft.world.gen.structure.MapGenStronghold;
import net.minecraft.world.gen.structure.MapGenStructure;
import net.minecraft.world.gen.structure.MapGenVillage;
import net.minecraft.world.gen.structure.StructureComponent;
import net.minecraft.world.gen.structure.StructureStart;
import net.minecraft.world.gen.structure.StructureStrongholdPieces;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingSpawnEvent;
import net.minecraftforge.event.terraingen.DecorateBiomeEvent;
import net.minecraftforge.event.terraingen.InitMapGenEvent;
import net.minecraftforge.event.terraingen.PopulateChunkEvent;
import net.minecraftforge.event.terraingen.TerrainGen;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Superflat worlds made for today's rules ({@link FlatWorlds#MODERN}): a new one with no preset picked gets today's
 * default ({@link FlatPresets#DEFAULT}), its structure generators start where 26.4's do, it spawns at 0, 0, and
 * {@link FlatWorlds#LAKES} makes today's lakes. A world with any other preset code is left as it is.
 */
public final class FlatGenerators {

    private static final Method START = ReflectionHelper.findMethod(MapGenStructure.class, "getStructureStart", "func_75049_b",
            int.class, int.class);

    private FlatGenerators() {
    }

    public static void init() {
        MinecraftForge.EVENT_BUS.register(FlatGenerators.class);
        MinecraftForge.TERRAIN_GEN_BUS.register(new Features());
    }

    /** A new world, before its first chunk: the generator is made already, so the default preset is set in both. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onNewWorld(WorldEvent.CreateSpawnPosition event) {
        World world = event.getWorld();
        if (!FlatWorlds.isFlat(world) || !FlatTerrain.handles(generator(world))) {
            return;
        }
        String code = world.getWorldInfo().getGeneratorOptions();
        if (code == null || code.trim().isEmpty()) {
            ReflectionHelper.setPrivateValue(WorldInfo.class, world.getWorldInfo(), FlatPresets.DEFAULT, "generatorOptions", "field_82576_c");
            FlatWorlds.forget(world);
            // The default's layers and biome are 1.12.2's, so only the structures are missing.
            Map<String, MapGenStructure> structures = FlatTerrain.structures(generator(world));
            if (structures != null && world.getWorldInfo().isMapFeaturesEnabled()) {
                Map<String, String> village = new HashMap<String, String>(FlatWorlds.info(world).getWorldFeatures().get(FlatWorlds.VILLAGE));
                village.put("size", "1");
                structures.put("Village", new MapGenVillage(village));
                structures.put("Stronghold", new MapGenStronghold());
            }
        }
        install(world);
    }

    /** A world that has its spawn already, before it makes or loads a chunk. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onWorldLoad(WorldEvent.Load event) {
        install(event.getWorld());
    }

    private static IChunkGenerator generator(World world) {
        return world instanceof WorldServer ? ((WorldServer) world).getChunkProvider().chunkGenerator : null;
    }

    private static void install(World world) {
        if (!FlatWorlds.modern(world) || !FlatTerrain.handles(generator(world))) {
            return;
        }
        Map<String, MapGenStructure> structures = FlatTerrain.structures(generator(world));
        if (structures == null) {
            BackportCore.LOGGER.warn("A superflat world's structures could not be read, so they start where 1.12.2's do.");
            return;
        }
        MapGenStructure temples = structures.get("Temple");
        if (temples != null && temples.getClass() == MapGenScatteredFeature.class) {
            structures.put("Temple", new ModernTemples((MapGenScatteredFeature) temples));
        }
        DataPlacement rings = DataStructures.vanillaPlacement("strongholds");
        MapGenStructure stronghold = structures.get("Stronghold");
        if (stronghold != null && stronghold.getClass() == MapGenStronghold.class && rings != null && rings.rings() != null) {
            structures.put("Stronghold", new Strongholds(rings.rings()));
        }
        MapGenStructure mineshaft = structures.get("Mineshaft");
        if (mineshaft != null && mineshaft.getClass() == MapGenMineshaft.class) {
            // The mods that change mineshafts elsewhere (Caves & Cliffs' supports) hear of this one as of any other.
            structures.put("Mineshaft", new Mineshafts((MapGenStructure) TerrainGen.getModdedMapGen(mineshaft,
                    InitMapGenEvent.EventType.MINESHAFT)));
        }
    }

    /** Last, so another mod's own spawn rule comes first (it cancels). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFindSpawn(WorldEvent.CreateSpawnPosition event) {
        World world = event.getWorld();
        if (!FlatWorlds.modern(world) || !FlatTerrain.handles(generator(world))) {
            return;
        }
        // 1.12.2 looks for grass at y 63 and ends up to a thousand blocks away. Today: chunk 0, 0, the first block to stand on.
        FlatTerrain terrain = FlatTerrain.of(generator(world));
        int ground = terrain == null ? 0 : terrain.height(0, 0);
        // No ground in The Void: 1.12.2 builds its platform around and under the spawn, so this puts it where today's is.
        world.getWorldInfo().setSpawn(ground == 0 ? new BlockPos(8, 4, 8) : new BlockPos(0, ground, 0));
        event.setCanceled(true);
        if (event.getSettings().isBonusChestEnabled()) {
            try {
                ReflectionHelper.findMethod(WorldServer.class, "createBonusChest", "func_73047_i").invoke(world);
            } catch (ReflectiveOperationException e) {
                BackportCore.LOGGER.warn("Could not place the bonus chest.", e);
            }
        }
    }

    /**
     * Today's {@code lake_lava_underground} (one chunk in 9, from the preset's 64th layer up, 5 below the surface or more)
     * and {@code lake_lava_surface} (one in 200). 1.18 has no water lakes.
     */
    @SubscribeEvent
    public static void onPopulate(PopulateChunkEvent.Pre event) {
        World world = event.getWorld();
        if (!FlatWorlds.isFlat(world) || !FlatWorlds.allows(world, FlatWorlds.LAKES)) {
            return;
        }
        Random random = new Random(event.getRand().nextLong());
        int x = (event.getChunkX() << 4) + 8;
        int z = (event.getChunkZ() << 4) + 8;
        WorldGenLakes lake = new WorldGenLakes(Blocks.LAVA);
        if (random.nextInt(9) == 0) {
            BlockPos at = new BlockPos(x + random.nextInt(16), 64 + random.nextInt(320), z + random.nextInt(16));
            for (int i = 0; i < 32 && at.getY() > 5 && (at.getY() > 255 || world.isAirBlock(at)); i++) {
                at = at.down();
            }
            if (at.getY() < 256 && !world.isAirBlock(at) && at.getY() <= world.getHeight(at).getY() - 5) {
                lake.generate(world, random, at);
            }
        }
        if (random.nextInt(200) == 0) {
            lake.generate(world, random, world.getHeight(new BlockPos(x + random.nextInt(16), 0, z + random.nextInt(16))));
        }
    }

    /**
     * Slimes by today's rule: in slime chunks below y 40, counted from today's floor, so also on the ground of Overworld,
     * Desert and Snowy Kingdom. 1.12.2 takes three of four away in superflat and counts from its own floor.
     */
    @SubscribeEvent
    public static void onCheckSpawn(LivingSpawnEvent.CheckSpawn event) {
        if (!(event.getEntityLiving() instanceof EntitySlime) || event.getEntityLiving().getClass() != EntitySlime.class
                || event.isSpawner() || event.getResult() != Event.Result.DEFAULT || !FlatWorlds.modern(event.getWorld())) {
            return;
        }
        World world = event.getWorld();
        EntitySlime slime = (EntitySlime) event.getEntityLiving();
        BlockPos pos = new BlockPos(event.getX(), event.getY(), event.getZ());
        if (world.getBiome(pos) == Biomes.SWAMPLAND) {
            // Swamps have the surface rule too, which is 1.12.2's own.
            return;
        }
        boolean ok = world.getDifficulty() != EnumDifficulty.PEACEFUL && slimeChunk(world, pos) && world.rand.nextInt(10) == 0
                && FlatWorlds.todaysY(world, pos.getY()) < 40 && world.getBlockState(pos.down()).canEntitySpawn(slime)
                && slime.isNotColliding();
        event.setResult(ok ? Event.Result.ALLOW : Event.Result.DENY);
    }

    static boolean slimeChunk(World world, BlockPos pos) {
        return world.getChunk(pos).getRandomWithSeed(987234911L).nextInt(10) == 0;
    }

    /** Today's superflat decoration skips the underground and surface structure steps: no fossils, no desert wells. */
    public static final class Features {
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void onDecorate(DecorateBiomeEvent.Decorate event) {
            if ((event.getType() == DecorateBiomeEvent.Decorate.EventType.FOSSIL
                    || event.getType() == DecorateBiomeEvent.Decorate.EventType.DESERT_WELL) && FlatWorlds.modern(event.getWorld())) {
                event.setResult(Event.Result.DENY);
            }
        }
    }

    /** Today's {@code freeze_top_layer}, which 1.12.2's superflat generator leaves out: the last step of the features. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPopulated(PopulateChunkEvent.Post event) {
        if (FlatWorlds.modern(event.getWorld()) && FlatWorlds.decoration(event.getWorld())) {
            FreezeTopLayer.area(event.getWorld(), event.getChunkX(), event.getChunkZ());
        }
    }

    /**
     * Today's superflat sea level is -63 and its structures' lowest height 0, so {@code moveBelowSeaLevel} always leaves
     * the lowest piece at y 2. 1.12.2 picks a height up to 53.
     */
    private static void toBottom(StructureStart start) {
        if (start == null || start.getComponents().isEmpty()) {
            return;
        }
        int dy = 2 - start.getBoundingBox().minY;
        for (StructureComponent piece : start.getComponents()) {
            piece.offset(0, dy, 0);
        }
        start.getBoundingBox().offset(0, dy, 0);
    }

    /** Strongholds on today's superflat rings (seed 0: in every superflat world of a biome at the same places). */
    public static final class Strongholds extends MapGenStronghold {
        private final ConcentricRings rings;

        Strongholds(ConcentricRings rings) {
            this.rings = rings;
        }

        @Override
        protected boolean canSpawnStructureAtCoords(int chunkX, int chunkZ) {
            return this.rings.positions(this.world).contains(chunkX, chunkZ);
        }

        /** 26.4's {@code StrongholdStructure.generatePieces}: the seed goes up by one until there is a portal room. */
        @Override
        protected StructureStart getStructureStart(int chunkX, int chunkZ) {
            for (int tries = 0; ; tries++) {
                Start start = new Start(this.world, StructureRandoms.start(this.world.getSeed() + tries, chunkX, chunkZ), chunkX, chunkZ);
                if (!start.getComponents().isEmpty()
                        && ((StructureStrongholdPieces.Stairs2) start.getComponents().get(0)).strongholdPortalRoom != null) {
                    toBottom(start);
                    return start;
                }
            }
        }

        @Override
        public BlockPos getNearestStructurePos(World world, BlockPos pos, boolean findUnexplored) {
            this.world = world;
            List<ChunkPos> chunks = this.rings.positions(world).chunks;
            BlockPos best = null;
            for (ChunkPos c : chunks) {
                BlockPos p = new BlockPos(c.x << 4, 32, c.z << 4);
                if (best == null || p.distanceSq(pos) < best.distanceSq(pos)) {
                    best = p;
                }
            }
            return best;
        }
    }

    /** Mineshafts on 26.4's own roll: 1.12.2 makes them rarer within 80 chunks of 0, 0. */
    public static final class Mineshafts extends MapGenMineshaft {
        private final MapGenStructure builder;

        Mineshafts(MapGenStructure builder) {
            this.builder = builder;
        }

        @Override
        protected boolean canSpawnStructureAtCoords(int chunkX, int chunkZ) {
            return StructureRandoms.start(this.world.getSeed(), chunkX, chunkZ).nextDouble() < 0.004D;
        }

        @Override
        protected StructureStart getStructureStart(int chunkX, int chunkZ) {
            try {
                Random random = StructureRandoms.start(this.world.getSeed(), chunkX, chunkZ);
                random.nextDouble();
                ReflectionHelper.setPrivateValue(MapGenBase.class, this.builder, this.world, "world", "field_75039_c");
                ReflectionHelper.setPrivateValue(MapGenBase.class, this.builder, random, "rand", "field_75038_b");
                StructureStart start = (StructureStart) START.invoke(this.builder, chunkX, chunkZ);
                if (!BiomeDictionary.hasType(this.world.getBiomeProvider().getBiome(new BlockPos((chunkX << 4) + 8, 0, (chunkZ << 4) + 8)),
                        BiomeDictionary.Type.MESA)) {
                    toBottom(start);
                }
                return start;
            } catch (ReflectiveOperationException | RuntimeException e) {
                return super.getStructureStart(chunkX, chunkZ);
            }
        }

        @Override
        public BlockPos getNearestStructurePos(World world, BlockPos pos, boolean findUnexplored) {
            this.world = world;
            BlockPos found = super.getNearestStructurePos(world, pos, findUnexplored);
            return found == null ? null : new BlockPos(found.getX() & ~15, found.getY(), found.getZ() & ~15);
        }
    }
}
