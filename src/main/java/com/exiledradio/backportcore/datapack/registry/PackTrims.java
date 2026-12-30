package com.exiledradio.backportcore.datapack.registry;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackFiles;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.exiledradio.backportcore.smithing.ArmorTrims;
import com.exiledradio.backportcore.smithing.SmithingTemplates;
import com.exiledradio.backportcore.smithing.TrimRecipes;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.backportcore.util.ResourceIds;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.translation.I18n;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Trim patterns and materials from data packs ({@code trim_pattern/}, {@code trim_material/}, 1.19.4+) onto
 * {@link ArmorTrims}, which Trails &amp; Tales and Tricky Trials register theirs with.
 *
 * <p>A file of a pattern or material the game has replaces what it gives (asset id, decal, template; palette, color,
 * ingredient), keeping the id armor already saves. Vanilla's ids find the backports' own: {@code minecraft:coast} is
 * Trails &amp; Tales' {@code coast}, whatever namespace it registered under. A new id adds a pattern or material.
 *
 * <p>Formats: 1.19.4-1.21.4 name a pattern's {@code template_item} and a material's {@code ingredient}; 1.21.5+ name
 * neither (a {@code smithing_trim} recipe's {@code pattern} gives the template; a material comes from the item
 * component {@code provides_trim_material}, which {@link ArmorTrims#material(ItemStack)} reads), so a new 1.21.5+
 * material has no ingredient of its own: only items given the component make it. A material's palette is
 * {@code asset_name} (to 1.21.11) or {@code palette_id} (26.x); {@code override_armor_materials} / {@code override_armor_assets} give the darker
 * palettes. Read at load complete, from global packs (the client draws trims, so both sides need them). Textures come
 * from a resource pack.
 *
 * @since 1.9.0
 */
public final class PackTrims {

    public static final DataRegistry<JsonObject> PATTERNS = new DataRegistry<JsonObject>("trim_pattern", false,
            PackTrims::readPattern, "trim_pattern");
    public static final DataRegistry<JsonObject> MATERIALS = new DataRegistry<JsonObject>("trim_material", false,
            PackTrims::readMaterial, "trim_material");

    static {
        DataRegistries.afterLoad(PackTrims::apply);
    }

    private PackTrims() {
    }

    static void init() {
    }

    private static JsonObject readPattern(ResourceLocation id, JsonObject json, @Nullable PackFormat format,
                                          @Nullable JsonObject existing, DataRegistry.Notes notes) {
        if (format == null) {
            return null; // a jar's copy: the backports register their own in code
        }
        if (!json.has("asset_id")) {
            notes.skip("no asset_id");
            return null;
        }
        if (findPattern(id) == null && template(id, json) == null) {
            notes.skip("no template item this game has (template_item, or a smithing_trim recipe naming it)");
            return null;
        }
        return json;
    }

    private static JsonObject readMaterial(ResourceLocation id, JsonObject json, @Nullable PackFormat format,
                                           @Nullable JsonObject existing, DataRegistry.Notes notes) {
        if (format == null) {
            return null;
        }
        if (palette(json) == null) {
            notes.skip("no asset_name or palette_id");
            return null;
        }
        if (findMaterial(id) == null && json.has("ingredient") && ingredient(json) == null) {
            // Still loads: an item carrying provides_trim_material (a command, a loot table) can give it.
            notes.note("its ingredient " + json.get("ingredient") + " is not in this game; only items given the"
                    + " provides_trim_material component make it");
        }
        return json;
    }

    // ---- applying

    /**
     * Registers or overrides every pack pattern and material, after taking back what the packs in force before did. Runs
     * at load complete, before the client builds its trim atlas, and when a world opens or closes or a client takes a
     * server's packs (a palette the atlas then lacks is drawn by tint).
     */
    private static synchronized void apply() {
        if (appliedPatterns == PATTERNS.generation() && appliedMaterials == MATERIALS.generation()) {
            return;
        }
        appliedPatterns = PATTERNS.generation();
        appliedMaterials = MATERIALS.generation();
        // The smithing table asks in this order too (SmithingTemplates, then ArmorTrims): no trim is drawn or made from
        // half-changed lists, and neither thread waits for the other.
        synchronized (SmithingTemplates.class) {
            synchronized (ArmorTrims.class) {
                ArmorTrims.beginPacks();
                try {
                    applyAll();
                } finally {
                    ArmorTrims.endPacks();
                }
            }
        }
        // The recipe viewer's trim pages read their materials' items again.
        TrimRecipes.forget();
    }

    private static int appliedPatterns = -1;
    private static int appliedMaterials = -1;

    private static void applyAll() {
        for (Map.Entry<String, JsonObject> e : PATTERNS.entries().entrySet()) {
            ResourceLocation id = ResourceIds.of(e.getKey());
            JsonObject json = e.getValue();
            ResourceLocation asset = new ResourceLocation(json.get("asset_id").getAsString());
            boolean decal = json.has("decal") && json.get("decal").getAsBoolean();
            final Item template = template(id, json);
            ArmorTrims.Pattern own = findPattern(id);
            if (own != null) {
                ArmorTrims.overridePattern(own.id, asset, decal, template == null ? null : () -> template);
            } else {
                ArmorTrims.registerPattern(id, () -> template, asset, decal);
            }
        }
        for (Map.Entry<String, JsonObject> e : MATERIALS.entries().entrySet()) {
            ResourceLocation id = ResourceIds.of(e.getKey());
            JsonObject json = e.getValue();
            ResourceLocation palette = palette(json);
            int color = color(json.has("description") ? json.get("description") : null, 0xFFFFFF);
            final ItemStack ingredient = ingredient(json);
            Predicate<ItemStack> test = ingredient == null ? null
                    : s -> s.getItem() == ingredient.getItem() && (!ingredient.getHasSubtypes() || s.getMetadata() == ingredient.getMetadata());
            Supplier<List<ItemStack>> examples = ingredient == null ? null : () -> Collections.singletonList(ingredient.copy());
            ArmorTrims.Material own = findMaterial(id);
            ArmorTrims.Material m;
            if (own != null) {
                ArmorTrims.overrideMaterial(own.id, palette, color, test, examples);
                m = own;
            } else {
                m = ArmorTrims.registerMaterial(id, test, examples, palette, color);
            }
            darker(m, json);
        }
    }

    /**
     * Client: a trim's name as its file's {@code description} writes it (a text component), without its color.
     *
     * @param key its own translation key, for one no pack has or whose description says nothing here
     */
    public static String name(DataRegistry<JsonObject> registry, ResourceLocation id, String key) {
        JsonObject json = registry.get(id.toString());
        JsonElement d = json == null ? null : json.get("description");
        if (d != null) {
            String s = Texts.build(d).getUnformattedText();
            boolean raw = d.isJsonObject() && d.getAsJsonObject().has("translate") && s.equals(d.getAsJsonObject().get("translate").getAsString());
            if (!s.isEmpty() && !raw) {
                return s;
            }
        }
        return I18n.translateToLocal(key);
    }

    /** 1.20's {@code override_armor_materials} ({@code "iron": "iron_darker"}), 1.21.4's {@code override_armor_assets}. */
    private static void darker(ArmorTrims.Material m, JsonObject json) {
        JsonObject over = json.has("override_armor_materials") ? json.getAsJsonObject("override_armor_materials")
                : json.has("override_armor_assets") ? json.getAsJsonObject("override_armor_assets") : null;
        if (over == null) {
            return;
        }
        for (Map.Entry<String, JsonElement> o : over.entrySet()) {
            String armor = o.getKey().contains(":") ? o.getKey().substring(o.getKey().indexOf(':') + 1) : o.getKey();
            String name = armor.toLowerCase(Locale.ROOT);
            m.darkerOn(s -> s.getItem() instanceof ItemArmor && armorName((ItemArmor) s.getItem()).equals(name),
                    paletteOf(o.getValue().getAsString()));
        }
    }

    private static String armorName(ItemArmor armor) {
        switch (armor.getArmorMaterial()) {
            case GOLD:
                return "gold";
            case CHAIN:
                return "chainmail";
            default: {
                // getName() is client-only; the enum name is the same word (IRON, DIAMOND, a mod's own).
                String n = armor.getArmorMaterial().name().toLowerCase(Locale.ROOT);
                if (armor.getRegistryName() != null && armor.getRegistryName().getPath().contains("netherite")) {
                    return "netherite";
                }
                return n.contains(":") ? n.substring(n.indexOf(':') + 1) : n;
            }
        }
    }

    /**
     * Every palette the global packs' trim materials name (their own and their darker ones), read straight from the
     * files without registering anything. The client stitches its item atlas before load complete, when
     * {@link #MATERIALS} is read, so the trim overlays of pack materials are stitched from this list.
     *
     * @return each palette, as {@link ArmorTrims.Material#palette} holds it, to its material's description color
     *         (for a palette with no texture); empty with data packs off
     */
    public static Map<ResourceLocation, Integer> packPalettes() {
        Map<ResourceLocation, Integer> out = new LinkedHashMap<ResourceLocation, Integer>();
        if (!PackRepository.active()) {
            return out;
        }
        try {
            for (RegistryFiles.Entry e : RegistryFiles.all(false, "trim_material").values()) {
                if (e.format == null) {
                    continue; // a jar's copy: the backports register their own
                }
                ResourceLocation p = palette(e.json);
                int color = color(e.json.has("description") ? e.json.get("description") : null, 0xFFFFFF);
                if (p != null) {
                    out.put(p, color);
                }
                JsonObject over = e.json.has("override_armor_materials") ? e.json.getAsJsonObject("override_armor_materials")
                        : e.json.has("override_armor_assets") ? e.json.getAsJsonObject("override_armor_assets") : null;
                if (over != null) {
                    for (Map.Entry<String, JsonElement> o : over.entrySet()) {
                        if (o.getValue().isJsonPrimitive()) {
                            out.put(paletteOf(o.getValue().getAsString()), color);
                        }
                    }
                }
            }
        } catch (RuntimeException ex) {
            BackportCore.LOGGER.warn("Armor trims: could not read the packs' trim material palettes ({}).",
                    ex.toString());
        }
        return out;
    }

    /** In a synced pattern: the template's 1.12.2 name, which its recipe gives and a client does not have. */
    private static final String TEMPLATE = "backportcore:template";

    /** @return the pattern's file as a client can read it: with its template named */
    static JsonObject withTemplate(ResourceLocation id, JsonObject json) {
        Item template = template(id, json);
        if (template == null || json.has(TEMPLATE)) {
            return json;
        }
        JsonObject out = new JsonObject();
        for (Map.Entry<String, JsonElement> e : json.entrySet()) {
            out.add(e.getKey(), e.getValue());
        }
        out.addProperty(TEMPLATE, String.valueOf(template.getRegistryName()));
        return out;
    }

    // ---- lookups

    /** @return the registered pattern this id names: the same id, or vanilla's id over a backport's of that path */
    @Nullable
    static ArmorTrims.Pattern findPattern(ResourceLocation id) {
        ArmorTrims.Pattern p = ArmorTrims.pattern(id);
        if (p != null || !"minecraft".equals(id.getNamespace())) {
            return p;
        }
        for (ArmorTrims.Pattern q : ArmorTrims.patterns()) {
            if (q.id.getPath().equals(id.getPath())) {
                return q;
            }
        }
        return null;
    }

    @Nullable
    static ArmorTrims.Material findMaterial(ResourceLocation id) {
        ArmorTrims.Material m = ArmorTrims.material(id);
        if (m != null || !"minecraft".equals(id.getNamespace())) {
            return m;
        }
        for (ArmorTrims.Material q : ArmorTrims.materials()) {
            if (q.id.getPath().equals(id.getPath())) {
                return q;
            }
        }
        return null;
    }

    /** @return the pattern's template: its {@code template_item}, else a pack's {@code smithing_trim} recipe naming it */
    @Nullable
    private static Item template(ResourceLocation id, JsonObject json) {
        if (json.has(TEMPLATE)) {
            return Item.getByNameOrId(json.get(TEMPLATE).getAsString());
        }
        if (json.has("template_item")) {
            ItemStack s = Tags.modernStack(json.get("template_item").getAsString());
            return s.isEmpty() ? null : s.getItem();
        }
        for (PackFiles.Found f : PackFiles.all(new String[] {"recipe", "recipes"}).values()) {
            if (!f.json.isJsonObject()) {
                continue;
            }
            JsonObject r = f.json.getAsJsonObject();
            String type = r.has("type") ? r.get("type").getAsString() : "";
            if (!type.endsWith("smithing_trim") || !r.has("pattern") || !r.has("template")
                    || !DataRegistry.normalize(r.get("pattern").getAsString()).equals(id.toString())) {
                continue;
            }
            JsonElement t = r.get("template");
            String item = t.isJsonObject() && t.getAsJsonObject().has("item") ? t.getAsJsonObject().get("item").getAsString()
                    : t.isJsonPrimitive() ? t.getAsString() : null;
            if (item != null && !item.startsWith("#")) {
                ItemStack s = Tags.modernStack(item);
                if (!s.isEmpty()) {
                    return s.getItem();
                }
            }
        }
        return null;
    }

    @Nullable
    private static ItemStack ingredient(JsonObject json) {
        if (!json.has("ingredient")) {
            return null;
        }
        ItemStack s = Tags.modernStack(json.get("ingredient").getAsString());
        return s.isEmpty() ? null : s;
    }

    /** @return the palette: {@code asset_name} {@code iron} or {@code palette_id} {@code minecraft:trim/iron} */
    @Nullable
    static ResourceLocation palette(JsonObject json) {
        if (json.has("palette_id")) {
            return paletteOf(json.get("palette_id").getAsString());
        }
        if (json.has("asset_name")) {
            return paletteOf(json.get("asset_name").getAsString());
        }
        return null;
    }

    /** {@code iron} and {@code minecraft:trim/iron} are both {@code minecraft:iron} (textures/trims/color_palettes/iron). */
    private static ResourceLocation paletteOf(String name) {
        ResourceLocation rl = ResourceIds.of(name);
        String path = rl.getPath();
        if (path.startsWith("trim/")) {
            path = path.substring(5);
        } else if (path.startsWith("trims/color_palettes/")) {
            path = path.substring(21);
        }
        return new ResourceLocation(rl.getNamespace(), path);
    }

    /** @return a text component's {@code color} ({@code #ECECEC} or a name) as 0xRRGGBB */
    static int color(@Nullable JsonElement component, int fallback) {
        if (component == null || !component.isJsonObject() || !component.getAsJsonObject().has("color")) {
            return fallback;
        }
        return Colors.parse(component.getAsJsonObject().get("color").getAsString(), fallback);
    }
}
