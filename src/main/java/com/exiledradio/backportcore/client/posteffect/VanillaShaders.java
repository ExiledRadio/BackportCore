package com.exiledradio.backportcore.client.posteffect;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.client.modernpacks.ModernPacks;
import com.exiledradio.backportcore.mcfunction.client.PostEffectsClient;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;

import org.apache.commons.io.IOUtils;

import javax.annotation.Nullable;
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
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Vanilla's shader files of the versions packs are made for. None is in Core's jar. When a picked pack leans on one it
 * does not bring, the player is asked ({@link VanillaShaderPrompt}), and that version's client is downloaded from Mojang's
 * server, once, checked against the SHA-1 below, and its shader files are kept in
 * {@code backportcore/vanilla-shaders/<version>.zip} in the game folder; the client itself is not. Until then, with
 * {@code vanillaShaderFiles} OFF, or when it fails, 1.12.2 draws as it does.
 *
 * @since 1.9.0
 */
final class VanillaShaders {

    /** Version, SHA-1 of its client (also its address), size. As in Mojang's version files. */
    private static final String[][] CLIENTS = {
        {"1.20.1", "0c3ec587af28e5a785c0b4a7b8a30f9a8f78f838", "23028853"}, {"1.21.1", "30c73b1c5da787909b2f73340419fdf13b9def88", "26836906"},
        {"1.21.4", "a7e5a6024bfd3cd614625aa05629adf760020304", "28335587"}, {"1.21.5", "b88808bbb3da8d9f453694b5d8f74a3396f1a533", "28984409"},
        {"1.21.8", "a19d9badbea944a4369fd0059e53bf7286597576", "29525242"}, {"1.21.10", "d3bdf582a7fa723ce199f3665588dcfe6bf9aca8", "30592168"},
        {"1.21.11", "ba2df812c2d12e0219c489c4cd9a5e1f0760f5bd", "31152600"}, {"26.1", "191771837687b766537a8c4607cb6fad79c533a1", "38113398"},
        {"26.2", "2dc72797acbc1b63fc16a11c4ac393605f453754", "39193383"}, {"26.3", "e877b6a07acd633fb3bb475002175cec036e7b87", "41483720"},
        {"26.4", "4c2bf9e253762186ec9d85a4583ace96caa2a82e", "42626456"}};

    private static final String SERVER = "https://piston-data.mojang.com/v1/objects/";
    private static final String ASSETS = "assets/minecraft/";

    /** What is read, by version: path under {@code assets/minecraft/} and text. */
    private static final Map<ChainFile.Era, Map<String, String>> FILES = new EnumMap<ChainFile.Era, Map<String, String>>(ChainFile.Era.class);
    /** The names of the files each version has ({@code vanilla_shaders.json}), known without a download. */
    private static Map<String, Set<String>> index;
    private static final Set<ChainFile.Era> COMING = Collections.synchronizedSet(EnumSet.noneOf(ChainFile.Era.class));
    private static final Set<ChainFile.Era> FAILED = Collections.synchronizedSet(EnumSet.noneOf(ChainFile.Era.class));
    /** Needed, and the player has not said yes. */
    private static final Set<ChainFile.Era> WAITING = Collections.synchronizedSet(EnumSet.noneOf(ChainFile.Era.class));
    private static boolean saidOff;

    private VanillaShaders() {
    }

