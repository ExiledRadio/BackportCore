package com.exiledradio.backportcore.smithing.client;

import com.exiledradio.backportcore.smithing.ArmorTrims;

import net.minecraft.client.model.ModelBase;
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
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.lang.reflect.Method;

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
            ModelBiped plain = (ModelBiped) slotModel;
            // The item's own model (its UVs are not vanilla's armor layout), or the layer's.
            ModelBiped item = ForgeHooksClient.getArmorModel(entity, stack, slot, plain);
            boolean own = item != plain;
            if (own && !ArmorTrimsClient.moddedArmor(stack.getItem())) {
                continue;
            }
            // The model the armor layer drew, set up as it set it up: Mo' Bends' layer draws through a bending wrapper.
            ModelBase drawn = hook(this.armor, entity, stack, slot, plain);
            drawn.setModelAttributes(this.renderer.getMainModel());
            drawn.setLivingAnimations(entity, limbSwing, limbSwingAmount, partialTicks);
            slotVisible(this.armor, drawn, slot);
            if (own) {
                drawOver(this.renderer, entity, stack, slot, trim, item, drawn,
                        limbSwing, limbSwingAmount, partialTicks, ageInTicks, netHeadYaw, headPitch, scale);
            } else {
                draw(this.renderer, entity, stack, slot, trim, drawn, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scale);
            }
        }
    }

    private static Method hookMethod;
    private static Method visibleMethod;
    private static boolean reflectFailed;

    /**
     * {@code LayerArmorBase.getArmorModelHook} on the layer itself: the model it draws this piece with (Forge's hook
     * gives the item's own model; a layer may wrap it, as Mo' Bends' does). Forge's hook when it cannot be asked.
     */
    private static ModelBase hook(LayerArmorBase<?> layer, EntityLivingBase entity, ItemStack stack, EntityEquipmentSlot slot,
                                  ModelBiped plain) {
        if (!reflectFailed) {
            try {
                if (hookMethod == null) {
                    hookMethod = LayerArmorBase.class.getDeclaredMethod("getArmorModelHook", EntityLivingBase.class,
                            ItemStack.class, EntityEquipmentSlot.class, ModelBase.class);
                    hookMethod.setAccessible(true);
                }
                Object m = hookMethod.invoke(layer, entity, stack, slot, plain);
                if (m instanceof ModelBase) {
                    return (ModelBase) m;
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                reflectFailed = true;
            }
        }
        return ForgeHooksClient.getArmorModel(entity, stack, slot, plain);
    }

    /** {@code LayerArmorBase.setModelSlotVisible} on the layer itself; {@link #visible} when it cannot be asked. */
    private static void slotVisible(LayerArmorBase<?> layer, ModelBase model, EntityEquipmentSlot slot) {
        if (!reflectFailed) {
            try {
                if (visibleMethod == null) {
                    visibleMethod = ObfuscationReflectionHelper.findMethod(LayerArmorBase.class,
                            "func_188359_a", void.class, ModelBase.class, EntityEquipmentSlot.class);
                }
                visibleMethod.invoke(layer, model, slot);
                return;
            } catch (ReflectiveOperationException | RuntimeException e) {
                reflectFailed = true;
            }
        }
        if (model instanceof ModelBiped) {
            visible((ModelBiped) model, slot);
        }
    }

    /** One trim on its piece's model, which is already posed and shows only that piece. */
    static void draw(RenderLivingBase<?> renderer, EntityLivingBase entity, ItemStack stack, EntityEquipmentSlot slot,
                     ArmorTrims.Trim trim, ModelBase model, float limbSwing, float limbSwingAmount, float ageInTicks,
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

    /**
     * Vanilla's armor shapes a little larger, for a trim over armor that draws its own model. Held outside this layer:
     * mods that walk the player's layers read every {@code ModelBiped} field a layer declares and crash on a null one
     * (Star Tech 1.1.1's {@code ClientProxy.onRenderPlayerPost}), and these stay null until first used.
     */
    private static final class Outer {
        static ModelBiped armor;
        static ModelBiped leggings;
    }

    /** How much larger than vanilla's armor (1 and 0.5), in model pixels. */
    static final float OVER = 0.25F;

    /**
     * Trims on Modded Armor: a trim on armor that draws its own model, whose texture layout is not vanilla's. Painted
     * onto that model's own faces ({@link ProjectedTrim}) and drawn with the model the armor was drawn with
     * ({@code drawn}: the item's own, or a layer's wrapper of it); where that cannot be done, on vanilla's armor shape a
     * quarter pixel outside it, posed as the wearer.
     */
    static void drawOver(RenderLivingBase<?> renderer, EntityLivingBase entity, ItemStack stack, EntityEquipmentSlot slot,
                         ArmorTrims.Trim trim, ModelBiped own, ModelBase drawn, float limbSwing, float limbSwingAmount,
                         float partialTicks, float ageInTicks, float netHeadYaw, float headPitch, float scale) {
        if (own != null && ProjectedTrim.draw(own, drawn, entity, stack, slot, trim, limbSwing, limbSwingAmount, ageInTicks,
                netHeadYaw, headPitch, scale)) {
            return;
        }
        if (Outer.armor == null) {
            Outer.armor = new ModelBiped(1.0F + OVER);
            Outer.leggings = new ModelBiped(0.5F + OVER);
        }
        ModelBiped model = slot == EntityEquipmentSlot.LEGS ? Outer.leggings : Outer.armor;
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
