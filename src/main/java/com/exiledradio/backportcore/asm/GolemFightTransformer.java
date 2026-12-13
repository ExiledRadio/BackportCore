package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.List;

/**
 * Patch P185 (docs/PATCHES.md): iron golems fight whoever hits them, wherever their village is, and without a second's
 * wait left over from their last fight ({@code entity.GolemFight}).
 *
 * <ul>
 *   <li>{@code EntityAITarget.isSuitableTarget(target, includeInvincibles)}: its home check becomes
 *       {@code GolemFight.within}, and {@code shouldCheckSight} passes through {@code GolemFight.sight}.</li>
 *   <li>{@code EntityAIAttackMelee.shouldContinueExecuting}: the same home check.</li>
 *   <li>{@code EntityAIAttackMelee}: {@code resetTask} keeps the mob's age in a new field, and {@code startExecuting}
 *       takes the ticks since from {@code attackTick} ({@code GolemFight.cooldown}).</li>
 * </ul>
 */
public final class GolemFightTransformer implements IClassTransformer {

    static final String PATCH = "P185";
    private static final String TARGET = "golems fight outside their village (EntityAITarget)";
    private static final String MELEE = "golems' next blow after a fight (EntityAIAttackMelee)";
    private static final String HOOKS = "com/exiledradio/backportcore/entity/GolemFight";
    private static final String CREATURE = "Lnet/minecraft/entity/EntityCreature;";
    private static final String HOME = "(Lnet/minecraft/util/math/BlockPos;)Z";
    private static final String STOPPED = "backportcore$stopped";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        if ("net.minecraft.entity.ai.EntityAITarget".equals(transformedName)) {
            return target(basicClass);
        }
        return "net.minecraft.entity.ai.EntityAIAttackMelee".equals(transformedName) ? melee(basicClass) : basicClass;
    }

    private static byte[] target(byte[] bytes) {
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "isSuitableTarget", "func_75296_a", "(Lnet/minecraft/entity/EntityLivingBase;Z)Z");
        FieldInsnNode sight = m == null ? null : field(m, Opcodes.GETFIELD, "shouldCheckSight", "field_75297_f", "Z");
        FieldInsnNode owner = m == null ? null : field(m, Opcodes.GETFIELD, "taskOwner", "field_75299_d", CREATURE);
        List<MethodInsnNode> home = m == null ? null : home(m);
        if (sight == null || owner == null || home.size() != 1) {
            Asm.skipped(PATCH, TARGET, "isSuitableTarget, its fields or its home check not found");
            return bytes;
        }
        InsnList in = new InsnList();
        in.add(new VarInsnNode(Opcodes.ALOAD, 0));
        in.add(new VarInsnNode(Opcodes.ALOAD, 0));
        in.add(new FieldInsnNode(Opcodes.GETFIELD, owner.owner, owner.name, owner.desc));
        in.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "sight", "(ZLnet/minecraft/entity/ai/EntityAITarget;" + CREATURE + ")Z", false));
        m.instructions.insert(sight, in);
        m.instructions.set(home.get(0), within());
        m.maxStack += 2;
        Asm.applied(PATCH, TARGET);
        return Asm.write(node);
    }

    private static byte[] melee(byte[] bytes) {
        ClassNode node = Asm.read(bytes);
        MethodNode go = Asm.method(node, "shouldContinueExecuting", "func_75253_b", "()Z");
        MethodNode start = Asm.method(node, "startExecuting", "func_75249_e", "()V");
        MethodNode stop = Asm.method(node, "resetTask", "func_75251_c", "()V");
        MethodNode update = Asm.method(node, "updateTask", "func_75246_d", "()V");
        List<MethodInsnNode> home = go == null ? null : home(go);
        FieldInsnNode left = update == null ? null : field(update, Opcodes.GETFIELD, "attackTick", "field_75439_d", "I");
        FieldInsnNode mob = update == null ? null : field(update, Opcodes.GETFIELD, "attacker", "field_75441_b", CREATURE);
        if (start == null || stop == null || home == null || home.size() != 1 || left == null || mob == null) {
            Asm.skipped(PATCH, MELEE, "a method, a field or the home check not found");
            return bytes;
        }
        go.instructions.set(home.get(0), within());

        node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC, STOPPED, "I", null, null));
        InsnList in = new InsnList();
        in.add(new VarInsnNode(Opcodes.ALOAD, 0));
        in.add(new VarInsnNode(Opcodes.ALOAD, 0));
        in.add(new FieldInsnNode(Opcodes.GETFIELD, mob.owner, mob.name, mob.desc));
        in.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "age", "(" + CREATURE + ")I", false));
        in.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, STOPPED, "I"));
        stop.instructions.insert(in);
        stop.maxStack = Math.max(stop.maxStack, 2);

        in = new InsnList();
        in.add(new VarInsnNode(Opcodes.ALOAD, 0));
        in.add(new VarInsnNode(Opcodes.ALOAD, 0));
        in.add(new FieldInsnNode(Opcodes.GETFIELD, left.owner, left.name, left.desc));
        in.add(new VarInsnNode(Opcodes.ALOAD, 0));
        in.add(new FieldInsnNode(Opcodes.GETFIELD, mob.owner, mob.name, mob.desc));
        in.add(new VarInsnNode(Opcodes.ALOAD, 0));
        in.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, STOPPED, "I"));
        in.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "cooldown", "(I" + CREATURE + "I)I", false));
        in.add(new FieldInsnNode(Opcodes.PUTFIELD, left.owner, left.name, left.desc));
        start.instructions.insert(in);
        start.maxStack = Math.max(start.maxStack, 4);
        Asm.applied(PATCH, MELEE);
        return Asm.write(node);
    }

    private static List<MethodInsnNode> home(MethodNode m) {
        return Asm.calls(m, Opcodes.INVOKEVIRTUAL, null, "isWithinHomeDistanceFromPosition", "func_180485_d", HOME);
    }

    private static MethodInsnNode within() {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "within", "(" + CREATURE + "Lnet/minecraft/util/math/BlockPos;)Z", false);
    }

    /** @return the first access of this kind to this field, or null */
    private static FieldInsnNode field(MethodNode m, int opcode, String mcp, String srg, String desc) {
        for (AbstractInsnNode i : m.instructions.toArray()) {
            if (i.getOpcode() == opcode && Asm.named(((FieldInsnNode) i).name, mcp, srg) && desc.equals(((FieldInsnNode) i).desc)) {
                return (FieldInsnNode) i;
            }
        }
        return null;
    }
}
