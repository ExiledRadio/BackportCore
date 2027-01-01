package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

/**
 * Patch P497 (docs/PATCHES.md): 1.21.6's fog over the blocks. {@code RenderGlobal.renderBlockLayer} calls
 * {@code PresentationHooks.terrainFogBegin()} right before its {@code renderContainer.renderChunkLayer(layer)} and
 * {@code terrainFogEnd()} right after it.
 */
public final class TerrainFogTransformer implements IClassTransformer {

    static final String PATCH = "P497";
    private static final String WHAT = "modern fog over the blocks (RenderGlobal.renderBlockLayer)";
    private static final String GLOBAL = "net.minecraft.client.renderer.RenderGlobal";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!GLOBAL.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode layer = Asm.method(node, "renderBlockLayer", "func_174982_a", "(Lnet/minecraft/util/BlockRenderLayer;)V");
        if (layer == null) {
            Asm.skipped(PATCH, WHAT, "renderBlockLayer(BlockRenderLayer) not found");
            return basicClass;
        }
        List<MethodInsnNode> calls = Asm.calls(layer, Opcodes.INVOKEVIRTUAL, "net/minecraft/client/renderer/ChunkRenderContainer",
                "renderChunkLayer", "func_178001_a", "(Lnet/minecraft/util/BlockRenderLayer;)V");
        if (calls.size() != 1) {
            Asm.skipped(PATCH, WHAT, "unexpected shape (" + calls.size() + " renderChunkLayer calls)");
            return basicClass;
        }
        layer.instructions.insertBefore(calls.get(0), hook("terrainFogBegin"));
        layer.instructions.insert(calls.get(0), hook("terrainFogEnd"));
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }

    private static MethodInsnNode hook(String name) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, Asm.PRESENTATION_HOOKS, name, "()V", false);
    }
}
