package com.exiledradio.backportcore.selftest.soundcheck;

import com.exiledradio.backportcore.presentation.Presentation;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.ISoundEventAccessor;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.client.audio.Sound;
import net.minecraft.client.audio.SoundEventAccessor;
import net.minecraft.client.audio.SoundHandler;
import net.minecraft.client.audio.SoundManager;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.resources.ResourcePackRepository;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.client.event.sound.PlaySoundSourceEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.io.FileUtils;
import org.apache.commons.io.IOUtils;

import paulscode.sound.Library;
import paulscode.sound.Source;
import paulscode.sound.SoundSystem;

import java.io.File;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import static com.exiledradio.backportcore.selftest.soundcheck.SoundCheckMod.check;
import static com.exiledradio.backportcore.selftest.soundcheck.SoundCheckMod.has;

/**
 * Every changed sound as it is really played. Each file of each event is started through {@code SoundManager}; the strength
 * and the reach are read back from the running sound system, and strength times the loudness of the file is compared
 * with 26.4's (expected.json: entries and measured loudness of Mojang's files, 1.12.2's and 26.4's, by
 * Workspaces/sounds-190/expected.py).
 */
@SideOnly(Side.CLIENT)
public final class ClientSounds {

    private static final String WORLD = "bc-soundcheck";
    private static final String PACK = "soundcheck-pack";
    /** 1 dB: Mojang's later files are encoded again, so they are never the same sample for sample. */
    private static final double SAME = 1.0D;

    interface Act {
        void run() throws Exception;
    }

    private static final class Step {
        final int after;
        final Act act;

        Step(int after, Act act) {
            this.after = after;
            this.act = act;
        }
    }

    /** One file of an event, played. */
    private static final class Played {
        String event;
        Sound sound;
        String uuid;
        double volume;
        double reach;
    }

    private static final Field ENTRIES = ReflectionHelper.findField(SoundEventAccessor.class, "accessorList", "field_188716_a");

