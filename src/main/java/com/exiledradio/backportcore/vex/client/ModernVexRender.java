package com.exiledradio.backportcore.vex.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.entity.RenderLiving;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.entity.layers.LayerRenderer;
import net.minecraft.entity.monster.EntityVex;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHandSide;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 1.19.3's {@code VexRenderer}: {@link ModernVexModel} at full size (1.12.2 drew its biped model at 0.4), a 0.3
 * shadow, {@code vex.png} or {@code vex_charging.png}, drawn translucent ({@code entityTranslucent}), with the items in
 * its hands ({@code ItemInHandLayer}) and no head or elytra layer. The vex is lit at full brightness as in 1.12.2 (its
 * own {@code getBrightnessForRender}). {@link VexLook} draws it in place of vanilla's renderer, whose shadow still
 * draws.
 */
@SideOnly(Side.CLIENT)
public class ModernVexRender extends RenderLiving<EntityVex> {

    private static final ResourceLocation VEX = new ResourceLocation("textures/entity/illager/vex.png");
    private static final ResourceLocation VEX_CHARGING = new ResourceLocation("textures/entity/illager/vex_charging.png");

    public ModernVexRender(RenderManager manager) {
        super(manager, new ModernVexModel(), 0.3F);
        this.addLayer(new HeldItems(this));
    }

    ModernVexModel model() {
        return (ModernVexModel) this.mainModel;
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityVex entity) {
        return entity.isCharging() ? VEX_CHARGING : VEX;
    }

    @Override
    protected void renderModel(EntityVex entity, float limbSwing, float limbSwingAmount, float ageInTicks,
                               float netHeadYaw, float headPitch, float scaleFactor) {
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        super.renderModel(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch, scaleFactor);
        GlStateManager.disableBlend();
    }

    /** Vanilla's renderer draws the leash: it runs on after its own drawing is cancelled. */
    @Override
    protected void renderLeash(EntityVex entity, double x, double y, double z, float entityYaw, float partialTicks) {
    }

    /** 1.19.3's {@code ItemInHandLayer} on this model (1.12.2's {@code LayerHeldItem} wants a biped). */
    static final class HeldItems implements LayerRenderer<EntityVex> {

        private final ModernVexRender render;

        HeldItems(ModernVexRender render) {
            this.render = render;
        }

        @Override
        public void doRenderLayer(EntityVex entity, float limbSwing, float limbSwingAmount, float partialTicks,
                                  float ageInTicks, float netHeadYaw, float headPitch, float scale) {
            boolean rightMain = entity.getPrimaryHand() == EnumHandSide.RIGHT;
            ItemStack left = rightMain ? entity.getHeldItemOffhand() : entity.getHeldItemMainhand();
            ItemStack right = rightMain ? entity.getHeldItemMainhand() : entity.getHeldItemOffhand();
            if (left.isEmpty() && right.isEmpty()) {
                return;
            }
            GlStateManager.pushMatrix();
            this.arm(entity, right, ItemCameraTransforms.TransformType.THIRD_PERSON_RIGHT_HAND, EnumHandSide.RIGHT, scale);
            this.arm(entity, left, ItemCameraTransforms.TransformType.THIRD_PERSON_LEFT_HAND, EnumHandSide.LEFT, scale);
            GlStateManager.popMatrix();
        }

        private void arm(EntityVex entity, ItemStack stack, ItemCameraTransforms.TransformType type, EnumHandSide side,
                         float scale) {
            if (stack.isEmpty()) {
                return;
            }
            GlStateManager.pushMatrix();
            this.render.model().translateToHand(side, scale);
            GlStateManager.rotate(-90.0F, 1.0F, 0.0F, 0.0F);
            GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);
            boolean left = side == EnumHandSide.LEFT;
            GlStateManager.translate((left ? -1 : 1) / 16.0F, 0.125F, -0.625F);
            Minecraft.getMinecraft().getItemRenderer().renderItemSide(entity, stack, type, left);
            GlStateManager.popMatrix();
        }

        @Override
        public boolean shouldCombineTextures() {
            return false;
        }
    }
}
