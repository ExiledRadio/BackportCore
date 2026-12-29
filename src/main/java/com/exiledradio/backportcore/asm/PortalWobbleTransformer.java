package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P70 (docs/PATCHES.md): 1.16.2's Distortion Effects option scales the nether portal's wobble. In
 * {@code EntityRenderer.setupCameraTransform}, the wobble's strength
 * {@code f1 = prevTimeInPortal + (timeInPortal - prevTimeInPortal) * partialTicks} passes through
 * {@code presentation.versions.Look116.portalWobble} before it is stored: a value in and a value out, no jump and no new
 * local, so the frames stay valid.
 * An older Nether Update Backport jar patches the same place itself (its coremod sorts before Core's): where its hook call
 * is already there, or its transformer is on the class path, this patch is left out, so the value is never scaled twice.
 */
public final class PortalWobbleTransformer implements IClassTransformer {

    static final String PATCH = "P70";
    private static final String HOOKS = "com/exiledradio/backportcore/presentation/versions/Look116";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.client.renderer.EntityRenderer":
                return portalWobble(basicClass, OlderNetherUpdate.present());
            default:
                return basicClass;
        }
    }

    static byte[] portalWobble(byte[] bytes, boolean legacy) {
        String what = "distortion effects (EntityRenderer.setupCameraTransform)";
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "setupCameraTransform", "func_78479_a", "(FI)V");
        if (m == null) {
            Asm.skipped(PATCH, what, "method not found");
            return bytes;
        }
        if (legacy || OlderNetherUpdate.patched(m)) {
            Asm.skipped(PATCH, what, "an older Nether Update Backport jar patches it");
            return bytes;
        }
        // The one FSTORE that ends the expression starting at the first read of prevTimeInPortal.
        AbstractInsnNode store = null;
        int reads = 0;
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i instanceof FieldInsnNode && i.getOpcode() == Opcodes.GETFIELD && isPrevTimeInPortal((FieldInsnNode) i)) {
                reads++;
                if (reads == 1) {
                    for (AbstractInsnNode j = i.getNext(); j != null; j = j.getNext()) {
                        if (j.getOpcode() == Opcodes.FSTORE) {
                            store = j;
                            break;
                        }
                        if (j instanceof MethodInsnNode || j.getOpcode() < 0 && !(j instanceof LineNumberNode)) {
                            break;
                        }
                    }
                }
            }
        }
        if (reads != 2 || !(store instanceof VarInsnNode)) {
            Asm.skipped(PATCH, what, "not of the expected shape (prevTimeInPortal read " + reads + " times)");
            return bytes;
        }
        m.instructions.insertBefore(store, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "portalWobble", "(F)F", false));
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }

    private static boolean isPrevTimeInPortal(FieldInsnNode f) {
        return Asm.named(f.name, "prevTimeInPortal", "field_71080_cy") && "F".equals(f.desc);
    }

    /** For the self-test: patches raw class bytes as if no older jar were there, and keeps the recorded state. */
    public static byte[] patchForTest(byte[] bytes) {
        String state = Asm.STATE.get(PATCH);
        byte[] out = portalWobble(bytes, false);
        if (state == null) {
            Asm.STATE.remove(PATCH);
        } else {
            Asm.STATE.put(PATCH, state);
        }
        return out;
    }
}
