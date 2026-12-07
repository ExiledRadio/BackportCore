package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P134 (docs/PATCHES.md): 1.19.4's infinite effects ({@code command.InfiniteEffects}). Three classes, each all
 * or nothing, one log line when its shape differs:
 * <ul>
 * <li>{@code PotionEffect.onUpdate}: {@code if (InfiniteEffects.tick(this, entity)) return true;} first.</li>
 * <li>{@code SPacketEntityEffect(int, PotionEffect)}: where the two branches of the 32767 cap meet,
 * {@code this.duration = InfiniteEffects.packetDuration(this.duration, effect)} (the field found as the one the cap
 * stores to). Not before the return: there Mojang's frames have dropped {@code effect} (VerifyError in a real game).
 * At the join the frame still holds it, as vanilla reads it after.</li>
 * <li>{@code Potion.getPotionDurationString} (client only): each returned string through
 * {@code presentation.client.EffectDurations.text(text, effect)}.</li>
 * </ul>
 */
public final class InfiniteEffectsTransformer implements IClassTransformer {

    static final String PATCH = "P134";
    private static final String HOOK = "com/exiledradio/backportcore/command/InfiniteEffects";
    private static final String CLIENT_HOOK = "com/exiledradio/backportcore/presentation/client/EffectDurations";
    private static final String EFFECT = "net/minecraft/potion/PotionEffect";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        if ("net.minecraft.potion.PotionEffect".equals(transformedName)) {
            return countdown(basicClass);
        }
        if ("net.minecraft.network.play.server.SPacketEntityEffect".equals(transformedName)) {
            return packet(basicClass);
        }
        if ("net.minecraft.potion.Potion".equals(transformedName)) {
            return text(basicClass);
        }
        return basicClass;
    }

    private static byte[] countdown(byte[] bytes) {
        String what = "infinite effects: no countdown (PotionEffect.onUpdate)";
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "onUpdate", "func_76455_a", "(Lnet/minecraft/entity/EntityLivingBase;)Z");
        if (m == null) {
            Asm.skipped(PATCH + "-countdown", what, "method not found");
            return bytes;
        }
        InsnList test = new InsnList();
        test.add(new VarInsnNode(Opcodes.ALOAD, 0));
        test.add(new VarInsnNode(Opcodes.ALOAD, 1));
        test.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "tick", "(L" + EFFECT + ";Lnet/minecraft/entity/EntityLivingBase;)Z", false));
        InsnList body = new InsnList();
        body.add(new InsnNode(Opcodes.ICONST_1));
        body.add(new InsnNode(Opcodes.IRETURN));
        if (!AsmUtil.ifAtHead(node, m, test, body)) {
            Asm.skipped(PATCH + "-countdown", what, "method starts on a frame");
            return bytes;
        }
        Asm.applied(PATCH + "-countdown", what);
        return Asm.write(node);
    }

    private static byte[] packet(byte[] bytes) {
        String what = "infinite effects: sent uncapped (SPacketEntityEffect)";
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "<init>", "<init>", "(IL" + EFFECT + ";)V");
        if (m == null) {
            Asm.skipped(PATCH + "-packet", what, "constructor not found");
            return bytes;
        }
        FieldInsnNode cap = null;
        int caps = 0;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.PUTFIELD && "I".equals(((FieldInsnNode) insn).desc)) {
                AbstractInsnNode before = insn.getPrevious();
                if (before instanceof IntInsnNode && before.getOpcode() == Opcodes.SIPUSH && ((IntInsnNode) before).operand == 32767) {
                    cap = (FieldInsnNode) insn;
                    caps++;
                }
            }
        }
        if (caps != 1) {
            Asm.skipped(PATCH + "-packet", what, caps + " stores of 32767");
            return bytes;
        }
        // The other branch's store to the same field, then the join: the first frame after it, with only labels and
        // line numbers between.
        AbstractInsnNode last = null;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.PUTFIELD && cap.owner.equals(((FieldInsnNode) insn).owner)
                    && cap.name.equals(((FieldInsnNode) insn).name)) {
                last = insn;
            }
        }
        AbstractInsnNode join = last == null || last == cap ? null : last.getNext();
        while (join != null && join.getOpcode() < 0 && !(join instanceof FrameNode)) {
            join = join.getNext();
        }
        if (!(join instanceof FrameNode)) {
            Asm.skipped(PATCH + "-packet", what, "no join after the cap");
            return bytes;
        }
        InsnList fix = new InsnList();
        fix.add(new VarInsnNode(Opcodes.ALOAD, 0));
        fix.add(new VarInsnNode(Opcodes.ALOAD, 0));
        fix.add(new FieldInsnNode(Opcodes.GETFIELD, cap.owner, cap.name, cap.desc));
        fix.add(new VarInsnNode(Opcodes.ALOAD, 2));
        fix.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "packetDuration", "(IL" + EFFECT + ";)I", false));
        fix.add(new FieldInsnNode(Opcodes.PUTFIELD, cap.owner, cap.name, cap.desc));
        m.instructions.insert(join, fix);
        m.maxStack = Math.max(m.maxStack, 3);
        Asm.applied(PATCH + "-packet", what);
        return Asm.write(node);
    }

    private static byte[] text(byte[] bytes) {
        String what = "infinite effects: shown as infinite (Potion.getPotionDurationString)";
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "getPotionDurationString", "func_188410_a", "(L" + EFFECT + ";F)Ljava/lang/String;");
        if (m == null) {
            // Client only: Forge's side check removes it on a dedicated server.
            Asm.STATE.put(PATCH + "-text", "no getPotionDurationString (a dedicated server)");
            return bytes;
        }
        if ((m.access & Opcodes.ACC_STATIC) == 0) {
            Asm.skipped(PATCH + "-text", what, "not static");
            return bytes;
        }
        int n = 0;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.ARETURN) {
                InsnList wrap = new InsnList();
                wrap.add(new VarInsnNode(Opcodes.ALOAD, 0));
                wrap.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CLIENT_HOOK, "text", "(Ljava/lang/String;L" + EFFECT + ";)Ljava/lang/String;", false));
                m.instructions.insertBefore(insn, wrap);
                n++;
            }
        }
        if (n == 0) {
            Asm.skipped(PATCH + "-text", what, "no return");
            return bytes;
        }
        Asm.applied(PATCH + "-text", what);
        return Asm.write(node);
    }
}
