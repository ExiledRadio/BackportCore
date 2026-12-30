package com.exiledradio.backportcore.selftest;

import com.exiledradio.backportcore.selftest.block.OwnershipTests;
import com.exiledradio.backportcore.selftest.block.RecipeTests;
import com.exiledradio.backportcore.selftest.block.ShapeTests;
import com.exiledradio.backportcore.selftest.block.SuppliedTests;
import com.exiledradio.backportcore.selftest.block.SuppliedTileTests;
import com.exiledradio.backportcore.selftest.client.ClientAttributeShots;
import com.exiledradio.backportcore.selftest.client.ClientBackportPackTests;
import com.exiledradio.backportcore.selftest.client.ClientBackportSoundTests;
import com.exiledradio.backportcore.selftest.client.ClientHorseShots;
import com.exiledradio.backportcore.selftest.client.ClientJoinLoadingTests;
import com.exiledradio.backportcore.selftest.client.ClientLocateTests;
import com.exiledradio.backportcore.selftest.client.ClientLocatorTests;
import com.exiledradio.backportcore.selftest.client.ClientMenuShots;
import com.exiledradio.backportcore.selftest.client.ClientModernPackShots;
import com.exiledradio.backportcore.selftest.client.ClientMushroomTests;
import com.exiledradio.backportcore.selftest.client.ClientNetherrackShots;
import com.exiledradio.backportcore.selftest.client.ClientOptiFineTests;
import com.exiledradio.backportcore.selftest.client.ClientPackFxTests;
import com.exiledradio.backportcore.selftest.client.ClientPackResourcesTests;
import com.exiledradio.backportcore.selftest.client.ClientPackScreenShots;
import com.exiledradio.backportcore.selftest.client.ClientPanoramaShots;
import com.exiledradio.backportcore.selftest.client.ClientPresentationTests;
import com.exiledradio.backportcore.selftest.client.ClientRecipeBookTests;
import com.exiledradio.backportcore.selftest.client.ClientRedstoneShots;
import com.exiledradio.backportcore.selftest.client.ClientSettingsShots;
import com.exiledradio.backportcore.selftest.client.ClientShapeShots;
import com.exiledradio.backportcore.selftest.client.ClientStartupShots;
import com.exiledradio.backportcore.selftest.client.ClientSuppliedTests;
import com.exiledradio.backportcore.selftest.client.ClientSuppliedTileShots;
import com.exiledradio.backportcore.selftest.client.ClientTextureTests;
import com.exiledradio.backportcore.selftest.client.ClientVexShots;
import com.exiledradio.backportcore.selftest.client.ClientVideoShots;
import com.exiledradio.backportcore.selftest.client.ClientWaterPlaceTests;
import com.exiledradio.backportcore.selftest.client.ClientWaterShots;
import com.exiledradio.backportcore.selftest.client.HandsOff;
import com.exiledradio.backportcore.selftest.client.OptionsRowsShots;
import com.exiledradio.backportcore.selftest.command.FreezeTests;
import com.exiledradio.backportcore.selftest.datapack.ComponentTests;
import com.exiledradio.backportcore.selftest.datapack.NewWorldPacksTests;
import com.exiledradio.backportcore.selftest.datapack.RecipePackTests;
import com.exiledradio.backportcore.selftest.datapack.TagTests;
import com.exiledradio.backportcore.selftest.entity.AttachmentTests;
import com.exiledradio.backportcore.selftest.entity.CrawlTests;
import com.exiledradio.backportcore.selftest.entity.GoatTests;
import com.exiledradio.backportcore.selftest.entity.MechanicsTests;
import com.exiledradio.backportcore.selftest.entity.PoseTests;
import com.exiledradio.backportcore.selftest.presentation.PresentationTests;
import com.exiledradio.backportcore.selftest.presentation.SettingsTests;
import com.exiledradio.backportcore.selftest.structure.DataStructureTests;
import com.exiledradio.backportcore.selftest.structure.NetherTests;
import com.exiledradio.backportcore.selftest.structure.OverrideTests;
import com.exiledradio.backportcore.selftest.structure.StructureExportTests;
import com.exiledradio.backportcore.selftest.structure.StructureTests;
import com.exiledradio.backportcore.selftest.worldgen.BiomeLocateTests;
import com.exiledradio.backportcore.selftest.worldgen.BiomeWeightsTests;
import com.exiledradio.backportcore.selftest.worldgen.FlatTests;
import com.exiledradio.backportcore.selftest.worldgen.LocateTests;
import com.exiledradio.backportcore.selftest.worldgen.PoiLocateTests;
import com.exiledradio.backportcore.selftest.worldgen.SnowTests;
import com.exiledradio.backportcore.waterlog.Waterloggable;
import com.exiledradio.backportcore.waterlog.Waterlogging;

