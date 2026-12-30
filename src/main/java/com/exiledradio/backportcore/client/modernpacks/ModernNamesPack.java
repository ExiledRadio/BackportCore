package com.exiledradio.backportcore.client.modernpacks;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.MetadataSerializer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.awt.image.BufferedImage;
import java.io.Closeable;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Vanilla's block and item textures by today's names ({@code minecraft:textures/block/piston_side.png}), which data
 * packs name (an advancement tab's background). The lowest of the client's packs, so it only answers for a file nothing
 * else has: with 1.12.2's texture under its old name, else a backport's own ({@code villagerbackport:blocks/loom_side}).
 * Both are read through the resource manager, so a player's resource pack still changes them.
 *
 * @since 1.9.0
 */
@SideOnly(Side.CLIENT)
public final class ModernNamesPack implements IResourcePack {

    private static final String PNG = ".png";
    private static final String META = ".png.mcmeta";
    private static final String[] FOLDERS = {"blocks/shared/", "blocks/modern/"};
    private static boolean installed;

    private ModernNamesPack() {
    }

    /** From Core's construction event, before the startup's resource load. */
    @SuppressWarnings("unchecked")
    public static synchronized void install() {
        if (installed) {
            return;
        }
        try {
            List<IResourcePack> packs = (List<IResourcePack>) ReflectionHelper.findField(Minecraft.class,
                    "defaultResourcePacks", "field_110449_ao").get(Minecraft.getMinecraft());
            packs.add(0, new ModernNamesPack());
            installed = true;
        } catch (Exception e) {
            BackportCore.LOGGER.error("Could not add today's texture names; data pack advancement backgrounds may show the missing texture.", e);
        }
    }

    /** @return where {@code minecraft:block/<name>} or {@code minecraft:item/<name>} may be here, most likely first */
    static List<ResourceLocation> candidates(String name) {
        List<ResourceLocation> out = new ArrayList<ResourceLocation>();
        String legacy = PackNames.legacyTexture(name, Integer.MAX_VALUE);
        if (legacy != null) {
            out.add(new ResourceLocation("minecraft", legacy));
        }
        int slash = name.indexOf('/');
        String folder = name.substring(0, slash);
        String file = name.substring(slash + 1);
        // A 1.12.2 name no later version changed is in no table.
        out.add(new ResourceLocation("minecraft", folder + "s/" + file));
        List<String> namespaces = new ArrayList<String>(BackportTextures.namespaces());
        // The backports' own before Core's supplied copies.
        namespaces.remove(BackportCore.MOD_ID);
        for (String ns : namespaces) {
            out.add(new ResourceLocation(ns, folder + "/" + file));
            out.add(new ResourceLocation(ns, folder + "s/" + file));
        }
        if ("block".equals(folder)) {
            for (String f : FOLDERS) {
                out.add(new ResourceLocation(BackportCore.MOD_ID, f + file));
            }
        }
        return out;
    }

    /** @return the file that stands for this one, or null when it is not a block or item texture, or nothing here has it */
    @Nullable
    private static ResourceLocation source(ResourceLocation location) {
        String path = location.getPath();
        if (!"minecraft".equals(location.getNamespace()) || !path.startsWith("textures/block/") && !path.startsWith("textures/item/")) {
            return null;
        }
        String end = path.endsWith(PNG) ? PNG : path.endsWith(META) ? META : null;
        if (end == null) {
            return null;
        }
        IResourceManager manager = Minecraft.getMinecraft().getResourceManager();
        for (ResourceLocation c : candidates(path.substring("textures/".length(), path.length() - end.length()))) {
            ResourceLocation png = new ResourceLocation(c.getNamespace(), "textures/" + c.getPath() + PNG);
            if (has(manager, png)) {
                ResourceLocation found = PNG.equals(end) ? png : new ResourceLocation(c.getNamespace(), "textures/" + c.getPath() + META);
                return PNG.equals(end) || has(manager, found) ? found : null;
            }
        }
        return null;
    }

    private static boolean has(IResourceManager manager, ResourceLocation location) {
        try (Closeable r = manager.getResource(location)) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    @Override
    public InputStream getInputStream(ResourceLocation location) throws IOException {
        ResourceLocation from = source(location);
        if (from == null) {
            throw new FileNotFoundException(location.toString());
        }
        return Minecraft.getMinecraft().getResourceManager().getResource(from).getInputStream();
    }

    @Override
    public boolean resourceExists(ResourceLocation location) {
        return source(location) != null;
    }

    @Override
    public Set<String> getResourceDomains() {
        return Collections.singleton("minecraft");
    }

    @Nullable
    @Override
    public <T extends IMetadataSection> T getPackMetadata(MetadataSerializer serializer, String section) {
        return null;
    }

    @Override
    public BufferedImage getPackImage() throws IOException {
        throw new FileNotFoundException("pack.png");
    }

    @Override
    public String getPackName() {
        return BackportCore.MOD_ID + ":todays_texture_names";
    }
}
