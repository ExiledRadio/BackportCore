package com.exiledradio.backportcore.selftest.soundask;

import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.settings.Family;
import com.exiledradio.backportcore.settings.Updates;
import com.exiledradio.backportcore.sound.client.MojangSoundPrompt;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.audio.SoundEventAccessor;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.gui.ChatLine;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiDisconnected;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MouseHelper;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.FMLClientHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLConstructionEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Beside a release jar in a real client, hands off: waits for Core's question about Mojang's sounds, clicks an answer
 * ({@code -Dsoundask.click=get|never|none}) as the chat screen does, or with {@code auto} waits for the
 * download that asks nothing, and says which sounds have a file. The music comes after the other sounds: with
 * {@code -Dsoundask.disc=<sound>} it waits for that too, and tries the disc before and with the game menu open.
 * {@code -Dsoundask.proxy=<port>} sends the game's downloads through a proxy on this PC, a slow one for one. In a flat world, or on
 * a server ({@code -Dsoundask.server=host:port}). It never holds or moves the mouse: the game's mouse helper does nothing.
 */
@Mod(modid = "soundask", name = "Sound question check", version = "1", clientSideOnly = true, acceptableRemoteVersions = "*")
public final class SoundAskMod {

    private static final String CLICK = System.getProperty("soundask.click", "none");
    private static final String SERVER = System.getProperty("soundask.server", "");
    private static final int STAY = Integer.getInteger("soundask.stay", 200);
    /** One per backport, and one of 1.12.2's own. */
    private static final String[] PLAY = {"backportcore:entity.goat.ambient", "netherupdatebackport:entity.hoglin.ambient",
        "trickytrialsbackport:block.tuff.break", "wildupdatebackport:block.mangrove_roots.break", "minecraft:entity.cow.ambient"};

    private static final String DISC = System.getProperty("soundask.disc", "");

    private int stage;
    private int ticks;
    private int others;
    private String shot;

    @Mod.EventHandler
    public void construct(FMLConstructionEvent event) {
        MinecraftForge.EVENT_BUS.register(this);
        Minecraft.getMinecraft().mouseHelper = new Still();
        say("the mouse is left alone");
        Integer proxy = Integer.getInteger("soundask.proxy");
        if (proxy != null) {
            try {
                for (java.lang.reflect.Field f : Minecraft.class.getDeclaredFields()) {
                    if (f.getType() == java.net.Proxy.class) {
                        f.setAccessible(true);
                        f.set(Minecraft.getMinecraft(), new java.net.Proxy(java.net.Proxy.Type.HTTP, new java.net.InetSocketAddress("127.0.0.1", proxy)));
                        say("downloads go through port " + proxy);
                    }
                }
            } catch (IllegalAccessException e) {
                say("FAIL " + e);
            }
        }
    }

    /** Never holds the mouse, never moves it, never hears it. */
    private static final class Still extends MouseHelper {
        @Override
        public void grabMouseCursor() {
        }

        @Override
        public void ungrabMouseCursor() {
        }

        @Override
        public void mouseXYChange() {
            this.deltaX = 0;
            this.deltaY = 0;
        }
    }

    private static void say(String s) {
        System.out.println("SOUNDASK " + s);
    }

    private void next(int to) {
        this.stage = to;
        this.ticks = 0;
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (!(mc.mouseHelper instanceof Still)) {
            // The game makes its own after the mods are made.
            mc.mouseHelper = new Still();
        }
        mc.gameSettings.pauseOnLostFocus = false;
        this.ticks++;
        try {
            step(mc);
        } catch (Exception e) {
            say("FAIL " + e);
            e.printStackTrace();
            quit(mc);
        }
    }

    private void quit(Minecraft mc) {
        say("DONE");
        mc.shutdown();
        next(99);
    }