import net.minecraft.block.Block;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Headless tests of Backport Core, compiled in only by {@code gradlew runServer -Pselftest}. Runs
 * once the dedicated server has started, logs {@code SELFTEST DONE pass=N fail=M}, and stops the
 * server.
 */
@Mod(modid = SelfTestMod.MOD_ID, name = "Backport Core self-test", version = "1",
        dependencies = "required-after:backportcore", acceptableRemoteVersions = "*")
public final class SelfTestMod {

    static {
        // Forge wants to know before the first mod starts.
        net.minecraftforge.fluids.FluidRegistry.enableUniversalBucket();
    }

    public static final String MOD_ID = "backportcore_selftest";

    public SelfTestMod() {
        MinecraftForge.EVENT_BUS.register(this);
        // Asks for Core's goat as Caves & Cliffs and Wild Update do (GoatTests).
        GoatTests.request();
        if (FMLCommonHandler.instance().getSide().isClient() && com.exiledradio.backportcore.selftest.lookshots.ClientLookShots.active()) {
            // The look gallery shows only what a pack gets: none of the tests' dummy versions.
            com.exiledradio.backportcore.selftest.lookshots.ClientLookShots.register();
            return;
        }
        if (FMLCommonHandler.instance().getSide().isClient() && ClientRecipeBookTests.active()) {
            // The recipe book through a data pack change, on its own.
            ClientRecipeBookTests.register();
            return;
        }
        if (FMLCommonHandler.instance().getSide().isClient() && ClientHorseShots.active()) {
            // 1.14's horses in both looks, on their own (the tests' dummy versions would change the look).
            ClientHorseShots.register();
            return;
        }
        if (FMLCommonHandler.instance().getSide().isClient() && ClientAttributeShots.active()) {
            // Today's scale attribute drawn on mobs and the player, on its own.
            ClientAttributeShots.register();
            return;
        }
        if (FMLCommonHandler.instance().getSide().isClient() && ClientStartupShots.active()) {
            // The startup screen at one look, on its own.
            ClientStartupShots.register();
            return;
        }
        if (FMLCommonHandler.instance().getSide().isClient() && ClientSuppliedTileShots.active()) {
            // Core 1.6.0's supplied tile blocks, on their own.
            ClientSuppliedTileShots.register();
            return;
        }
        if (FMLCommonHandler.instance().getSide().isClient() && ClientModernPackShots.active()) {
            // Core 1.8.0's modern resource packs, on their own.
            ClientModernPackShots.register();
            return;
        }
        if (FMLCommonHandler.instance().getSide().isClient() && ClientPackResourcesTests.active()) {
            ClientPackResourcesTests.register();
            return;
        }
        if (FMLCommonHandler.instance().getSide().isClient() && ClientNetherrackShots.active()) {
            // Core 1.7.0's other mods' blocks on the modern netherrack, on their own.
            ClientNetherrackShots.register();
            return;
        }
        if (FMLCommonHandler.instance().getSide().isClient() && ClientRedstoneShots.active()) {
            // Repeaters, comparators and redstone torches, on their own.
            ClientRedstoneShots.register();
            return;
        }
        if (FMLCommonHandler.instance().getSide().isClient() && ClientWaterPlaceTests.active()) {
            // Core 1.9.0's water kept in the frame a player places or breaks a block, on its own.
            ClientWaterPlaceTests.register();
            return;
        }
        if (FMLCommonHandler.instance().getSide().isClient() && ClientShapeShots.active()) {
            // Core 1.6.0's multi-box outlines, on their own.
            ClientShapeShots.register();
            return;
        }
        if (FMLCommonHandler.instance().getSide().isClient() && ClientMushroomTests.active()) {
            // Core 1.7.0's mushroom blocks (P122), on their own.
            ClientMushroomTests.register();
            return;
        }
        if (FMLCommonHandler.instance().getSide().isClient() && ClientJoinLoadingTests.active()) {
            // The world-loading screen through the join, on its own.
            HandsOff.start();
            ClientJoinLoadingTests.register();
            return;
        }
        if (FMLCommonHandler.instance().getSide().isClient() && ClientVexShots.active()) {
            // 1.19.3's vexes in both looks, on their own.
            ClientVexShots.register();
            return;
        }
        if (FMLCommonHandler.instance().getSide().isClient() && ClientPackFxTests.active()) {
            // Real packs' songs, post effects and core shaders, on their own.
            ClientPackFxTests.register();
            return;
        }
        if (FMLCommonHandler.instance().getSide().isClient()
                && com.exiledradio.backportcore.smithing.client.jei.ClientSmithingJeiTests.active()) {
            // The Smithing category in JEI or HEI, with Trails & Tales and modded armor on the class path.
            com.exiledradio.backportcore.smithing.client.jei.ClientSmithingJeiTests.register();
            return;
        }
        PoseTests.register();
        CrawlTests.register();
        MechanicsTests.register();
        PresentationTests.register();
        SettingsTests.register();
        BiomeWeightsTests.register();
        if (FMLCommonHandler.instance().getSide().isClient()) {
            // 1.19.4's accessibility onboarding takes the first title screen: only the menu shots ask for it.
            OptionsRowsShots.onboardingWanted(ClientMenuShots.active());
            if (ClientBackportSoundTests.active()) {
                ClientBackportSoundTests.register();
            } else if (ClientBackportPackTests.active()) {
                ClientBackportPackTests.register();
            } else if (ClientPanoramaShots.active()) {
                ClientPanoramaShots.register();
            } else if (ClientLocatorTests.active()) {
                ClientLocatorTests.register();
            } else if (ClientWaterShots.active()) {
                ClientWaterShots.register();
            } else if (ClientSuppliedTests.active()) {
                ClientSuppliedTests.register();
            } else if (ClientOptiFineTests.active()) {
                ClientOptiFineTests.register();
            } else if (ClientPackScreenShots.active()) {
                ClientPackScreenShots.register();
            } else if (ClientMenuShots.active()) {
                ClientMenuShots.register();
            } else if (ClientVideoShots.active()) {
                ClientVideoShots.register();
            } else if (ClientSettingsShots.active()) {
                ClientSettingsShots.register();
            } else if (ClientTextureTests.version() != null) {
                ClientTextureTests.register();
            } else {
                ClientPresentationTests.register();
                ClientLocateTests.register();
            }
        }
    }

