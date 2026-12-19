package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Patch P127, the part for mixin versions that cannot drop a config ({@link LightTakeover}): FermiumBooter's and
 * MixinBootstrap's (RLCraft, Dregora) and the one Phosphor brings. Phosphor's and Hesperus' own config plugin is asked
 * about every one of their mixins; it answers no to all of them, as it does when their own setting
 * {@code enable_phosphor} is off.
 */
public final class PhosphorOffTransformer implements IClassTransformer {

    private static final String PATCH = "P127";
    private static final String WHAT = "Phosphor's mixins off (LightingEnginePlugin.shouldApplyMixin)";
    private static final String PLUGIN = "me.jellysquid.mods.phosphor.mixins.plugins.LightingEnginePlugin";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !PLUGIN.equals(transformedName) || !LightTakeover.LEFT_ON.contains(LightTakeover.PHOSPHOR)) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "shouldApplyMixin", "shouldApplyMixin", "(Ljava/lang/String;Ljava/lang/String;)Z");
        if (m == null) {
            Asm.skipped(PATCH, WHAT, "shouldApplyMixin not found");
            return basicClass;
        }
        m.instructions.clear();
        m.tryCatchBlocks.clear();
        if (m.localVariables != null) {
            m.localVariables.clear();
        }
        m.instructions.add(new InsnNode(Opcodes.ICONST_0));
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        m.maxStack = 1;
        byte[] out = Asm.write(node);
        LightTakeover.LEFT_ON.remove(LightTakeover.PHOSPHOR);
        LightTakeover.OFF.add(LightTakeover.PHOSPHOR);
        Asm.applied(PATCH, WHAT);
        return out;
    }
}
