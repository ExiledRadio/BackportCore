package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.gen.structure.StructureBoundingBox;

import javax.annotation.Nullable;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads structure files and keeps the ones used last. */
final class TemplateFiles {

    /** How many blocks the loaded templates may have together: about a tenth of the memory the game may use. */
    private static final long MOST_BLOCKS = Math.max(1000000L, Runtime.getRuntime().maxMemory() / 1000L);
    /** The loaded ones, the one asked for longest ago first; it is let go when they have too many blocks together. */
    private static final Map<ResourceLocation, ModernTemplate> CACHE = new LinkedHashMap<ResourceLocation, ModernTemplate>(64, 0.75F, true);
    /** What laying out a structure needs of each template, kept. */
    private static final Map<ResourceLocation, Frame> FRAMES = new HashMap<ResourceLocation, Frame>();
    /** Templates read from the world's own files, or missing from every jar: read again by the next Generate. */
    private static final Set<ResourceLocation> FROM_WORLD = new LinkedHashSet<ResourceLocation>();
    private static long blocksLoaded;

    private TemplateFiles() {
    }

    /** A template without its blocks: how large it is and where another piece may join on. */
    static final class Frame {
        final BlockPos size;
        /** As today's StructureTemplate keeps blocks with data: by y, then x, then z. */
        final List<ModernTemplate.Jigsaw> jigsaws;

        Frame(ModernTemplate t) {
            this.size = t.size;
            List<ModernTemplate.Jigsaw> sorted = new ArrayList<ModernTemplate.Jigsaw>(t.jigsaws);
            sorted.sort(Comparator.<ModernTemplate.Jigsaw>comparingInt(j -> j.pos.getY()).thenComparingInt(j -> j.pos.getX())
                    .thenComparingInt(j -> j.pos.getZ()));
            this.jigsaws = Collections.unmodifiableList(sorted);
        }

        StructureBoundingBox box(BlockPos origin, TemplatePlacement placement) {
            return ModernTemplate.boundingBox(this.size, origin, placement);
        }
    }

    /** @return the frame of a template, reading its file only the first time */
    static Frame frame(ResourceLocation id) {
        synchronized (CACHE) {
            Frame known = FRAMES.get(id);
            if (known != null) {
                return known;
            }
        }
        Frame out = new Frame(load(id));
        synchronized (CACHE) {
            FRAMES.put(id, out);
        }
        return out;
    }

    /** Lets go of the templates asked for longest ago, never of the last one. Call with the lock of {@link #CACHE}. */
    private static void makeRoom() {
        Iterator<ModernTemplate> it = CACHE.values().iterator();
        while (blocksLoaded > MOST_BLOCKS && CACHE.size() > 1 && it.hasNext()) {
            blocksLoaded -= it.next().blocks.size();
            it.remove();
        }
    }

    /** What {@link ModernTemplate#load} does. */
    public static ModernTemplate load(ResourceLocation id) {
        synchronized (CACHE) {
            ModernTemplate known = CACHE.get(id);
            if (known != null) {
                return known;
            }
        }
        boolean[] fromWorld = {false};
        NBTTagCompound tag = file(id, fromWorld);
        ModernTemplate template;
        if (tag == null) {
            BackportCore.LOGGER.error("Structure {} is missing; it will be left out.", id);
            template = new ModernTemplate(id, new NBTTagCompound());
            fromWorld[0] = true;
        } else {
            template = ModernTemplate.read(id, tag);
        }
        synchronized (CACHE) {
            ModernTemplate before = CACHE.put(id, template);
            blocksLoaded += template.blocks.size() - (before == null ? 0 : before.blocks.size());
            makeRoom();
            if (fromWorld[0]) {
                FROM_WORLD.add(id);
            }
        }
        return template;
    }

    /** The file {@link #load} reads, or null. @param fromWorld set when it is one of the open world's own */
    @Nullable
    static NBTTagCompound file(ResourceLocation id, boolean[] fromWorld) {
        for (String place : new String[] {"/assets/%s/structures/", "/assets/%s/structure/", "data/%s/structure/", "data/%s/structures/"}) {
            String path = String.format(place, id.getNamespace()) + id.getPath() + ".nbt";
            // Today's datapack layout (data/) is read from a jar or a structure pack (DataPacks).
            InputStream in = path.startsWith("/") ? ModernTemplate.class.getResourceAsStream(path) : DataPacks.open(path);
            if (in == null) {
                continue;
            }
            try (InputStream closed = in) {
                return CompressedStreamTools.readCompressed(closed);
            } catch (Exception e) {
                BackportCore.LOGGER.error("Could not read structure file {}.", path, e);
            }
            break;
        }
        // A template saved in this world (a 1.12.2 structure block, a world data pack): read for a jigsaw block.
        File file = WorldFiles.template(id);
        if (file != null) {
            try (InputStream in = new FileInputStream(file)) {
                fromWorld[0] = true;
                return CompressedStreamTools.readCompressed(in);
            } catch (Exception e) {
                BackportCore.LOGGER.error("Could not read structure file {}.", file, e);
            }
        }
        return null;
    }

    /** What {@link ModernTemplate#clearCache} does. */
    public static void clearCache() {
        synchronized (CACHE) {
            CACHE.clear();
            FRAMES.clear();
            blocksLoaded = 0L;
            FROM_WORLD.clear();
        }
    }

    /** What {@link ModernTemplate#forgetWorldTemplates} does. */
    public static void forgetWorldTemplates() {
        synchronized (CACHE) {
            for (ResourceLocation id : FROM_WORLD) {
                ModernTemplate t = CACHE.remove(id);
                blocksLoaded -= t == null ? 0 : t.blocks.size();
                FRAMES.remove(id);
            }
            FROM_WORLD.clear();
        }
        JigsawPools.clearCache();
    }
}
