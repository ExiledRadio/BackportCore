package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

/**
 * Patch P71 (docs/PATCHES.md): 1.16's Entity Distance option. In {@code RenderGlobal.setupTerrain}, the argument of the one
 * {@code Entity.setRenderDistanceWeight} call passes through {@code presentation.versions.Look116.entityDistance}: a value
 * in and a value out, no jump and no new local, so the frames stay valid.
 * An older Nether Update Backport jar patches the same place itself (its coremod sorts before Core's): where its hook call
 * is already there, or its transformer is on the class path, this patch is left out, so the value is never scaled twice.
 */
public final class EntityDistanceTransformer implements IClassTransformer {

    static final String PATCH = "P71";
    private static final String HOOKS = "com/exiledradio/backportcore/presentation/versions/Look116";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.client.renderer.RenderGlobal":
                return entityDistance(basicClass, OlderNetherUpdate.present());
            default:
                return basicClass;
        }
    }

    static byte[] entityDistance(byte[] bytes, boolean legacy) {
        String what = "entity distance (RenderGlobal.setupTerrain)";
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "setupTerrain", "func_174970_a",
                "(Lnet/minecraft/entity/Entity;DLnet/minecraft/client/renderer/culling/ICamera;IZ)V");
        if (m == null) {
            Asm.skipped(PATCH, what, "method not found");
            return bytes;
        }
        if (legacy || OlderNetherUpdate.patched(m)) {
            Asm.skipped(PATCH, what, "an older Nether Update Backport jar patches it");
            return bytes;
        }
        List<MethodInsnNode> calls = Asm.calls(m, Opcodes.INVOKESTATIC, "net/minecraft/entity/Entity",
                "setRenderDistanceWeight", "func_184227_b", "(D)V");
        if (calls.size() != 1) {
            Asm.skipped(PATCH, what, calls.size() + " setRenderDistanceWeight calls, not one");
            return bytes;
        }
        m.instructions.insertBefore(calls.get(0), new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "entityDistance", "(D)D", false));
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }

    /** For the self-test: patches raw class bytes as if no older jar were there, and keeps the recorded state. */
    public static byte[] patchForTest(byte[] bytes) {
        String state = Asm.STATE.get(PATCH);
        byte[] out = entityDistance(bytes, false);
        if (state == null) {
            Asm.STATE.remove(PATCH);
        } else {
            Asm.STATE.put(PATCH, state);
        }
        return out;
    }
}
