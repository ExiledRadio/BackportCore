package com.exiledradio.backportcore.selftest.worldgen;

import com.exiledradio.backportcore.locate.StructureLocate;
import com.exiledradio.backportcore.selftest.structure.TestStructure;
import com.exiledradio.backportcore.structure.DataPlacement;
import com.exiledradio.backportcore.structure.DataStructures;
import com.exiledradio.backportcore.structure.ScatteredPlacement;
import com.exiledradio.backportcore.structure.ScatteredStructure;
import com.exiledradio.backportcore.structure.StartRules;
import com.exiledradio.backportcore.structure.Structures;
import com.exiledradio.backportcore.terrain.FlatTerrain;
import com.exiledradio.backportcore.worldgen.FlatGenerators;
import com.exiledradio.backportcore.worldgen.FlatPresets;
import com.exiledradio.backportcore.worldgen.FlatWorlds;

import net.minecraft.entity.monster.EntitySlime;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldType;
import net.minecraft.world.gen.FlatGeneratorInfo;
import net.minecraft.world.gen.structure.MapGenStructure;
import net.minecraft.world.gen.structure.StructureStart;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.terraingen.DecorateBiomeEvent;
import net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.lang.reflect.Field;
import java.util.Map;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Superflat worlds generate only what their preset lists ({@link FlatWorlds}).
 *
 * <p>{@link #schedule} checks the rules in the suite's own world by making its world info say superflat for a moment.
 * {@link #scheduleFlat} ({@code -PselftestOnly=flat}, from {@code tools/flat/selftest.sh}) runs in a real superflat
 * world: the test structure, which starts on every candidate chunk of any Overworld, has none there, and
 * {@code /locate} finds none.
 */
public final class FlatTests {

    /** A kind asked for the first time while the world says superflat. */
    private static final String FAKE_KIND = "backportcore_selftest_flat";
    private static int factoryCalls;

    private FlatTests() {
    }

    public static void init() {
        Structures.register("backportcore_selftest_flat_locator", (world, from, radius) -> from);
    }

    public static void schedule() {
        then(1, "flat: rules", FlatTests::rules);
    }

    private static void rules(WorldServer world) throws Exception {
        check("flat: the suite's world is not superflat", !FlatWorlds.isFlat(world));
        check("flat: a world that is not superflat allows everything", FlatWorlds.decoration(world)
                && FlatWorlds.structure(world, Structures.TRIAL_CHAMBERS) && FlatWorlds.structureId(world, "minecraft:trial_chambers"));

        WorldInfo info = world.getWorldInfo();
        Field type = ReflectionHelper.findField(WorldInfo.class, "terrainType", "field_76098_b");
        Field options = ReflectionHelper.findField(WorldInfo.class, "generatorOptions", "field_82576_c");
        Field features = ReflectionHelper.findField(WorldInfo.class, "mapFeaturesEnabled", "field_76112_r");
        Object oldType = type.get(info);
        Object oldOptions = options.get(info);
        boolean oldFeatures = features.getBoolean(info);
        try {
            type.set(info, WorldType.FLAT);
            features.setBoolean(info, true);

            // The default preset: villages only.
            preset(world, options, info, "3;minecraft:bedrock,2*minecraft:dirt,minecraft:grass;1;village");
            check("flat: default preset is superflat", FlatWorlds.isFlat(world));
            check("flat: default preset has no decoration", !FlatWorlds.decoration(world));
            check("flat: default preset has villages", FlatWorlds.structure(world, Structures.VILLAGE)
                    && FlatWorlds.structureId(world, "minecraft:village_plains") && FlatWorlds.structureId(world, "#minecraft:village"));
            check("flat: default preset has no strongholds, mineshafts, temples or monuments",
                    !FlatWorlds.allows(world, FlatWorlds.STRONGHOLD) && !FlatWorlds.structure(world, "mineshaft")
                            && !FlatWorlds.structure(world, "desert_pyramid") && !FlatWorlds.structureId(world, "minecraft:monument"));
            String[] newer = {Structures.SHIPWRECK, Structures.OCEAN_RUIN, Structures.BURIED_TREASURE, Structures.RUINED_PORTAL,
                    Structures.ANCIENT_CITY, Structures.TRAIL_RUINS, Structures.TRIAL_CHAMBERS, Structures.PILLAGER_OUTPOST, "mansion"};
            boolean none = true;
            for (String kind : newer) {
                none &= !FlatWorlds.structure(world, kind) && !FlatWorlds.structureId(world, "minecraft:" + kind);
            }
            check("flat: no structure newer than 1.12 (outposts included), nor mansions", none);
            check("flat: other namespaces' structures are off", !FlatWorlds.structureId(world, "somemod:tower"));

            // Registered only now: Core's driver asks every kind in each chunk it populates.
            ScatteredStructure.register(FAKE_KIND, w -> {
                factoryCalls++;
                return new Never();
            });
            check("flat: a kind first asked in superflat has no instance", ScatteredStructure.of(world, FAKE_KIND) == null
                    && factoryCalls == 0, "factory calls " + factoryCalls);
            check("flat: a registered locator answers null", Structures.nearest(world, "backportcore_selftest_flat_locator",
                    BlockPos.ORIGIN, 8) == null);
            check("flat: /locate finds no test structure", StructureLocate.nearest(world, world.getSpawnPoint(), LocateTests.TEST) == null);

            // Everything listed, structures off: decoration yes, villages no (as 1.12's generator).
            preset(world, options, info, "3;minecraft:bedrock,2*minecraft:dirt,minecraft:grass;1;village,decoration,stronghold,biome_1,dungeon");
            check("flat: decoration listed", FlatWorlds.decoration(world) && FlatWorlds.allows(world, FlatWorlds.DUNGEON)
                    && !FlatWorlds.allows(world, FlatWorlds.LAKE));
            check("flat: stronghold and temples listed", FlatWorlds.structure(world, "stronghold")
                    && FlatWorlds.structure(world, "swamp_hut"));
            check("flat: a preset never lists newer structures", !FlatWorlds.structure(world, Structures.TRIAL_CHAMBERS));
            features.setBoolean(info, false);
            check("flat: structures off means no villages", !FlatWorlds.structure(world, Structures.VILLAGE)
                    && FlatWorlds.decoration(world));
            features.setBoolean(info, true);

            // A preset with no option section gets villages, as does an empty one (the default preset).
            preset(world, options, info, "3;minecraft:bedrock,minecraft:stone;1");
            check("flat: no options section means villages", FlatWorlds.structure(world, Structures.VILLAGE)
                    && !FlatWorlds.decoration(world));
            preset(world, options, info, "3;minecraft:air;1;decoration");
            check("flat: an air preset decorates nothing", !FlatWorlds.decoration(world));
            preset(world, options, info, "3;minecraft:air;127;decoration");
            check("flat: an air preset in The Void decorates", FlatWorlds.decoration(world));
            modern(world, options, info);
            preset(world, options, info, "");
            check("flat: empty options read as the default preset", FlatWorlds.structure(world, Structures.VILLAGE)
                    && !FlatWorlds.decoration(world));
        } finally {
            type.set(info, oldType);
            options.set(info, oldOptions);
            features.setBoolean(info, oldFeatures);
            FlatWorlds.forget(world);
        }
        check("flat: the world is itself again", !FlatWorlds.isFlat(world) && FlatWorlds.decoration(world));
        check("flat: the Nether and End are never superflat", !FlatWorlds.isFlat(world.getMinecraftServer().getWorld(-1))
                && !FlatWorlds.isFlat(world.getMinecraftServer().getWorld(1)));
    }

    /** Presets made for today's rules: what they list, where things start. Expected values from a 26.4 server. */
    private static void modern(WorldServer world, Field options, WorldInfo info) throws Exception {
        check("flat: 1.12.2's codes keep 1.12.2's rules", !FlatWorlds.modern(world) && StartRules.of(world, Structures.VILLAGE) == null
                && FlatWorlds.todaysY(world, 4) == 4);
        for (Map.Entry<String, String> e : FlatPresets.LIST.entrySet()) {
            FlatGeneratorInfo read = FlatGeneratorInfo.createFlatGeneratorFromString(e.getValue());
            String code = read.toString();
            check("flat: preset " + e.getKey() + " reads back", read.getWorldFeatures().containsKey(FlatWorlds.MODERN)
                    && FlatGeneratorInfo.createFlatGeneratorFromString(code).toString().equals(code), code);
        }

        preset(world, options, info, FlatPresets.DEFAULT);
        check("flat: today's default has villages and strongholds only", FlatWorlds.modern(world)
                && FlatWorlds.structure(world, Structures.VILLAGE) && FlatWorlds.structure(world, "stronghold")
                && !FlatWorlds.structure(world, "mineshaft") && !FlatWorlds.structure(world, Structures.PILLAGER_OUTPOST)
                && !FlatWorlds.structure(world, Structures.TRIAL_CHAMBERS) && !FlatWorlds.decoration(world));
        check("flat: today's height of the default's grass", FlatWorlds.todaysY(world, 3) == -61, FlatWorlds.todaysY(world, 3));

        preset(world, options, info, FlatPresets.LIST.get("overworld"));
        check("flat: today's Overworld has outposts, portals and mineshafts", FlatWorlds.structureId(world, "minecraft:pillager_outpost")
                && FlatWorlds.structureId(world, "#minecraft:ruined_portal") && FlatWorlds.structure(world, "mineshaft")
                && FlatWorlds.decoration(world) && !FlatWorlds.structure(world, "igloo") && !FlatWorlds.structure(world, Structures.SHIPWRECK)
                && !FlatWorlds.structure(world, Structures.ANCIENT_CITY));

        preset(world, options, info, FlatPresets.LIST.get("redstone_ready"));
        check("flat: Redstone Ready has nothing, at today's heights", !FlatWorlds.structure(world, Structures.VILLAGE)
                && !FlatWorlds.decoration(world) && FlatWorlds.todaysY(world, 56) == 56);

        FlatWorlds.packSet("backportcore_selftest_flat_tower", "selftest:towers");
        FlatWorlds.packSet("selftest:tower", "selftest:towers");
        check("flat: a data pack's structures stay out", !FlatWorlds.structure(world, "backportcore_selftest_flat_tower")
                && !FlatWorlds.structureId(world, "selftest:tower"));
        preset(world, options, info, "3;minecraft:bedrock,minecraft:grass;1;modern,selftest:towers");
        check("flat: a data pack's structures in a preset that lists their set",
                FlatWorlds.structure(world, "backportcore_selftest_flat_tower") && FlatWorlds.structureId(world, "selftest:tower"));

        // Superflat's rings ignore the world's seed.
        DataPlacement rings = DataStructures.vanillaPlacement("strongholds");
        ChunkPos first = rings.rings().generate(0L, null, "minecraft:plains").get(0);
        check("flat: the first stronghold of a plains superflat world", first.x == -19 && first.z == -108, first);
        // Seed 4242's villages around 0, 0.
        DataPlacement villages = DataStructures.vanillaPlacement("villages");
        check("flat: villages start where 26.4's do", villages.isStructureChunk(4242L, -16, 17, DataStructures::placementOf)
                && villages.isStructureChunk(4242L, 22, 18, DataStructures::placementOf)
                && !villages.isStructureChunk(4242L, 0, 0, DataStructures::placementOf));
    }

    private static void preset(World world, Field options, WorldInfo info, String preset) throws Exception {
        options.set(info, preset);
        FlatWorlds.forget(world);
    }

    // ---- a real superflat world

    public static void scheduleFlat() {
        then(1, "flat world: populate around spawn", world -> {
            if (FlatWorlds.modern(world)) {
                modernWorld(world);
            }
            check("flat world: superflat", FlatWorlds.isFlat(world), world.getWorldInfo().getGeneratorOptions());
            BlockPos spawn = world.getSpawnPoint();
            int cx = spawn.getX() >> 4;
            int cz = spawn.getZ() >> 4;
            for (int x = cx - 6; x <= cx + 6; x++) {
                for (int z = cz - 6; z <= cz + 6; z++) {
                    world.getChunkProvider().provideChunk(x, z);
                }
            }
        });
        then(5, "flat world: no structures", world -> {
            String options = world.getWorldInfo().getGeneratorOptions();
            check("flat world: decoration as the preset says", FlatWorlds.decoration(world) == options.contains("decoration"), options);
            check("flat world: the test structure has no instance", ScatteredStructure.of(world, TestStructure.KIND) == null);
            check("flat world: /locate finds no test structure",
                    StructureLocate.nearest(world, world.getSpawnPoint(), LocateTests.TEST) == null);
            check("flat world: the locator finds none", Structures.nearest(world, TestStructure.KIND, world.getSpawnPoint(), 64) == null);
        });
    }

    /** {@code tools/flat/selftest.sh modern}: a server with no generator settings. */
    private static void modernWorld(WorldServer world) {
        check("flat world: no settings give today's default", FlatPresets.DEFAULT.equals(world.getWorldInfo().getGeneratorOptions()),
                world.getWorldInfo().getGeneratorOptions());
        check("flat world: spawn at 0, 0", world.getSpawnPoint().equals(new BlockPos(0, 4, 0)), world.getSpawnPoint());
        Map<String, MapGenStructure> structures = FlatTerrain.structures(world.getChunkProvider().chunkGenerator);
        check("flat world: today's strongholds", structures != null && structures.get("Stronghold") instanceof FlatGenerators.Strongholds,
                structures);
        check("flat world: today's villages", StartRules.of(world, Structures.VILLAGE) != null);
        BlockPos stronghold = world.findNearestStructure("Stronghold", BlockPos.ORIGIN, false);
        check("flat world: the nearest stronghold is 26.4's", stronghold != null && stronghold.getX() == -304 && stronghold.getZ() == -1728,
                stronghold);

        DecorateBiomeEvent.Decorate fossil = new DecorateBiomeEvent.Decorate(world, world.rand, new ChunkPos(0, 0), BlockPos.ORIGIN,
                DecorateBiomeEvent.Decorate.EventType.FOSSIL);
        MinecraftForge.TERRAIN_GEN_BUS.post(fossil);
        check("flat world: no fossils", fossil.getResult() == Event.Result.DENY);

        // Slimes: one try in ten of a slime chunk, none elsewhere.
        int[] allowed = new int[2];
        boolean[] seen = new boolean[2];
        EnumDifficulty difficulty = world.getDifficulty();
        world.getWorldInfo().setDifficulty(EnumDifficulty.NORMAL);
        for (int x = 0; x < 12; x++) {
            for (int z = 0; z < 12; z++) {
                BlockPos pos = new BlockPos(x * 16 + 8, 4, z * 16 + 8);
                int slimeChunk = world.getChunk(pos).getRandomWithSeed(987234911L).nextInt(10) == 0 ? 1 : 0;
                seen[slimeChunk] = true;
                for (int i = 0; i < 100; i++) {
                    EntitySlime slime = new EntitySlime(world);
                    slime.setLocationAndAngles(pos.getX() + 0.5D, 4, pos.getZ() + 0.5D, 0.0F, 0.0F);
                    if (ForgeEventFactory.canEntitySpawn(slime, world, pos.getX() + 0.5F, 4, pos.getZ() + 0.5F, null) == Event.Result.ALLOW) {
                        allowed[slimeChunk]++;
                    }
                }
            }
        }
        world.getWorldInfo().setDifficulty(difficulty);
        check("flat world: slimes in slime chunks only", seen[1] && allowed[1] > 0 && allowed[0] == 0, allowed[1] + ", " + allowed[0]);
    }

    /** Never starts; only its factory call is counted. */
    private static final class Never extends ScatteredStructure {
        Never() {
            super("BCST_Flat", new ScatteredPlacement(8, 2, 5));
        }

        @Override
        protected boolean canStartAt(World world, int chunkX, int chunkZ) {
            return false;
        }

        @Override
        protected StructureStart getStructureStart(int chunkX, int chunkZ) {
            throw new IllegalStateException();
        }
    }
}
