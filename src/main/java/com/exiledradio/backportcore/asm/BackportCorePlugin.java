package com.exiledradio.backportcore.asm;

import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;

import javax.annotation.Nullable;
import java.util.Map;

/**
 * Backport Core's own small coremod: the bytecode patches the family's vanilla parity needs where 1.12.2
 * has no hook. One transformer per subject, each patch documented in {@code docs/PATCHES.md}. No MixinBooter.
 *
 * <p>Every patch only adds a call into the library's hook classes ({@code pose.MovementHooks},
 * {@code pose.client.ClientHooks}, {@code presentation.client.PresentationHooks}, {@code worldgen.WorldgenHooks} and
 * others), which do exactly what vanilla 1.12.2 did until a backport turns the matching rules on. A transformer that
 * does not find the exact shape it expects changes nothing and logs a warning; it never half-patches a method.
 *
 * <p>Named in the jar's manifest ({@code FMLCorePlugin}, with {@code FMLCorePluginContainsFMLMod}); in the
 * dev environment by {@code -Dfml.coreMods.load} for this repository's own runs, and found on the
 * classpath through the dev jar's manifest in the backports' runs. Sorted after Fluidlogged API's
 * transformers (its index is 1401), so these see the methods as Fluidlogged API leaves them; none of the
 * patched call sites is one Fluidlogged API changes.
 */
@IFMLLoadingPlugin.Name("Backport Core")
@IFMLLoadingPlugin.MCVersion("1.12.2")
@IFMLLoadingPlugin.TransformerExclusions("com.exiledradio.backportcore.asm.")
@IFMLLoadingPlugin.SortingIndex(1500)
public final class BackportCorePlugin implements IFMLLoadingPlugin {

    public BackportCorePlugin() {
        // P127: before any coremod queues its mixin configs.
        LightTakeover.early();
    }