    /** @return whether the version has the file: {@code shaders/core/terrain.fsh}, {@code post_effect/blur.json} */
    static synchronized boolean has(ChainFile.Era era, String path) {
        if (index == null) {
            index = new HashMap<String, Set<String>>();
            try (InputStream in = VanillaShaders.class.getResourceAsStream("/assets/backportcore/vanilla_shaders.json")) {
                JsonObject o = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                    Set<String> names = new HashSet<String>();
                    for (JsonElement n : e.getValue().getAsJsonArray()) {
                        names.add(n.getAsString());
                    }
                    index.put(e.getKey(), names);
                }
            } catch (IOException e) {
                BackportCore.LOGGER.warn("Vanilla's shader names do not read", e);
            }
        }
        Set<String> names = index.get(era.folder);
        return names != null && names.contains(path);
    }

    static boolean hasAll(ChainFile.Era era, List<String> paths) {
        for (String p : paths) {
            if (!has(era, p)) {
                return false;
            }
        }
        return true;
    }

    /**
     * @param needed whether to fetch the version's files when they are not here
     * @return the file, or null: the version has none, or it is not here (yet)
     */
    @Nullable
    static String text(ChainFile.Era era, String path, boolean needed) {
        if (!has(era, path)) {
            return null;
        }
        Map<String, String> files;
        synchronized (VanillaShaders.class) {
            files = FILES.get(era);
            if (files == null && !COMING.contains(era)) {
                files = read(cache(era), client(era)[1]);
                if (files != null) {
                    FILES.put(era, files);
                }
            }
        }
        if (files == null && needed) {
            fetch(era);
        }
        return files == null ? null : files.get(path);
    }

    /** @return whether files are on their way or cannot be had, which the log has said: what fails for want of them needs no line of its own */
    static boolean away() {
        return !COMING.isEmpty() || !FAILED.isEmpty() || !WAITING.isEmpty() || saidOff;
    }

    /** @return whether a picked pack changes a shader of vanilla's own effects: these are then worth fetching, else 1.12.2's do */
    static boolean wanted() {
        for (String id : ModernPacks.files("shaders/post/", "")) {
            if (id.startsWith("minecraft:")) {
                return true;
            }
        }
        return false;
    }

    private static String[] client(ChainFile.Era era) {
        return CLIENTS[era.ordinal()];
    }

    private static File cache(ChainFile.Era era) {
        return new File(Minecraft.getMinecraft().gameDir, "backportcore/vanilla-shaders/" + era.folder + ".zip");
    }

    /** @return the shader files in a zip whose comment is {@code sha1} (the client's they are from), or null */
    @Nullable
    private static Map<String, String> read(File zip, String sha1) {
        if (!zip.isFile()) {
            return null;
        }
        try (ZipFile z = new ZipFile(zip)) {
            return sha1.equals(z.getComment()) ? read(z) : null;
        } catch (IOException e) {
            BackportCore.LOGGER.warn("Vanilla's shaders in {} do not read ({}); they are downloaded again.", zip, e.toString());
            return null;
        }
    }

    private static Map<String, String> read(ZipFile z) throws IOException {
        Map<String, String> out = new HashMap<String, String>();
        Enumeration<? extends ZipEntry> all = z.entries();
        while (all.hasMoreElements()) {
            ZipEntry e = all.nextElement();
            String n = e.getName();
            if (!e.isDirectory() && (n.startsWith(ASSETS + "shaders/") || n.startsWith(ASSETS + "post_effect/"))) {
                try (InputStream in = z.getInputStream(e)) {
                    out.put(n.substring(ASSETS.length()), IOUtils.toString(in, StandardCharsets.UTF_8));
                }
            }
        }
        return out;
    }

    // ---- fetching

    private static void fetch(ChainFile.Era era) {
        CoreConfig.PackResourceMode mode = CoreConfig.textures.vanillaShaderFiles;
        if (mode == CoreConfig.PackResourceMode.OFF) {
            if (!saidOff) {
                saidOff = true;
                BackportCore.LOGGER.info("A resource pack leans on Minecraft {}'s own shader files. They are not downloaded (vanillaShaderFiles is "
                        + "OFF), so 1.12.2 draws what needs them.", era.folder);
            }
            return;
        }
        if (FAILED.contains(era) || COMING.contains(era)) {
            return;
        }
        if (mode == CoreConfig.PackResourceMode.ASK) {
            if (WAITING.add(era)) {
                BackportCore.LOGGER.info("A resource pack leans on Minecraft {}'s own shader files. The player is asked in chat before they are "
                        + "downloaded; until then 1.12.2 draws what needs them.", era.folder);
            }
            return;
        }
        download(era);
    }

    /** @return the versions the player is to be asked about */
    static Set<ChainFile.Era> waiting() {
        synchronized (WAITING) {
            return WAITING.isEmpty() ? EnumSet.noneOf(ChainFile.Era.class) : EnumSet.copyOf(WAITING);
        }
    }

    /** The player said yes, or no longer wants to be asked. @return whether anything is on its way for it */
    static boolean allow() {
        Set<ChainFile.Era> all = waiting();
        WAITING.clear();
        for (ChainFile.Era era : all) {
            download(era);
        }
        return !all.isEmpty();
    }

    /** The packs were read again: they say anew what they need. */
    static void forget() {
        WAITING.clear();
    }

    /** @return the download's size in MB, as the settings and the log give it */
    static int megabytes(ChainFile.Era era) {
        return Integer.parseInt(client(era)[2]) / 1000000;
    }

    private static void download(ChainFile.Era era) {
        if (FAILED.contains(era) || !COMING.add(era)) {
            return;
        }
        String[] c = client(era);
        BackportCore.LOGGER.info("A resource pack leans on Minecraft {}'s own shader files: downloading that version from Mojang ({} MB, once).", era.folder,
                megabytes(era));
        Thread t = new Thread(() -> {
            boolean ok = false;
            try {
                load(new URL(SERVER + c[1] + "/client.jar"), c[1], Long.parseLong(c[2]), cache(era));
                ok = true;
            } catch (Exception e) {
                BackportCore.LOGGER.warn("Minecraft {}'s shader files could not be had ({}); 1.12.2 draws what needs them until the next start.", era.folder,
                        e.toString());
            }
            if (!ok) {
                FAILED.add(era);
            }
            COMING.remove(era);
            VanillaShaderPrompt.done(era, ok);
            if (ok) {
                BackportCore.LOGGER.info("Minecraft {}'s shader files are here.", era.folder);
                Minecraft.getMinecraft().addScheduledTask(PostEffectsClient::reload);
            }
        }, "Backport Core vanilla shaders " + era.folder);
        t.setDaemon(true);
        t.start();
    }

    /** Downloads a client, checks it, and keeps its shader files in {@code to}. */
    private static void load(URL from, String sha1, long size, File to) throws Exception {
        Files.createDirectories(to.getParentFile().toPath());
        File jar = new File(to.getPath() + ".client");
        File zip = new File(to.getPath() + ".new");
        try {
            HttpURLConnection c = (HttpURLConnection) from.openConnection(Minecraft.getMinecraft().getProxy());
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            if (c.getResponseCode() != 200) {
                throw new IOException("the server says " + c.getResponseCode());
            }
            MessageDigest d = MessageDigest.getInstance("SHA-1");
            long n = 0;
            try (InputStream in = c.getInputStream(); OutputStream out = Files.newOutputStream(jar.toPath())) {
                byte[] b = new byte[65536];
                for (int r = in.read(b); r >= 0; r = in.read(b)) {
                    n += r;
                    if (n > size) {
                        throw new IOException("longer than the " + size + " bytes it should have");
                    }
                    d.update(b, 0, r);
                    out.write(b, 0, r);
                }
            }
            if (n < size) {
                throw new IOException("it ended after " + n + " of " + size + " bytes");
            }
            String is = org.apache.commons.codec.binary.Hex.encodeHexString(d.digest());
            if (!is.equals(sha1)) {
                throw new IOException("its checksum is " + is + ", not " + sha1);
            }
            try (ZipFile z = new ZipFile(jar); ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip.toPath()))) {
                out.setComment(sha1);
                for (Map.Entry<String, String> e : read(z).entrySet()) {
                    out.putNextEntry(new ZipEntry(ASSETS + e.getKey()));
                    out.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                    out.closeEntry();
                }
            }
            Files.move(zip.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(jar.toPath());
            Files.deleteIfExists(zip.toPath());
        }
    }

    /** For self-tests: the files of a client that lies on this PC, or null when it is another. */
    @Nullable
    static Map<String, String> of(File jar, ChainFile.Era era) throws IOException {
        try (InputStream in = new FileInputStream(jar)) {
            if (!org.apache.commons.codec.digest.DigestUtils.sha1Hex(in).equals(client(era)[1])) {
                return null;
            }
        }
        try (ZipFile z = new ZipFile(jar)) {
            return read(z);
        }
    }
}
