package com.exiledradio.backportcore.mcfunction;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackMeta;
import com.exiledradio.backportcore.datapack.PackRepository;

import net.minecraft.util.ResourceLocation;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Every copy of the files of some folders, from every enabled pack as today's game stacks them: mod jars, then
 * {@code config/backportcore/datapacks/}, then the world's {@code datapacks/} (folders and zips alike), each pack's
 * overlays on top of its base, a pack's filter hiding what is below it.
 *
 * @since 1.9.0
 */
public final class PackText {

    private PackText() {
    }

    /** One copy of a file. */
    static final class Copy {
        final String pack;
        final String path;
        final String text;

        Copy(String pack, String path, String text) {
            this.pack = pack;
            this.path = path;
            this.text = text;
        }
    }

    /**
     * @return id to the text of the copy that counts (the topmost pack's) of every file of these folders, as
     *         {@link #all} stacks them; for readers outside the function engine (the smithing page's material items)
     */
    public static Map<ResourceLocation, String> topTexts(String[] folders, String ext) {
        Map<ResourceLocation, String> out = new LinkedHashMap<ResourceLocation, String>();
        for (Map.Entry<ResourceLocation, List<Copy>> e : all(folders, ext).entrySet()) {
            List<Copy> copies = e.getValue();
            out.put(e.getKey(), copies.get(copies.size() - 1).text);
        }
        return out;
    }

    /** @return the packs in stacking order, lowest first */
    static List<PackRepository.Pack> packs() {
        List<PackRepository.Pack> out = new ArrayList<PackRepository.Pack>();
        out.addAll(PackRepository.modPacks());
        if (PackRepository.active()) {
            out.addAll(PackRepository.enabledGlobalPacks());
            for (PackRepository.Pack p : PackRepository.worldPacks()) {
                if (p.enabled()) {
                    out.add(p);
                }
            }
        }
        return out;
    }

    /**
     * @param folders folders under a namespace, older name first ({@code functions}, {@code function})
     * @param ext     {@code .mcfunction}
     * @return id to every copy, lowest pack first (the last is the one that counts for a function; a tag merges all)
     */
    static Map<ResourceLocation, List<Copy>> all(String[] folders, String ext) {
        Map<ResourceLocation, List<Copy>> out = new LinkedHashMap<ResourceLocation, List<Copy>>();
        for (PackRepository.Pack p : packs()) {
            if (!p.meta.filters.isEmpty()) {
                for (List<Copy> copies : out.values()) {
                    copies.removeIf(c -> {
                        for (PackMeta.Filter f : p.meta.filters) {
                            if (f.matchesDataPath(c.path)) {
                                return true;
                            }
                        }
                        return false;
                    });
                }
            }
            List<String> layers = new ArrayList<String>();
            layers.add("");
            if (p.source != PackRepository.Source.MOD) {
                for (PackMeta.Overlay o : p.overlays()) {
                    layers.add(o.directory + "/");
                }
            }
            try {
                read(p, layers, folders, ext, out);
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.error("Could not read the functions of data pack {}.", p.id, e);
            }
        }
        out.values().removeIf(List::isEmpty);
        return out;
    }

    private static void read(PackRepository.Pack p, List<String> layers, String[] folders, String ext,
                             Map<ResourceLocation, List<Copy>> out) throws IOException {
        // Within a pack an overlay's copy replaces the base's: only the top layer's copy is kept.
        Map<ResourceLocation, String[]> mine = new LinkedHashMap<ResourceLocation, String[]>();
        for (String layer : layers) {
            for (String file : p.files()) {
                if (!file.startsWith(layer + "data/") || !file.endsWith(ext)) {
                    continue;
                }
                String data = file.substring(layer.length());
                String[] parts = data.split("/", 3);
                if (parts.length < 3) {
                    continue;
                }
                String ns = parts[1];
                for (String folder : folders) {
                    String prefix = folder + "/";
                    if (parts[2].startsWith(prefix)) {
                        String path = parts[2].substring(prefix.length(), parts[2].length() - ext.length());
                        try {
                            ResourceLocation id = new ResourceLocation(ns, path);
                            if (!id.toString().equals(ns + ":" + path) || !valid(ns, path)) {
                                continue;
                            }
                            mine.remove(id);
                            mine.put(id, new String[] {file, data});
                        } catch (RuntimeException ignored) {
                            // not an id today's game reads either
                        }
                    }
                }
            }
        }
        if (mine.isEmpty()) {
            return;
        }
        if (p.file.isFile()) {
            try (ZipFile zip = new ZipFile(p.file)) {
                for (Map.Entry<ResourceLocation, String[]> e : mine.entrySet()) {
                    ZipEntry entry = zip.getEntry(p.base + e.getValue()[0]);
                    if (entry != null) {
                        try (InputStream in = zip.getInputStream(entry)) {
                            add(out, e.getKey(), new Copy(p.id, e.getValue()[1], text(in)));
                        }
                    }
                }
            }
        } else {
            File base = p.base.isEmpty() ? p.file : new File(p.file, p.base);
            for (Map.Entry<ResourceLocation, String[]> e : mine.entrySet()) {
                File f = new File(base, e.getValue()[0]);
                add(out, e.getKey(), new Copy(p.id, e.getValue()[1], new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)));
            }
        }
    }

    private static boolean valid(String ns, String path) {
        return ns.matches("[a-z0-9_.\\-]+") && path.matches("[a-z0-9_.\\-/]+");
    }

    private static void add(Map<ResourceLocation, List<Copy>> out, ResourceLocation id, Copy c) {
        out.computeIfAbsent(id, k -> new ArrayList<Copy>()).add(c);
    }

    private static String text(InputStream in) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            b.write(buf, 0, n);
        }
        String s = new String(b.toByteArray(), StandardCharsets.UTF_8);
        return s.startsWith("﻿") ? s.substring(1) : s;
    }
}
