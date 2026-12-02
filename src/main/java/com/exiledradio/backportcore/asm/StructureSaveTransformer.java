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
 * Patch P98 (docs/PATCHES.md): today's copy of a saved structure. At the head of
 * {@code TemplateManager.writeTemplate(MinecraftServer, ResourceLocation)} the manager, server and id go to
 * {@code structure.ModernExport.beforeWriteTemplate}; before each {@code IRETURN} the result goes to
 * {@code afterWriteTemplate}, which writes {@code <world>/generated/<namespace>/structure/<path>.nbt}. The return value
 * is vanilla's. Nothing loads a local past the head: the shipped (ProGuard) class's frames at the returns hold no
 * locals, so an {@code ALOAD} there fails verification in a real game (the dev jar's frames keep them).
 */
public final class StructureSaveTransformer implements IClassTransformer {

    static final String PATCH = "P98";
    private static final String WHAT = "today's copy of a saved structure (TemplateManager.writeTemplate)";
    private static final String TARGET = "net.minecraft.world.gen.structure.template.TemplateManager";
    private static final String DESC = "(Lnet/minecraft/server/MinecraftServer;Lnet/minecraft/util/ResourceLocation;)Z";
    private static final String HOOK = "com/exiledradio/backportcore/structure/ModernExport";
    private static final String BEFORE_DESC = "(Lnet/minecraft/world/gen/structure/template/TemplateManager;"
            + "Lnet/minecraft/server/MinecraftServer;Lnet/minecraft/util/ResourceLocation;)V";
    private static final String AFTER_DESC = "(Z)V";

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
        InsnList head = new InsnList();
        head.add(new VarInsnNode(Opcodes.ALOAD, 0));
        head.add(new VarInsnNode(Opcodes.ALOAD, 1));
        head.add(new VarInsnNode(Opcodes.ALOAD, 2));
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "beforeWriteTemplate", BEFORE_DESC, false));
        m.instructions.insert(head);
        for (AbstractInsnNode ret : returns) {
            InsnList call = new InsnList();
            call.add(new InsnNode(Opcodes.DUP));
            call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "afterWriteTemplate", AFTER_DESC, false));
            m.instructions.insertBefore(ret, call);
        }
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
