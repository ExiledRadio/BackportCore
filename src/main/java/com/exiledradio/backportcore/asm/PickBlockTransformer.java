package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Patch P76 (docs/PATCHES.md): 1.20.5's Ctrl + pick block. The result of {@code Minecraft.storeTEInStack} passes through
 * {@code presentation.versions.LookHooks.pickedBlock} before each return.
 *
 * <p>Until Core 1.4.7 this was Trails &amp; Tales Backport's own patch. While an older jar of it, which still patches the
 * method itself, is on the class path, the patch is left to that jar ({@link OlderBackports}).
 */
public final class PickBlockTransformer implements IClassTransformer {

    private static final String HOOKS = "com/exiledradio/backportcore/presentation/versions/LookHooks";
    private static final String STACK = "Lnet/minecraft/item/ItemStack;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.client.Minecraft":
                return OlderBackports.has(OlderBackports.TRAILS_AND_TALES, "P76") ? basicClass : pickBlock(basicClass);
            default:
                return basicClass;
        }
    }

    private static byte[] pickBlock(byte[] bytes) {
        String what = "Ctrl + pick block (Minecraft.storeTEInStack)";
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "storeTEInStack", "func_184119_a", "(" + STACK + "Lnet/minecraft/tileentity/TileEntity;)" + STACK);
        if (m == null) {
            Asm.skipped("P76", what, "method not found");
            return bytes;
        }
        List<AbstractInsnNode> returns = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.ARETURN) {
                returns.add(insn);
            }
        }
        if (returns.isEmpty()) {
            Asm.skipped("P76", what, "no return");
            return bytes;
        }
        for (AbstractInsnNode ret : returns) {
            m.instructions.insertBefore(ret, hook("pickedBlock", "(" + STACK + ")" + STACK));
        }
        Asm.applied("P76", what);
        return Asm.write(node);
    }

    private static MethodInsnNode hook(String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, name, desc, false);
    }
}
