package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P131 (docs/PATCHES.md): Ice and Fire's sea serpent counts kelp, seagrass and other open blocks that keep
 * water as water. Every water test of {@code com.github.alexthe666.iceandfire.entity.EntitySeaSerpent} goes through
 * its static {@code isWaterBlock(World, BlockPos)}, which asks for water material. The family's underwater plants
 * keep their water beside the block (Fluidlogged API or Core's own), so their material is not water. The serpent then
 * reads a kelp forest as the sea floor and the surface at once: its wander and circle targets collapse onto its own
 * position, it turns to face them every tick, and it twitches in place. The method's body becomes {@code return
 * compat.SeaSerpentWater.isWater(world, pos);}.
 */
public final class SeaSerpentWaterTransformer implements IClassTransformer {

    static final String PATCH = "P131";
    private static final String WHAT = "Ice and Fire's sea serpent swims through kelp and seagrass (EntitySeaSerpent.isWaterBlock)";
    private static final String TARGET = "com.github.alexthe666.iceandfire.entity.EntitySeaSerpent";
    private static final String DESC = "(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;)Z";
    static final String HOOK = "com/exiledradio/backportcore/compat/SeaSerpentWater";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        return patch(basicClass);
    }

    public static byte[] patch(byte[] basicClass) {
        ClassNode node = Asm.read(basicClass);
        MethodNode method = Asm.method(node, "isWaterBlock", "isWaterBlock", DESC);
        if (method == null || (method.access & Opcodes.ACC_STATIC) == 0) {
            Asm.skipped(PATCH, WHAT, "static isWaterBlock(World, BlockPos) not found");
            return basicClass;
        }
        // A new body with no branches: no stack map frames needed, the old ones go with the old code.
        method.instructions.clear();
        method.tryCatchBlocks.clear();
        if (method.localVariables != null) {
            method.localVariables.clear();
        }
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "isWater", DESC, false));
        method.instructions.add(new InsnNode(Opcodes.IRETURN));
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
