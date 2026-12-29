package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.datapack.component.Components.Component;
import com.exiledradio.backportcore.datapack.component.Components.Context;
import com.exiledradio.backportcore.mcfunction.text.Texts;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;

/** Books: the pages of a written and of a writable one, and the knowledge book's recipes. */
final class BookComponents {

    private BookComponents() {
    }

    /** A signed book. */
    static final class WrittenBook implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            JsonObject o = v.getAsJsonObject();
            NBTTagCompound tag = Components.tag(s);
            if (o.has("title")) {
                tag.setString("title", filterable(o.get("title")).getAsString());
            }
            if (o.has("author")) {
                tag.setString("author", o.get("author").getAsString());
            }
            tag.setInteger("generation", o.has("generation") ? o.get("generation").getAsInt() : 0);
            if (o.has("resolved") && o.get("resolved").getAsBoolean()) {
                tag.setBoolean("resolved", true);
            }
            NBTTagList pages = new NBTTagList();
            for (JsonElement p : ComponentValues.array(o.get("pages"))) {
                pages.appendTag(new NBTTagString(pageJson(filterable(p), ctx)));
            }
            tag.setTag("pages", pages);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            for (String key : new String[] {"title", "author", "generation", "resolved", "pages"}) {
                ComponentValues.removeKey(s, key);
            }
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound tag = s.getTagCompound();
            if (tag == null || !tag.hasKey("title", Constants.NBT.TAG_STRING)) {
                return null;
            }
            JsonObject o = new JsonObject();
            JsonObject title = new JsonObject();
            title.addProperty("raw", tag.getString("title"));
            o.add("title", title);
            o.addProperty("author", tag.getString("author"));
            if (tag.getInteger("generation") != 0) {
                o.addProperty("generation", tag.getInteger("generation"));
            }
            if (tag.getBoolean("resolved")) {
                o.addProperty("resolved", true);
            }
            JsonArray pages = new JsonArray();
            NBTTagList l = tag.getTagList("pages", Constants.NBT.TAG_STRING);
            for (int i = 0; i < l.tagCount(); i++) {
                JsonObject page = new JsonObject();
                JsonElement text;
                try {
                    text = Components.parse(l.getStringTagAt(i));
                } catch (RuntimeException e) {
                    text = new JsonPrimitive(l.getStringTagAt(i));
                }
                page.add("raw", text);
                pages.add(page);
            }
            o.add("pages", pages);
            return o;
        }
    }

    /** A book and quill: pages without a title. */
    static final class WritableBook implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            NBTTagList pages = new NBTTagList();
            for (JsonElement p : ComponentValues.array(v.getAsJsonObject().get("pages"))) {
                pages.appendTag(new NBTTagString(filterable(p).getAsString()));
            }
            Components.tag(s).setTag("pages", pages);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeKey(s, "pages");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            NBTTagCompound tag = s.getTagCompound();
            if (tag == null || tag.hasKey("title", Constants.NBT.TAG_STRING) || !tag.hasKey("pages", Constants.NBT.TAG_LIST)) {
                return null;
            }
            JsonArray pages = new JsonArray();
            NBTTagList l = tag.getTagList("pages", Constants.NBT.TAG_STRING);
            for (int i = 0; i < l.tagCount(); i++) {
                JsonObject page = new JsonObject();
                page.addProperty("raw", l.getStringTagAt(i));
                pages.add(page);
            }
            JsonObject o = new JsonObject();
            o.add("pages", pages);
            return o;
        }
    }

    /** The recipes a knowledge book teaches. */
    static final class Recipes implements Component {

        @Override
        public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
            // The knowledge book's recipes, by id.
            NBTTagList list = new NBTTagList();
            for (JsonElement e : ComponentValues.array(v)) {
                list.appendTag(new NBTTagString(Components.full(e.getAsString())));
            }
            Components.tag(s).setTag("Recipes", list);
            return s;
        }

        @Override
        public void remove(ItemStack s) {
            ComponentValues.removeKey(s, "Recipes");
        }

        @Nullable
        @Override
        public JsonElement read(ItemStack s) {
            if (!s.hasTagCompound() || !s.getTagCompound().hasKey("Recipes", Constants.NBT.TAG_LIST)) {
                return null;
            }
            NBTTagList l = s.getTagCompound().getTagList("Recipes", Constants.NBT.TAG_STRING);
            JsonArray a = new JsonArray();
            for (int i = 0; i < l.tagCount(); i++) {
                a.add(l.getStringTagAt(i));
            }
            return a;
        }
    }

    /** A filterable value: the value, or {@code {raw, filtered}}'s raw. */
    static JsonElement filterable(JsonElement e) {
        return e.isJsonObject() && e.getAsJsonObject().has("raw") ? e.getAsJsonObject().get("raw") : e;
    }

    /** A written book page as 1.12.2's JSON string. */
    static String pageJson(JsonElement page, Context ctx) {
        if (page.isJsonPrimitive()) {
            String s = page.getAsString();
            if ((ctx.format == null || !ctx.inlineText()) && Nbt.looksJson(s)) {
                return Texts.fallbacks(s);
            }
            return ITextComponent.Serializer.componentToJson(new TextComponentString(s));
        }
        return Texts.fallbacks(page).toString();
    }
}
