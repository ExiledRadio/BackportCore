package com.exiledradio.backportcore.advancement;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.catalog.Catalog;
import com.exiledradio.backportcore.catalog.Entry;
import com.exiledradio.backportcore.datapack.PackFiles;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.codec.DecodeException;
import com.exiledradio.backportcore.datapack.component.Components;
import com.exiledradio.backportcore.locate.BiomeLocate;
import com.exiledradio.backportcore.locate.StructureLocate;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.exiledradio.backportcore.predicate.ModernPredicates;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.tag.EntityTypeTag;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.host.PackDimension;
import com.exiledradio.backportcore.worldgen.pack.host.PackWorlds;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementManager;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionType;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.advancements.critereon.ItemPredicates;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Data packs' advancements ({@code data/<ns>/advancement/}, 1.13-1.20's {@code advancements/}), in every format from
 * 1.13 to 26.x, turned into 1.12.2's advancement JSON and loaded with 1.12.2's own (patch P143, on each load and
 * {@code /reload}, so a world's packs count). A pack's advancement replaces 1.12.2's or a mod's of the same id.
 *
 * <p>Item predicates keep today's meaning: they become {@code backportcore:modern} predicates read by
 * {@link ModernLoot#itemMatches} (ids as the pack's release names them, tags, count, durability, nbt, potion,
 * enchantments). Entities, blocks, biomes, structures, dimensions, potions, effects and recipes are read as the
 * pack names them. A criterion 1.12.2's own trigger cannot test (a biome tag, a player predicate) goes to Core's
 * {@link ModernTrigger} when that tests its trigger; else it becomes {@code minecraft:impossible}, never easier. The
 * notes say which.
 * Reward functions are not run (functions come with the command engine).
 *
 * @since 1.9.0
 */
public final class PackAdvancements {

    private static final String[] FOLDERS = {"advancement", "advancements"};

    /** For the report and the self-test. */
    private static volatile int loaded;
    private static volatile int replaced;
    /** Per advancement id: what was left out or made impossible. */
    public static final Map<String, List<String>> NOTES = Collections.synchronizedMap(new TreeMap<String, List<String>>());
    public static final List<String> SKIPPED = Collections.synchronizedList(new ArrayList<String>());

    private PackAdvancements() {
    }

    /** Registers {@code backportcore:modern} item predicates; in pre-init. */
    public static void preInit() {
        ItemPredicates.register(new ResourceLocation("backportcore", "modern"), ModernItemPredicate::read);
        ModernTrigger.register();
        ModernTriggers.register();
    }

    /**
     * Patch P143: 1.12.2's advancements, mods' and the world's, as 1.12.2 is about to load them. Each data pack
     * advancement is put in, replacing the one of the same id.
     */
    public static Map<ResourceLocation, Advancement.Builder> apply(Map<ResourceLocation, Advancement.Builder> map) {
        try {
            add(map);
        } catch (RuntimeException | LinkageError e) {
            BackportCore.LOGGER.error("Could not load data pack advancements.", e);
        }
        OffAdvancements.finish(map);
        return map;
    }

    /**
     * Each pack advancement's reward function (today's id), which Core's command engine runs as the player when the
     * advancement is done ({@code mcfunction.ModernFunctions}). Since 1.9.0.
     */
    public static final Map<ResourceLocation, ResourceLocation> REWARD_FUNCTIONS = new ConcurrentHashMap<ResourceLocation, ResourceLocation>();

    private static void add(Map<ResourceLocation, Advancement.Builder> map) {
        REWARD_FUNCTIONS.clear();
        loaded = 0;
        replaced = 0;
        NOTES.clear();
        SKIPPED.clear();
        if (!PackRepository.active()) {
            return;
        }
        Map<ResourceLocation, PackFiles.Found> found = PackFiles.all(FOLDERS);
        Map<ResourceLocation, JsonElement> jsons = new HashMap<ResourceLocation, JsonElement>();
        for (Map.Entry<ResourceLocation, PackFiles.Found> e : found.entrySet()) {
            jsons.put(e.getKey(), e.getValue().json);
        }
        Map<String, ResourceLocation> renamed = renamed(map.keySet(), jsons);
        Map<ResourceLocation, ResourceLocation> parents = new HashMap<ResourceLocation, ResourceLocation>();
        for (Map.Entry<ResourceLocation, PackFiles.Found> e : found.entrySet()) {
            ResourceLocation id = e.getKey();
            if (renamed.containsKey(id.toString())) {
                id = renamed.get(id.toString());
            }
            PackFiles.Found f = e.getValue();
            if (!f.json.isJsonObject()) {
                SKIPPED.add(id + ": not a JSON object");
                continue;
            }
            List<String> notes = new ArrayList<String>();
            try {
                JsonObject legacy = convert(f.json.getAsJsonObject(), f.format, notes);
                if (legacy.has("parent") && legacy.get("parent").isJsonPrimitive()) {
                    ResourceLocation to = renamed.get(ResourceIds.full(legacy.get("parent").getAsString()));
                    if (to != null) {
                        legacy.addProperty("parent", to.toString());
                    }
                }
                Advancement.Builder b = AdvancementManager.GSON.fromJson(legacy, Advancement.Builder.class);
                if (legacy.has("parent") && legacy.get("parent").isJsonPrimitive()) {
                    parents.put(id, ResourceIds.of(legacy.get("parent").getAsString()));
                }
                if (map.put(id, b) != null) {
                    replaced++;
                }
                JsonObject modern = f.json.getAsJsonObject();
                if (modern.has("rewards") && modern.get("rewards").isJsonObject()
                        && modern.getAsJsonObject("rewards").has("function")) {
                    String fn = modern.getAsJsonObject("rewards").get("function").getAsString();
                    REWARD_FUNCTIONS.put(id, ResourceIds.of(fn));
                }
                loaded++;
            } catch (JsonParseException | IllegalArgumentException | Unread ex) {
                SKIPPED.add(id + ": " + ex.getMessage());
                BackportCore.LOGGER.warn("Data pack advancement {} ({}) does not load: {}", id, f.path, ex.getMessage());
            }
            if (!notes.isEmpty()) {
                NOTES.put(id.toString(), notes);
                BackportCore.LOGGER.debug("Data pack advancement {}: {}", id, notes);
            }
        }
        List<ResourceLocation> orphans = orphans(map.keySet(), parents);
        if (!orphans.isEmpty()) {
            for (ResourceLocation id : orphans) {
                map.remove(id);
                REWARD_FUNCTIONS.remove(id);
                loaded--;
            }
            VANILLA_LOG.error("Couldn't load advancements: {}", orphans);
        }
        if (loaded + SKIPPED.size() > 0) {
            BackportCore.LOGGER.info("Data pack advancements: {} loaded ({} in place of 1.12.2's or a mod's), {} with tests 1.12.2 cannot make, {} skipped.",
                    loaded, replaced, NOTES.size(), SKIPPED.size());
        }
    }

    private static final Logger VANILLA_LOG = LogManager.getLogger("minecraft/AdvancementTree");

    /**
     * Pack advancements whose parent is missing, or is itself one of these, sorted. Today's game drops them all and
     * logs one {@code Couldn't load advancements: [ids]} line ({@code AdvancementTree.addAll}); 1.12.2 would log one
     * line per advancement instead. Since 1.9.0.
     */
    public static List<ResourceLocation> orphans(Collection<ResourceLocation> known, Map<ResourceLocation, ResourceLocation> parents) {
        Set<ResourceLocation> out = new TreeSet<ResourceLocation>();
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Map.Entry<ResourceLocation, ResourceLocation> e : parents.entrySet()) {
                if (!out.contains(e.getKey()) && (!known.contains(e.getValue()) || out.contains(e.getValue()))) {
                    out.add(e.getKey());
                    changed = true;
                }
            }
        }
        return new ArrayList<ResourceLocation>(out);
    }

    /**
     * Vanilla advancement ids the family registers under its own namespace ({@code minecraft:nether/find_bastion} is
     * {@code netherupdatebackport:nether/find_bastion}): a pack's advancement or parent of that id means that one.
     * Only a {@code minecraft} id that neither 1.12.2 nor a pack has, and that exactly one other namespace has.
     */
    public static Map<String, ResourceLocation> renamed(Collection<ResourceLocation> known, Map<ResourceLocation, JsonElement> packs) {
        Map<String, List<ResourceLocation>> byPath = new HashMap<String, List<ResourceLocation>>();
        for (ResourceLocation id : known) {
            if (!"minecraft".equals(id.getNamespace())) {
                byPath.computeIfAbsent(id.getPath(), k -> new ArrayList<ResourceLocation>()).add(id);
            }
        }
        Set<String> wanted = new HashSet<String>();
        for (Map.Entry<ResourceLocation, JsonElement> e : packs.entrySet()) {
            wanted.add(e.getKey().toString());
            JsonElement j = e.getValue();
            if (j.isJsonObject() && j.getAsJsonObject().has("parent") && j.getAsJsonObject().get("parent").isJsonPrimitive()) {
                wanted.add(ResourceIds.full(j.getAsJsonObject().get("parent").getAsString()));
            }
        }
        Map<String, ResourceLocation> out = new HashMap<String, ResourceLocation>();
        for (String id : wanted) {
            if (!id.startsWith("minecraft:")) {
                continue;
            }
            ResourceLocation rl = new ResourceLocation("minecraft", id.substring("minecraft:".length()));
            List<ResourceLocation> others = byPath.get(rl.getPath());
            if (!known.contains(rl) && others != null && others.size() == 1) {
                out.put(id, others.get(0));
            }
        }
        return out;
    }

    /** A test 1.12.2 cannot make: the criterion holding it becomes impossible. */
    static final class Unread extends RuntimeException {
        Unread(String why) {
            super(why, null, false, false);
        }
    }

    // ---- the advancement

    /** @return 1.12.2's JSON for an advancement of this format; notes get what was left out */
    public static JsonObject convert(JsonObject modern, @Nullable PackFormat format, List<String> notes) {
        JsonObject out = new JsonObject();
        if (modern.has("parent")) {
            out.add("parent", modern.get("parent"));
        }
        if (modern.has("display") && modern.get("display").isJsonObject()) {
            out.add("display", display(modern.getAsJsonObject("display"), format, notes));
        }
        JsonObject criteria = new JsonObject();
        if (modern.has("criteria") && modern.get("criteria").isJsonObject()) {
            for (Map.Entry<String, JsonElement> c : modern.getAsJsonObject("criteria").entrySet()) {
                criteria.add(c.getKey(), criterion(c.getKey(), c.getValue().getAsJsonObject(), format, notes));
            }
        }
        out.add("criteria", criteria);
        if (modern.has("requirements")) {
            out.add("requirements", modern.get("requirements"));
        }
        if (modern.has("rewards") && modern.get("rewards").isJsonObject()) {
            out.add("rewards", rewards(modern.getAsJsonObject("rewards"), notes));
        }
        return out;
    }

    private static JsonObject display(JsonObject d, @Nullable PackFormat format, List<String> notes) {
        JsonObject out = new JsonObject();
        for (String key : new String[] {"title", "description", "frame", "show_toast", "announce_to_chat", "hidden"}) {
            if (d.has(key)) {
                // 1.12.2's reader knows neither fallbacks nor today's styles.
                boolean text = "title".equals(key) || "description".equals(key);
                out.add(key, text ? new JsonParser().parse(Texts.toJson(
                        Texts.build(d.get(key)))) : d.get(key));
            }
        }
        if (d.has("background")) {
            // 1.20.5 names a texture without textures/ and .png: minecraft:gui/advancements/backgrounds/adventure
            ResourceLocation bg = new ResourceLocation(d.get("background").getAsString());
            String path = bg.getPath();
            if (!path.startsWith("textures/")) {
                path = "textures/" + path;
            }
            if (!path.endsWith(".png")) {
                path = path + ".png";
            }
            out.addProperty("background", bg.getNamespace() + ":" + path);
        }
        JsonObject icon = d.has("icon") && d.get("icon").isJsonObject() ? d.getAsJsonObject("icon") : new JsonObject();
        String item = ModernLoot.string(icon, "id", ModernLoot.string(icon, "item", "minecraft:barrier"));
        // Any version's stack: 1.13-1.20.4's nbt and 1.20.5's components through the components codec.
        ItemStack stack = icon.has("id") || icon.has("item") ? Components.stack(icon, format) : ItemStack.EMPTY;
        if (stack.isEmpty()) {
            notes.add("icon " + item + " is not here: a barrier instead");
            stack = new ItemStack(Blocks.BARRIER);
        }
        JsonObject legacyIcon = new JsonObject();
        legacyIcon.addProperty("item", String.valueOf(stack.getItem().getRegistryName()));
        legacyIcon.addProperty("data", stack.getMetadata());
        if (stack.hasTagCompound()) {
            legacyIcon.addProperty("nbt", stack.getTagCompound().toString());
        }
        out.add("icon", legacyIcon);
        return out;
    }

    private static JsonObject rewards(JsonObject r, List<String> notes) {
        JsonObject out = new JsonObject();
        if (r.has("experience")) {
            out.add("experience", r.get("experience"));
        }
        if (r.has("loot")) {
            out.add("loot", r.get("loot"));
        }
        if (r.has("recipes")) {
            JsonArray recipes = new JsonArray();
            for (JsonElement e : r.getAsJsonArray("recipes")) {
                if (CraftingManager.getRecipe(new ResourceLocation(e.getAsString())) != null) {
                    recipes.add(e);
                } else {
                    notes.add("reward recipe " + e.getAsString() + " is not here");
                }
            }
            out.add("recipes", recipes);
        }
        if (r.has("function")) {
            if (!CoreConfig.dataPacks.functions) {
                notes.add("reward function " + r.get("function").getAsString() + " is not run (dataPacks.functions is off)");
            }
        }
        return out;
    }

    // ---- criteria

    private static final Map<String, Map<String, Kind>> TRIGGERS = new HashMap<String, Map<String, Kind>>();

    /** How a condition's value is read. */
    private enum Kind { SAME, ITEM, ITEMS, ENTITY, LOCATION, DAMAGE, DAMAGE_SOURCE, DIMENSION, BLOCK, STATE, POTION, RECIPE, EFFECTS }

    private static void trigger(String name, Object... keys) {
        Map<String, Kind> m = new HashMap<String, Kind>();
        for (int i = 0; i < keys.length; i += 2) {
            m.put((String) keys[i], (Kind) keys[i + 1]);
        }
        TRIGGERS.put("minecraft:" + name, m);
    }

    static {
        trigger("impossible");
        trigger("tick");
        trigger("inventory_changed", "items", Kind.ITEMS, "slots", Kind.SAME);
        trigger("recipe_unlocked", "recipe", Kind.RECIPE);
        trigger("consume_item", "item", Kind.ITEM);
        trigger("used_totem", "item", Kind.ITEM);
        trigger("enchanted_item", "item", Kind.ITEM, "levels", Kind.SAME);
        trigger("item_durability_changed", "item", Kind.ITEM, "durability", Kind.SAME, "delta", Kind.SAME);
        trigger("villager_trade", "item", Kind.ITEM, "villager", Kind.ENTITY);
        trigger("placed_block", "block", Kind.BLOCK, "state", Kind.STATE, "location", Kind.LOCATION, "item", Kind.ITEM);
        trigger("enter_block", "block", Kind.BLOCK, "blocks", Kind.BLOCK, "state", Kind.STATE);
        trigger("player_killed_entity", "entity", Kind.ENTITY, "killing_blow", Kind.DAMAGE_SOURCE);
        trigger("entity_killed_player", "entity", Kind.ENTITY, "killing_blow", Kind.DAMAGE_SOURCE);
        trigger("player_hurt_entity", "entity", Kind.ENTITY, "damage", Kind.DAMAGE);
        trigger("entity_hurt_player", "damage", Kind.DAMAGE);
        trigger("bred_animals", "parent", Kind.ENTITY, "partner", Kind.ENTITY, "child", Kind.ENTITY);
        trigger("summoned_entity", "entity", Kind.ENTITY);
        trigger("tame_animal", "entity", Kind.ENTITY);
        trigger("cured_zombie_villager", "villager", Kind.ENTITY, "zombie", Kind.ENTITY);
        trigger("brewed_potion", "potion", Kind.POTION);
        trigger("construct_beacon", "level", Kind.SAME);
        trigger("used_ender_eye", "distance", Kind.SAME);
        trigger("levitation", "distance", Kind.SAME, "duration", Kind.SAME);
        trigger("changed_dimension", "from", Kind.DIMENSION, "to", Kind.DIMENSION);
        trigger("nether_travel", "entered", Kind.LOCATION, "exited", Kind.LOCATION, "distance", Kind.SAME);
        trigger("effects_changed", "effects", Kind.EFFECTS);
        trigger("location");
        trigger("slept_in_bed");
    }

    private static JsonObject criterion(String name, JsonObject c, @Nullable PackFormat format, List<String> notes) {
        String trigger = ResourceIds.full(ModernLoot.string(c, "trigger", ""));
        JsonObject conditions = singleConditions(c.has("conditions") && c.get("conditions").isJsonObject() ? c.getAsJsonObject("conditions")
                : new JsonObject());
        try {
            JsonObject out = new JsonObject();
            out.addProperty("trigger", trigger);
            out.add("conditions", conditions(trigger, conditions, format));
            return out;
        } catch (Unread | IllegalArgumentException | IllegalStateException | ClassCastException | UnsupportedOperationException e) {
            JsonObject out = new JsonObject();
            if (ModernTrigger.HANDLED.contains(trigger)) {
                // Core tests today's conditions itself.
                notes.add("criterion " + name + " (" + trigger + ") is tested by Core: " + e.getMessage());
                out.addProperty("trigger", ModernTrigger.ID.toString());
                JsonObject modern = new JsonObject();
                modern.addProperty("trigger", trigger);
                modern.add("conditions", conditions);
                if (format != null) {
                    JsonArray f = new JsonArray();
                    f.add(format.major);
                    f.add(format.minor);
                    modern.add("format", f);
                }
                out.add("conditions", modern);
                return out;
            }
            notes.add("criterion " + name + " (" + trigger + ") is impossible: " + e.getMessage());
            out.addProperty("trigger", "minecraft:impossible");
            return out;
        }
    }

    private static final Set<String> CONDITIONS = new HashSet<String>(Arrays.asList("entity_properties",
            "all_of", "any_of", "alternative", "inverted", "reference", "random_chance", "location_check", "entity_scores",
            "damage_source_properties", "weather_check", "time_check", "value_check"));

    /**
     * An entity test given as one loot condition object ({@code {"type": "minecraft:entity_properties", ...}}, as
     * Blaze and Cave's packs write it) is read as the list of conditions it stands for.
     */
    static JsonObject singleConditions(JsonObject c) {
        JsonObject out = new JsonObject();
        for (Map.Entry<String, JsonElement> e : c.entrySet()) {
            JsonElement v = e.getValue();
            if (v.isJsonObject()) {
                JsonObject o = v.getAsJsonObject();
                String type = ModernLoot.name(ModernLoot.string(o, "condition", ModernLoot.string(o, "type", "")));
                if (CONDITIONS.contains(type) && (o.has("condition") || o.has("predicate") || o.has("entity") || o.has("terms") || o.has("term"))) {
                    JsonArray list = new JsonArray();
                    list.add(o);
                    v = list;
                }
            }
            out.add(e.getKey(), v);
        }
        return out;
    }

    private static JsonObject conditions(String trigger, JsonObject c, @Nullable PackFormat format) {
        Map<String, Kind> keys = TRIGGERS.get(trigger);
        if (keys == null) {
            if (CriteriaTriggers.get(new ResourceLocation(trigger)) == null) {
                throw new Unread("1.12.2 has no trigger " + trigger);
            }
            // A mod's own trigger: its conditions as they are, item predicates read as today's.
            return passThrough(c, format);
        }
        JsonObject out = new JsonObject();
        JsonElement player = c.get("player");
        boolean position = "minecraft:location".equals(trigger) || "minecraft:slept_in_bed".equals(trigger);
        if (position) {
            // 1.12.2 reads the whole conditions object as one location; 1.16 on put it under the player.
            JsonObject where = new JsonObject();
            for (String k : new String[] {"position", "biome", "feature", "dimension"}) {
                if (c.has(k)) {
                    where.add(k, c.get(k));
                }
            }
            if (c.has("location")) {
                where = c.getAsJsonObject("location");
            }
            if (player != null && !player.isJsonNull()) {
                JsonObject p = entityObject(player);
                for (Map.Entry<String, JsonElement> e : p.entrySet()) {
                    if (!"location".equals(e.getKey())) {
                        throw new Unread("player test " + e.getKey());
                    }
                }
                if (p.has("location")) {
                    where = p.getAsJsonObject("location");
                }
            }
            return location(where);
        }
        for (Map.Entry<String, JsonElement> e : c.entrySet()) {
            String key = e.getKey();
            if ("player".equals(key)) {
                if (!entityObject(e.getValue()).entrySet().isEmpty()) {
                    throw new Unread("player test");
                }
                continue;
            }
            Kind kind = keys.get(key);
            if (kind == null) {
                throw new Unread("test " + key);
            }
            if (kind == Kind.STATE) {
                // Today's block properties are not 1.12.2's; the variant comes from the block's own id.
                if (!e.getValue().getAsJsonObject().entrySet().isEmpty()) {
                    throw new Unread("block state test");
                }
                continue;
            }
            if (kind == Kind.BLOCK) {
                IBlockState s = block(one(e.getValue(), "block"), format);
                out.addProperty("block", String.valueOf(s.getBlock().getRegistryName()));
                JsonObject state = variant(s);
                if (state.size() > 0) {
                    out.add("state", state);
                }
                continue;
            }
            out.add(key, value(kind, e.getValue(), format));
        }
        return out;
    }

    private static JsonElement value(Kind kind, JsonElement v, @Nullable PackFormat format) {
        switch (kind) {
            case SAME:
                return v;
            case ITEM:
                return item(v, format);
            case ITEMS: {
                JsonArray out = new JsonArray();
                for (JsonElement e : v.getAsJsonArray()) {
                    out.add(item(e, format));
                }
                return out;
            }
            case ENTITY:
                return entity(v, format);
            case LOCATION:
                if (v.isJsonArray()) {
                    throw new Unread("a location as loot conditions");
                }
                return location(v.getAsJsonObject());
            case DAMAGE:
                return damage(v.getAsJsonObject(), format);
            case DAMAGE_SOURCE:
                return damageSource(v.getAsJsonObject(), format);
            case DIMENSION:
                return new JsonPrimitive(dimension(v.getAsString()));
            case POTION:
                // {"potions": id or [id]}, as some packs write it
                return new JsonPrimitive(potion(one(v.isJsonObject() && v.getAsJsonObject().has("potions") ? v.getAsJsonObject().get("potions") : v,
                        "potion")));
            case RECIPE: {
                ResourceLocation id = new ResourceLocation(v.getAsString());
                if (CraftingManager.getRecipe(id) == null) {
                    throw new Unread("no recipe " + id);
                }
                return v;
            }
            case EFFECTS: {
                JsonObject out = new JsonObject();
                for (Map.Entry<String, JsonElement> e : v.getAsJsonObject().entrySet()) {
                    if (Potion.getPotionFromResourceLocation(ResourceIds.full(e.getKey())) == null) {
                        throw new Unread("no effect " + e.getKey());
                    }
                    out.add(ResourceIds.full(e.getKey()), e.getValue());
                }
                return out;
            }
            default:
                throw new Unread(kind.toString());
        }
    }

    /** A mod trigger's conditions: {@code item}/{@code items} read as today's, the rest as written. */
    private static JsonObject passThrough(JsonObject c, @Nullable PackFormat format) {
        JsonObject out = new JsonObject();
        for (Map.Entry<String, JsonElement> e : c.entrySet()) {
            if ("item".equals(e.getKey()) && e.getValue().isJsonObject()) {
                out.add("item", item(e.getValue(), format));
            } else if ("items".equals(e.getKey()) && e.getValue().isJsonArray()) {
                out.add("items", value(Kind.ITEMS, e.getValue(), format));
            } else if (!"player".equals(e.getKey())) {
                out.add(e.getKey(), e.getValue());
            }
        }
        return out;
    }

    // ---- predicates

    private static JsonObject item(JsonElement v, @Nullable PackFormat format) {
        JsonObject out = new JsonObject();
        out.addProperty("type", "backportcore:modern");
        out.add("predicate", v.isJsonObject() ? v : new JsonObject());
        if (format != null) {
            JsonArray f = new JsonArray();
            f.add(format.major);
            f.add(format.minor);
            out.add("format", f);
        }
        return out;
    }

    /**
     * An entity predicate as an object: 1.20's list of loot conditions holds only {@code entity_properties} of
     * {@code this}, whose predicates merge.
     */
    private static JsonObject entityObject(JsonElement v) {
        if (v.isJsonObject()) {
            return v.getAsJsonObject();
        }
        JsonObject merged = new JsonObject();
        for (JsonElement e : v.getAsJsonArray()) {
            JsonObject c = e.getAsJsonObject();
            String type = ModernLoot.name(ModernLoot.string(c, "condition", ModernLoot.string(c, "type", "")));
            if (!"entity_properties".equals(type) || !"this".equals(ModernLoot.string(c, "entity", "this"))) {
                throw new Unread("entity condition " + type);
            }
            if (c.has("predicate")) {
                for (Map.Entry<String, JsonElement> p : c.getAsJsonObject("predicate").entrySet()) {
                    if (merged.has(p.getKey())) {
                        throw new Unread("two entity tests of " + p.getKey());
                    }
                    merged.add(p.getKey(), p.getValue());
                }
            }
        }
        return merged;
    }

    private static JsonObject entity(JsonElement v, @Nullable PackFormat format) {
        JsonObject out = new JsonObject();
        for (Map.Entry<String, JsonElement> e : entityObject(v).entrySet()) {
            switch (e.getKey()) {
                case "type":
                case "entity_type": {
                    JsonElement t = e.getValue();
                    if (t.isJsonArray() && t.getAsJsonArray().size() == 1) {
                        t = t.getAsJsonArray().get(0);
                    }
                    String id = t.getAsString();
                    if (id.startsWith("#") || id.startsWith("!")) {
                        throw new Unread("entity type " + id);
                    }
                    EntityEntry found = EntityTypeTag.legacy(id);
                    if (found == null || found.getRegistryName() == null) {
                        throw new Unread("no entity " + id);
                    }
                    out.addProperty("type", found.getRegistryName().toString());
                    break;
                }
                case "distance":
                    out.add(e.getKey(), e.getValue());
                    break;
                case "nbt":
                    // Tested on today's view of the entity (VillagerData, int-array UUIDs), which 1.12.2's own test is not.
                    throw new Unread("nbt on today's view");
                case "location":
                    out.add("location", location(e.getValue().getAsJsonObject()));
                    break;
                case "effects":
                    out.add("effects", value(Kind.EFFECTS, e.getValue(), format));
                    break;
                default:
                    throw new Unread("entity test " + e.getKey());
            }
        }
        return out;
    }

    private static JsonObject location(JsonObject v) {
        JsonObject out = new JsonObject();
        for (Map.Entry<String, JsonElement> e : v.entrySet()) {
            switch (e.getKey()) {
                case "position":
                    out.add("position", e.getValue());
                    break;
                case "biome":
                case "biomes":
                    out.addProperty("biome", biome(one(e.getValue(), "biome")));
                    break;
                case "feature":
                case "structure":
                case "structures":
                    out.addProperty("feature", structure(one(e.getValue(), "structure")));
                    break;
                case "dimension":
                    out.addProperty("dimension", dimension(e.getValue().getAsString()));
                    break;
                default:
                    throw new Unread("location test " + e.getKey());
            }
        }
        return out;
    }

    /** 1.12.2's location tests one biome or structure: a list of one, not a tag. */
    private static String one(JsonElement v, String what) {
        if (v.isJsonArray()) {
            if (v.getAsJsonArray().size() != 1) {
                throw new Unread("a list of " + what + "s");
            }
            v = v.getAsJsonArray().get(0);
        }
        String id = v.getAsString();
        if (id.startsWith("#")) {
            throw new Unread(what + " tag " + id);
        }
        return id;
    }

    private static JsonObject damage(JsonObject v, @Nullable PackFormat format) {
        JsonObject out = new JsonObject();
        for (Map.Entry<String, JsonElement> e : v.entrySet()) {
            switch (e.getKey()) {
                case "dealt":
                case "taken":
                case "blocked":
                    out.add(e.getKey(), e.getValue());
                    break;
                case "type":
                    out.add("type", damageSource(e.getValue().getAsJsonObject(), format));
                    break;
                case "source_entity":
                    out.add("source_entity", entity(e.getValue(), format));
                    break;
                default:
                    throw new Unread("damage test " + e.getKey());
            }
        }
        return out;
    }

    private static final Map<String, String> DAMAGE_TAGS = new HashMap<String, String>();

    static {
        for (String flag : new String[] {"is_projectile", "is_explosion", "bypasses_armor", "bypasses_invulnerability", "is_fire", "is_lightning"}) {
            DAMAGE_TAGS.put("minecraft:" + flag, flag);
        }
        DAMAGE_TAGS.put("minecraft:bypasses_effects", "bypasses_magic");
        DAMAGE_TAGS.put("minecraft:witch_resistant_to", "is_magic");
    }

    private static JsonObject damageSource(JsonObject v, @Nullable PackFormat format) {
        JsonObject out = new JsonObject();
        for (Map.Entry<String, JsonElement> e : v.entrySet()) {
            switch (e.getKey()) {
                case "is_projectile":
                case "is_explosion":
                case "bypasses_armor":
                case "bypasses_invulnerability":
                case "bypasses_magic":
                case "is_fire":
                case "is_magic":
                case "is_lightning":
                    out.add(e.getKey(), e.getValue());
                    break;
                case "direct_entity":
                case "source_entity":
                    out.add(e.getKey(), entity(e.getValue(), format));
                    break;
                case "tags": // 1.19.4: [{"id": "minecraft:is_projectile", "expected": true}]
                    for (JsonElement t : e.getValue().getAsJsonArray()) {
                        JsonObject to = t.getAsJsonObject();
                        String flag = DAMAGE_TAGS.get(ResourceIds.full(to.get("id").getAsString()));
                        if (flag == null) {
                            throw new Unread("damage tag " + to.get("id").getAsString());
                        }
                        out.addProperty(flag, !to.has("expected") || to.get("expected").getAsBoolean());
                    }
                    break;
                default:
                    throw new Unread("damage source test " + e.getKey());
            }
        }
        return out;
    }

    // ---- ids

    private static String dimension(String id) {
        switch (ResourceIds.full(id)) {
            case "minecraft:overworld":
                return "overworld";
            case "minecraft:the_nether":
                return "the_nether";
            case "minecraft:the_end":
                return "the_end";
            default:
                PackDimension pack = PackWorlds.dimension(ResourceIds.full(id));
                if (pack != null) {
                    return pack.slot().getName();
                }
                throw new Unread("dimension " + id);
        }
    }

    private static String biome(String id) {
        String want = ResourceIds.full(id);
        for (Biome b : ForgeRegistries.BIOMES) {
            if (want.equals(BiomeLocate.id(b))) {
                return String.valueOf(b.getRegistryName());
            }
        }
        for (Biome b : ForgeRegistries.BIOMES) {
            if (b.getRegistryName() != null && want.equals(b.getRegistryName().toString())) {
                return want;
            }
        }
        throw new Unread("no biome " + id);
    }

    /** Today's structure ids to 1.12.2's structure names. */
    private static String structure(String id) {
        String name = ModernPredicates.legacyStructure(id);
        // 1.12.2 knows no village type, nor which temple; Core's own trigger does.
        if (name == null || StructureLocate.canTellInside(id)) {
            throw new Unread("structure " + id);
        }
        return name;
    }

    static String potion(String id) {
        ResourceLocation rl = new ResourceLocation(ResourceIds.full(id));
        if (PotionType.REGISTRY.containsKey(rl)) {
            return rl.toString();
        }
        PotionType family = Tags.familyPotion(rl.toString());
        if (family != null && family.getRegistryName() != null) {
            return family.getRegistryName().toString();
        }
        throw new Unread("no potion " + id);
    }

    /** Variant-like properties 1.12.2 keeps in metadata (stone's variant, wool's color): what tells two blocks apart. */
    private static final Set<String> VARIANTS = new HashSet<String>(Arrays.asList("variant", "type", "color"));

    /** @return 1.12.2's state for today's block id, as the pack's release names it */
    private static IBlockState block(String id, @Nullable PackFormat format) {
        String name = ResourceIds.full(id);
        Entry today = format == null ? Catalog.block(name) : Catalog.at(format).block(name);
        ModernPalette.Resolved r = ModernPalette.resolveUpToDate(today == null ? name : today.id, Collections.<String, String>emptyMap());
        if (r.state == null || r.via != null && r.via.startsWith("stand-in")) {
            throw new Unread("no block " + id);
        }
        return r.state;
    }

    /** The state's variant-like properties, so 1.12.2's block test takes granite and not every stone. */
    private static JsonObject variant(IBlockState s) {
        JsonObject out = new JsonObject();
        for (Map.Entry<IProperty<?>, Comparable<?>> p : s.getProperties().entrySet()) {
            if (VARIANTS.contains(p.getKey().getName().toLowerCase(Locale.ROOT))) {
                out.addProperty(p.getKey().getName(), name(p.getKey(), p.getValue()));
            }
        }
        return out;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String name(IProperty property, Comparable value) {
        return property.getName(value);
    }

    /** A {@code backportcore:modern} item predicate: today's predicate JSON, tested by {@link ModernLoot#itemMatches}. */
    static final class ModernItemPredicate extends ItemPredicate {
        private final JsonObject predicate;
        @Nullable
        private final PackFormat format;

        ModernItemPredicate(JsonObject predicate, @Nullable PackFormat format) {
            this.predicate = predicate;
            this.format = format;
        }

        static ItemPredicate read(JsonObject json) {
            JsonObject p = json.has("predicate") && json.get("predicate").isJsonObject() ? json.getAsJsonObject("predicate") : new JsonObject();
            PackFormat f = null;
            if (json.has("format")) {
                try {
                    f = PackFormat.CODEC.decode(json.get("format"), "format");
                } catch (RuntimeException | DecodeException e) {
                    f = null;
                }
            }
            return new ModernItemPredicate(p, f);
        }

        @Override
        public boolean test(ItemStack stack) {
            return ModernLoot.itemMatches(this.predicate, stack, this.format);
        }
    }

    public static int loaded() {
        return loaded;
    }

    public static int replaced() {
        return replaced;
    }
}
