package com.exiledradio.backportcore.selftest;

import com.exiledradio.backportcore.BackportCore;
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

    static int pass;
    static int fail;

    private static final List<Scheduled> STEPS = new ArrayList<Scheduled>();
    private int tick;
    private int next;
    private int lastRun;
    private boolean done;

    interface Step {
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
    static void again() {
        again = true;
    }

    /** Adds a step that runs {@code delay} ticks after the one before it. */
    static void then(int delay, String name, Step step) {
        STEPS.add(new Scheduled(delay, name, step));
    }

    static boolean check(String name, boolean ok, Object detail) {
        if (ok) {
            pass++;
            BackportCore.LOGGER.info("SELFTEST PASS {} ({})", name, detail);
        } else {
            fail(name, detail);
        }
        return ok;
    }

    static boolean check(String name, boolean ok) {
        return check(name, ok, "");
    }

    static void fail(String name, Object detail) {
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

    SelfTestRunner() {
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
                    case "requests": RequestTests.schedule(); TtRequestTests.schedule(); GdRequestTests.schedule(); GdWorldgenTests.schedule(); break;
                    case "look113": CoreLook113To115Tests.schedule(); break;
                    case "lookfeel": LookFeelTests.schedule(); Look116118Tests.schedule(); Look119120Tests.schedule(); Look121Tests.schedule(); StartScreenTests.schedule(); break;
                    case "looksettings": LookSwitchTests.schedule(); break;
                    case "corefeel": CoreFeelTests.schedule(); break;
                    case "legacyjars": CoreFeelTests.scheduleLegacy(); break;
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
                    case "datapacks": DataPackTests.schedule(); RecipePackTests.schedule(); AdvancementPackTests.schedule(); ComponentTests.schedule(); SongTests.schedule(); EquippableTests.schedule(); EnchantmentPackTests.schedule(); WorldPackTests.schedule(); EmulatedTests.schedule(); FunctionTests.schedule(); PlaytestAdvancementTests.schedule(); PlaytestRegistryFixTests.schedule(); PlaytestFixTests.schedule(); PlaytestChatTests.schedule(); VeinMinerTests.schedule(); PostEffectTests.schedule(); TrimMaterialTests.schedule(); break;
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
                    case "playtestregistries": PlaytestRegistryFixTests.schedule(); break;
                    case "trimmaterials": TrimMaterialTests.schedule(); break;
                    case "overrides": OverrideTests.schedule(); break;
                    case "realpacks": RealPackTests.schedule(); break;
                    case "functions": FunctionTests.schedule(); PlaytestFixTests.schedule(); PlaytestChatTests.schedule(); VeinMinerTests.schedule(); PostEffectTests.schedule(); TopLevelCommandTests.schedule(); break;
                    case "toplevel": TopLevelCommandTests.schedule(); break;
                    case "playtestfixes": PlaytestFixTests.schedule(); PlaytestChatTests.schedule(); ModernKeyTests.schedule(); break;
                    case "modernkeys": ModernKeyTests.schedule(); break;
                    case "playreport": PlayReportTests.schedule(); break;
                    case "veinminer": VeinMinerTests.schedule(); break;
                    case "posteffect": PostEffectTests.schedule(); break;
                    case "functionpacks": FunctionPackTests.schedule(); break;
                    case "playtestadvancements": PlaytestAdvancementTests.schedule(); break;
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
        RequestTests.schedule();
        RequestTests.schedulePresentation();
        TtRequestTests.schedule();
        GdRequestTests.schedule();
        GdWorldgenTests.schedule();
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
        PlaytestAdvancementTests.schedule();
        PlaytestRegistryFixTests.schedule();
        TrimMaterialTests.schedule();
        PlaytestFixTests.schedule();
        PlaytestChatTests.schedule();
        ModernKeyTests.schedule();
        PlayReportTests.schedule();
        VeinMinerTests.schedule();
        PostEffectTests.schedule();
        TopLevelCommandTests.schedule();
        DataPackTests.scheduleDump();
        ShapeTests.schedule();
        AttributeTests.schedule();
        AttachmentTests.schedule();
        scheduleJoin();
        LookFeelTests.schedule();
        CoreLook113To115Tests.schedule();
        Look116118Tests.schedule();
        Look121Tests.schedule();
        Look119120Tests.schedule();
        StartScreenTests.schedule();
        LookSwitchTests.schedule();
        CoreFeelTests.schedule();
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
