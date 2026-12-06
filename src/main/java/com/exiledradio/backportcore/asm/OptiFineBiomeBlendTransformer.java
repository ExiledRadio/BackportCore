package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Patch P68b (docs/PATCHES.md): Biome Blend with OptiFine. OptiFine draws water, and grass and leaves while a Custom
 * Colors pack colors them, with its own {@code CustomColors.getSmoothColorMultiplier} (its Smooth Biomes, on by
 * default and with no button in 1.12.2's HD U G5) instead of {@code BiomeColorHelper}, so P68 never reaches them. That
 * method averages the 3x3 columns {@code x - 1 .. x + 1} and {@code z - 1 .. z + 1} and divides each channel by 9: the
 * four {@code ICONST_1} before an {@code ISUB} or {@code IADD} become {@code BiomeBlend.high()} (the radius) and the
 * three {@code BIPUSH 9} before an {@code IDIV} become {@code BiomeBlend.count()}, as P68 does to vanilla. The same
 * stack, so the frames stay valid. Its colormaps (a resource pack's {@code colormap/water.png}) are still what is
 * averaged.
 */
public final class OptiFineBiomeBlendTransformer implements IClassTransformer {

    static final String PATCH = "P68b";
    private static final String WHAT = "Biome Blend with OptiFine (CustomColors.getSmoothColorMultiplier)";
    private static final String TARGET = "net.optifine.CustomColors";
    private static final String HOOKS = "com/exiledradio/backportcore/presentation/versions/BiomeBlend";

    @Override
    public byte[] transform(String name, String transformedName, byte[] bytes) {
        if (bytes == null || !TARGET.equals(transformedName)) {
            return bytes;
        }
        ClassNode node = Asm.read(bytes);
        MethodNode method = null;
        for (MethodNode m : node.methods) {
            if (m.name.equals("getSmoothColorMultiplier") && m.desc.endsWith(")I")) {
                if (method != null) {
                    Asm.skipped(PATCH, WHAT, "more than one getSmoothColorMultiplier");
                    return bytes;
                }
                method = m;
            }
        }
        if (method == null) {
            Asm.skipped(PATCH, WHAT, "method not found");
            return bytes;
        }
        List<AbstractInsnNode> ones = new ArrayList<AbstractInsnNode>();
        List<AbstractInsnNode> nines = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            AbstractInsnNode next = insn.getNext();
            if (next == null) {
                continue;
            }
            if (insn.getOpcode() == Opcodes.ICONST_1 && (next.getOpcode() == Opcodes.ISUB || next.getOpcode() == Opcodes.IADD)) {
                ones.add(insn);
            } else if (insn.getOpcode() == Opcodes.BIPUSH && ((IntInsnNode) insn).operand == 9 && next.getOpcode() == Opcodes.IDIV) {
                nines.add(insn);
            }
        }
        if (ones.size() != 4 || nines.size() != 3) {
            Asm.skipped(PATCH, WHAT, "not OptiFine's 3x3 average (bounds " + ones.size() + ", divisors " + nines.size() + ")");
            return bytes;
        }
        for (AbstractInsnNode insn : ones) {
            method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "high", "()I", false));
        }
        for (AbstractInsnNode insn : nines) {
            method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "count", "()I", false));
        }
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
