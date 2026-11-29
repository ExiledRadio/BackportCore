package com.exiledradio.backportcore.smithing.client;

import com.exiledradio.backportcore.smithing.ArmorTrims;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Trims after another mod's own armor layer (a biped armor layer subclass, or Mo' Bends' own), which this mod cannot
 * step inside: each trimmed piece is drawn
 * again with its trim texture on the layer's armor model. The armor layer's glint is already drawn by then, so the
 * trim itself shows none; {@link TrimmedArmorLayer} (every vanilla armor layer) gets that right.
 */
@SideOnly(Side.CLIENT)
final class TrimLayer implements LayerRenderer<EntityLivingBase> {

    static final EntityEquipmentSlot[] ORDER = {EntityEquipmentSlot.CHEST, EntityEquipmentSlot.LEGS,
            EntityEquipmentSlot.FEET, EntityEquipmentSlot.HEAD};

    private final RenderLivingBase<?> renderer;
    private final LayerArmorBase<?> armor;

    TrimLayer(RenderLivingBase<?> renderer, LayerArmorBase<?> armor) {
        this.renderer = renderer;
        this.armor = armor;
    }

    /** The armor layer this one follows. */
    LayerArmorBase<?> armor() {
        return this.armor;
    }

    @Override
    public void doRenderLayer(EntityLivingBase entity, float limbSwing, float limbSwingAmount, float partialTicks,
                              float ageInTicks, float netHeadYaw, float headPitch, float scale) {
        for (EntityEquipmentSlot slot : ORDER) {
            ItemStack stack = entity.getItemStackFromSlot(slot);
            if (!(stack.getItem() instanceof ItemArmor) || ((ItemArmor) stack.getItem()).getEquipmentSlot() != slot) {
                continue;
            }
            ArmorTrims.Trim trim = ArmorTrims.get(stack);
            if (trim == null) {
                continue;
            }
            Object slotModel = this.armor.getModelFromSlot(slot);
            if (!(slotModel instanceof ModelBiped)) {
                continue;
            }
            ModelBiped model = (ModelBiped) slotModel;
            if (ForgeHooksClient.getArmorModel(entity, stack, slot, model) != model) {
                // The item draws its own model, whose UVs are not vanilla's armor layout.
                if (ArmorTrimsClient.moddedArmor(stack.getItem())) {
                    ModelBiped own = ForgeHooksClient.getArmorModel(entity, stack, slot, model);
                    // Asking the item again can reset its model's parts: show this slot's, as the armor layer did.
                    visible(own, slot);
                    drawOver(this.renderer, entity, stack, slot, trim, own,
                            limbSwing, limbSwingAmount, partialTicks, ageInTicks, netHeadYaw, headPitch, scale);
                }
                continue;
            }
            model.setModelAttributes(this.renderer.getMainModel());
            model.setLivingAnimations(entity, limbSwing, limbSwingAmount, partialTicks);
            visible(model, slot);
            draw(this.renderer, entity, stack, slot, trim, model, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale);
        }
    }

    /** One trim on its piece's model, which is already posed and shows only that piece. */
    static void draw(RenderLivingBase<?> renderer, EntityLivingBase entity, ItemStack stack, EntityEquipmentSlot slot,
                     ArmorTrims.Trim trim, ModelBiped model, float limbSwing, float limbSwingAmount, float ageInTicks,
                     float netHeadYaw, float headPitch, float scale) {
        renderer.bindTexture(ArmorTrimsClient.armorTexture(trim, stack, slot == EntityEquipmentSlot.LEGS));
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        if (trim.pattern.decal) {
            GlStateManager.enablePolygonOffset();
            GlStateManager.doPolygonOffset(-1.0F, -10.0F);
        }
        model.render(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale);
        if (trim.pattern.decal) {
            GlStateManager.doPolygonOffset(0.0F, 0.0F);
            GlStateManager.disablePolygonOffset();
        }
    }

    /** Vanilla's armor shapes a little larger, for a trim over armor that draws its own model. */
    private static ModelBiped outerArmor;
    private static ModelBiped outerLeggings;
    /** How much larger than vanilla's armor (1 and 0.5), in model pixels. */
    static final float OVER = 0.25F;

    /**
     * Trims on Modded Armor: a trim on armor that draws its own model, whose texture layout is not vanilla's. Painted
     * onto that model's own faces ({@link ProjectedTrim}); where that cannot be done, on vanilla's armor shape a quarter
     * pixel outside it, posed as the wearer.
     */
    static void drawOver(RenderLivingBase<?> renderer, EntityLivingBase entity, ItemStack stack, EntityEquipmentSlot slot,
                         ArmorTrims.Trim trim, ModelBiped own, float limbSwing, float limbSwingAmount, float partialTicks,
                         float ageInTicks, float netHeadYaw, float headPitch, float scale) {
        if (own != null && ProjectedTrim.draw(own, entity, stack, slot, trim,
                ArmorTrimsClient.armorTexture(trim, stack, slot == EntityEquipmentSlot.LEGS), scale)) {
            return;
        }
        if (outerArmor == null) {
            outerArmor = new ModelBiped(1.0F + OVER);
            outerLeggings = new ModelBiped(0.5F + OVER);
        }
        ModelBiped model = slot == EntityEquipmentSlot.LEGS ? outerLeggings : outerArmor;
        model.setModelAttributes(renderer.getMainModel());
        model.setLivingAnimations(entity, limbSwing, limbSwingAmount, partialTicks);
        visible(model, slot);
        draw(renderer, entity, stack, slot, trim, model, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale);
    }

    /** {@code LayerBipedArmor.setModelSlotVisible}, which is protected there. */
    static void visible(ModelBiped model, EntityEquipmentSlot slot) {
        model.setVisible(false);
        switch (slot) {
            case HEAD:
                model.bipedHead.showModel = true;
                model.bipedHeadwear.showModel = true;
                break;
            case CHEST:
                model.bipedBody.showModel = true;
                model.bipedRightArm.showModel = true;
                model.bipedLeftArm.showModel = true;
                break;
            case LEGS:
                model.bipedBody.showModel = true;
                model.bipedRightLeg.showModel = true;
                model.bipedLeftLeg.showModel = true;
                break;
            case FEET:
                model.bipedRightLeg.showModel = true;
                model.bipedLeftLeg.showModel = true;
                break;
            default:
                break;
        }
    }

    @Override
    public boolean shouldCombineTextures() {
        return false;
    }
}