    @SubscribeEvent
    public void onBlocks(RegistryEvent.Register<Block> event) {
        TestBlocks.optional = new TestBlocks.Post("optional", Waterloggable.Need.OPTIONAL, true);
        TestBlocks.required = new TestBlocks.Post("required", Waterloggable.Need.REQUIRED, true);
        TestBlocks.dry = new TestBlocks.Post("dry", Waterloggable.Need.OPTIONAL, false);
        TestBlocks.plant = new TestBlocks.Post("plant", Waterloggable.Need.OPTIONAL, true, net.minecraft.block.material.Material.PLANTS);
        TestBlocks.legacy = new TestBlocks.Legacy();
        TestBlocks.slab = new TestBlocks.Slab.Half();
        TestBlocks.doubleSlab = new TestBlocks.Slab.Double();
        TestBlocks.dryStairs = new TestBlocks.Stairs("test_dry_stairs");
        TestBlocks.waterStairs = new TestBlocks.WaterStairs();
        TestBlocks.handDoor = new TestBlocks.HandDoor();
        TestBlocks.bin = new TestBlocks.Bin("test_bin");
        TestBlocks.lockedBin = new TestBlocks.Bin("test_locked_bin");
        event.getRegistry().register(TestFluid.create());
        event.getRegistry().register(TestFluid.createHardening());
        event.getRegistry().registerAll(TestBlocks.optional, TestBlocks.required, TestBlocks.dry, TestBlocks.plant, TestBlocks.legacy,
                TestBlocks.slab, TestBlocks.doubleSlab, TestBlocks.dryStairs, TestBlocks.waterStairs, TestBlocks.handDoor, TestBlocks.bin, TestBlocks.lockedBin);
        net.minecraftforge.fml.common.registry.GameRegistry.registerTileEntity(TestBlocks.BinTile.class,
                new net.minecraft.util.ResourceLocation(MOD_ID, "test_bin"));
        com.exiledradio.backportcore.mechanics.PistonRules.allowTileEntity(TestBlocks.bin);
        OwnershipTests.blocks(event.getRegistry());
        FreezeTests.blocks(event.getRegistry());
        ShapeTests.blocks(event.getRegistry());
    }

