package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.List;

/**
 * Patch P135 (docs/PATCHES.md): {@code WorldServer.getPendingBlockUpdates(StructureBoundingBox, boolean)} no longer
 * takes entries out of {@code pendingTickListEntriesThisTick}. Its one {@code List.iterator()} on that field becomes
 * {@code TickListGuard.thisTick(list, remove)}. The stack keeps its shape and no branch is added.
 */
public final class TickListGuardTransformer implements IClassTransformer {

    static final String PATCH = "P135";
    private static final String WHAT = "scheduled ticks taken out mid-tick (WorldServer.getPendingBlockUpdates)";
    private static final String TARGET = "net.minecraft.world.WorldServer";
    private static final String BOX = "Lnet/minecraft/world/gen/structure/StructureBoundingBox;";
    private static final String HOOK = "com/exiledradio/backportcore/simulation/TickListGuard";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "getPendingBlockUpdates", "func_175712_a", "(" + BOX + "Z)Ljava/util/List;");
        if (m == null) {
            Asm.skipped(PATCH, WHAT, "getPendingBlockUpdates not found");
            return basicClass;
        }
        MethodInsnNode target = null;
        int found = 0;
        for (MethodInsnNode call : Asm.calls(m, Opcodes.INVOKEINTERFACE, "java/util/List", "iterator", "iterator", "()Ljava/util/Iterator;")) {
            AbstractInsnNode before = AsmUtil.previous(call);
            if (AsmUtil.isField(before, Opcodes.GETFIELD, "pendingTickListEntriesThisTick", "field_94579_S", "Ljava/util/List;")) {
                target = call;
                found++;
            }
        }
        if (found != 1) {
            Asm.skipped(PATCH, WHAT, found + " iterators of pendingTickListEntriesThisTick");
            return basicClass;
        }
        InsnList swap = new InsnList();
        swap.add(new VarInsnNode(Opcodes.ILOAD, 2));
        swap.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "thisTick", "(Ljava/util/List;Z)Ljava/util/Iterator;", false));
        m.instructions.insertBefore(target, swap);
        m.instructions.remove(target);
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
