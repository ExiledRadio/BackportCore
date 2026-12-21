package com.exiledradio.backportcore.sound.client;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.MetadataSerializer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The sounds {@link MojangAssets} fetched, under the backports' own names ({@code <namespace>:sounds/...ogg}). It sits
 * right above vanilla's own pack, below every mod's jar and every resource pack: while a jar still ships a file the
 * jar's copy plays (the same bytes), and a player's pack still wins. A file this PC lacks is not answered, so the
 * sound is the jar's, or, with neither, its event falls back as {@link SoundLevels} says.
 */
@SideOnly(Side.CLIENT)
final class MojangSoundPack implements IResourcePack {

    static final MojangSoundPack INSTANCE = new MojangSoundPack();

    private MojangSoundPack() {
    }

    @SuppressWarnings("unchecked")
    static void install() {
        if (MojangAssets.rows().isEmpty()) {
            return;
        }
        try {
            List<IResourcePack> packs = (List<IResourcePack>) ReflectionHelper.findField(Minecraft.class,
                    "defaultResourcePacks", "field_110449_ao").get(Minecraft.getMinecraft());
            // Index 0 is vanilla's own pack; everything later wins over this one.
            packs.add(Math.min(1, packs.size()), INSTANCE);
        } catch (Exception e) {
            BackportCore.LOGGER.error("Mojang sounds: could not add the sound pack; the jars' own sounds play", e);
        }
    }

    @Nullable
    private static File find(ResourceLocation location) {
        MojangAssets.Row row = MojangAssets.rows().get(location.toString());
        if (row == null) {
            return null;
        }
        File f = MojangAssets.file(row);
        if (f == null) {
            MojangAssets.missed = true;
        }
        return f;
    }

    /** @return true when this sound file is one of Mojang's that Core fetches, and this PC lacks it */
    static boolean lacks(ResourceLocation location) {
        MojangAssets.Row row = MojangAssets.rows().get(location.toString());
        return row != null && MojangAssets.file(row) == null;
    }

    @Override
    public InputStream getInputStream(ResourceLocation location) throws IOException {
        File f = find(location);
        if (f == null) {
            throw new FileNotFoundException(location.toString());
        }
        return MojangAssets.open(f);
    }

    @Override
    public boolean resourceExists(ResourceLocation location) {
        return find(location) != null;
    }

    @Override
    public Set<String> getResourceDomains() {
        Set<String> out = new HashSet<String>();
        for (String key : MojangAssets.rows().keySet()) {
            out.add(key.substring(0, key.indexOf(':')));
        }
        return out;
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
        return BackportCore.MOD_ID + ":mojang_sounds";
    }
}
