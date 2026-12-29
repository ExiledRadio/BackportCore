package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

/**
 * Patch P60 (docs/PATCHES.md): F3's profiler pie. {@code Minecraft.runGameLoop}'s one call of its private
 * {@code displayDebugInfo(long)} becomes {@code PresentationHooks.profilerPie(minecraft, elapsed)}.
 * A class whose shape is not the expected one is left unchanged (logged), never half-patched.
 */
public final class ProfilerPieTransformer implements IClassTransformer {

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.client.Minecraft":
                return profilerPie(basicClass);
            default:
                return basicClass;
        }
    }

    private static byte[] profilerPie(byte[] bytes) {
        String what = "profiler pie (Minecraft.runGameLoop)";
        ClassNode node = Asm.read(bytes);
        MethodNode loop = Asm.method(node, "runGameLoop", "func_71411_J", "()V");
        if (loop == null) {
            Asm.skipped("P60", what, "runGameLoop not found");
            return bytes;
        }
        String mc = "net/minecraft/client/Minecraft";
        List<MethodInsnNode> calls = Asm.privateCalls(loop, mc, "displayDebugInfo", "func_71366_a", "(J)V");
        if (calls.size() != 1) {
            Asm.skipped("P60", what, "unexpected shape (" + calls.size() + " displayDebugInfo calls)");
            return bytes;
        }
        loop.instructions.set(calls.get(0), new MethodInsnNode(Opcodes.INVOKESTATIC, Asm.PRESENTATION_HOOKS,
                "profilerPie", "(L" + mc + ";J)V", false));
        Asm.applied("P60", what);
        return Asm.write(node);
    }
}
