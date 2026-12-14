package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

/**
 * Patch P271: a player who is in a block already may move on in it, as today's server lets them
 * ({@code isEntityCollidingWithAnythingNew}); 1.12.2's sets them back once they are a sixteenth deep. Data packs sink
 * players through a floor that way. In {@code NetHandlerPlayServer.processPlayer} the two searches for blocks in the
 * player's box, before the move and after it, become calls of hooks; the second leaves out what the first place had.
 */
public final class InsideBlocksTransformer implements IClassTransformer {

    static final String PATCH = "P271";
    private static final String WHAT = "moving on inside blocks (NetHandlerPlayServer.processPlayer)";
    private static final String BOX = "Lnet/minecraft/util/math/AxisAlignedBB;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !"net.minecraft.network.NetHandlerPlayServer".equals(transformedName)) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "processPlayer", "func_147347_a", "(Lnet/minecraft/network/play/client/CPacketPlayer;)V");
        if (m == null) {
            Asm.skipped(PATCH, WHAT, "method not found");
            return basicClass;
        }
        List<MethodInsnNode> calls = Asm.calls(m, Opcodes.INVOKEVIRTUAL, null, "getCollisionBoxes", "func_184144_a",
                "(Lnet/minecraft/entity/Entity;" + BOX + ")Ljava/util/List;");
        if (calls.size() != 2) {
            Asm.skipped(PATCH, WHAT, calls.size() + " searches, expected 2");
            return basicClass;
        }
        for (int i = 0; i < 2; i++) {
            m.instructions.set(calls.get(i), new MethodInsnNode(Opcodes.INVOKESTATIC, "com/exiledradio/backportcore/mechanics/InsideBlocks",
                    i == 0 ? "before" : "after", "(Lnet/minecraft/world/World;Lnet/minecraft/entity/Entity;" + BOX + ")Ljava/util/List;", false));
        }
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
