package com.exiledradio.backportcore.selftest.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.asm.Asm;
import com.exiledradio.backportcore.creative.client.CreativeTabsClient;
import com.exiledradio.backportcore.creative.client.ModernOrder;
import com.exiledradio.backportcore.presentation.GameVersion;
import com.exiledradio.backportcore.presentation.LoadingRevision;
import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.presentation.client.ClientDefaults;
import com.exiledradio.backportcore.presentation.client.MenuMusicPlayer;
import com.exiledradio.backportcore.presentation.client.OptionWidgets;
import com.exiledradio.backportcore.presentation.client.OptionsInjector;
import com.exiledradio.backportcore.presentation.client.OptionsListScreen;
import com.exiledradio.backportcore.presentation.client.PanoramaRenderer;
import com.exiledradio.backportcore.presentation.client.PresentationHooks;
import com.exiledradio.backportcore.presentation.client.TitleSplashes;
import com.exiledradio.backportcore.presentation.client.WorldLoadingScreen;
import com.exiledradio.backportcore.selftest.SelfTestMod;
import com.exiledradio.backportcore.selftest.SelfTestRunner;
import com.exiledradio.backportcore.selftest.presentation.PresentationTests;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiControls;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiOptions;
import net.minecraft.client.gui.GuiOptionsRowList;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiVideoSettings;
import net.minecraft.client.gui.ScreenChatOptions;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.commons.io.FileUtils;

import java.io.File;
import java.lang.reflect.Field;
import java.util.List;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;

/**
 * The client half of the presentation tests, for {@code gradlew runClient -Pselftest}: at the title screen it
 * checks the patches, the panorama, the splash, the defaults and the music; opens the options screens in
 * code (no clicks or keys reach the window) and checks what Core put on them; calls the F3 hook; then creates
 * a world, checks the loading screen drew 1.16's revision, leaves, logs
 * {@code CLIENT SELFTEST DONE pass=N fail=M} and closes the game.
 */
@SideOnly(Side.CLIENT)
public final class ClientPresentationTests {

    private static final String WORLD = "bc-presentation-selftest";

    private int menuTicks;
    private int stage;
    private int worldTicks;

    private ClientPresentationTests() {
    }

