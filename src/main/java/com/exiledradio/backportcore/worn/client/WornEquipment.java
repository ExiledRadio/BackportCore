package com.exiledradio.backportcore.worn.client;

import java.util.Collections;
import java.util.List;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.client.modernpacks.PackItems;
import com.exiledradio.backportcore.datapack.component.Components;
import com.exiledradio.backportcore.smithing.ArmorTrims;
import com.exiledradio.backportcore.smithing.client.ArmorTrimsClient;
import com.exiledradio.backportcore.worn.Equippables;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelElytra;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import net.minecraft.client.renderer.entity.layers.LayerCustomHead;
import net.minecraft.client.renderer.entity.layers.LayerElytra;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.monster.EntityZombieVillager;
import net.minecraft.entity.passive.EntityLlama;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EnumPlayerModelParts;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Worn equipment as today's game draws it: an item's {@code equippable} component names an equipment asset
 * ({@link EquipmentAssets}), whose layers are drawn on the armor's or the elytra's model. A picked pack's asset for
 * vanilla armor counts too. Called at the head of 1.12.2's armor, elytra, head and cape layers (P196); each returns false
 * where 1.12.2 is to draw.
 */
@SideOnly(Side.CLIENT)
public final class WornEquipment {

    // ---- armor

    private static java.lang.reflect.Field renderer;
    private static java.lang.reflect.Field glintOff;

