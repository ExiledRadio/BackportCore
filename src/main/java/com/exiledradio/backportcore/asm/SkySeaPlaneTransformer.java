package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

/**
 * Patch P498 (docs/PATCHES.md): the dark blue plane at sea level that ends 1.12.2's sky. In {@code RenderGlobal.renderSky}
 * it is what gets drawn after {@code provider.isSkyColored()} picked its color: a display list, or with OptiFine a vertex
 * buffer when those are on. The list's call stays where it is, for mods that hook it (Voxtavium), and only gets its list
 * from {@code PresentationHooks.skySeaPlane}; the buffer goes to that hook instead.
 */
public final class SkySeaPlaneTransformer implements IClassTransformer {

    static final String PATCH = "P498";
    private static final String WHAT = "no blue plane under the horizon (RenderGlobal.renderSky)";
    private static final String GLOBAL = "net.minecraft.client.renderer.RenderGlobal";
    private static final String BUFFER = "net/minecraft/client/renderer/vertex/VertexBuffer";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!GLOBAL.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode sky = Asm.method(node, "renderSky", "func_174976_a", "(FI)V");
        if (sky == null) {
            Asm.skipped(PATCH, WHAT, "renderSky(float, int) not found");
            return basicClass;
        }
        List<MethodInsnNode> colored = Asm.calls(sky, Opcodes.INVOKEVIRTUAL, "net/minecraft/world/WorldProvider", "isSkyColored", "func_76561_g", "()Z");
        int planes = colored.size() == 1 ? leaveOut(sky, colored.get(0)) : 0;
        if (planes == 0) {
            Asm.skipped(PATCH, WHAT, "unexpected shape (" + colored.size() + " isSkyColored calls, no plane after them)");
            return basicClass;
        }
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }

    /** Puts the hooks at every draw after {@code start}. @return how many there were */
    private static int leaveOut(MethodNode sky, MethodInsnNode start) {
        List<MethodInsnNode> lists = Asm.calls(sky, Opcodes.INVOKESTATIC, "net/minecraft/client/renderer/GlStateManager", "callList", "func_179148_o", "(I)V");
        List<MethodInsnNode> buffers = Asm.calls(sky, Opcodes.INVOKEVIRTUAL, BUFFER, "drawArrays", "func_177358_a", "(I)V");
        int from = sky.instructions.indexOf(start);
        int found = 0;
        for (MethodInsnNode draw : lists) {
            if (sky.instructions.indexOf(draw) > from) {
                sky.instructions.insertBefore(draw, new MethodInsnNode(Opcodes.INVOKESTATIC, Asm.PRESENTATION_HOOKS, "skySeaPlane", "(I)I", false));
                found++;
            }
        }
        for (MethodInsnNode draw : buffers) {
            if (sky.instructions.indexOf(draw) > from) {
                sky.instructions.set(draw, new MethodInsnNode(Opcodes.INVOKESTATIC, Asm.PRESENTATION_HOOKS, "skySeaPlane", "(L" + BUFFER + ";I)V", false));
                found++;
            }
        }
        return found;
    }
}
