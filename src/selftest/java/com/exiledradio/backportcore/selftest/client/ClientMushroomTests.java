package com.exiledradio.backportcore.selftest.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.creative.client.ModernTabs;
import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.selftest.SelfTestRunner;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.util.SearchTreeManager;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.NonNullList;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;

/**
 * Dev only, environment variable {@code BACKPORTCORE_MUSHROOMS=<version>} with {@code runClient -Pselftest=all}:
 * registers that version as an installed backport's, then at the title screen checks Core 1.7.0's mushroom blocks
 * ({@code creative.MushroomBlocks}, P122): listed for Decorations and search, in 1.19.3's Natural Blocks, 1.13's
 * names, no missing model (cap and stem skins), not fuel. Draws them, keeps a screenshot, logs
 * {@code MUSHROOM SELFTEST DONE pass=N fail=M} and closes the game.
 */
@SideOnly(Side.CLIENT)
public final class ClientMushroomTests {

    private int ticks;
    private int shotTicks = -1;
    private boolean done;

    public static boolean active() {
        return System.getenv("BACKPORTCORE_MUSHROOMS") != null;
    }

    public static void register() {
        Presentation.version(System.getenv("BACKPORTCORE_MUSHROOMS"));
        MinecraftForge.EVENT_BUS.register(new ClientMushroomTests());
    }

    private ClientMushroomTests() {
    }

    static ItemStack[] stacks() {
        Item brown = Item.getItemFromBlock(Blocks.BROWN_MUSHROOM_BLOCK);
        Item red = Item.getItemFromBlock(Blocks.RED_MUSHROOM_BLOCK);
        return new ItemStack[] {new ItemStack(brown), new ItemStack(red), new ItemStack(brown, 1, 15), new ItemStack(red, 1, 15),
                new ItemStack(Blocks.FARMLAND), new ItemStack(Blocks.GRASS_PATH)};
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (this.shotTicks >= 0) {
            if (++this.shotTicks == 40) {
                net.minecraft.util.ScreenShotHelper.saveScreenshot(mc.gameDir, "mushrooms.png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
                BackportCore.LOGGER.info("MUSHROOM SELFTEST DONE pass={} fail={}", SelfTestRunner.pass, SelfTestRunner.fail);
                mc.shutdown();
            }
            return;
        }
        if (this.done || !(mc.currentScreen instanceof GuiMainMenu) || ++this.ticks < 40) {
            return;
        }
        this.done = true;
        try {
            run(mc);
        } catch (Throwable t) {
            SelfTestRunner.fail("mushrooms threw", t);
        }
        mc.displayGuiScreen(new Screen());
        this.shotTicks = 0;
    }

    private static boolean has(List<ItemStack> list, ItemStack want) {
        for (ItemStack s : list) {
            if (s.getItem() == want.getItem() && s.getMetadata() == want.getMetadata()) {
                return true;
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static void run(Minecraft mc) throws Exception {
        ItemStack[] all = stacks();
        ItemStack brown = all[0];
        ItemStack red = all[1];
        ItemStack stem = all[2];
        NonNullList<ItemStack> deco = NonNullList.create();
        CreativeTabs.DECORATIONS.displayAllRelevantItems(deco);
        NonNullList<ItemStack> search = NonNullList.create();
        for (Item item : Item.REGISTRY) {
            item.getSubItems(CreativeTabs.SEARCH, search);
        }
        for (ItemStack s : new ItemStack[] {brown, red, stem, all[4], all[5]}) {
            String n = s.getItem().getRegistryName() + "@" + s.getMetadata();
            check("mushrooms: Decorations lists " + n, has(deco, s));
            check("mushrooms: the search tab lists " + n, has(search, s));
        }
        List<ItemStack> tree = mc.getSearchTree(SearchTreeManager.ITEMS).search("mushroom");
        check("mushrooms: the search tree finds the brown block", has(tree, brown), tree.size());
        check("mushrooms: the search tree finds the stem", has(tree, stem), tree.size());

        check("mushrooms: 1.19.3's tabs are on", ModernTabs.active());
        java.lang.reflect.Method list = ModernTabs.class.getDeclaredMethod("list", ModernTabs.Def.class);
        list.setAccessible(true);
        List<ItemStack> natural = (List<ItemStack>) list.invoke(null, ModernTabs.Def.NATURAL_BLOCKS);
        for (ItemStack s : new ItemStack[] {brown, red, stem, all[4], all[5]}) {
            check("mushrooms: Natural Blocks lists " + s.getItem().getRegistryName() + "@" + s.getMetadata(), has(natural, s));
        }

        check("mushrooms: brown name", "Brown Mushroom Block".equals(brown.getDisplayName()), brown.getDisplayName());
        check("mushrooms: red name", "Red Mushroom Block".equals(red.getDisplayName()), red.getDisplayName());
        check("mushrooms: stem name", "Mushroom Stem".equals(stem.getDisplayName()), stem.getDisplayName());
        check("mushrooms: red stem name", "Mushroom Stem".equals(all[3].getDisplayName()), all[3].getDisplayName());

        IBakedModel missing = mc.getRenderItem().getItemModelMesher().getModelManager().getMissingModel();
        String[] skins = {"mushroom_block_skin_brown", "mushroom_block_skin_red", "mushroom_block_skin_stem", "mushroom_block_skin_stem"};
        for (int i = 0; i < 4; i++) {
            IBakedModel m = mc.getRenderItem().getItemModelWithOverrides(all[i], null, null);
            String sprite = m.getParticleTexture().getIconName();
            check("mushrooms: model of " + all[i].getItem().getRegistryName() + "@" + all[i].getMetadata(),
                    m != missing && sprite.endsWith(skins[i]), sprite);
        }
        for (int i = 0; i < 4; i++) {
            check("mushrooms: not fuel " + all[i].getItem().getRegistryName() + "@" + all[i].getMetadata(),
                    TileEntityFurnace.getItemBurnTime(all[i]) == 0, TileEntityFurnace.getItemBurnTime(all[i]));
        }
        check("mushrooms: planks still fuel", TileEntityFurnace.getItemBurnTime(new ItemStack(Blocks.PLANKS)) == 300);
    }

    static final class Screen extends net.minecraft.client.gui.GuiScreen {
        @Override
        public void drawScreen(int mouseX, int mouseY, float partialTicks) {
            this.drawDefaultBackground();
            ItemStack[] all = stacks();
            for (int i = 0; i < all.length; i++) {
                int y = 30 + i * 22;
                drawRect(this.width / 2 - 101, y - 1, this.width / 2 - 83, y + 17, 0xFF8B8B8B);
                this.drawString(this.fontRenderer, all[i].getDisplayName() + "  (" + all[i].getItem().getRegistryName() + "@" + all[i].getMetadata() + ")",
                        this.width / 2 - 78, y + 4, 0xFFFFFF);
            }
            net.minecraft.client.renderer.RenderHelper.enableGUIStandardItemLighting();
            for (int i = 0; i < all.length; i++) {
                this.itemRender.renderItemAndEffectIntoGUI(all[i], this.width / 2 - 100, 30 + i * 22);
            }
            net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
        }
    }
}
