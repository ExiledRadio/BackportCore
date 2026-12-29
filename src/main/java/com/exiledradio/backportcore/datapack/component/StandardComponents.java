package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.creative.VanillaOrder;
import com.exiledradio.backportcore.datapack.component.Components.Component;
import com.exiledradio.backportcore.datapack.registry.JukeboxSongs;
import com.exiledradio.backportcore.smithing.ArmorTrims;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.backportcore.worn.Equippables;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.passive.HorseArmorType;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Core's mappings of the components 1.12.2 (or a family mod) has a place for. Each writes what 1.12.2 reads for the
 * same thing, and reads it back in today's shape (26.x). This is the list of them, in the order they are written and read;
 * the mappings are in the class of their subject ({@link NameComponents}, {@link PotionComponents} and so on).
 */
public final class StandardComponents {

    static final String BLOCK_ENTITY_TAG = "BlockEntityTag";

    /** Top-level tag keys a mapped component owns; {@code custom_data} is the rest. */
    static final Set<String> OWNED = new HashSet<String>(Arrays.asList(
            "display", "ench", "StoredEnchantments", "Unbreakable", TooltipComponents.HIDE_FLAGS, "CustomModelData", "RepairCost", "Potion",
            "CustomPotionColor", "CustomPotionEffects", "AttributeModifiers", BLOCK_ENTITY_TAG, "EntityTag", "SkullOwner",
            "Fireworks", "Explosion", "pages", "title", "author", "generation", "resolved", ArmorTrims.TAG, "instrument",
            "BundleContents", Components.BAG, "CanDestroy", "CanPlaceOn", "Recipes"));
    /** {@code BlockEntityTag} keys a mapped component owns; {@code block_entity_data} is the rest. */
    static final Set<String> OWNED_BE = new HashSet<String>(Arrays.asList(
            "Patterns", "Base", "Items", "LootTable", "LootTableSeed", "sherds"));

    private StandardComponents() {
    }

    static void registerAll() {
        reg("custom_name", new NameComponents.CustomName());
        reg("item_name", new NameComponents.ItemName());
        reg("lore", new NameComponents.Lore());
        reg("enchantments", new EnchantmentComponents.Enchantments("ench", TooltipComponents.HIDE_ENCHANTMENTS));
        reg("stored_enchantments", new EnchantmentComponents.Enchantments("StoredEnchantments", TooltipComponents.HIDE_OTHER));
        reg("damage", new ItemStateComponents.Damage());
        reg("unbreakable", new ItemStateComponents.Unbreakable());
        reg("custom_model_data", new ItemStateComponents.CustomModelData());
        reg("dyed_color", new ItemStateComponents.DyedColor());
        reg("repair_cost", new ItemStateComponents.RepairCost());
        reg("potion_contents", new PotionComponents.PotionContents());
        reg("suspicious_stew_effects", new PotionComponents.StewEffects());
        reg("attribute_modifiers", new AttributeComponents.AttributeModifiers());
        reg("jukebox_playable", new MusicComponents.JukeboxPlayable());
        reg("custom_data", new ItemStateComponents.CustomData());
        reg("container", new ContainerComponents.Container());
        reg("bundle_contents", new ContainerComponents.BundleContents());
        reg("container_loot", new ContainerComponents.ContainerLoot());
        reg("block_entity_data", new ContainerComponents.BlockEntityData());
        reg("entity_data", new ContainerComponents.EntityData());
        reg("profile", new ProfileComponent());
        reg("banner_patterns", new BannerComponents.Patterns());
        reg("base_color", new BannerComponents.BaseColor());
        reg("pot_decorations", new ContainerComponents.PotDecorations());
        reg("trim", new TrimComponents.Trim());
        reg("provides_trim_material", new TrimComponents.ProvidesTrimMaterial());
        reg("instrument", new MusicComponents.Instrument());
        reg("ominous_bottle_amplifier", new PotionComponents.OminousBottleAmplifier());
        reg("map_id", new ItemStateComponents.MapId());
        reg("firework_explosion", new FireworkComponents.Explosion());
        reg("fireworks", new FireworkComponents.Fireworks());
        reg("written_book_content", new BookComponents.WrittenBook());
        reg("writable_book_content", new BookComponents.WritableBook());
        reg("can_break", new CanUseComponent("CanDestroy", TooltipComponents.HIDE_CAN_DESTROY));
        reg("can_place_on", new CanUseComponent("CanPlaceOn", TooltipComponents.HIDE_CAN_PLACE));
        reg("recipes", new BookComponents.Recipes());
        reg("hide_additional_tooltip", new TooltipComponents.HideAdditional());
        reg("hide_tooltip", new TooltipComponents.HideAll());
        reg("tooltip_display", new TooltipComponents.TooltipDisplay());
    }

