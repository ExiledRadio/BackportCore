package com.exiledradio.backportcore.sound.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocketFactory;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.ZipFile;

/**
 * Mojang's own sound and music files, fetched from Mojang's servers on the player's PC instead of shipped in the
 * backports' jars (since Core 1.9.1).
 *
 * <p>{@code /backportcore/mojang_sounds.txt} (written by {@code tools/mojang_sounds/generate.py}) lists every sound
 * file of the family that is one of Mojang's, byte for byte: the release it is from, its SHA-1 and size, and the
 * backport's name for it ({@code namespace/path under sounds/}). The releases are pinned per Core
 * release, so a Minecraft update never changes a sound. At the first screen a background thread looks which files of
 * the installed mods neither their jars, this game folder nor the launcher's {@code assets/objects} hold. Those are
 * downloaded at once, or with {@code assets.downloadSounds} ASK after the player's click ({@link MojangSoundPrompt}); with
 * OFF nothing is sent or downloaded. The files come from {@code resources.download.minecraft.net}, where a file's
 * address is its SHA-1: no address is read from a server. Several come at a time, each checked against its SHA-1.
 * Music and discs, more than half of the size in few files, come last: the other sounds play as soon as they are in.
 * They go to {@code backportcore/assets} in the game folder. {@link MojangSoundPack} serves the files under the
 * backports' names; a file that is missing leaves the sound to 1.12.2's own.
 *
 * <p>For tests: {@code -Dbackportcore.assetsReuse=false} leaves the launcher's folder out, as on a PC that never ran a
 * newer version.
 *
 * <p>Client only: a dedicated server never loads this class.
 */
@SideOnly(Side.CLIENT)
public final class MojangAssets {

    /** Mojang's sound files, by SHA-1: the only address anything here talks to. */
    private static final String SERVER = "https://resources.download.minecraft.net/";
    private static final String LIST = "/backportcore/mojang_sounds.txt";
    private static final int THREADS = 6;
    /** This many failures with no file between them: the connection is gone, and the rest is not tried. */
    private static final int GIVE_UP = 12;
    /** One lost connection among thousands of files is no reason to ask the player again. */
    private static final int TRIES = 3;

    /** One file of the list. */
    static final class Row {
        final String hash;
        final long size;
        final boolean music;

        Row(String hash, long size, boolean music) {
            this.hash = hash;
            this.size = size;
            this.music = music;
        }
    }

    /** {@code namespace:sounds/path.ogg} to the file, for the installed mods only. */
    private static volatile Map<String, Row> rows = Collections.emptyMap();
    private static volatile List<File> objectDirs = Collections.emptyList();
    @Nullable
    private static volatile File cache;
    private static boolean started;
    /** Files the installed mods need and this PC lacks, each once: what the player is asked about. */
    private static volatile List<Row> waiting = Collections.emptyList();
    private static volatile boolean running;
    /** A lookup asked for a listed file the PC lacked: the sounds are read again once the files are in. */
    static volatile boolean missed;
    private static volatile boolean reloadPending;
    /** The music is in: the sounds are read again, which stops the game for some seconds, once a menu is open. */
    private static volatile boolean musicPending;

    private MojangAssets() {
    }

    /** From Core's construction, on the client: reads the list and puts the pack in. */
    public static void install() {
        rows = readList();
        objectDirs = findObjectDirs();
        cache = new File(Minecraft.getMinecraft().gameDir, "backportcore" + File.separator + "assets");
        MojangSoundPack.install();
        MissingSoundLog.install();
        MinecraftForge.EVENT_BUS.register(new Events());
        MojangSoundPrompt.register();
    }

    /** Forge event handlers; public for the event bus. */
    public static final class Events {

        @SubscribeEvent
        public void onGui(GuiOpenEvent event) {
            // The first screen after loading: the main menu, or the server screen of a launcher that joins at once.
            if (event.getGui() == null) {
                return;
            }
            start();
        }

        @SubscribeEvent
        public void onTick(TickEvent.ClientTickEvent event) {
            if (musicPending && event.phase == TickEvent.Phase.END) {
                Minecraft mc = Minecraft.getMinecraft();
                if (mc.world == null || mc.currentScreen instanceof GuiIngameMenu) {
                    reloadPending = true;
                    reloadSounds();
                }
            }
        }
    }

    static Map<String, Row> rows() {
        return rows;
    }

