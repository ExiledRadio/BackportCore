package com.exiledradio.backportcore.selftest;

import com.exiledradio.backportcore.BackportCore;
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

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Runs the steps tick by tick, then stops the server. */
public final class SelfTestRunner {

    public static int pass;
    public static int fail;

    private static final List<Scheduled> STEPS = new ArrayList<Scheduled>();
    private int tick;
    private int next;
    private int lastRun;
    private boolean done;

    public interface Step {
        void run(WorldServer world) throws Exception;
    }

    private static final class Scheduled {
        final int delay;
        final String name;
        final Step body;

        Scheduled(int delay, String name, Step body) {
            this.delay = delay;
            this.name = name;
            this.body = body;
        }
    }

    private static boolean again;

    /** Called in a step: it runs once more next tick, before the steps after it. */
    public static void again() {
        again = true;
    }

    /** Adds a step that runs {@code delay} ticks after the one before it. */
    public static void then(int delay, String name, Step step) {
        STEPS.add(new Scheduled(delay, name, step));
    }

    public static boolean check(String name, boolean ok, Object detail) {
        if (ok) {
            pass++;
            BackportCore.LOGGER.info("SELFTEST PASS {} ({})", name, detail);
        } else {
            fail(name, detail);
        }
        return ok;
    }

    public static boolean check(String name, boolean ok) {
        return check(name, ok, "");
    }

    public static void fail(String name, Object detail) {
        fail++;
        BackportCore.LOGGER.error("SELFTEST FAIL {} ({})", name, detail);
    }

    /** WaterTests, WaterRuleTests, VanillaWaterTests and DeepWaterTests import Fluidlogged API classes. */
    static boolean fluidloggedApi() {
        return Loader.isModLoaded(Waterlogging.FLUIDLOGGED_API);
    }

    /**
     * Schedules Fluidlogged API's waterlogging tests, or skips them if it is not installed.
     *
     * @param water the {@code water} group: {@link WaterTests}, {@link WaterRuleTests}, {@link VanillaWaterTests}
     * @param deep  the {@code deepwater} group: {@link DeepWaterTests}
     */
    static void scheduleFluidloggedWater(boolean water, boolean deep) {
        if (!fluidloggedApi()) {
            BackportCore.LOGGER.info("SELFTEST skip Fluidlogged API water tests (Fluidlogged API is not installed)");
            return;
        }
        if (water) {
            WaterTests.schedule();
            WaterRuleTests.schedule();
            VanillaWaterTests.schedule();
        }
        if (deep) {
            FluidReadTests.schedule();
            DeepWaterTests.schedule();
        }
    }

    /** Schedules Core's built-in waterlogging tests, or skips them if Fluidlogged API is installed. */
    static void scheduleBuiltinWater() {
        if (fluidloggedApi()) {
            BackportCore.LOGGER.info("SELFTEST skip built-in water tests (Fluidlogged API is installed)");
            return;
        }
        BuiltinWaterTests.schedule();
    }

    /** Players without Core (join/): its tests are in that package. */
    private static void scheduleJoin() {
        then(1, "join", world -> com.exiledradio.backportcore.join.JoinViewTests.run(world, SelfTestRunner::check));
    }

