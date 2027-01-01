package com.exiledradio.backportcore.presentation.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.client.ModernTextures;
import com.exiledradio.backportcore.compat.client.OtgReplacedBiomeColors;
import com.exiledradio.backportcore.compat.client.OtgWorldTypeChoice;
import com.exiledradio.backportcore.creative.client.ModernTabs;
import com.exiledradio.backportcore.creative.client.SearchTab;
import com.exiledradio.backportcore.datapack.client.NewWorldPacksClient;
import com.exiledradio.backportcore.datapack.client.PackResourcesClient;
import com.exiledradio.backportcore.gamerules.client.GameRulesClient;
import com.exiledradio.backportcore.locator.client.LocatorBarClient;
import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.presentation.client.start.ForgeStartScreen;
import com.exiledradio.backportcore.presentation.option.SliderOption;
import com.exiledradio.backportcore.presentation.versions.client.CoreLooksClient;
import com.exiledradio.backportcore.render.client.ChunkRebuildHooks;
import com.exiledradio.backportcore.render.client.ImprovedTransparency;
import com.exiledradio.backportcore.settings.client.CreateWorldBiomeWeights;
import com.exiledradio.backportcore.simulation.SimulationDistance;
import com.exiledradio.backportcore.sound.client.SoundLevels;
import com.exiledradio.backportcore.worldgen.pack.host.client.PresetsClient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.resources.IResourceManager;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** The client side of the presentation module: Core's pre-init calls {@link #init()} on a client only. */
@SideOnly(Side.CLIENT)
public final class PresentationClient {

    private PresentationClient() {
    }

    /** Asks for {@code lookAndFeel.darkTitleBar} once a second. {@link DarkTitleBar} is first loaded when it is on. */
    public static final class TitleBar {
        private DarkTitleBar bar;
        private int ticks;

