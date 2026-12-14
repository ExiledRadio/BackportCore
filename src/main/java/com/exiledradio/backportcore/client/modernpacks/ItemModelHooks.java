package com.exiledradio.backportcore.client.modernpacks;

import javax.annotation.Nullable;

import com.exiledradio.backportcore.item.Crumbs;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Where patch P195 asks for items' models ({@link PackItems}). */
@SideOnly(Side.CLIENT)
public final class ItemModelHooks {

    private ItemModelHooks() {
    }

    /** Head of {@code RenderItem.getItemModelWithOverrides}: the stack's model by the picked packs, or null for 1.12.2's. */
    @Nullable
    public static IBakedModel model(ItemStack stack, @Nullable World world, @Nullable EntityLivingBase holder) {
        return PackItems.model(stack, world, holder);
    }

    /** Head of {@code RenderItem.renderItem(ItemStack, IBakedModel)}: @return whether it is drawn */
    public static boolean draw(ItemStack stack, IBakedModel model) {
        if (!(model instanceof PackItemModel)) {
            return false;
        }
        if (!stack.isEmpty()) {
            ((PackItemModel) model).draw();
        }
        return true;
    }

    /** End of {@code ParticleBreaking}'s constructor, which knows an item and its damage, no stack. */
    public static void crumb(Particle particle, World world, double x, double y, double z, Item item, int meta) {
        ItemStack s = Crumbs.stack();
        if (s.getItem() != item || s.isEmpty()) {
            s = PackItems.modelled() ? broken(world, x, y, z, item) : ItemStack.EMPTY;
        }
        TextureAtlasSprite sprite = PackItems.crumbs(s.isEmpty() ? new ItemStack(item, 1, meta) : s, world);
        if (sprite != null) {
            particle.setParticleTexture(sprite);
        }
    }

    /** A server sends a breaking tool's crumbs without the tool: whoever is there still has it on. */
    private static ItemStack broken(World world, double x, double y, double z, Item item) {
        for (EntityLivingBase e : world.getEntitiesWithinAABB(EntityLivingBase.class, new AxisAlignedBB(x - 1, y - 2, z - 1, x + 1, y + 1, z + 1))) {
            for (ItemStack s : e.getEquipmentAndArmor()) {
                if (s.getItem() == item && s.hasTagCompound()) {
                    return s;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    /** Head of {@code ForgeHooksClient.shouldCauseReequipAnimation}: @return whether the new stack is in hand at once */
    public static boolean atOnce(ItemStack from, ItemStack to) {
        return !to.isEmpty() && !from.isEmpty() && !PackItems.handAnimation(to);
    }

    /** {@code ItemRenderer.renderItemInFirstPerson}: how far down the hand is, by the item's {@code swap_animation_scale}. */
    public static float equip(float progress, ItemStack stack) {
        return progress == 0 ? progress : progress * PackItems.swapScale(stack);
    }
}