    public SelfTestRunner() {
        STEPS.clear();
        // -Dbackportcore.selftest.only=deepwater,patches runs only those groups (an extended-world run with another
        // mod installed checks what that world changes, not the whole suite).
        String only = System.getProperty("backportcore.selftest.only", "");
        if (!only.isEmpty()) {
            for (String group : only.split(",")) {
                switch (group.trim()) {
                    case "deepwater": scheduleFluidloggedWater(false, true); break;
                    case "water": scheduleFluidloggedWater(true, false); break;
                    case "patches": PatchTests.schedule(); break;
                    case "builtinwater": scheduleBuiltinWater(); break;
                    case "builtinwaterreload": BuiltinWaterTests.scheduleReload(); break;
                    case "calmwater": CalmWaterTests.schedule(); break;
                    case "waterbench": WaterBenchTests.schedule(); break;
                    case "poses": PoseTests.schedule(); CrawlTests.schedule(); SwimTests.schedule(); MechanicsTests.schedule(); break;
                    case "swim": PoseTests.schedule(); CrawlTests.schedule(); SwimTests.schedule(); break;
                    case "requests": OwnershipTests.schedule(); VersionGateTests.schedule(); BackportHooksTests.schedule(); CaveWorldgenTests.schedule(); break;
                    case "look113": Look113To115Tests.schedule(); break;
                    case "lookfeel": LookFeelTests.schedule(); Look116To118Tests.schedule(); Look119To120Tests.schedule(); Look121Tests.schedule(); StartScreenTests.schedule(); break;
                    case "looksettings": LookSwitchTests.schedule(); break;
                    case "corefeel": OlderBackportTests.schedule(); break;
                    case "legacyjars": OlderBackportTests.scheduleLegacy(); break;
                    case "textures": TextureLayerTests.schedule(); break;
                    case "flat": FlatTests.scheduleFlat(); break;
                    case "suggest": SuggestionTests.schedule(); SmeltingBookTests.schedule(); break;
                    case "gameevents": GameEventTests.schedule(); GameEventSourceTests.schedule(); PistonTests.schedule(); break;
                    case "sleep": SleepTests.schedule(); break;
                    case "packets": HostPacketTests.schedule(); break;
                    case "boatleash": BoatLeashTests.schedule(); break;
                    case "pearls": PearlTests.schedule(); break;
                    case "snow": SnowTests.schedule(); break;
                    case "commands": CommandTests.schedule(); ClickActionTests.schedule(); TopLevelCommandTests.schedule(); break;
                    case "gamerules": GameRulesTests.schedule(); GameRuleNamesTests.schedule(); break;
                    case "boats": BoatTests.schedule(); break;
                    case "teids": TileEntityIdTests.schedule(); break;
                    case "poi": PoiLocateTests.schedule(); break;
                    case "locatebiome": BiomeLocateTests.schedule(); break;
                    case "simulation": SimulationTests.schedule(); break;
                    case "datastructures": DataStructureTests.schedule(); DataFeatureTests.schedule(); StructureOrderTests.schedule(); break;
                    case "worldgenspawn": WorldGenSpawnTests.schedule(); break;
                    case "mechanics": MechanicsTests.schedule(); break;
                    case "tags": TagTests.schedule(); break;
                    case "jigsaw": JigsawBlockTests.schedule(); break;
                    case "testblocks": TestBlockTests.schedule(); break;
                    case "structexport": StructureExportTests.schedule(); break;
                    case "details": DetailsTests.schedule(); break;
                    case "debugstick": DebugStickTests.schedule(); break;
                    case "goat": GoatTests.schedule(); break;
                    case "shared": SharedBlocksTests.schedule(); break;
                    case "dynamictrees": DynamicTreesTests.schedule(); break;
                    case "supplied": SuppliedTests.schedule(); SuppliedTileTests.schedule(); break;
                    case "suppliedtiles": SuppliedTileTests.schedule(); break;
                    case "freeze": FreezeTests.schedule(); break;
                    case "biomeweights": BiomeWeightsTests.schedule(); break;
                    case "climate": ClimateTests.schedule(); break;
                    case "rideeffects": RideEffectsTests.schedule(); break;
                    case "features": FeatureTests.schedule(); break;
                    case "lootmods": LootModifierTests.schedule(); break;
                    case "datapacks": DataPackTests.schedule(); RecipePackTests.schedule(); AdvancementPackTests.schedule(); ComponentTests.schedule(); SongTests.schedule(); EquippableTests.schedule(); EnchantmentPackTests.schedule(); WorldPackTests.schedule(); EmulatedTests.schedule(); FunctionTests.schedule(); AdvancementCriteriaTests.schedule(); PackEntriesTests.schedule(); FunctionSyntaxTests.schedule(); FunctionFeedbackTests.schedule(); VeinMinerTests.schedule(); PostEffectTests.schedule(); TrimMaterialTests.schedule(); break;
                    case "components": ComponentTests.schedule(); break;
                    case "enchantments": EnchantmentPackTests.schedule(); break;
                    case "packscreen": NewWorldPacksTests.schedule(); break;
                    case "join": scheduleJoin(); break;
                    case "hold": break; // packscreen's: waits for a client
                    case "worldpacks": WorldPackTests.schedule(); break;
                    case "emulated": EmulatedTests.schedule(); break;
                    case "dump": DataPackTests.scheduleDump(); break;
                    case "registries": RegistryPackTests.schedule(); break;
                    case "songs": SongTests.schedule(); break;
                    case "equippable": EquippableTests.schedule(); break;
                    case "playtestregistries": PackEntriesTests.schedule(); break;
                    case "trimmaterials": TrimMaterialTests.schedule(); break;
                    case "overrides": OverrideTests.schedule(); break;
                    case "realpacks": RealPackTests.schedule(); break;
                    case "functions": FunctionTests.schedule(); FunctionSyntaxTests.schedule(); FunctionFeedbackTests.schedule(); VeinMinerTests.schedule(); PostEffectTests.schedule(); TopLevelCommandTests.schedule(); break;
                    case "toplevel": TopLevelCommandTests.schedule(); break;
                    case "playtestfixes": FunctionSyntaxTests.schedule(); FunctionFeedbackTests.schedule(); ModernKeyTests.schedule(); break;
                    case "modernkeys": ModernKeyTests.schedule(); break;
                    case "playreport": PlaySessionTests.schedule(); break;
                    case "veinminer": VeinMinerTests.schedule(); break;
                    case "posteffect": PostEffectTests.schedule(); break;
                    case "functionpacks": FunctionPackTests.schedule(); break;
                    case "playtestadvancements": AdvancementCriteriaTests.schedule(); break;
                    case "packworlds": PackWorldTests.schedule(); break;
                    case "shapes": ShapeTests.schedule(); break;
                    case "attributes": AttributeTests.schedule(); break;
                    case "attachments": AttachmentTests.schedule(); break;
                    default: fail("unknown self-test group", group); break;
                }
            }
            if (Arrays.asList(only.split("\\s*,\\s*")).contains("datastructures")) {
                DataStructureTests.scheduleAuthors();
            }
            return;
        }
        scheduleFluidloggedWater(true, true);
        scheduleBuiltinWater();
        CalmWaterTests.schedule();
        DuplicateTests.schedule();
        StructureTests.schedule();
        DataStructureTests.schedule();
        DataFeatureTests.schedule();
        StructureOrderTests.schedule();
        WorldGenSpawnTests.schedule();
        TagTests.schedule();
        JigsawBlockTests.schedule();
        TestBlockTests.schedule();
        StructureExportTests.schedule();
        DebugStickTests.schedule();
        GoatTests.schedule();
        SharedBlocksTests.schedule();
        SnowTests.schedule();
        PatchTests.schedule();
        PoseTests.schedule();
        CrawlTests.schedule();
        SwimTests.schedule();
        MechanicsTests.schedule();
        NetherTests.schedule();
        LocateTests.schedule();
        FlatTests.schedule();
        BiomeLocateTests.schedule();
        PoiLocateTests.schedule();
        SettingsTests.schedule();
        BiomeWeightsTests.schedule();
        ClimateTests.schedule();
        RecipeTests.schedule();
        GameEventTests.schedule();
        GameEventSourceTests.schedule();
        PistonTests.schedule();
        SleepTests.schedule();
        HostPacketTests.schedule();
        BoatLeashTests.schedule();
        PearlTests.schedule();
        ClickActionTests.schedule();
        CommandTests.schedule();
        GameRulesTests.schedule();
        GameRuleNamesTests.schedule();
        SimulationTests.schedule();
        SuggestionTests.schedule();
        SmeltingBookTests.schedule();
        OwnershipTests.schedule();
        OwnershipTests.schedulePresentation();
        VersionGateTests.schedule();
        BackportHooksTests.schedule();
        CaveWorldgenTests.schedule();
        BoatTests.schedule();
        TileEntityIdTests.schedule();
        RideEffectsTests.schedule();
        DynamicTreesTests.schedule();
        SuppliedTests.schedule();
        DetailsTests.schedule();
        SuppliedTileTests.schedule();
        FreezeTests.schedule();
        FeatureTests.schedule();
        LootModifierTests.schedule();
        DataPackTests.schedule();
        RecipePackTests.schedule();
        AdvancementPackTests.schedule();
        ComponentTests.schedule();
        RegistryPackTests.schedule();
        SongTests.schedule();
        EquippableTests.schedule();
        EnchantmentPackTests.schedule();
        WorldPackTests.schedule();
        NewWorldPacksTests.schedule();
        EmulatedTests.schedule();
        FunctionTests.schedule();
        AdvancementCriteriaTests.schedule();
        PackEntriesTests.schedule();
        TrimMaterialTests.schedule();
        FunctionSyntaxTests.schedule();
        FunctionFeedbackTests.schedule();
        ModernKeyTests.schedule();
        PlaySessionTests.schedule();
        VeinMinerTests.schedule();
        PostEffectTests.schedule();
        TopLevelCommandTests.schedule();
        DataPackTests.scheduleDump();
        ShapeTests.schedule();
        AttributeTests.schedule();
        AttachmentTests.schedule();
        scheduleJoin();
        LookFeelTests.schedule();
        Look113To115Tests.schedule();
        Look116To118Tests.schedule();
        Look121Tests.schedule();
        Look119To120Tests.schedule();
        StartScreenTests.schedule();
        LookSwitchTests.schedule();
        OlderBackportTests.schedule();
        TextureLayerTests.schedule();
        PresentationTests.schedule();
        PresentationTests.scheduleFinish();
        DataStructureTests.scheduleAuthors();
    }

    private boolean repeating;

    @SubscribeEvent
    public void onTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || this.done) {
            return;
        }
        this.tick++;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world = server.getWorld(0);
        while (this.next < STEPS.size() && this.tick >= this.lastRun + (this.repeating ? 1 : STEPS.get(this.next).delay)) {
            Scheduled step = STEPS.get(this.next++);
            this.lastRun = this.tick;
            again = false;
            try {
                step.body.run(world);
            } catch (Throwable t) {
                again = false;
                fail("step " + step.name + " threw", t.toString());
                BackportCore.LOGGER.error("SELFTEST step {} threw", step.name, t);
            }
            this.repeating = again;
            if (again) {
                this.next--;
                break;
            }
        }
        if (this.next >= STEPS.size()) {
            this.done = true;
            BackportCore.LOGGER.info("SELFTEST DONE pass={} fail={}", pass, fail);
            server.initiateShutdown();
        }
    }
}
