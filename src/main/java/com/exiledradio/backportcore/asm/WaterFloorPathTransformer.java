package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P184 (docs/PATCHES.md): a mob that cannot swim (an iron golem) walks along the bottom of water.
 *
 * <p>{@code WalkNodeProcessor.getSafePoint} returns its point through {@code entity.WaterFloorPath.lower(point, this)}
 * at each return. 1.12.2 leads such a mob over the water's surface, sinks it, and it turns in place below a waypoint it
 * never reaches.
 */
public final class WaterFloorPathTransformer implements IClassTransformer {

    static final String PATCH = "P184";
    private static final String WHAT = "golems path along the water's floor (WalkNodeProcessor.getSafePoint)";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !"net.minecraft.pathfinding.WalkNodeProcessor".equals(transformedName)) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "getSafePoint", "func_186332_a",
                "(IIIIDLnet/minecraft/util/EnumFacing;)Lnet/minecraft/pathfinding/PathPoint;");
        if (m == null) {
            Asm.skipped(PATCH, WHAT, "getSafePoint not found");
            return basicClass;
        }
        int n = 0;
        for (AbstractInsnNode i : m.instructions.toArray()) {
            if (i.getOpcode() == Opcodes.ARETURN) {
                InsnList call = new InsnList();
                call.add(new VarInsnNode(Opcodes.ALOAD, 0));
                call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/exiledradio/backportcore/entity/WaterFloorPath", "lower",
                        "(Lnet/minecraft/pathfinding/PathPoint;Lnet/minecraft/pathfinding/WalkNodeProcessor;)Lnet/minecraft/pathfinding/PathPoint;", false));
                m.instructions.insertBefore(i, call);
                n++;
            }
        }
        if (n == 0) {
            Asm.skipped(PATCH, WHAT, "no return");
            return basicClass;
        }
        m.maxStack = Math.max(m.maxStack, 2);
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
