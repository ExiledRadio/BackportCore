package com.exiledradio.backportcore.mcfunction.text;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.locate.BiomeLocate;
import com.exiledradio.backportcore.settings.Family;
import com.exiledradio.backportcore.structure.ModernIds;
import com.exiledradio.backportcore.structure.ModernItems;
import com.exiledradio.backportcore.tag.EntityTypeTag;

import net.minecraft.block.Block;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.init.Blocks;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.util.text.translation.LanguageMap;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Today's translation keys for vanilla's names ({@code item.minecraft.enchanted_book},
 * {@code enchantment.minecraft.looting}), which data packs use in messages, advancements and item names. 1.12.2 names
 * the same things with other keys ({@code item.enchantedBook.name}), so the new ones showed raw. Each is added to the
 * language table with the name this game gives the thing, in the language in use; a key something already translates is
 * left alone. A thing 1.12.2 and the installed backports lack gets its English name.
 *
 * @since 1.9.0
 */
@SuppressWarnings("deprecation")
public final class ModernKeys {

    /** 1.14's professions to 1.12.2's careers; its nitwit and unemployed villagers have no career name. */
    private static final String[][] PROFESSIONS = {
            {"armorer", "armor"}, {"butcher", "butcher"}, {"cartographer", "cartographer"}, {"cleric", "cleric"},
            {"farmer", "farmer"}, {"fisherman", "fisherman"}, {"fletcher", "fletcher"}, {"leatherworker", "leather"},
            {"librarian", "librarian"}, {"mason", "mason"}, {"nitwit", "nitwit"}, {"shepherd", "shepherd"},
            {"toolsmith", "tool"}, {"weaponsmith", "weapon"}};

    private static final String[] TABS = {"story", "nether", "end", "adventure", "husbandry"};

    private ModernKeys() {
    }

    /** Adds the keys the language table lacks. After every mod's items are registered, and again after each language load. */
    public static void apply() {
        try {
            Map<String, String> names = missing();
            if (names.isEmpty()) {
                return;
            }
            StringBuilder lang = new StringBuilder();
            for (Map.Entry<String, String> e : names.entrySet()) {
                lang.append(e.getKey()).append('=').append(e.getValue().replace('\n', ' ').replace('\r', ' ')).append('\n');
            }
            LanguageMap.inject(new ByteArrayInputStream(lang.toString().getBytes(StandardCharsets.UTF_8)));
            BackportCore.LOGGER.debug("Today's translation keys: {} added", names.size());
        } catch (RuntimeException e) {
            BackportCore.LOGGER.error("Could not add today's translation keys; data pack messages may show some names as raw keys.", e);
        }
    }

    private static Map<String, String> missing() {
        Map<String, String> out = new LinkedHashMap<String, String>();
        for (String id : ModernIds.names("item")) {
            String path = path(id);
            String name = item(id);
            if (ModernIds.hasBlock(id)) {
                add(out, "block.minecraft." + path, name, path);
            }
            // A few items share their id with a block but have a name of their own (wheat, resin clumps).
            add(out, "item.minecraft." + path, name, path);
        }
        for (String id : ModernIds.blockNames()) {
            String path = path(id);
            String key = "block.minecraft." + path;
            if (!out.containsKey(key)) {
                String name = item(id);
                add(out, key, name == null ? block(id) : name, path);
            }
        }
        for (String id : ModernIds.names("entity")) {
            String path = path(id);
            // 1.12.2 has one boat entity; each wood's item has the name today's entity has.
            String name = path.endsWith("_boat") || path.endsWith("_raft") ? item(id) : null;
            if (name == null) {
                EntityEntry e = EntityTypeTag.legacy(id);
                name = e == null ? null : translated("entity." + e.getName() + ".name");
            }
            add(out, "entity.minecraft." + path, name, path);
        }
        String villager = translated("entity.Villager.name");
        add(out, "entity.minecraft.villager.none", villager, "villager");
        for (String[] p : PROFESSIONS) {
            add(out, "entity.minecraft.villager." + p[0], translated("entity.Villager." + p[1]), p[0]);
        }
        for (Enchantment e : ForgeRegistries.ENCHANTMENTS) {
            String path = ours(e.getRegistryName());
            if (path != null) {
                path = "sweeping".equals(path) ? "sweeping_edge" : path;
                add(out, "enchantment.minecraft." + path, translated(e.getName()), path);
            }
        }
        for (String id : ModernIds.names("enchantment")) {
            add(out, "enchantment.minecraft." + path(id), null, path(id));
        }
        for (Potion p : ForgeRegistries.POTIONS) {
            String path = ours(p.getRegistryName());
            if (path != null) {
                add(out, "effect.minecraft." + path, translated(p.getName()), path);
            }
        }
        for (String id : ModernIds.names("potion")) {
            String path = path(id);
            for (String kind : new String[] {"potion", "splash_potion", "lingering_potion", "tipped_arrow"}) {
                String name = translated(kind + ".effect." + path);
                if (name != null) {
                    add(out, "item.minecraft." + kind + ".effect." + path, name, path);
                }
            }
        }
        for (EnumDyeColor c : EnumDyeColor.values()) {
            String path = c == EnumDyeColor.SILVER ? "light_gray" : c.getName();
            String name = translated("item.fireworksCharge." + c.getTranslationKey());
            add(out, "color.minecraft." + path, name, path);
            add(out, "item.minecraft.firework_star." + path, name, path);
        }
        // 1.12.2 does not translate biome names.
        for (String path : BiomeLocate.TODAY) {
            add(out, "biome.minecraft." + path, null, path);
        }
        add(out, "biome.minecraft.snowy_tundra", null, "snowy_tundra");
        add(out, "event.minecraft.raid", null, "raid");
        add(out, "block.minecraft.ominous_banner", null, "ominous_banner");
        advancements(out);
        return out;
    }

