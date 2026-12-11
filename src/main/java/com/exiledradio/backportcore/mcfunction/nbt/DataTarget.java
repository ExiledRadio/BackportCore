package com.exiledradio.backportcore.mcfunction.nbt;

import com.exiledradio.backportcore.brigadier.StringReader;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Source;
import com.exiledradio.backportcore.mcfunction.Storage;
import com.exiledradio.backportcore.mcfunction.arg.Selector;

import com.google.gson.JsonObject;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import java.util.ArrayList;
import java.util.List;

/**
 * What {@code /data}, {@code execute store/if data} and {@code nbt} text components read and write: a block entity,
 * an entity, or command storage, each in today's NBT view.
 *
 * @since 1.9.0
 */
public abstract class DataTarget {

    public abstract NBTTagCompound get() throws CommandSyntaxException;

    public abstract void set(NBTTagCompound nbt) throws CommandSyntaxException;

    /** For messages: "block 1, 2, 3", "entity Steve", "storage ns:id". */
    public abstract String describe();

    public static DataTarget block(WorldServer world, BlockPos pos) throws CommandSyntaxException {
        TileEntity te = world.getTileEntity(pos);
        if (te == null) {
            throw Errors.simple("The target block is not a block entity").create();
        }
        return new DataTarget() {
            @Override
            public NBTTagCompound get() {
                return EntityNbt.blockToModern(te.writeToNBT(new NBTTagCompound()));
            }

            @Override
            public void set(NBTTagCompound nbt) {
                NBTTagCompound legacy = EntityNbt.blockToLegacy(nbt);
                legacy.setInteger("x", pos.getX());
                legacy.setInteger("y", pos.getY());
                legacy.setInteger("z", pos.getZ());
                legacy.setString("id", te.writeToNBT(new NBTTagCompound()).getString("id"));
                te.readFromNBT(legacy);
                te.markDirty();
                IBlockState state = world.getBlockState(pos);
                world.notifyBlockUpdate(pos, state, state, 3);
            }

            @Override
            public String describe() {
                return "block " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
            }
        };
    }

    public static DataTarget entity(Entity e) {
        return new DataTarget() {
            @Override
            public NBTTagCompound get() {
                return EntityNbt.read(e);
            }

            @Override
            public void set(NBTTagCompound nbt) throws CommandSyntaxException {
                if (e instanceof EntityPlayer) {
                    throw Errors.simple("Unable to modify player data").create();
                }
                EntityNbt.write(e, nbt);
            }

            @Override
            public String describe() {
                return "entity " + e.getName();
            }
        };
    }

    public static DataTarget storage(Source s, ResourceLocation id) {
        return new DataTarget() {
            @Override
            public NBTTagCompound get() {
                return Storage.get(s.server, id);
            }

            @Override
            public void set(NBTTagCompound nbt) {
                Storage.set(s.server, id, nbt);
            }

            @Override
            public String describe() {
                return "storage " + id;
            }
        };
    }

    /** The roots an {@code nbt} text component reads: its {@code block}, {@code entity} or {@code storage}. */
    public static List<NBTTagCompound> fromComponent(JsonObject o, Source s) throws CommandSyntaxException {
        List<NBTTagCompound> out = new ArrayList<NBTTagCompound>();
        if (o.has("storage")) {
            String id = o.get("storage").getAsString();
            out.add(Storage.get(s.server, id.indexOf(':') < 0 ? new ResourceLocation("minecraft", id) : new ResourceLocation(id)));
        } else if (o.has("entity")) {
            for (Entity e : Selector.read(new StringReader(o.get("entity").getAsString())).find(s)) {
                out.add(EntityNbt.read(e));
            }
        } else if (o.has("block")) {
            String[] p = o.get("block").getAsString().trim().split("\\s+");
            if (p.length == 3) {
                BlockPos pos = new BlockPos(coord(p[0], s.pos.x), coord(p[1], s.pos.y), coord(p[2], s.pos.z));
                TileEntity te = s.world.getTileEntity(pos);
                if (te != null) {
                    out.add(EntityNbt.blockToModern(te.writeToNBT(new NBTTagCompound())));
                }
            }
        }
        return out;
    }

    private static double coord(String t, double base) {
        if (t.startsWith("~")) {
            return base + (t.length() > 1 ? Double.parseDouble(t.substring(1)) : 0);
        }
        return Double.parseDouble(t);
    }
}
