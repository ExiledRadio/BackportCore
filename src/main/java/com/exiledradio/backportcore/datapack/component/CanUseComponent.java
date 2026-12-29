package com.exiledradio.backportcore.datapack.component;

import com.exiledradio.backportcore.datapack.component.Components.Component;
import com.exiledradio.backportcore.datapack.component.Components.Context;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.tag.Tags;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;

import java.util.HashSet;
import java.util.Set;

/** {@code can_break} and {@code can_place_on}: block ids into 1.12.2's {@code CanDestroy} and {@code CanPlaceOn}. */
final class CanUseComponent implements Component {

    private final String key;
    private final int hideBit;

    CanUseComponent(String key, int hideBit) {
        this.key = key;
        this.hideBit = hideBit;
    }

    @Override
    public ItemStack write(ItemStack s, JsonElement v, Context ctx) {
        JsonArray predicates;
        if (v.isJsonObject() && v.getAsJsonObject().has("predicates")) {
            predicates = ComponentValues.array(v.getAsJsonObject().get("predicates"));
            TooltipComponents.hide(s, this.hideBit, v);
        } else {
            predicates = ComponentValues.array(v);
        }
        NBTTagList list = new NBTTagList();
        Set<String> seen = new HashSet<String>();
        for (JsonElement p : predicates) {
            JsonElement blocks = p.getAsJsonObject().get("blocks");
            for (JsonElement b : blocks == null ? new JsonArray() : ComponentValues.array(blocks)) {
                String id = b.getAsString();
                if (id.startsWith("#")) {
                    for (Block block : Tags.block(id.substring(1)).values()) {
                        if (block.getRegistryName() != null && seen.add(block.getRegistryName().toString())) {
                            list.appendTag(new NBTTagString(block.getRegistryName().toString()));
                        }
                    }
                    continue;
                }
                for (IBlockState state : ModernPalette.legacyStates(Components.full(id))) {
                    ResourceLocation rl = state.getBlock().getRegistryName();
                    if (rl != null && seen.add(rl.toString())) {
                        list.appendTag(new NBTTagString(rl.toString()));
                    }
                }
            }
        }
        if (list.tagCount() > 0) {
            Components.tag(s).setTag(this.key, list);
        }
        return s;
    }

    @Override
    public void remove(ItemStack s) {
        ComponentValues.removeKey(s, this.key);
    }

    @Nullable
    @Override
    public JsonElement read(ItemStack s) {
        if (!s.hasTagCompound() || !s.getTagCompound().hasKey(this.key, Constants.NBT.TAG_LIST)) {
            return null;
        }
        NBTTagList l = s.getTagCompound().getTagList(this.key, Constants.NBT.TAG_STRING);
        JsonArray blocks = new JsonArray();
        for (int i = 0; i < l.tagCount(); i++) {
            blocks.add(Components.full(l.getStringTagAt(i)));
        }
        JsonObject p = new JsonObject();
        p.add("blocks", blocks);
        JsonArray a = new JsonArray();
        a.add(p);
        return a;
    }
}
