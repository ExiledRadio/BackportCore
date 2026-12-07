package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P125 (docs/PATCHES.md): 1.19.3's default skins ({@code client.DefaultSkins}). In
 * {@code DefaultPlayerSkin.getDefaultSkin(UUID)} and {@code getSkinType(UUID)} the first line hands the UUID to
 * {@code DefaultSkins.enterSkin} or {@code enterType}, and every {@code ARETURN} passes its value through
 * {@code DefaultSkins.skin(value)} or {@code type(value)} first. The returns must not load the parameter: Mojang's
 * frames mark it TOP once vanilla stops reading it (VerifyError in a real client). Straight-line code: the frames stay
 * valid, and vanilla's body still runs (other mods' patches on it keep working). Both methods must be found, or the
 * class is left alone.
 */
public final class DefaultSkinTransformer implements IClassTransformer {

    static final String PATCH = "P125";
    private static final String WHAT = "1.19.3 default skins (DefaultPlayerSkin)";
    private static final String TARGET = "net.minecraft.client.resources.DefaultPlayerSkin";
    private static final String HOOKS = "com/exiledradio/backportcore/client/DefaultSkins";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        return patch(basicClass);
    }

    static byte[] patch(byte[] basicClass) {
        ClassNode node = Asm.read(basicClass);
        MethodNode skin = Asm.method(node, "getDefaultSkin", "func_177334_a", "(Ljava/util/UUID;)Lnet/minecraft/util/ResourceLocation;");
        MethodNode type = Asm.method(node, "getSkinType", "func_177332_b", "(Ljava/util/UUID;)Ljava/lang/String;");
        if (skin == null || type == null || (skin.access & Opcodes.ACC_STATIC) == 0 || (type.access & Opcodes.ACC_STATIC) == 0) {
            Asm.skipped(PATCH, WHAT, "getDefaultSkin or getSkinType missing or not static");
            return basicClass;
        }
        int a = wrapReturns(skin, "enterSkin", "skin", "(Lnet/minecraft/util/ResourceLocation;)Lnet/minecraft/util/ResourceLocation;");
        int b = wrapReturns(type, "enterType", "type", "(Ljava/lang/String;)Ljava/lang/String;");
        if (a == 0 || b == 0) {
            Asm.skipped(PATCH, WHAT, "no return found");
            return basicClass;
        }
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }

    private static int wrapReturns(MethodNode m, String enter, String hook, String desc) {
        int n = 0;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.ARETURN) {
                InsnList wrap = new InsnList();
                m.instructions.insertBefore(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, hook, desc, false));
                n++;
            }
        }
        if (n > 0) {
            // The method's first instruction: the implicit first frame still holds the parameter.
            InsnList head = new InsnList();
            head.add(new VarInsnNode(Opcodes.ALOAD, 0));
            head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, enter, "(Ljava/util/UUID;)V", false));
            m.instructions.insert(head);
            m.maxStack = Math.max(m.maxStack, 1);
        }
        return n;
    }
}
