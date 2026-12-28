package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P471: the player who hosts a world from their own game gets a mod's packet as a copy of their own. See
 * {@link com.exiledradio.backportcore.join.HostPackets}. One call at the start of
 * {@code NetHandlerPlayServer.sendPacket}, which everything given to several players goes through (the entity tracker,
 * a chunk's watchers, the player list); a channel's own {@code sendTo} and {@code sendToAll} do not, and need no copy.
 */
public final class HostPacketTransformer implements IClassTransformer {

    static final String PATCH = "P471";
    private static final String WHAT = "a mod's packet of its own for the host (NetHandlerPlayServer.sendPacket)";
    private static final String PACKET = "Lnet/minecraft/network/Packet;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !"net.minecraft.network.NetHandlerPlayServer".equals(transformedName)) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "sendPacket", "func_147359_a", "(" + PACKET + ")V");
        if (m == null) {
            Asm.skipped(PATCH, WHAT, "method not found");
            return basicClass;
        }
        InsnList own = new InsnList();
        own.add(new VarInsnNode(Opcodes.ALOAD, 0));
        own.add(new VarInsnNode(Opcodes.ALOAD, 1));
        own.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/exiledradio/backportcore/join/HostPackets", "own",
                "(Lnet/minecraft/network/NetHandlerPlayServer;" + PACKET + ")" + PACKET, false));
        own.add(new VarInsnNode(Opcodes.ASTORE, 1));
        m.instructions.insert(own);
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