    /**
     * Some backports name a later vanilla advancement {@code advancements.villagerbackport.ol_betsy.title}; a pack that
     * replaces the advancement names it as vanilla does, {@code advancements.adventure.ol_betsy.title}.
     */
    private static void advancements(Map<String, String> out) {
        for (Family.Member m : Family.MEMBERS) {
            String prefix = "advancements." + m.modid + ".";
            try (InputStream in = ModernKeys.class.getResourceAsStream("/assets/" + m.modid + "/lang/en_us.lang")) {
                if (in == null) {
                    continue;
                }
                for (String key : LanguageMap.parseLangFile(in).keySet()) {
                    String name = key.startsWith(prefix) ? translated(key) : null;
                    if (name != null) {
                        for (String tab : TABS) {
                            add(out, "advancements." + tab + "." + key.substring(prefix.length()), name, "");
                        }
                    }
                }
            } catch (IOException e) {
                BackportCore.LOGGER.debug("Could not read {}'s language file", m.modid, e);
            }
        }
    }

    private static void add(Map<String, String> out, String key, @Nullable String name, String path) {
        if (!out.containsKey(key) && !I18n.canTranslate(key)) {
            out.put(key, name == null ? english(path) : name);
        }
    }

    private static String path(String id) {
        return id.substring(id.indexOf(':') + 1);
    }

    /** @return the path of an id of vanilla's or the family's, else null */
    @Nullable
    private static String ours(@Nullable ResourceLocation id) {
        return id != null && ("minecraft".equals(id.getNamespace()) || Family.get(id.getNamespace()) != null) ? id.getPath() : null;
    }

    @Nullable
    private static String item(String id) {
        try {
            ItemStack s = ModernItems.stack(id);
            return s.isEmpty() ? null : real(s.getDisplayName());
        } catch (RuntimeException e) {
            // Another mod's item that cannot name a bare stack.
            return null;
        }
    }

    @Nullable
    private static String block(String id) {
        ResourceLocation rl = new ResourceLocation(id);
        Block b = ForgeRegistries.BLOCKS.containsKey(rl) ? ForgeRegistries.BLOCKS.getValue(rl) : null;
        return b == null || b == Blocks.AIR ? null : real(b.getLocalizedName());
    }

    @Nullable
    private static String translated(String key) {
        return I18n.canTranslate(key) ? I18n.translateToLocal(key) : null;
    }

    /** @return the name, or null for one that is itself a raw key */
    @Nullable
    private static String real(String name) {
        return name.isEmpty() || name.endsWith(".name") ? null : name;
    }

    /** {@code bane_of_arthropods}: Bane of Arthropods. */
    static String english(String path) {
        StringBuilder sb = new StringBuilder();
        for (String w : path.split("_")) {
            if (w.isEmpty()) {
                continue;
            }
            boolean small = sb.length() > 0 && ("of".equals(w) || "the".equals(w) || "on".equals(w) || "a".equals(w) || "and".equals(w) || "with".equals(w));
            sb.append(sb.length() == 0 ? "" : " ").append(small ? w : w.substring(0, 1).toUpperCase(Locale.ROOT) + w.substring(1));
        }
        return sb.toString();
    }
}