    private static void reg(String id, Component c) {
        Components.register(id, c);
    }

    /**
     * @return the value an item has for a component without carrying it (today's default components on vanilla's
     *         items): {@code provides_trim_material} on a trim material's ingredient. Null for none.
     */
    @Nullable
    static JsonElement prototype(String id, ItemStack s) {
        if (ArmorTrims.PROVIDES_MATERIAL.equals(id) && !s.isEmpty()) {
            ArmorTrims.Material m = ArmorTrims.defaultMaterial(s);
            return m == null ? null : new JsonPrimitive(TrimComponents.vanillaTrim(m.id.toString()));
        }
        if (JukeboxSongs.COMPONENT.equals(id)) {
            String song = JukeboxSongs.songId(s);
            return song == null ? null : new JsonPrimitive(song);
        }
        return null;
    }

    /** @return whether the item is worn or glides by itself, so that taking {@code equippable} or {@code glider} off it counts */
    static boolean wornByDefault(String id, ItemStack s) {
        return "minecraft:glider".equals(id) && s.getItem() == Items.ELYTRA
                || Equippables.ID.equals(id)
                        && (EntityLiving.getSlotForItemStack(s) != EntityEquipmentSlot.MAINHAND
                        || s.getItem() == Items.SADDLE
                        || s.getItem() == Item.getItemFromBlock(Blocks.CARPET)
                        || HorseArmorType.getByItemStack(s) != HorseArmorType.NONE);
    }

    /** @return today's id of a 1.12.2 stack: vanilla's renames, a family mod's copy under {@code minecraft:}, else its own name */
    static String modernId(ItemStack s) {
        String vanilla = VanillaOrder.modernId(s);
        if (vanilla != null) {
            return vanilla;
        }
        ResourceLocation rl = s.getItem().getRegistryName();
        if (rl == null) {
            return "minecraft:air";
        }
        String today = "minecraft:" + rl.getPath();
        ItemStack back = Tags.modernStack(today);
        if (!back.isEmpty() && back.getItem() == s.getItem() && (!back.getHasSubtypes() || back.getMetadata() == s.getMetadata())) {
            return today;
        }
        return rl.toString();
    }

    /** @deprecated since 1.9.5: {@link BannerComponents#bannerHash} */
    @Deprecated
    @Nullable
    public static String bannerHash(String id) {
        return BannerComponents.bannerHash(id);
    }

    /** @deprecated since 1.9.5: {@link BannerComponents#bannerFile} */
    @Deprecated
    @Nullable
    public static String bannerFile(String hash) {
        return BannerComponents.bannerFile(hash);
    }

    /** @deprecated since 1.9.5: {@link BannerComponents#dye} */
    @Deprecated
    @Nullable
    public static EnumDyeColor dye(String name) {
        return BannerComponents.dye(name);
    }

    /** @deprecated since 1.9.5: {@link AttributeComponents#modernAttribute} */
    @Deprecated
    public static String modernAttribute(String legacy) {
        return AttributeComponents.modernAttribute(legacy);
    }
}
