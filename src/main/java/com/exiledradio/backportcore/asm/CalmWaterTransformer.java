package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P272 (docs/PATCHES.md): still water with nowhere to flow stays still when a neighbor changes ({@code
 * waterlog.CalmWater}). {@code BlockStaticLiquid.neighborChanged} is {@code if (!checkForMixing(...))
 * updateLiquid(...);}; this adds {@code && !CalmWater.settled(world, pos, state)}, jumping where a mix jumps. The call
 * is patched, not {@code updateLiquid}, whose body Fluidlogged API replaces.
 */
public final class CalmWaterTransformer implements IClassTransformer {

    static final String PATCH = "P272";
    private static final String WHAT = "ocean water stays still when a neighbor changes (BlockStaticLiquid.neighborChanged)";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !"net.minecraft.block.BlockStaticLiquid".equals(transformedName)) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "neighborChanged", "func_189540_a", "(Lnet/minecraft/block/state/IBlockState;"
                + "Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/Block;"
                + "Lnet/minecraft/util/math/BlockPos;)V");
        if (m == null) {
            Asm.skipped(PATCH, WHAT, "neighborChanged not found");
            return basicClass;
        }
        JumpInsnNode mixed = null;
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i.getOpcode() == Opcodes.IFNE && i.getPrevious() instanceof MethodInsnNode) {
                String called = ((MethodInsnNode) i.getPrevious()).name;
                if (called.equals("checkForMixing") || called.equals("func_176365_e")) {
                    mixed = (JumpInsnNode) i;
                    break;
                }
            }
        }
        if (mixed == null) {
            Asm.skipped(PATCH, WHAT, "another mod changed neighborChanged");
            return basicClass;
        }
        InsnList test = new InsnList();
        test.add(new VarInsnNode(Opcodes.ALOAD, 2));
        test.add(new VarInsnNode(Opcodes.ALOAD, 3));
        test.add(new VarInsnNode(Opcodes.ALOAD, 1));
        test.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/exiledradio/backportcore/waterlog/CalmWater", "settled",
                "(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;)Z", false));
        test.add(new JumpInsnNode(Opcodes.IFNE, mixed.label));
        m.instructions.insert(mixed, test);
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