        @SubscribeEvent
        public void onTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END || ++this.ticks % 20 != 1) {
                return;
            }
            boolean dark = CoreConfig.lookAndFeel.darkTitleBar;
            if (this.bar == null && dark) {
                this.bar = new DarkTitleBar();
            }
            if (this.bar != null) {
                this.bar.update(dark);
            }
        }
    }

    public static void init() {
        // Core's own version-feel pieces' client code (1.4.7), before any backport's.
        CoreLooksClient.init();
        LocatorBarClient.init();
        MinecraftForge.EVENT_BUS.register(new Events());
        MinecraftForge.EVENT_BUS.register(new LookFeelClient());
        if (System.getProperty("os.name", "").startsWith("Windows")) {
            MinecraftForge.EVENT_BUS.register(new TitleBar());
        }
        MinecraftForge.EVENT_BUS.register(new OptionsInjector());
        MinecraftForge.EVENT_BUS.register(new MenuMusicPlayer());
        MinecraftForge.EVENT_BUS.register(new FogPipeline.Events());
        MinecraftForge.EVENT_BUS.register(new ModernLightmap.Events());
        // 1.21.9: the world-loading screen stays up through the join when no spawn chunks were prepared.
        MinecraftForge.EVENT_BUS.register(new JoinLoadingScreen.Events());
        MinecraftForge.EVENT_BUS.register(new ChatRenderer.Events());
        MinecraftForge.EVENT_BUS.register(new StartupScreen.Events());
        MinecraftForge.EVENT_BUS.register(new TitleScreenExtras());
        MinecraftForge.EVENT_BUS.register(new MenuScreens());
        MinecraftForge.EVENT_BUS.register(new MessageScreens());
        MinecraftForge.EVENT_BUS.register(new Credits());
        MinecraftForge.EVENT_BUS.register(new SystemToasts());
        MinecraftForge.EVENT_BUS.register(new DropSwing());
        MinecraftForge.EVENT_BUS.register(new BorderlessFullscreen.Events());
        MinecraftForge.EVENT_BUS.register(new CreativeOrder());
        MinecraftForge.EVENT_BUS.register(new SearchTab());
        MinecraftForge.EVENT_BUS.register(new DebugText.Events());
        MinecraftForge.EVENT_BUS.register(new GameMusic.Events());
        MinecraftForge.EVENT_BUS.register(new MusicClient());
        ChatSuggestions.init();
        MinecraftForge.EVENT_BUS.register(new ControlToggles());
        MinecraftForge.EVENT_BUS.register(new RightClickEmulation());
        MinecraftForge.EVENT_BUS.register(new MinecartCamera());
        MinecraftForge.EVENT_BUS.register(new AccessibilityOnboarding());
        SoundDevices.init();
        Presentation.MUSIC_FREQUENCY.onChange(f -> GameMusic.frequencyChanged());
        MinecraftForge.EVENT_BUS.register(new OptionTooltips());
        MinecraftForge.EVENT_BUS.register(new WorldBackups());
        MinecraftForge.EVENT_BUS.register(new GameRulesClient());
        MinecraftForge.EVENT_BUS.register(new CreateWorldTabs());
        MinecraftForge.EVENT_BUS.register(new NewWorldPacksClient());
        MinecraftForge.EVENT_BUS.register(new PresetsClient());
        MinecraftForge.EVENT_BUS.register(new CreateWorldBiomeWeights());
        OtgReplacedBiomeColors.init();
        OtgWorldTypeChoice.init();
        MinecraftForge.EVENT_BUS.register(new RenderOptions.Events());
        MinecraftForge.EVENT_BUS.register(new DebugScreen.Events());
        MinecraftForge.EVENT_BUS.register(new SoundChannels.Events());
        MinecraftForge.EVENT_BUS.register(new SoundDistances.Events());
        MinecraftForge.EVENT_BUS.register(new ImprovedTransparency());
        MinecraftForge.EVENT_BUS.register(new CopyClick());
        PackResourcesClient.register();
        MinecraftForge.EVENT_BUS.register(new MenuBackground.Events());
        MinecraftForge.EVENT_BUS.register(new HeaderFooterLayout.Events());
        MinecraftForge.EVENT_BUS.register(new CreditsAndAttributionScreen.Events());
        MinecraftForge.EVENT_BUS.register(new EditWorldScreen.Events());
        NetworkCharts.init();
        ModernDebugLines.init();
        DebugParts.init();
        MinecraftForge.EVENT_BUS.register(new DebugParts.Events());
        MinecraftForge.EVENT_BUS.register(new NetworkCharts.Events());
        MinecraftForge.EVENT_BUS.register(new FrameCharts.Events());
        MinecraftForge.EVENT_BUS.register(new FrameCharts.ServerEvents());
        MinecraftForge.EVENT_BUS.register(new InventoryEffects.Events());
        MinecraftForge.EVENT_BUS.register(new RecipeBookLook.Events());
        DebugScreen.init();
        RenderOptions.init();
        // Celeritas's own Video Settings gets a Backport Core page; by name, as a build without its jar leaves the class out.
        if (Loader.isModLoaded("celeritas")) {
            try {
                Class.forName("com.exiledradio.backportcore.compat.client.CeleritasVideoPage").getMethod("register").invoke(null);
            } catch (ReflectiveOperationException | LinkageError e) {
                BackportCore.LOGGER.warn("Celeritas: no Backport Core video page: {}", e.toString());
            }
        }
        Presentation.EXCLUSIVE_FULLSCREEN.onChange(on -> BorderlessFullscreen.optionChanged(Minecraft.getMinecraft()));
        MinecraftForge.EVENT_BUS.register(new DebugScale.Events());
        MinecraftForge.EVENT_BUS.register(new PanoramaCapture.Events());
        ClientCommandHandler.instance.registerCommand(new PanoramaCapture.Command());
    }

    /** From Core's load-complete event: the backports' vanilla text and assets take effect. */
    public static void loadComplete() {
        Minecraft mc = Minecraft.getMinecraft();
        VanillaAssetPack.afterLoading(mc);
        SoundLevels.refresh();
        ModernTextures.afterLoading(mc);
        if (HighContrastPack.active()) {
            HighContrastPack.reloadTextures();
        }
        ForgeStartScreen.loadComplete();
        // The game's last resource load ran before the mods: the startup screen fades from here into the title.
        StartupScreen.INSTANCE.onResourceManagerReload(mc.getResourceManager());
    }

    /**
     * From Core's init: the startup screen listens for the end of every resource load from here on (F3+T, the
     * resource packs screen).
     */
    public static void initLate() {
        IResourceManager rm = Minecraft.getMinecraft().getResourceManager();
        if (rm instanceof IReloadableResourceManager) {
            ((IReloadableResourceManager) rm).registerReloadListener(StartupScreen.INSTANCE);
            ((IReloadableResourceManager) rm).registerReloadListener(InventoryEffects::measure);
            ((IReloadableResourceManager) rm).registerReloadListener(m -> TitleLogo.invalidate());
            ((IReloadableResourceManager) rm).registerReloadListener(m -> MenuBackground.invalidate());
            ((IReloadableResourceManager) rm).registerReloadListener(
                    m -> ModernTabs.invalidateSprites());
        }
        // Every backport has said its version by now: 1.21.11's leaves, debug key binds and texture filtering.
        VideoLayout.initLeaves(Minecraft.getMinecraft());
        ChunkRebuildHooks.initOption();
        DebugBindings.register();
        RenderOptions.applyAnisotropy();
        VideoOptions.applyForced(Minecraft.getMinecraft());
        SoundChannels.initLate(Minecraft.getMinecraft());
        SoundDistances.register(Minecraft.getMinecraft());
        SoundLevels.register(Minecraft.getMinecraft());
    }

    /** Forge event handlers; public for the event bus. */
    public static final class Events {

        @SubscribeEvent
        public void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase == TickEvent.Phase.START) {
                Minecraft mc = Minecraft.getMinecraft();
                WorldLoadingScreen.install(mc);
                // 1.18's Simulation Distance reaches the game's own server (IntegratedServer.tickServer).
                SliderOption sim = Presentation.SIMULATION_DISTANCE;
                SimulationDistance.fromClient(sim.isShown() ? (int) Math.round(sim.get()) : 0);
                if (mc.currentScreen instanceof GuiMainMenu) {
                    ClientDefaults.applyOnce(mc);
                }
            }
        }

        @SubscribeEvent(priority = EventPriority.LOW)
        public void onGuiOpen(GuiOpenEvent event) {
            WorldLoadingScreen.install(Minecraft.getMinecraft());
            if (event.getGui() instanceof GuiMainMenu) {
                TitleSplashes.pick((GuiMainMenu) event.getGui());
            }
        }

        @SubscribeEvent
        public void onGuiInit(GuiScreenEvent.InitGuiEvent.Post event) {
            if (event.getGui() instanceof GuiMainMenu) {
                TitleSplashes.afterInit((GuiMainMenu) event.getGui());
            }
        }
    }
}