    /** @return the file on this PC for a listed sound, or null while it isn't here */
    @Nullable
    static File file(Row row) {
        String sub = row.hash.substring(0, 2) + File.separator + row.hash;
        File c = cache;
        if (c != null) {
            File f = new File(c, "objects" + File.separator + sub);
            if (f.length() == row.size) {
                return f;
            }
        }
        for (File dir : objectDirs) {
            File f = new File(dir, sub);
            if (f.length() == row.size) {
                return f;
            }
        }
        return null;
    }

    private static Map<String, Row> readList() {
        Map<String, Row> out = new HashMap<String, Row>();
        Set<String> mods = Loader.instance().getIndexedModList().keySet();
        try (InputStream in = MojangAssets.class.getResourceAsStream(LIST)) {
            if (in == null) {
                return out;
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                if (line.isEmpty() || line.charAt(0) == '#') {
                    continue;
                }
                String[] p = line.split(" ", 4);
                int slash = p[3].indexOf('/');
                String ns = p[3].substring(0, slash);
                if (mods.contains(ns)) {
                    String path = p[3].substring(slash);
                    out.put(ns + ":sounds" + path, new Row(p[1], Long.parseLong(p[2]), path.contains("/music/") || path.contains("/records/")));
                }
            }
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.warn("Mojang sounds: the list in Core's jar is unreadable; the jars' own sounds play ({})", e.toString());
        }
        return out;
    }

    /** The running launcher's {@code assets/objects}: read, never written. */
    private static List<File> findObjectDirs() {
        File assets = "false".equals(System.getProperty("backportcore.assetsReuse")) ? null : launcherAssets();
        File objects = assets == null ? null : new File(assets, "objects");
        return objects != null && objects.isDirectory() ? Collections.singletonList(objects.getAbsoluteFile()) : Collections.<File>emptyList();
    }

    /** @return the assets folder the launcher started the game with, or null with an unusual launcher */
    @Nullable
    public static File launcherAssets() {
        try {
            return (File) ReflectionHelper.findField(Minecraft.class, "fileAssets", "field_110446_Y").get(Minecraft.getMinecraft());
        } catch (Exception | LinkageError e) {
            return null; // another mod changed the field: the folder is unknown
        }
    }

    /** Once per start: looks what is missing. Reads this PC only. */
    private static synchronized void start() {
        if (started) {
            return;
        }
        started = true;
        if (!rows.isEmpty()) {
            thread(MojangAssets::look).start();
        }
    }

    private static Thread thread(Runnable r) {
        Thread t = new Thread(r, "Backport Core sound files");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    }

    private static void look() {
        // Files each needed once, by hash; rows can share one.
        Map<String, Row> need = new LinkedHashMap<String, Row>();
        Set<String> bring = inJars();
        int jars = 0;
        int have = 0;
        for (Map.Entry<String, Row> e : rows.entrySet()) {
            if (bring.contains(e.getKey())) {
                jars++;
            } else if (file(e.getValue()) != null) {
                have++;
            } else {
                Row same = need.get(e.getValue().hash);
                if (same == null || same.music) {
                    need.put(e.getValue().hash, e.getValue());
                }
            }
        }
        List<Row> order = new ArrayList<Row>(need.values());
        order.sort(Comparator.<Row, Boolean>comparing(row -> row.music).thenComparingLong(row -> row.size));
        waiting = Collections.unmodifiableList(order);
        BackportCore.LOGGER.info("Mojang sounds: {} files in the backports' jars, {} on this PC, {} missing ({} MB){}", jars, have, need.size(), megabytes(),
                need.isEmpty() ? ""
                        : CoreConfig.assets.downloadSounds == CoreConfig.PackResourceMode.OFF
                        ? ". They are not downloaded (assets.downloadSounds is OFF)"
                        : CoreConfig.assets.downloadSounds == CoreConfig.PackResourceMode.ASK
                        ? ". The player is asked in chat before they are downloaded" : "");
        if (CoreConfig.assets.downloadSounds == CoreConfig.PackResourceMode.ALWAYS) {
            allow();
        }
    }

