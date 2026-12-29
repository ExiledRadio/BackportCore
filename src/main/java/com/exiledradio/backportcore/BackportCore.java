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
 * Backport Core - the code and assets the update backports share.
 *
 * <p>Its own blocks are only today's jigsaw block ({@code block.CoreBlocks}); its entities are the family's boats.
 * What it holds (see {@code docs/API.md}):
 * <ul>
 * <li>{@code client.ModernTextures} - vanilla's textures as the newest installed backport's version has them, and the switch back to
 * 1.12.2's look ({@code textures.modernTextures}).</li>
 * <li>{@code duplicate.DuplicateBlocks} - hiding one half of each block pair two mods both add.</li>
 * <li>{@code migrate} - turning another mod's blocks and items into the backports' own, in a world
 * that still has that mod or one it has been taken out of. Each backport adds its own pairs.</li>
 * <li>{@code ownership.BlockOwnership} - which backport owns each shared block.</li>
 * <li>{@code smithing.SmithingUpgrades} - the netherite-style upgrades a smithing table reads.</li>
 * <li>{@code trade.TradeRegistry} - villager and wandering trader trades other mods add.</li>
 * <li>{@code terrain} - where the ground will be, before a chunk exists, on vanilla, superflat and
 * modded terrain: for laying out structures ahead of generation.</li>
 * <li>{@code structure} - today's structure files read into 1.12.2 blocks, structures scattered the
 * way today's game scatters them, and finding the nearest of a kind.</li>
 * <li>{@code waterlog} - 1.13's waterlogging for the family's blocks, through Fluidlogged API when it is installed.</li>
 * <li>{@code pose} - 1.14's player poses: the swimming pose and crawling, their hitbox and eyes, sent to
 * other players and drawn; and the movement hooks a backport's swimming rules use.</li>
 * <li>{@code worldgen} - seed parity: the structure placement table each backport fills with its version's
 * numbers (newest wins), and the overworld rules 1.13 and later share (biome search, hills seeding, 1.15's
 * biome zoom, temples on four grids).</li>
 * <li>{@code creative} - the backports' blocks and items in vanilla's creative tabs, each next to its vanilla
 * neighbor.</li>
 * <li>{@code presentation} - each version's look and feel (panorama, world-loading screen, options screens,
 * splashes, menu music, F3 keys, fog), following the newest installed backport.</li>
 * </ul>
 *
 * <p>Its own small coremod ({@code asm}, every patch in {@code docs/PATCHES.md}) gives the pose engine the
 * hooks 1.12.2 lacks; each patch does exactly what vanilla does until a backport turns its rules on. No
 * Mixin. It requires no other mod. Waterlogging is built in (waterlog/builtin); Fluidlogged API, when installed,
 * gives the blocks their water instead; it and every other mod are reached by name, behind a {@code Loader.isModLoaded} check.
 */
