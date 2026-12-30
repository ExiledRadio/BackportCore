package com.exiledradio.backportcore.selftest;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.join.JoinViewTests;
import com.exiledradio.backportcore.selftest.block.DetailsTests;
import com.exiledradio.backportcore.selftest.block.DuplicateTests;
import com.exiledradio.backportcore.selftest.block.DynamicTreesTests;
import com.exiledradio.backportcore.selftest.block.OwnershipTests;
import com.exiledradio.backportcore.selftest.block.RecipeTests;
import com.exiledradio.backportcore.selftest.block.ShapeTests;
import com.exiledradio.backportcore.selftest.block.SharedBlocksTests;
import com.exiledradio.backportcore.selftest.block.SmeltingBookTests;
import com.exiledradio.backportcore.selftest.block.SuppliedTests;
import com.exiledradio.backportcore.selftest.block.SuppliedTileTests;
import com.exiledradio.backportcore.selftest.block.TileEntityIdTests;
import com.exiledradio.backportcore.selftest.command.CommandTests;
import com.exiledradio.backportcore.selftest.command.DebugStickTests;
import com.exiledradio.backportcore.selftest.command.FreezeTests;
import com.exiledradio.backportcore.selftest.command.GameRuleNamesTests;
import com.exiledradio.backportcore.selftest.command.GameRulesTests;
import com.exiledradio.backportcore.selftest.command.SimulationTests;
import com.exiledradio.backportcore.selftest.command.SuggestionTests;
import com.exiledradio.backportcore.selftest.datapack.AdvancementCriteriaTests;
import com.exiledradio.backportcore.selftest.datapack.AdvancementPackTests;
import com.exiledradio.backportcore.selftest.datapack.ComponentTests;
import com.exiledradio.backportcore.selftest.datapack.DataPackTests;
import com.exiledradio.backportcore.selftest.datapack.EmulatedTests;
import com.exiledradio.backportcore.selftest.datapack.EnchantmentPackTests;
import com.exiledradio.backportcore.selftest.datapack.EquippableTests;
import com.exiledradio.backportcore.selftest.datapack.LootModifierTests;
import com.exiledradio.backportcore.selftest.datapack.NewWorldPacksTests;
import com.exiledradio.backportcore.selftest.datapack.PackEntriesTests;
import com.exiledradio.backportcore.selftest.datapack.RecipePackTests;
import com.exiledradio.backportcore.selftest.datapack.RegistryPackTests;
import com.exiledradio.backportcore.selftest.datapack.SongTests;
import com.exiledradio.backportcore.selftest.datapack.TagTests;
import com.exiledradio.backportcore.selftest.datapack.TrimMaterialTests;
import com.exiledradio.backportcore.selftest.datapack.WorldPackTests;
import com.exiledradio.backportcore.selftest.entity.AttachmentTests;
import com.exiledradio.backportcore.selftest.entity.AttributeTests;
import com.exiledradio.backportcore.selftest.entity.BoatLeashTests;
import com.exiledradio.backportcore.selftest.entity.BoatTests;
import com.exiledradio.backportcore.selftest.entity.CrawlTests;
import com.exiledradio.backportcore.selftest.entity.GameEventSourceTests;
import com.exiledradio.backportcore.selftest.entity.GameEventTests;
import com.exiledradio.backportcore.selftest.entity.GoatTests;
import com.exiledradio.backportcore.selftest.entity.HostPacketTests;
import com.exiledradio.backportcore.selftest.entity.MechanicsTests;
import com.exiledradio.backportcore.selftest.entity.PearlTests;
import com.exiledradio.backportcore.selftest.entity.PistonTests;
import com.exiledradio.backportcore.selftest.entity.PoseTests;
import com.exiledradio.backportcore.selftest.entity.RideEffectsTests;
import com.exiledradio.backportcore.selftest.entity.SleepTests;
import com.exiledradio.backportcore.selftest.entity.SwimTests;
import com.exiledradio.backportcore.selftest.mcfunction.FunctionFeedbackTests;
import com.exiledradio.backportcore.selftest.mcfunction.FunctionPackTests;
import com.exiledradio.backportcore.selftest.mcfunction.FunctionSyntaxTests;
import com.exiledradio.backportcore.selftest.mcfunction.FunctionTests;
import com.exiledradio.backportcore.selftest.mcfunction.ModernKeyTests;
import com.exiledradio.backportcore.selftest.mcfunction.PlaySessionTests;
import com.exiledradio.backportcore.selftest.mcfunction.PostEffectTests;
import com.exiledradio.backportcore.selftest.mcfunction.TopLevelCommandTests;
import com.exiledradio.backportcore.selftest.mcfunction.VeinMinerTests;
import com.exiledradio.backportcore.selftest.presentation.BackportHooksTests;
import com.exiledradio.backportcore.selftest.presentation.ClickActionTests;
import com.exiledradio.backportcore.selftest.presentation.FeatureTests;
import com.exiledradio.backportcore.selftest.presentation.Look113To115Tests;
import com.exiledradio.backportcore.selftest.presentation.Look116To118Tests;
import com.exiledradio.backportcore.selftest.presentation.Look119To120Tests;
import com.exiledradio.backportcore.selftest.presentation.Look121Tests;
import com.exiledradio.backportcore.selftest.presentation.LookFeelTests;
import com.exiledradio.backportcore.selftest.presentation.LookSwitchTests;
import com.exiledradio.backportcore.selftest.presentation.MenuMusicTests;
import com.exiledradio.backportcore.selftest.presentation.OlderBackportTests;
import com.exiledradio.backportcore.selftest.presentation.PresentationTests;
import com.exiledradio.backportcore.selftest.presentation.SettingsTests;
import com.exiledradio.backportcore.selftest.presentation.StartScreenTests;
import com.exiledradio.backportcore.selftest.presentation.TextureLayerTests;
import com.exiledradio.backportcore.selftest.presentation.VersionGateTests;
import com.exiledradio.backportcore.selftest.structure.DataStructureTests;
import com.exiledradio.backportcore.selftest.structure.JigsawBlockTests;
import com.exiledradio.backportcore.selftest.structure.NetherTests;
import com.exiledradio.backportcore.selftest.structure.OverrideTests;
import com.exiledradio.backportcore.selftest.structure.RealPackTests;
import com.exiledradio.backportcore.selftest.structure.StructureExportTests;
import com.exiledradio.backportcore.selftest.structure.StructureOrderTests;
import com.exiledradio.backportcore.selftest.structure.StructureTests;
import com.exiledradio.backportcore.selftest.structure.TestBlockTests;
import com.exiledradio.backportcore.selftest.waterlog.BuiltinWaterTests;
import com.exiledradio.backportcore.selftest.waterlog.CalmWaterTests;
import com.exiledradio.backportcore.selftest.waterlog.DeepWaterTests;
import com.exiledradio.backportcore.selftest.waterlog.FluidReadTests;
import com.exiledradio.backportcore.selftest.waterlog.LiquidTests;
import com.exiledradio.backportcore.selftest.waterlog.VanillaWaterTests;
import com.exiledradio.backportcore.selftest.waterlog.WaterBenchTests;
import com.exiledradio.backportcore.selftest.waterlog.WaterRuleTests;
import com.exiledradio.backportcore.selftest.waterlog.WaterTests;
import com.exiledradio.backportcore.selftest.worldgen.BiomeLocateTests;
import com.exiledradio.backportcore.selftest.worldgen.BiomeWeightsTests;
import com.exiledradio.backportcore.selftest.worldgen.CaveWorldgenTests;
import com.exiledradio.backportcore.selftest.worldgen.ClimateTests;
import com.exiledradio.backportcore.selftest.worldgen.DataFeatureTests;
import com.exiledradio.backportcore.selftest.worldgen.FlatTests;
import com.exiledradio.backportcore.selftest.worldgen.LocateTests;
import com.exiledradio.backportcore.selftest.worldgen.PackWorldTests;
import com.exiledradio.backportcore.selftest.worldgen.PoiLocateTests;
import com.exiledradio.backportcore.selftest.worldgen.SnowTests;
import com.exiledradio.backportcore.selftest.worldgen.WorldGenSpawnTests;
import com.exiledradio.backportcore.waterlog.Waterlogging;

