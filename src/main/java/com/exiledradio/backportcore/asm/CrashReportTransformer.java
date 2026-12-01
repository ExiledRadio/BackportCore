package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P93 (docs/PATCHES.md): {@code CrashReport(String, Throwable)} hands its cause to {@code util/CrashCheck}
 * right after {@code super()}, before it builds its system details, where FML calls the crash callables. FML's
 * {@code ICrashCallable} is not given the crash, so without this Core's crash report section could not say which mod
 * the crash comes from. {@code saveToFile} first calls {@code CrashCheck.saved(this)}: only a real crash is saved
 * (Forge builds throwaway reports at startup), so that is when a dedicated server logs the section's lines.
 */
public final class CrashReportTransformer implements IClassTransformer {

    static final String PATCH = "P93";
    private static final String TARGET = "net.minecraft.crash.CrashReport";
    private static final String HOOK = "com/exiledradio/backportcore/util/CrashCheck";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        String what = "which mod a crash comes from (CrashReport.<init>)";
        MethodNode ctor = Asm.method(node, "<init>", "<init>", "(Ljava/lang/String;Ljava/lang/Throwable;)V");
        if (ctor == null) {
            Asm.skipped(PATCH, what, "constructor not found");
            return basicClass;
        }
        MethodInsnNode zuper = null;
        for (AbstractInsnNode insn : ctor.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.INVOKESPECIAL && "<init>".equals(((MethodInsnNode) insn).name)
                    && "java/lang/Object".equals(((MethodInsnNode) insn).owner)) {
                zuper = (MethodInsnNode) insn;
                break;
            }
        }
        if (zuper == null) {
            Asm.skipped(PATCH, what, "super() not found");
            return basicClass;
        }
        InsnList hook = new InsnList();
        hook.add(new VarInsnNode(Opcodes.ALOAD, 2));
        hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "cause", "(Ljava/lang/Throwable;)V", false));
        ctor.instructions.insert(zuper, hook);
        // A report being saved is a real crash (Forge builds throwaway ones): the section's lines go to the log too.
        MethodNode save = Asm.method(node, "saveToFile", "func_147149_a", "(Ljava/io/File;)Z");
        if (save == null) {
            Asm.skipped(PATCH, what, "saveToFile not found");
            return basicClass;
        }
        InsnList saved = new InsnList();
        saved.add(new VarInsnNode(Opcodes.ALOAD, 0));
        saved.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "saved", "(Ljava/lang/Object;)V", false));
        save.instructions.insert(saved);
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }
}