@Mod(
        modid = BackportCore.MOD_ID,
        name = BackportCore.MOD_NAME,
        version = BackportCore.VERSION,
        acceptedMinecraftVersions = "[1.12.2]",
        // Waterlogging is Fluidlogged API's, on both sides, when it is installed, and Core's own otherwise (see
        // waterlog/). Optional: this only orders it first. Never bundled.
        // Newer releases, read by Forge's update check and Backport Core's settings screen.
        updateJSON = "https://raw.githubusercontent.com/ExiledRadio/BackportCore/main/updates/backportcore.json",
        dependencies = "after:fluidlogged_api@[3.3.3,)",
        // Its pose channel carries poses, and Core's swimming switch only to clients with 1.6.0 or later; a player
        // whose client lacks the library never swims by Core's own switch. Such a client can join a server with it.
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
        // The "Backport Core" section of crash reports (util/CrashCheck, with patch P93), for crashes while mods load.
        // Not in the coremod's injectData: FMLCommonHandler loads EventBus, too early for mixins on it.
        CrashCheck.register();
        ConfigImport.importOnce();
        ConfigImport.keepSoundsOff();
        // The backports' own biomes.weights lists into Core's one list (1.6.0), once per backport.
        BiomeWeightsImport.run();
    }

    /**
     * The texture packs go in before FML's one resource load ahead of pre-init - see ModernTextures.
     * The call names no client type, so a dedicated server never loads that class.
     */
    @Mod.EventHandler
    public void construct(FMLConstructionEvent event) {
        // Core's own version-feel pieces (1.4.7), before any backport registers its own and before the startup reload.
        CoreLooks.register();
        if (event.getSide().isClient()) {
            // P65B: Bloodmoon's lightmap tint fixed up after Bloodmoon's own transformer (Cleanroom's slots).
            BloodmoonLightmapTransformer.register();
            ModernTextures.install();
            ModernPacks.install();
            VanillaAssetPack.install();
            MojangAssets.install();
            ModernNamesPack.install();
            PackBannerPatterns.install();
            Look115Client.start();
            HighContrastPack.install();
        }
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        MinecraftForge.EVENT_BUS.register(new PackRecipes());
        PackAdvancements.preInit();
        // Data pack enchantments (enchantment/ModernEnchantments): new ones register after every mod's, effects run on events.
        ModernEnchantments.preInit();
        // Pack functions and today's command engine (mcfunction/): the tick hook and /forceload's chunk tickets.
        ModernFunctions.preInit();
        // The supplied blocks decide after every mod's lowest-priority block registration (supply/SuppliedBlocks.Late).
        SuppliedBlocks.subscribeLate();
        // RLCraft Dregora's endgame biomes and sites for other world types (compat/dregora/).
        DregoraWorlds.preInit();
        MinecraftForge.EVENT_BUS.register(new CoreConfig.EventHandler());
        // Blocks more than one backport needs, owned here since 1.5.1 (shared/, docs/SHARED_BLOCKS.md).
        SharedBlocks.preInit();
        // Names the mods behind a world's missing blocks and items ("Backport check:", util/MissingModsCheck).
        MinecraftForge.EVENT_BUS.register(new MissingModsCheck());
        PoseNetwork.init();
        // 1.13's swimming as a shared rule (pose/Swimming): a backport's switch, or Core's movement.swimming.
        Swimming.init();
        CoreMoves.init();
        FreezeNetwork.init();
        // 1.6.0 data attachments: Core's capability on every entity, tile entity, chunk and world (attachment/).
        Attachments.init();
        Speleothems.preInit();
        if (event.getSide().isClient()) {
            SpeleothemClient.preInit();
            // Data packs' display entities and light block (emulated/, since 1.9.0).
            EmulatedClient.preInit();
            // 1.19.4's interaction entity, for pack functions (mcfunction/entity).
            InteractionClient.preInit();
            // 1.14's horse model with Core's 1.14 textures (horse/client/HorseLook).
            HorseLook.preInit();
            // 1.19.3's vex model with Core's 1.19 textures (vex/client/VexLook).
            VexLook.preInit();
            // Multi-box block outlines (shape/client/ShapeOutlines, 1.6.0).
            ShapeOutlines.register();
            // The goat's renderer (goat/, since 1.6.0; registered only when a backport asks for the goat).
            GoatClient.preInit();
            // Data packs' biomes and dimensions: fog, sky, water, particles, sounds, music.
            PackLooks.preInit();
            BiomeClient.init();
        }
        MinecraftForge.EVENT_BUS.register(new FreezeEvents());
        MinecraftForge.EVENT_BUS.register(new GolemStep());
        MinecraftForge.EVENT_BUS.register(new GolemFight());
        MinecraftForge.EVENT_BUS.register(new HangingRules());
        MinecraftForge.EVENT_BUS.register(new LeadSync());
        MinecraftForge.EVENT_BUS.register(new Equippables());
        MinecraftForge.EVENT_BUS.register(new EquipSounds());
        AnimalGear.init();
        SettingsNetwork.init();
        CommandUsageNetwork.init();
        // The Game Rules screen's server side and Create World's chosen rules (gamerules/).
        GameRulesNetwork.init();
        // World data packs' recipes and tags to clients with Core (datapack/WorldPackSync, Phase 9).
        WorldPackSync.init();
        WorldEntries.init();
        PackWorlds.init();
        // Players without Core, or with an older one, in a world whose packs add entries (join/, since 1.9.0).
        ClientViews.init();
        ModernEnchantments.initSync();
        RegistrySync.init();
        PackTagOres.init();
        MachineRecipes.init();
        // Dialogs from data packs and /dialog (emulated/dialog, since 1.9.0).
        Dialogs.init();
        MinecraftForge.EVENT_BUS.register(new NewWorldRules());
        MinecraftForge.EVENT_BUS.register(new NewWorldDifficulty());
        SmeltingBooks.init();
        // Game events and vibrations, for every backport that requires them (gameevent/).
        GameEventNetwork.init();
        UndergroundBiomes.init();
        MinecraftForge.EVENT_BUS.register(new UndergroundBiomes.Events());
        MinecraftForge.EVENT_BUS.register(new DeferredPlacement.Events());
        GameRegistry.registerWorldGenerator(
                new DeferredPlacement.Generator(), Integer.MAX_VALUE);
        AvoidVibrationTrigger.register();
        MinecraftForge.EVENT_BUS.register(new GameEvents.Events());
        MinecraftForge.EVENT_BUS.register(new PoseEvents());
        CoreAttributes.preInit();
        if (event.getSide().isClient()) {
            AttributeClient.preInit();
        }
        MinecraftForge.EVENT_BUS.register(new CreativeEating());
        MinecraftForge.EVENT_BUS.register(new HorseFeeding());
        AdventuringTime.register();
        PingNetwork.init();
        // 1.21.6's locator bar: other players' waypoints, for the clients that ask (locator/).
        LocatorBar.init();
        // 26.4: pausing cancels an item in use (a drawn bow no longer fires; mechanics/CancelUse).
        CancelUse.init();
        // 1.20.3's /tick: the rate and the frozen state reach the client (command/tick/).
        TickNetwork.init();
        BiomeNetwork.init();
        // Today's jigsaw block: its screen's two packets (block/).
        JigsawNetwork.init();
        // 1.21.5's test blocks: their screens' packets, and the test runner's tick (block/, gametest/).
        TestBlocksNetwork.init();
        GameTestTicker.init();
        // 1.14's light update packet: light the server changes in a chunk its players have reaches them (light/).
        LightUpdates.init();
        MinecraftForge.EVENT_BUS.register(new LightUpdates.Events());
        MinecraftForge.EVENT_BUS.register(new LateLight.Events());
        // Core's light engine (lighting.engine, on by default; P123, light/LightEngine).
        LightEngine.init();
        MinecraftForge.EVENT_BUS.register(new LightEngine.Events());
        // 26.3's /swing: the animation and its duration reach the client (command/swing/).
        Swings.init();
        MinecraftForge.EVENT_BUS.register(new TickEvents());
        MinecraftForge.EVENT_BUS.register(new AdventuringTime.Events());
        // How Did We Get Here? with the effects the installed backports register (advancement/AllEffects).
        MinecraftForge.EVENT_BUS.register(new AllEffects.Events());
        MinecraftForge.EVENT_BUS.register(new MonsterHunter.Events());
        // Stone Age with 1.16's blackstone and 1.17's cobbled deepslate, whichever mod registered each (advancement/StoneAge).
        MinecraftForge.EVENT_BUS.register(new StoneAge.Events());
        MinecraftForge.EVENT_BUS.register(new SpawnProgress.Events());
        // 1.21.4: the joining player is not ticked or hurt while the client's join screen covers the view.
        MinecraftForge.EVENT_BUS.register(new JoinShield.Events());
        MinecraftForge.EVENT_BUS.register(new SimulationDistance.Events());
        MinecraftForge.EVENT_BUS.register(new HeldTicks.Events());
        // Vanilla's recipe unlocking for the backports' recipes (recipe/).
        MinecraftForge.EVENT_BUS.register(new RecipeUnlocks.Events());
        // The family's modern items under the Farmer's Delight Legacy family's ore names (compat/DelightOres).
        MinecraftForge.EVENT_BUS.register(new DelightOres.Events());
        // Today's global loot modifiers: loot tables, block and mob drops, from code and data files (loot/, 1.6.0).
        LootModifiers.init();
        // Rule 1: another backport's copies become their owner's when the owner is added to a world (ownership/).
        MinecraftForge.EVENT_BUS.register(new CopyRemapping());
        // Waterlogging, with Fluidlogged API or without it (waterlog/). Listening from here, never from inside a
        // registry event (see WaterlogMigration).
        Waterlogging.init();
        // The overworld rules 1.13 and later share, applied by the newest installed backport (worldgen/).
        ModernWorldgen.init();
        FlatGenerators.init();
        // Blocks another installed mod adds under its own names that the backports add too (duplicate/).
        QuarkPairs.preInit();
        DynamicTrees.preInit();
        // Every block name the structure files would place, before the block registry event (structure/ModernBlockScan).
        ModernBlockScan.scan();
        // The family's boats and chest boats (boat/): the backports' old boats renamed as they load, and using one
        // places an entity (entity_place).
        Boats.registerFixes();
        // 1.19's inventory key on a chest boat: the client asks for the boat's chest (boat/BoatNetwork).
        BoatNetwork.init();
        // 1.15's copy_to_clipboard click action, so tellraw keeps it (presentation/CopyToClipboard).
        CopyToClipboard.init();
        // Jukeboxes that play data packs' songs from any item (mechanics/Jukeboxes).
        Jukeboxes.init();
        GameEventEmitters.addEntityPlacer(
                stack -> stack.getItem() instanceof ItemWoodBoat);
        if (event.getSide().isClient()) {
            RenderWoodBoat.register();
            ChestBoatKey.init();
            // Leashed boats' ropes (boat/BoatLeash).
            BoatLeashRender.init();
            if (Waterlogging.isBuiltIn()) {
                // Backport Core's own waterlogging, drawn and synced (waterlog/builtin/client).
                WaterRender.init();
            }
            if (Waterlogging.isAvailable()) {
                MinecraftForge.EVENT_BUS.register(
                        new WaterDebugLine());
            }
            PoseClient.init();
            SwimmingClient.init();
            FreezeClient.init();
            // Map decorations newer than 1.12.2, drawn from their own sprites (map/, patch P34).
            MapIconRenderer.init();
            PresentationClient.init();
            UndergroundBiomesClient.init();
            FlatPresetsClient.init();
            SettingsClient.init();
            ClientBooks.init();
            VibrationClient.init();
            LightUpdatesClient.init();
            LightEngineClient.init();
            // 1.20's armor trims, worn and on item icons (smithing/).
            ArmorTrimsClient.init();
            // 1.21.5's spawn eggs, each its own texture (client.SpawnEggModels).
            SpawnEggModels.init();
            ClientTicks.init();
            ClientSwings.init();
            // 26.3's /posteffect, drawn with 1.12.2's shader group (mcfunction/client/PostEffectsClient).
            PostEffectsClient.init();
            JukeboxClient.init();
            PackSounds.init();
            // 1.19.3's pick block on a spawner (creative/client/SpawnerPick).
            SpawnerPick.init();
        }
    }

    /** Every mod's blocks are registered and none has been listed anywhere yet. */
    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        DuplicateBlocks.hideFromCreative();
        // The goat's natural spawning, with the settings of the backport that asked (goat/Goats).
        Goats.init();
        // RLCraft Dregora made as another world type: its preset's missing content (compat/dregora/).
        DregoraWorlds.init();
        if (event.getSide().isClient()) {
            PresentationClient.initLate();
            // The backports' items in vanilla's tabs, each by its vanilla neighbor (creative/).
            CreativeTabsClient.install();
            // Item My Hold - Reforged holds flat block items as items, not as their blocks (compat/client/ItemMyHold).
            ItemMyHold.init();
        }
        // Saved jigsaw pieces (bastions and the like) of every backport that uses Core's assembler.
        MapGenStructureIO.registerStructureComponent(
                JigsawPiece.class, "BCJigsaw");
        // Saved starts and pieces of the structures today's data files describe (structure/DataStructures).
        DataStructures.registerSaveNames();
        // 1.12.2's structures under today's ids for /locate (each backport registers its own in its init).
        VanillaLocate.register();
    }

    /** Recipes another mod added after the recipe registry event. */
    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        Swimming.postInit();
        DregoraWorlds.postInit();
        DuplicateBlocks.removeLateRecipes();
        // Data packs' c:, forge: and vanilla item tags into the Ore Dictionary, before pack smelting reads ore names.
        PackTagOres.postInit();
        PackRecipes.postInit();
        // World generators of another mod whose duplicate blocks are hidden.
        DuplicateBlocks.removeGenerators();
        // The backports' biomes to Realistic Terrain Generation, before it locks its list at load complete.
        RtgBiomes.postInit();
        // The backports' items get EMC in ProjectE.
        ProjectEValues.postInit();
    }

    /** Every mod has loaded: the backports' vanilla text and assets go into the client's languages and textures. */
    @Mod.EventHandler
    public void loadComplete(FMLLoadCompleteEvent event) {
        // Every backport's settings on Core's settings screen. Each backport keeps its own row in the mod list, so
        // Forge's mod-list search finds it; its Config button opens this screen on its own page.
        BackportSettings.build();
        // A mod that registered its own tile entity under a vanilla id (util/VanillaTileEntityIds) is named in the log.
        VanillaTileEntityIds.check("at load complete");
        // The other "Backport check:" lines (docs/TROUBLESHOOTING.md): block ids, replaced vanilla entries, skipped patches.
        IdUsage.check();
        VanillaReplacements.check();
        PatchCheck.check();
        // Structures from today's data files, after every backport registered the structures it generates itself.
        // Each of these reads the drop-in packs through: their folders are read once for all (datapack/PackFolders).
        PackFolders.<RuntimeException>once(() -> {
            DataStructures.load();
            // Other mods' structures on today's grids (spacing/), after every mod registered its world generators.
            StructureSpacing.load();
            // Today's tags (tag/Tags): each worked out once, so a missing entry is in the log now.
            Tags.loadComplete();
            // Data-driven registries (datapack/registry): variants, trims, paintings, banners, songs, damage types,
            // trades. Before the client's trim atlas below.
            DataRegistries.load();
            // Data pack enchantment values from the global packs, once the tags are known.
            ModernEnchantments.load(false);
        });
        // Today's translation keys for vanilla's names, which packs write in text (mcfunction/text/ModernKeys).
        if (event.getSide().isClient()) {
            ModernKeysClient.loadComplete();
        } else {
            ModernKeys.apply();
        }
        // What this game makes of each of those names (config/backportcore/modern_blocks_report.txt).
        ModernBlockScan.report();
        // Supplied tiles saved under Core's or an owner's id load as the block they belong to now (supply/tile, P97).
        SuppliedTiles.renames();
        if (Boolean.getBoolean("backportcore.suppliedcheck")) {
            SuppliedBlocks.checkLayouts();
        }
        if (event.getSide().isClient()) {
            PresentationClient.loadComplete();
            CreativeTabsClient.loadComplete();
            ArmorTrimsClient.loadComplete();
            HorseLook.loadComplete();
            VexLook.loadComplete();
            ModernModels.install();
            // Which HUD mods draw bars the backports then leave alone.
            HudCompat.log();
        }
    }

    /** The world-loading grid records the spawn area from here (integrated and dedicated servers alike). */
    @Mod.EventHandler
    public void serverAboutToStart(FMLServerAboutToStartEvent event) {
        SpawnProgress.start();
        RecipeOrder.reset();
        // Smithing and stonecutter recipes for ProjectE, which works out its values when the server starts.
        ProjectEValues.tableRecipes();
        // Again, for a mod that registers tile entities late.
        VanillaTileEntityIds.check("as the server starts");
        PatchCheck.check();
        // Generators a mod registered late get their gates too.
        WorldGenerators.apply();
        // This world's data packs, before its first chunks (datapack/WorldPacks).
        WorldPacks.serverAboutToStart(event.getServer());
        // No entity gets id 0, which 1.12.2's firework rocket cannot boost (mechanics/FirstEntityId).
        FirstEntityId.skipZero();
        // Mined statistics for blocks 1.12.2 keeps none for, before the scoreboard loads.
        ModernStats.serverAboutToStart();
        // 1.18's Simulation Distance: the client's option, or server.properties on a dedicated server (simulation/).
        SimulationDistance.serverAboutToStart(event.getServer());
        // A client applies them at its title screen; a dedicated server has none, so here.
        if (event.getSide().isServer()) {
            VersionedDefaults.apply(Presentation.installed(), null);
        }
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new FutureMcCommand());
        // Data pack enchantment values, with this world's packs.
        ModernEnchantments.load(true);
        RecipeUnlocks.serverStarting();
        // Today's /locate, in place of 1.12.2's (same name, so it replaces vanilla's).
        event.registerServerCommand(new LocateCommand());
        // 1.15's /seed (click to copy), in place of 1.12.2's.
        event.registerServerCommand(new SeedCommand());
        // What scripts changed in the family's own systems (tweak/, docs/CRAFTTWEAKER.md).
        event.registerServerCommand(new TweaksCommand());
        // Today's copies of structures saved before (structure/ModernExport).
        event.registerServerCommand(new StructureCommand());
        // /reload also reads the tags again (tag/ReloadCommand), as today's does.
        event.registerServerCommand(new ReloadCommand());
        // The server-only data-driven registries (trades, damage types) with this world's packs.
        DataRegistries.reloadServer();
        // Canonical dumps of recipes, loot, tags, trades and advancements, for comparing builds (datapack/dump).
        event.registerServerCommand(new DumpCommand());
        // Today's /datapack over Core's data packs (datapack/), with dataPacks.enabled.
        if (PackRepository.active()) {
            event.registerServerCommand(new DatapackCommand());
        }
        // Today's commands 1.12.2 lacks, each behind its own setting (command/).
        ModernCommands.serverStarting(event);
        // The world's own data packs' recipes and tags (datapack/WorldPacks, Phase 9).
        WorldPacks.serverStarting(event.getServer());
        if (EmulatedContent.active()) {
            event.registerServerCommand(new DialogCommand());
        }
        // /function, /reload, /trigger and /modern for pack functions (mcfunction/); the engine starts in serverStarted.
        ModernFunctions.serverStarting(event);
    }

    /** Before the server saves its players and worlds: online players' ender pearls go into their data (pearl/EnderPearls). */
    @Mod.EventHandler
    public void serverStopping(FMLServerStoppingEvent event) {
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
        // Last: the client may be waiting for this server (mechanics/QuitHang).
        QuitHang.serverStopped(
                FMLCommonHandler.instance().getMinecraftServerInstance());
    }

    /** Also starts {@code -Dbackportcore.seeddump=<folder>}: the overworld's seed-parity dump (a dev tool). */
    @Mod.EventHandler
    public void serverStarted(FMLServerStartedEvent event) {
        ProjectEValues.serverStarted();
        // With nothing prepared (1.21.9), a singleplayer world goes on to the chunks around the joining player.
        SpawnProgress.finish(!event.getSide().isServer());
        // RLCraft Dregora's biome quests, in a world of another world type (compat/dregora/).
        DregoraWorlds.serverStarted();
        // Who generates the overworld, the nether and the end ("Backport check:", util/WorldGenCheck).
        WorldGenCheck.check();
        CrashCheck.selfTest();
        // Today's command engine, once every mod's commands exist; then the packs' functions (mcfunction/).
        ModernFunctions.serverStarted(
                FMLCommonHandler.instance().getMinecraftServerInstance());
        WorldPacks.serverStarted();
        OverworldDump.serverStarted(
                FMLCommonHandler.instance().getMinecraftServerInstance());
    }
}
