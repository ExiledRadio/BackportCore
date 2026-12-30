package com.exiledradio.backportcore.datapack;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.util.Constants;

import org.apache.commons.codec.digest.DigestUtils;
import org.apache.commons.io.IOUtils;

import javax.annotation.Nullable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which of the world's data packs need a resource pack: those that give items a picture of their own
 * ({@code item_model} outside {@code minecraft}) and those with an {@code assets} folder next to their {@code data}. A
 * data pack has no field that says so, and without the resource pack its items have missing textures, in today's game
 * too. The packs are read on a thread of their own after each load; the clients get the result and look whether a
 * resource pack that is on has the pictures ({@code client.PackResourcesClient}).
 *
 * @since 1.9.0
 */
public final class PackResources {

    /** How many of a pack's files are named to the clients: enough to tell, whatever the pack's size. */
    static final int SAMPLE = 48;

    /** {@code "minecraft:item_model": "a:b"}, {@code item_model="a:b"}, {@code item_model:'a:b'}, quotes escaped or not. */
    private static final Pattern MODEL = Pattern.compile("item_model\\\\*[\"']?\\s*[:=]\\s*\\\\*[\"']([a-z0-9_.-]+):([a-z0-9_./-]+)\\\\*[\"']");

    private static final AtomicInteger RUN = new AtomicInteger();
    @Nullable
    private static volatile NBTTagCompound current;

    private PackResources() {
    }

    /** @return what the clients get, or null while the packs are read and without any that needs one */
    @Nullable
    public static NBTTagCompound current() {
        return current;
    }

    /** Server: the packs were (re)read. */
    static void loaded(@Nullable MinecraftServer server) {
        int run = RUN.incrementAndGet();
        current = null;
        if (server == null || !PackRepository.active()) {
            return;
        }
        List<PackRepository.Pack> packs = new ArrayList<PackRepository.Pack>();
        for (PackRepository.Pack p : PackRepository.all()) {
            if (p.enabled() && !p.required()) {
                packs.add(p);
            }
        }
        if (packs.isEmpty()) {
            return;
        }
        File world = PackRepository.worldRoot();
        Thread t = new Thread(() -> {
            NBTTagCompound found = read(packs, world, run);
            if (found != null && RUN.get() == run) {
                current = found;
                server.addScheduledTask(() -> {
                    if (RUN.get() == run) {
                        WorldPackSync.sendResources(server, found);
                    }
                });
            }
        }, "Backport Core data packs' resource packs");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    static void closed() {
        RUN.incrementAndGet();
        current = null;
    }

    @Nullable
    private static NBTTagCompound read(List<PackRepository.Pack> packs, @Nullable File world, int run) {
        NBTTagList list = new NBTTagList();
        for (PackRepository.Pack p : packs) {
            if (RUN.get() != run) {
                return null;
            }
            try {
                NBTTagCompound one = read(p, world);
                if (one != null) {
                    list.appendTag(one);
                    BackportCore.LOGGER.info("Data pack {} {}: players need its resource pack for the pictures.", p.id, one.getBoolean("own")
                            ? "has pictures or sounds of its own" : "gives items " + one.getInteger("models") + " pictures that are not in it");
                }
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.warn("Data pack {}: could not see whether it needs a resource pack ({}).", p.id, e.toString());
            }
        }
        if (list.tagCount() == 0) {
            return null;
        }
        NBTTagCompound root = new NBTTagCompound();
        root.setTag("packs", list);
        return root;
    }

    /** @return the pack's name, its SHA-1 when it is one file, and some of the models and files it needs; null when none */
    @Nullable
    static NBTTagCompound read(PackRepository.Pack p, @Nullable File world) throws IOException {
        Set<String> models = new TreeSet<String>();
        Set<String> assets = new TreeSet<String>();
        for (String f : p.files()) {
            int a = f.startsWith("assets/") ? 0 : f.indexOf("/assets/") + 1;
            if ((a > 0 || f.startsWith("assets/")) && !f.contains("data/")) {
                String rest = f.substring(a + 7);
                int s = rest.indexOf('/');
                // Translations alone are no need: packs put the text next to the key as its fallback.
                if (s > 0 && !rest.startsWith("minecraft/") && !rest.startsWith("lang/", s + 1)
                        && (rest.endsWith(".png") || rest.endsWith(".json") || rest.endsWith(".ogg"))) {
                    assets.add(rest.substring(0, s) + ":" + rest.substring(s + 1));
                }
            }
            if (!(f.endsWith(".json") || f.endsWith(".mcfunction")) || !f.contains("data/") || f.contains("/worldgen/") || f.contains("/tags/")) {
                continue;
            }
            try (InputStream in = p.open(f)) {
                if (in != null) {
                    models(new String(IOUtils.toByteArray(in), StandardCharsets.UTF_8), models);
                }
            }
        }
        if (models.isEmpty() && assets.isEmpty()) {
            return null;
        }
        NBTTagCompound tag = new NBTTagCompound();
        File zip = p.source == PackRepository.Source.WORLD && world != null
                ? new File(new File(world, "datapacks"), p.id.substring(p.id.indexOf('/') + 1)) : p.file;
        String name = zip.getName();
        tag.setString("name", name.toLowerCase(Locale.ROOT).endsWith(".zip") ? name.substring(0, name.length() - 4) : name);
        if (zip.isFile()) {
            try (InputStream in = Files.newInputStream(zip.toPath())) {
                tag.setString("sha1", DigestUtils.sha1Hex(in));
            }
        }
        // For this computer's own game alone: never sent (WorldPackSync.sendResources).
        tag.setString("file", zip.getPath());
        tag.setInteger("models", models.size());
        tag.setBoolean("own", !assets.isEmpty());
        tag.setTag("model", sample(models));
        tag.setTag("asset", sample(assets));
        return tag;
    }

    /** Adds every item model {@code text} names outside {@code minecraft}. */
    public static void models(String text, Set<String> out) {
        Matcher m = MODEL.matcher(text);
        while (m.find()) {
            if (!m.group(1).equals("minecraft")) {
                out.add(m.group(1) + ":" + m.group(2));
            }
        }
    }

    private static NBTTagList sample(Set<String> all) {
        List<String> in = new ArrayList<String>(all);
        NBTTagList out = new NBTTagList();
        int n = Math.min(SAMPLE, in.size());
        for (int i = 0; i < n; i++) {
            out.appendTag(new NBTTagString(in.get((int) ((long) i * in.size() / n))));
        }
        return out;
    }

    /** @return the strings of a list in one pack's tag */
    public static Set<String> names(NBTTagCompound pack, String key) {
        Set<String> out = new LinkedHashSet<String>();
        NBTTagList l = pack.getTagList(key, Constants.NBT.TAG_STRING);
        for (int i = 0; i < l.tagCount(); i++) {
            out.add(l.getStringTagAt(i));
        }
        return out;
    }
}
