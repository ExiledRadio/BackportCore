package com.exiledradio.backportcore.asm;

import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Whether a Nether Update Backport before 1.1.2 is installed, which still has its own copy of P70 and P71
 * ({@link PortalWobbleTransformer}, {@link EntityDistanceTransformer}). It moved to Core in 1.4.7.
 */
final class OlderNetherUpdate {

    private static final String TRANSFORMER = "com/exiledradio/netherupdatebackport/asm/LookTransformer.class";
    private static final String HOOKS = "com/exiledradio/netherupdatebackport/lookfeel/LookHooks";

    private OlderNetherUpdate() {
    }

    /** @return true while its transformer is on the class path (looked up as a resource, never loaded) */
    static boolean present() {
        ClassLoader loader = OlderNetherUpdate.class.getClassLoader();
        return loader != null && loader.getResource(TRANSFORMER) != null;
    }

    /** @return true when the method already calls its hooks */
    static boolean patched(MethodNode m) {
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i instanceof MethodInsnNode && HOOKS.equals(((MethodInsnNode) i).owner)) {
                return true;
            }
        }
        return false;
    }
}
