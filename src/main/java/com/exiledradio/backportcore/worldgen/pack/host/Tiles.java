package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.datapack.component.Nbt;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.structure.ModernTemplate;
import com.exiledradio.backportcore.structure.StructureSteps;
import com.google.gson.JsonObject;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTException;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;

/** Block entities of chunks being made, from the data features and structures gave them. */
final class Tiles {
    /** Where data is this game's already, its text under this name. */
    private static final String RAW = "1.12.2";

    private Tiles() {
    }

    static JsonObject raw(NBTTagCompound tag) {
        JsonObject out = new JsonObject();
        out.addProperty(RAW, tag.toString());
        return out;
    }

    @Nullable
    static TileEntity make(WorldServer world, BlockPos pos, States.Entry e, @Nullable JsonObject data) {
        NBTTagCompound tag = null;
        boolean raw = false;
        if (data != null && data.has(RAW)) {
            raw = true;
            try {
                tag = JsonToNBT.getTagFromJson(data.get(RAW).getAsString());
            } catch (NBTException ex) {
                throw new IllegalArgumentException(data.toString(), ex);
            }
        } else if (data != null) {
            tag = Nbt.compound(data);
        }
        if (raw || tag == null && e.tile == null) {
            return StructureSteps.tile(world, pos, e.state, tag);
        }
        TileEntity te = e.state.getBlock().hasTileEntity(e.state) ? e.state.getBlock().createTileEntity(world, e.state) : null;
        if (te == null) {
            return null;
        }
        // The block's own data first (a sand is suspicious by its tile), then what the feature gave it.
        NBTTagCompound all = te.writeToNBT(new NBTTagCompound());
        if (e.tile != null) {
            all.merge(e.tile);
        }
        if (tag != null) {
            all.merge(tag);
        }
        all.setInteger("x", pos.getX());
        all.setInteger("y", pos.getY());
        all.setInteger("z", pos.getZ());
        if (all.hasKey("LootTable", 8)) {
            all.setString("LootTable", ModernPalette.lootTable(all.getString("LootTable")));
        }
        int version = all.hasKey("DataVersion") ? all.getInteger("DataVersion") : Integer.MAX_VALUE;
        all.removeTag("DataVersion");
        ModernTemplate.fill(te, all, version);
        te.setWorld(world);
        return te;
    }
}
