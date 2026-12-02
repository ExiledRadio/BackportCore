package com.exiledradio.backportcore.smithing.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * 1.20's smithing table preview: an armor stand wearing the result, drawn as 1.20's {@code SmithingScreen} draws it.
 * The smithing screen (Trails &amp; Tales Backport's) and the recipe viewer page ({@code smithing.client.jei}) share it,
 * so both show a trim exactly as the game draws it worn: Core's trim layers are on the armor stand's renderer too.
 */
@SideOnly(Side.CLIENT)
public final class ArmorStandPreview {

    /** 1.20's body angle for the preview: 210 degrees, turned 30 degrees toward the inventory. */
    public static final float VANILLA_YAW = 210.0F;

    private EntityArmorStand stand;
    private World standWorld;
    private ItemStack shown = ItemStack.EMPTY;

    /**
     * 1.20's {@code updateArmorStandPreview}: armor on its slot, anything else in the off hand. Nothing changes when
     * the stack is the one already worn.
     */
    public void dress(ItemStack stack) {
        EntityArmorStand e = stand();
        if (e == null || ItemStack.areItemStacksEqual(stack, this.shown)) {
            return;
        }
        this.shown = stack.copy();
        for (EntityEquipmentSlot s : EntityEquipmentSlot.values()) {
            e.setItemStackToSlot(s, ItemStack.EMPTY);
        }
        if (!stack.isEmpty()) {
            ItemStack copy = stack.copy();
            if (stack.getItem() instanceof ItemArmor) {
                e.setItemStackToSlot(((ItemArmor) stack.getItem()).armorType, copy);
            } else {
                e.setItemStackToSlot(EntityEquipmentSlot.OFFHAND, copy);
            }
        }
    }

    /** The stand, made again for each world (no base plate, arms shown, as 1.20's); null with no world. */
    private EntityArmorStand stand() {
        World world = Minecraft.getMinecraft().world;
        if (world == null) {
            return null;
        }
        if (this.stand == null || this.standWorld != world) {
            this.stand = new EntityArmorStand(world);
            NBTTagCompound tag = new NBTTagCompound();
            tag.setBoolean("NoBasePlate", true);
            tag.setBoolean("ShowArms", true);
            this.stand.readEntityFromNBT(tag);
            this.standWorld = world;
            this.shown = ItemStack.EMPTY;
        }
        return this.stand;
    }

    /**
     * The stand as 1.20's {@code renderEntityInInventory} draws it: translated to (x, y, 50), scaled by
     * (scale, scale, -scale), turned by 1.20's {@code ARMOR_STAND_ANGLE} (25 degrees about X, then 180 about Z), the
     * body at {@code yaw} ({@link #VANILLA_YAW} on the smithing screen), not following the mouse.
     *
     * @param x the stand's feet, screen x
     * @param y the stand's feet, screen y
     */
    public void draw(int x, int y, int scale, float yaw) {
        EntityArmorStand e = stand();
        if (e == null) {
            return;
        }
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        GlStateManager.enableColorMaterial();
        GlStateManager.enableDepth();
        GlStateManager.pushMatrix();
        GlStateManager.translate((float) x, (float) y, 50.0F);
        GlStateManager.scale((float) scale, (float) scale, (float) -scale);
        GlStateManager.rotate(25.0F, 1.0F, 0.0F, 0.0F);
        GlStateManager.rotate(180.0F, 0.0F, 0.0F, 1.0F);
        GlStateManager.rotate(135.0F, 0.0F, 1.0F, 0.0F);
        RenderHelper.enableStandardItemLighting();
        GlStateManager.rotate(-135.0F, 0.0F, 1.0F, 0.0F);
        e.renderYawOffset = e.prevRenderYawOffset = yaw;
        e.rotationYaw = e.prevRotationYaw = yaw;
        e.rotationYawHead = e.prevRotationYawHead = yaw;
        e.rotationPitch = e.prevRotationPitch = 25.0F;
        RenderManager rm = Minecraft.getMinecraft().getRenderManager();
        rm.setPlayerViewY(180.0F);
        rm.setRenderShadow(false);
        rm.renderEntity(e, 0.0D, 0.0D, 0.0D, 0.0F, 1.0F, false);
        rm.setRenderShadow(true);
        GlStateManager.popMatrix();
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GlStateManager.disableTexture2D();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
    }
}