    /** @return the listed files the installed mods' own jars hold (every backport did until 1.9.1) */
    private static Set<String> inJars() {
        Set<String> out = new HashSet<String>();
        Map<String, List<String>> byMod = new HashMap<String, List<String>>();
        for (String key : rows.keySet()) {
            byMod.computeIfAbsent(key.substring(0, key.indexOf(':')), k -> new ArrayList<String>()).add(key);
        }
        for (Map.Entry<String, List<String>> e : byMod.entrySet()) {
            File source = Loader.instance().getIndexedModList().get(e.getKey()).getSource();
            if (source != null && source.isFile()) {
                try (ZipFile zip = new ZipFile(source)) {
                    for (String key : e.getValue()) {
                        if (zip.getEntry("assets/" + key.replace(':', '/')) != null) {
                            out.add(key);
                        }
                    }
                } catch (IOException x) {
                    BackportCore.LOGGER.debug("Mojang sounds: {} does not read ({})", source, x.toString());
                }
            } else {
                for (String key : e.getValue()) { // a development run
                    if (MojangAssets.class.getResource("/assets/" + key.replace(':', '/')) != null) {
                        out.add(key);
                    }
                }
            }
        }
        return out;
    }

    static boolean running() {
        return running;
    }

    /** @return how many files are missing and not on their way */
    static int missing() {
        return running ? 0 : waiting.size();
    }

    /** @return their size in MB, at least 1 */
    static int megabytes() {
        long n = 0;
        for (Row r : waiting) {
            n += r.size;
        }
        return n == 0 ? 0 : (int) Math.max(1, Math.round(n / 1e6));
    }

    /** The player said yes, or is not to be asked. @return whether a download starts */
    static synchronized boolean allow() {
        if (running || waiting.isEmpty()) {
            return false;
        }
        running = true;
        List<Row> need = waiting;
        thread(() -> {
            boolean ok = false;
            try {
                ok = run(need);
            } catch (RuntimeException e) {
                BackportCore.LOGGER.warn("Mojang sounds: the download stopped", e);
            } finally {
                List<Row> left = new ArrayList<Row>();
                for (Row r : need) {
                    if (file(r) == null) {
                        left.add(r);
                    }
                }
                waiting = Collections.unmodifiableList(left);
                running = false;
                MojangSoundPrompt.done(ok && left.isEmpty());
            }
        }).start();
        return true;
    }

    /** The music after everything else. @return whether every file came */
    private static boolean run(List<Row> need) {
        List<Row> sounds = new ArrayList<Row>();
        List<Row> music = new ArrayList<Row>();
        for (Row r : need) {
            (r.music ? music : sounds).add(r);
        }
        AtomicInteger inARow = new AtomicInteger();
        boolean ok = sounds.isEmpty() || run(sounds, "sounds", inARow);
        if (music.isEmpty()) {
            readAgain();
            return ok;
        }
        if (sounds.isEmpty()) {
            ok = run(music, "music files", inARow);
            readAgain();
            return ok;
        }
        readAgain();
        if (ok) {
            MojangSoundPrompt.done(true);
        }
        if (inARow.get() >= GIVE_UP) {
            return false;
        }
        boolean all = run(music, "music files", inARow);
        musicPending = missed;
        return ok && all;
    }

    /** What came plays now, if a sound was asked for while its file was not here. */
    private static void readAgain() {
        if (missed) {
            reloadPending = true;
            Minecraft.getMinecraft().addScheduledTask(MojangAssets::reloadSounds);
        }
    }

