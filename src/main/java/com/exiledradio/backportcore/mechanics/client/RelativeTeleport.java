package com.exiledradio.backportcore.mechanics.client;

import net.minecraft.entity.Entity;
import net.minecraft.network.play.server.SPacketPlayerPosLook;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.Set;

/** Patch P270's hook: where a teleport is an offset, the last tick's position and turn get the same offset. */
@SideOnly(Side.CLIENT)
public final class RelativeTeleport {

    private RelativeTeleport() {
    }

    public static void move(Entity e, double x, double y, double z, float yaw, float pitch, SPacketPlayerPosLook packet) {
        Set<SPacketPlayerPosLook.EnumFlags> by = packet.getFlags();
        double prevX = e.prevPosX;
        double prevY = e.prevPosY;
        double prevZ = e.prevPosZ;
        float prevYaw = e.prevRotationYaw;
        float prevPitch = e.prevRotationPitch;
        e.setPositionAndRotation(x, y, z, yaw, pitch);
        if (by.contains(SPacketPlayerPosLook.EnumFlags.X)) {
            e.prevPosX = prevX + packet.getX();
            e.lastTickPosX += packet.getX();
        }
        if (by.contains(SPacketPlayerPosLook.EnumFlags.Y)) {
            e.prevPosY = prevY + packet.getY();
            e.lastTickPosY += packet.getY();
        }
        if (by.contains(SPacketPlayerPosLook.EnumFlags.Z)) {
            e.prevPosZ = prevZ + packet.getZ();
            e.lastTickPosZ += packet.getZ();
        }
        if (by.contains(SPacketPlayerPosLook.EnumFlags.Y_ROT)) {
            e.prevRotationYaw = prevYaw + packet.getYaw();
        }
        if (by.contains(SPacketPlayerPosLook.EnumFlags.X_ROT)) {
            e.prevRotationPitch = prevPitch + packet.getPitch();
        }
    }
}
