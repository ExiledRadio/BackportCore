package com.exiledradio.backportcore;

import com.exiledradio.backportcore.advancement.AdventuringTime;
import com.exiledradio.backportcore.advancement.AllEffects;
import com.exiledradio.backportcore.advancement.MonsterHunter;
import com.exiledradio.backportcore.advancement.PackAdvancements;
import com.exiledradio.backportcore.advancement.StoneAge;
import com.exiledradio.backportcore.asm.BloodmoonLightmapTransformer;
import com.exiledradio.backportcore.attachment.Attachments;
import com.exiledradio.backportcore.attribute.CoreAttributes;
import com.exiledradio.backportcore.attribute.client.AttributeClient;
import com.exiledradio.backportcore.block.JigsawNetwork;
import com.exiledradio.backportcore.block.TestBlocksNetwork;
import com.exiledradio.backportcore.boat.BoatNetwork;
import com.exiledradio.backportcore.boat.Boats;
import com.exiledradio.backportcore.boat.ItemWoodBoat;
import com.exiledradio.backportcore.boat.client.BoatLeashRender;
import com.exiledradio.backportcore.boat.client.ChestBoatKey;
import com.exiledradio.backportcore.boat.client.RenderWoodBoat;
import com.exiledradio.backportcore.client.ModernTextures;
import com.exiledradio.backportcore.block.client.WallModels;
import com.exiledradio.backportcore.client.SpawnEggModels;
import com.exiledradio.backportcore.client.modernpacks.ModernModels;
import com.exiledradio.backportcore.client.modernpacks.ModernNamesPack;
import com.exiledradio.backportcore.client.modernpacks.ModernPacks;
import com.exiledradio.backportcore.client.modernpacks.PackSounds;
import com.exiledradio.backportcore.command.ModernCommands;
import com.exiledradio.backportcore.command.SeedCommand;
import com.exiledradio.backportcore.command.swing.Swings;
import com.exiledradio.backportcore.command.swing.client.ClientSwings;
import com.exiledradio.backportcore.command.tick.TickEvents;
import com.exiledradio.backportcore.command.tick.TickNetwork;
import com.exiledradio.backportcore.command.tick.client.ClientTicks;
import com.exiledradio.backportcore.compat.DelightOres;
import com.exiledradio.backportcore.compat.DynamicTrees;
import com.exiledradio.backportcore.compat.ProjectEValues;
import com.exiledradio.backportcore.compat.client.ItemMyHold;
import com.exiledradio.backportcore.compat.dregora.DregoraWorlds;
import com.exiledradio.backportcore.config.BiomeWeightsImport;
import com.exiledradio.backportcore.config.ConfigImport;
import com.exiledradio.backportcore.config.ConfigSync;
import com.exiledradio.backportcore.creative.client.CreativeTabsClient;
import com.exiledradio.backportcore.creative.client.SpawnerPick;
import com.exiledradio.backportcore.datapack.DatapackCommand;
import com.exiledradio.backportcore.datapack.PackFolders;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.WorldEntries;
import com.exiledradio.backportcore.datapack.WorldPackSync;
import com.exiledradio.backportcore.datapack.WorldPacks;
import com.exiledradio.backportcore.datapack.client.PackBannerPatterns;
import com.exiledradio.backportcore.datapack.dump.DumpCommand;
import com.exiledradio.backportcore.datapack.registry.DataRegistries;
import com.exiledradio.backportcore.datapack.registry.RegistrySync;
import com.exiledradio.backportcore.duplicate.DuplicateBlocks;
import com.exiledradio.backportcore.duplicate.QuarkPairs;
import com.exiledradio.backportcore.emulated.EmulatedContent;
import com.exiledradio.backportcore.emulated.client.EmulatedClient;
import com.exiledradio.backportcore.emulated.dialog.DialogCommand;
import com.exiledradio.backportcore.emulated.dialog.Dialogs;
import com.exiledradio.backportcore.enchantment.ModernEnchantments;
import com.exiledradio.backportcore.entity.GolemFight;
import com.exiledradio.backportcore.entity.GolemStep;
import com.exiledradio.backportcore.entity.HangingRules;
import com.exiledradio.backportcore.entity.LeadSync;
import com.exiledradio.backportcore.freeze.FreezeEvents;
import com.exiledradio.backportcore.freeze.FreezeNetwork;
import com.exiledradio.backportcore.freeze.client.FreezeClient;
import com.exiledradio.backportcore.gameevent.AvoidVibrationTrigger;
import com.exiledradio.backportcore.gameevent.GameEventEmitters;
import com.exiledradio.backportcore.gameevent.GameEventNetwork;
import com.exiledradio.backportcore.gameevent.GameEvents;
import com.exiledradio.backportcore.gameevent.client.VibrationClient;
import com.exiledradio.backportcore.gamerules.GameRulesNetwork;
import com.exiledradio.backportcore.gamerules.NewWorldDifficulty;
import com.exiledradio.backportcore.gamerules.NewWorldRules;
import com.exiledradio.backportcore.gametest.GameTestTicker;
import com.exiledradio.backportcore.goat.Goats;
import com.exiledradio.backportcore.goat.client.GoatClient;
import com.exiledradio.backportcore.horse.client.HorseLook;
import com.exiledradio.backportcore.hud.HudCompat;
import com.exiledradio.backportcore.join.ClientViews;
import com.exiledradio.backportcore.light.LateLight;
import com.exiledradio.backportcore.light.LightEngine;
import com.exiledradio.backportcore.light.LightUpdates;
import com.exiledradio.backportcore.light.client.LightEngineClient;
import com.exiledradio.backportcore.light.client.LightUpdatesClient;
import com.exiledradio.backportcore.locate.LocateCommand;
import com.exiledradio.backportcore.locate.VanillaLocate;
import com.exiledradio.backportcore.locator.LocatorBar;
import com.exiledradio.backportcore.loot.LootModifiers;
import com.exiledradio.backportcore.map.client.MapIconRenderer;
import com.exiledradio.backportcore.mcfunction.BiomeNetwork;
import com.exiledradio.backportcore.mcfunction.ModernFunctions;
import com.exiledradio.backportcore.mcfunction.ModernStats;
import com.exiledradio.backportcore.mcfunction.client.BiomeClient;
import com.exiledradio.backportcore.mcfunction.client.ModernKeysClient;
import com.exiledradio.backportcore.mcfunction.client.PostEffectsClient;
import com.exiledradio.backportcore.mcfunction.entity.client.InteractionClient;
import com.exiledradio.backportcore.mcfunction.text.ModernKeys;
import com.exiledradio.backportcore.mechanics.CancelUse;
import com.exiledradio.backportcore.mechanics.CreativeEating;
import com.exiledradio.backportcore.mechanics.FirstEntityId;
import com.exiledradio.backportcore.mechanics.HorseFeeding;
import com.exiledradio.backportcore.mechanics.Jukeboxes;
import com.exiledradio.backportcore.mechanics.QuitHang;
import com.exiledradio.backportcore.mechanics.client.JukeboxClient;
import com.exiledradio.backportcore.migrate.FutureMcCommand;
import com.exiledradio.backportcore.ownership.CopyRemapping;
import com.exiledradio.backportcore.pearl.EnderPearls;
import com.exiledradio.backportcore.pose.CoreMoves;
import com.exiledradio.backportcore.pose.PoseEvents;
import com.exiledradio.backportcore.pose.PoseNetwork;
import com.exiledradio.backportcore.pose.Swimming;
import com.exiledradio.backportcore.pose.client.PoseClient;
import com.exiledradio.backportcore.pose.client.SwimmingClient;
import com.exiledradio.backportcore.presentation.CommandUsageNetwork;
import com.exiledradio.backportcore.presentation.CopyToClipboard;
import com.exiledradio.backportcore.presentation.JoinShield;
import com.exiledradio.backportcore.presentation.PingNetwork;
import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.presentation.SpawnProgress;
import com.exiledradio.backportcore.presentation.VersionedDefaults;
import com.exiledradio.backportcore.presentation.client.HighContrastPack;
import com.exiledradio.backportcore.presentation.client.PresentationClient;
import com.exiledradio.backportcore.presentation.client.VanillaAssetPack;
import com.exiledradio.backportcore.presentation.versions.CoreLooks;
import com.exiledradio.backportcore.presentation.versions.client.Look115Client;
import com.exiledradio.backportcore.recipe.MachineRecipes;
import com.exiledradio.backportcore.recipe.PackRecipes;
import com.exiledradio.backportcore.recipe.RecipeOrder;
import com.exiledradio.backportcore.recipe.RecipeUnlocks;
import com.exiledradio.backportcore.recipe.book.SmeltingBooks;
import com.exiledradio.backportcore.recipe.book.client.BookTwins;
import com.exiledradio.backportcore.recipe.book.client.ClientBooks;
import com.exiledradio.backportcore.seedcheck.OverworldDump;
import com.exiledradio.backportcore.settings.BackportSettings;
import com.exiledradio.backportcore.settings.SettingsNetwork;
import com.exiledradio.backportcore.settings.client.SettingsClient;
import com.exiledradio.backportcore.shape.client.ShapeOutlines;
import com.exiledradio.backportcore.shared.SharedBlocks;
import com.exiledradio.backportcore.simulation.HeldTicks;
import com.exiledradio.backportcore.simulation.SimulationDistance;
import com.exiledradio.backportcore.smithing.client.ArmorTrimsClient;
import com.exiledradio.backportcore.sound.client.MojangAssets;
import com.exiledradio.backportcore.spacing.StructureSpacing;
import com.exiledradio.backportcore.spacing.WorldGenerators;
import com.exiledradio.backportcore.speleothem.Speleothems;
import com.exiledradio.backportcore.speleothem.client.SpeleothemClient;
import com.exiledradio.backportcore.structure.DataStructures;
import com.exiledradio.backportcore.structure.JigsawPiece;
import com.exiledradio.backportcore.structure.ModernBlockScan;
import com.exiledradio.backportcore.structure.StructureCommand;
import com.exiledradio.backportcore.supply.SuppliedBlocks;
import com.exiledradio.backportcore.supply.tile.SuppliedTiles;
import com.exiledradio.backportcore.tag.PackTagOres;
import com.exiledradio.backportcore.tag.ReloadCommand;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.backportcore.terrain.RtgBiomes;
import com.exiledradio.backportcore.tweak.TweaksCommand;
import com.exiledradio.backportcore.util.CrashCheck;
import com.exiledradio.backportcore.util.IdUsage;
import com.exiledradio.backportcore.util.MissingModsCheck;
import com.exiledradio.backportcore.util.PatchCheck;
import com.exiledradio.backportcore.util.VanillaReplacements;
import com.exiledradio.backportcore.util.VanillaTileEntityIds;
import com.exiledradio.backportcore.util.WorldGenCheck;
import com.exiledradio.backportcore.vex.client.VexLook;
import com.exiledradio.backportcore.waterlog.Waterlogging;
import com.exiledradio.backportcore.waterlog.builtin.client.WaterDebugLine;
import com.exiledradio.backportcore.waterlog.builtin.client.WaterRender;
import com.exiledradio.backportcore.worldgen.DeferredPlacement;
import com.exiledradio.backportcore.worldgen.FlatGenerators;
import com.exiledradio.backportcore.worldgen.ModernWorldgen;
import com.exiledradio.backportcore.worldgen.UndergroundBiomes;
import com.exiledradio.backportcore.worldgen.client.FlatPresetsClient;
import com.exiledradio.backportcore.worldgen.client.UndergroundBiomesClient;
import com.exiledradio.backportcore.worldgen.pack.host.PackWorlds;
import com.exiledradio.backportcore.worldgen.pack.host.client.PackLooks;
import com.exiledradio.backportcore.worn.AnimalGear;
import com.exiledradio.backportcore.worn.EquipSounds;
import com.exiledradio.backportcore.worn.Equippables;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.gen.structure.MapGenStructureIO;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLConstructionEvent;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLLoadCompleteEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerAboutToStartEvent;
import net.minecraftforge.fml.common.event.FMLServerStartedEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppedEvent;
import net.minecraftforge.fml.common.event.FMLServerStoppingEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Backport Core's mod class: starts every part of the library, in the phases FML calls. What the parts are is in
 * {@code docs/API.md} and in each package's own description.
 *
 * <ul>
 *   <li>Constructor: the crash report section, and settings taken over from other mods' files, before this mod's own
 *       settings are read for the first time.</li>
 *   <li>{@link #construct}: Core's own version looks and, on a client, its resource packs, before FML loads the
 *       resources.</li>
 *   <li>{@link #preInit}: blocks, network channels, event handlers and renderers.</li>
 *   <li>{@link #init}: creative tabs, natural spawns, and the names worlds save structures under. Every block is
 *       registered by now.</li>
 *   <li>{@link #postInit}: recipes, ore names and generators, other mods' included.</li>
 *   <li>{@link #loadComplete}: data packs' structures, tags and registries, the settings screen, and the checks that
 *       write "Backport check:" lines. Every mod has loaded.</li>
 *   <li>{@link #serverAboutToStart} to {@link #serverStopped}: the world's own data packs, the commands and the function
 *       engine, for a dedicated server and for each singleplayer world.</li>
 * </ul>
 *
 * <p>Client code runs only behind a check of the side, and no field or method signature here names a client class: a
 * dedicated server has none of them, and Java looks a class up only when the call that needs it runs.
 *
 * <p>No other mod is required. Fluidlogged API and every other mod are reached by name, behind a
 * {@code Loader.isModLoaded} check. The patches 1.12.2 needs are in {@code asm} ({@code docs/PATCHES.md}); no Mixin.
 */
@Mod(
        modid = BackportCore.MOD_ID,
        name = BackportCore.MOD_NAME,
        version = BackportCore.VERSION,
        acceptedMinecraftVersions = "[1.12.2]",
        // Newer releases, read by Forge's update check and Backport Core's settings screen.
        updateJSON = "https://raw.githubusercontent.com/ExiledRadio/BackportCore/main/updates/backportcore.json",
        // Optional: this only loads Fluidlogged API first when it is installed. It does the waterlogging then, on both
        // sides; without it Core's own does (waterlog/).
        dependencies = "after:fluidlogged_api@[3.3.3,)",
        // A client without the library, or with an older one, can join a server that has it. It gets no poses, and never
        // swims by Core's own switch (only clients with 1.6.0 or later are told of it).
        acceptableRemoteVersions = "*"
)
public final class BackportCore {

    public static final String MOD_ID = "backportcore";
    public static final String MOD_NAME = "Backport Core";
    public static final String VERSION = "@VERSION@";

    public static final Logger LOGGER = LogManager.getLogger(MOD_NAME);

    /**
     * FML builds this before it reads this mod's config for the first time, which is the one moment
     * an older mod's setting can become this one's default (see {@link ConfigImport}).
     */
    public BackportCore() {
        // First, for crashes while mods load. Not in the coremod's injectData: FMLCommonHandler loads EventBus, too
        // early for mixins on it.
        CrashCheck.register();
        ConfigImport.importOnce();
        ConfigImport.keepSoundsOff();
        BiomeWeightsImport.run();
    }

    @Mod.EventHandler
    public void construct(FMLConstructionEvent event) {
        // Before any backport registers its own looks, and before the first resource load.
        CoreLooks.register();
        if (event.getSide().isClient()) {
            // After Bloodmoon's own transformer, which is registered by now (on Cleanroom, see the class).
            BloodmoonLightmapTransformer.register();
            installResourcePacks();
        }
    }

    /** Client only, and before FML's one resource load ahead of pre-init. */
    private static void installResourcePacks() {
        ModernTextures.install();
        ModernPacks.install();
        VanillaAssetPack.install();
        MojangAssets.install();
        ModernNamesPack.install();
        PackBannerPatterns.install();
        Look115Client.start();
        HighContrastPack.install();
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        boolean client = event.getSide().isClient();
        prepareContent();
        registerMovement();
        if (client) {
            registerRenderers();
        }
        registerMobsAndEquipment();
        registerPackSync();
        registerNewWorldChoices();
        registerGameEvents();
        registerAttributes(client);
        registerNetworks();
        registerLight();
        registerPlayEvents();
        registerWorldRules();
        registerBoatsAndJukeboxes();
        if (client) {
            startClient();
        }
    }

    /** What data packs, other mods and the backports share: recipes, enchantments, functions and blocks. */
    private static void prepareContent() {
        MinecraftForge.EVENT_BUS.register(new PackRecipes());
        PackAdvancements.preInit();
        ModernEnchantments.preInit();
        ModernFunctions.preInit();
        // Its handler has to run after every mod's lowest-priority block registration (SuppliedBlocks.Late).
        SuppliedBlocks.subscribeLate();
        DregoraWorlds.preInit();
        MinecraftForge.EVENT_BUS.register(new ConfigSync());
        SharedBlocks.preInit();
        MinecraftForge.EVENT_BUS.register(new MissingModsCheck());
    }

    /** Poses, swimming and freezing, the data kept on entities, tiles, chunks and worlds, and pointed dripstone. */
    private static void registerMovement() {
        PoseNetwork.init();
        Swimming.init();
        CoreMoves.init();
        FreezeNetwork.init();
        Attachments.init();
        Speleothems.preInit();
    }

    /** Client only: renderers and models, which 1.12.2 takes in pre-init. */
    private static void registerRenderers() {
        SpeleothemClient.preInit();
        EmulatedClient.preInit();
        InteractionClient.preInit();
        HorseLook.preInit();
        VexLook.preInit();
        ShapeOutlines.register();
        GoatClient.preInit();
        PackLooks.preInit();
        BiomeClient.init();
    }

    private static void registerMobsAndEquipment() {
        MinecraftForge.EVENT_BUS.register(new FreezeEvents());
        MinecraftForge.EVENT_BUS.register(new GolemStep());
        MinecraftForge.EVENT_BUS.register(new GolemFight());
        MinecraftForge.EVENT_BUS.register(new HangingRules());
        MinecraftForge.EVENT_BUS.register(new LeadSync());
        MinecraftForge.EVENT_BUS.register(new Equippables());
        MinecraftForge.EVENT_BUS.register(new EquipSounds());
        AnimalGear.init();
    }

    /** Settings, and what a world's data packs add, sent to clients. */
    private static void registerPackSync() {
        SettingsNetwork.init();
        CommandUsageNetwork.init();
        GameRulesNetwork.init();
        WorldPackSync.init();
        WorldEntries.init();
        PackWorlds.init();
        ClientViews.init();
        ModernEnchantments.initSync();
        RegistrySync.init();
        PackTagOres.init();
        MachineRecipes.init();
        Dialogs.init();
    }

    private static void registerNewWorldChoices() {
        MinecraftForge.EVENT_BUS.register(new NewWorldRules());
        MinecraftForge.EVENT_BUS.register(new NewWorldDifficulty());
        SmeltingBooks.init();
    }

    /** Game events and vibrations, and the two parts of world generation that write past a chunk's own bounds. */
    private static void registerGameEvents() {
        GameEventNetwork.init();
        UndergroundBiomes.init();
        MinecraftForge.EVENT_BUS.register(new UndergroundBiomes.Events());
        MinecraftForge.EVENT_BUS.register(new DeferredPlacement.Events());
        // The highest weight: after every other mod's generator.
        GameRegistry.registerWorldGenerator(new DeferredPlacement.Generator(), Integer.MAX_VALUE);
        AvoidVibrationTrigger.register();
        MinecraftForge.EVENT_BUS.register(new GameEvents.Events());
        MinecraftForge.EVENT_BUS.register(new PoseEvents());
    }

    private static void registerAttributes(boolean client) {
        CoreAttributes.preInit();
        if (client) {
            AttributeClient.preInit();
        }
        MinecraftForge.EVENT_BUS.register(new CreativeEating());
        MinecraftForge.EVENT_BUS.register(new HorseFeeding());
        AdventuringTime.register();
    }

    private static void registerNetworks() {
        PingNetwork.init();
        LocatorBar.init();
        CancelUse.init();
        TickNetwork.init();
        BiomeNetwork.init();
        JigsawNetwork.init();
        TestBlocksNetwork.init();
        GameTestTicker.init();
    }

    private static void registerLight() {
        LightUpdates.init();
        MinecraftForge.EVENT_BUS.register(new LightUpdates.Events());
        MinecraftForge.EVENT_BUS.register(new LateLight.Events());
        LightEngine.init();
        MinecraftForge.EVENT_BUS.register(new LightEngine.Events());
    }

    /** Handlers for a running game: /swing and /tick, advancements, joining, recipes and loot. */
    private static void registerPlayEvents() {
        Swings.init();
        MinecraftForge.EVENT_BUS.register(new TickEvents());
        MinecraftForge.EVENT_BUS.register(new AdventuringTime.Events());
        MinecraftForge.EVENT_BUS.register(new AllEffects.Events());
        MinecraftForge.EVENT_BUS.register(new MonsterHunter.Events());
        MinecraftForge.EVENT_BUS.register(new StoneAge.Events());
        MinecraftForge.EVENT_BUS.register(new SpawnProgress.Events());
        MinecraftForge.EVENT_BUS.register(new JoinShield.Events());
        MinecraftForge.EVENT_BUS.register(new SimulationDistance.Events());
        MinecraftForge.EVENT_BUS.register(new HeldTicks.Events());
        MinecraftForge.EVENT_BUS.register(new RecipeUnlocks.Events());
        MinecraftForge.EVENT_BUS.register(new DelightOres.Events());
        LootModifiers.init();
        MinecraftForge.EVENT_BUS.register(new CopyRemapping());
    }

    /** Waterlogging, world generation and the blocks several mods add. */
    private static void registerWorldRules() {
        // Its handlers are registered here, never from inside a registry event (see WaterlogMigration).
        Waterlogging.init();
        ModernWorldgen.init();
        FlatGenerators.init();
        QuarkPairs.preInit();
        DynamicTrees.preInit();
        // Every block name the structure files would place, before the block registry event.
        ModernBlockScan.scan();
    }

    private static void registerBoatsAndJukeboxes() {
        Boats.registerFixes();
        BoatNetwork.init();
        CopyToClipboard.init();
        Jukeboxes.init();
        // Using a boat places an entity, which vibrations hear.
        GameEventEmitters.addEntityPlacer(stack -> stack.getItem() instanceof ItemWoodBoat);
    }

    /** Client only: drawing, screens, keys and the client's side of each network channel. */
    private static void startClient() {
        RenderWoodBoat.register();
        ChestBoatKey.init();
        BoatLeashRender.init();
        if (Waterlogging.isBuiltIn()) {
            WaterRender.init();
        }
        if (Waterlogging.isAvailable()) {
            MinecraftForge.EVENT_BUS.register(new WaterDebugLine());
        }
        PoseClient.init();
        SwimmingClient.init();
        FreezeClient.init();
        MapIconRenderer.init();
        PresentationClient.init();
        UndergroundBiomesClient.init();
        FlatPresetsClient.init();
        SettingsClient.init();
        ClientBooks.init();
        VibrationClient.init();
        LightUpdatesClient.init();
        LightEngineClient.init();
        ArmorTrimsClient.init();
        SpawnEggModels.init();
        WallModels.init();
        ClientTicks.init();
        ClientSwings.init();
        PostEffectsClient.init();
        JukeboxClient.init();
        PackSounds.init();
        SpawnerPick.init();
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        // Every mod's blocks are registered, and none has been listed in a creative tab yet.
        DuplicateBlocks.hideFromCreative();
        Goats.init();
        DregoraWorlds.init();
        if (event.getSide().isClient()) {
            PresentationClient.initLate();
            CreativeTabsClient.install();
            ItemMyHold.init();
        }
        registerStructureNames();
    }

    /** The names worlds save structures under, and the ones /locate finds 1.12.2's own by. */
    private static void registerStructureNames() {
        MapGenStructureIO.registerStructureComponent(JigsawPiece.class, "BCJigsaw");
        DataStructures.registerSaveNames();
        VanillaLocate.register();
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        Swimming.postInit();
        DregoraWorlds.postInit();
        // Recipes another mod added after the recipe registry event.
        DuplicateBlocks.removeLateRecipes();
        // Data packs' item tags go into the Ore Dictionary before pack smelting reads ore names.
        PackTagOres.postInit();
        PackRecipes.postInit();
        DuplicateBlocks.removeGenerators();
        // Before Realistic Terrain Generation locks its list of biomes at load complete.
        RtgBiomes.postInit();
        ProjectEValues.postInit();
    }

    @Mod.EventHandler
    public void loadComplete(FMLLoadCompleteEvent event) {
        boolean client = event.getSide().isClient();
        BackportSettings.build();
        checkInstallation();
        // Each of these reads the drop-in packs through: their folders are read once for all.
        PackFolders.<RuntimeException>once(BackportCore::loadPackData);
        // The translation keys of today's names, which packs write in text.
        if (client) {
            ModernKeysClient.loadComplete();
        } else {
            ModernKeys.apply();
        }
        ModernBlockScan.report();
        SuppliedTiles.renames();
        if (Boolean.getBoolean("backportcore.suppliedcheck")) {
            SuppliedBlocks.checkLayouts();
        }
        if (client) {
            finishClient();
        }
    }

    /** The "Backport check:" lines of the log (docs/TROUBLESHOOTING.md). */
    private static void checkInstallation() {
        VanillaTileEntityIds.check("at load complete");
        IdUsage.check();
        VanillaReplacements.check();
        PatchCheck.check();
    }

    private static void loadPackData() {
        // After every backport registered the structures it generates itself.
        DataStructures.load();
        // After every mod registered its world generators.
        StructureSpacing.load();
        // Each tag is worked out once here, so a missing entry is in the log now.
        Tags.loadComplete();
        // Before the client's armor trim atlas (finishClient), which draws the trims read here.
        DataRegistries.load();
        // After the tags, which enchantments name.
        ModernEnchantments.load(false);
    }

    /** Client only: the backports' text and textures, now that every mod has added its own. */
    private static void finishClient() {
        PresentationClient.loadComplete();
        CreativeTabsClient.loadComplete();
        ArmorTrimsClient.loadComplete();
        HorseLook.loadComplete();
        VexLook.loadComplete();
        ModernModels.install();
        MinecraftForge.EVENT_BUS.register(new BookTwins());
        HudCompat.log();
    }

    /** Before the world is loaded, on integrated and dedicated servers alike. */
    @Mod.EventHandler
    public void serverAboutToStart(FMLServerAboutToStartEvent event) {
        // The world-loading screen's grid records the spawn area from here.
        SpawnProgress.start();
        RecipeOrder.reset();
        // ProjectE works out its values when the server starts, so smithing and stonecutter recipes go in before.
        ProjectEValues.tableRecipes();
        // Both a second time: some mods register tile entities late, and some classes are patched only by now.
        VanillaTileEntityIds.check("as the server starts");
        PatchCheck.check();
        // For generators a mod registered late.
        WorldGenerators.apply();
        // Before the world's first chunks.
        WorldPacks.serverAboutToStart(event.getServer());
        FirstEntityId.skipZero();
        // Before the scoreboard loads.
        ModernStats.serverAboutToStart();
        SimulationDistance.serverAboutToStart(event.getServer());
        // A client applies them at its title screen; a dedicated server has none, so here.
        if (event.getSide().isServer()) {
            VersionedDefaults.apply(Presentation.installed(), null);
        }
    }

    /**
     * The commands, between the data they answer about. A command with the name of one of 1.12.2's replaces it.
     * ModernFunctions comes last, since its {@code /reload} calls the one registered before it (ReloadCommand).
     */
    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new FutureMcCommand());
        // Again, with this world's packs.
        ModernEnchantments.load(true);
        RecipeUnlocks.serverStarting();
        registerCommands(event);
        // The registries only a server reads (trades, damage types), with this world's packs.
        DataRegistries.reloadServer();
        registerPackCommands(event);
        ModernCommands.serverStarting(event);
        WorldPacks.serverStarting(event.getServer());
        if (EmulatedContent.active()) {
            event.registerServerCommand(new DialogCommand());
        }
        // The function engine itself starts in serverStarted, once every mod's commands exist.
        ModernFunctions.serverStarting(event);
    }

    private static void registerCommands(FMLServerStartingEvent event) {
        event.registerServerCommand(new LocateCommand());
        event.registerServerCommand(new SeedCommand());
        event.registerServerCommand(new TweaksCommand());
        event.registerServerCommand(new StructureCommand());
        event.registerServerCommand(new ReloadCommand());
    }

    private static void registerPackCommands(FMLServerStartingEvent event) {
        event.registerServerCommand(new DumpCommand());
        if (PackRepository.active()) {
            event.registerServerCommand(new DatapackCommand());
        }
    }

    /** Also starts {@code -Dbackportcore.seeddump=<folder>}: the overworld's seed-parity dump (a dev tool). */
    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        ProjectEValues.serverStarted();
        // With nothing prepared (1.21.9), a singleplayer world goes on to the chunks around the joining player.
        SpawnProgress.finish(!event.getSide().isServer());
        DregoraWorlds.serverStarted();
        WorldGenCheck.check();
        CrashCheck.selfTest();
        // Every mod's commands exist by now, which the packs' functions call.
        ModernFunctions.serverStarted(server);
        WorldPacks.serverStarted();
        OverworldDump.serverStarted(server);
    }

    @Mod.EventHandler
    public void serverStopping(FMLServerStoppingEvent event) {
        // Before the server saves its players: online players' ender pearls go into their data.
        EnderPearls.serverStopping();
    }

    @Mod.EventHandler
    public void serverStopped(FMLServerStoppedEvent event) {
        ModernCommands.serverStopped();
        WorldPacks.serverStopped();
        ModernFunctions.serverStopped();
        PackRepository.reload();
        ModernEnchantments.load(false);
        SpawnProgress.stop();
        // Last: the client may be waiting for this server.
        QuitHang.serverStopped(FMLCommonHandler.instance().getMinecraftServerInstance());
    }
}
