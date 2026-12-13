package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P190 (docs/PATCHES.md): the mod an enchanted book comes from. Forge reads it from the enchantment's id, so the
 * backports' enchantments, which keep today's {@code minecraft:} ids, showed as Minecraft's. Every return of
 * {@code ForgeHooks.getDefaultCreatorModId(ItemStack)} passes through {@code EnchantmentOwner.creator(modId, stack)}.
 */
public final class CreatorModTransformer implements IClassTransformer {

    static final String PATCH = "P190";
    private static final String WHAT = "enchanted books show the mod their enchantment comes from (ForgeHooks.getDefaultCreatorModId)";
    private static final String TARGET = "net.minecraftforge.common.ForgeHooks";
    private static final String STACK = "Lnet/minecraft/item/ItemStack;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "getDefaultCreatorModId", "getDefaultCreatorModId", "(" + STACK + ")Ljava/lang/String;");
        if (m == null) {
            Asm.skipped(PATCH, WHAT, "getDefaultCreatorModId(ItemStack) not found");
            return basicClass;
        }
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.ARETURN) {
                InsnList hook = new InsnList();
                hook.add(new VarInsnNode(Opcodes.ALOAD, 0));
                hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/exiledradio/backportcore/enchantment/EnchantmentOwner", "creator",
                        "(Ljava/lang/String;" + STACK + ")Ljava/lang/String;", false));
                m.instructions.insertBefore(insn, hook);
            }
        }
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
