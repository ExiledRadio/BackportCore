package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patches P186 and P187 (docs/PATCHES.md): mobs' paths lead through open doors, and doors that open by hand are wooden
 * doors to mobs.
 *
 * <ul>
 *   <li>P186, {@code WalkNodeProcessor.getPathNodeTypeRaw}: the block state it read passes through
 *       {@code entity.DoorPath.state(state, world, x, y, z)}, and its material comes from {@code DoorPath.material}.</li>
 *   <li>P187, {@code EntityAIDoorInteract.getBlockDoor} (zombies and vindicators break, villagers open): the same
 *       material.</li>
 * </ul>
 */
public final class DoorPathTransformer implements IClassTransformer {

    static final String PATCH = "P186";
    private static final String WHAT = "mobs path through open doors (WalkNodeProcessor.getPathNodeTypeRaw)";
    static final String TASK_PATCH = "P187";
    private static final String TASK = "mobs use doors that open by hand (EntityAIDoorInteract.getBlockDoor)";
    private static final String HOOKS = "com/exiledradio/backportcore/entity/DoorPath";
    private static final String MATERIAL = "Lnet/minecraft/block/material/Material;";
    private static final String STATE = "Lnet/minecraft/block/state/IBlockState;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        if ("net.minecraft.entity.ai.EntityAIDoorInteract".equals(transformedName)) {
            return task(basicClass);
        }
        return "net.minecraft.pathfinding.WalkNodeProcessor".equals(transformedName) ? path(basicClass) : basicClass;
    }

    private static byte[] task(byte[] bytes) {
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "getBlockDoor", "func_179506_a", "(Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/block/BlockDoor;");
        if (m == null || !material(m)) {
            Asm.skipped(TASK_PATCH, TASK, "getBlockDoor or its material not found");
            return bytes;
        }
        Asm.applied(TASK_PATCH, TASK);
        return Asm.write(node);
    }

    /** Takes the method's one {@code getMaterial} from {@code DoorPath.material}. */
    private static boolean material(MethodNode m) {
        MethodInsnNode found = null;
        for (AbstractInsnNode i : m.instructions.toArray()) {
            if (i instanceof MethodInsnNode && ("()" + MATERIAL).equals(((MethodInsnNode) i).desc)
                    && Asm.named(((MethodInsnNode) i).name, "getMaterial", "func_185904_a")) {
                if (found != null) {
                    return false;
                }
                found = (MethodInsnNode) i;
            }
        }
        if (found == null) {
            return false;
        }
        m.instructions.set(found, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "material", "(" + STATE + ")" + MATERIAL, false));
        return true;
    }

    private static byte[] path(byte[] basicClass) {
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "getPathNodeTypeRaw", "func_189553_b",
                "(Lnet/minecraft/world/IBlockAccess;III)Lnet/minecraft/pathfinding/PathNodeType;");
        VarInsnNode stored = m == null ? null : firstState(m);
        if (stored == null || !material(m)) {
            Asm.skipped(PATCH, WHAT, "the block state it reads or its material not found");
            return basicClass;
        }
        InsnList in = new InsnList();
        in.add(new VarInsnNode(Opcodes.ALOAD, stored.var));
        in.add(new VarInsnNode(Opcodes.ALOAD, 1));
        in.add(new VarInsnNode(Opcodes.ILOAD, 2));
        in.add(new VarInsnNode(Opcodes.ILOAD, 3));
        in.add(new VarInsnNode(Opcodes.ILOAD, 4));
        in.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "state",
                "(" + STATE + "Lnet/minecraft/world/IBlockAccess;III)" + STATE, false));
        in.add(new VarInsnNode(Opcodes.ASTORE, stored.var));
        m.instructions.insert(stored, in);
        m.maxStack = Math.max(m.maxStack, 5);
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }

    /** @return the store of the first block state a call gives, or null */
    private static VarInsnNode firstState(MethodNode m) {
        for (AbstractInsnNode i : m.instructions.toArray()) {
            if (i instanceof MethodInsnNode && ((MethodInsnNode) i).desc.endsWith(")" + STATE)) {
                return i.getNext() != null && i.getNext().getOpcode() == Opcodes.ASTORE ? (VarInsnNode) i.getNext() : null;
            }
        }
        return null;
    }
}