    /** Head of {@code LayerArmorBase.renderArmorLayer}: @return whether the slot is done with */
    public static boolean armor(LayerArmorBase<?> layer, EntityLivingBase entity, float limbSwing, float limbSwingAmount, float partialTicks,
                                float age, float yaw, float pitch, float scale, EntityEquipmentSlot slot) {
        babyDone = false;
        ItemStack stack = entity.getItemStackFromSlot(slot);
        if (stack.isEmpty()) {
            return false;
        }
        NBTTagCompound own = Equippables.own(stack);
        boolean piece = stack.getItem() instanceof ItemArmor && ((ItemArmor) stack.getItem()).getEquipmentSlot() == slot;
        String id;
        if (own == null) {
            if (Components.removed(stack, Equippables.ID)) {
                return true;
            }
            id = piece && PackItems.hasEquipment() ? EquipmentAssets.ordinary(stack) : null;
            if (id == null || EquipmentAssets.pack(id) == null) {
                return false;
            }
        } else {
            id = Equippables.slot(own) == slot ? Equippables.asset(own) : null;
            if (id == null) {
                return true;
            }
        }
        boolean baby = entity.isChild() && !(entity instanceof EntityArmorStand) && EquipmentAssets.babies(id);
        String type = baby ? "humanoid_baby" : slot == EntityEquipmentSlot.LEGS ? "humanoid_leggings" : "humanoid";
        babyDone = baby;
        List<EquipmentAssets.Layer> layers = EquipmentAssets.layers(id, type);
        if (layers.isEmpty()) {
            return true;
        }
        Object model = layer.getModelFromSlot(slot);
        if (!(model instanceof ModelBiped)) {
            return false;
        }
        ModelBiped m = (ModelBiped) model;
        boolean glint = stack.hasEffect();
        RenderLivingBase<?> r;
        try {
            if (renderer == null) {
                glintOff = ObfuscationReflectionHelper.findField(LayerArmorBase.class, "field_177193_i");
                renderer = ObfuscationReflectionHelper.findField(LayerArmorBase.class, "field_177190_a");
            }
            r = (RenderLivingBase<?>) renderer.get(layer);
            // Core's own armor layer draws trim and glint itself after a piece of armor.
            glint &= baby || !(piece && glintOff.getBoolean(layer));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        m.setModelAttributes(r.getMainModel());
        m.setLivingAnimations(entity, limbSwing, limbSwingAmount, partialTicks);
        visible(m, slot);
        ModelBase drawn = m;
        if (baby) {
            if (!BABY.containsKey(slot)) {
                BABY.put(slot, new BabyArmorModel(slot));
            }
            drawn = BABY.get(slot).like(m);
        }
        int dye = EquipmentAssets.dye(stack);
        for (EquipmentAssets.Layer l : layers) {
            int c = l.color(dye);
            if (c != 0) {
                r.bindTexture(baby ? EquipmentAssets.texture(type, l) : EquipmentAssets.texture(layer, entity, type, l, slot));
                color(c);
                drawn.render(entity, limbSwing, limbSwingAmount, age, yaw, pitch, scale);
            }
        }
        color(-1);
        if (!piece && !baby) {
            ArmorTrimsClient.drawWorn(r, entity, stack, slot, m, limbSwing, limbSwingAmount, age, yaw, pitch, scale);
        }
        if (glint) {
            LayerArmorBase.renderEnchantedGlint(r, entity, drawn, limbSwing, limbSwingAmount, partialTicks, age, yaw, pitch, scale);
        }
        return true;
    }

    private static final java.util.Map<EntityEquipmentSlot, BabyArmorModel> BABY = new java.util.EnumMap<>(EntityEquipmentSlot.class);
    private static boolean babyDone;

    /** @return whether the piece just drawn was a baby's, on a model of its own: it has no trim, and its glint is drawn */
    public static boolean babyDone() {
        return babyDone;
    }

    /** @return the pattern's texture id and the palette (or null) of a worn stack's trim, as its equipment asset has them */
    public static ResourceLocation[] trim(ArmorTrims.Trim trim, ItemStack stack) {
        return EquipmentAssets.trim(trim, stack);
    }

    /** @return the texture of a stack's trim on an animal, or null */
    @Nullable
    static ResourceLocation trim(ItemStack stack, String type) {
        ArmorTrims.Trim trim = stack.isEmpty() ? null : ArmorTrims.carried(stack);
        return trim == null ? null : ArmorTrimsClient.texture(trim, stack, type);
    }

    /** Head of 1.12.2's pig saddle layer: @return whether {@link GearLayer} draws it */
    public static boolean saddle(EntityPig pig) {
        return GearLayer.instead(pig, true);
    }

    /** Head of 1.12.2's llama carpet layer: @return whether {@link GearLayer} draws it */
    public static boolean carpet(EntityLlama llama) {
        return GearLayer.instead(llama, false);
    }

    static void color(int c) {
        GlStateManager.color((c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, 1);
    }

    private static void visible(ModelBiped m, EntityEquipmentSlot slot) {
        m.setVisible(false);
        m.bipedHead.showModel = m.bipedHeadwear.showModel = slot == EntityEquipmentSlot.HEAD;
        m.bipedBody.showModel = slot == EntityEquipmentSlot.CHEST || slot == EntityEquipmentSlot.LEGS;
        m.bipedRightArm.showModel = m.bipedLeftArm.showModel = slot == EntityEquipmentSlot.CHEST;
        m.bipedRightLeg.showModel = m.bipedLeftLeg.showModel = slot == EntityEquipmentSlot.LEGS || slot == EntityEquipmentSlot.FEET;
    }

    // ---- wings

    private static ModelElytra wings;
    private static java.lang.reflect.Field wingsRenderer;

    /** @return the wings the stack on the chest has by component or pack, null where 1.12.2 is to decide */
    @Nullable
    private static List<EquipmentAssets.Layer> wings(ItemStack stack) {
        NBTTagCompound own = stack.isEmpty() ? null : Equippables.own(stack);
        String id = null;
        if (own != null) {
            id = Equippables.slot(own) == EntityEquipmentSlot.CHEST ? Equippables.asset(own) : null;
        } else if (stack.getItem() != Items.ELYTRA) {
            return null;
        } else if (!Components.removed(stack, Equippables.ID)) {
            id = "minecraft:elytra";
            if (!PackItems.hasEquipment() || EquipmentAssets.pack(id) == null) {
                return null;
            }
        }
        return id == null ? Collections.<EquipmentAssets.Layer>emptyList() : EquipmentAssets.layers(id, "wings");
    }

    /** Head of {@code LayerElytra.doRenderLayer}: @return whether the wings are done with */
    public static boolean elytra(LayerElytra layer, EntityLivingBase entity, float limbSwing, float limbSwingAmount, float partialTicks, float age,
                                 float yaw, float pitch, float scale) {
        ItemStack stack = entity.getItemStackFromSlot(EntityEquipmentSlot.CHEST);
        List<EquipmentAssets.Layer> layers = wings(stack);
        if (layers == null || layers.isEmpty()) {
            return layers != null;
        }
        RenderLivingBase<?> r;
        try {
            if (wingsRenderer == null) {
                wingsRenderer = ObfuscationReflectionHelper.findField(LayerElytra.class, "field_188356_b");
                wings = new ModelElytra();
            }
            r = (RenderLivingBase<?>) wingsRenderer.get(layer);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0F, 0.0F, 0.125F);
        wings.setRotationAngles(limbSwing, limbSwingAmount, age, yaw, pitch, scale, entity);
        int dye = EquipmentAssets.dye(stack);
        for (EquipmentAssets.Layer l : layers) {
            int c = l.color(dye);
            if (c != 0) {
                ResourceLocation t = l.player ? own(entity) : null;
                r.bindTexture(t != null ? t : EquipmentAssets.wings(l));
                color(c);
                wings.render(entity, limbSwing, limbSwingAmount, age, yaw, pitch, scale);
            }
        }
        color(-1);
        if (stack.hasEffect()) {
            LayerArmorBase.renderEnchantedGlint(r, entity, wings, limbSwing, limbSwingAmount, partialTicks, age, yaw, pitch, scale);
        }
        GlStateManager.popMatrix();
        return true;
    }

    /** The player's own elytra or cape, as 1.12.2 picks it. */
    @Nullable
    private static ResourceLocation own(EntityLivingBase entity) {
        if (!(entity instanceof AbstractClientPlayer)) {
            return null;
        }
        AbstractClientPlayer p = (AbstractClientPlayer) entity;
        return p.isPlayerInfoSet() && p.getLocationElytra() != null ? p.getLocationElytra()
                : p.hasPlayerInfo() && p.getLocationCape() != null && p.isWearing(EnumPlayerModelParts.CAPE) ? p.getLocationCape() : null;
    }

    /** Head of {@code LayerCape.doRenderLayer}: @return whether wings are in the cape's place */
    public static boolean cape(AbstractClientPlayer player) {
        ItemStack stack = player.getItemStackFromSlot(EntityEquipmentSlot.CHEST);
        List<EquipmentAssets.Layer> l = stack.getItem() == Items.ELYTRA || !stack.hasTagCompound() ? null : wings(stack);
        return l != null && !l.isEmpty();
    }

    // ---- what is on the head

    private static java.lang.reflect.Field headPart;

    /** Head of {@code LayerCustomHead.doRenderLayer}: @return whether the head's item is done with */
    public static boolean head(LayerCustomHead layer, EntityLivingBase entity, float scale) {
        ItemStack stack = entity.getItemStackFromSlot(EntityEquipmentSlot.HEAD);
        if (stack.isEmpty() || stack.getItem() == Items.SKULL) {
            return false;
        }
        NBTTagCompound own = Equippables.own(stack);
        if (own == null && !Components.removed(stack, Equippables.ID)) {
            return false;
        }
        if (own != null && Equippables.slot(own) == EntityEquipmentSlot.HEAD && Equippables.asset(own) != null) {
            return true;
        }
        ModelRenderer part;
        try {
            if (headPart == null) {
                headPart = ObfuscationReflectionHelper.findField(LayerCustomHead.class, "field_177209_a");
            }
            part = (ModelRenderer) headPart.get(layer);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        // 1.12.2's own steps for an item that is no helmet: it would take this one for a helmet and leave it out.
        GlStateManager.pushMatrix();
        if (entity.isSneaking()) {
            GlStateManager.translate(0.0F, 0.2F, 0.0F);
        }
        if (entity.isChild() && !(entity instanceof EntityVillager)) {
            GlStateManager.translate(0.0F, 0.5F * scale, 0.0F);
            GlStateManager.scale(0.7F, 0.7F, 0.7F);
            GlStateManager.translate(0.0F, 16.0F * scale, 0.0F);
        }
        part.postRender(0.0625F);
        color(-1);
        GlStateManager.translate(0.0F, -0.25F, 0.0F);
        GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);
        GlStateManager.scale(0.625F, -0.625F, -0.625F);
        if (entity instanceof EntityVillager || entity instanceof EntityZombieVillager) {
            GlStateManager.translate(0.0F, 0.1875F, 0.0F);
        }
        Minecraft.getMinecraft().getItemRenderer().renderItem(entity, stack, ItemCameraTransforms.TransformType.HEAD);
        GlStateManager.popMatrix();
        return true;
    }

    // ---- camera overlay

    /** {@code camera_overlay}: a picture over the screen of who wears it, as the carved pumpkin's. */
    @SubscribeEvent
    public void overlay(RenderGameOverlayEvent.Pre event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.getType() != RenderGameOverlayEvent.ElementType.HELMET || mc.gameSettings.thirdPersonView != 0 || mc.player == null) {
            return;
        }
        for (EntityEquipmentSlot slot : EntityEquipmentSlot.values()) {
            ItemStack stack = mc.player.getItemStackFromSlot(slot);
            NBTTagCompound own = stack.isEmpty() ? null : Equippables.own(stack);
            if (slot == EntityEquipmentSlot.HEAD && (own != null || !stack.isEmpty() && Components.removed(stack, Equippables.ID))) {
                // The component is the whole of it: a pumpkin with one of its own has only that one's picture.
                event.setCanceled(true);
            }
            if (own == null || Equippables.slot(own) != slot || !own.hasKey("camera_overlay", 8)) {
                continue;
            }
            String o = Components.full(own.getString("camera_overlay"));
            int c = o.indexOf(':');
            ResourceLocation t = PackItems.picture(o.substring(0, c), o.substring(c + 1));
            draw(mc, t != null ? t : new ResourceLocation(o.substring(0, c), "textures/" + o.substring(c + 1) + ".png"),
                    event.getResolution().getScaledWidth(), event.getResolution().getScaledHeight());
        }
    }

    private static void draw(Minecraft mc, ResourceLocation texture, int w, int h) {
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        color(-1);
        GlStateManager.disableAlpha();
        mc.getTextureManager().bindTexture(texture);
        Tessellator t = Tessellator.getInstance();
        BufferBuilder b = t.getBuffer();
        b.begin(7, DefaultVertexFormats.POSITION_TEX);
        b.pos(0, h, -90).tex(0, 1).endVertex();
        b.pos(w, h, -90).tex(1, 1).endVertex();
        b.pos(w, 0, -90).tex(1, 0).endVertex();
        b.pos(0, 0, -90).tex(0, 0).endVertex();
        t.draw();
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        GlStateManager.enableAlpha();
        color(-1);
    }
}