    private void step(Minecraft mc) throws Exception {
        if (mc.world != null) {
            for (EntityPlayer p : mc.world.playerEntities) {
                this.others = Math.max(this.others, p == mc.player ? 0 : 1);
            }
        }
        if (mc.currentScreen instanceof GuiDisconnected && this.stage < 90) {
            ITextComponent why = ReflectionHelper.getPrivateValue(GuiDisconnected.class, (GuiDisconnected) mc.currentScreen, "message", "field_146304_f");
            say("FAIL disconnected: " + why.getUnformattedText());
            quit(mc);
            return;
        }
        switch (this.stage) {
            case 0:
                if (mc.currentScreen != null && mc.currentScreen.getClass().getName().contains("AccessibilityOnboarding")) {
                    mc.displayGuiScreen(new GuiMainMenu());
                }
                if (!(mc.currentScreen instanceof GuiMainMenu) || this.ticks < 200) {
                    break;
                }
                for (Family.Member m : Updates.outdated()) {
                    say("update notice: " + m.modid + " " + Updates.newer(m.modid));
                }
                say("update notices: " + Updates.outdated().size());
                mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                if (SERVER.isEmpty()) {
                    mc.launchIntegratedServer("soundask", "soundask", new WorldSettings(1L, GameType.CREATIVE, false, false, WorldType.FLAT));
                } else {
                    String[] at = SERVER.split(":");
                    FMLClientHandler.instance().connectToServerAtStartup(at[0], Integer.parseInt(at[1]));
                }
                next(1);
                break;
            case 1:
                if (mc.world == null || mc.player == null) {
                    if (this.ticks > 4800) {
                        say("FAIL no world");
                        quit(mc);
                    }
                    break;
                }
                if (this.ticks < 40) {
                    break;
                }
                next(2);
                break;
            case 2:
                if (CLICK.equals("auto")) {
                    automatic(mc);
                    break;
                }
                if (!MojangSoundPrompt.lastSaidForTests().isEmpty()) {
                    say("asked: " + MojangSoundPrompt.lastSaidForTests());
                    say("files before the answer: " + files(new File(mc.gameDir, "backportcore/assets")));
                    count(mc, "before");
                    this.shot = "soundask-question";
                    next(3);
                } else if (this.ticks > 400) {
                    say("not asked; assets.downloadSounds=" + CoreConfig.assets.downloadSounds);
                    count(mc, "now");
                    next(5);
                }
                break;
            case 3:
                if (this.ticks < 20) {
                    break;
                }
                if (CLICK.equals("none")) {
                    next(5);
                    break;
                }
                String was = MojangSoundPrompt.lastSaidForTests();
                GuiChat chat = new GuiChat();
                mc.displayGuiScreen(chat);
                boolean hit = click(mc, chat, CLICK.equals("get") ? MojangSoundPrompt.GET : MojangSoundPrompt.NEVER);
                mc.displayGuiScreen(null);
                say((hit ? "clicked " : "FAIL found nothing to click for ") + CLICK + "; then: " + MojangSoundPrompt.lastSaidForTests());
                if (!hit || was.equals(MojangSoundPrompt.lastSaidForTests())) {
                    say("FAIL no answer");
                }
                this.shot = "soundask-answer";
                next(4);
                break;
            case 4:
                if (CLICK.equals("never") && this.ticks > 60) {
                    say("assets.downloadSounds=" + CoreConfig.assets.downloadSounds + ", files: " + files(new File(mc.gameDir, "backportcore/assets")));
                    next(5);
                } else if (CLICK.equals("get")) {
                    String key = MojangSoundPrompt.lastSaidForTests();
                    boolean ended = key.equals(I("done")) || key.equals(I("failed"));
                    if (ended && this.ticks > 100 || this.ticks > 12000) {
                        say((ended ? "ended: " : "FAIL did not end: ") + key + ", files: " + files(new File(mc.gameDir, "backportcore/assets")));
                        count(mc, "after");
                        this.shot = "soundask-end";
                        next(5);
                    }
                }
                break;
            case 5:
                if (this.ticks % 20 == 10 && this.ticks / 20 < PLAY.length) {
                    play(mc, PLAY[this.ticks / 20]);
                }
                // The sound thread starts it some ticks later: looked at each tick until the next one.
                if (playing != null && mc.getSoundHandler().isSoundPlaying(playing)) {
                    say("plays " + playingName + ": true");
                    playing = null;
                } else if (playing != null && this.ticks % 20 == 8) {
                    say("plays " + playingName + ": false");
                    playing = null;
                }
                if (this.ticks > Math.max(STAY, 20 * PLAY.length + 20)) {
                    if (!DISC.isEmpty()) {
                        say("music still on its way: " + downloading());
                        next(6);
                        break;
                    }
                    say("in the world at the end: " + (mc.world != null) + ", another player seen: " + (this.others > 0));
                    quit(mc);
                }
                break;
            case 6:
                if (downloading() && this.ticks < 12000) {
                    this.ticks = Math.min(this.ticks, 11000);
                    break;
                }
                say("music is in, files: " + files(new File(mc.gameDir, "backportcore/assets")) + ", " + DISC + " has a file: " + has(mc, DISC));
                next(7);
                break;
            case 7:
                if (this.ticks < 100) {
                    break;
                }
                say("5 s on, no menu open: " + DISC + " has a file: " + has(mc, DISC));
                mc.displayGuiScreen(new net.minecraft.client.gui.GuiIngameMenu());
                next(8);
                break;
            case 8:
                if (this.ticks == 40) {
                    say("game menu open: " + DISC + " has a file: " + has(mc, DISC));
                    count(mc, "at the end");
                    mc.displayGuiScreen(null);
                } else if (this.ticks == 60) {
                    play(mc, DISC);
                } else if (this.ticks > 60 && (mc.getSoundHandler().isSoundPlaying(playing) || this.ticks > 160)) {
                    say("plays " + DISC + ": " + mc.getSoundHandler().isSoundPlaying(playing));
                    quit(mc);
                }
                break;
            default:
                break;
        }
    }

