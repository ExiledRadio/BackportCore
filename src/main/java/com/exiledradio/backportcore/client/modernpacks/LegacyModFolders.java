package com.exiledradio.backportcore.client.modernpacks;

import java.awt.image.BufferedImage;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.client.resources.FallbackResourceManager;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.MetadataSerializer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * A 1.12.2 pack's textures for other 1.12.2 mods that added the same blocks and items as the backports, served for the
 * backports' own textures.
 *
 * <p>Packs made for 1.12.2 (Oldernity and others) retexture Future MC's barrel under {@code futuremc:block/barrel_side},
 * not Village &amp; Pillage's {@code villagerbackport:blocks/barrel_side}. A backport texture the pack lacks under the
 * backport's own name is looked up under these mods' folders, by the same vanilla name ({@link BackportTextures#vanillaNames}).
 * One bridge sits right above its pack in each backport's namespace, so pack order works as usual.
 */
@SideOnly(Side.CLIENT)
final class LegacyModFolders implements IResourcePack {

    /** {namespace, folder} of 1.12.2 mods whose files carry vanilla's names for the same block or item, most likely first. */
    private static final String[][] DONORS = {
            {"futuremc", "block/", "item/"},
            {"oe", "blocks/", "items/"},
            {"greenery", "blocks/", "items/"},
            {"gwdeepslate", "blocks/", "items/"},
            {"gwblackstone", "blocks/", "items/"},
            {"leatherworks", "blocks/", "items/"},
    };

    private final IResourcePack pack;
    private final Set<String> domains;

    private LegacyModFolders(IResourcePack pack, Set<String> domains) {
        this.pack = pack;
        this.domains = domains;
    }

    /** @return a bridge for 1.12.2 pack {@code pack}, or null when it has none of the donor folders */
    @Nullable
    static LegacyModFolders of(IResourcePack pack) {
        Set<String> theirs;
        try {
            theirs = pack.getResourceDomains();
        } catch (RuntimeException e) {
            return null;
        }
        if (theirs == null) {
            return null;
        }
        for (String[] d : DONORS) {
            if (theirs.contains(d[0])) {
                Set<String> mine = new LinkedHashSet<>(BackportTextures.namespaces());
                mine.removeAll(theirs);
                return mine.isEmpty() ? null : new LegacyModFolders(pack, Collections.unmodifiableSet(mine));
            }
        }
        return null;
    }

    /**
     * Puts a bridge above every picked 1.12.2 pack that has a donor folder, in each backport namespace.
     *
     * @param picked the picked packs, lowest first
     * @param rank   load order of every pack (higher wins)
     * @param modern packs read as later versions (left out: their own view serves the backports)
     */
    static void bridge(Map<String, FallbackResourceManager> domains, List<IResourcePack> picked, Map<IResourcePack, Integer> rank,
            Set<IResourcePack> modern, Function<FallbackResourceManager, List<IResourcePack>> packsOf) {
        List<String> used = new ArrayList<>();
        for (IResourcePack p : picked) {
            if (modern.contains(p)) {
                continue;
            }
            LegacyModFolders b = of(p);
            if (b == null) {
                continue;
            }
            int mine = rank.containsKey(p) ? rank.get(p) : Integer.MAX_VALUE;
            rank.put(b, mine);
            for (String d : b.domains) {
                FallbackResourceManager f = domains.get(d);
                if (f == null) {
                    continue;
                }
                List<IResourcePack> packs = packsOf.apply(f);
                int at = 0;
                while (at < packs.size() && (rank.containsKey(packs.get(at)) ? rank.get(packs.get(at)) : -1) <= mine) {
                    at++;
                }
                packs.add(at, b);
            }
            used.add(p.getPackName());
        }
        if (!used.isEmpty()) {
            BackportCore.LOGGER.info("Resource packs: other 1.12.2 mods' textures serve the backports' from {}", used);
        }
    }

    /** @return the pack's file for backport texture {@code location}, under a donor mod's folder, or null */
    @Nullable
    private ResourceLocation donor(ResourceLocation location) {
        String path = location.getPath();
        if (!domains.contains(location.getNamespace()) || !path.startsWith("textures/")) {
            return null;
        }
        String ext = path.endsWith(".png.mcmeta") ? ".png.mcmeta" : path.endsWith(".png") ? ".png" : null;
        if (ext == null) {
            return null;
        }
        String name = path.substring("textures/".length(), path.length() - ext.length());
        for (String vanilla : BackportTextures.vanillaNames(location.getNamespace(), name)) {
            boolean block = vanilla.startsWith("block/");
            if (!block && !vanilla.startsWith("item/")) {
                continue;
            }
            String rest = vanilla.substring(vanilla.indexOf('/') + 1);
            for (String[] d : DONORS) {
                // The image decides: an .mcmeta is served only from where its image is.
                ResourceLocation image = new ResourceLocation(d[0], "textures/" + (block ? d[1] : d[2]) + rest + ".png");
                if (pack.resourceExists(image)) {
                    return ext.equals(".png") ? image : new ResourceLocation(d[0], image.getPath() + ".mcmeta");
                }
            }
        }
        return null;
    }

    @Override
    public InputStream getInputStream(ResourceLocation location) throws IOException {
        ResourceLocation d = donor(location);
        if (d == null) {
            throw new FileNotFoundException(location.toString());
        }
        return pack.getInputStream(d);
    }

    @Override
    public boolean resourceExists(ResourceLocation location) {
        ResourceLocation d = donor(location);
        return d != null && pack.resourceExists(d);
    }

    @Override
    public Set<String> getResourceDomains() {
        return domains;
    }

    @Nullable
    @Override
    public <T extends IMetadataSection> T getPackMetadata(MetadataSerializer serializer, String section) throws IOException {
        return pack.getPackMetadata(serializer, section);
    }

    @Override
    public BufferedImage getPackImage() throws IOException {
        return pack.getPackImage();
    }

    @Override
    public String getPackName() {
        return pack.getPackName() + " (other mods' folders)";
    }
}
