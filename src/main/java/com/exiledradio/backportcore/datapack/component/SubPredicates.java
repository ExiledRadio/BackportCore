package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.datapack.registry.JukeboxSongs;
import com.exiledradio.backportcore.datapack.component.Components.Context;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;

/**
 * Item sub-predicates (1.20.5's {@code predicates} of an item predicate), tested on the components read back from the
 * 1.12.2 stack ({@link Components.Component#read}), so each is tested in today's shape.
 */
final class SubPredicates {

    private SubPredicates() {
    }

    static boolean test(String id, JsonElement value, ItemStack stack, Context ctx) {
        if (stack.isEmpty()) {
            return false;
        }
        switch (id) {
            case "minecraft:damage": {
                JsonObject o = value.getAsJsonObject();
                if (!stack.getItem().isDamageable()) {
                    return false;
                }
                return (!o.has("damage") || within(o.get("damage"), stack.getItemDamage()))
                        && (!o.has("durability") || within(o.get("durability"), stack.getMaxDamage() - stack.getItemDamage()));
            }
            case "minecraft:enchantments":
            case "minecraft:stored_enchantments":
                return enchantments(value, read(id, stack));
            case "minecraft:potion_contents": {
                JsonElement have = read(id, stack);
                String potion = have != null && have.getAsJsonObject().has("potion") ? have.getAsJsonObject().get("potion").getAsString() : null;
                return potion != null && ids(value, potion, "potion");
            }
            case "minecraft:custom_data": {
                NBTTagCompound want = Nbt.compound(value);
                return want != null && NBTUtil.areNBTEquals(want, stack.getTagCompound(), true);
            }
            case "minecraft:container": {
                JsonElement have = read(id, stack);
                List<JsonElement> items = new ArrayList<JsonElement>();
                for (JsonElement slot : ComponentValues.array(have)) {
                    items.add(slot.getAsJsonObject().get("item"));
                }
                return !value.getAsJsonObject().has("items") || collection(value.getAsJsonObject().get("items"), items,
                        (p, e) -> ModernLoot.itemMatches(p.getAsJsonObject(), Components.stack(e, null), ctx.format));
            }
            case "minecraft:bundle_contents": {
                List<JsonElement> items = list(read(id, stack));
                return !value.getAsJsonObject().has("items") || collection(value.getAsJsonObject().get("items"), items,
                        (p, e) -> ModernLoot.itemMatches(p.getAsJsonObject(), Components.stack(e, null), ctx.format));
            }
            case "minecraft:firework_explosion": {
                JsonElement have = read(id, stack);
                return have != null && explosion(value.getAsJsonObject(), have.getAsJsonObject());
            }
            case "minecraft:fireworks":
                return fireworks(id, value, stack);
            case "minecraft:writable_book_content":
            case "minecraft:written_book_content":
                return book(id, value, stack);
            case "minecraft:attribute_modifiers": {
                JsonObject o = value.getAsJsonObject();
                return !o.has("modifiers") || collection(o.get("modifiers"), list(read(id, stack)), SubPredicates::modifier);
            }
            case "minecraft:trim":
                return trim(id, value, stack);
            case "minecraft:jukebox_playable": {
                String song = song(stack);
                JsonObject o = value.isJsonObject() ? value.getAsJsonObject() : new JsonObject();
                return song != null && (!o.has("song") || ids(o.get("song"), song, "jukebox_song"));
            }
            default:
                Components.report("item sub-predicate " + id);
                return false;
        }
    }

    /** What is written in a book, and by whom. */
    private static boolean book(String id, JsonElement value, ItemStack stack) {
        JsonElement have = read(id, stack);
        if (have == null) {
            return false;
        }
        JsonObject o = value.getAsJsonObject();
        JsonObject h = have.getAsJsonObject();
        if (o.has("author") && !o.get("author").getAsString().equals(ModernLoot.string(h, "author", ""))) {
            return false;
        }
        if (o.has("title") && !o.get("title").getAsString().equals(h.getAsJsonObject("title").get("raw").getAsString())) {
            return false;
        }
        if (o.has("generation") && !within(o.get("generation"), h.has("generation") ? h.get("generation").getAsInt() : 0)) {
            return false;
        }
        if (o.has("resolved") && o.get("resolved").getAsBoolean() != h.has("resolved")) {
            return false;
        }
        List<JsonElement> pages = new ArrayList<JsonElement>();
        for (JsonElement p : list(h.get("pages"))) {
            pages.add(p.getAsJsonObject().get("raw"));
        }
        return !o.has("pages") || collection(o.get("pages"), pages, (p, e) -> page(p, e));
    }

    /** A rocket's flight and its explosions. */
    private static boolean fireworks(String id, JsonElement value, ItemStack stack) {
        JsonElement have = read(id, stack);
        if (have == null) {
            return false;
        }
        JsonObject o = value.getAsJsonObject();
        JsonObject h = have.getAsJsonObject();
        return (!o.has("flight_duration") || within(o.get("flight_duration"), h.get("flight_duration").getAsInt()))
                && (!o.has("explosions") || collection(o.get("explosions"), list(h.get("explosions")),
                (p, e) -> explosion(p.getAsJsonObject(), e.getAsJsonObject())));
    }

