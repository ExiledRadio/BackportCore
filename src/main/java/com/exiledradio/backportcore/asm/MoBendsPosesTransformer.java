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
 * Patch P437: Mo' Bends poses every player itself, and knows nothing of the swimming pose: a swimmer (0.6 tall) counts as
 * under water only with water two blocks above their feet, so near the surface it drew them standing, treading water, far
 * out of their own box; a crawler it drew walking. A player Core has in such a pose is left to Core for that draw
 * ({@code pose.client.MoBendsPoses}, asked at the head of its {@code EntityRenderHandler.beforeLivingRender}); all else
 * stays Mo' Bends'.
 */
public final class MoBendsPosesTransformer implements IClassTransformer {

    /** The patch's id, for {@link Asm#state}. */
    public static final String PATCH = "P437";
    private static final String WHAT = "swimmers and crawlers with Mo' Bends";
    private static final String EVENT = "(Lnet/minecraftforge/client/event/RenderLivingEvent$Pre;)";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !"goblinbob.mobends.core.client.event.EntityRenderHandler".equals(transformedName)) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode before = Asm.method(node, "beforeLivingRender", "beforeLivingRender", EVENT + "V");
        MethodNode after = Asm.method(node, "afterLivingRender", "afterLivingRender", "(Lnet/minecraftforge/client/event/RenderLivingEvent$Post;)V");
        // Its matrix is pushed before the draw and popped after it; the hook pushes in its place.
        if (before == null || after == null || pushes(before) != 1 || pops(after) != 1) {
            Asm.skipped(PATCH, WHAT, "unexpected shape");
            return basicClass;
        }
        LabelNode go = new LabelNode();
        InsnList hook = new InsnList();
        hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
        hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/exiledradio/backportcore/pose/client/MoBendsPoses", "takes", EVENT + "Z", false));
        hook.add(new JumpInsnNode(Opcodes.IFEQ, go));
        hook.add(new InsnNode(Opcodes.RETURN));
        hook.add(go);
        hook.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        before.instructions.insert(hook);
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }

    private static int pushes(MethodNode m) {
        return Asm.calls(m, Opcodes.INVOKESTATIC, "net/minecraft/client/renderer/GlStateManager", "pushMatrix", "func_179094_E", "()V").size();
    }

    private static int pops(MethodNode m) {
        return Asm.calls(m, Opcodes.INVOKESTATIC, "net/minecraft/client/renderer/GlStateManager", "popMatrix", "func_179121_F", "()V").size();
    }
}
