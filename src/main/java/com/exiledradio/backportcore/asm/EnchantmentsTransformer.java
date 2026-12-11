package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Data-driven enchantments (enchantment/ModernEnchantments), docs/PATCHES.md:
 *
 * <ul>
 * <li>P150: in {@code Enchantment} and every subclass (a superclass always loads first, so the chain is known), the
 *     return value of each getter a data pack can change passes through {@code EnchantmentHooks}: max level, min and
 *     max enchantability, rarity, canApplyTogether, canApply, canApplyAtEnchantingTable, isTreasureEnchantment,
 *     isCurse, calcModifierDamage, calcDamageByCreature, getEntityEquipment. A hook hands back the code's value
 *     unless a pack changed that field.</li>
 * <li>P151: {@code EnchantmentData}'s weight, handed to {@code WeightedRandom.Item}'s constructor, passes through
 *     {@code EnchantmentHooks.weight}.</li>
 * <li>P152: around {@code EnchantmentHelper.getModifierForCreature} in {@code EntityPlayer.attackTargetEntityWithCurrentItem}
 *     and {@code EntityMob.attackEntityAsMob}, the attacker and target are known to the hooks (for damage effects that
 *     test them). Stack-neutral before the call, a pass-through after it.</li>
 * <li>P153: {@code ItemStack.attemptDamageItem}'s amount passes through {@code EnchantmentHooks.itemDamage} first.</li>
 * </ul>
 */
public final class EnchantmentsTransformer implements IClassTransformer {

    static final String P150 = "P150";
    static final String P151 = "P151";
    static final String P152 = "P152";
    static final String P153 = "P153";

    private static final String HOOKS = "com/exiledradio/backportcore/enchantment/EnchantmentHooks";
    private static final String ENCHANTMENT = "net/minecraft/enchantment/Enchantment";
    private static final String E = "L" + ENCHANTMENT + ";";
    private static final String STACK = "Lnet/minecraft/item/ItemStack;";

    /** Internal names of Enchantment and every subclass seen so far. */
    private static final Set<String> CHAIN = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    static {
        CHAIN.add(ENCHANTMENT);
    }

    /** One getter: names, descriptor, hook, and the arguments the hook takes after the value and {@code this}. */
    private static final class Getter {
        final String mcp;
        final String srg;
        final String desc;
        final String hook;
        final int[] args;

        Getter(String mcp, String srg, String desc, String hook) {
            this.mcp = mcp;
            this.srg = srg;
            this.desc = desc;
            this.hook = hook;
            Type[] a = Type.getArgumentTypes(desc);
            this.args = new int[a.length];
            for (int i = 0; i < a.length; i++) {
                this.args[i] = a[i].getOpcode(Opcodes.ILOAD);
            }
        }

        String hookDesc() {
            Type ret = Type.getReturnType(this.desc);
            StringBuilder sb = new StringBuilder("(").append(ret.getDescriptor()).append(E);
            for (Type t : Type.getArgumentTypes(this.desc)) {
                sb.append(t.getDescriptor());
            }
            return sb.append(')').append(ret.getDescriptor()).toString();
        }
    }

