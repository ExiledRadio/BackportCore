package com.exiledradio.backportcore.client.posteffect;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.client.modernpacks.ModernPacks;
import com.exiledradio.backportcore.mcfunction.client.PostEffectsClient;
import com.exiledradio.backportcore.sound.client.MojangAssets;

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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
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
 * Vanilla's shader files of the versions packs are made for. None is in Core's jar, and none is downloaded. When a picked
 * pack leans on one it does not bring, that version's client is looked for in the running launcher's own folder, which has
 * it once the version was installed there. It is checked against the SHA-1 below, only read, and its shader files are kept
 * in {@code backportcore/vanilla-shaders/<version>.zip} in the game folder. When the launcher lacks it, a chat message says
 * which version to install ({@link VanillaShaderPrompt}). Until then, or with {@code vanillaShaderFiles} off, 1.12.2 draws
 * as it does.
 *
 * @since 1.9.0
 */
final class VanillaShaders {

    /** Version, SHA-1 of its client, size. As in Mojang's version files. */
    private static final String[][] CLIENTS = {
        {"1.20.1", "0c3ec587af28e5a785c0b4a7b8a30f9a8f78f838", "23028853"}, {"1.21.1", "30c73b1c5da787909b2f73340419fdf13b9def88", "26836906"},
        {"1.21.4", "a7e5a6024bfd3cd614625aa05629adf760020304", "28335587"}, {"1.21.5", "b88808bbb3da8d9f453694b5d8f74a3396f1a533", "28984409"},
        {"1.21.8", "a19d9badbea944a4369fd0059e53bf7286597576", "29525242"}, {"1.21.10", "d3bdf582a7fa723ce199f3665588dcfe6bf9aca8", "30592168"},
        {"1.21.11", "ba2df812c2d12e0219c489c4cd9a5e1f0760f5bd", "31152600"}, {"26.1", "191771837687b766537a8c4607cb6fad79c533a1", "38113398"},
        {"26.2", "2dc72797acbc1b63fc16a11c4ac393605f453754", "39193383"}, {"26.3", "e877b6a07acd633fb3bb475002175cec036e7b87", "41483720"},
        {"26.4", "4c2bf9e253762186ec9d85a4583ace96caa2a82e", "42626456"}};

    private static final String ASSETS = "assets/minecraft/";

    /** What is read, by version: path under {@code assets/minecraft/} and text. */
    private static final Map<ChainFile.Era, Map<String, String>> FILES = new EnumMap<ChainFile.Era, Map<String, String>>(ChainFile.Era.class);
    /** The names of the files each version has ({@code vanilla_shaders.json}), known without them. */
    private static Map<String, Set<String>> index;
    private static final Set<ChainFile.Era> COMING = Collections.synchronizedSet(EnumSet.noneOf(ChainFile.Era.class));
    private static final Set<ChainFile.Era> FAILED = Collections.synchronizedSet(EnumSet.noneOf(ChainFile.Era.class));
    /** Needed, and the launcher does not have the version. */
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
     * @param needed whether to look for the version's files when they are not here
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
            BackportCore.LOGGER.warn("Vanilla's shaders in {} do not read ({}); they are read again.", zip, e.toString());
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

    // ---- from the launcher

    private static void fetch(ChainFile.Era era) {
        if (!CoreConfig.textures.vanillaShaderFiles) {
            if (!saidOff) {
                saidOff = true;
                BackportCore.LOGGER.info("A resource pack leans on Minecraft {}'s own shader files. They are not read (vanillaShaderFiles is "
                        + "off), so 1.12.2 draws what needs them.", era.folder);
            }
            return;
        }
        if (FAILED.contains(era) || COMING.contains(era) || WAITING.contains(era)) {
            return;
        }
        File jar = installed(era);
        if (jar == null) {
            WAITING.add(era);
            BackportCore.LOGGER.info("A resource pack leans on Minecraft {}'s own shader files. Install that version once in this launcher and restart the "
                    + "game; until then 1.12.2 draws what needs them.", era.folder);
            return;
        }
        take(era, jar);
    }

    /** @return the version's client where launchers keep it: Mojang's and CurseForge's, or Prism's and MultiMC's; null when it is not installed */
    @Nullable
    private static File installed(ChainFile.Era era) {
        File assets = MojangAssets.launcherAssets();
        File root = assets == null ? null : assets.getAbsoluteFile().getParentFile();
        if (root == null) {
            return null;
        }
        String v = era.folder;
        for (String path : new String[] {"versions/" + v + "/" + v + ".jar", "libraries/com/mojang/minecraft/" + v + "/minecraft-" + v + "-client.jar"}) {
            File f = new File(root, path);
            if (f.isFile() && f.length() == Long.parseLong(client(era)[2])) {
                return f;
            }
        }
        return null;
    }

    /** @return the versions the player is to be told about */
    static Set<ChainFile.Era> waiting() {
        synchronized (WAITING) {
            return WAITING.isEmpty() ? EnumSet.noneOf(ChainFile.Era.class) : EnumSet.copyOf(WAITING);
        }
    }

    /** The packs were read again: they say anew what they need. */
    static void forget() {
        WAITING.clear();
    }

    /** Reads the shader files out of the launcher's client, off the game's thread. */
    private static void take(ChainFile.Era era, File jar) {
        if (!COMING.add(era)) {
            return;
        }
        Thread t = new Thread(() -> {
            boolean ok = false;
            try {
                Map<String, String> files = of(jar, era);
                if (files == null) {
                    throw new IOException("the launcher's file is not Mojang's");
                }
                keep(files, client(era)[1], cache(era));
                ok = true;
                BackportCore.LOGGER.info("Minecraft {}'s shader files were read from the launcher's copy of that version.", era.folder);
            } catch (Exception e) {
                FAILED.add(era);
                BackportCore.LOGGER.warn("Minecraft {}'s shader files could not be read ({}); 1.12.2 draws what needs them until the next start.", era.folder,
                        e.toString());
            }
            COMING.remove(era);
            if (ok) {
                Minecraft.getMinecraft().addScheduledTask(PostEffectsClient::reload);
            }
        }, "Backport Core vanilla shaders " + era.folder);
        t.setDaemon(true);
        t.start();
    }

    private static void keep(Map<String, String> files, String sha1, File to) throws IOException {
        Files.createDirectories(to.getParentFile().toPath());
        File zip = new File(to.getPath() + ".new");
        try {
            try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip.toPath()))) {
                out.setComment(sha1);
                for (Map.Entry<String, String> e : files.entrySet()) {
                    out.putNextEntry(new ZipEntry(ASSETS + e.getKey()));
                    out.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                    out.closeEntry();
                }
            }
            Files.move(zip.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(zip.toPath());
        }
    }

    /** @return the shader files of a client on this PC, or null when it is not Mojang's of that version */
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
