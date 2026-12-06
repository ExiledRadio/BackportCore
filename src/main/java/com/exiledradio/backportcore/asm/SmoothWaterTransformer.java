package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Patch P133 (docs/PATCHES.md): smooth water colors. {@code BlockFluidRenderer.renderFluid} gets
 * {@code SmoothWater.begin(world, state, pos, buffer)} at its head and, before each {@code IRETURN}, its result passed
 * through {@code SmoothWater.finish(result)}. The arguments' locals (1 to 4) are read only at the head: the shipped
 * class's ProGuard frames mark them dead (Top) before the last return, so reading them there fails verification.
 * Nothing is stored and no branch is added, so the frames stay valid; the body is left as it is, so OptiFine's or
 * another mod's changes to it still apply.
 */
public final class SmoothWaterTransformer implements IClassTransformer {

    static final String PATCH = "P133";
    private static final String WHAT = "smooth water colors (BlockFluidRenderer.renderFluid)";
    private static final String TARGET = "net.minecraft.client.renderer.BlockFluidRenderer";
    private static final String HOOKS = "com/exiledradio/backportcore/render/client/SmoothWater";
    private static final String BUFFER = "Lnet/minecraft/client/renderer/BufferBuilder;";
    private static final String ARGS = "Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/block/state/IBlockState;"
            + "Lnet/minecraft/util/math/BlockPos;" + BUFFER;
    private static final String DESC = "(" + ARGS + ")Z";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "renderFluid", "func_178270_a", DESC);
        if (m == null || (m.access & Opcodes.ACC_STATIC) != 0) {
            Asm.skipped(PATCH, WHAT, "method not found");
            return basicClass;
        }
        List<AbstractInsnNode> returns = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i.getOpcode() == Opcodes.IRETURN) {
                returns.add(i);
            }
        }
        if (returns.isEmpty()) {
            Asm.skipped(PATCH, WHAT, "no return");
            return basicClass;
        }
        for (AbstractInsnNode ret : returns) {
            m.instructions.insertBefore(ret, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "finish", "(Z)Z", false));
        }
        InsnList begin = new InsnList();
        for (int local = 1; local <= 4; local++) {
            begin.add(new VarInsnNode(Opcodes.ALOAD, local));
        }
        begin.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "begin", "(" + ARGS + ")V", false));
        m.instructions.insert(begin);
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