import net.minecraftforge.fml.common.Loader;

/**
 * Every self-test of the server, in the order the default run takes them. They share one world and one set of settings,
 * so the order is part of them. A new test goes before DATA_STRUCTURE_AUTHORS, which stays last in every run.
 * {@link SelfTestGroups} has the names to run some of them by.
 *
 * <p>Each row calls its test through a lambda: the class is then linked only when the test is scheduled. Fluidlogged
 * API's water tests cannot be linked without that mod.
 */
enum SelfTest {

    WATER(WaterTests.class, () -> WaterTests.schedule(), Water.FLUIDLOGGED_API),
    WATER_RULE(WaterRuleTests.class, () -> WaterRuleTests.schedule(), Water.FLUIDLOGGED_API),
    VANILLA_WATER(VanillaWaterTests.class, () -> VanillaWaterTests.schedule(), Water.FLUIDLOGGED_API),
    FLUID_READ(FluidReadTests.class, () -> FluidReadTests.schedule(), Water.FLUIDLOGGED_API),
    DEEP_WATER(DeepWaterTests.class, () -> DeepWaterTests.schedule(), Water.FLUIDLOGGED_API),
    BUILTIN_WATER(BuiltinWaterTests.class, () -> BuiltinWaterTests.schedule(), Water.OWN_WATER),
    LIQUID(LiquidTests.class, () -> LiquidTests.schedule(), Water.OWN_WATER),
    CALM_WATER(CalmWaterTests.class, () -> CalmWaterTests.schedule()),
    DUPLICATE(DuplicateTests.class, () -> DuplicateTests.schedule()),
    STRUCTURE(StructureTests.class, () -> StructureTests.schedule()),
    DATA_STRUCTURE(DataStructureTests.class, () -> DataStructureTests.schedule()),
    DATA_FEATURE(DataFeatureTests.class, () -> DataFeatureTests.schedule()),
    STRUCTURE_ORDER(StructureOrderTests.class, () -> StructureOrderTests.schedule()),
    WORLD_GEN_SPAWN(WorldGenSpawnTests.class, () -> WorldGenSpawnTests.schedule()),
    TAG(TagTests.class, () -> TagTests.schedule()),
    JIGSAW_BLOCK(JigsawBlockTests.class, () -> JigsawBlockTests.schedule()),
    TEST_BLOCK(TestBlockTests.class, () -> TestBlockTests.schedule()),
    STRUCTURE_EXPORT(StructureExportTests.class, () -> StructureExportTests.schedule()),
    DEBUG_STICK(DebugStickTests.class, () -> DebugStickTests.schedule()),
    GOAT(GoatTests.class, () -> GoatTests.schedule()),
    SHARED_BLOCKS(SharedBlocksTests.class, () -> SharedBlocksTests.schedule()),
    SNOW(SnowTests.class, () -> SnowTests.schedule()),
    PATCH(PatchTests.class, () -> PatchTests.schedule()),
    POSE(PoseTests.class, () -> PoseTests.schedule()),
    CRAWL(CrawlTests.class, () -> CrawlTests.schedule()),
    SWIM(SwimTests.class, () -> SwimTests.schedule()),
    MECHANICS(MechanicsTests.class, () -> MechanicsTests.schedule()),
    NETHER(NetherTests.class, () -> NetherTests.schedule()),
    LOCATE(LocateTests.class, () -> LocateTests.schedule()),
    FLAT(FlatTests.class, () -> FlatTests.schedule()),
    BIOME_LOCATE(BiomeLocateTests.class, () -> BiomeLocateTests.schedule()),
    POI_LOCATE(PoiLocateTests.class, () -> PoiLocateTests.schedule()),
    SETTINGS(SettingsTests.class, () -> SettingsTests.schedule()),
    BIOME_WEIGHTS(BiomeWeightsTests.class, () -> BiomeWeightsTests.schedule()),
    CLIMATE(ClimateTests.class, () -> ClimateTests.schedule()),
    RECIPE(RecipeTests.class, () -> RecipeTests.schedule()),
    GAME_EVENT(GameEventTests.class, () -> GameEventTests.schedule()),
    GAME_EVENT_SOURCE(GameEventSourceTests.class, () -> GameEventSourceTests.schedule()),
    PISTON(PistonTests.class, () -> PistonTests.schedule()),
    SLEEP(SleepTests.class, () -> SleepTests.schedule()),
    HOST_PACKET(HostPacketTests.class, () -> HostPacketTests.schedule()),
    BOAT_LEASH(BoatLeashTests.class, () -> BoatLeashTests.schedule()),
    PEARL(PearlTests.class, () -> PearlTests.schedule()),
    CLICK_ACTION(ClickActionTests.class, () -> ClickActionTests.schedule()),
    COMMAND(CommandTests.class, () -> CommandTests.schedule()),
    GAME_RULES(GameRulesTests.class, () -> GameRulesTests.schedule()),
    GAME_RULE_NAMES(GameRuleNamesTests.class, () -> GameRuleNamesTests.schedule()),
    SIMULATION(SimulationTests.class, () -> SimulationTests.schedule()),
    SUGGESTION(SuggestionTests.class, () -> SuggestionTests.schedule()),
    SMELTING_BOOK(SmeltingBookTests.class, () -> SmeltingBookTests.schedule()),
    OWNERSHIP(OwnershipTests.class, () -> OwnershipTests.schedule()),
    MENU_MUSIC(MenuMusicTests.class, () -> MenuMusicTests.schedule()),
    MENU_OPTIONS(MenuMusicTests.class, () -> MenuMusicTests.scheduleOptions()),
    VERSION_GATE(VersionGateTests.class, () -> VersionGateTests.schedule()),
    BACKPORT_HOOKS(BackportHooksTests.class, () -> BackportHooksTests.schedule()),
    CAVE_WORLDGEN(CaveWorldgenTests.class, () -> CaveWorldgenTests.schedule()),
    BOAT(BoatTests.class, () -> BoatTests.schedule()),
    TILE_ENTITY_ID(TileEntityIdTests.class, () -> TileEntityIdTests.schedule()),
    RIDE_EFFECTS(RideEffectsTests.class, () -> RideEffectsTests.schedule()),
    DYNAMIC_TREES(DynamicTreesTests.class, () -> DynamicTreesTests.schedule()),
    SUPPLIED(SuppliedTests.class, () -> SuppliedTests.schedule()),
    DETAILS(DetailsTests.class, () -> DetailsTests.schedule()),
    SUPPLIED_TILE(SuppliedTileTests.class, () -> SuppliedTileTests.schedule()),
    FREEZE(FreezeTests.class, () -> FreezeTests.schedule()),
    FEATURE(FeatureTests.class, () -> FeatureTests.schedule()),
    LOOT_MODIFIER(LootModifierTests.class, () -> LootModifierTests.schedule()),
    DATA_PACK(DataPackTests.class, () -> DataPackTests.schedule()),
    RECIPE_PACK(RecipePackTests.class, () -> RecipePackTests.schedule()),
    ADVANCEMENT_PACK(AdvancementPackTests.class, () -> AdvancementPackTests.schedule()),
    COMPONENT(ComponentTests.class, () -> ComponentTests.schedule()),
    REGISTRY_PACK(RegistryPackTests.class, () -> RegistryPackTests.schedule()),
    SONG(SongTests.class, () -> SongTests.schedule()),
    EQUIPPABLE(EquippableTests.class, () -> EquippableTests.schedule()),
    ENCHANTMENT_PACK(EnchantmentPackTests.class, () -> EnchantmentPackTests.schedule()),
    WORLD_PACK(WorldPackTests.class, () -> WorldPackTests.schedule()),
    NEW_WORLD_PACKS(NewWorldPacksTests.class, () -> NewWorldPacksTests.schedule()),
    EMULATED(EmulatedTests.class, () -> EmulatedTests.schedule()),
    FUNCTION(FunctionTests.class, () -> FunctionTests.schedule()),
    ADVANCEMENT_CRITERIA(AdvancementCriteriaTests.class, () -> AdvancementCriteriaTests.schedule()),
    PACK_ENTRIES(PackEntriesTests.class, () -> PackEntriesTests.schedule()),
    TRIM_MATERIAL(TrimMaterialTests.class, () -> TrimMaterialTests.schedule()),
    FUNCTION_SYNTAX(FunctionSyntaxTests.class, () -> FunctionSyntaxTests.schedule()),
    FUNCTION_FEEDBACK(FunctionFeedbackTests.class, () -> FunctionFeedbackTests.schedule()),
    MODERN_KEY(ModernKeyTests.class, () -> ModernKeyTests.schedule()),
    PLAY_SESSION(PlaySessionTests.class, () -> PlaySessionTests.schedule()),
    VEIN_MINER(VeinMinerTests.class, () -> VeinMinerTests.schedule()),
    POST_EFFECT(PostEffectTests.class, () -> PostEffectTests.schedule()),
    TOP_LEVEL_COMMAND(TopLevelCommandTests.class, () -> TopLevelCommandTests.schedule()),
    DATA_PACK_DUMP(DataPackTests.class, () -> DataPackTests.scheduleDump()),
    SHAPE(ShapeTests.class, () -> ShapeTests.schedule()),
    ATTRIBUTE(AttributeTests.class, () -> AttributeTests.schedule()),
    ATTACHMENT(AttachmentTests.class, () -> AttachmentTests.schedule()),
    PLAYERS_WITHOUT_CORE(JoinViewTests.class, () -> SelfTestRunner.then(1, "join", world -> JoinViewTests.run(world, SelfTestRunner::check))),
    LOOK_FEEL(LookFeelTests.class, () -> LookFeelTests.schedule()),
    LOOK113_TO115(Look113To115Tests.class, () -> Look113To115Tests.schedule()),
    LOOK116_TO118(Look116To118Tests.class, () -> Look116To118Tests.schedule()),
    LOOK121(Look121Tests.class, () -> Look121Tests.schedule()),
    LOOK119_TO120(Look119To120Tests.class, () -> Look119To120Tests.schedule()),
    START_SCREEN(StartScreenTests.class, () -> StartScreenTests.schedule()),
    LOOK_SWITCH(LookSwitchTests.class, () -> LookSwitchTests.schedule()),
    OLDER_BACKPORT(OlderBackportTests.class, () -> OlderBackportTests.schedule()),
    TEXTURE_LAYER(TextureLayerTests.class, () -> TextureLayerTests.schedule()),
    PRESENTATION(PresentationTests.class, () -> PresentationTests.schedule()),
    PRESENTATION_FINISH(PresentationTests.class, () -> PresentationTests.scheduleFinish()),
    DATA_STRUCTURE_AUTHORS(DataStructureTests.class, () -> DataStructureTests.scheduleAuthors()),

