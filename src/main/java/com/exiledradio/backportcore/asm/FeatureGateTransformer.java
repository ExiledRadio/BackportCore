package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P130 (docs/PATCHES.md): structure spacing's feature gate. In each {@code WorldGenerator} class named with
 * {@code spacing.FeatureGates.target} (other mods' structure features), {@code generate(World, Random, BlockPos)} is
 * renamed and a new one in its place asks {@code FeatureGates.begin(this, world, pos)} first: false returns false
 * without building, true runs the original and passes its result through {@code FeatureGates.end}. The original's
 * code and frames are untouched; only the new method has a branch, with frames of its own.
 */
public final class FeatureGateTransformer implements IClassTransformer {

    static final String PATCH = "P130";
    private static final String DESC = "(Lnet/minecraft/world/World;Ljava/util/Random;Lnet/minecraft/util/math/BlockPos;)Z";
    private static final String HOOK = "com/exiledradio/backportcore/spacing/FeatureGates";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !FeatureGateTargets.isTarget(transformedName)) {
            return basicClass;
        }
        String what = "structure spacing gates " + transformedName + ".generate";
        ClassNode node = Asm.read(basicClass);
        MethodNode original = Asm.method(node, "generate", "func_180709_b", DESC);
        if (original == null || (original.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC)) != 0) {
            Asm.skipped(PATCH, what, "generate(World, Random, BlockPos) not declared there");
            return basicClass;
        }
        String name0 = original.name;
        original.name = name0 + "$structurespacing";
        original.access = (original.access & ~(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PRIVATE;

        MethodNode gate = new MethodNode(Opcodes.ACC_PUBLIC, name0, DESC, null, null);
        LabelNode skip = new LabelNode();
        LabelNode start = new LabelNode();
        LabelNode endTry = new LabelNode();
        LabelNode handler = new LabelNode();
        gate.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        gate.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        gate.instructions.add(new VarInsnNode(Opcodes.ALOAD, 3));
        gate.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "begin",
                "(Ljava/lang/Object;Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;)Z", false));
        gate.instructions.add(new JumpInsnNode(Opcodes.IFEQ, skip));
        gate.instructions.add(start);
        gate.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        gate.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        gate.instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
        gate.instructions.add(new VarInsnNode(Opcodes.ALOAD, 3));
        gate.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, original.name, DESC, false));
        gate.instructions.add(endTry);
        gate.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        gate.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "end", "(ZLjava/lang/Object;)Z", false));
        gate.instructions.add(new InsnNode(Opcodes.IRETURN));
        gate.instructions.add(handler);
        gate.instructions.add(new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[]{"java/lang/Throwable"}));
        gate.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        gate.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "fail", "(Ljava/lang/Throwable;Ljava/lang/Object;)Ljava/lang/Throwable;", false));
        gate.instructions.add(new InsnNode(Opcodes.ATHROW));
        gate.instructions.add(skip);
        gate.instructions.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        gate.instructions.add(new InsnNode(Opcodes.ICONST_0));
        gate.instructions.add(new InsnNode(Opcodes.IRETURN));
        gate.tryCatchBlocks.add(new TryCatchBlockNode(start, endTry, handler, "java/lang/Throwable"));
        gate.maxStack = 5;
        gate.maxLocals = 4;
        node.methods.add(gate);
        FeatureGateTargets.patched(transformedName);
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }
}
