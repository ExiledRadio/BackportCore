package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Vanilla's sounds as the installed versions have them ({@code sound.ModernSounds}); each hook answers as 1.12.2 while
 * no backport changes anything.
 *
 * <ul>
 *   <li>P230: {@code SoundManager.getClampedVolume(ISound)}'s result goes through {@code SoundLevels.volume}: quieter
 *       files, and the slider a sound moved to.</li>
 *   <li>P231: {@code Entity.getSoundCategory()}'s result goes through {@code ModernSounds.entityCategory}.</li>
 *   <li>P232: {@code EntityRenderer.addRainParticles()} starts with {@code if (RainSounds.tick()) return}: 1.16's rain.</li>
 *   <li>P233: the thunder {@code EntityLightningBolt.onUpdate()} plays goes through {@code Thunder.play}: 1.17's range.</li>
 * </ul>
 */
public final class SoundLevelsTransformer implements IClassTransformer {

    private static final String CATEGORY = "Lnet/minecraft/util/SoundCategory;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.client.audio.SoundManager":
                return onReturn(basicClass, "P230", "quieter files and moved sliders (SoundManager.getClampedVolume)", "getClampedVolume",
                        "func_188770_e", "(Lnet/minecraft/client/audio/ISound;)F", Opcodes.FRETURN, 1,
                        "com/exiledradio/backportcore/sound/client/SoundLevels", "volume", "(FLnet/minecraft/client/audio/ISound;)F");
            case "net.minecraft.entity.Entity":
                return onReturn(basicClass, "P231", "moved sliders (Entity.getSoundCategory)", "getSoundCategory",
                        "func_184176_by", "()" + CATEGORY, Opcodes.ARETURN, 0,
                        "com/exiledradio/backportcore/sound/ModernSounds", "entityCategory",
                        "(" + CATEGORY + "Lnet/minecraft/entity/Entity;)" + CATEGORY);
            case "net.minecraft.client.renderer.EntityRenderer":
                return rain(basicClass);
            case "net.minecraft.entity.effect.EntityLightningBolt":
                return thunder(basicClass);
            default:
                return basicClass;
        }
    }

    private static byte[] onReturn(byte[] bytes, String patch, String what, String mcp, String srg, String desc, int ret, int local,
                                   String owner, String hook, String hookDesc) {
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, mcp, srg, desc);
        if (m == null) {
            Asm.skipped(patch, what, "method not found");
            return bytes;
        }
        int found = 0;
        for (AbstractInsnNode insn : m.instructions.toArray()) {
            if (insn.getOpcode() == ret) {
                InsnList l = new InsnList();
                l.add(new VarInsnNode(Opcodes.ALOAD, local));
                l.add(new MethodInsnNode(Opcodes.INVOKESTATIC, owner, hook, hookDesc, false));
                m.instructions.insertBefore(insn, l);
                found++;
            }
        }
        if (found == 0) {
            Asm.skipped(patch, what, "no return found");
            return bytes;
        }
        Asm.applied(patch, what);
        return Asm.write(node);
    }

    private static byte[] rain(byte[] bytes) {
        String what = "rain's drops and sound (EntityRenderer.addRainParticles)";
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "addRainParticles", "func_78484_h", "()V");
        if (m == null) {
            Asm.skipped("P232", what, "method not found");
            return bytes;
        }
        InsnList test = new InsnList();
        test.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "com/exiledradio/backportcore/sound/client/RainSounds", "tick", "()Z", false));
        InsnList body = new InsnList();
        body.add(new InsnNode(Opcodes.RETURN));
        if (!AsmUtil.ifAtHead(node, m, test, body)) {
            Asm.skipped("P232", what, "the method starts on a frame");
            return bytes;
        }
        Asm.applied("P232", what);
        return Asm.write(node);
    }

    /** The thunder is the one sound played at volume 10000. */
    private static byte[] thunder(byte[] bytes) {
        String what = "thunder's reach (EntityLightningBolt.onUpdate)";
        String play = "(Lnet/minecraft/entity/player/EntityPlayer;DDDLnet/minecraft/util/SoundEvent;" + CATEGORY + "FF)V";
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "onUpdate", "func_70071_h_", "()V");
        MethodInsnNode call = null;
        if (m != null) {
            boolean loud = false;
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn instanceof LdcInsnNode && Float.valueOf(10000.0F).equals(((LdcInsnNode) insn).cst)) {
                    loud = true;
                } else if (loud && insn.getOpcode() == Opcodes.INVOKEVIRTUAL && play.equals(((MethodInsnNode) insn).desc)) {
                    call = (MethodInsnNode) insn;
                    break;
                }
            }
        }
        if (call == null) {
            Asm.skipped("P233", what, "the thunder's playSound not found");
            return bytes;
        }
        m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, "com/exiledradio/backportcore/sound/Thunder", "play",
                "(Lnet/minecraft/world/World;" + play.substring(1), false));
        Asm.applied("P233", what);
        return Asm.write(node);
    }
}
