package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P136 (docs/PATCHES.md): Fancy Block Particles' place animation keeps the placed block's light ({@code
 * compat/client/FbpPlaceLight}). {@code com.TominoCZ.FBP.block.FBPAnimationDummyBlock} gets Forge's position-aware
 * {@code getLightValue} and {@code getLightOpacity}, each {@code return FbpPlaceLight.x(this, state, world, pos);}.
 * Straight-line methods: no frames.
 */
public final class FbpPlaceLightTransformer implements IClassTransformer {

    static final String PATCH = "P136";
    private static final String WHAT = "Fancy Block Particles' place animation keeps the block's light (FBPAnimationDummyBlock)";
    private static final String TARGET = "com.TominoCZ.FBP.block.FBPAnimationDummyBlock";
    private static final String HOOK = "com/exiledradio/backportcore/compat/client/FbpPlaceLight";
    private static final String DESC = "(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/world/IBlockAccess;"
            + "Lnet/minecraft/util/math/BlockPos;)I";
    private static final String HOOK_DESC = "(Lnet/minecraft/block/Block;" + DESC.substring(1);

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        for (MethodNode m : node.methods) {
            if (DESC.equals(m.desc) && ("getLightValue".equals(m.name) || "getLightOpacity".equals(m.name))) {
                Asm.skipped(PATCH, WHAT, "the dummy block has its own " + m.name);
                return basicClass;
            }
        }
        node.methods.add(delegate("getLightValue", "lightValue"));
        node.methods.add(delegate("getLightOpacity", "lightOpacity"));
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }

    private static MethodNode delegate(String name, String hook) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, name, DESC, null, null);
        for (int i = 0; i < 4; i++) {
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, i));
        }
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, hook, HOOK_DESC, false));
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        m.maxStack = 4;
        m.maxLocals = 4;
        return m;
    }
}
