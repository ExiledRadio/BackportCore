package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P360 (docs/PATCHES.md): {@code PlayerAdvancements.ensureVisibility} begins with
 * {@code if (VisibilityQueue.take(this, advancement)) return;}, which has it do one advancement after another instead of
 * one inside another: some thousand recipes under one root ended in a StackOverflowError as a world loaded.
 */
public final class AdvancementVisibilityTransformer implements IClassTransformer {

    static final String PATCH = "P360";
    private static final String WHAT = "advancements become visible one after another (PlayerAdvancements.ensureVisibility)";
    private static final String TARGET = "net.minecraft.advancements.PlayerAdvancements";
    private static final String DESC = "(Lnet/minecraft/advancements/Advancement;)V";
    private static final String QUEUE = "com/exiledradio/backportcore/advancement/VisibilityQueue";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "ensureVisibility", "func_192742_b", DESC);
        if (m == null) {
            Asm.skipped(PATCH, WHAT, "ensureVisibility not found");
            return basicClass;
        }
        LabelNode on = new LabelNode();
        InsnList head = new InsnList();
        head.add(new VarInsnNode(Opcodes.ALOAD, 0));
        head.add(new VarInsnNode(Opcodes.ALOAD, 1));
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, QUEUE, "take", "(Ljava/lang/Object;Lnet/minecraft/advancements/Advancement;)Z", false));
        head.add(new JumpInsnNode(Opcodes.IFEQ, on));
        head.add(new InsnNode(Opcodes.RETURN));
        head.add(on);
        head.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        m.instructions.insert(head);

        MethodNode in = new MethodNode(Opcodes.ACC_PUBLIC, "backportcore$ensureVisibility", DESC, null, null);
        in.visitVarInsn(Opcodes.ALOAD, 0);
        in.visitVarInsn(Opcodes.ALOAD, 1);
        in.visitMethodInsn((m.access & Opcodes.ACC_PRIVATE) != 0 ? Opcodes.INVOKESPECIAL : Opcodes.INVOKEVIRTUAL, node.name, m.name, DESC, false);
        in.visitInsn(Opcodes.RETURN);
        in.visitMaxs(2, 2);
        node.methods.add(in);
        node.interfaces.add(QUEUE + "$Player");
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
