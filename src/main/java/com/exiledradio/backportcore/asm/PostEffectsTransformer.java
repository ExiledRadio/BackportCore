package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

/**
 * Patch P193 (docs/PATCHES.md): where 26.4 draws post effects ({@code GameRenderer.applyPostEffects}).
 * {@code EntityRenderer.updateCameraAndRender} calls {@code PostEffectsClient.draw()} right after its one
 * {@code RenderGlobal.renderEntityOutlineFramebuffer()}: the world, the hand and the outlines are drawn, a spectated
 * mob's shader and the GUI are not. Nothing on the stack, no local read, no frame.
 */
public final class PostEffectsTransformer implements IClassTransformer {

    static final String PATCH = "P193";
    private static final String WHAT = "post effects (EntityRenderer.updateCameraAndRender)";
    private static final String TARGET = "net.minecraft.client.renderer.EntityRenderer";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "updateCameraAndRender", "func_181560_a", "(FJ)V");
        if (m == null) {
            Asm.skipped(PATCH, WHAT, "updateCameraAndRender(FJ)V not found");
            return basicClass;
        }
        List<MethodInsnNode> outline = Asm.calls(m, Opcodes.INVOKEVIRTUAL, null, "renderEntityOutlineFramebuffer", "func_174975_c", "()V");
        if (outline.size() != 1) {
            Asm.skipped(PATCH, WHAT, "unexpected shape (" + outline.size() + " renderEntityOutlineFramebuffer calls)");
            return basicClass;
        }
        m.instructions.insert(outline.get(0), new MethodInsnNode(Opcodes.INVOKESTATIC,
                "com/exiledradio/backportcore/mcfunction/client/PostEffectsClient", "draw", "()V", false));
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
