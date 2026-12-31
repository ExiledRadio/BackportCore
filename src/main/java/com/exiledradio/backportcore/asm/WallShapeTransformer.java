package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P485 (docs/PATCHES.md): 1.16's shape for 1.12.2's walls. {@code BlockWall}'s {@code getActualState} and
 * {@code getBoundingBox} keep their code under a new name, and a method in their place passes the answer through
 * {@code block.WallRules}: Mojang's frames mark the parameters unusable by the return, so nothing can be added there.
 * {@code getExtendedState}, which {@code BlockWall} does not have, is added for the tall sides its model draws.
 */
public final class WallShapeTransformer implements IClassTransformer {

    static final String PATCH = "P485";
    private static final String WHAT = "walls of 1.16's shape (BlockWall)";
    private static final String TARGET = "net.minecraft.block.BlockWall";
    private static final String RULES = "com/exiledradio/backportcore/block/WallRules";
    private static final String STATE = "Lnet/minecraft/block/state/IBlockState;";
    private static final String AT = "Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/math/BlockPos;";
    private static final String BOX = "Lnet/minecraft/util/math/AxisAlignedBB;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode actual = Asm.method(node, "getActualState", "func_176221_a", "(" + STATE + AT + ")" + STATE);
        MethodNode box = Asm.method(node, "getBoundingBox", "func_185496_a", "(" + STATE + AT + ")" + BOX);
        MethodNode extended = Asm.method(node, "getExtendedState", "getExtendedState", "(" + STATE + AT + ")" + STATE);
        if (actual == null || box == null || extended != null) {
            Asm.skipped(PATCH, WHAT, actual == null ? "getActualState not found" : box == null ? "getBoundingBox not found"
                    : "BlockWall already overrides getExtendedState");
            return basicClass;
        }
        // actual(answer, world, pos)
        MethodNode m = around(node, actual, "backportcore$actualState");
        load(m, 2, 3);
        call(m, "actual", "(" + STATE + AT + ")" + STATE);
        // outline(answer, state, world, pos)
        m = around(node, box, "backportcore$boundingBox");
        load(m, 1, 2, 3);
        call(m, "outline", "(" + BOX + STATE + AT + ")" + BOX);
        // extended(super's answer, state, world, pos)
        m = new MethodNode(Opcodes.ACC_PUBLIC, "getExtendedState", "(" + STATE + AT + ")" + STATE, null, null);
        load(m, 0, 1, 2, 3);
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.superName, m.name, m.desc, false));
        load(m, 1, 2, 3);
        call(m, "extended", "(" + STATE + STATE + AT + ")" + STATE);
        node.methods.add(m);
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }

    /** Renames a method and adds one of its old name that has just called it, its answer on the stack. */
    private static MethodNode around(ClassNode node, MethodNode old, String newName) {
        MethodNode m = new MethodNode(old.access, old.name, old.desc, null, null);
        old.name = newName;
        old.access = Opcodes.ACC_PRIVATE;
        load(m, 0, 1, 2, 3);
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, newName, old.desc, false));
        node.methods.add(m);
        return m;
    }

    private static void load(MethodNode m, int... locals) {
        for (int local : locals) {
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, local));
        }
    }

    private static void call(MethodNode m, String hook, String desc) {
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, RULES, hook, desc, false));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        m.maxStack = 4;
        m.maxLocals = 4;
    }
}
