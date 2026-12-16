package com.exiledradio.backportcore.sound.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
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

/**
 * Mojang's own sound and music files, fetched from Mojang's servers on the player's PC instead of shipped in the
 * backports' jars (since Core 1.9.1).
 *
 * <p>{@code /backportcore/mojang_sounds.txt} (written by {@code tools/mojang_sounds/generate.py}) lists every sound
 * file of the family that is one of Mojang's, byte for byte: the release whose asset index lists it, its SHA-1 and
 * size, and the backport's name for it ({@code namespace/path under sounds/}). The releases are pinned per Core
 * release, so a Minecraft update never changes a sound. At the main menu a background thread reads Mojang's version
 * list, each pinned release's JSON and asset index, and downloads from {@code resources.download.minecraft.net} the
 * files of the installed mods that this PC lacks, several at a time, each checked against its SHA-1. Files go to one
 * folder per PC ({@link #cacheDir}); a launcher's own {@code assets/objects} is used as it is when it holds a file.
 * What isn't fetched this time is fetched at the next start. {@link MojangSoundPack} serves the files under the
 * backports' names; a file that is missing leaves the sound to the jar or to 1.12.2's own sound.
 *
 * <p>For tests: {@code -Dbackportcore.assetsDir=<folder>} puts the cache elsewhere, and
 * {@code -Dbackportcore.assetsReuse=false} leaves the launchers' folders out, as on a PC that never ran a newer version.
 *
 * <p>Client only: a dedicated server never loads this class.
 */
@SideOnly(Side.CLIENT)
public final class MojangAssets {

    static final String HOST = "resources.download.minecraft.net";
    private static final String MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    private static final String LIST = "/backportcore/mojang_sounds.txt";
    private static final int THREADS = 6;

    /** One file of the list. */
    static final class Row {
        final String version;
        final String hash;
        final long size;

        Row(String version, String hash, long size) {
            this.version = version;
            this.hash = hash;
            this.size = size;
        }
    }

    /** {@code namespace:sounds/path.ogg} to the file, for the installed mods only. */
    private static volatile Map<String, Row> rows = Collections.emptyMap();
    private static volatile List<File> objectDirs = Collections.emptyList();
    @Nullable
    private static volatile File cache;
    private static boolean started;
    /** A lookup asked for a listed file the PC lacked: the sounds are read again once the files are in. */
    static volatile boolean missed;
    private static volatile boolean reloadPending;

    private MojangAssets() {
    }

    /** From Core's construction, on the client: reads the list and puts the pack in. */
    public static void install() {
        rows = readList();
        objectDirs = findObjectDirs();
        cache = cacheDir();
        MojangSoundPack.install();
        MissingSoundLog.install();
        MinecraftForge.EVENT_BUS.register(new Events());
    }

    /** Forge event handlers; public for the event bus. */
    public static final class Events {

