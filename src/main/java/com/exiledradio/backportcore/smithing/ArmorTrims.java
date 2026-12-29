package com.exiledradio.backportcore.smithing;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.tweak.RecipeTweaks;
import com.exiledradio.backportcore.util.ResourceIds;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.Loader;

import javax.annotation.Nullable;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * 1.20's armor trims: a pattern (from its smithing template) in a material (from the addition), written onto a
 * piece of armor and drawn over it, worn and as an item.
 *
 * <h2>Data</h2>
 * {@code {Trim: {pattern: "<modid>:<name>", material: "<modid>:<name>"}}} on the armor stack, as 1.20.4's tag.
 * Unknown ids are kept and ignored, so a removed mod's trim comes back when the mod does.
 *
 * <h2>Who registers what</h2>
 * Patterns come with their templates ({@link #registerPattern}: Trails &amp; Tales' sixteen, Tricky Trials' bolt and
 * flow); 1.20's materials are Trails &amp; Tales' ({@link #registerMaterial}). Registering a pattern adds its trim
 * recipe to {@link SmithingTemplates}. Register from pre-init or the item registry event.
 *
 * <h2>Textures, as 1.20's paletted atlas</h2>
 * The pattern's grayscale textures are {@code <ns>:textures/trims/models/armor/<path>.png} and
 * {@code <path>_leggings.png} (from its asset id); a material's palette is
 * {@code <ns>:textures/trims/color_palettes/<path>.png}, 8 colors matched against Core's
 * {@code trim_palette.png}. The client builds each pattern x material x layer on first use
 * ({@code smithing.client.ArmorTrimsClient}), and each material's four item overlays into the item atlas.
 */
public final class ArmorTrims {

    public static final String TAG = "Trim";
    public static final String PATTERN = "pattern";
    public static final String MATERIAL = "material";

    /**
     * 1.21.5's {@code provides_trim_material} item component, kept in the stack's {@code BCComponents} compound (Core's
     * data pack component codec) as the material's id: an item carrying it is that material at the smithing table,
     * whatever the item.
     *
     * @since 1.9.0
     */
    public static final String PROVIDES_MATERIAL = "minecraft:provides_trim_material";
    private static final String COMPONENT_BAG = "BCComponents";

    /** 1.20's {@code HideFlags} bit for the upgrade lines (TooltipPart.UPGRADES). */
    public static final int HIDE_UPGRADES = 128;

    /** A trim pattern. */
    public static final class Pattern {

        public final ResourceLocation id;
        /** Where its textures are: {@code <ns>:textures/trims/models/armor/<path>[_leggings].png}. */
        public ResourceLocation assetId;
        private Supplier<Item> template;
        /** 1.20's decal flag (drawn with a depth offset); no 1.20 pattern sets it. */
        public boolean decal;
        /** Taken out by {@link #removePattern}: its template no longer trims. */
        volatile boolean removed;

        Pattern(ResourceLocation id, Supplier<Item> template, ResourceLocation assetId, boolean decal) {
            this.id = id;
            this.template = template;
            this.assetId = assetId;
            this.decal = decal;
        }

        @Nullable
        public Item template() {
            return this.template.get();
        }

        /** {@code trim_pattern.<ns>.<path>}, as 1.20. */
        public String translationKey() {
            return "trim_pattern." + this.id.getNamespace() + "." + this.id.getPath();
        }

        /** @return the grayscale texture for the outer model ({@code leggings} false) or the leggings model */
        public ResourceLocation texture(boolean leggings) {
            return new ResourceLocation(this.assetId.getNamespace(),
                    "textures/trims/models/armor/" + this.assetId.getPath() + (leggings ? "_leggings" : "") + ".png");
        }
    }

    /** A trim material. */
    public static final class Material {

        public final ResourceLocation id;
        private Predicate<ItemStack> ingredient;
        private Supplier<List<ItemStack>> examples;
        /** Its palette: {@code <ns>:textures/trims/color_palettes/<path>.png}. */
        public ResourceLocation palette;
        /** The tooltip color, 0xRRGGBB. */
        public int color;
        private volatile List<Darker> darker = Collections.emptyList();

        Material(ResourceLocation id, @Nullable Predicate<ItemStack> ingredient, @Nullable Supplier<List<ItemStack>> examples,
                 ResourceLocation palette, int color) {
            this.id = id;
            this.ingredient = ingredient == null ? s -> false : ingredient;
            this.examples = examples == null ? Collections::emptyList : examples;
            this.palette = palette;
            this.color = color;
        }

        /**
         * 1.20's {@code override_armor_materials}: on armor of this material's own kind (iron trim on iron armor), the
         * trim is drawn with a darker palette so it shows.
         */
        public Material darkerOn(Predicate<ItemStack> armor, ResourceLocation palette) {
            synchronized (ArmorTrims.class) {
                keep(this);
                List<Darker> next = new ArrayList<Darker>(this.darker);
                next.add(new Darker(armor, palette));
                this.darker = next;
                PALETTES.put(palette.toString(), palette);
            }
            return this;
        }

        public boolean matches(ItemStack stack) {
            return !stack.isEmpty() && this.ingredient.test(stack);
        }

        public List<ItemStack> examples() {
            return this.examples.get();
        }

        /** {@code trim_material.<ns>.<path>}, as 1.20. */
        public String translationKey() {
            return "trim_material." + this.id.getNamespace() + "." + this.id.getPath();
        }

        /** @return the palette for a trim of this material on that armor */
        public ResourceLocation paletteFor(ItemStack armor) {
            for (Darker d : this.darker) {
                if (d.armor.test(armor)) {
                    return d.palette;
                }
            }
            return this.palette;
        }
    }

    /** Armor a material is drawn darker on ({@link Material#darkerOn}). */
    private static final class Darker {
        final Predicate<ItemStack> armor;
        final ResourceLocation palette;

        Darker(Predicate<ItemStack> armor, ResourceLocation palette) {
            this.armor = armor;
            this.palette = palette;
        }
    }

    /** A trim read from a stack: both parts known. */
    public static final class Trim {

        public final Pattern pattern;
        public final Material material;

        Trim(Pattern pattern, Material material) {
            this.pattern = pattern;
            this.material = material;
        }
    }

    private static final Map<String, Pattern> PATTERNS = new LinkedHashMap<String, Pattern>();
    private static final Map<String, Material> MATERIALS = new LinkedHashMap<String, Material>();
    /** Every palette in use, darker ones included, for the item atlas. */
    private static final Map<String, ResourceLocation> PALETTES = new LinkedHashMap<String, ResourceLocation>();
    private static final List<Predicate<ItemStack>> UNTRIMMABLE = new ArrayList<Predicate<ItemStack>>();
    private static final List<Predicate<Item>> ICONS = new ArrayList<Predicate<Item>>();

    private ArmorTrims() {
    }

    // ---------------------------------------------------------------------------------------------
    // Data packs
    // ---------------------------------------------------------------------------------------------

    /** What packs changed, to put back when the packs in force change: each object's own values, and what they added. */
    private static final Map<Pattern, Object[]> PATTERNS_BEFORE = new IdentityHashMap<Pattern, Object[]>();
    private static final Map<Material, Object[]> MATERIALS_BEFORE = new IdentityHashMap<Material, Object[]>();
    private static final List<Pattern> PACK_PATTERNS = new ArrayList<Pattern>();
    private static final List<Material> PACK_MATERIALS = new ArrayList<Material>();
    private static boolean packs;

    /** Takes back every data pack's change; until {@link #endPacks}, what is registered or overridden is a pack's. Since 1.9.0. */
    @SuppressWarnings("unchecked")
    public static synchronized void beginPacks() {
        for (Pattern p : PACK_PATTERNS) {
            if (PATTERNS.get(p.id.toString()) == p) {
                PATTERNS.remove(p.id.toString());
            }
            p.removed = true;
            SmithingTemplates.removeTrims(t -> t instanceof TemplateIngredient && ((TemplateIngredient) t).pattern == p);
        }
        PACK_PATTERNS.clear();
        for (Material m : PACK_MATERIALS) {
            if (MATERIALS.get(m.id.toString()) == m) {
                MATERIALS.remove(m.id.toString());
            }
        }
        PACK_MATERIALS.clear();
        for (Map.Entry<Pattern, Object[]> e : PATTERNS_BEFORE.entrySet()) {
            Pattern p = e.getKey();
            p.assetId = (ResourceLocation) e.getValue()[0];
            p.decal = (Boolean) e.getValue()[1];
            p.template = (Supplier<Item>) e.getValue()[2];
        }
        PATTERNS_BEFORE.clear();
        for (Map.Entry<Material, Object[]> e : MATERIALS_BEFORE.entrySet()) {
            Material m = e.getKey();
            m.palette = (ResourceLocation) e.getValue()[0];
            m.color = (Integer) e.getValue()[1];
            m.ingredient = (Predicate<ItemStack>) e.getValue()[2];
            m.examples = (Supplier<List<ItemStack>>) e.getValue()[3];
            m.darker = (List<Darker>) e.getValue()[4];
        }
        MATERIALS_BEFORE.clear();
        packs = true;
    }

    /** See {@link #beginPacks}. Since 1.9.0. */
    public static synchronized void endPacks() {
        packs = false;
    }

    private static void keep(Material m) {
        if (packs && !PACK_MATERIALS.contains(m) && !MATERIALS_BEFORE.containsKey(m)) {
            MATERIALS_BEFORE.put(m, new Object[] {m.palette, m.color, m.ingredient, m.examples, m.darker});
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Registration
    // ---------------------------------------------------------------------------------------------

    /**
     * A pattern and its template, which also becomes a trim recipe at the smithing table.
     *
     * @param template its smithing template (looked up when needed, so it may be registered later)
     * @param assetId  where its textures are (see {@link Pattern#assetId})
     */
    public static synchronized Pattern registerPattern(ResourceLocation id, Supplier<Item> template,
                                                       ResourceLocation assetId, boolean decal) {
        Pattern pattern = new Pattern(id, template, assetId, decal);
        PATTERNS.put(id.toString(), pattern);
        if (packs) {
            PACK_PATTERNS.add(pattern);
        }
        tweaksFrom(id.getNamespace());
        SmithingTemplates.addTrim(new TemplateIngredient(pattern), ArmorTrims::isTrimmable,
                (Predicate<ItemStack>) s -> material(s) != null, ArmorTrims::applyFromTable, id.getNamespace());
        return pattern;
    }

    /**
     * A material.
     *
     * @param ingredient what in the addition slot is this material; null for nothing (only items carrying the
     *                   {@link #PROVIDES_MATERIAL} component give it, as a 1.21.5+ data pack's new material)
     * @param examples   what a recipe viewer shows for it (null: nothing)
     * @param palette    its palette (see {@link Material#palette})
     * @param color      the tooltip color, 0xRRGGBB
     */
    public static synchronized Material registerMaterial(ResourceLocation id, @Nullable Predicate<ItemStack> ingredient,
                                                         @Nullable Supplier<List<ItemStack>> examples, ResourceLocation palette,
                                                         int color) {
        Material material = new Material(id, ingredient, examples, palette, color);
        MATERIALS.put(id.toString(), material);
        if (packs) {
            PACK_MATERIALS.add(material);
        }
        PALETTES.put(palette.toString(), palette);
        tweaksFrom(id.getNamespace());
        return material;
    }

    /**
     * A data pack's {@code trim_pattern} file over a registered pattern: its id (saved in armor's NBT) stays; what the
     * file gives replaces the rest.
     *
     * @param template null keeps the pattern's template
     * @since 1.9.0
     */
    public static synchronized void overridePattern(ResourceLocation id, ResourceLocation assetId, boolean decal,
                                                    @Nullable Supplier<Item> template) {
        Pattern p = PATTERNS.get(id.toString());
        if (p == null) {
            throw new IllegalArgumentException("no trim pattern " + id);
        }
        if (packs && !PACK_PATTERNS.contains(p) && !PATTERNS_BEFORE.containsKey(p)) {
            PATTERNS_BEFORE.put(p, new Object[] {p.assetId, p.decal, p.template});
        }
        p.assetId = assetId;
        p.decal = decal;
        if (template != null) {
            p.template = template;
        }
    }

    /**
     * A data pack's {@code trim_material} file over a registered material: its id stays; the palette and color are the
     * file's, and its ingredient when it names one.
     *
     * @param ingredient null keeps the material's ingredient (and examples)
     * @since 1.9.0
     */
    public static synchronized void overrideMaterial(ResourceLocation id, ResourceLocation palette, int color,
                                                     @Nullable Predicate<ItemStack> ingredient,
                                                     @Nullable Supplier<List<ItemStack>> examples) {
        Material m = MATERIALS.get(id.toString());
        if (m == null) {
            throw new IllegalArgumentException("no trim material " + id);
        }
        keep(m);
        m.palette = palette;
        m.color = color;
        PALETTES.put(palette.toString(), palette);
        if (ingredient != null) {
            m.ingredient = ingredient;
            if (examples != null) {
                m.examples = examples;
            }
        }
    }

    /**
     * Takes a pattern out (CraftTweaker's {@code mods.backport.ArmorTrims}): its template no longer trims, and armor
     * already trimmed with it shows no trim.
     *
     * @return false if no pattern had that id
     */
    public static synchronized boolean removePattern(ResourceLocation id) {
        Pattern pattern = PATTERNS.remove(id.toString());
        if (pattern == null) {
            return false;
        }
        pattern.removed = true;
        return true;
    }

    /**
     * Takes a material out: its item no longer trims, and armor already trimmed in it shows no trim.
     *
     * @return false if no material had that id
     */
    public static synchronized boolean removeMaterial(ResourceLocation id) {
        return MATERIALS.remove(id.toString()) != null;
    }

    /** Each mod with trims applies the scripts' trim changes; {@code /backporttweaks armortrims} lists them. */
    private static void tweaksFrom(String modid) {
        if (!Loader.isModLoaded(modid)) {
            return; // a script's own id
        }
        RecipeTweaks.register(RecipeTweaks.ARMOR_TRIMS,
                modid, args -> probe());
    }

    private static List<String> probe() {
        List<String> out = new ArrayList<String>();
        for (Pattern p : patterns()) {
            Item template = p.template();
            out.add("pattern " + p.id + " <- " + (template == null ? "?" : template.getRegistryName()));
        }
        for (Material m : materials()) {
            List<ItemStack> examples = m.examples();
            out.add("material " + m.id + " <- " + (examples.isEmpty() ? "?" : examples.get(0).getItem().getRegistryName())
                    + ", palette " + m.palette);
        }
        return out;
    }

    /** Armor that takes no trim (a mod's own setting, say). Everything that is {@link ItemArmor} does otherwise. */
    public static synchronized void excludeArmor(Predicate<ItemStack> armor) {
        UNTRIMMABLE.add(armor);
    }

    /**
     * Armor items whose icons are drawn in vanilla's shapes, so 1.20's item overlays fit them: vanilla's, every
     * netherite mod's (named {@code netherite}), and what mods add here (Update Aquatic's turtle shell, say). Other
     * armor takes trims and shows them worn, but its icon stays as it is, as a 1.20 mod's armor without trim models.
     */
    public static synchronized void drawOnIcon(Predicate<Item> items) {
        ICONS.add(items);
    }

    /** @return true if this armor item's icon shows its trim */
    public static synchronized boolean drawsOnIcon(Item item) {
        if (!(item instanceof ItemArmor) || item.getRegistryName() == null) {
            return false;
        }
        ResourceLocation name = item.getRegistryName();
        if ("minecraft".equals(name.getNamespace()) || name.getPath().contains("netherite")) {
            return true;
        }
        for (Predicate<Item> p : ICONS) {
            if (p.test(item)) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------
    // Lookup
    // ---------------------------------------------------------------------------------------------

    public static synchronized Collection<Pattern> patterns() {
        return Collections.unmodifiableCollection(new ArrayList<Pattern>(PATTERNS.values()));
    }

    public static synchronized Collection<Material> materials() {
        return Collections.unmodifiableCollection(new ArrayList<Material>(MATERIALS.values()));
    }

    /** Every palette a trim may be drawn in, darker ones included. */
    public static synchronized Collection<ResourceLocation> palettes() {
        return Collections.unmodifiableCollection(new ArrayList<ResourceLocation>(PALETTES.values()));
    }

    @Nullable
    public static synchronized Pattern pattern(ResourceLocation id) {
        return PATTERNS.get(id.toString());
    }

    @Nullable
    public static synchronized Material material(ResourceLocation id) {
        return MATERIALS.get(id.toString());
    }

    /** @return the pattern this template applies, or null */
    @Nullable
    public static synchronized Pattern patternForTemplate(ItemStack template) {
        if (template.isEmpty()) {
            return null;
        }
        for (Pattern p : PATTERNS.values()) {
            if (p.template() == template.getItem()) {
                return p;
            }
        }
        return null;
    }

    /**
     * @return the material this addition is, or null: the one its {@link #PROVIDES_MATERIAL} component names (as
     *         1.21.5+, where that component alone decides), else the one whose ingredient it is
     */
    @Nullable
    public static synchronized Material material(ItemStack addition) {
        if (addition.isEmpty()) {
            return null;
        }
        String provided = providedMaterial(addition);
        if (provided != null) {
            return materialById(provided);
        }
        return defaultMaterial(addition);
    }

    /** @return the material an item is without the component (1.21.5's default component on vanilla's items), or null */
    @Nullable
    public static synchronized Material defaultMaterial(ItemStack stack) {
        for (Material m : MATERIALS.values()) {
            if (m.matches(stack)) {
                return m;
            }
        }
        return null;
    }

    /**
     * @return the material id the stack's {@link #PROVIDES_MATERIAL} component names ({@code minecraft:} added), or
     *         null when it has none or holds an inline material (1.21.5's direct form, which no registry here holds)
     * @since 1.9.0
     */
    @Nullable
    public static String providedMaterial(ItemStack stack) {
        NBTTagCompound tag = stack.isEmpty() ? null : stack.getTagCompound();
        if (tag == null || !tag.hasKey(COMPONENT_BAG, Constants.NBT.TAG_COMPOUND)) {
            return null;
        }
        NBTTagCompound bag = tag.getCompoundTag(COMPONENT_BAG);
        if (!bag.hasKey(PROVIDES_MATERIAL, Constants.NBT.TAG_STRING)) {
            return null;
        }
        String id = bag.getString(PROVIDES_MATERIAL).trim().toLowerCase(Locale.ROOT);
        return id.isEmpty() ? null : ResourceIds.full(id);
    }

    /**
     * @return the material registered under this id, or for a vanilla id ({@code minecraft:iron}) the family's own
     *         material of that name, whatever namespace it registered under
     * @since 1.9.0
     */
    @Nullable
    public static synchronized Material materialById(String id) {
        Material m = MATERIALS.get(id);
        if (m != null || !id.startsWith("minecraft:")) {
            return m;
        }
        String path = id.substring("minecraft:".length());
        for (Material q : MATERIALS.values()) {
            if (q.id.getPath().equals(path)) {
                return q;
            }
        }
        return null;
    }

    /**
     * Trims on other mods' armor beyond what 1.20 shows (icons not in vanilla's shapes, armor models of their own).
     * <ul>
     * <li>{@link #OFF}: as 1.20: such armor takes a trim but does not show it.</li>
     * <li>{@link #CHECKED}: only the armor reviewed by eye ({@code assets/backportcore/armor_trim_icons.json}, with
     * {@code armor_trim_models.json} for its models).</li>
     * <li>{@link #ALL}: also every other mod's armor, fitted automatically (icons whose outline matches vanilla's, the
     * body parts' own boxes of a model).</li>
     * </ul>
     */
    public enum ModdedArmor {
        OFF, CHECKED, ALL
    }

    @Nullable
    private static Supplier<ModdedArmor> moddedArmorSetting;

    /**
     * Where the {@link ModdedArmor} mode comes from: a backport's own setting (Trails &amp; Tales Backport's). Asked each
     * time armor is drawn, so a changed setting shows at once. Without one, {@link ModdedArmor#CHECKED}.
     */
    public static synchronized void moddedArmorSetting(Supplier<ModdedArmor> setting) {
        moddedArmorSetting = setting;
    }

    /** @return the current {@link ModdedArmor} mode */
    public static ModdedArmor moddedArmor() {
        Supplier<ModdedArmor> s = moddedArmorSetting;
        ModdedArmor m = null;
        if (s != null) {
            try {
                m = s.get();
            } catch (RuntimeException e) {
                m = null;
            }
        }
        return m == null ? ModdedArmor.CHECKED : m;
    }

    private static Set<String> untrimmable;

    /**
     * The items Backport Core's {@code assets/backportcore/armor_trim_icons.json} marks {@code "untrimmable"}: wearables
     * that are no armor to look at. Read from Core's own jar, so the server and the client agree.
     */
    private static synchronized Set<String> untrimmable() {
        if (untrimmable == null) {
            Set<String> out = new HashSet<String>();
            try (InputStream in = ArmorTrims.class.getResourceAsStream("/assets/backportcore/armor_trim_icons.json")) {
                if (in != null) {
                    JsonObject root = new JsonParser()
                            .parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                    for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                        if (e.getValue().isJsonPrimitive() && "untrimmable".equals(e.getValue().getAsString())) {
                            out.add(e.getKey());
                        }
                    }
                }
            } catch (Exception e) {
                BackportCore.LOGGER.warn("Armor trims: cannot read the untrimmable list", e);
            }
            untrimmable = out;
        }
        return untrimmable;
    }

    /** @return true if this stack can take a trim: any armor piece (1.20's {@code trimmable_armor}), less exclusions */
    public static synchronized boolean isTrimmable(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ItemArmor)) {
            return false;
        }
        ItemArmor armor = (ItemArmor) stack.getItem();
        if (armor.getRegistryName() != null && untrimmable().contains(armor.getRegistryName().toString())) {
            // Hats, crowns, glasses and the like from other mods, listed by eye (armor_trim_icons.json).
            return false;
        }
        if (armor.damageReduceAmount <= 0 && armor.toughness <= 0.0F) {
            // Wearables that are no armor (hats, crowns, glasses, a lifebelt): 1.20's trimmable_armor lists armor only.
            return false;
        }
        for (Predicate<ItemStack> p : UNTRIMMABLE) {
            if (p.test(stack)) {
                return false;
            }
        }
        return true;
    }

    /** @return the stack's trim, or null when it has none or either part is not registered in this game */
    @Nullable
    public static Trim get(ItemStack stack) {
        Trim trim = carried(stack);
        return trim == null || !isTrimmable(stack) ? null : trim;
    }

    /** @return the trim the stack carries, whatever the item: one worn by {@code equippable} shows it too. Since 1.9.0. */
    @Nullable
    public static Trim carried(ItemStack stack) {
        NBTTagCompound tag = stack.isEmpty() ? null : stack.getTagCompound();
        if (tag == null || !tag.hasKey(TAG, Constants.NBT.TAG_COMPOUND)) {
            return null;
        }
        NBTTagCompound trim = tag.getCompoundTag(TAG);
        Pattern pattern;
        Material material;
        synchronized (ArmorTrims.class) {
            pattern = PATTERNS.get(trim.getString(PATTERN));
            material = MATERIALS.get(trim.getString(MATERIAL));
        }
        return pattern == null || material == null ? null : new Trim(pattern, material);
    }

    /** @return a copy of {@code armor}, one item, with this trim */
    public static ItemStack apply(ItemStack armor, Pattern pattern, Material material) {
        ItemStack out = armor.copy();
        out.setCount(1);
        NBTTagCompound trim = new NBTTagCompound();
        trim.setString(PATTERN, pattern.id.toString());
        trim.setString(MATERIAL, material.id.toString());
        if (!out.hasTagCompound()) {
            out.setTagCompound(new NBTTagCompound());
        }
        out.getTagCompound().setTag(TAG, trim);
        return out;
    }

    /**
     * 1.20's {@code SmithingTrimRecipe.assemble}: the base with the template's pattern in the addition's material;
     * nothing if the base already has exactly that trim.
     */
    static ItemStack applyFromTable(ItemStack template, ItemStack base, ItemStack addition) {
        Pattern pattern = patternForTemplate(template);
        Material material = material(addition);
        if (pattern == null || material == null || !isTrimmable(base)) {
            return ItemStack.EMPTY;
        }
        Trim now = get(base);
        if (now != null && now.pattern == pattern && now.material == material) {
            return ItemStack.EMPTY;
        }
        return apply(base, pattern, material);
    }

    /** @return true if the stack's tooltip shows its trim (1.20's hide flag 128 is clear) */
    public static boolean showsInTooltip(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag == null || !tag.hasKey("HideFlags", Constants.NBT.TAG_ANY_NUMERIC)
                || (tag.getInteger("HideFlags") & HIDE_UPGRADES) == 0;
    }

    /** One pattern's template, as an ingredient that finds the item when asked. */
    private static final class TemplateIngredient extends Ingredient {

        private final Pattern pattern;

        TemplateIngredient(Pattern pattern) {
            super(0);
            this.pattern = pattern;
        }

        @Override
        public boolean apply(@Nullable ItemStack stack) {
            return stack != null && !stack.isEmpty() && !this.pattern.removed && this.pattern.template() == stack.getItem();
        }

        @Override
        public ItemStack[] getMatchingStacks() {
            Item item = this.pattern.removed ? null : this.pattern.template();
            return item == null ? new ItemStack[0] : new ItemStack[] {new ItemStack(item)};
        }

        @Override
        public boolean isSimple() {
            return false;
        }
    }
}
