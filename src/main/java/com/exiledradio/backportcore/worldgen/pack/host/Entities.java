package com.exiledradio.backportcore.worldgen.pack.host;

import com.exiledradio.backportcore.datapack.component.Nbt;
import com.exiledradio.backportcore.structure.ModernTemplate;
import com.exiledradio.backportcore.worldgen.pack.feature.Region;
import com.google.gson.JsonObject;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTException;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import javax.annotation.Nullable;

/** Entities features place: those of structure templates, and the end's crystals. */
final class Entities {
    private static final Mirror[] MIRRORS = {Mirror.NONE, Mirror.LEFT_RIGHT, Mirror.FRONT_BACK};
    private static final Rotation[] TURNS = {Rotation.NONE, Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90};

    /** Says that the tag is a whole entity of this game, as it saves one. */
    private static final String OWN = "backportcore:as_saved";

    /** Hands a mob of the game's own structures to a chunk being decorated. */
    static boolean hand(Region to, Entity entity) {
        NBTTagCompound data = new NBTTagCompound();
        if (!entity.writeToNBTOptional(data)) {
            return false;
        }
        JsonObject tag = new JsonObject();
        tag.addProperty("snbt", data.toString());
        to.bring(OWN, entity.posX, entity.posY, entity.posZ, entity.rotationYaw, tag);
        return true;
    }

    private Entities() {
    }

    /** @param e as the pipeline keeps it: {@code x}, {@code y}, {@code z}, {@code tag}, and an id or how its template lies */
    @Nullable
    static Entity make(World world, JsonObject e) {
        Vec3d pos = new Vec3d(e.get("x").getAsDouble(), e.get("y").getAsDouble(), e.get("z").getAsDouble());
        JsonObject tag = e.has("tag") && e.get("tag").isJsonObject() ? e.getAsJsonObject("tag") : new JsonObject();
        if (e.has("id") && e.get("id").getAsString().equals(OWN)) {
            try {
                NBTTagCompound data = JsonToNBT.getTagFromJson(tag.get("snbt").getAsString());
                return EntityList.createEntityFromNBT(data, world);
            } catch (NBTException ex) {
                throw new IllegalArgumentException(tag.toString(), ex);
            }
        }
        if (e.has("id")) {
            NBTTagCompound data = Nbt.compound(tag);
            data.setString("id", e.get("id").getAsString());
            Entity out = ModernTemplate.entity(world, data, pos, new BlockPos(pos), Mirror.NONE, Rotation.NONE, 0, "of a feature");
            if (out != null) {
                out.setLocationAndAngles(pos.x, pos.y, pos.z, e.get("yaw").getAsFloat(), 0.0F);
            }
            return out;
        }
        NBTTagCompound data;
        try {
            data = JsonToNBT.getTagFromJson(tag.get("snbt").getAsString());
        } catch (NBTException ex) {
            throw new IllegalArgumentException(tag.toString(), ex);
        }
        BlockPos block = new BlockPos(e.get("block_x").getAsInt(), e.get("block_y").getAsInt(), e.get("block_z").getAsInt());
        return ModernTemplate.entity(world, data, pos, block, MIRRORS[e.get("mirror").getAsInt()], TURNS[e.get("turns").getAsInt() & 3],
                tag.get("DataVersion").getAsInt(), "of a feature");
    }
}