    private final Deque<Step> steps = new ArrayDeque<Step>();
    private int ticks;
    private int stage;
    private JsonObject expected;
    private Map<String, List<Played>> played = new HashMap<String, List<Played>>();
    private Played starting;
    private boolean rainOnly;
    private final List<float[]> rain = new ArrayList<float[]>();
    private Map<String, String> vanillaLists;

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientSounds());
    }

    private void then(int after, Act act) {
        this.steps.add(new Step(after, act));
    }

    private static void server(Act act) throws Exception {
        MinecraftServer s = Minecraft.getMinecraft().getIntegratedServer();
        s.callFromMainThread((Callable<Object>) () -> {
            act.run();
            return null;
        }).get();
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        this.ticks++;
        try {
            if (this.stage == 0) {
                if (mc.currentScreen != null && mc.currentScreen.getClass().getName().contains("AccessibilityOnboarding")) {
                    mc.displayGuiScreen(new GuiMainMenu());
                }
                if (mc.currentScreen instanceof GuiMainMenu && this.ticks > 60) {
                    FileUtils.deleteDirectory(new File(mc.gameDir, "saves/" + WORLD));
                    mc.gameSettings.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                    mc.gameSettings.pauseOnLostFocus = false;
                    for (SoundCategory c : SoundCategory.values()) {
                        mc.gameSettings.setSoundLevel(c, 1.0F);
                    }
                    mc.gameSettings.setSoundLevel(SoundCategory.MUSIC, 0.0F);
                    // Every sound of the test is really played: quietly.
                    mc.gameSettings.setSoundLevel(SoundCategory.MASTER, 0.01F);
                    mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(20261214L, GameType.CREATIVE, false, false, WorldType.FLAT).enableCommands());
                    this.stage = 1;
                    this.ticks = 0;
                }
            } else if (this.stage == 1) {
                if (mc.world != null && mc.player != null && mc.currentScreen == null && this.ticks > 60) {
                    server(() -> {
                        MinecraftServer s = Minecraft.getMinecraft().getIntegratedServer();
                        for (String r : new String[] {"doDaylightCycle", "doMobSpawning", "doWeatherCycle"}) {
                            s.getWorld(0).getGameRules().setOrCreateGameRule(r, "false");
                        }
                        ServerSounds.run(s);
                    });
                    this.stage = 2;
                    this.ticks = 0;
                    plan();
                }
            } else if (this.stage == 2) {
                Step next = this.steps.peek();
                if (next == null) {
                    SoundCheckMod.done("client");
                    this.stage = 3;
                    mc.shutdown();
                } else if (this.ticks >= next.after) {
                    this.steps.poll();
                    this.ticks = 0;
                    next.act.run();
                }
            }
        } catch (Exception e) {
            SoundCheckMod.LOG.error("SOUNDCHECK client checks stopped", e);
            check("client checks ran to the end", false, e);
            SoundCheckMod.done("client");
            this.stage = 3;
            mc.shutdown();
        }
    }

    private void plan() throws Exception {
        try (InputStreamReader in = new InputStreamReader(ClientSounds.class.getResourceAsStream(
                "/assets/backportcore_selftest/soundcheck/expected.json"), StandardCharsets.UTF_8)) {
            this.expected = new JsonParser().parse(in).getAsJsonObject();
        }
        // The server's checks held the client up: let it catch up, or its ticks run faster than the sound thread.
        then(60, () -> SoundCheckMod.sounds(false));
        then(1, () -> this.vanillaLists = lists());
        table("off", false);
        then(1, () -> SoundCheckMod.sounds(true));
        table("on", true);
        then(1, this::otherMod);
        then(6, this::otherModRead);
        then(1, this::sliders);
        then(1, this::rain);
        then(1, this::packOn);
        then(20, this::packCheck);
        then(6, this::packRead);
        then(1, this::packOff);
        then(20, () -> {
            SoundCheckMod.sounds(false);
            Map<String, String> again = lists();
            check("off again: every sound list is exactly what it was", again.equals(this.vanillaLists), again.size() + " events");
            SoundCheckMod.sounds(true);
        });
    }

    /** Every event's sounds as the game holds them. */
    private static Map<String, String> lists() throws Exception {
        Map<String, String> out = new HashMap<String, String>();
        SoundHandler handler = Minecraft.getMinecraft().getSoundHandler();
        for (net.minecraft.util.SoundEvent e : net.minecraft.util.SoundEvent.REGISTRY) {
            SoundEventAccessor a = handler.getAccessor(e.getSoundName());
            if (a == null) {
                continue;
            }
            StringBuilder s = new StringBuilder();
            for (Object o : (List<?>) ENTRIES.get(a)) {
                if (o instanceof Sound) {
                    Sound x = (Sound) o;
                    s.append(x.getSoundLocation()).append(' ').append(x.getVolume()).append(' ').append(x.getPitch()).append(' ').append(x.getWeight())
                            .append(x.isStreaming()).append(';');
                } else {
                    s.append("event;");
                }
            }
            out.put(e.getSoundName().toString(), s.toString());
        }
        return out;
    }

    // ---------------------------------------------------------------------------------------------
    // Playing
    // ---------------------------------------------------------------------------------------------

    /** An event with the file picked for it, at volume 1 and where the player stands. */
    private static final class Exactly extends PositionedSound {
        private final Sound file;

        Exactly(ResourceLocation event, SoundCategory category, Sound file) {
            super(event, category);
            this.file = file;
            this.volume = 1.0F;
            this.pitch = 1.0F;
            this.xPosF = (float) Minecraft.getMinecraft().player.posX;
            this.yPosF = (float) Minecraft.getMinecraft().player.posY;
            this.zPosF = (float) Minecraft.getMinecraft().player.posZ;
        }

        @Override
        public SoundEventAccessor createAccessor(SoundHandler handler) {
            SoundEventAccessor a = super.createAccessor(handler);
            this.sound = this.file;
            return a;
        }
    }

    private Played play(ResourceLocation event, SoundCategory category, Sound file) {
        Played p = new Played();
        p.event = event.toString();
        p.sound = file;
        this.starting = p;
        Minecraft.getMinecraft().getSoundHandler().playSound(new Exactly(event, category, file));
        this.starting = null;
        return p;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void started(PlaySoundSourceEvent event) {
        if (this.starting != null) {
            this.starting.uuid = event.getUuid();
        }
    }

    private static SoundSystem system() {
        SoundManager m = ReflectionHelper.getPrivateValue(SoundHandler.class, Minecraft.getMinecraft().getSoundHandler(), "sndManager", "field_147694_f");
        return ReflectionHelper.getPrivateValue(SoundManager.class, m, "sndSystem", "field_148620_e");
    }

    private static void read(Played p) throws Exception {
        if (p.uuid == null) {
            return;
        }
        SoundSystem s = system();
        Field lib = SoundSystem.class.getDeclaredField("soundLibrary");
        lib.setAccessible(true);
        Source source = ((Library) lib.get(s)).getSource(p.uuid);
        if (source == null) {
            p.uuid = null;
            return;
        }
        p.volume = source.sourceVolume;
        p.reach = source.distOrRoll;
        s.stop(p.uuid);
    }

    private static List<Sound> files(ResourceLocation event) throws Exception {
        List<Sound> out = new ArrayList<Sound>();
        SoundEventAccessor a = Minecraft.getMinecraft().getSoundHandler().getAccessor(event);
        if (a != null) {
            for (Object o : (List<?>) ENTRIES.get(a)) {
                if (o instanceof Sound && ((Sound) o).getType() == Sound.Type.FILE) {
                    out.add((Sound) o);
                }
            }
        }
        return out;
    }

    private double loudness(String file) {
        JsonElement e = this.expected.getAsJsonObject("files").get(file);
        return e == null ? -1.0D : e.getAsDouble();
    }

    private static double db(double a) {
        return 20.0D * Math.log10(Math.max(a, 1.0E-9D));
    }

    /** {strength of the sound heard in dB, reach, pitch, share of the plays in thousandths}, loudest last. */
    private static List<double[]> sorted(List<double[]> l) {
        double total = 0.0D;
        for (double[] d : l) {
            total += d[3];
        }
        for (double[] d : l) {
            d[3] = Math.round(1000.0D * d[3] / total);
        }
        Collections.sort(l, (a, b) -> a[2] != b[2] ? Double.compare(a[2], b[2]) : Double.compare(a[0], b[0]));
        return l;
    }

    private static String show(List<double[]> l) {
        StringBuilder s = new StringBuilder();
        for (double[] d : l) {
            s.append(String.format(java.util.Locale.ROOT, "[%.1f dB, %.0f blocks, pitch %.2f, %.0f/1000]", d[0], d[1], d[2], d[3]));
        }
        return s.toString();
    }

    private void table(String name, boolean on) {
        then(2, () -> this.played.clear());
        JsonArray rows = this.expected.getAsJsonArray("rows");
        for (int i = 0; i < rows.size(); i++) {
            JsonObject row = rows.get(i).getAsJsonObject();
            ResourceLocation event = new ResourceLocation(row.get("event").getAsString());
            then(1, () -> {
                List<Played> l = new ArrayList<Played>();
                for (Sound s : files(event)) {
                    // Tricky Trials' own added cave sounds and the like are not vanilla's changed ones.
                    if (loudness(s.getSoundLocation().toString()) >= 0.0D) {
                        l.add(play(event, SoundCategory.BLOCKS, s));
                    }
                }
                this.played.put(event.toString(), l);
            });
            then(4, () -> {
                for (Played p : this.played.get(event.toString())) {
                    read(p);
                }
                compare(name, on, row, this.played.get(event.toString()));
            });
        }
    }

    private void compare(String name, boolean on, JsonObject row, List<Played> now) {
        boolean all = true;
        boolean any = false;
        boolean ua = false;
        boolean tt = false;
        for (JsonElement o : row.getAsJsonArray("owners")) {
            all &= has(o.getAsString());
            any |= has(o.getAsString());
            ua |= o.getAsString().equals("ua") && has("ua");
            tt |= o.getAsString().equals("tt") && has("tt");
        }
        String event = row.get("event").getAsString();
        List<double[]> is = new ArrayList<double[]>();
        for (Played p : now) {
            if (p.uuid == null) {
                check(name + ": " + event + " " + p.sound.getSoundLocation() + " plays", false, "no source");
                return;
            }
            is.add(new double[] {db(p.volume * loudness(p.sound.getSoundLocation().toString())), p.reach, p.sound.getPitch(), p.sound.getWeight()});
        }
        // The wooden doors have two owners: 1.13 the recordings, 1.19.3 the volume.
        boolean half = on && any && !all;
        JsonArray want = row.getAsJsonArray(on && (all || half && ua) ? "new" : "old");
        double times = half ? ua ? 1.0D / 0.9D : tt ? 0.9D : 1.0D : 1.0D;
        List<double[]> should = new ArrayList<double[]>();
        for (JsonElement e : want) {
            JsonArray a = e.getAsJsonArray();
            double v = a.get(1).getAsDouble() * times;
            should.add(new double[] {db(v * a.get(5).getAsDouble()), Math.max(v, 1.0D) * a.get(4).getAsDouble(), a.get(2).getAsDouble(), a.get(3).getAsDouble()});
        }
        sorted(is);
        sorted(should);
        double allowed = on && (all || half) ? SAME : 0.01D;
        boolean ok = is.size() == should.size();
        for (int i = 0; ok && i < is.size(); i++) {
            double[] x = is.get(i);
            double[] y = should.get(i);
            ok = Math.abs(x[0] - y[0]) <= allowed && Math.abs(x[1] - y[1]) < 0.01D && Math.abs(x[2] - y[2]) < 0.001D && Math.abs(x[3] - y[3]) <= 1.0D;
        }
        check(name + ": " + event + " is " + (on && all ? "26.4's" : on && any ? "its installed versions'" : "1.12.2's"), ok,
                "is " + show(is) + " should be " + show(should));
    }

    // ---------------------------------------------------------------------------------------------
    // Other mods, sliders, rain, packs
    // ---------------------------------------------------------------------------------------------

    private void otherMod() throws Exception {
        this.played.clear();
        ResourceLocation event = new ResourceLocation(SoundCheckMod.MOD_ID, "grass");
        List<Played> l = new ArrayList<Played>();
        for (Sound s : files(event)) {
            l.add(play(event, SoundCategory.BLOCKS, s));
        }
        this.played.put("other", l);
    }

    private void otherModRead() throws Exception {
        List<Played> l = this.played.get("other");
        for (Played p : l) {
            read(p);
        }
        check("another mod's event with vanilla's grass file is as that mod made it", l.size() == 1 && l.get(0).uuid != null && l.get(0).volume == 1.0D
                && l.get(0).reach == 16.0D, l.isEmpty() ? "not listed" : l.get(0).volume + ", " + l.get(0).reach + " blocks");
    }

    /** The volume SoundManager works out for an event's first sound on this slider. */
    private static float clamped(String event, SoundCategory category) throws Exception {
        SoundManager m = ReflectionHelper.getPrivateValue(SoundHandler.class, Minecraft.getMinecraft().getSoundHandler(), "sndManager", "field_147694_f");
        Method clamp = ReflectionHelper.findMethod(SoundManager.class, "getClampedVolume", "func_188770_e", ISound.class);
        ResourceLocation id = new ResourceLocation(event);
        Exactly s = new Exactly(id, category, files(id).get(0));
        s.createAccessor(Minecraft.getMinecraft().getSoundHandler());
        return (Float) clamp.invoke(m, s);
    }

    private void sliders() throws Exception {
        for (boolean on : new boolean[] {false, true}) {
            SoundCheckMod.sounds(on);
            for (Object[] c : new Object[][] {{"nu", "block.portal.trigger", SoundCategory.MASTER, SoundCategory.AMBIENT},
                    {"nu", "block.portal.travel", SoundCategory.MASTER, SoundCategory.AMBIENT},
                    {"cc", "entity.zombie_villager.converted", SoundCategory.NEUTRAL, SoundCategory.HOSTILE},
                    {"tr", "block.water.ambient", SoundCategory.BLOCKS, SoundCategory.AMBIENT},
                    {"tr", "block.lava.ambient", SoundCategory.BLOCKS, SoundCategory.AMBIENT},
                    {"tr", "block.lava.pop", SoundCategory.BLOCKS, SoundCategory.AMBIENT}}) {
                SoundCategory from = (SoundCategory) c[2];
                SoundCategory to = (SoundCategory) c[3];
                Minecraft mc = Minecraft.getMinecraft();
                float full = clamped((String) c[1], from);
                mc.gameSettings.setSoundLevel(to, 0.25F);
                float v = clamped((String) c[1], from);
                mc.gameSettings.setSoundLevel(to, 1.0F);
                boolean moved = on && has((String) c[0]);
                check((on ? "on: " : "off: ") + c[1] + " follows the " + (moved ? to : from) + " slider", Math.abs(v / full - (moved ? 0.25F : 1.0F)) < 1.0E-4F,
                        full + " -> " + v + " with " + to + " at 25%");
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onSound(PlaySoundEvent event) {
        if (!this.rainOnly || event.getSound() == null) {
            return;
        }
        ISound s = event.getSound();
        if (s.getSoundLocation().getPath().startsWith("weather.rain")) {
            Minecraft mc = Minecraft.getMinecraft();
            this.rain.add(new float[] {(float) (Math.floor(s.getXPosF()) - Math.floor(mc.player.posX)), (float) (Math.floor(s.getZPosF()) - Math.floor(mc.player.posZ))});
        }
        event.setResultSound(null);
    }

    /** {sounds, farthest along an axis, share of the sounds more than 5 blocks away along the x axis} of 3000 ticks of rain. */
    private double[] rainTicks() throws Exception {
        Minecraft mc = Minecraft.getMinecraft();
        Method m = ReflectionHelper.findMethod(EntityRenderer.class, "addRainParticles", "func_78484_h");
        Field count = ReflectionHelper.findField(EntityRenderer.class, "rendererUpdateCount", "field_78529_t");
        int before = count.getInt(mc.entityRenderer);
        this.rain.clear();
        this.rainOnly = true;
        for (int i = 0; i < 3000; i++) {
            count.setInt(mc.entityRenderer, before + i);
            m.invoke(mc.entityRenderer);
            if (i % 100 == 0) {
                mc.effectRenderer.clearEffects(mc.world);
            }
        }
        this.rainOnly = false;
        count.setInt(mc.entityRenderer, before);
        mc.effectRenderer.clearEffects(mc.world);
        double far = 0.0D;
        int beyond = 0;
        for (float[] r : this.rain) {
            far = Math.max(far, Math.max(Math.abs(r[0]), Math.abs(r[1])));
            beyond += Math.abs(r[0]) > 5.0F ? 1 : 0;
        }
        return new double[] {this.rain.size(), far, this.rain.isEmpty() ? 0.0D : (double) beyond / this.rain.size()};
    }

    private void rain() throws Exception {
        Minecraft mc = Minecraft.getMinecraft();
        int particles = mc.gameSettings.particleSetting;
        mc.world.setRainStrength(1.0F);
        for (boolean on : new boolean[] {false, true}) {
            SoundCheckMod.sounds(on);
            boolean even = on && has("nu");
            mc.gameSettings.particleSetting = 0;
            double[] r = rainTicks();
            // 1.16: even over 21 x 21 blocks, so 10 of 21 are over 5 blocks off; 1.12.2: nextInt(10) - nextInt(10), 1 in 5.
            double share = even ? 10.0D / 21.0D : 0.2D;
            check((on ? "on: " : "off: ") + "rain falls " + (even ? "evenly, up to 10 blocks away" : "mostly close by, up to 9 blocks away"),
                    r[0] > 800 && r[1] == (even ? 10.0D : 9.0D) && Math.abs(r[2] - share) < 0.06D, r[0] + " sounds, farthest " + r[1] + ", share " + r[2]);
            mc.gameSettings.particleSetting = 2;
            r = rainTicks();
            check((on ? "on: " : "off: ") + "rain with Minimal particles is " + (even ? "heard" : "not heard"), even ? r[0] > 800 : r[0] == 0, r[0] + " sounds");
            mc.gameSettings.particleSetting = 0;
            if (on && has("tr")) {
                check("Weather Effect Radius is an option with Tricky Trials", Presentation.WEATHER_RADIUS.isShown(), Presentation.WEATHER_RADIUS.get());
                double radius = Presentation.WEATHER_RADIUS.get();
                Presentation.WEATHER_RADIUS.set(5.0D);
                r = rainTicks();
                Presentation.WEATHER_RADIUS.set(radius);
                check("on: with a weather radius of 5 rain is heard within 5 blocks", r[0] > 800 && r[1] == 5.0D, r[0] + " sounds, farthest " + r[1]);
            }
        }
        mc.gameSettings.particleSetting = particles;
        mc.world.setRainStrength(0.0F);
    }

    private void packOn() throws Exception {
        Minecraft mc = Minecraft.getMinecraft();
        File dir = new File(mc.gameDir, "resourcepacks/" + PACK);
        FileUtils.deleteDirectory(dir);
        FileUtils.write(new File(dir, "pack.mcmeta"), "{\"pack\":{\"pack_format\":3,\"description\":\"sound check\"}}", StandardCharsets.UTF_8);
        // One event replaced, one with a sound added, one file of its own.
        FileUtils.write(new File(dir, "assets/minecraft/sounds.json"), "{\"block.anvil.land\":{\"replace\":true,\"sounds\":[{\"name\":\"random/anvil_land\","
                + "\"volume\":0.77}]},\"entity.chicken.ambient\":{\"sounds\":[{\"name\":\"mob/chicken/say1\",\"volume\":0.33}]}}", StandardCharsets.UTF_8);
        try (java.io.InputStream in = mc.getResourceManager().getResource(new ResourceLocation("sounds/dig/gravel1.ogg")).getInputStream()) {
            FileUtils.writeByteArrayToFile(new File(dir, "assets/minecraft/sounds/dig/grass1.ogg"), IOUtils.toByteArray(in));
        }
        ResourcePackRepository repo = mc.getResourcePackRepository();
        repo.updateRepositoryEntriesAll();
        List<ResourcePackRepository.Entry> pick = new ArrayList<ResourcePackRepository.Entry>();
        for (ResourcePackRepository.Entry e : repo.getRepositoryEntriesAll()) {
            if (e.getResourcePackName().equals(PACK)) {
                pick.add(e);
            }
        }
        check("the test's resource pack is found", pick.size() == 1, pick.size());
        repo.setRepositories(pick);
        mc.refreshResources();
    }

    private void packCheck() throws Exception {
        this.played.clear();
        for (String e : new String[] {"block.anvil.land", "block.anvil.place", "entity.chicken.ambient", "block.grass.break"}) {
            ResourceLocation id = new ResourceLocation(e);
            List<Played> l = new ArrayList<Played>();
            for (Sound s : files(id)) {
                l.add(play(id, SoundCategory.BLOCKS, s));
            }
            this.played.put(e, l);
        }
    }

    private void packRead() throws Exception {
        for (List<Played> l : this.played.values()) {
            for (Played p : l) {
                read(p);
            }
        }
        List<Played> land = this.played.get("block.anvil.land");
        check("a pack's replaced event plays as the pack says", land.size() == 1 && near(land.get(0).volume, 0.77D) && land.get(0).reach == 16.0D, volumes(land));
        List<Played> place = this.played.get("block.anvil.place");
        check("an event the pack leaves alone still follows the mods", place.size() == 1 && near(place.get(0).volume, has("tr") ? 0.5D : 1.0D), volumes(place));
        List<Played> chicken = this.played.get("entity.chicken.ambient");
        double own = has("gd") ? 0.8D : 1.0D;
        check("a sound the pack adds to an event keeps the pack's volume", chicken.size() == 4 && near(chicken.get(0).volume, own) && near(chicken.get(1).volume, own)
                && near(chicken.get(2).volume, own) && near(chicken.get(3).volume, 0.33D), volumes(chicken));
        List<Played> grass = this.played.get("block.grass.break");
        boolean ok = grass.size() == 4;
        for (Played p : grass) {
            boolean pack = p.sound.getSoundLocation().getPath().endsWith("grass1");
            ok &= pack || !has("tr") ? near(p.volume, 1.0D) : p.volume < 0.25D;
        }
        check("a pack's own grass file plays at full strength, the game's beside it as the mods say", ok, volumes(grass));
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 1.0E-4D;
    }

    private static String volumes(List<Played> l) {
        StringBuilder s = new StringBuilder();
        for (Played p : l) {
            s.append(p.sound.getSoundLocation()).append(' ').append(p.uuid == null ? "not played" : p.volume + ", " + p.reach + " blocks").append("; ");
        }
        return s.toString();
    }

    private void packOff() {
        Minecraft mc = Minecraft.getMinecraft();
        mc.getResourcePackRepository().setRepositories(Collections.<ResourcePackRepository.Entry>emptyList());
        mc.refreshResources();
    }
}
