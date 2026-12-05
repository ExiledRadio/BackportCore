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
 * Patch P119 (docs/PATCHES.md): texture edges, as 1.14. Forge's {@code makeBakedQuad} overload that takes an
 * {@code ITransformation} does the work (vanilla's {@code ModelRotation} overload only casts and calls it); its one
 * {@code this.makeQuadVertexData(blockfaceuv, sprite, ...)} call gets its first argument through
 * {@code TextureEdgeHooks.shrink(blockfaceuv, sprite)}: the bytecode {@code aload 0; aload n; aload 4} that starts
 * the call becomes {@code aload 0; aload n; aload 4; invokestatic shrink; aload 4}. No local is written, so the
 * method's frames stay valid. A class whose shape differs is left as it is, with one line in the log.
 */
public final class TextureEdgeTransformer implements IClassTransformer {

    static final String PATCH = "P119";
    private static final String TARGET = "net.minecraft.client.renderer.block.model.FaceBakery";
    private static final String OWNER = "net/minecraft/client/renderer/block/model/FaceBakery";
    private static final String HOOKS = "com/exiledradio/backportcore/render/client/TextureEdgeHooks";
    private static final String UV = "Lnet/minecraft/client/renderer/block/model/BlockFaceUV;";
    private static final String SPRITE = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;";
    private static final String DESC = "(Lorg/lwjgl/util/vector/Vector3f;Lorg/lwjgl/util/vector/Vector3f;"
            + "Lnet/minecraft/client/renderer/block/model/BlockPartFace;" + SPRITE + "Lnet/minecraft/util/EnumFacing;"
            + "Lnet/minecraftforge/common/model/ITransformation;"
            + "Lnet/minecraft/client/renderer/block/model/BlockPartRotation;ZZ)"
            + "Lnet/minecraft/client/renderer/block/model/BakedQuad;";
    private static final String VERTEX_DESC = "(" + UV + SPRITE + "Lnet/minecraft/util/EnumFacing;[F"
            + "Lnet/minecraftforge/common/model/ITransformation;"
            + "Lnet/minecraft/client/renderer/block/model/BlockPartRotation;Z)[I";
    /** The sprite's local: this, posFrom, posTo, face, sprite. */
    private static final int SPRITE_LOCAL = 4;

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET.equals(transformedName)) {
            return basicClass;
        }
        String what = "texture edges pulled in (FaceBakery.makeBakedQuad)";
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "makeBakedQuad", "func_178414_a", DESC);
        if (m == null) {
            Asm.skipped(PATCH, what, "method not found");
            return basicClass;
        }
        List<MethodInsnNode> calls = Asm.privateCalls(m, OWNER, "makeQuadVertexData", "func_188012_a", VERTEX_DESC);
        if (calls.size() != 1) {
            Asm.skipped(PATCH, what, calls.size() + " makeQuadVertexData calls");
            return basicClass;
        }
        // aload 0; aload n (the BlockFaceUV); aload 4 (the sprite), before the call.
        List<AbstractInsnNode> starts = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null && i != calls.get(0); i = i.getNext()) {
            AbstractInsnNode b = next(i);
            AbstractInsnNode c = b == null ? null : next(b);
            if (isLoad(i, 0) && isLoad(b, -1) && isLoad(c, SPRITE_LOCAL)) {
                starts.add(c);
            }
        }
        if (starts.size() != 1) {
            Asm.skipped(PATCH, what, starts.size() + " argument starts found");
            return basicClass;
        }
        InsnList shrink = new InsnList();
        shrink.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "shrink", "(" + UV + SPRITE + ")" + UV, false));
        shrink.add(new VarInsnNode(Opcodes.ALOAD, SPRITE_LOCAL));
        m.instructions.insert(starts.get(0), shrink);
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }

    /** The next real instruction (labels, line numbers and frames skipped). */
    private static AbstractInsnNode next(AbstractInsnNode i) {
        AbstractInsnNode n = i.getNext();
        while (n != null && n.getOpcode() < 0) {
            n = n.getNext();
        }
        return n;
    }

    private static boolean isLoad(AbstractInsnNode i, int var) {
        return i != null && i.getOpcode() == Opcodes.ALOAD && (var < 0 || ((VarInsnNode) i).var == var);
    }
}
