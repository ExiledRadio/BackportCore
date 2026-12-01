package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Patch P97 (docs/PATCHES.md): today's copy of a saved structure. Before each {@code IRETURN} of
 * {@code TemplateManager.writeTemplate(MinecraftServer, ResourceLocation)}, the result is passed with the manager, server
 * and id to {@code structure.ModernExport.afterWriteTemplate}, which writes
 * {@code <world>/generated/<namespace>/structure/<path>.nbt}. The return value is vanilla's; the stack only grows by
 * the four values the call takes, so no frame changes.
 */
public final class StructureSaveTransformer implements IClassTransformer {

    static final String PATCH = "P97";
    private static final String WHAT = "today's copy of a saved structure (TemplateManager.writeTemplate)";
    private static final String TARGET = "net.minecraft.world.gen.structure.template.TemplateManager";
    private static final String DESC = "(Lnet/minecraft/server/MinecraftServer;Lnet/minecraft/util/ResourceLocation;)Z";
    private static final String HOOK = "com/exiledradio/backportcore/structure/ModernExport";
    private static final String HOOK_DESC = "(ZLnet/minecraft/world/gen/structure/template/TemplateManager;"
            + "Lnet/minecraft/server/MinecraftServer;Lnet/minecraft/util/ResourceLocation;)V";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "writeTemplate", "func_186238_c", DESC);
        if (m == null) {
            Asm.skipped(PATCH, WHAT, "method not found");
            return basicClass;
        }
        List<AbstractInsnNode> returns = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.IRETURN) {
                returns.add(insn);
            }
        }
        if (returns.isEmpty()) {
            Asm.skipped(PATCH, WHAT, "no return found");
            return basicClass;
        }
        for (AbstractInsnNode ret : returns) {
            InsnList call = new InsnList();
            call.add(new InsnNode(Opcodes.DUP));
            call.add(new VarInsnNode(Opcodes.ALOAD, 0));
            call.add(new VarInsnNode(Opcodes.ALOAD, 1));
            call.add(new VarInsnNode(Opcodes.ALOAD, 2));
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "afterWriteTemplate", HOOK_DESC, false));
            m.instructions.insertBefore(ret, call);
        }
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
