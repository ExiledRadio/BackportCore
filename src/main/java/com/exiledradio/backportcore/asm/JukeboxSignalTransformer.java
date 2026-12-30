package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P41 (docs/PATCHES.md): a jukebox's comparator signal for discs added after 1.12.2.
 * {@code BlockJukebox.getComparatorInputOverride} starts with
 * {@code if (JukeboxSignal.has(world, pos)) return JukeboxSignal.signal(world, pos);} (one branch, an {@code F_SAME}
 * frame at the head, where the locals are exactly the parameters).
 *
 * <p>Patch P192: today's jukebox gives a signal of 15 while it plays. {@code canProvidePower}, {@code getWeakPower} and
 * Forge's {@code isSideSolid} pass their answer through {@code mechanics.Jukeboxes}: 1.12.2's {@code BlockJukebox} has
 * none of them, so they are added as {@code return hook(super.x(...), ...)}; where another mod's patch added them
 * (Wild Update Backport's P5, which runs first) the hook goes before each of its returns. No branch, no frame.
 */
public final class JukeboxSignalTransformer implements IClassTransformer {

    static final String PATCH = "P41";
    static final String SIGNAL = "P192";
    private static final String SIGNAL_WHAT = "jukebox signal while playing (BlockJukebox.getWeakPower)";
    private static final String PLAYER = "com/exiledradio/backportcore/mechanics/Jukeboxes";
    private static final String STATE = "Lnet/minecraft/block/state/IBlockState;";
    private static final String AT = "Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/math/BlockPos;";
    private static final String WHAT = "jukebox comparator signal (BlockJukebox.getComparatorInputOverride)";
    private static final String TARGET = "net.minecraft.block.BlockJukebox";
    private static final String DESC = "(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;)I";
    private static final String HOOK = "com/exiledradio/backportcore/mechanics/JukeboxSignal";
    private static final String HOOK_DESC = "(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;)";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "getComparatorInputOverride", "func_180641_l", DESC);
        if (m == null) {
            Asm.skipped(PATCH, WHAT, "method not found");
            return basicClass;
        }
        // Dev names or SRG names, as the class itself has them.
        boolean mcp = "getComparatorInputOverride".equals(m.name);
        through(node, mcp ? "canProvidePower" : "func_149744_f", "(" + STATE + ")Z", "isSource", "(Z)Z", false);
        through(node, mcp ? "getWeakPower" : "func_180656_a", "(" + STATE + AT + "Lnet/minecraft/util/EnumFacing;)I",
                "power", "(I" + AT + ")I", true);
        through(node, "isSideSolid", "(" + STATE + AT + "Lnet/minecraft/util/EnumFacing;)Z", "sideSolid", "(Z)Z", false);
        Asm.applied(SIGNAL, SIGNAL_WHAT);
        LabelNode vanilla = new LabelNode();
        InsnList head = new InsnList();
        head.add(new VarInsnNode(Opcodes.ALOAD, 2));
        head.add(new VarInsnNode(Opcodes.ALOAD, 3));
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "has", HOOK_DESC + "Z", false));
        head.add(new JumpInsnNode(Opcodes.IFEQ, vanilla));
        head.add(new VarInsnNode(Opcodes.ALOAD, 2));
        head.add(new VarInsnNode(Opcodes.ALOAD, 3));
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "signal", HOOK_DESC + "I", false));
        head.add(new InsnNode(Opcodes.IRETURN));
        head.add(vanilla);
        head.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        m.instructions.insert(head);
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }

    /** P192: the method's answer goes through a hook; the method is added when the class has none. */
    private static void through(ClassNode node, String name, String desc, String hook, String hookDesc, boolean at) {
        MethodNode m = Asm.method(node, name, name, desc);
        if (m == null) {
            m = new MethodNode(Opcodes.ACC_PUBLIC, name, desc, null, null);
            int args = Type.getArgumentTypes(desc).length;
            for (int i = 0; i <= args; i++) {
                m.instructions.add(new VarInsnNode(Opcodes.ALOAD, i));
            }
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.superName, name, desc, false));
            m.instructions.add(new InsnNode(Opcodes.IRETURN));
            node.methods.add(m);
        }
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.IRETURN) {
                InsnList call = new InsnList();
                if (at) {
                    call.add(new VarInsnNode(Opcodes.ALOAD, 2));
                    call.add(new VarInsnNode(Opcodes.ALOAD, 3));
                }
                call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, PLAYER, hook, hookDesc, false));
                m.instructions.insertBefore(insn, call);
            }
        }
    }
}