        @SubscribeEvent
        public void onGui(GuiOpenEvent event) {
            // The first screen after loading: the main menu, or the server screen of a launcher that joins at once.
            if (event.getGui() == null) {
                return;
            }
            if (reloadPending && Minecraft.getMinecraft().world == null) {
                Minecraft.getMinecraft().addScheduledTask(MojangAssets::reloadSounds);
            }
            start();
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
                    out.put(ns + ":sounds/" + p[3].substring(slash + 1), new Row(p[0], p[1], Long.parseLong(p[2])));
                }
            }
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.warn("Mojang sounds: the list in Core's jar is unreadable; the jars' own sounds play ({})", e.toString());
        }
        return out;
    }

    /** One folder per PC, shared by every instance: the launcher's way of keeping assets. */
    private static File cacheDir() {
        String own = System.getProperty("backportcore.assetsDir");
        if (own != null && !own.isEmpty()) {
            return new File(own);
        }
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String home = System.getProperty("user.home", ".");
        File base;
        if (os.contains("win") && System.getenv("APPDATA") != null) {
            base = new File(System.getenv("APPDATA"));
        } else if (os.contains("mac")) {
            base = new File(home, "Library/Application Support");
        } else {
            base = new File(home);
        }
        File dir = new File(base, ".backportcore" + File.separator + "assets");
        if (dir.isDirectory() || dir.mkdirs()) {
            return dir;
        }
        return new File(Minecraft.getMinecraft().gameDir, "backportcore" + File.separator + "assets");
    }

    /** The running launcher's {@code assets/objects}, and the official launcher's: read, never written. */
    private static List<File> findObjectDirs() {
        List<File> out = new ArrayList<File>();
        if ("false".equals(System.getProperty("backportcore.assetsReuse"))) {
            return out;
        }
        try {
            File assets = (File) ReflectionHelper.findField(Minecraft.class, "fileAssets", "field_110446_Y").get(Minecraft.getMinecraft());
            if (assets != null) {
                out.add(new File(assets, "objects"));
            }
        } catch (Exception | LinkageError ignored) {
            // Unusual launchers: the cache alone.
        }
        if (System.getenv("APPDATA") != null) {
            out.add(new File(System.getenv("APPDATA"), ".minecraft" + File.separator + "assets" + File.separator + "objects"));
        }
        List<File> found = new ArrayList<File>();
        for (File f : out) {
            if (f.isDirectory() && !found.contains(f.getAbsoluteFile())) {
                found.add(f.getAbsoluteFile());
            }
        }
        return found;
    }

    private static synchronized void start() {
        if (started) {
            return;
        }
        started = true;
        if (!CoreConfig.assets.download || rows.isEmpty()) {
            if (!rows.isEmpty()) {
                BackportCore.LOGGER.info("Mojang sounds: downloading is off (assets.download); the jars' own sounds play");
            }
            return;
        }
        Thread t = new Thread(MojangAssets::run, "Backport Core sound download");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private static void run() {
        // Files each needed once, by hash; rows can share one.
        Map<String, Row> need = new LinkedHashMap<String, Row>();
        int have = 0;
        Set<String> seen = new HashSet<String>();
        for (Row row : rows.values()) {
            if (!seen.add(row.hash)) {
                continue;
            }
            if (file(row) != null) {
                have++;
            } else {
                need.put(row.hash, row);
            }
        }
        if (need.isEmpty()) {
            BackportCore.LOGGER.info("Mojang sounds: all {} files already on this PC ({})", have, cache);
            return;
        }
        Map<String, Set<String>> listed;
        try {
            listed = indexes(need);
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.info("Mojang sounds: Mojang's servers can't be reached ({}); {} files are fetched at the next start, "
                    + "and their sounds play as the jars or 1.12.2 have them until then", e.toString(), need.size());
            return;
        }
        List<Row> todo = new ArrayList<Row>();
        int unlisted = 0;
        for (Row row : need.values()) {
            Set<String> hashes = listed.get(row.version);
            if (hashes != null && hashes.contains(row.hash)) {
                todo.add(row);
            } else {
                unlisted++;
            }
        }
        AtomicInteger done = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();
        AtomicLong bytes = new AtomicLong();
        long began = System.nanoTime();
        ExecutorService pool = Executors.newFixedThreadPool(THREADS, r -> {
            Thread t = new Thread(r, "Backport Core sound download");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        });
        for (Row row : todo) {
            pool.execute(() -> {
                try {
                    download(row);
                    done.incrementAndGet();
                    bytes.addAndGet(row.size);
                } catch (IOException | RuntimeException e) {
                    if (failed.incrementAndGet() == 1) {
                        BackportCore.LOGGER.debug("Mojang sounds: {} failed ({})", row.hash, e.toString());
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
        BackportCore.LOGGER.info("Mojang sounds: downloaded {} files ({} MB) in {} s from {} (Minecraft {}'s asset indexes, "
                        + "piston-meta.mojang.com) into {}; {} already on this PC; {} failed and are tried again at the next start{}",
                done.get(), String.format(Locale.ROOT, "%.1f", bytes.get() / 1e6), (System.nanoTime() - began) / 1_000_000_000L,
                HOST, String.join(", ", listed.keySet()), cache, have, failed.get(),
                unlisted > 0 ? "; " + unlisted + " not in Mojang's indexes, left to the jars" : "");
        if (done.get() > 0 && missed) {
            reloadPending = true;
            Minecraft.getMinecraft().addScheduledTask(MojangAssets::reloadSounds);
        }
    }

    /** The sounds read again, so the files just fetched play now: only in the menus, never in a world. */
    private static void reloadSounds() {
        Minecraft mc = Minecraft.getMinecraft();
        if (!reloadPending || mc.world != null || mc.currentScreen == null) {
            return;
        }
        reloadPending = false;
        missed = false;
        MissingSoundLog.clear();
        mc.getSoundHandler().onResourceManagerReload(mc.getResourceManager());
        SoundLevels.refresh();
        BackportCore.LOGGER.info("Mojang sounds: sounds read again with the downloaded files");
    }

    /** @return each pinned release that the needed files name, to the hashes its asset index lists */
    private static Map<String, Set<String>> indexes(Map<String, Row> need) throws IOException {
        Set<String> versions = new HashSet<String>();
        for (Row r : need.values()) {
            versions.add(r.version);
        }
        JsonObject manifest = json(get(MANIFEST));
        Map<String, Set<String>> out = new LinkedHashMap<String, Set<String>>();
        for (JsonElement v : manifest.getAsJsonArray("versions")) {
            JsonObject o = v.getAsJsonObject();
            String id = o.get("id").getAsString();
            if (!versions.contains(id)) {
                continue;
            }
            byte[] meta = get(o.get("url").getAsString());
            check(meta, o.get("sha1").getAsString(), id + ".json");
            JsonObject index = json(meta).getAsJsonObject("assetIndex");
            byte[] idx = index(index.get("id").getAsString(), index.get("sha1").getAsString(), index.get("url").getAsString());
            Set<String> hashes = new HashSet<String>();
            for (Map.Entry<String, JsonElement> e : json(idx).getAsJsonObject("objects").entrySet()) {
                hashes.add(e.getValue().getAsJsonObject().get("hash").getAsString());
            }
            out.put(id, hashes);
        }
        return out;
    }

    /** An asset index: the cache's or a launcher's copy when its SHA-1 matches, else Mojang's, kept in the cache. */
    private static byte[] index(String id, String sha1, String url) throws IOException {
        List<File> places = new ArrayList<File>();
        places.add(new File(cache, "indexes" + File.separator + id + ".json"));
        for (File objects : objectDirs) {
            places.add(new File(objects.getParentFile(), "indexes" + File.separator + id + ".json"));
        }
        for (File f : places) {
            if (f.isFile()) {
                byte[] b = Files.readAllBytes(f.toPath());
                if (sha1(b).equals(sha1)) {
                    return b;
                }
            }
        }
        byte[] b = get(url);
        check(b, sha1, "asset index " + id);
        File f = places.get(0);
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), b);
        return b;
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
        HttpURLConnection c = open("https://" + HOST + "/" + row.hash.substring(0, 2) + "/" + row.hash);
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
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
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

    private static byte[] get(String url) throws IOException {
        HttpURLConnection c = open(url);
        try (InputStream in = c.getInputStream()) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            c.disconnect();
        }
    }

    private static JsonObject json(byte[] b) {
        return new JsonParser().parse(new String(b, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static void check(byte[] b, String sha1, String what) throws IOException {
        if (!sha1(b).equals(sha1)) {
            throw new IOException(what + " does not match its SHA-1");
        }
    }

    private static String sha1(byte[] b) {
        try {
            return hex(MessageDigest.getInstance("SHA-1").digest(b));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hex(byte[] d) {
        StringBuilder s = new StringBuilder(d.length * 2);
        for (byte x : d) {
            s.append(Character.forDigit((x >> 4) & 15, 16)).append(Character.forDigit(x & 15, 16));
        }
        return s.toString();
    }

    /** For {@link MojangSoundPack}: opens a cached file. */
    static InputStream open(File f) throws IOException {
        return new FileInputStream(f);
    }
}
