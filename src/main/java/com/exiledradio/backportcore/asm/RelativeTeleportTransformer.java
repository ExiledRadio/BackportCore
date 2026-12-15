package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.List;

/**
 * Patch P270: a teleport by an offset ({@code tp @s ~ ~-0.0001 ~}) does not make the player's view jump, as 1.21.2's
 * client. {@code NetHandlerPlayClient.handlePlayerPosLook} moves the player with {@code setPositionAndRotation}, which
 * drops the last tick's position the view is drawn from; the call becomes one of a hook that moves that position along.
 */
public final class RelativeTeleportTransformer implements IClassTransformer {

    static final String PATCH = "P270";
    private static final String WHAT = "smooth offset teleports (NetHandlerPlayClient.handlePlayerPosLook)";
    private static final String PACKET = "Lnet/minecraft/network/play/server/SPacketPlayerPosLook;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !"net.minecraft.client.network.NetHandlerPlayClient".equals(transformedName)) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "handlePlayerPosLook", "func_184330_a", "(" + PACKET + ")V");
        if (m == null) {
            Asm.skipped(PATCH, WHAT, "method not found");
            return basicClass;
        }
        List<MethodInsnNode> calls = Asm.calls(m, Opcodes.INVOKEVIRTUAL, null, "setPositionAndRotation", "func_70080_a", "(DDDFF)V");
        if (calls.size() != 1) {
            Asm.skipped(PATCH, WHAT, calls.size() + " moves, expected 1");
            return basicClass;
        }
        MethodInsnNode call = calls.get(0);
        m.instructions.insertBefore(call, new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, "com/exiledradio/backportcore/mechanics/client/RelativeTeleport",
                "move", "(Lnet/minecraft/entity/Entity;DDDFF" + PACKET + ")V", false));
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
