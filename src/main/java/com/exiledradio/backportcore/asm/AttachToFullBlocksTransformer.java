package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.Arrays;
import java.util.List;

/**
 * Patch P140 (docs: {@code block/AttachToFullBlocks}): in {@code BlockTorch} and {@code BlockButton} (redstone torches
 * and both buttons through them, and levers, whose {@code canAttachTo} asks {@code BlockButton.canPlaceBlock}), each {@code Block.isExceptBlockForAttachWithPiston(block)} call
 * becomes {@code AttachToFullBlocks.except(block)}, same stack, so torches, buttons and levers go on the sides of glass,
 * glowstone, ice, sea lanterns, beacons and leaves as since 1.13.
 */
public final class AttachToFullBlocksTransformer implements IClassTransformer {

    static final String PATCH = "P140";
    private static final List<String> TARGETS = Arrays.asList("net.minecraft.block.BlockTorch",
            "net.minecraft.block.BlockButton");
    private static final String HOOK = "com/exiledradio/backportcore/block/AttachToFullBlocks";
    private static final String DESC = "(Lnet/minecraft/block/Block;)Z";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGETS.contains(transformedName)) {
            return basicClass;
        }
        String what = "torches, buttons and levers on glass and other full blocks ("
                + transformedName.substring(transformedName.lastIndexOf('.') + 1) + ")";
        ClassNode node = Asm.read(basicClass);
        int n = 0;
        for (MethodNode m : node.methods) {
            for (MethodInsnNode call : Asm.calls(m, Opcodes.INVOKESTATIC, null, "isExceptBlockForAttachWithPiston",
                    "func_193382_c", DESC)) {
                call.owner = HOOK;
                call.name = "except";
                call.itf = false;
                n++;
            }
        }
        if (n == 0) {
            Asm.skipped(PATCH, what, "no isExceptBlockForAttachWithPiston call");
            return basicClass;
        }
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }
}
