package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * The lists the other backports keep per mob and per chunk, {@code new WeakHashMap}, become Core's {@code SafeWeakMap}:
 * Entity Threading calls their event handlers from many threads at once, and a plain one can lock up the server then.
 * Here rather than in each backport, so that it holds for the versions people already have. It has no patch number:
 * it changes classes of the family's own mods ({@code com.exiledradio}), none of the game's.
 */
public final class SafeWeakMapsTransformer implements IClassTransformer {

    private static final String PLAIN = "java/util/WeakHashMap", SAFE = "com/exiledradio/backportcore/util/SafeWeakMap";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !applies(transformedName)) {
            return basicClass;
        }
        ClassReader reader = new ClassReader(basicClass);
        ClassNode node = new ClassNode();
        reader.accept(node, 0);
        int made = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
                if (i.getOpcode() == Opcodes.NEW && PLAIN.equals(((TypeInsnNode) i).desc)) {
                    ((TypeInsnNode) i).desc = SAFE;
                    made++;
                } else if (i.getOpcode() == Opcodes.INVOKESPECIAL && PLAIN.equals(((MethodInsnNode) i).owner)
                        && ("()V".equals(((MethodInsnNode) i).desc) || "(I)V".equals(((MethodInsnNode) i).desc))
                        && !PLAIN.equals(node.superName)) {
                    ((MethodInsnNode) i).owner = SAFE;
                }
            }
        }
        if (made == 0) {
            return basicClass;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** The backports' server code. Terrain asks its per-world lists for every block, and mobs never touch them. */
    static boolean applies(String name) {
        if (!name.startsWith("com.exiledradio.") || name.startsWith("com.exiledradio.backportcore.")
                || name.startsWith("com.exiledradio.multicore.")) {
            return false;
        }
        return !name.contains(".client.") && !name.contains(".terrain.") && !name.contains(".upgrade.") && !name.contains(".asm.");
    }
}