    /** @return whether every one of these files came */
    private static boolean run(List<Row> files, String what, AtomicInteger inARow) {
        AtomicInteger done = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        AtomicLong bytes = new AtomicLong();
        long began = System.nanoTime();
        ExecutorService pool = Executors.newFixedThreadPool(THREADS, MojangAssets::thread);
        for (Row row : files) {
            pool.execute(() -> {
                if (inARow.get() >= GIVE_UP) {
                    failed.incrementAndGet();
                    return;
                }
                try {
                    fetch(row, done);
                    inARow.set(0);
                    done.incrementAndGet();
                    bytes.addAndGet(row.size);
                } catch (IOException | RuntimeException e) {
                    inARow.incrementAndGet();
                    if (failed.incrementAndGet() == 1) {
                        BackportCore.LOGGER.info("Mojang sounds: a file could not be downloaded ({})", e.toString());
                    }
                }
            });
        }
        pool.shutdown();
        try {
            pool.awaitTermination(1, TimeUnit.HOURS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        BackportCore.LOGGER.info("Mojang sounds: downloaded {} {} ({} MB) in {} s from {} into {}; {} failed", done.get(), what,
                String.format(Locale.ROOT, "%.1f", bytes.get() / 1e6), (System.nanoTime() - began) / 1_000_000_000L, SERVER, cache, failed.get());
        return failed.get() == 0;
    }

    /** The sounds read again, as F3 + T does, so the files just downloaded play now. */
    private static void reloadSounds() {
        Minecraft mc = Minecraft.getMinecraft();
        if (!reloadPending) {
            return;
        }
        reloadPending = false;
        musicPending = false;
        missed = false;
        long began = System.nanoTime();
        MissingSoundLog.clear();
        mc.getSoundHandler().onResourceManagerReload(mc.getResourceManager());
        SoundLevels.refresh();
        BackportCore.LOGGER.info("Mojang sounds: sounds read again with the downloaded files in {} ms", (System.nanoTime() - began) / 1_000_000L);
    }

    /** Tries a file again while others come; with none in yet, the connection is what is wrong. */
    private static void fetch(Row row, AtomicInteger done) throws IOException {
        for (int left = TRIES - 1;; left--) {
            try {
                download(row);
                return;
            } catch (IOException e) {
                if (left == 0 || done.get() == 0) {
                    throw e;
                }
            }
        }
    }

    private static void download(Row row) throws IOException {
        File target = new File(cache, "objects" + File.separator + row.hash.substring(0, 2) + File.separator + row.hash);
        target.getParentFile().mkdirs();
        File part = new File(target.getPath() + "." + Thread.currentThread().getId() + ".part");
        MessageDigest sha;
        try {
            sha = MessageDigest.getInstance("SHA-1");
        } catch (Exception e) {
            throw new IOException(e);
        }
        HttpURLConnection c = open(SERVER + row.hash.substring(0, 2) + "/" + row.hash);
        try (InputStream in = c.getInputStream(); OutputStream out = Files.newOutputStream(part.toPath())) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                sha.update(buf, 0, n);
                out.write(buf, 0, n);
            }
        } catch (IOException e) {
            part.delete();
            throw e;
        } finally {
            c.disconnect();
        }
        String got = hex(sha.digest());
        if (!got.equals(row.hash) || part.length() != row.size) {
            part.delete();
            throw new IOException("SHA-1 " + got + " is not " + row.hash);
        }
        Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection(Minecraft.getMinecraft().getProxy());
        SSLSocketFactory trust = MojangTrust.factory();
        if (trust != null && c instanceof HttpsURLConnection) {
            ((HttpsURLConnection) c).setSSLSocketFactory(trust);
        }
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(10_000);
        c.setReadTimeout(20_000);
        c.setRequestProperty("User-Agent", "BackportCore/" + BackportCore.VERSION);
        if (c.getResponseCode() != 200) {
            int code = c.getResponseCode();
            c.disconnect();
            throw new IOException("HTTP " + code + " for " + url);
        }
        return c;
    }

    private static String hex(byte[] d) {
        StringBuilder s = new StringBuilder(d.length * 2);
        for (byte x : d) {
            s.append(Character.forDigit((x >> 4) & 15, 16)).append(Character.forDigit(x & 15, 16));
        }
        return s.toString();
    }

    /**
     * For {@link MojangSoundPack}: a cached file, opened at the first read. When the sounds load, the game asks for a stream of every
     * file of every sound, thousands of them, only to see that it is there, and closes it unread; opening them all took a
     * freshly downloaded set 15 s with the game standing still (a virus scanner looks at each new file as it is opened).
     */
    static InputStream open(File f) {
        return new OnRead(f);
    }

    private static final class OnRead extends InputStream {

        private final File file;
        private InputStream in;
        private boolean closed;

        OnRead(File file) {
            this.file = file;
        }

        private InputStream in() throws IOException {
            if (this.closed) {
                throw new IOException("Stream closed");
            }
            if (this.in == null) {
                this.in = new FileInputStream(this.file);
            }
            return this.in;
        }

        @Override
        public int read() throws IOException {
            return in().read();
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            return in().read(b, off, len);
        }

        @Override
        public long skip(long n) throws IOException {
            return in().skip(n);
        }

        @Override
        public int available() throws IOException {
            return in().available();
        }

        @Override
        public void close() throws IOException {
            this.closed = true;
            if (this.in != null) {
                this.in.close();
            }
        }
    }
}
