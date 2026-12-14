package com.exiledradio.backportcore.client.modernpacks;

import javax.annotation.Nullable;

import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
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

    /** Head of {@code ForgeHooksClient.shouldCauseReequipAnimation}: @return whether the new stack is in hand at once */
    public static boolean atOnce(ItemStack from, ItemStack to) {
        return !to.isEmpty() && !from.isEmpty() && !PackItems.handAnimation(to);
    }

    /** {@code ItemRenderer.renderItemInFirstPerson}: how far down the hand is, by the item's {@code swap_animation_scale}. */
    public static float equip(float progress, ItemStack stack) {
        return progress == 0 ? progress : progress * PackItems.swapScale(stack);
    }
}
