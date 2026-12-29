package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P211: a chunk's fluids can be read while another thread empties them. Fluidlogged API 3.3.3's {@code
 * FluidStateCapabilityVanilla} checks a position, then reads it; when the chunk's last waterlogged block goes in
 * between, the client crashed building the chunk's picture ("Tesselating block in world"). Its
 * {@code hasFluidState} and {@code getFluidState} now read through {@code waterlog.fluidlogged.FluidReads}. Writes are left alone.
 */
public final class FluidReadsTransformer implements IClassTransformer {

    static final String PATCH = "P211";
    private static final String WHAT = "a chunk's fluids can be read while they change (Fluidlogged API FluidStateCapabilityVanilla)";
    private static final String TARGET = "git.jbredwards.fluidlogged_api.mod.common.capability.FluidStateCapabilityVanilla";
    private static final String HOOK = "com/exiledradio/backportcore/waterlog/fluidlogged/FluidReads";
    private static final String STATE = "Lgit/jbredwards/fluidlogged_api/api/util/FluidState;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        boolean layers = false;
        boolean lowest = false;
        for (FieldNode f : node.fields) {
            boolean open = (f.access & Opcodes.ACC_PUBLIC) != 0;
            layers |= open && f.name.equals("layers") && f.desc.endsWith("/capability/util/FluidStateLayer;") && f.desc.startsWith("[L");
            lowest |= open && f.name.equals("lowestYPos") && f.desc.equals("C");
        }
        MethodNode has = Asm.method(node, "hasFluidState", "hasFluidState", "(C)Z");
        MethodNode get = Asm.method(node, "getFluidState", "getFluidState", "(C" + STATE + ")" + STATE);
        if (!layers || !lowest || has == null || get == null) {
            Asm.skipped(PATCH, WHAT, "its store is not Fluidlogged API 3.3.x's");
            return basicClass;
        }
        String self = "L" + node.name + ";";
        clear(has);
        has.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        has.instructions.add(new VarInsnNode(Opcodes.ILOAD, 1));
        has.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "has", "(" + self + "C)Z", false));
        has.instructions.add(new InsnNode(Opcodes.IRETURN));
        has.maxStack = 2;
        clear(get);
        get.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        get.instructions.add(new VarInsnNode(Opcodes.ILOAD, 1));
        get.instructions.add(new VarInsnNode(Opcodes.ALOAD, 2));
        get.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "get", "(" + self + "C" + STATE + ")" + STATE, false));
        get.instructions.add(new InsnNode(Opcodes.ARETURN));
        get.maxStack = 3;
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }

    private static void clear(MethodNode m) {
        m.instructions.clear();
        m.tryCatchBlocks.clear();
        if (m.localVariables != null) {
            m.localVariables.clear();
        }
    }
}
