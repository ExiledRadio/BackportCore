package com.exiledradio.backportcore.horse.client;

import java.util.HashMap;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.LayeredTexture;
import net.minecraft.entity.passive.AbstractHorse;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 1.14.4's horse renderers ({@code AbstractHorseRenderer} and its {@code HorseRenderer}, {@code ChestedHorseRenderer},
 * {@code UndeadHorseRenderer}) in one: the model, its scale (horse 1.1, mule 0.92, donkey 0.87, skeleton and zombie
 * horses 1.0), 0.75 shadow, and for the horse its coat and markings as one layered texture, with the armor as a layer
 * of its own from 1.14 ({@link ModernHorseArmorLayer}) and baked into that texture before, as 1.13 did. {@link
 * HorseLook} draws it in place of vanilla's renderer, whose leash and
 * shadow still draw, so this one draws no leash.
 */
@SideOnly(Side.CLIENT)
public class ModernHorseRender extends RenderLiving<AbstractHorse> {

    /** 1.12.2's and 1.14's coat order ({@code (variant & 255) % 7}). */
    static final String[] COATS = {"white", "creamy", "chestnut", "brown", "black", "gray", "darkbrown"};
    /** The markings ({@code ((variant & 0xFF00) >> 8) % 5}); none first. */
    static final String[] MARKINGS = {null, "white", "whitefield", "whitedots", "blackdots"};

    private static final Map<String, ResourceLocation> LAYERED = new HashMap<String, ResourceLocation>();

    private final float scale;
    private final ResourceLocation fixed;

    /**
     * @param fixed the texture of a donkey, mule or undead horse; null for the horse, which takes its coat and markings
     */
    public ModernHorseRender(RenderManager manager, ModernHorseModel model, float scale, ResourceLocation fixed) {
        super(manager, model, 0.75F);
        this.scale = scale;
        this.fixed = fixed;
        if (fixed == null) {
            this.addLayer(new ModernHorseArmorLayer(this));
        }
    }

    /** @return one with the horse's or donkey's head and neck alone as its model, for {@link MapFaces} */
    ModernHorseRender face() {
        ModernHorseModel model = this.getMainModel() instanceof ModernChestedHorseModel
                ? new ModernChestedHorseModel(0.0F) : new ModernHorseModel(0.0F);
        return new ModernHorseRender(this.renderManager, model.faceOnly(), this.scale, this.fixed);
    }

    @Override
    protected void preRenderCallback(AbstractHorse entity, float partialTickTime) {
        GlStateManager.scale(this.scale, this.scale, this.scale);
        super.preRenderCallback(entity, partialTickTime);
    }

    @Override
    protected ResourceLocation getEntityTexture(AbstractHorse entity) {
        if (this.fixed != null || !(entity instanceof EntityHorse)) {
            return this.fixed;
        }
        EntityHorse horse = (EntityHorse) entity;
        ResourceLocation armor = null;
        if (!ModernHorseArmorLayer.asLayer()) {
            armor = ModernHorseArmorLayer.texture(horse, ModernHorseArmorLayer.armor(horse));
            if (armor == ModernHorseArmorLayer.LEATHER) {
                // Tinted, so always the layer's.
                armor = null;
            }
        }
        return layered(horse.getHorseVariant(), armor);
    }

    /** The coat with its markings, and the armor when it is baked in (before 1.14's armor layer), as one texture. */
    static ResourceLocation layered(int variant, @Nullable ResourceLocation armor) {
        int coat = (variant & 255) % 7;
        int markings = ((variant & 65280) >> 8) % 5;
        String key = COATS[coat] + "/" + (markings == 0 ? "none" : MARKINGS[markings])
                + (armor == null ? "" : "/" + armor.getPath().replace("textures/entity/horse/armor/", "").replace(".png", ""));
        ResourceLocation location = LAYERED.get(key);
        if (location == null) {
            location = new ResourceLocation("backportcore", "horse/" + key);
            String marking = MARKINGS[markings] == null ? null
                    : "textures/entity/horse/horse_markings_" + MARKINGS[markings] + ".png";
            Minecraft.getMinecraft().getTextureManager().loadTexture(location,
                    new LayeredTexture("textures/entity/horse/horse_" + COATS[coat] + ".png", marking,
                            armor == null ? null : armor.toString()));
            LAYERED.put(key, location);
        }
        return location;
    }

    /** Vanilla's renderer draws the leash: it runs on after its own drawing is cancelled. */
    @Override
    protected void renderLeash(AbstractHorse entity, double x, double y, double z, float entityYaw, float partialTicks) {
    }
}
