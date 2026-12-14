package com.exiledradio.backportcore.worn.client;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import javax.annotation.Nullable;

import org.lwjgl.opengl.GL11;

import com.exiledradio.backportcore.client.modernpacks.PackItems;
import com.exiledradio.backportcore.datapack.component.Components;
import com.exiledradio.backportcore.horse.client.HorseLook;
import com.exiledradio.backportcore.horse.client.ModernChestedHorseModel;
import com.exiledradio.backportcore.horse.client.ModernHorseModel;
import com.exiledradio.backportcore.horse.client.ModernHorseRender;
import com.exiledradio.backportcore.worn.AnimalGear;
import com.exiledradio.backportcore.worn.Equippables;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelLlama;
import net.minecraft.client.model.ModelPig;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.ModelWolf;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.passive.AbstractHorse;
import net.minecraft.entity.passive.EntityDonkey;
import net.minecraft.entity.passive.EntityHorse;
import net.minecraft.entity.passive.EntityLlama;
import net.minecraft.entity.passive.EntityMule;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntitySkeletonHorse;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.passive.EntityZombieHorse;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * The {@code body} and {@code saddle} layers of an equipment asset on horses, donkeys, mules, undead horses, llamas,
 * wolves and pigs (26.4's {@code SimpleEquipmentLayer} and {@code WolfArmorLayer}): grown animals only. Put on an
 * animal's renderer, whichever mod's it is, the first time one wears such gear; what 1.12.2 draws in its place is left
 * out ({@link #instead}).
 */
@SideOnly(Side.CLIENT)
public final class GearLayer implements LayerRenderer<EntityLivingBase> {

    private static final Map<RenderLivingBase<?>, Boolean> SEEN = new WeakHashMap<>();
    private static final ItemStack PLAIN_SADDLE = new ItemStack(Items.SADDLE);

    private static ModelBase llama;
    private static ModelBase pig;
    private static ModelBase wolf;
    private static ModernHorseModel[] horse;

    private final RenderLivingBase<?> renderer;

    private GearLayer(RenderLivingBase<?> renderer) {
        this.renderer = renderer;
    }

    /** Adds the layer where it is needed. */
    public static final class Events {
        @SubscribeEvent
        @SuppressWarnings({"unchecked", "rawtypes"})
        public void pre(RenderLivingEvent.Pre event) {
            EntityLivingBase e = event.getEntity();
            if ((e instanceof AbstractHorse || e instanceof EntityWolf || e instanceof EntityPig) && (instead(e, false) || instead(e, true))
                    && SEEN.put(event.getRenderer(), true) == null) {
                event.getRenderer().addLayer(new GearLayer(event.getRenderer()));
            }
        }
    }

    /** @return the layer type, null for an animal today's game draws none on */
    @Nullable
    private static String type(EntityLivingBase e, boolean saddle) {
        if (e instanceof EntityLlama) {
            return saddle ? null : "llama_body";
        }
        if (e instanceof EntityWolf) {
            return saddle ? null : "wolf_body";
        }
        if (e instanceof EntityPig) {
            return saddle ? "pig_saddle" : null;
        }
        boolean chested = e instanceof EntityDonkey || e instanceof EntityMule;
        if (!saddle) {
            return chested || !(e instanceof AbstractHorse) ? null : "horse_body";
        }
        return e instanceof EntityHorse ? "horse_saddle" : e instanceof EntityZombieHorse ? "zombie_horse_saddle" : e instanceof EntitySkeletonHorse
                ? "skeleton_horse_saddle" : e instanceof EntityDonkey ? "donkey_saddle" : e instanceof EntityMule ? "mule_saddle" : null;
    }

    /** What the animal wears; vanilla's own gear only where a picked pack may draw it otherwise. */
    private static ItemStack stack(EntityLivingBase e, boolean saddle) {
        ItemStack kept = AnimalGear.kept(e, saddle);
        if (!kept.isEmpty() || !PackItems.hasEquipment()) {
            return kept;
        }
        if (saddle) {
            return e instanceof EntityPig && ((EntityPig) e).getSaddled() || e instanceof AbstractHorse && ((AbstractHorse) e).isHorseSaddled()
                    ? PLAIN_SADDLE : ItemStack.EMPTY;
        }
        return e instanceof EntityHorse ? HorseLook.armor((EntityHorse) e) : ItemStack.EMPTY;
    }

    /** @return the asset a stack is drawn by, "" for none at all, null where 1.12.2 is to draw it */
    @Nullable
    private static String asset(EntityLivingBase e, boolean saddle, ItemStack stack) {
        if (e instanceof EntityLlama && !saddle && stack.isEmpty() && PackItems.hasEquipment() && ((EntityLlama) e).hasColor()) {
            EnumDyeColor c = ((EntityLlama) e).getColor();
            return packs("minecraft:" + (c == EnumDyeColor.SILVER ? "light_gray" : c.getName()) + "_carpet", "llama_body");
        }
        if (stack.isEmpty()) {
            return null;
        }
        NBTTagCompound own = Equippables.own(stack);
        if (own != null) {
            String a = Components.full(own.getString("slot")).equals(saddle ? "minecraft:saddle" : "minecraft:body") ? Equippables.asset(own) : null;
            // Vanilla's saddle is part of the horse's own picture here, which its renderer draws.
            return a == null ? "" : a.equals("minecraft:saddle") && e instanceof AbstractHorse && packs(a, type(e, true)) == null ? null : a;
        }
        if (Components.removed(stack, Equippables.ID)) {
            return "";
        }
        String type = type(e, saddle);
        String id = type == null || !PackItems.hasEquipment() ? null : saddle ? "minecraft:saddle" : EquipmentAssets.ordinary(stack);
        return id == null ? null : packs(id, type);
    }

    /** @return {@code id} when a picked pack draws it with textures of its own, else null */
    @Nullable
    private static String packs(String id, String type) {
        if (EquipmentAssets.pack(id) == null) {
            return null;
        }
        for (EquipmentAssets.Layer l : EquipmentAssets.layers(id, type)) {
            if (PackItems.picture(l.ns, "entity/equipment/" + type + "/" + l.path) == null) {
                return null;
            }
        }
        return id;
    }

    /** @return whether this layer sees to the animal's body or saddle, so that 1.12.2's way of drawing it is left out */
    public static boolean instead(EntityLivingBase e, boolean saddle) {
        return asset(e, saddle, stack(e, saddle)) != null;
    }

    @Override
    public void doRenderLayer(EntityLivingBase e, float limbSwing, float limbSwingAmount, float partialTicks, float age, float yaw, float pitch, float scale) {
        if (e.isChild()) {
            return;
        }
        for (boolean saddle : new boolean[] {false, true}) {
            String type = type(e, saddle);
            ItemStack stack = type == null ? ItemStack.EMPTY : stack(e, saddle);
            String id = type == null ? null : asset(e, saddle, stack);
            List<EquipmentAssets.Layer> layers = id == null || id.isEmpty() ? Collections.<EquipmentAssets.Layer>emptyList() : EquipmentAssets.layers(id, type);
            if (layers.isEmpty()) {
                continue;
            }
            ModelBase m = model(e, saddle);
            GlStateManager.pushMatrix();
            if (e instanceof EntityHorse && !(renderer instanceof ModernHorseRender)) {
                // 1.13's smaller model on 1.12.2's renderer, feet on the ground.
                GlStateManager.scale(1.1F, 1.1F, 1.1F);
                GlStateManager.translate(0, 1.501F / 1.1F - 1.501F, 0);
            }
            m.setModelAttributes(renderer.getMainModel());
            m.setLivingAnimations(e, limbSwing, limbSwingAmount, partialTicks);
            int dye = EquipmentAssets.dye(stack);
            for (EquipmentAssets.Layer l : layers) {
                int c = l.color(dye);
                ResourceLocation t = c == 0 ? null : EquipmentAssets.texture(type, l);
                if (t != null) {
                    draw(t, c, m, e, limbSwing, limbSwingAmount, age, yaw, pitch, scale);
                }
            }
            ResourceLocation trim = WornEquipment.trim(stack, type);
            if (trim != null) {
                draw(trim, -1, m, e, limbSwing, limbSwingAmount, age, yaw, pitch, scale);
            }
            if (stack.hasEffect()) {
                LayerArmorBase.renderEnchantedGlint(renderer, e, m, limbSwing, limbSwingAmount, partialTicks, age, yaw, pitch, scale);
            }
            ResourceLocation cracks = e instanceof EntityWolf ? cracks(stack) : null;
            if (cracks != null) {
                GlStateManager.enableBlend();
                GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                draw(cracks, -1, m, e, limbSwing, limbSwingAmount, age, yaw, pitch, scale);
                GlStateManager.disableBlend();
            }
            GlStateManager.popMatrix();
        }
    }

    /** 26.4's {@code Crackiness.WOLF_ARMOR}; the pictures come with a pack. */
    @Nullable
    private static ResourceLocation cracks(ItemStack stack) {
        if (!stack.isItemStackDamageable()) {
            return null;
        }
        float left = 1 - stack.getItemDamage() / (float) stack.getMaxDamage();
        String worn = left < 0.32F ? "high" : left < 0.69F ? "medium" : left < 0.95F ? "low" : null;
        return worn == null ? null : PackItems.picture("minecraft", "entity/wolf/wolf_armor_crackiness_" + worn);
    }

    private void draw(ResourceLocation texture, int color, ModelBase m, EntityLivingBase e, float limbSwing, float limbSwingAmount, float age, float yaw,
                      float pitch, float scale) {
        renderer.bindTexture(texture);
        WornEquipment.color(color);
        // A pig's picture is 64x64 today and was 64x32: the model's layout is the upper part of one that is taller.
        int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        boolean fit = w > 0 && h > 0 && h * m.textureWidth != w * m.textureHeight;
        if (fit) {
            GlStateManager.matrixMode(GL11.GL_TEXTURE);
            GlStateManager.pushMatrix();
            GlStateManager.scale(1, w * m.textureHeight / (float) (h * m.textureWidth), 1);
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        }
        m.render(e, limbSwing, limbSwingAmount, age, yaw, pitch, scale);
        if (fit) {
            GlStateManager.matrixMode(GL11.GL_TEXTURE);
            GlStateManager.popMatrix();
            GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        }
        WornEquipment.color(-1);
    }

    private static ModelBase model(EntityLivingBase e, boolean saddle) {
        if (e instanceof EntityLlama) {
            return llama == null ? llama = new ModelLlama(0.5F) : llama;
        }
        if (e instanceof EntityPig) {
            return pig == null ? pig = new ModelPig(0.5F) : pig;
        }
        if (e instanceof EntityWolf) {
            return wolf == null ? wolf = new Wolf() : wolf;
        }
        if (horse == null) {
            horse = new ModernHorseModel[] {new ModernHorseModel(0.1F).saddle(false), new ModernHorseModel(0).saddle(true),
                    new ModernChestedHorseModel(0).saddle(true)};
        }
        return horse[!saddle ? 0 : e instanceof EntityDonkey || e instanceof EntityMule ? 2 : 1];
    }

    /** The wolf 0.2 pixels larger, as 26.4's {@code WOLF_ARMOR}: 1.12.2's model takes no such number. */
    private static final class Wolf extends ModelWolf {

        private static final float G = 0.2F;

        Wolf() {
            for (ModelRenderer r : boxList) {
                r.cubeList.clear();
            }
            wolfHeadMain.setTextureOffset(0, 0).addBox(-2.0F, -3.0F, -2.0F, 6, 6, 4, G);
            wolfHeadMain.setTextureOffset(16, 14).addBox(-2.0F, -5.0F, 0.0F, 2, 2, 1, G);
            wolfHeadMain.setTextureOffset(16, 14).addBox(2.0F, -5.0F, 0.0F, 2, 2, 1, G);
            wolfHeadMain.setTextureOffset(0, 10).addBox(-0.5F, 0.0F, -5.0F, 3, 3, 4, G);
            wolfBody.setTextureOffset(18, 14).addBox(-3.0F, -2.0F, -3.0F, 6, 9, 6, G);
            boxList.get(2).setTextureOffset(21, 0).addBox(-3.0F, -3.0F, -3.0F, 8, 6, 7, G); // the mane
            for (ModelRenderer leg : new ModelRenderer[] {wolfLeg1, wolfLeg2, wolfLeg3, wolfLeg4}) {
                leg.setTextureOffset(0, 18).addBox(0.0F, 0.0F, -1.0F, 2, 8, 2, G);
            }
            boxList.get(7).setTextureOffset(9, 18).addBox(0.0F, 0.0F, -1.0F, 2, 8, 2, G); // the tail
        }
    }

    @Override
    public boolean shouldCombineTextures() {
        return false;
    }
}