    // Only by group, each for the reason it gives.
    BUILTIN_WATER_RELOAD(BuiltinWaterTests.class, () -> BuiltinWaterTests.scheduleReload(),
            "checks what BUILTIN_WATER left in the world, so it needs that world and a second start"),
    WATER_BENCH(WaterBenchTests.class, () -> WaterBenchTests.schedule(),
            "measures time and memory"),
    OLDER_BACKPORT_JARS(OlderBackportTests.class, () -> OlderBackportTests.scheduleLegacy(),
            "needs backport jars from before Core 1.4.7 in eclipse/mods"),
    FLAT_WORLD(FlatTests.class, () -> FlatTests.scheduleFlat(),
            "needs a superflat world (tools/flat/selftest.sh)"),
    OVERRIDE(OverrideTests.class, () -> OverrideTests.schedule(),
            "its pack changes vanilla's structures, which the other tests check"),
    REAL_PACK(RealPackTests.class, () -> RealPackTests.schedule(),
            "needs real packs copied in by hand (tools/README.md)"),
    FUNCTION_PACK(FunctionPackTests.class, () -> FunctionPackTests.schedule(),
            "needs three real packs copied in by hand"),
    PACK_WORLD(PackWorldTests.class, () -> PackWorldTests.schedule(),
            "needs packs with dimensions in eclipse/world/datapacks");