    private static boolean has(Minecraft mc, String event) {
        SoundEventAccessor a = mc.getSoundHandler().getAccessor(new ResourceLocation(event));
        return a != null && a.getWeight() > 0;
    }

    private static boolean downloading() throws Exception {
        java.lang.reflect.Method m = Class.forName("com.exiledradio.backportcore.sound.client.MojangAssets").getDeclaredMethod("running");
        m.setAccessible(true);
        return (Boolean) m.invoke(null);
    }

    private String heard = "";

    /** The download that starts by itself: every line it puts in chat, until it ends or 20 s pass with none. */
    private void automatic(Minecraft mc) {
        String now = MojangSoundPrompt.lastSaidForTests();
        if (!now.equals(this.heard)) {
            this.heard = now;
            say("chat: " + now);
        }
        boolean ended = now.equals(I("done")) || now.equals(I("failed.always"));
        if (ended && this.ticks > 60 || now.isEmpty() && this.ticks > 400 || this.ticks > 12000) {
            say((ended ? "ended" : now.isEmpty() ? "nothing said" : "FAIL did not end") + "; assets.downloadSounds=" + CoreConfig.assets.downloadSounds
                    + ", files: " + files(new File(mc.gameDir, "backportcore/assets")));
            count(mc, "now");
            this.shot = "soundask-auto";
            next(5);
        }
    }

    private static String I(String key) {
        return net.minecraft.client.resources.I18n.format("backportcore.mojangsounds." + key);
    }

    private static PositionedSoundRecord playing;
    private static String playingName;

    private static void play(Minecraft mc, String event) {
        SoundEvent e = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation(event));
        if (e == null) {
            return;
        }
        playing = PositionedSoundRecord.getMasterRecord(e, 1.0F);
        playingName = event;
        mc.getSoundHandler().playSound(playing);
    }

    /** Clicks the part of a chat line that runs the command, as the chat screen does. */
    private static boolean click(Minecraft mc, GuiScreen screen, String command) {
        List<ChatLine> lines = ReflectionHelper.getPrivateValue(GuiNewChat.class, mc.ingameGUI.getChatGUI(), "chatLines", "field_146252_h");
        for (ChatLine line : lines) {
            for (ITextComponent part : line.getChatComponent()) {
                if (part.getStyle().getClickEvent() != null && command.equals(part.getStyle().getClickEvent().getValue())) {
                    return screen.handleComponentClick(part);
                }
            }
        }
        return false;
    }

    private static int files(File dir) {
        File[] all = dir.listFiles();
        int n = 0;
        if (all != null) {
            for (File f : all) {
                n += f.isDirectory() ? files(f) : 1;
            }
        }
        return n;
    }

    /** Which registered sounds have something to play, by mod. */
    private static void count(Minecraft mc, String when) {
        SoundHandler h = mc.getSoundHandler();
        Map<String, int[]> by = new TreeMap<String, int[]>();
        for (ResourceLocation id : ForgeRegistries.SOUND_EVENTS.getKeys()) {
            int[] n = by.computeIfAbsent(id.getNamespace(), k -> new int[2]);
            SoundEventAccessor a = h.getAccessor(id);
            n[a != null && a.getWeight() > 0 ? 0 : 1]++;
        }
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, int[]> e : by.entrySet()) {
            b.append(' ').append(e.getKey()).append(' ').append(e.getValue()[0]).append('/').append(e.getValue()[0] + e.getValue()[1]);
        }
        say(when + ", sounds with a file:" + b);
    }

    @SubscribeEvent
    public void render(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.END && this.shot != null) {
            Minecraft mc = Minecraft.getMinecraft();
            ScreenShotHelper.saveScreenshot(mc.gameDir, this.shot + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            this.shot = null;
        }
    }
}
