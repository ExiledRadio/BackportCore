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
 * Patch P210: a backport's advancement about something its settings switched off is left out, not logged as an error.
 * Forge asks {@code CraftingHelper.processConditions} whether to load each mod's advancement (in a lambda of
 * {@code ForgeHooks.loadAdvancements}); that call goes to {@code OffAdvancements.load}, which asks Forge first.
 */
public final class OffAdvancementsTransformer implements IClassTransformer {

    static final String PATCH = "P210";
    private static final String WHAT = "advancements of switched-off features are left out (ForgeHooks.loadAdvancements)";
    private static final String TARGET = "net.minecraftforge.common.ForgeHooks";
    private static final String DESC = "(Lcom/google/gson/JsonObject;Ljava/lang/String;Lnet/minecraftforge/common/crafting/JsonContext;)Z";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        List<MethodInsnNode> calls = new ArrayList<MethodInsnNode>();
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.INVOKESTATIC && m.name.contains("loadAdvancements")) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if (call.name.equals("processConditions") && call.desc.equals(DESC)) {
                        calls.add(call);
                    }
                }
            }
        }
        if (calls.size() != 1) {
            Asm.skipped(PATCH, WHAT, calls.size() + " calls of processConditions");
            return basicClass;
        }
        calls.get(0).owner = "com/exiledradio/backportcore/advancement/OffAdvancements";
        calls.get(0).name = "load";
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