    private static final Getter[] GETTERS = {
            new Getter("getMaxLevel", "func_77325_b", "()I", "maxLevel"),
            new Getter("getMinEnchantability", "func_77321_a", "(I)I", "minCost"),
            new Getter("getMaxEnchantability", "func_77317_b", "(I)I", "maxCost"),
            new Getter("getRarity", "func_77324_c", "()Lnet/minecraft/enchantment/Enchantment$Rarity;", "rarity"),
            new Getter("canApplyTogether", "func_77326_a", "(" + E + ")Z", "compatible"),
            new Getter("canApply", "func_92089_a", "(" + STACK + ")Z", "canApply"),
            new Getter("canApplyAtEnchantingTable", "canApplyAtEnchantingTable", "(" + STACK + ")Z", "tableApply"),
            new Getter("isTreasureEnchantment", "func_185261_e", "()Z", "treasure"),
            new Getter("isCurse", "func_190936_d", "()Z", "curse"),
            new Getter("calcModifierDamage", "func_77318_a", "(ILnet/minecraft/util/DamageSource;)I", "protection"),
            new Getter("calcDamageByCreature", "func_152376_a", "(ILnet/minecraft/entity/EnumCreatureAttribute;)F", "damage"),
            new Getter("getEntityEquipment", "func_185260_a", "(Lnet/minecraft/entity/EntityLivingBase;)Ljava/util/List;", "equipment"),
    };

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        switch (transformedName) {
            case "net.minecraft.enchantment.EnchantmentData":
                return enchantmentData(basicClass);
            case "net.minecraft.entity.player.EntityPlayer":
                return attack(basicClass, "attackTargetEntityWithCurrentItem", "func_71059_n", "(Lnet/minecraft/entity/Entity;)V");
            case "net.minecraft.entity.monster.EntityMob":
                return attack(basicClass, "attackEntityAsMob", "func_70652_k", "(Lnet/minecraft/entity/Entity;)Z");
            case "net.minecraft.item.ItemStack":
                return itemDamage(basicClass);
            default:
                break;
        }
        String internal = transformedName.replace('.', '/');
        if (!ENCHANTMENT.equals(internal)) {
            String superName;
            try {
                superName = new ClassReader(basicClass).getSuperName();
            } catch (RuntimeException e) {
                return basicClass;
            }
            if (superName == null || !CHAIN.contains(superName)) {
                return basicClass;
            }
            CHAIN.add(internal);
        }
        return getters(basicClass, ENCHANTMENT.equals(internal));
    }

    // ---- P150

    private static byte[] getters(byte[] basicClass, boolean base) {
        ClassNode node = base ? Asm.read(basicClass) : AsmUtil.read(basicClass);
        int patched = 0;
        List<MethodNode> wrappers = new ArrayList<MethodNode>();
        for (MethodNode m : node.methods) {
            if ((m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC | Opcodes.ACC_BRIDGE | Opcodes.ACC_SYNTHETIC | Opcodes.ACC_NATIVE)) != 0) {
                continue;
            }
            for (Getter g : GETTERS) {
                if (!g.desc.equals(m.desc) || !Asm.named(m.name, g.mcp, g.srg)) {
                    continue;
                }
                // The body moves to a private method and the getter becomes a straight-line wrapper: call it, pass
                // its value through the hook. No jump is added, so no stack map frame is needed: loading this and
                // the arguments at the body's own returns broke on the obfuscated game's frames, which mark
                // locals a branch no longer uses as unset (a VerifyError at startup).
                String name = m.name;
                String body = "backportcore$" + name;
                MethodNode wrapper = new MethodNode(m.access, name, m.desc, m.signature,
                        m.exceptions == null ? null : m.exceptions.toArray(new String[0]));
                wrapper.visibleAnnotations = m.visibleAnnotations;
                wrapper.invisibleAnnotations = m.invisibleAnnotations;
                m.visibleAnnotations = null;
                m.invisibleAnnotations = null;
                m.name = body;
                m.access = m.access & ~(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED) | Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC;
                InsnList code = wrapper.instructions;
                code.add(new VarInsnNode(Opcodes.ALOAD, 0));
                loadArgs(code, g);
                code.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, body, m.desc, false));
                code.add(new VarInsnNode(Opcodes.ALOAD, 0));
                loadArgs(code, g);
                code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, g.hook, g.hookDesc(), false));
                code.add(new InsnNode(Type.getReturnType(g.desc).getOpcode(Opcodes.IRETURN)));
                wrappers.add(wrapper);
                patched++;
                break;
            }
        }
        node.methods.addAll(wrappers);
        if (base) {
            if (patched < 10) {
                Asm.skipped(P150, "data pack enchantment values (Enchantment and its subclasses)", "only " + patched + " getters found");
                return basicClass;
            }
            Asm.applied(P150, "data pack enchantment values (Enchantment and its subclasses)");
        } else if (patched == 0) {
            return basicClass;
        } else {
            Asm.LOG.debug("{} {}: {} enchantment getters.", P150, node.name, patched);
        }
        return AsmUtil.write(node);
    }

    private static void loadArgs(InsnList code, Getter g) {
        int local = 1;
        for (int op : g.args) {
            code.add(new VarInsnNode(op, local));
            local += op == Opcodes.LLOAD || op == Opcodes.DLOAD ? 2 : 1;
        }
    }

    // ---- P151

    private static byte[] enchantmentData(byte[] basicClass) {
        String what = "data pack enchantment weights (EnchantmentData)";
        ClassNode node = Asm.read(basicClass);
        MethodNode ctor = null;
        for (MethodNode m : node.methods) {
            if ("<init>".equals(m.name) && ("(" + E + "I)V").equals(m.desc)) {
                ctor = m;
            }
        }
        if (ctor == null) {
            Asm.skipped(P151, what, "constructor not found");
            return basicClass;
        }
        MethodInsnNode sup = null;
        for (AbstractInsnNode insn : ctor.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.INVOKESPECIAL && "<init>".equals(((MethodInsnNode) insn).name)
                    && "(I)V".equals(((MethodInsnNode) insn).desc)) {
                sup = (MethodInsnNode) insn;
                break;
            }
        }
        if (sup == null) {
            Asm.skipped(P151, what, "super(weight) not found");
            return basicClass;
        }
        InsnList hook = new InsnList();
        hook.add(new VarInsnNode(Opcodes.ALOAD, 1));
        hook.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "weight", "(I" + E + ")I", false));
        ctor.instructions.insertBefore(sup, hook);
        Asm.applied(P151, what);
        return Asm.write(node);
    }

    // ---- P152

    private static byte[] attack(byte[] basicClass, String mcp, String srg, String desc) {
        String what = "data pack enchantment damage in melee attacks (" + mcp + ")";
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, mcp, srg, desc);
        if (m == null) {
            Asm.skipped(P152, what, mcp + " not found");
            return basicClass;
        }
        List<MethodInsnNode> calls = Asm.calls(m, Opcodes.INVOKESTATIC, "net/minecraft/enchantment/EnchantmentHelper", "getModifierForCreature",
                "func_152377_a", "(" + STACK + "Lnet/minecraft/entity/EnumCreatureAttribute;)F");
        if (calls.isEmpty()) {
            Asm.skipped(P152, what, "getModifierForCreature not called");
            return basicClass;
        }
        for (MethodInsnNode call : calls) {
            InsnList before = new InsnList();
            before.add(new VarInsnNode(Opcodes.ALOAD, 0));
            before.add(new VarInsnNode(Opcodes.ALOAD, 1));
            before.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "attackStart",
                    "(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/entity/Entity;)V", false));
            m.instructions.insertBefore(call, before);
            m.instructions.insert(call, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "attackEnd", "(F)F", false));
        }
        Asm.applied(P152, what);
        return Asm.write(node);
    }

    // ---- P153

    private static byte[] itemDamage(byte[] basicClass) {
        String what = "data pack enchantment item damage (ItemStack.attemptDamageItem)";
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "attemptDamageItem", "func_96631_a", "(ILjava/util/Random;Lnet/minecraft/entity/player/EntityPlayerMP;)Z");
        if (m == null) {
            Asm.skipped(P153, what, "attemptDamageItem not found");
            return basicClass;
        }
        InsnList head = new InsnList();
        head.add(new VarInsnNode(Opcodes.ILOAD, 1));
        head.add(new VarInsnNode(Opcodes.ALOAD, 0));
        head.add(new VarInsnNode(Opcodes.ALOAD, 2));
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "itemDamage", "(I" + STACK + "Ljava/util/Random;)I", false));
        head.add(new VarInsnNode(Opcodes.ISTORE, 1));
        m.instructions.insert(head);
        Asm.applied(P153, what);
        return Asm.write(node);
    }
}
