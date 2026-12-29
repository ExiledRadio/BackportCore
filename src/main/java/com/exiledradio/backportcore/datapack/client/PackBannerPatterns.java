package com.exiledradio.backportcore.datapack.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.registry.BannerPatterns;

import com.google.gson.JsonObject;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureUtil;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.MetadataSerializer;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.BannerPattern;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The pictures and names of data packs' banner patterns. 1.12.2 draws patterns from
 * {@code minecraft:textures/entity/banner/<file>.png} only, so a pattern whose {@code asset_id} is {@code mypack:sun}
 * has the file {@code mypack/sun} ({@link BannerPatterns#file}), and this pack answers for that name with the resource
 * packs' {@code mypack:textures/entity/banner/sun.png}. Its tooltip line reads {@code <translation_key>.<color>}, as
 * today, in place of 1.12.2's {@code item.banner.<id>.<color>}.
 *
 * @since 1.9.0
 */
public final class PackBannerPatterns implements IResourcePack {

    private static final Pattern PATH = Pattern.compile("textures/entity/(banner|shield)/([a-z0-9_.-]+)/(.+\\.png)");
    private static final Set<String> DOMAINS = Collections.singleton("minecraft");
    private static boolean installed;

    private PackBannerPatterns() {
    }

    /** From Core's construction event, before the startup's resource load. */
    @SuppressWarnings("unchecked")
    public static synchronized void install() {
        if (installed) {
            return;
        }
        installed = true;
        try {
            ((List<IResourcePack>) ReflectionHelper.findField(Minecraft.class, "defaultResourcePacks", "field_110449_ao")
                    .get(Minecraft.getMinecraft())).add(0, new PackBannerPatterns());
        } catch (Exception e) {
            BackportCore.LOGGER.error("Data packs: banner patterns' pictures cannot be served.", e);
        }
        MinecraftForge.EVENT_BUS.register(new Names());
    }

    /** @return the picture a resource pack has for this 1.12.2 name, or null */
    @Nullable
    private static ResourceLocation source(ResourceLocation location) {
        if (!"minecraft".equals(location.getNamespace())) {
            return null;
        }
        Matcher m = PATH.matcher(location.getPath());
        return m.matches() && !"minecraft".equals(m.group(2))
                ? new ResourceLocation(m.group(2), "textures/entity/" + m.group(1) + "/" + m.group(3)) : null;
    }

    @Override
    public InputStream getInputStream(ResourceLocation location) throws IOException {
        ResourceLocation from = source(location);
        if (from == null) {
            throw new FileNotFoundException(location.toString());
        }
        BufferedImage in;
        try (IResource r = Minecraft.getMinecraft().getResourceManager().getResource(from)) {
            in = TextureUtil.readBufferedImage(r.getInputStream());
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(mask(in), "png", out);
        return new ByteArrayInputStream(out.toByteArray());
    }

    /** 1.12.2 reads a mask's opacity from red, later versions from alpha: both hold here. */
    static BufferedImage mask(BufferedImage in) {
        BufferedImage out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < in.getHeight(); y++) {
            for (int x = 0; x < in.getWidth(); x++) {
                int p = in.getRGB(x, y);
                int o = (p >>> 24) * (p >> 16 & 255) / 255;
                out.setRGB(x, y, o == 0 ? 0 : 0xFF000000 | o * 0x010101);
            }
        }
        return out;
    }

    @Override
    public boolean resourceExists(ResourceLocation location) {
        ResourceLocation from = source(location);
        if (from == null) {
            return false;
        }
        try (IResource r = Minecraft.getMinecraft().getResourceManager().getResource(from)) {
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    @Override
    public Set<String> getResourceDomains() {
        return DOMAINS;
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
        return BackportCore.MOD_ID + ":pack_banner_patterns";
    }

    /** @return the name of a pack's pattern in a color, or null for a pattern no pack has */
    @Nullable
    public static String name(String id, EnumDyeColor color) {
        JsonObject json = BannerPatterns.REGISTRY.get(id);
        if (json == null) {
            return null;
        }
        String key = json.has("translation_key") ? json.get("translation_key").getAsString()
                : "block.minecraft.banner." + id.replace(':', '.');
        String today = color == EnumDyeColor.SILVER ? "light_gray" : color.getName();
        return I18n.format(key + "." + today);
    }

    /** Banner and shield tooltips. */
    public static final class Names {
        private static final String KEY = "item.banner.";

        /** 1.12.2 lists the first six layers and leaves the others out. */
        private static final int LAYERS = 6;

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void tooltip(ItemTooltipEvent event) {
            NBTTagCompound tag = event.getItemStack().getSubCompound("BlockEntityTag");
            if (tag == null || !tag.hasKey("Patterns", Constants.NBT.TAG_LIST)) {
                return;
            }
            NBTTagList layers = tag.getTagList("Patterns", Constants.NBT.TAG_COMPOUND);
            List<String> lines = event.getToolTip();
            int from = 0;
            for (int i = 0; i < layers.tagCount() && i < LAYERS; i++) {
                String hash = layers.getCompoundTagAt(i).getString("Pattern");
                EnumDyeColor color = EnumDyeColor.byDyeDamage(layers.getCompoundTagAt(i).getInteger("Color") & 15);
                String id = BannerPatterns.idOfHash(hash);
                BannerPattern pattern = id == null ? null : BannerPatterns.legacy(id);
                String name = pattern == null ? null : name(id, color);
                if (name == null) {
                    continue;
                }
                // Two patterns may share a picture, so a layer is found by its place in the list and not by the line alone.
                String raw = KEY + BannerPatterns.fileName(pattern) + "." + color.getTranslationKey();
                for (int line = from; line < lines.size(); line++) {
                    if (lines.get(line).contains(raw)) {
                        lines.set(line, lines.get(line).replace(raw, name));
                        from = line + 1;
                        break;
                    }
                }
            }
        }
    }
}
