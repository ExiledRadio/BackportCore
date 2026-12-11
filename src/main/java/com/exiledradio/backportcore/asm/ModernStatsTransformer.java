package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P166 (docs/PATCHES.md): two of today's damage statistics, which 1.12.2 has no event for
 * ({@code mcfunction.ModernStats}).
 * <ul>
 *     <li>{@code EntityPlayer.damageShield}: {@code ModernStats.shieldBlocked(this, damage);} at the head:
 *     {@code damage_blocked_by_shield};</li>
 *     <li>{@code EntityLivingBase.applyPotionDamageCalculations}: {@code ModernStats.resisting(this, source, damage);}
 *     at the head: {@code damage_resisted} and {@code damage_dealt_resisted}.</li>
 * </ul>
 * Each call only reads its arguments; nothing on the stack or in the locals changes.
 */
public final class ModernStatsTransformer implements IClassTransformer {

    static final String PATCH = "P166";
    private static final String HOOK = "com/exiledradio/backportcore/mcfunction/ModernStats";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.entity.player.EntityPlayer":
                return head(basicClass, "damage blocked by shields (EntityPlayer.damageShield)", "damageShield", "func_184590_k", "(F)V",
                        "shieldBlocked", "(Lnet/minecraft/entity/player/EntityPlayer;F)V", Opcodes.FLOAD);
            case "net.minecraft.entity.EntityLivingBase":
                return head(basicClass, "damage resisted (EntityLivingBase.applyPotionDamageCalculations)", "applyPotionDamageCalculations",
                        "func_70672_c", "(Lnet/minecraft/util/DamageSource;F)F", "resisting",
                        "(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/util/DamageSource;F)V", Opcodes.ALOAD, Opcodes.FLOAD);
            default:
                return basicClass;
        }
    }

    private static byte[] head(byte[] bytes, String what, String mcp, String srg, String desc, String hook, String hookDesc, int... loads) {
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, mcp, srg, desc);
        if (m == null) {
            Asm.skipped(PATCH, what, mcp + " not found");
            return bytes;
        }
        InsnList call = new InsnList();
        call.add(new VarInsnNode(Opcodes.ALOAD, 0));
        for (int i = 0; i < loads.length; i++) {
            call.add(new VarInsnNode(loads[i], i + 1));
        }
        call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, hook, hookDesc, false));
        m.instructions.insert(call);
        m.maxStack = Math.max(m.maxStack, loads.length + 1);
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }
}
