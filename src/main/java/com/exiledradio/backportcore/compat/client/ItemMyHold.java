package com.exiledradio.backportcore.compat.client;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.RenderSpecificHandEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Item My Hold - Reforged (client only, modid {@code itemmyholdreforged}) draws a held {@link ItemBlock} as its
 * block's model in first person. For a block item whose item model is a flat sprite that is the wrong shape: the
 * resin clump, a multiface block, became a cube of resin on all six faces, a cloud of orange flecks round the hand.
 * Its own fix is its {@code renderBlockAsItem} list ("skips the blockItem renderer"); this puts every backport
 * block item with a flat item model ({@link IBakedModel#isGui3d} false, as {@code item/generated} gives) on it the
 * first time one is held. The list is read each time, since its config screen rebuilds it.
 */
@SideOnly(Side.CLIENT)
public final class ItemMyHold {

    static final String MOD_ID = "itemmyholdreforged";
    private static final String CONFIG = "de.bene2212.holdmyitems.config.HoldMyItemsConfig";

    private final Field list;
    private final Map<Item, Boolean> flat = new IdentityHashMap<Item, Boolean>();

    private ItemMyHold(Field list) {
        this.list = list;
    }

    public static void init() {
        if (!Loader.isModLoaded(MOD_ID)) {
            return;
        }
        try {
            Field list = Class.forName(CONFIG).getField("renderBlockAsItem");
            MinecraftForge.EVENT_BUS.register(new ItemMyHold(list));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            BackportCore.LOGGER.warn("Item My Hold - Reforged is installed but its renderBlockAsItem list was not "
                    + "found; flat block items such as the resin clump are held as blocks.", e);
        }
    }

    /** Before Item My Hold's own handler (NORMAL), which reads the list. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void onRenderHand(RenderSpecificHandEvent event) {
        ItemStack stack = event.getItemStack();
        Item item = stack.getItem();
        if (!(item instanceof ItemBlock) || !item.getClass().getName().startsWith("com.exiledradio.")) {
            return;
        }
        Boolean known = this.flat.get(item);
        if (known == null) {
            IBakedModel model = Minecraft.getMinecraft().getRenderItem().getItemModelMesher().getItemModel(stack);
            known = model != null && !model.isGui3d() && !model.isBuiltInRenderer();
            this.flat.put(item, known);
        }
        ResourceLocation id = item.getRegistryName();
        if (!known || id == null) {
            return;
        }
        try {
            @SuppressWarnings("unchecked")
            Set<String> skip = (Set<String>) this.list.get(null);
            // Item My Hold lower-cases ids before it looks them up.
            String key = id.toString().toLowerCase(java.util.Locale.ROOT);
            if (skip != null && !skip.contains(key)) {
                skip.add(key);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            // A changed Item My Hold: leave its drawing alone.
        }
    }
}