    /** An armor trim's pattern and material. */
    private static boolean trim(String id, JsonElement value, ItemStack stack) {
        JsonElement have = read(id, stack);
        if (have == null) {
            return false;
        }
        JsonObject o = value.getAsJsonObject();
        JsonObject h = have.getAsJsonObject();
        return (!o.has("pattern") || ids(o.get("pattern"), h.get("pattern").getAsString(), "trim_pattern"))
                && (!o.has("material") || ids(o.get("material"), h.get("material").getAsString(), "trim_material"));
    }

    @Nullable
    private static JsonElement read(String id, ItemStack stack) {
        Components.Component c = Components.get(id);
        return c == null ? null : c.read(stack);
    }

    /** Each test: some enchantment of the list (any, with none named) at a level within {@code levels}. */
    private static boolean enchantments(JsonElement tests, @Nullable JsonElement have) {
        JsonObject levels = have == null ? new JsonObject() : have.getAsJsonObject();
        for (JsonElement t : ComponentValues.array(tests)) {
            JsonObject o = t.getAsJsonObject();
            boolean any = false;
            for (Map.Entry<String, JsonElement> e : levels.entrySet()) {
                if (o.has("enchantments") && !ids(o.get("enchantments"), e.getKey(), "enchantment")) {
                    continue;
                }
                if (!o.has("levels") || within(o.get("levels"), e.getValue().getAsInt())) {
                    any = true;
                    break;
                }
            }
            if (!any) {
                return false;
            }
        }
        return true;
    }

    /** An id test: an id, a list of ids, or {@code #tag} (a tag of a registry 1.12.2 lacks fails, logged). */
    private static boolean ids(JsonElement want, String have, String registry) {
        if (want.isJsonPrimitive() && want.getAsString().startsWith("#")) {
            Components.report(registry + " tag " + want.getAsString());
            return false;
        }
        for (JsonElement e : ComponentValues.array(want)) {
            if (Components.full(e.getAsString()).equals(Components.full(have))) {
                return true;
            }
        }
        return false;
    }

    /** A collection predicate: {@code contains} (each matched by some element), {@code count}, {@code size}. */
    private static boolean collection(JsonElement p, List<JsonElement> elements, BiPredicate<JsonElement, JsonElement> test) {
        JsonObject o = p.getAsJsonObject();
        if (o.has("size") && !within(o.get("size"), elements.size())) {
            return false;
        }
        for (JsonElement want : ComponentValues.array(o.get("contains"))) {
            boolean found = false;
            for (JsonElement e : elements) {
                if (test.test(want, e)) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        for (JsonElement c : ComponentValues.array(o.get("count"))) {
            JsonObject co = c.getAsJsonObject();
            int n = 0;
            for (JsonElement e : elements) {
                if (test.test(co.get("test"), e)) {
                    n++;
                }
            }
            if (!within(co.get("count"), n)) {
                return false;
            }
        }
        return true;
    }

    private static boolean explosion(JsonObject want, JsonObject have) {
        return (!want.has("shape") || ModernLoot.name(want.get("shape").getAsString()).equals(have.get("shape").getAsString()))
                && (!want.has("has_trail") || want.get("has_trail").getAsBoolean() == have.get("has_trail").getAsBoolean())
                && (!want.has("has_twinkle") || want.get("has_twinkle").getAsBoolean() == have.get("has_twinkle").getAsBoolean());
    }

    private static boolean page(JsonElement want, JsonElement have) {
        String w = want.isJsonPrimitive() ? want.getAsString() : want.toString();
        String h = have.isJsonPrimitive() ? have.getAsString() : have.toString();
        return w.equals(h);
    }

    private static boolean modifier(JsonElement want, JsonElement have) {
        JsonObject w = want.getAsJsonObject();
        JsonObject h = have.getAsJsonObject();
        return (!w.has("attribute") || ids(w.get("attribute"), h.get("type").getAsString(), "attribute"))
                && (!w.has("id") || Components.full(w.get("id").getAsString()).equals(h.get("id").getAsString()))
                && (!w.has("amount") || within(w.get("amount"), h.get("amount").getAsDouble()))
                && (!w.has("operation") || ModernLoot.name(w.get("operation").getAsString()).equals(h.get("operation").getAsString()))
                && (!w.has("slot") || ModernLoot.name(w.get("slot").getAsString()).equals(h.get("slot").getAsString()));
    }

    /** @return today's id of the song a stack plays ({@code record_13} is {@code minecraft:13}), or null */
    @Nullable
    private static String song(ItemStack stack) {
        if (!JukeboxSongs.playable(stack)) {
            return null;
        }
        String known = JukeboxSongs.songId(stack);
        if (known != null) {
            return known;
        }
        ResourceLocation rl = stack.getItem().getRegistryName();
        if (rl == null) {
            return null;
        }
        String path = rl.getPath();
        if (path.startsWith("record_")) {
            path = path.substring(7);
        } else if (path.startsWith("music_disc_")) {
            path = path.substring(11);
        }
        return "minecraft:" + path;
    }

    private static List<JsonElement> list(@Nullable JsonElement e) {
        List<JsonElement> out = new ArrayList<JsonElement>();
        for (JsonElement c : ComponentValues.array(e)) {
            out.add(c);
        }
        return out;
    }

    /** A number or a {@code {min, max}} range (an end left out is open). */
    static boolean within(JsonElement range, double value) {
        if (range.isJsonPrimitive()) {
            return value == range.getAsDouble();
        }
        JsonObject o = range.getAsJsonObject();
        return (!o.has("min") || value >= o.get("min").getAsDouble()) && (!o.has("max") || value <= o.get("max").getAsDouble());
    }
}