    /**
     * Every transformer, in the order FML runs them. A class that several of them patch gets the changes in this order.
     * Four pairs give another result the other way around, and their comments say why: Equippables before CoreShaders,
     * CoreShaders before CloudDistance, VillageBiome before StructureGate, EyeHeight before Attributes. No other pair
     * does on the classes of Minecraft and Forge, so a new one goes where its subject is.
     */
    static final String[] TRANSFORMERS = {
            // Swimming, crawling and the camera
            WaterTravelTransformer.class.getName(),
            PlayerSprintTransformer.class.getName(),
            BipedAnglesTransformer.class.getName(),
            PlayerRotationsTransformer.class.getName(),
            CameraHeightTransformer.class.getName(),

            // What resource packs draw: post effects, item models, equipment, core shaders
            PostEffectsTransformer.class.getName(),
            ItemModelsTransformer.class.getName(),
            EquippablesTransformer.class.getName(),
            // After Equippables: armor a pack draws in place of vanilla's is then between CoreShaders.begin and end as well.
            CoreShadersTransformer.class.getName(),

            // The third person camera, the title screen and the F3 keys
            CameraTerrainTransformer.class.getName(),
            TitlePanoramaTransformer.class.getName(),
            DebugKeysTransformer.class.getName(),

            // Biomes of strongholds, villages and the biome layers
            BiomeSearchTransformer.class.getName(),
            // Before StructureGate, which moves the body of canSpawnStructureAtCoords out of the method P9 looks in.
            VillageBiomeTransformer.class.getName(),
            BiomeNeighborsTransformer.class.getName(),

            // Screens, chat, sky color and the profiler, each as its version draws it
            WidgetLooksTransformer.class.getName(),
            ChatTransformer.class.getName(),
            SkyColorTransformer.class.getName(),
            InventoryEffectsTransformer.class.getName(),
            SubtitleBoxTransformer.class.getName(),
            ProfilerPieTransformer.class.getName(),

            // Chunk rebuilds near the camera
            ChunkRebuildsTransformer.class.getName(),

            // Waterlogging: Fluidlogged API's when it is installed, else Core's own
            WaterloggableTransformer.class.getName(),
            BuiltinWaterTransformer.class.getName(),
            KeptLiquidTransformer.class.getName(),
            ExtendedFluidStatesTransformer.class.getName(),
            FluidDisplaceTransformer.class.getName(),
            FluidReadsTransformer.class.getName(),

            // Other mods: Quark, Open Terrain Generator, Ice and Fire
            QuarkCandlesTransformer.class.getName(),
            OtgWorldTypeTransformer.class.getName(),
            SeaSerpentWaterTransformer.class.getName(),

            // Menus, clouds, weather and the title screen
            MenuFramerateTransformer.class.getName(),
            SlotHighlightTransformer.class.getName(),
            InventoryPreviewTransformer.class.getName(),
            SunriseTransformer.class.getName(),
            CloudTimeTransformer.class.getName(),
            // After CoreShaders: both start renderClouds, and P26 has to come first there, since it may draw the clouds itself
            // and return before CoreShaders.begin.
            CloudDistanceTransformer.class.getName(),
            WeatherRadiusTransformer.class.getName(),
            ChunkFadeTransformer.class.getName(),
            TerrainFogTransformer.class.getName(),
            SkySeaPlaneTransformer.class.getName(),
            TitleLogoTransformer.class.getName(),
            StartScreenTransformer.class.getName(),
            StartTickTransformer.class.getName(),
            DebugBindsTransformer.class.getName(),
            MenuBackgroundTransformer.class.getName(),
            NarratorHotkeyTransformer.class.getName(),

            // Eye height, maps and torches.
            // Before Attributes, which scales the eye height P33 has worked out.
            EyeHeightTransformer.class.getName(),
            MapIconTransformer.class.getName(),
            PaneTorchTransformer.class.getName(),
            WallShapeTransformer.class.getName(),

            // Mob spawning
            SpawnListSwitchTransformer.class.getName(),
            GroundSpawnTransformer.class.getName(),
            WorldGenSpawnRoomTransformer.class.getName(),
            SpawnPrecheckTransformer.class.getName(),

            // /tick, jukeboxes, the window and biome colors
            TickCommandTransformer.class.getName(),
            JukeboxSignalTransformer.class.getName(),
            FullscreenTransformer.class.getName(),
            BiomeColorTransformer.class.getName(),
            BiomeBlendTransformer.class.getName(),
            SmoothWaterTransformer.class.getName(),

            // OptiFine, and maps and mod logos
            OptiFineBiomeBlendTransformer.class.getName(),
            OptiFinePacksTransformer.class.getName(),
            MapFacingTransformer.class.getName(),
            ModListLogoTransformer.class.getName(),

            // Simulation distance, and what data packs add: worlds, loot tables, advancements, recipes
            SimulationDistanceTransformer.class.getName(),
            TickListGuardTransformer.class.getName(),
            PackWorldsTransformer.class.getName(),
            PackLootTablesTransformer.class.getName(),
            EntitySearchTransformer.class.getName(),
            CreatorModTransformer.class.getName(),
            PackAdvancementsTransformer.class.getName(),
            AdvancementVisibilityTransformer.class.getName(),
            RecipeOrderTransformer.class.getName(),
            WorldRecipeBookTransformer.class.getName(),

            // Creative tabs, notifications, quitting and sound
            CreativeTabsTransformer.class.getName(),
            NotificationTimeTransformer.class.getName(),
            QuitShortcutsTransformer.class.getName(),
            SoundDeviceTransformer.class.getName(),
            UnopenedSoundTransformer.class.getName(),

            // Other mods: JourneyMap and Mo' Bends
            JourneyMapMarkersTransformer.class.getName(),
            JourneyMapFacesTransformer.class.getName(),
            MoBendsPosesTransformer.class.getName(),

            // The lightmap, recipe toasts and the chunk build queue
            LightmapTransformer.class.getName(),
            RecipeToastTransformer.class.getName(),
            RenderChunkMoveTransformer.class.getName(),
            ChunkSearchTransformer.class.getName(),
            OptiFineQueueTransformer.class.getName(),

            // Accessibility and video options: portal wobble, entity distance, damage tilt, glint; and pick block
            PortalWobbleTransformer.class.getName(),
            EntityDistanceTransformer.class.getName(),
            DamageTiltTransformer.class.getName(),
            GlintTransformer.class.getName(),
            PickBlockTransformer.class.getName(),

            // Sounds, teleports, packets and gliding
            SilentSoundsTransformer.class.getName(),
            RelativeTeleportTransformer.class.getName(),
            InsideBlocksTransformer.class.getName(),
            HostPacketTransformer.class.getName(),
            ElytraLookUpTransformer.class.getName(),

            // Game rules and mechanics: vibrations, biome ids, pistons, sleeping
            GameEventSourcesTransformer.class.getName(),
            WideBiomesTransformer.class.getName(),
            PistonTransformer.class.getName(),
            SleepTransformer.class.getName(),

            // Cursor shapes, crash reports, and names and files of saved things
            CursorShapesTransformer.class.getName(),
            CrashReportTransformer.class.getName(),
            GameRuleNamesTransformer.class.getName(),
            TileIdsTransformer.class.getName(),
            StructureSaveTransformer.class.getName(),

            // World loading, arrows, attributes and spawn eggs
            WorldLoadWaitTransformer.class.getName(),
            ArrowShapesTransformer.class.getName(),
            // After EyeHeight (see there).
            AttributesTransformer.class.getName(),
            SpawnEggAliasTransformer.class.getName(),

            // Held items, texture edges, water tint and the block atlas
            ItemMyHoldTransformer.class.getName(),
            TextureEdgeTransformer.class.getName(),
            WaterTintTransformer.class.getName(),
            AtlasPaddingTransformer.class.getName(),

            // Registration
            SubscriberOrderTransformer.class.getName(),
            ItemBlockTransformer.class.getName(),
            EnumValuesTransformer.class.getName(),

            // Light
            LightEngineTransformer.class.getName(),
            PhosphorOffTransformer.class.getName(),
            LightShapesTransformer.class.getName(),

            // Other mods' features, tab completion, skins, block particles
            FeatureGateTransformer.class.getName(),
            TabCompleteTransformer.class.getName(),
            DefaultSkinTransformer.class.getName(),
            FbpPlaceLightTransformer.class.getName(),

            // Effects, attaching to blocks, enchantments, structures
            InfiniteEffectsTransformer.class.getName(),
            AttachToFullBlocksTransformer.class.getName(),
            EnchantmentsTransformer.class.getName(),
            // After VillageBiome (see there).
            StructureGateTransformer.class.getName(),

            // Scores and statistics
            ScoreDrawTransformer.class.getName(),
            ScoreNamesTransformer.class.getName(),
            ModernStatsTransformer.class.getName(),

            // Mobs: paths through water and doors, golems; and still water
            WaterFloorPathTransformer.class.getName(),
            CalmWaterTransformer.class.getName(),
            GolemFightTransformer.class.getName(),
            DoorPathTransformer.class.getName(),

            // Criteria, thrown projectiles, item frames and switched-off advancements
            NativeTriggersTransformer.class.getName(),
            ThrowableTransformer.class.getName(),
            ItemFrameTransformer.class.getName(),
            OffAdvancementsTransformer.class.getName(),

            // Joining without Core, and sound levels
            JoinWithoutCoreTransformer.class.getName(),
            SoundLevelsTransformer.class.getName(),

            // The other backports' own classes
            SafeWeakMapsTransformer.class.getName(),
    };

    @Override
    public String[] getASMTransformerClass() {
        return TRANSFORMERS.clone();
    }

    @Nullable
    @Override
    public String getModContainerClass() {
        return null;
    }

    @Nullable
    @Override
    public String getSetupClass() {
        return null;
    }

    @Override
    public void injectData(Map<String, Object> data) {
        // Nothing here touches FMLCommonHandler: its class makes Forge's EventBus, and loading EventBus before mixins
        // are prepared breaks mods with a mixin on it (Aqua Acrobatics: "MixinTargetAlreadyLoadedException", the
        // game never starts). The crash report section is registered in the mod's constructor.
        // P65B on Cleanroom: after every transformer, Bloodmoon's included (EntityRenderer loads before mods are built).
        BloodmoonLightmapTransformer.registerEarly();
    }

    @Nullable
    @Override
    public String getAccessTransformerClass() {
        return null;
    }
}
