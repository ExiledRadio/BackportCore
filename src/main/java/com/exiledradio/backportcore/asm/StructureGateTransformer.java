package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.nio.charset.StandardCharsets;

/**
 * Patch P160 (docs/PATCHES.md): data packs replace vanilla structures (W1). Every class that defines
 * {@code MapGenStructure.canSpawnStructureAtCoords(II)Z} or {@code getNearestStructurePos(World, BlockPos, boolean)},
 * 1.12.2's and any mod's, gets its own method renamed (private) and a new one in its place that calls it and passes
 * the answer through {@code structure.StructureOverrides.canSpawn(result, this, x, z)} or
 * {@code nearest(result, this, world, pos)}. The new method is straight-line code, so it needs no stack map frames,
 * and the renamed one keeps its own; a subclass's {@code super} call reaches the wrapped method. With no override
 * the hooks hand back the answer they were given.
 */
public final class StructureGateTransformer implements IClassTransformer {

    static final String PATCH = "P160";
    private static final String WHAT = "data pack structures replace vanilla ones (MapGenStructure starts and nearest)";
    private static final String HOOK = "com/exiledradio/backportcore/structure/StructureOverrides";

    private static final String SPAWN_MCP = "canSpawnStructureAtCoords";
    private static final String SPAWN_SRG = "func_75047_a";
    private static final String SPAWN_DESC = "(II)Z";
    private static final String NEAREST_MCP = "getNearestStructurePos";
    private static final String NEAREST_SRG = "func_180706_b";
    private static final String NEAREST_DESC = "(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Z)Lnet/minecraft/util/math/BlockPos;";

    private static final byte[][] NEEDLES = {
            bytes(SPAWN_MCP), bytes(SPAWN_SRG), bytes(NEAREST_MCP), bytes(NEAREST_SRG)};

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null || transformedName.startsWith("com.exiledradio.backportcore.asm.")
                || !mentions(basicClass)) {
            return basicClass;
        }
        ClassNode node;
        try {
            node = Asm.read(basicClass);
        } catch (RuntimeException e) {
            return basicClass;
        }
        if ((node.access & Opcodes.ACC_INTERFACE) != 0) {
            return basicClass;
        }
        boolean changed = wrap(node, SPAWN_MCP, SPAWN_SRG, SPAWN_DESC, "backportcore$canSpawn", false);
        changed |= wrap(node, NEAREST_MCP, NEAREST_SRG, NEAREST_DESC, "backportcore$nearest", true);
        if (!changed) {
            return basicClass;
        }
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }

    /** A quick look at the constant pool's bytes before the class is read. */
    private static boolean mentions(byte[] b) {
        for (byte[] needle : NEEDLES) {
            if (indexOf(b, needle) >= 0) {
                return true;
            }
        }
        return false;
    }

    private static int indexOf(byte[] hay, byte[] needle) {
        byte first = needle[0];
        int last = hay.length - needle.length;
        outer:
        for (int i = 0; i <= last; i++) {
            if (hay[i] != first) {
                continue;
            }
            for (int j = 1; j < needle.length; j++) {
                if (hay[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }

    private static boolean wrap(ClassNode node, String mcp, String srg, String desc, String renamed, boolean nearest) {
        MethodNode m = Asm.method(node, mcp, srg, desc);
        if (m == null || (m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC | Opcodes.ACC_NATIVE)) != 0) {
            return false;
        }
        for (MethodNode other : node.methods) {
            if (renamed.equals(other.name)) {
                return false;
            }
        }
        String original = m.name;
        int access = m.access;
        m.name = renamed;
        m.access = (access & ~(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PRIVATE;
        // A private method cannot be final-overridden or bridged; drop the flags that no longer mean anything.
        m.access &= ~Opcodes.ACC_FINAL;

        MethodNode w = new MethodNode(access & ~Opcodes.ACC_SYNCHRONIZED, original, desc, m.signature,
                m.exceptions == null ? null : m.exceptions.toArray(new String[0]));
        if ((access & Opcodes.ACC_SYNCHRONIZED) != 0) {
            // The renamed method keeps the lock; the hook runs outside it.
            m.access |= Opcodes.ACC_SYNCHRONIZED;
        }
        if (!nearest) {
            w.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            w.instructions.add(new VarInsnNode(Opcodes.ILOAD, 1));
            w.instructions.add(new VarInsnNode(Opcodes.ILOAD, 2));
            w.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, renamed, desc, false));
            w.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            w.instructions.add(new VarInsnNode(Opcodes.ILOAD, 1));
            w.instructions.add(new VarInsnNode(Opcodes.ILOAD, 2));
            w.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "canSpawn", "(ZLjava/lang/Object;II)Z", false));
            w.instructions.add(new InsnNode(Opcodes.IRETURN));
        } else {
            w.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            w.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
            w.instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
            w.instructions.add(new VarInsnNode(Opcodes.ILOAD, 3));
            w.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, renamed, desc, false));
            w.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            w.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
            w.instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
            w.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "nearest",
                    "(Lnet/minecraft/util/math/BlockPos;Ljava/lang/Object;Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;)"
                            + "Lnet/minecraft/util/math/BlockPos;", false));
            w.instructions.add(new InsnNode(Opcodes.ARETURN));
        }
        node.methods.add(w);
        return true;
    }
}