    static int debugEdits;
    static int musicAsks;
    static net.minecraft.util.SoundEvent musicPick;
    static int skyAsks;
    static int cloudAsks;

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientPresentationTests());
        com.exiledradio.backportcore.presentation.client.DebugText.add("1.16", "selftest line", lines -> {
            lines.left.add("selftest debug line");
            debugEdits++;
        });
        com.exiledradio.backportcore.presentation.client.DebugText.add("1.14", "selftest older", lines -> lines.left.add("selftest older line"));
        com.exiledradio.backportcore.presentation.client.GameMusic.add("1.16", "selftest music", s -> {
            musicAsks++;
            if (musicPick != null) {
                s.choose(new com.exiledradio.backportcore.presentation.client.GameMusic.Track(musicPick, 1, 2, false));
            }
        });
        com.exiledradio.backportcore.presentation.client.FogPipeline.add("1.16", "selftest sky and clouds",
                new com.exiledradio.backportcore.presentation.client.FogPipeline.Step() {
                    @Override
                    public void sky(com.exiledradio.backportcore.presentation.client.FogPipeline.Sky sky) {
                        skyAsks++;
                    }

                    @Override
                    public void clouds(com.exiledradio.backportcore.presentation.client.FogPipeline.Clouds clouds) {
                        cloudAsks++;
                        clouds.height += 64.0F;
                    }
                });
    }

    private int soundTicks;
    private int leftTicks;

    private static boolean soundLoaded(Minecraft mc) {
        try {
            Object manager = net.minecraftforge.fml.relauncher.ReflectionHelper.getPrivateValue(net.minecraft.client.audio.SoundHandler.class,
                    mc.getSoundHandler(), "sndManager", "field_147694_f");
            return (Boolean) net.minecraftforge.fml.relauncher.ReflectionHelper.getPrivateValue(net.minecraft.client.audio.SoundManager.class,
                    (net.minecraft.client.audio.SoundManager) manager, "loaded", "field_148617_f");
        } catch (RuntimeException e) {
            return false;
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        try {
            switch (this.stage) {
                case 0:
                    if (mc.currentScreen instanceof GuiMainMenu && ++this.menuTicks >= 400) {
                        this.stage = 1;
                        titleScreen(mc);
                        finishTitle(mc);
                        optionScreens(mc);
                        debugKeys(mc);
                        ClientLookFeelTests.title(mc);
                        multiplayerWarning(mc);
                        ClientCursorTests.run(mc);
                        this.stage = 2;
                    }
                    break;
                case 2:
                    this.stage = 3;
                    loadWorld(mc);
                    break;
                case 3:
                    if (mc.world != null && mc.player != null && this.worldTicks == 5) {
                        // Things that need a few frames: debug text, chat, sky and clouds.
                        mc.gameSettings.showDebugInfo = true;
                        mc.ingameGUI.getChatGUI().printChatMessage(new net.minecraft.util.text.TextComponentString("selftest chat line"));
                        Presentation.CHAT_DELAY.set(1.0);
                        net.minecraftforge.client.event.ClientChatReceivedEvent first = new net.minecraftforge.client.event.ClientChatReceivedEvent(
                                net.minecraft.util.text.ChatType.CHAT, new net.minecraft.util.text.TextComponentString("delayed 1"));
                        net.minecraftforge.client.event.ClientChatReceivedEvent second = new net.minecraftforge.client.event.ClientChatReceivedEvent(
                                net.minecraft.util.text.ChatType.CHAT, new net.minecraft.util.text.TextComponentString("delayed 2"));
                        MinecraftForge.EVENT_BUS.post(first);
                        MinecraftForge.EVENT_BUS.post(second);
                        check("client: Chat Delay passes the first line and holds the second", !first.isCanceled() && second.isCanceled()
                                && com.exiledradio.backportcore.presentation.client.ChatRenderer.queued() == 1,
                                first.isCanceled() + "/" + second.isCanceled() + " queued " + com.exiledradio.backportcore.presentation.client.ChatRenderer.queued());
                    }
                    if (mc.world != null && mc.player != null && this.worldTicks >= 10 && ClientLocateTests.instance != null) {
                        ClientLocateTests.instance.tick(mc);
                    }
                    if (mc.world != null && mc.player != null && this.worldTicks > 5) {
                        ClientCameraTests.tick(mc);
                        if (ClientCameraTests.done) {
                            ClientCrouchTests.tick(mc);
                        }
                        if (ClientCrouchTests.done) {
                            ClientCrawlTests.tick(mc);
                        }
                        if (ClientCrawlTests.done) {
                            ClientTickTests.tick(mc);
                        }
                        if (ClientTickTests.done) {
                            ClientSwingTests.tick(mc);
                        }
                        if (ClientSwingTests.done) {
                            ClientLightTests.tick(mc);
                        }
                        if (ClientLightTests.done) {
                            ClientGameRulesTests.inWorldTick(mc);
                        }
                        if (ClientGameRulesTests.inWorldDone) {
                            ClientEffectsTests.tick(mc);
                        }
                        if (ClientEffectsTests.done) {
                            ClientPreviewTests.tick(mc);
                        }
                        if (ClientPreviewTests.done) {
                            ClientAttachmentTests.tick(mc);
                        }
                    }
                    if (mc.world != null && mc.player != null && ++this.worldTicks >= 60 && ClientLocateTests.done() && ClientCameraTests.done && ClientCrouchTests.done && ClientCrawlTests.done && ClientTickTests.done
                            && ClientSwingTests.done && ClientLightTests.done && ClientGameRulesTests.inWorldDone && ClientEffectsTests.done && ClientPreviewTests.done && ClientAttachmentTests.done && this.bookChecked(mc)) {
                        mc.gameSettings.showDebugInfo = false;
                        ClientCursorTests.deathScreen(mc);
                        inWorld(mc);
                        finishWorld(mc);
                        this.stage = 4;
                        // loadWorld(null) stops the integrated server itself; a quitting packet first can stop it before
                        // loadWorld's shutdown task is queued, and that task then never runs (a hang).
                        mc.loadWorld(null);
                        mc.displayGuiScreen(new GuiMainMenu());
                    }
                    break;
                case 4:
                    // The title screen's first frame, which the tick tests read: after a slow frame 1.12.2 runs the
                    // ticks it owes first, so this tick can come before it.
                    if (!ClientTickTests.leavingFrameSeen() && ++this.leftTicks < 100) {
                        break;
                    }
                    this.stage = 5;
                    ClientTickTests.afterLeaving();
                    backups(mc);
                    break;
                case 5:
                    // The Look & Feel page last: it turns the look off and on and creates a world of its own.
                    ClientLookSwitchTests.tick(mc);
                    if (ClientLookSwitchTests.done) {
                        this.stage = 10;
                    }
                    break;
                case 10:
                    // A world with no spawn chunks prepared (1.21.9): the loading screen through the join.
                    ClientJoinLoadingTests.tick(mc);
                    if (ClientJoinLoadingTests.done) {
                        this.stage = 6;
                    }
                    break;
                case 6:
                    // Core 1.4.3's Backport Textures row in the Resource Packs screen.
                    ClientPackListTests.tick(mc);
                    if (ClientPackListTests.done) {
                        this.stage = 7;
                    }
                    break;
                case 7:
                    // Core 1.4.4's Game Rules on Create World, and Optimize World.
                    ClientGameRulesTests.tick(mc);
                    if (ClientGameRulesTests.done) {
                        // 1.4.6: an LWJGL without LWJGL 2's OpenAL calls (Android launchers) still gets sound.
                        com.exiledradio.backportcore.presentation.client.SoundDevices.setMissingCallsForTests(true);
                        com.exiledradio.backportcore.presentation.client.SoundDevices.reload();
                        this.soundTicks = 0;
                        this.stage = 8;
                    }
                    break;
                case 8:
                    if (++this.soundTicks == 200) {
                        check("client: sound starts on an LWJGL without alcIsExtensionPresent", soundLoaded(mc)
                                && !com.exiledradio.backportcore.presentation.client.SoundDevices.hrtfOn(), "loaded " + soundLoaded(mc));
                        com.exiledradio.backportcore.presentation.client.SoundDevices.setMissingCallsForTests(false);
                        com.exiledradio.backportcore.presentation.client.SoundDevices.reload();
                    } else if (this.soundTicks == 400) {
                        check("client: sound starts again on LWJGL 2's OpenAL", soundLoaded(mc), "loaded " + soundLoaded(mc));
                        this.stage = 9;
                        BackportCore.LOGGER.info("CLIENT SELFTEST DONE pass={} fail={}", SelfTestRunner.pass, SelfTestRunner.fail);
                        mc.shutdown();
                    }
                    break;
                default:
                    break;
            }
        } catch (Throwable t) {
            SelfTestRunner.fail("client stage " + this.stage + " threw", t.toString());
            BackportCore.LOGGER.error("CLIENT SELFTEST stage {} threw", this.stage, t);
            this.stage = 4;
        }
    }

    private static void titleScreen(Minecraft mc) {
        check("client: P6 applied to the title screen", "applied".equals(Asm.state("P6")), Asm.state("P6"));
        check("client: P7 applied to the keyboard tick", "applied".equals(Asm.state("P7")), Asm.state("P7"));
        check("client: newest installed is the dummy 1.16", Presentation.newest().equals(GameVersion.parse("1.16")), Presentation.newest());
        check("client: the title screen is drawn the modern way", PanoramaRenderer.modern());
        check("client: the dummy version's faces are chosen", PanoramaRenderer.choice().version.equals(GameVersion.parse("1.16"))
                && PanoramaRenderer.faces()[0].getNamespace().equals(SelfTestMod.MOD_ID), PanoramaRenderer.choice());
        check("client: the panorama hook drew frames", PanoramaRenderer.frames > 20, PanoramaRenderer.frames);
        List<String> pool = TitleSplashes.lastPool;
        check("client: the splash pool has 1.14's additions and not its removal", pool != null && pool.contains("Rainbow turtle?")
                && !pool.contains("Made by Notch!") && !pool.contains("Now Java 16!"), pool == null ? "none" : pool.size() + " splashes");
        String splash = splash((GuiMainMenu) mc.currentScreen);
        check("client: the shown splash comes from the pool", pool != null && splash != null
                && (pool.contains(splash) || splash.endsWith(" IS YOU") || splash.equals("Merry X-mas!") || splash.equals("Happy new year!")
                || splash.equals("OOoooOOOoooo! Spooky!")), splash);
        check("client: the dummy vanilla default was applied once", ClientDefaults.appliedForTests() >= 1 && !mc.gameSettings.chatLinksPrompt,
                "applied=" + ClientDefaults.appliedForTests() + " chatLinksPrompt=" + mc.gameSettings.chatLinksPrompt);
        check("client: the loading screen is Core's", mc.loadingScreen instanceof WorldLoadingScreen, mc.loadingScreen.getClass().getName());
        // The ticker starts the menu music within its first 20 to 600 ticks; 400 have passed.
        check("client: the menu music came from the pool", MenuMusicPlayer.lastPickForTests() != null, MenuMusicPlayer.lastPickForTests());
        soundChannels(mc);
    }

    /** 1.14's channels (the dummy 1.16 wants them): set, and allocated by the running paulscode library. */
    private static void soundChannels(Minecraft mc) {
        check("client: 1.14's sound channels are set (119 + 8)", com.exiledradio.backportcore.presentation.client.SoundChannels.applied(),
                paulscode.sound.SoundSystemConfig.getNumberNormalChannels() + " + " + paulscode.sound.SoundSystemConfig.getNumberStreamingChannels());
        try {
            Object manager = ReflectionHelper.getPrivateValue(net.minecraft.client.audio.SoundHandler.class, mc.getSoundHandler(), "sndManager", "field_147694_f");
            Object system = ReflectionHelper.getPrivateValue(net.minecraft.client.audio.SoundManager.class, (net.minecraft.client.audio.SoundManager) manager,
                    "sndSystem", "field_148620_e");
            java.lang.reflect.Field lib = paulscode.sound.SoundSystem.class.getDeclaredField("soundLibrary");
            lib.setAccessible(true);
            Object library = lib.get(system);
            java.lang.reflect.Field normal = paulscode.sound.Library.class.getDeclaredField("normalChannels");
            java.lang.reflect.Field streaming = paulscode.sound.Library.class.getDeclaredField("streamingChannels");
            normal.setAccessible(true);
            streaming.setAccessible(true);
            int n = ((List<?>) normal.get(library)).size();
            int st = ((List<?>) streaming.get(library)).size();
            BackportCore.LOGGER.info("CLIENT SELFTEST sound channels allocated: {} + {}", n, st);
            check("client: paulscode allocated well over 1.12's 28 sound channels", n > 100, n + " + " + st);
            check("client: and 8 streamed", st == 8, st);
            // attenuation_distance (1.14): read from sounds.json, set on the playing source.
            net.minecraft.util.ResourceLocation far = new net.minecraft.util.ResourceLocation(SelfTestMod.MOD_ID, "selftest.far");
            Integer d = com.exiledradio.backportcore.presentation.client.SoundDistances.distance(far,
                    new net.minecraft.util.ResourceLocation("minecraft", "ambient/cave/cave1"));
            check("client: attenuation_distance is read from sounds.json", d != null && d == 35, d);
            int before = com.exiledradio.backportcore.presentation.client.SoundDistances.appliedForTests();
            mc.getSoundHandler().playSound(new net.minecraft.client.audio.PositionedSoundRecord(new net.minecraft.util.SoundEvent(far),
                    net.minecraft.util.SoundCategory.AMBIENT, 0.01F, 1.0F, 0.0F, 64.0F, 0.0F));
            check("client: and set on the source as it plays", com.exiledradio.backportcore.presentation.client.SoundDistances.appliedForTests() == before + 1,
                    before + " -> " + com.exiledradio.backportcore.presentation.client.SoundDistances.appliedForTests());
        } catch (Exception e) {
            check("client: the sound library's channels are readable", false, e);
        }
    }

    private static void optionScreens(Minecraft mc) throws Exception {
        GuiScreen menu = mc.currentScreen;
        GuiOptions options = new GuiOptions(menu, mc.gameSettings);
        mc.displayGuiScreen(options);
        List<GuiButton> buttons = buttons(options);
        GuiButton access = null;
        for (GuiButton b : buttons) {
            if (b instanceof OptionWidgets.Action) {
                access = b;
            }
        }
        check("client: Options has Accessibility Settings in place of Snooper Settings", access != null && find(buttons, 104) == null
                && access.x == options.width / 2 + 5, access == null ? "none" : access.displayString);

        OptionsListScreen accessibility = OptionsListScreen.accessibility(options);
        mc.displayGuiScreen(accessibility);
        // The self-test mod's options and Core's own long-standing ones: the options Core took over from the backports
        // in 1.4.7 (ownedByCore) are left out of this order check.
        List<GuiButton> a = new java.util.ArrayList<GuiButton>();
        for (GuiButton b : buttons(accessibility)) {
            if (!(b instanceof OptionWidgets.OptionButton) || !((OptionWidgets.OptionButton) b).option().isCoreOwned()) {
                a.add(b);
            }
        }
        // 1.16: narrator, subtitles, the backport option (after subtitles), text background opacity, text background,
        // chat opacity, line spacing, chat delay, Auto-Jump, then the option that is also on Video, then Done.
        check("client: Accessibility in 1.16.5's order with the backport options placed by their anchors",
                a.size() == 11 && a.get(0).id == GameSettings.Options.NARRATOR.getOrdinal()
                        && a.get(1).id == GameSettings.Options.SHOW_SUBTITLES.getOrdinal()
                        && isOption(a.get(2), PresentationTests.accessibility)
                        && isOption(a.get(3), Presentation.TEXT_BACKGROUND_OPACITY) && isOption(a.get(4), Presentation.TEXT_BACKGROUND)
                        && a.get(5).id == GameSettings.Options.CHAT_OPACITY.getOrdinal()
                        && isOption(a.get(6), Presentation.CHAT_LINE_SPACING) && isOption(a.get(7), Presentation.CHAT_DELAY)
                        && a.get(8).id == GameSettings.Options.AUTO_JUMP.getOrdinal()
                        && isOption(a.get(9), PresentationTests.tooltipped) && a.get(10).id == 200, describe(a));
        check("client: no Accessibility Guide before 1.16.4 (Done is centered)", a.size() > 0
                && a.get(a.size() - 1).x == accessibility.width / 2 - 100, describe(a));
        GuiButton delay = a.size() > 7 ? a.get(7) : null;
        check("client: Chat Delay reads \"Chat Delay: None\" at zero", delay != null && "Chat Delay: None".equals(delay.displayString),
                delay == null ? "none" : delay.displayString);
        GuiButton tip = a.size() > 9 ? a.get(9) : null;
        PresentationTests.tooltipped.set(0.0);
        if (tip instanceof OptionWidgets.OptionButton) {
            ((OptionWidgets.OptionButton) tip).refresh();
        }
        check("client: a slider with a zero key reads OFF at zero", tip != null && tip.displayString.endsWith(": OFF"), tip == null ? "none" : tip.displayString);
        PresentationTests.tooltipped.set(1.0);
        check("client: two columns 24 apart", a.size() >= 3 && a.get(1).x - a.get(0).x == 160 && a.get(2).y - a.get(0).y == 24);
        GuiButton option = a.size() > 2 ? a.get(2) : null;
        boolean before = PresentationTests.accessibility.get();
        if (option != null) {
            option.mousePressed(mc, option.x + 2, option.y + 2);
        }
        check("client: pressing the option's button flips it and relabels it", PresentationTests.accessibility.get() != before
                && option.displayString.endsWith(PresentationTests.accessibility.get() ? "ON" : "OFF"), option == null ? "none" : option.displayString);

        GuiVideoSettings video = new GuiVideoSettings(options, mc.gameSettings);
        mc.displayGuiScreen(video);
        Field listField = ReflectionHelper.findField(GuiVideoSettings.class, "optionsRowList", "field_146501_h");
        Field rowsField = ReflectionHelper.findField(GuiOptionsRowList.class, "options", "field_148184_k");
        List<?> rows = (List<?>) rowsField.get(listField.get(video));
        // 16 vanilla entries, less Anaglyph (1.13) and VBOs (1.14), plus the dummy's two and the also-on-Video one, under
        // 1.13's Fullscreen Resolution, a row of its own at the top.
        // Core's own options of 1.13 to 1.16 (1.4.7: Biome Blend, Entity Distance, Distortion and FOV Effects) add rows.
        check("client: Video Settings: Fullscreen Resolution, then 17 entries in 9 rows (and Core's own)", rows.size() >= 10
                && ((GuiOptionsRowList.Row) rows.get(0)).getClass() == GuiOptionsRowList.Row.class
                && ReflectionHelper.getPrivateValue(GuiOptionsRowList.Row.class, (GuiOptionsRowList.Row) rows.get(0), "buttonA", "field_148323_b")
                        instanceof com.exiledradio.backportcore.presentation.client.FullscreenModes.Slider, rows.size());
        boolean anaglyph = false;
        boolean vbo = false;
        boolean numbered = false;
        Field rowA = ReflectionHelper.findField(GuiOptionsRowList.Row.class, "buttonA", "field_148323_b");
        Field rowB = ReflectionHelper.findField(GuiOptionsRowList.Row.class, "buttonB", "field_148324_c");
        for (Object row : rows) {
            for (Field f : new Field[] {rowA, rowB}) {
                GuiButton b = (GuiButton) f.get(row);
                if (b == null) {
                    continue;
                }
                anaglyph |= b.id == GameSettings.Options.ANAGLYPH.getOrdinal() && !(b instanceof OptionWidgets.OptionButton);
                vbo |= b.id == GameSettings.Options.USE_VBO.getOrdinal() && !(b instanceof OptionWidgets.OptionButton);
                numbered |= b.getClass().getSimpleName().equals("GuiScaleButton");
            }
        }
        check("client: Video Settings has no 3D Anaglyph and no Use VBOs, and 1.13's numbered GUI Scale", !anaglyph && !vbo && numbered,
                "anaglyph " + anaglyph + " vbo " + vbo + " numbered " + numbered);
        check("client: the removed entries' settings are fixed (anaglyph off, VBOs on)", !mc.gameSettings.anaglyph && mc.gameSettings.useVbo);

        ScreenChatOptions chat = new ScreenChatOptions(options, mc.gameSettings);
        mc.displayGuiScreen(chat);
        List<GuiButton> c = buttons(chat);
        GuiButton cycle = null;
        for (GuiButton b : c) {
            if (b instanceof OptionWidgets.OptionButton) {
                cycle = b;
            }
        }
        GuiButton done = find(c, 200);
        check("client: Chat Settings ends with the dummy cycle, Done below it", cycle != null && done != null
                && isOption(cycle, PresentationTests.cycle) && done.y >= cycle.y + 24, cycle == null ? "none" : cycle.x + "," + cycle.y + " done " + done.y);
        int coreOnChat = 0;
        for (GuiButton b : c) {
            if (isOption(b, Presentation.TEXT_BACKGROUND_OPACITY) || isOption(b, Presentation.CHAT_LINE_SPACING) || isOption(b, Presentation.CHAT_DELAY)) {
                coreOnChat++;
            }
        }
        check("client: Chat Settings has Text Background Opacity, Line Spacing and Chat Delay", coreOnChat == 3, coreOnChat);

        GuiControls controls = new GuiControls(options, mc.gameSettings);
        mc.displayGuiScreen(controls);
        List<GuiButton> k = buttons(controls);
        boolean mouseButton = false;
        for (GuiButton b : k) {
            mouseButton |= b instanceof OptionWidgets.Action && b.x == controls.width / 2 - 155 && b.y == 18;
        }
        GuiButton autoJump = find(k, GameSettings.Options.AUTO_JUMP.getOrdinal());
        check("client: Controls has Mouse Settings and Auto-Jump in its first row, no Sensitivity", mouseButton
                && autoJump != null && autoJump.y == 18 && find(k, GameSettings.Options.SENSITIVITY.getOrdinal()) == null, describe(k));
        check("client: the injector saw all four screens", OptionsInjector.INJECTED.containsAll(
                java.util.Arrays.asList("GuiOptions", "GuiVideoSettings", "ScreenChatOptions", "GuiControls")), OptionsInjector.INJECTED);
        mc.displayGuiScreen(menu);
    }

    private static void debugKeys(Minecraft mc) {
        int runs = PresentationTests.copyRuns;
        check("client: F3+C runs the dummy version's action", PresentationHooks.processKeyF3(mc, 46) && PresentationTests.copyRuns == runs + 1);
        check("client: F3+F, removed, does nothing", !PresentationHooks.processKeyF3(mc, 33));
        check("client: F3+B is still vanilla's (hitboxes on)", PresentationHooks.processKeyF3(mc, 48) && mc.getRenderManager().isDebugBoundingBox());
        PresentationHooks.processKeyF3(mc, 48);
        check("client: and off again", !mc.getRenderManager().isDebugBoundingBox());
        check("client: an unknown key is left alone", !PresentationHooks.processKeyF3(mc, 24));
    }

    private void loadWorld(Minecraft mc) throws Exception {
        FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
        check("client: the loading revision is 1.16's", Presentation.loadingRevision() == LoadingRevision.DATA_1_16,
                Presentation.loadingRevision() + " at " + Presentation.newest(com.exiledradio.backportcore.presentation.LookArea.LOADING));
        WorldLoadingScreen.resetStats();
        mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(20261107L, GameType.CREATIVE, true, false, WorldType.DEFAULT));
        check("client: the world-loading screen drew frames", WorldLoadingScreen.framesForTests() > 0, WorldLoadingScreen.framesForTests());
        // 1.14 on: the grid from the moment the overworld exists, filled chunk by chunk at 1.14's 16 ms a frame (P100), and
        // the whole square at 100% once the spawn area is ready.
        String grid = "shown=" + WorldLoadingScreen.gridShownForTests() + " steps=" + WorldLoadingScreen.fillStepsForTests() + " beforeSpawn="
                + WorldLoadingScreen.gridBeforeSpawnForTests() + " last=" + WorldLoadingScreen.lastTrackedForTests() + "@" + WorldLoadingScreen.lastPercentForTests()
                + "% over " + WorldLoadingScreen.gridSpanMsForTests() + " ms";
        check("client: the grid showed before the spawn was set", WorldLoadingScreen.gridBeforeSpawnForTests() > 0, grid);
        check("client: the grid filled chunk by chunk", WorldLoadingScreen.fillStepsForTests() >= 20, grid);
        check("client: its frames came about every 16 ms, not 1.12.2's 200",
                WorldLoadingScreen.gridShownForTests() > 1 && WorldLoadingScreen.gridSpanMsForTests() / (WorldLoadingScreen.gridShownForTests() - 1) < 60, grid);
        check("client: the last frame showed the whole spawn square at 100%",
                WorldLoadingScreen.lastTrackedForTests() >= 625 && WorldLoadingScreen.lastPercentForTests() == 100, grid);
        // Spawn chunks prepared: the screen closes as the server starts, as before 1.21.9.
        check("client: spawn chunks prepared: no player stage, no join screen",
                !com.exiledradio.backportcore.presentation.SpawnProgress.isActive()
                        && !(mc.currentScreen instanceof com.exiledradio.backportcore.presentation.client.JoinLoadingScreen),
                mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getSimpleName());
        check("client: it drew 1.16's revision", WorldLoadingScreen.lastRevisionForTests() == LoadingRevision.DATA_1_16, WorldLoadingScreen.lastRevisionForTests());
        check("client: it drew the chunk grid", WorldLoadingScreen.gridFramesForTests() > 0,
                "grid=" + WorldLoadingScreen.gridFramesForTests() + " data=" + WorldLoadingScreen.dataFramesForTests());
    }

    private static void inWorld(Minecraft mc) {
        check("client: F3+Q lists the key map in a world", PresentationHooks.processKeyF3(mc, 16));
        // 1.15's copy click: what /seed's click "runs" goes to the clipboard and is not sent.
        String sent = net.minecraftforge.event.ForgeEventFactory.onClientSendMessage(com.exiledradio.backportcore.command.SeedCommand.COPY + "-1234567890");
        check("client: a copy click is not sent", sent.isEmpty(), sent);
        check("client: and its text is on the clipboard", "-1234567890".equals(net.minecraft.client.gui.GuiScreen.getClipboardString()),
                net.minecraft.client.gui.GuiScreen.getClipboardString());
    }

    private static boolean isOption(GuiButton b, com.exiledradio.backportcore.presentation.option.PresentationOption o) {
        return b instanceof OptionWidgets.OptionButton && ((OptionWidgets.OptionButton) b).option() == o;
    }

    private static void finishTitle(Minecraft mc) throws Exception {
        Class.forName("net.minecraft.client.gui.inventory.GuiContainer");
        for (String p : new String[] {"P12", "P13", "P14", "P15", "P16", "P17", "P18", "P22", "P23", "P24", "P25", "P100"}) {
            check("client: " + p + " applied", "applied".equals(Asm.state(p)), Asm.state(p));
        }
        // The Chunk Updates option is the setting in force at every look (1.7.0); the config follows it.
        com.exiledradio.backportcore.presentation.option.CycleOption updates = com.exiledradio.backportcore.presentation.Presentation.PRIORITIZE_CHUNK_UPDATES;
        String mode = updates.get();
        try {
            for (com.exiledradio.backportcore.CoreConfig.BlockUpdates m : com.exiledradio.backportcore.CoreConfig.BlockUpdates.values()) {
                updates.set(m.name().toLowerCase(java.util.Locale.ROOT));
                check("client: P17 " + m + ": the config follows the option", com.exiledradio.backportcore.CoreConfig.rendering.blockUpdates == m,
                        com.exiledradio.backportcore.CoreConfig.rendering.blockUpdates);
                double d = com.exiledradio.backportcore.render.client.ChunkRebuildHooks.nearbyDistanceSq(768.0D);
                check("client: P17 " + m + ": near-camera distance rule " + (m == com.exiledradio.backportcore.CoreConfig.BlockUpdates.NEARBY ? "kept" : "off"),
                        m == com.exiledradio.backportcore.CoreConfig.BlockUpdates.NEARBY ? d == 768.0D : d <= 0.0D, d);
            }
        } finally {
            updates.set(mode);
        }
        check("client: the vanilla asset pack is in", com.exiledradio.backportcore.presentation.client.VanillaAssetPack.isInstalled());
        net.minecraft.client.resources.IResource logo = mc.getResourceManager().getResource(new net.minecraft.util.ResourceLocation("textures/gui/title/minecraft.png"));
        check("client: minecraft:textures/gui/title/minecraft.png comes from Core's pack", "backportcore:vanilla_by_version".equals(logo.getResourcePackName()),
                logo.getResourcePackName());
        net.minecraft.client.resources.IResource widgets = mc.getResourceManager().getResource(new net.minecraft.util.ResourceLocation("textures/gui/icons.png"));
        check("client: an asset no version replaces is vanilla's", !"backportcore:vanilla_by_version".equals(widgets.getResourcePackName()), widgets.getResourcePackName());
        check("client: vanilla text newest wins (1.16 over 1.14)", "sixteen".equals(net.minecraft.client.resources.I18n.format("selftest.reworded")),
                net.minecraft.client.resources.I18n.format("selftest.reworded"));
        check("client: a vanilla key only 1.14 rewords is 1.14's", "Quit Game (1.14 test)".equals(net.minecraft.client.resources.I18n.format("menu.quit")),
                net.minecraft.client.resources.I18n.format("menu.quit"));
        check("client: a vanilla key 1.16 rewords is 1.16's", "Options... (1.16 test)".equals(net.minecraft.client.resources.I18n.format("menu.options")));
        check("client: and the server-side translation map agrees", "sixteen".equals(net.minecraft.util.text.translation.I18n.translateToLocal("selftest.reworded")));
        check("client: the startup screen drew 1.16's revision at the end of loading",
                com.exiledradio.backportcore.presentation.client.StartupScreen.frames > 0
                        && com.exiledradio.backportcore.presentation.client.StartupScreen.lastDrawn == com.exiledradio.backportcore.presentation.VanillaRevisions.Startup.STUDIOS_1_16,
                com.exiledradio.backportcore.presentation.client.StartupScreen.frames + " " + com.exiledradio.backportcore.presentation.client.StartupScreen.lastDrawn);
        check("client: and is gone after two seconds", !com.exiledradio.backportcore.presentation.client.StartupScreen.showing());
        // A load whose end is followed by seconds of other mods' load-complete work (JEI's start) before a frame: the
        // two seconds start with the first frame, not with the load's end (1.6.0).
        com.exiledradio.backportcore.presentation.client.StartupScreen.startForTest();
        Thread.sleep(2200L);
        check("client: the startup screen still waits for its first frame after 2.2 s with none drawn",
                com.exiledradio.backportcore.presentation.client.StartupScreen.pendingForTest()
                        && com.exiledradio.backportcore.presentation.client.StartupScreen.opaque()
                        && com.exiledradio.backportcore.presentation.client.StartupScreen.fadeStartForTest() < 0,
                com.exiledradio.backportcore.presentation.client.StartupScreen.fadeStartForTest());
        com.exiledradio.backportcore.presentation.client.StartupScreen.stopForTest();
        check("client: the first title screen faded in (1.13)", com.exiledradio.backportcore.presentation.client.TitleScreenExtras.fadeFramesForTests() > 0
                && com.exiledradio.backportcore.presentation.client.TitleScreenExtras.fadeDone(), com.exiledradio.backportcore.presentation.client.TitleScreenExtras.fadeFramesForTests());
        List<GuiButton> tb = buttons(mc.currentScreen);
        GuiButton icon = null;
        for (GuiButton b : tb) {
            if (b instanceof com.exiledradio.backportcore.presentation.client.TitleScreenExtras.IconButton) {
                icon = b;
            }
        }
        GuiButton language = find(tb, 5);
        check("client: the title screen has 1.14's Accessibility button, mirroring Language", icon != null && language != null
                && icon.y == language.y && icon.x == mc.currentScreen.width / 2 + 104, icon == null ? "none" : icon.x + "," + icon.y);
        check("client: 1.15's white button text", PresentationHooks.buttonTextColor(14737632) == 0xFFFFFF && PresentationHooks.buttonTextColor(10526880) == 10526880);
        check("client: Core's in-game music ticker is in place (a step is registered)", mc.getMusicTicker() instanceof com.exiledradio.backportcore.presentation.client.GameMusic.CoreTicker,
                mc.getMusicTicker().getClass().getName());
        check("client: the music step is asked every tick, even at the menu", musicAsks > 100, musicAsks);
        missingMusic(mc);
        check("client: the menu music still comes from the pool through Core's ticker", MenuMusicPlayer.lastPickForTests() != null);
        List<String> tip = com.exiledradio.backportcore.presentation.client.OptionTooltips.lines("one\\ntwo");
        check("client: a tooltip keeps its line breaks", tip.size() == 2 && "two".equals(tip.get(1)), tip);
        List<String> debugSteps = new java.util.ArrayList<String>();
        for (String n : com.exiledradio.backportcore.presentation.client.DebugText.steps().names(Presentation.newest())) {
            if (n.contains("selftest")) {
                debugSteps.add(n); // Core's own steps (1.4.7) aside
            }
        }
        check("client: the debug text runs oldest version first", debugSteps.equals(java.util.Arrays.asList("1.14 selftest older", "1.16 selftest line")),
                com.exiledradio.backportcore.presentation.client.DebugText.steps().names(Presentation.newest()));
    }

    /** A step's track without any file on this PC leaves the track before it; one silent on purpose is taken. */
    private static void missingMusic(Minecraft mc) {
        net.minecraft.util.ResourceLocation lacking = new net.minecraft.util.ResourceLocation("backportcore_selftest", "selftest.music_lacking");
        net.minecraft.util.ResourceLocation silent = new net.minecraft.util.ResourceLocation("backportcore_selftest", "selftest.music_silent");
        com.exiledradio.backportcore.presentation.client.GameMusic.Track before =
                com.exiledradio.backportcore.presentation.client.GameMusic.situational(mc, null);
        musicPick = new net.minecraft.util.SoundEvent(lacking);
        com.exiledradio.backportcore.presentation.client.GameMusic.Track t = com.exiledradio.backportcore.presentation.client.GameMusic.situational(mc, null);
        check("client: music whose files are missing gives way to the track before it", t.name().equals(before.name()) && t.minDelay == before.minDelay
                && !t.replaceCurrent, before + " -> " + t);
        musicPick = new net.minecraft.util.SoundEvent(silent);
        t = com.exiledradio.backportcore.presentation.client.GameMusic.situational(mc, null);
        check("client: music listed with no sounds (1.16's warped forest) stays silent", t.name().equals(silent), t);
        musicPick = null;
    }

    private static void multiplayerWarning(Minecraft mc) throws Exception {
        GuiScreen menu = mc.currentScreen;
        com.exiledradio.backportcore.presentation.option.OptionStore.put(com.exiledradio.backportcore.presentation.client.TitleScreenExtras.SKIP_WARNING, "false");
        mc.displayGuiScreen(new net.minecraft.client.gui.GuiMultiplayer(menu));
        check("client: Multiplayer from the title screen shows the warning first",
                mc.currentScreen instanceof com.exiledradio.backportcore.presentation.client.MultiplayerWarningScreen, mc.currentScreen);
        GuiScreen warning = mc.currentScreen;
        List<GuiButton> wb = buttons(warning);
        check("client: the warning has Proceed, Back and the check box", wb.size() == 3, describe(wb));
        java.lang.reflect.Method action = ReflectionHelper.findMethod(GuiScreen.class, "actionPerformed", "func_146284_a", GuiButton.class);
        action.invoke(warning, find(wb, 2));
        action.invoke(warning, find(wb, 0));
        check("client: Proceed opens the server list", mc.currentScreen instanceof net.minecraft.client.gui.GuiMultiplayer, mc.currentScreen);
        check("client: the ticked box is remembered", "true".equals(com.exiledradio.backportcore.presentation.option.OptionStore.get(
                com.exiledradio.backportcore.presentation.client.TitleScreenExtras.SKIP_WARNING)));
        mc.displayGuiScreen(menu);
        mc.displayGuiScreen(new net.minecraft.client.gui.GuiMultiplayer(menu));
        check("client: after that the server list opens straight away", mc.currentScreen instanceof net.minecraft.client.gui.GuiMultiplayer, mc.currentScreen);
        mc.displayGuiScreen(menu);
        com.exiledradio.backportcore.presentation.option.OptionStore.put(com.exiledradio.backportcore.presentation.client.TitleScreenExtras.SKIP_WARNING, "false");
    }

    private static void finishWorld(Minecraft mc) throws Exception {
        check("client: P13: Core's chat drew (1.14 and later)", com.exiledradio.backportcore.presentation.client.ChatRenderer.framesForTests() > 0,
                com.exiledradio.backportcore.presentation.client.ChatRenderer.framesForTests());
        check("client: the held line came out after the delay", com.exiledradio.backportcore.presentation.client.ChatRenderer.queued() == 0,
                com.exiledradio.backportcore.presentation.client.ChatRenderer.queued());
        Presentation.CHAT_DELAY.set(0.0);
        check("client: the debug text steps ran while F3 showed", debugEdits > 0
                && com.exiledradio.backportcore.presentation.client.DebugText.framesForTests() > 0, debugEdits);
        check("client: P15/P16: the sky and cloud steps were asked", skyAsks > 0 && cloudAsks > 0, "sky " + skyAsks + " clouds " + cloudAsks);
        check("client: the cloud step moves the cloud layer too", PresentationHooks.cloudLayer(128.0D) == mc.world.provider.getCloudHeight() + 64.0F,
                PresentationHooks.cloudLayer(128.0D));
        check("client: the in-game music choice was made", com.exiledradio.backportcore.presentation.client.GameMusic.lastChoiceForTests() != null,
                com.exiledradio.backportcore.presentation.client.GameMusic.lastChoiceForTests());

        // Another mod's button in 1.12.2's free row (a "Cheats: ON" toggle) moves below Core's layout.
        CheatsButtonMod cheatsMod = new CheatsButtonMod();
        MinecraftForge.EVENT_BUS.register(cheatsMod);
        net.minecraft.client.gui.GuiIngameMenu pause = new net.minecraft.client.gui.GuiIngameMenu();
        mc.displayGuiScreen(pause);
        MinecraftForge.EVENT_BUS.unregister(cheatsMod);
        List<GuiButton> pb = buttons(pause);
        GuiButton cheats = find(pb, 9876);
        boolean clear = cheats != null;
        for (GuiButton b : pb) {
            if (cheats != null && b != cheats && b.visible && b.x < cheats.x + cheats.width && cheats.x < b.x + b.width
                    && b.y < cheats.y + cheats.height && cheats.y < b.y + b.height) {
                clear = false;
            }
        }
        GuiButton quitRow = find(pb, 1);
        check("client: pause menu: another mod's button in 1.12.2's free row moves below Save and Quit, overlapping nothing",
                clear && quitRow != null && cheats.y == quitRow.y + quitRow.height + 4
                        && com.exiledradio.backportcore.presentation.client.MenuScreens.movedForeignForTests() == 1, describe(pb));
        pb.remove(cheats);
        int top = pause.height / 4 - 16;
        GuiButton feedback = null;
        GuiButton bugs = null;
        for (GuiButton b : pb) {
            if (b instanceof OptionWidgets.Action && b.y == top + 72) {
                if (b.x == pause.width / 2 - 102) {
                    feedback = b;
                } else if (b.x == pause.width / 2 + 4) {
                    bugs = b;
                }
            }
        }
        GuiButton back = find(pb, 4);
        GuiButton mods = find(pb, 12);
        GuiButton quit = find(pb, 1);
        check("client: pause menu: Give Feedback and Report Bugs side by side, 204 wide grid",
                feedback != null && bugs != null && back != null && back.width == 204 && back.x == pause.width / 2 - 102, describe(pb));
        check("client: pause menu: Forge's Mods row, full width under Options and Open to LAN (Forge 1.19.2+)",
                mods != null && mods.y == top + 120 && mods.x == pause.width / 2 - 102 && mods.width == 204
                        && net.minecraft.client.resources.I18n.format("fml.menu.mods").equals(mods.displayString), describe(pb));
        check("client: pause menu: Save and Quit one row lower, nothing below it", quit != null && quit.y == top + 144 && !below(pb, top + 144), describe(pb));
        check("client: Report Bugs opens the configured link (Discord by default)",
                "https://discord.gg/kxQvMDJBTN".equals(com.exiledradio.backportcore.CoreConfig.presentation.reportBugsLink),
                com.exiledradio.backportcore.CoreConfig.presentation.reportBugsLink);
        mc.displayGuiScreen(null);

        // The system toast (the pause menu's Friends and Player Reporting): its size and addOrUpdate, by the version's rule.
        com.exiledradio.backportcore.presentation.client.SystemToasts.clear();
        boolean rewrap = com.exiledradio.backportcore.presentation.VanillaRevisions.systemToastRewrap();
        com.exiledradio.backportcore.presentation.client.SystemToasts.addOrUpdate("Friends", "Not available in this version");
        int[] toast = com.exiledradio.backportcore.presentation.client.SystemToasts.size();
        int text = Math.max(mc.fontRenderer.getStringWidth("Friends"), mc.fontRenderer.getStringWidth("Not available in this version"));
        int wide = rewrap ? Math.max(160, text) + 30 : Math.max(160, 30 + text);
        check("client: system toast: " + (rewrap ? "max(160, widest line) + 30" : "max(160, 30 + widest)") + " by 20 + 12 for a one-line message",
                toast != null && toast[0] == wide && toast[1] == 32, toast == null ? "none" : toast[0] + "x" + toast[1]);
        String longer = "A message longer than two hundred pixels, which splits onto a second line";
        com.exiledradio.backportcore.presentation.client.SystemToasts.addOrUpdate("Player Reporting", longer);
        int[] two = com.exiledradio.backportcore.presentation.client.SystemToasts.size();
        int lines = mc.fontRenderer.listFormattedStringToWidth(longer, 200).size();
        check("client: system toast: addOrUpdate keeps one toast; from 26.2 the message wraps at 200 and the width follows, before one line at the first width",
                two != null && "Player Reporting".equals(com.exiledradio.backportcore.presentation.client.SystemToasts.lastTitle)
                        && (rewrap ? two[0] <= 230 && two[0] > 190 && two[1] == 20 + 12 * lines : two[0] == wide && two[1] == 32),
                two == null ? "none" : two[0] + "x" + two[1] + (rewrap ? " (26.2)" : " (before 26.2)"));
        com.exiledradio.backportcore.presentation.client.SystemToasts.clear();

        java.lang.reflect.Method orderOf = com.exiledradio.backportcore.presentation.client.CreativeOrder.class.getDeclaredMethod("order", net.minecraft.util.ResourceLocation.class);
        orderOf.setAccessible(true);
        @SuppressWarnings("unchecked")
        java.util.Map<String, Integer> o = (java.util.Map<String, Integer>) orderOf.invoke(null, Presentation.creativeOrder());
        java.lang.reflect.Method rank = com.exiledradio.backportcore.presentation.client.CreativeOrder.class.getDeclaredMethod("rank", java.util.Map.class,
                net.minecraft.item.ItemStack.class);
        rank.setAccessible(true);
        int sword = (Integer) rank.invoke(null, o, new net.minecraft.item.ItemStack(net.minecraft.init.Items.DIAMOND_SWORD));
        int stone = (Integer) rank.invoke(null, o, new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.STONE));
        int granite = (Integer) rank.invoke(null, o, new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.STONE, 1, 1));
        int red = (Integer) rank.invoke(null, o, new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.WOOL, 1, 14));
        check("client: the creative order ranks by name@meta, then name, others last", sword == 0 && stone == 1 && red == 2 && granite == Integer.MAX_VALUE,
                sword + " " + stone + " " + red + " " + granite);
        net.minecraft.client.gui.inventory.GuiContainerCreative creative = new net.minecraft.client.gui.inventory.GuiContainerCreative(mc.player);
        mc.displayGuiScreen(creative);
        java.lang.reflect.Method setTab = ReflectionHelper.findMethod(net.minecraft.client.gui.inventory.GuiContainerCreative.class, "setCurrentCreativeTab",
                "func_147050_b", net.minecraft.creativetab.CreativeTabs.class);
        setTab.invoke(creative, net.minecraft.creativetab.CreativeTabs.COMBAT);
        int sortsBefore = com.exiledradio.backportcore.presentation.client.CreativeOrder.sortsForTests();
        MinecraftForge.EVENT_BUS.post(new net.minecraftforge.client.event.GuiScreenEvent.DrawScreenEvent.Pre(creative, 0, 0, 0.0F));
        net.minecraft.util.NonNullList<net.minecraft.item.ItemStack> items = ((net.minecraft.client.gui.inventory.GuiContainerCreative.ContainerCreative) creative.inventorySlots).itemList;
        check("client: the open creative tab is sorted by the newest order (the diamond sword first in Combat)",
                com.exiledradio.backportcore.presentation.client.CreativeOrder.sortsForTests() > sortsBefore && !items.isEmpty()
                        && items.get(0).getItem() == net.minecraft.init.Items.DIAMOND_SWORD, items.isEmpty() ? "empty" : items.get(0));
        mc.displayGuiScreen(null);
        modernCreativeOrder();
    }

    /** 26.4's creative order (order_26_4.txt): its new items where 26.4 lists them, and when it replaces 26.3's. */
    private static void modernCreativeOrder264() {
        net.minecraft.creativetab.CreativeTabs building = net.minecraft.creativetab.CreativeTabs.BUILDING_BLOCKS;
        net.minecraft.creativetab.CreativeTabs misc = net.minecraft.creativetab.CreativeTabs.MISC;
        int packed = ModernOrder.rank("26.4", building, "minecraft:packed_ice");
        int bricks = ModernOrder.rank("26.4", building, "minecraft:packed_ice_bricks");
        int chiseled = ModernOrder.rank("26.4", building, "minecraft:chiseled_packed_ice");
        int snow = ModernOrder.rank("26.4", building, "minecraft:snow_bricks");
        int calcite = ModernOrder.rank("26.4", building, "minecraft:calcite");
        int pillar = ModernOrder.rank("26.4", building, "minecraft:calcite_pillar");
        int polishedBrickWall = ModernOrder.rank("26.4", building, "minecraft:polished_calcite_brick_wall");
        check("client: 26.4 order: Building Blocks lists packed ice, its bricks, chiseled, snow bricks, then the calcite sets",
                packed >= 0 && bricks == packed + 1 && chiseled == packed + 5 && snow > chiseled && calcite > snow
                        && pillar == calcite + 1 && polishedBrickWall == calcite + 12,
                packed + " " + bricks + " " + chiseled + " " + snow + " " + calcite + " " + pillar + " " + polishedBrickWall);
        check("client: 26.4 order: 26.3's has none of them, and both list the oak log first",
                ModernOrder.rank("26.3", building, "minecraft:packed_ice_bricks") == -1
                        && ModernOrder.rank("26.3", building, "minecraft:packed_ice") >= 0
                        && ModernOrder.rank("26.4", building, "minecraft:oak_log") == 0 && ModernOrder.rank("26.3", building, "minecraft:oak_log") == 0);
        int snowball = ModernOrder.rank("26.4", misc, "minecraft:snowball");
        int iceBall = ModernOrder.rank("26.4", misc, "minecraft:ice_ball");
        int drowned = ModernOrder.rank("26.4", misc, "minecraft:drowned_spawn_egg");
        int frostbite = ModernOrder.rank("26.4", misc, "minecraft:frostbite_spawn_egg");
        int bounce = ModernOrder.rank("26.4", net.minecraft.creativetab.CreativeTabs.TOOLS, "minecraft:music_disc_bounce");
        int flurry = ModernOrder.rank("26.4", net.minecraft.creativetab.CreativeTabs.TOOLS, "minecraft:music_disc_flurry");
        check("client: 26.4 order: the ice ball after the snowball, the frostbite egg after the drowned's, Flurry after Bounce",
                iceBall == snowball + 1 && snowball >= 0 && frostbite == drowned + 1 && drowned >= 0 && flurry == bounce + 1 && bounce >= 0,
                snowball + " " + iceBall + " " + drowned + " " + frostbite + " " + bounce + " " + flurry);
        // Game Drops 1.1.0's 26.4 items are placed by name (CreativePlacement.place): each in its 1.19.2 tab, which
        // 26.4's order must list it in.
        String[] items = {"packed_ice_bricks", "packed_ice_brick_stairs", "packed_ice_brick_slab", "packed_ice_brick_wall",
                "chiseled_packed_ice", "snow_bricks", "snow_brick_stairs", "snow_brick_slab", "snow_brick_wall", "calcite_pillar",
                "calcite_stairs", "calcite_slab", "calcite_wall", "polished_calcite", "polished_calcite_stairs", "polished_calcite_slab",
                "polished_calcite_wall", "polished_calcite_bricks", "polished_calcite_brick_stairs", "polished_calcite_brick_slab",
                "polished_calcite_brick_wall", "brittle_ice", "icicle", "ice_crystal", "music_disc_flurry", "ice_ball", "frostbite_spawn_egg"};
        StringBuilder unlisted = new StringBuilder();
        for (String path : items) {
            String id = "minecraft:" + path;
            net.minecraft.creativetab.CreativeTabs tab = com.exiledradio.backportcore.creative.VanillaOrder.tab(id);
            if (tab == null || ModernOrder.rank("26.4", tab, id) < 0) {
                unlisted.append(id).append("; ");
            }
        }
        check("client: 26.4 order: every 26.4 item Game Drops places is listed in the tab it lands in", unlisted.length() == 0, unlisted);
        boolean at264 = com.exiledradio.backportcore.presentation.Presentation.isAtLeast(
                com.exiledradio.backportcore.presentation.LookArea.INVENTORY, "26.4");
        check("client: 26.4 order: the tabs read 26.4's once the inventory part looks like 26.4, else 26.3's",
                ModernOrder.version().equals(at264 ? "26.4" : "26.3")
                        && ModernOrder.rank(building, "minecraft:packed_ice_bricks") == (at264 ? bricks : -1), ModernOrder.version());
    }

    /** 26.3's creative order on 1.12.2's tabs (creative.client.ModernOrder), and that it only applies from 26.3. */
    private static void modernCreativeOrder() {
        net.minecraft.creativetab.CreativeTabs building = net.minecraft.creativetab.CreativeTabs.BUILDING_BLOCKS;
        net.minecraft.creativetab.CreativeTabs misc = net.minecraft.creativetab.CreativeTabs.MISC;
        net.minecraft.creativetab.CreativeTabs redstone = net.minecraft.creativetab.CreativeTabs.REDSTONE;
        int oakLog = ModernOrder.rank(building, "minecraft:oak_log");
        int stone = ModernOrder.rank(building, "minecraft:stone");
        int wool = ModernOrder.rank(building, "minecraft:white_wool");
        int grass = ModernOrder.rank(building, "minecraft:grass_block");
        check("client: 26.3 order: Building Blocks reads 26.3's Building Blocks, then Colored, then Natural (a log at its Building place)",
                oakLog == 0 && stone > oakLog && wool > stone && grass > wool, oakLog + " " + stone + " " + wool + " " + grass);
        int coal = ModernOrder.rank(misc, "minecraft:coal");
        int bucket = ModernOrder.rank(misc, "minecraft:bucket");
        int egg = ModernOrder.rank(misc, "minecraft:pig_spawn_egg");
        check("client: 26.3 order: Miscellaneous reads Ingredients first, then Tools & Utilities, spawn eggs last",
                coal >= 0 && bucket > coal && egg > bucket, coal + " " + bucket + " " + egg);
        int dust = ModernOrder.rank(redstone, "minecraft:redstone");
        int door = ModernOrder.rank(redstone, "minecraft:spruce_door");
        check("client: 26.3 order: Redstone reads Redstone Blocks first (redstone dust before the spruce door)",
                dust >= 0 && door > dust, dust + " " + door);
        check("client: 26.3 order: renamed ids are found (chain is 26.3's iron chain), unknown ones are not",
                ModernOrder.rank(building, "minecraft:chain") == ModernOrder.rank(building, "minecraft:iron_chain")
                        && ModernOrder.rank(building, "minecraft:chain") >= 0 && ModernOrder.rank(building, "minecraft:nonsense") == -1);
        modernCreativeOrder264();

        net.minecraft.item.Item other = null;
        for (net.minecraft.item.Item it : net.minecraft.item.Item.REGISTRY) {
            if (!"minecraft".equals(it.getRegistryName().getNamespace())) {
                other = it;
                break;
            }
        }
        net.minecraft.util.NonNullList<net.minecraft.item.ItemStack> list = net.minecraft.util.NonNullList.create();
        list.add(new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.GLASS));
        list.add(new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.STONE));
        list.add(new net.minecraft.item.ItemStack(other));
        list.add(new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.STONE, 1, 1));
        list.add(new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.PLANKS));
        list.add(new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.LOG));
        list.add(new net.minecraft.item.ItemStack(net.minecraft.init.Blocks.DIRT));
        CreativeTabsClient.sortModern(building, list, 1);
        StringBuilder got = new StringBuilder();
        for (net.minecraft.item.ItemStack s : list) {
            got.append(s.getItem().getRegistryName()).append('@').append(s.getMetadata()).append(' ');
        }
        check("client: 26.3 order: a tab is sorted from where it starts, 26.3's items first, another mod's after",
                got.toString().trim().equals("minecraft:glass@0 minecraft:log@0 minecraft:planks@0 minecraft:stone@0 minecraft:stone@1 "
                        + "minecraft:dirt@0 " + other.getRegistryName() + "@0"), got);

        if (!ModernOrder.installed()) {
            check("client: 26.3 order: no 26.3 backport installed, so it is off (the tabs' own listing is checked with Game Drops)",
                    !ModernOrder.active());
            return;
        }
        boolean was = com.exiledradio.backportcore.CoreConfig.lookAndFeel.inventory;
        try {
            com.exiledradio.backportcore.CoreConfig.lookAndFeel.inventory = true;
            net.minecraft.creativetab.CreativeTabs inArray = net.minecraft.creativetab.CreativeTabs.CREATIVE_TAB_ARRAY[building.getIndex()];
            net.minecraft.util.NonNullList<net.minecraft.item.ItemStack> modern = net.minecraft.util.NonNullList.create();
            inArray.displayAllRelevantItems(modern);
            com.exiledradio.backportcore.CoreConfig.lookAndFeel.inventory = false;
            net.minecraft.util.NonNullList<net.minecraft.item.ItemStack> old = net.minecraft.util.NonNullList.create();
            inArray.displayAllRelevantItems(old);
            check("client: 26.3 order: with 26.3 installed Building Blocks starts with the oak log; with the inventory part off, stone (1.12.2's)",
                    ModernOrder.active() == false && !modern.isEmpty() && !old.isEmpty()
                            && modern.get(0).getItem() == net.minecraft.item.Item.getItemFromBlock(net.minecraft.init.Blocks.LOG)
                            && old.get(0).getItem() == net.minecraft.item.Item.getItemFromBlock(net.minecraft.init.Blocks.STONE)
                            && modern.size() == old.size(), (modern.isEmpty() ? "empty" : modern.get(0)) + " / " + (old.isEmpty() ? "empty" : old.get(0)));
        } finally {
            com.exiledradio.backportcore.CoreConfig.lookAndFeel.inventory = was;
        }
    }

    private static void backups(Minecraft mc) {
        try {
            File out = new File(mc.gameDir, "selftest-backups");
            FileUtils.deleteDirectory(out);
            long size = com.exiledradio.backportcore.presentation.client.WorldBackups.backup(new File(mc.gameDir, "saves"), WORLD, out);
            File[] zips = out.listFiles();
            boolean named = zips != null && zips.length == 1 && zips[0].getName().matches("\\d{4}-\\d\\d-\\d\\d_\\d\\d-\\d\\d-\\d\\d_" + WORLD + "\\.zip");
            boolean hasLevel = false;
            if (named) {
                try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(zips[0])) {
                    hasLevel = z.getEntry(WORLD + "/level.dat") != null && z.getEntry(WORLD + "/session.lock") == null;
                }
            }
            check("client: Make Backup zips the world as 1.13 names it, level.dat in, session.lock out", size > 0 && named && hasLevel,
                    zips == null ? "none" : java.util.Arrays.toString(zips));
        } catch (Exception e) {
            SelfTestRunner.fail("client: backup threw", e.toString());
        }
    }

    private static String splash(GuiMainMenu menu) {
        try {
            return (String) ReflectionHelper.findField(GuiMainMenu.class, "splashText", "field_73975_c").get(menu);
        } catch (Exception e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static List<GuiButton> buttons(GuiScreen screen) throws Exception {
        return (List<GuiButton>) ReflectionHelper.findField(GuiScreen.class, "buttonList", "field_146292_n").get(screen);
    }

    /** Another mod's pause-menu button, placed as 1.12.2's layout leaves room for it. */
    public static final class CheatsButtonMod {
        @net.minecraftforge.fml.common.eventhandler.SubscribeEvent
        public void onInit(net.minecraftforge.client.event.GuiScreenEvent.InitGuiEvent.Post e) {
            if (e.getGui() instanceof net.minecraft.client.gui.GuiIngameMenu) {
                e.getButtonList().add(new GuiButton(9876, e.getGui().width / 2 - 100, e.getGui().height / 4 + 72 - 16, 200, 20, "Cheats: ON"));
            }
        }
    }

    private static boolean below(List<GuiButton> buttons, int y) {
        for (GuiButton b : buttons) {
            if (b.visible && b.y > y) {
                return true;
            }
        }
        return false;
    }

    private static GuiButton find(List<GuiButton> buttons, int id) {
        for (GuiButton b : buttons) {
            if (b.id == id) {
                return b;
            }
        }
        return null;
    }

    private static String describe(List<GuiButton> buttons) {
        StringBuilder s = new StringBuilder();
        for (GuiButton b : buttons) {
            s.append(b.id).append('@').append(b.x).append(',').append(b.y).append(' ');
        }
        return s.toString().trim();
    }
    private int bookTicks;
    private boolean bookAdded;

    /**
     * A modded screen (as Village & Pillage's book editor) draws a texture with transparent parts right after
     * drawDefaultBackground: the alpha test must be on there, as vanilla's gradient leaves it, or the parts draw white.
     *
     * @return true once checked
     */
    private boolean bookChecked(Minecraft mc) {
        if (this.bookTicks == 0) {
            // 1.20.5's menu background only runs with a 1.20.5 backport: a dummy one for this check, removed after.
            this.bookAdded = !com.exiledradio.backportcore.presentation.Presentation.isAtLeast("1.20.5");
            if (this.bookAdded) {
                com.exiledradio.backportcore.presentation.Presentation.version("1.20.5");
            }
            BookLike.blursBefore = com.exiledradio.backportcore.presentation.client.MenuBackground.blurFramesForTests();
            mc.displayGuiScreen(new BookLike());
        }
        if (++this.bookTicks < 10) {
            return false;
        }
        if (this.bookTicks == 10) {
            check("client: the alpha test is on after the in-world menu background (book textures not drawn white)",
                    BookLike.frames > 0 && BookLike.alphaOff == 0, BookLike.frames + " frames, " + BookLike.alphaOff
                            + " with the alpha test off, blurred " + (com.exiledradio.backportcore.presentation.client.MenuBackground.blurFramesForTests() > BookLike.blursBefore));
            mc.displayGuiScreen(null);
            if (this.bookAdded) {
                try {
                    java.lang.reflect.Field f = com.exiledradio.backportcore.presentation.Presentation.class.getDeclaredField("VERSIONS");
                    f.setAccessible(true);
                    ((java.util.Map<?, ?>) f.get(null)).remove(com.exiledradio.backportcore.presentation.GameVersion.parse("1.20.5"));
                } catch (ReflectiveOperationException e) {
                    check("client: the dummy 1.20.5 is removed after the book check", false, e);
                }
            }
        }
        return true;
    }

    /** A plain modded screen that draws over drawDefaultBackground, as Village & Pillage's book editor does. */
    static final class BookLike extends net.minecraft.client.gui.GuiScreen {
        static volatile int frames, alphaOff, blursBefore;

        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            this.drawDefaultBackground();
            frames++;
            if (!org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_ALPHA_TEST)) {
                alphaOff++;
            }
            super.drawScreen(mouseX, mouseY, partialTicks);
        }

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }
    }
}