    @SubscribeEvent
    public void onItems(RegistryEvent.Register<net.minecraft.item.Item> event) {
        RecipeTests.items(event.getRegistry());
    }

    @SubscribeEvent
    public void onRecipes(RegistryEvent.Register<net.minecraft.item.crafting.IRecipe> event) {
        RecipeTests.recipes(event.getRegistry());
    }

    @SubscribeEvent
    public void onConfigChanged(net.minecraftforge.fml.client.event.ConfigChangedEvent.OnConfigChangedEvent event) {
        if (MOD_ID.equals(event.getModID())) {
            SettingsTests.changedEvents++;
        }
    }

    /** Before Core reads today's data files (load complete): the data-structure tests' drop-in packs. */
    @Mod.EventHandler
    public void preInit(net.minecraftforge.fml.common.event.FMLPreInitializationEvent event) {
        DataStructureTests.preInit();
        OverrideTests.preInit();
        NewWorldPacksTests.preInit();
        RecipePackTests.preInit();
        ComponentTests.preInit();
        TagTests.preInit();
        SuppliedTests.preInit();
        SuppliedTileTests.preInit();
        StructureExportTests.preInit();
        AttachmentTests.preInit();
        // Last: it takes a block off the list the others above add to.
        NewWorldPacksTests.unlistBlock();
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        Waterlogging.migrateStoredProperty(TestBlocks.legacy, TestBlocks.Legacy.WATERLOGGED);
        StructureTests.init();
        SnowTests.init();
        NetherTests.init();
        LocateTests.init();
        FlatTests.init();
        BiomeLocateTests.init();
        PoiLocateTests.init();
        NewWorldPacksTests.init();
    }

    @Mod.EventHandler
    public void started(FMLServerStartedEvent event) {
        // Only a dedicated server runs the tests (and stops itself after them); a dev client's world does not.
        if (FMLCommonHandler.instance().getSide().isServer()) {
            // The test server has no players: with a simulation distance only the spawn chunks would tick. The tests
            // that want one set it themselves (SimulationTests).
            com.exiledradio.backportcore.simulation.SimulationDistance.set(0);
            // Core's own crawling and short crouch (1.6.1) stay off, so the pose tests start from an idle engine;
            // SwimTests switches them on where it checks them.
            com.exiledradio.backportcore.CoreConfig.movement.crawling = false;
            com.exiledradio.backportcore.CoreConfig.movement.shortCrouch = false;
            MinecraftForge.EVENT_BUS.register(new SelfTestRunner());
        }
    }
}
