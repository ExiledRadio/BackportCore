package com.exiledradio.backportcore.creative.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.tag.ItemTag;
import com.exiledradio.backportcore.tag.TagRegistry;
import com.exiledradio.backportcore.tag.Tags;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainerCreative;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/**
 * The creative menu's search as current Java has it, while the menu shows 1.19.3's tabs: results come in the tabs'
 * order (1.12.2 lists them by item id, so every mod's items come last), and {@code #} searches item tags
 * ({@code #logs}, {@code #c:ores}), whose names the tooltips then show. Finding by name, tooltip and id is 1.12.2's own,
 * which is today's.
 *
 * <p>1.12.2 fills the list whenever the text changes or the tab opens. This looks at the list before each frame and
 * arranges it once when it is not the one it left.
 */
public final class SearchTab {

    private Field selectedTab;
    private Field searchField;
    private boolean failed;
    private List<ItemStack> arranged = Collections.emptyList();
    private String arrangedFor = "";
    private Map<String, Integer> places = Collections.emptyMap();
    private Map<Item, Integer> itemPlaces = Collections.emptyMap();
    private List<ItemTag> visibleTags = Collections.emptyList();

    @SubscribeEvent
    public void onOpen(GuiOpenEvent event) {
        // The next search lists the tabs again: a pack, a setting or a world may have changed them.
        this.places = Collections.emptyMap();
        this.arranged = Collections.emptyList();
        this.visibleTags = Collections.emptyList();
    }

    @SubscribeEvent
    public void onDraw(GuiScreenEvent.DrawScreenEvent.Pre event) {
        if (this.failed || !(event.getGui() instanceof GuiContainerCreative) || !ModernTabs.active()) {
            return;
        }
        GuiContainerCreative gui = (GuiContainerCreative) event.getGui();
        try {
            String text = searchText(gui);
            if (text == null) {
                return;
            }
            GuiContainerCreative.ContainerCreative container = (GuiContainerCreative.ContainerCreative) gui.inventorySlots;
            if (text.equals(this.arrangedFor) && same(container.itemList, this.arranged)) {
                return;
            }
            List<ItemStack> found = text.startsWith("#") ? byTag(text.substring(1)) : new ArrayList<ItemStack>(container.itemList);
            if (!text.startsWith("#")) {
                this.visibleTags = Collections.emptyList();
            }
            arrange(found);
            container.itemList.clear();
            container.itemList.addAll(found);
            container.scrollTo(0.0F);
            this.arranged = found;
            this.arrangedFor = text;
        } catch (Exception e) {
            this.failed = true;
            BackportCore.LOGGER.error("Creative search: keeping 1.12.2's search", e);
        }
    }

    /** Today's tag search names the tags that match, under the item's name. */
    @SubscribeEvent
    public void onTooltip(ItemTooltipEvent event) {
        if (this.visibleTags.isEmpty() || !(Minecraft.getMinecraft().currentScreen instanceof GuiContainerCreative)) {
            return;
        }
        int at = Math.min(1, event.getToolTip().size());
        for (ItemTag tag : this.visibleTags) {
            if (tag.contains(event.getItemStack())) {
                event.getToolTip().add(at++, TextFormatting.DARK_PURPLE + "#" + tag.id());
            }
        }
    }

    /** @return the search box's text, in lower case, or null when another tab is open */
    @Nullable
    private String searchText(GuiContainerCreative gui) throws IllegalAccessException {
        if (this.selectedTab == null) {
            this.selectedTab = ReflectionHelper.findField(GuiContainerCreative.class, "selectedTabIndex", "field_147058_w");
            this.searchField = ReflectionHelper.findField(GuiContainerCreative.class, "searchField", "field_147062_A");
        }
        if (this.selectedTab.getInt(null) != CreativeTabs.SEARCH.getIndex()) {
            this.visibleTags = Collections.emptyList();
            return null;
        }
        GuiTextField box = (GuiTextField) this.searchField.get(gui);
        return box == null ? null : box.getText().toLowerCase(Locale.ROOT);
    }

    private static boolean same(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i) != b.get(i)) {
                return false;
            }
        }
        return true;
    }

    /** @return every stack of the search tab with a tag that matches: part of a path, or {@code namespace:path} */
    private List<ItemStack> byTag(String text) {
        List<ItemTag> tags = new ArrayList<ItemTag>();
        for (String id : Tags.ids(TagRegistry.ITEM)) {
            if (matches(id, text)) {
                tags.add(Tags.item(id));
            }
        }
        this.visibleTags = tags;
        NonNullList<ItemStack> all = NonNullList.create();
        for (Item item : Item.REGISTRY) {
            item.getSubItems(CreativeTabs.SEARCH, all);
        }
        List<ItemStack> out = new ArrayList<ItemStack>();
        for (ItemStack stack : all) {
            for (ItemTag tag : tags) {
                if (tag.contains(stack)) {
                    out.add(stack);
                    break;
                }
            }
        }
        return out;
    }

    /** Today's {@code CreativeModeInventoryScreen.updateVisibleTags}. */
    static boolean matches(String id, String text) {
        int split = id.indexOf(':');
        String namespace = split < 0 ? "minecraft" : id.substring(0, split);
        String path = id.substring(split + 1);
        int colon = text.indexOf(':');
        return colon < 0 ? path.contains(text)
                : namespace.contains(text.substring(0, colon).trim()) && path.contains(text.substring(colon + 1).trim());
    }

    /** Sorts into the tabs' order; a stack no tab lists goes with its item, and one whose item no tab lists goes last. */
    private void arrange(List<ItemStack> stacks) {
        if (this.places.isEmpty()) {
            Map<String, Integer> places = new HashMap<String, Integer>();
            Map<Item, Integer> items = new IdentityHashMap<Item, Integer>();
            int n = 0;
            for (ItemStack stack : ModernTabs.all()) {
                places.putIfAbsent(ModernTabs.identity(stack), n);
                items.putIfAbsent(stack.getItem(), n++);
            }
            this.places = places;
            this.itemPlaces = items;
        }
        final Map<ItemStack, Integer> keys = new IdentityHashMap<ItemStack, Integer>();
        for (ItemStack stack : stacks) {
            Integer place = this.places.get(ModernTabs.identity(stack));
            if (place == null) {
                place = this.itemPlaces.get(stack.getItem());
            }
            keys.put(stack, place == null ? Integer.MAX_VALUE : place);
        }
        stacks.sort(Comparator.comparingInt(s -> keys.get(s)));
    }
}
