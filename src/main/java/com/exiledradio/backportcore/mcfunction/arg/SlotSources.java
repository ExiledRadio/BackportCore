package com.exiledradio.backportcore.mcfunction.arg;

import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.datapack.PackFiles;
import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.loot.ModernLoot;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.entity.Entity;
import net.minecraft.tileentity.TileEntity;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * 26.x slot sources ({@code data/<ns>/slot_source/}), which {@code item modify} takes in place of a slot name:
 * {@code group} (or a list), {@code filtered} (an item predicate), {@code limit_slots}, {@code slot_range} and
 * {@code empty}, read about the command's target. A string names another slot source file.
 *
 * @since 1.9.0
 */
public final class SlotSources {

    static final String[] FOLDERS = {"slot_source"};

    private SlotSources() {
    }

    /** A pack's slot source file by id, or null. */
    @Nullable
    public static PackFiles.Found find(String id) {
        return PackFiles.find(FOLDERS, id);
    }

    /** The slots a slot source gives on an entity or a block entity (one is null). */
    public static List<Slots.Slot> slots(JsonElement source, @Nullable Entity entity, @Nullable TileEntity te, @Nullable PackFormat format) {
        List<Slots.Slot> out = new ArrayList<Slots.Slot>();
        add(out, source, entity, te, format, 0);
        return out;
    }

    private static void add(List<Slots.Slot> out, @Nullable JsonElement source, @Nullable Entity entity, @Nullable TileEntity te,
                            @Nullable PackFormat format, int depth) {
        if (source == null || source.isJsonNull() || depth > 16) {
            return;
        }
        if (source.isJsonArray()) {
            for (JsonElement e : source.getAsJsonArray()) {
                add(out, e, entity, te, format, depth + 1);
            }
            return;
        }
        if (source.isJsonPrimitive()) {
            PackFiles.Found f = find(source.getAsString());
            if (f != null) {
                add(out, f.json, entity, te, f.format, depth + 1);
            }
            return;
        }
        JsonObject o = source.getAsJsonObject();
        String type = o.has("type") ? o.get("type").getAsString() : "";
        if (type.startsWith("minecraft:")) {
            type = type.substring("minecraft:".length());
        }
        switch (type) {
            case "group":
                add(out, o.get("terms"), entity, te, format, depth + 1);
                break;
            case "filtered": {
                List<Slots.Slot> inner = new ArrayList<Slots.Slot>();
                add(inner, o.get("slot_source"), entity, te, format, depth + 1);
                JsonElement filter = o.get("item_filter");
                for (Slots.Slot s : inner) {
                    if (filter == null || filter.isJsonObject() && ModernLoot.itemMatches(filter.getAsJsonObject(), s.get(), format)) {
                        out.add(s);
                    }
                }
                break;
            }
            case "limit_slots": {
                List<Slots.Slot> inner = new ArrayList<Slots.Slot>();
                add(inner, o.get("slot_source"), entity, te, format, depth + 1);
                int limit = o.has("limit") ? o.get("limit").getAsInt() : inner.size();
                out.addAll(inner.subList(0, Math.max(0, Math.min(limit, inner.size()))));
                break;
            }
            case "slot_range": {
                if (!o.has("slots")) {
                    break;
                }
                Slots.Range range;
                try {
                    range = Slots.range(true).parse(new StringReader(o.get("slots").getAsString()));
                } catch (Exception e) {
                    // A range this game does not have holds no items.
                    break;
                }
                // the command's target is the loot context's "this" (and its block entity)
                out.addAll(entity != null ? Slots.of(entity, range) : te != null ? Slots.of(te, range) : new ArrayList<Slots.Slot>());
                break;
            }
            default:
                // empty, and kinds 1.12.2 has nothing to read for (contents of a container component)
                break;
        }
    }
}
