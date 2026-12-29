package com.exiledradio.backportcore.structure;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.entity.HangingRules;
import com.exiledradio.backportcore.mcfunction.nbt.EntityNbt;
import com.exiledradio.backportcore.supply.tile.ModernTileData;
import com.exiledradio.backportcore.util.ResourceIds;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityHanging;
import net.minecraft.entity.EntityList;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.common.util.Constants;

import javax.annotation.Nullable;

/** The entities and block entities of a structure file, made as 1.12.2 has them. */
final class TemplateEntities {

    private TemplateEntities() {
    }

    /** What {@link ModernTemplate#entity} does. */
    @Nullable
    public static Entity entity(World world, NBTTagCompound original, Vec3d pos, BlockPos blockPos, Mirror mirror, Rotation rotation, int dataVersion,
            String from) {
        NBTTagCompound nbt = original.copy();
        NBTTagList list = new NBTTagList();
        list.appendTag(new NBTTagDouble(pos.x));
        list.appendTag(new NBTTagDouble(pos.y));
        list.appendTag(new NBTTagDouble(pos.z));
        nbt.setTag("Pos", list);
        nbt.removeTag("UUIDMost");
        nbt.removeTag("UUIDLeast");
        nbt.removeTag("UUID");
        if (nbt.hasKey("TileX") || nbt.hasKey("block_pos")) {
            nbt.setInteger("TileX", blockPos.getX());
            nbt.setInteger("TileY", blockPos.getY());
            nbt.setInteger("TileZ", blockPos.getZ());
        }
        if (dataVersion >= ModernTemplate.FLATTENING || dataVersion <= 0) {
            nbt = EntityNbt.toLegacyMob(nbt);
        } else if (nbt.hasKey("id", Constants.NBT.TAG_STRING)) {
            nbt.setString("id", ModernPalette.entity(nbt.getString("id")));
        }
        fixItems(nbt);
        boolean hanging = HangingRules.handles(ResourceIds.full(original.getString("id")));
        if (hanging) {
            if (!nbt.hasKey("id", Constants.NBT.TAG_STRING)) {
                return null;
            }
            // By the block it is in and the side it faces: its own position is on the edge of two blocks.
            nbt.setInteger("TileX", blockPos.getX());
            nbt.setInteger("TileY", blockPos.getY());
            nbt.setInteger("TileZ", blockPos.getZ());
            HangingRules.setFacing(nbt, rotation.rotate(
                    mirror.mirror(HangingRules.facing(nbt))));
        }
        Entity entity;
        try {
            entity = EntityList.createEntityFromNBT(nbt, world);
        } catch (RuntimeException e) {
            BackportCore.LOGGER.warn("Structure {} has an entity 1.12.2 could not read: {}", from, nbt.getString("id"), e);
            return null;
        }
        // A leash knot hangs too, and faces nowhere: 1.12.2 cannot turn it.
        if (entity == null || hanging || entity instanceof EntityHanging) {
            return entity;
        }
        float yaw = entity.getMirroredYaw(mirror);
        yaw = yaw + (entity.rotationYaw - entity.getRotatedYaw(rotation));
        entity.setLocationAndAngles(pos.x, pos.y, pos.z, yaw, entity.rotationPitch);
        return entity;
    }

    /** What {@link ModernTemplate#fill} does. */
    public static void fill(TileEntity te, NBTTagCompound tag, int dataVersion) {
        fixItems(tag);
        ModernTileData.upgrade(tag, te, dataVersion);
        te.readFromNBT(tag);
    }

    /**
     * Item stacks in tile and entity data: 1.20.5 renamed {@code Count} to {@code count}, and its stacks
     * ({@code id}, {@code count}, {@code components}) are read as 1.12.2's ({@link LegacyNbt#toLegacyStack}, since
     * 1.6.0). Stacks of items 1.12.2 does not have come out empty, as any unknown item does.
     */
    static void fixItems(NBTTagCompound tag) {
        if (tag.hasKey("Items", Constants.NBT.TAG_LIST)) {
            NBTTagList items = tag.getTagList("Items", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < items.tagCount(); i++) {
                fixStack(items.getCompoundTagAt(i));
            }
        }
        if (tag.hasKey("Item", Constants.NBT.TAG_COMPOUND)) {
            fixStack(tag.getCompoundTag("Item"));
        }
    }

    private static void fixStack(NBTTagCompound stack) {
        // Today's id and components (1.13, 1.20.5) to 1.12.2's id, metadata and tag, as ModernExport writes them;
        // then 1.20.5's count and slot and today's item names (ModernTileData).
        LegacyNbt.toLegacyStack(stack);
        ModernTileData.stack(stack);
    }

    @Nullable
    static NBTTagCompound merge(@Nullable NBTTagCompound file, @Nullable NBTTagCompound extra) {
        if (file == null && extra == null) {
            return null;
        }
        NBTTagCompound out = file == null ? new NBTTagCompound() : file.copy();
        if (extra != null) {
            out.merge(extra);
        }
        return out;
    }
}