    /** Which waterlogging a test needs. */
    private enum Water {
        ANY, FLUIDLOGGED_API, OWN_WATER
    }

    /** The class with the test's steps. */
    final Class<?> tests;
    /** Why the default run leaves it out, or null: it runs by default. */
    final String notByDefault;
    private final Runnable schedule;
    private final Water water;

    SelfTest(Class<?> tests, Runnable schedule) {
        this(tests, schedule, Water.ANY, null);
    }

    SelfTest(Class<?> tests, Runnable schedule, Water water) {
        this(tests, schedule, water, null);
    }

    SelfTest(Class<?> tests, Runnable schedule, String notByDefault) {
        this(tests, schedule, Water.ANY, notByDefault);
    }

    SelfTest(Class<?> tests, Runnable schedule, Water water, String notByDefault) {
        this.tests = tests;
        this.schedule = schedule;
        this.water = water;
        this.notByDefault = notByDefault;
    }

    /** Adds the test's steps to the runner's, or logs that this game has the other waterlogging. */
    void schedule() {
        boolean fluidlogged = Loader.isModLoaded(Waterlogging.FLUIDLOGGED_API);
        if (this.water == Water.FLUIDLOGGED_API && !fluidlogged) {
            BackportCore.LOGGER.info("SELFTEST skip {} (Fluidlogged API is not installed)", this);
        } else if (this.water == Water.OWN_WATER && fluidlogged) {
            BackportCore.LOGGER.info("SELFTEST skip {} (Fluidlogged API is installed)", this);
        } else {
            this.schedule.run();
        }
    }
}
