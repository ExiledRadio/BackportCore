package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Patch P95 (docs/PATCHES.md): water does not wash away a dry door, standing sign, ladder or sugar cane, as in 1.12.2
 * ({@code BlockDynamicLiquid.isBlocked}) and current Java. Fluidlogged API 3.3.3's flow ({@code
 * ISpecializedFluidNeighborInfo$Vanilla.canDisplaceI}) has vanilla's check the wrong way round: those four answer
 * "displaceable". Its own list waterlogs doors, signs and ladders, so that only shows for one that holds no water: a
 * family door, a vanilla door under {@code waterlogging.vanillaBlocks} VANILLA or SNEAK, and sugar cane. The patch turns that one {@code
 * return true} into {@code return false}; every other block is answered as before.
 */
public final class FluidDisplaceTransformer implements IClassTransformer {

    static final String PATCH = "P95";
    private static final String WHAT = "water stops at dry doors, signs, ladders and sugar cane (Fluidlogged API canDisplaceI)";
    private static final String TARGET = "git.jbredwards.fluidlogged_api.mod.common.fluid.util.ISpecializedFluidNeighborInfo$Vanilla";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        for (MethodNode m : node.methods) {
            if (!"canDisplaceI".equals(m.name) || !"(III)Z".equals(m.desc)) {
                continue;
            }
            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() != Opcodes.INSTANCEOF || !"net/minecraft/block/BlockDoor".equals(((TypeInsnNode) insn).desc)) {
                    continue;
                }
                AbstractInsnNode jump = next(insn);
                if (jump == null || jump.getOpcode() != Opcodes.IFNE) {
                    break;
                }
                AbstractInsnNode target = next(((JumpInsnNode) jump).label);
                AbstractInsnNode ret = target == null ? null : next(target);
                if (target != null && target.getOpcode() == Opcodes.ALOAD && ret instanceof MethodInsnNode
                        && ret.getOpcode() == Opcodes.INVOKESTATIC && "displaced".equals(((MethodInsnNode) ret).name)) {
                    // Tricky Trials Backport's P25 got here first: its hook answers "dry" only for its own doors.
                    // Core's answer covers every door, sign, ladder and sugar cane, so the hook's call goes.
                    AbstractInsnNode after = next(ret);
                    if (after == null || after.getOpcode() != Opcodes.IRETURN) {
                        break;
                    }
                    m.instructions.remove(ret);
                    ret = after;
                }
                if (target == null || (target.getOpcode() != Opcodes.ICONST_1 && target.getOpcode() != Opcodes.ALOAD)
                        || ret == null || ret.getOpcode() != Opcodes.IRETURN) {
                    break;
                }
                m.instructions.set(target, new InsnNode(Opcodes.ICONST_0));
                Asm.applied(PATCH, WHAT);
                return Asm.write(node);
            }
            Asm.skipped(PATCH, WHAT, "canDisplaceI is not Fluidlogged API 3.3.x's (no door check returning true)");
            return basicClass;
        }
        Asm.skipped(PATCH, WHAT, "no canDisplaceI(III)Z");
        return basicClass;
    }

    /** @return the next instruction that is not a label, frame or line number */
    private static AbstractInsnNode next(AbstractInsnNode insn) {
        AbstractInsnNode n = insn.getNext();
        while (n != null && n.getOpcode() < 0) {
            n = n.getNext();
        }
        return n;
    }
}
