package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Patch P138: the terrain's visibility search passes through render chunks not built yet. {@code RenderGlobal.setupTerrain}
 * walks out from the camera and only steps out of a render chunk through faces its built geometry connects
 * ({@code CompiledChunk.isVisible}); one not built yet is {@code CompiledChunk.DUMMY}, whose {@code isVisible} is
 * {@code false}, so the search stops there and nothing behind it is queued. Flying fast, a new column fills one render
 * chunk per build down from the camera: below the player, land that has arrived shows as holes for up to a second
 * (measured with OptiFine at every Chunk Updates setting, the same with and without Core's light engine).
 *
 * <p>The one change: {@code DUMMY}'s {@code isVisible} (the anonymous {@code CompiledChunk$1}) returns
 * {@code render.client.ChunkSearchHooks.unbuiltVisible()} instead of {@code false}: the value of
 * {@code rendering.searchUnbuilt} (off by default: about a third fewer holes low on the screen, about 7% fewer frames). Only the constant is replaced, so the class keeps its frames. OptiFine's
 * {@code setupTerrain} asks the same method, so it applies with OptiFine too.
 */
public final class ChunkSearchTransformer implements IClassTransformer {

    static final String PATCH = "P138";
    private static final String TARGET = "net.minecraft.client.renderer.chunk.CompiledChunk$1";
    private static final String HOOKS = "com/exiledradio/backportcore/render/client/ChunkSearchHooks";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        String what = "the visibility search passes unbuilt render chunks (CompiledChunk.DUMMY.isVisible)";
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "isVisible", "func_178495_a",
                "(Lnet/minecraft/util/EnumFacing;Lnet/minecraft/util/EnumFacing;)Z");
        if (m == null) {
            Asm.skipped(PATCH, what, "method not found");
            return basicClass;
        }
        AbstractInsnNode constant = null;
        int count = 0;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.ICONST_0 && insn.getNext() != null && insn.getNext().getOpcode() == Opcodes.IRETURN) {
                constant = insn;
                count++;
            }
        }
        if (count != 1) {
            Asm.skipped(PATCH, what, count + " return false");
            return basicClass;
        }
        m.instructions.set(constant, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "unbuiltVisible", "()Z", false));
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }
}
