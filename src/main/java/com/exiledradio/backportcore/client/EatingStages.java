package com.exiledradio.backportcore.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.annotation.Nullable;
import javax.imageio.ImageIO;

import com.exiledradio.backportcore.BackportCore;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourcePack;
import net.minecraft.client.resources.data.IMetadataSection;
import net.minecraft.client.resources.data.MetadataSerializer;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Eating Animation (its 1.12.2 port) shows food and drinks in stages while they are used, with pictures of its own
 * drawn from vanilla's. With a resource pack that has its own picture of the item (Faithful's potion), the item went
 * back to vanilla's look as soon as it was used. Here each stage is drawn from the pack's picture ({@link StagePainter}).
 *
 * <p>An in-memory pack above the mods' own and below every resource pack the player picks, so a pack with stages of its
 * own keeps them. Only for items whose picture in use is none of vanilla's looks; the rest stay the mod's.
 */
@SideOnly(Side.CLIENT)
public final class EatingStages {

    static final String MOD = "eatinganimation";
    private static final String DIR = "textures/items/";
    private static final Pattern STAGE = Pattern.compile("textures/items/([a-z_]+)_(?:eating|drinking)_\\d\\.png");
    private static final byte[] NONE = new byte[0];
    private static final Map<String, byte[]> DONE = new ConcurrentHashMap<String, byte[]>();

    private EatingStages() {
    }

    /** From {@link ModernTextures#install()}: every mod's own pack is listed by then. */
    static void install(List<IResourcePack> defaults) {
        defaults.add(new Pack(defaults));
        MinecraftForge.EVENT_BUS.register(new EatingStages());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void stitchPre(TextureStitchEvent.Pre event) {
        if (event.getMap() == Minecraft.getMinecraft().getTextureMapBlocks()) {
            DONE.clear();
        }
    }

    @SubscribeEvent
    public void stitchPost(TextureStitchEvent.Post event) {
        if (event.getMap() != Minecraft.getMinecraft().getTextureMapBlocks()) {
            return;
        }
        int n = 0;
        for (byte[] b : DONE.values()) {
            n += b == NONE ? 0 : 1;
        }
        if (n > 0) {
            BackportCore.LOGGER.info("Eating Animation: {} picture(s) drawn from the resource pack's items", n);
        }
    }

    private static final class Pack implements IResourcePack {

        private final List<IResourcePack> defaults;

        Pack(List<IResourcePack> defaults) {
            this.defaults = defaults;
        }

        @Nullable
        private InputStream below(ResourceLocation loc) throws IOException {
            for (int i = defaults.indexOf(this) - 1; i >= 0; i--) {
                if (defaults.get(i).resourceExists(loc)) {
                    return defaults.get(i).getInputStream(loc);
                }
            }
            return null;
        }

        /** @return the picture of the whole item a stage belongs to, as the item's model names it; null if not a stage */
        @Nullable
        private ResourceLocation whole(String path) throws IOException {
            if (path.equals(DIR + "bottle_without_cork.png")) {
                return new ResourceLocation(DIR + "potion_bottle_drinkable.png");
            }
            Matcher m = STAGE.matcher(path);
            if (!m.matches()) {
                return null;
            }
            if (m.group(1).equals("potion_overlay")) {
                return new ResourceLocation(DIR + "potion_overlay.png");
            }
            try (InputStream in = below(new ResourceLocation("models/item/" + m.group(1) + ".json"))) {
                if (in == null) {
                    return null;
                }
                JsonObject model = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                ResourceLocation t = new ResourceLocation(model.getAsJsonObject("textures").get("layer0").getAsString());
                return new ResourceLocation(t.getNamespace(), "textures/" + t.getPath() + ".png");
            }
        }

        private byte[] draw(ResourceLocation loc) {
            byte[] done = DONE.get(loc.getPath());
            if (done != null) {
                return done;
            }
            byte[] out = NONE;
            try {
                ResourceLocation whole = whole(loc.getPath());
                BufferedImage p = whole == null ? null : drawn(loc, whole);
                if (p != null) {
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    ImageIO.write(p, "png", bytes);
                    out = bytes.toByteArray();
                }
            } catch (IOException | RuntimeException e) {
                BackportCore.LOGGER.debug("Eating Animation: could not redraw {}", loc, e);
            }
            DONE.put(loc.getPath(), out);
            return out;
        }

        @Nullable
        private BufferedImage drawn(ResourceLocation loc, ResourceLocation whole) throws IOException {
            Minecraft mc = Minecraft.getMinecraft();
            BufferedImage current;
            try (IResource r = mc.getResourceManager().getResource(whole)) {
                current = BasePainter.argb(ImageIO.read(r.getInputStream()));
            }
            List<BufferedImage> looks = ModdedBaseTextures.looks(mc, whole);
            for (BufferedImage look : looks) {
                if (ModdedBaseTextures.same(look, current)) {
                    return null;
                }
            }
            BufferedImage stage;
            try (InputStream in = below(loc)) {
                if (in == null) {
                    return null;
                }
                stage = BasePainter.argb(ImageIO.read(in));
            }
            BufferedImage from = StagePainter.drawnFrom(stage, looks);
            return from == null ? null : StagePainter.redraw(from, stage, current);
        }

        private boolean answers(ResourceLocation loc) {
            return MOD.equals(loc.getNamespace()) && loc.getPath().startsWith(DIR) && loc.getPath().endsWith(".png")
                    && draw(loc) != NONE;
        }

        @Override
        public InputStream getInputStream(ResourceLocation loc) throws IOException {
            if (answers(loc)) {
                return new ByteArrayInputStream(draw(loc));
            }
            throw new FileNotFoundException(loc.toString());
        }

        @Override
        public boolean resourceExists(ResourceLocation loc) {
            return answers(loc);
        }

        @Override
        public Set<String> getResourceDomains() {
            return Collections.singleton(MOD);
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
            return BackportCore.MOD_ID + ":eating_stages";
        }
    }
}
