package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.List;

/**
 * Patches P180 and P181 (docs/PATCHES.md): today's thrown projectiles and ender pearls, {@code pearl/ThrowableHooks}
 * and {@code pearl/EnderPearls}.
 * <ul>
 *   <li>P180 {@code EntityThrowable.onUpdate}: {@code ThrowableHooks.beforeMove(this)} before the first
 *       {@code new Vec3d} (after the ground check, before the ray trace); the result
 *       of {@code world.rayTraceBlocks(from, to)} goes through {@code ThrowableHooks.rayTrace(result, this, from, to)};
 *       {@code ThrowableHooks.afterMove(this)} before the last {@code setPosition}.</li>
 *   <li>P181 {@code EntityEnderPearl.onUpdate}: its {@code this.getThrower()} becomes
 *       {@code EnderPearls.throwerForTick(this)}.</li>
 * </ul>
 * All straight-line: three static calls added, and P181's call swapped for a static call with the same stack. The ray
 * trace itself stays in place, so another mod's mixin {@code @Redirect} on it still finds its target: a redirect
 * without one stops the game.
 */
public final class ThrowableTransformer implements IClassTransformer {

    private static final String THROWABLE = "net.minecraft.entity.projectile.EntityThrowable";
    private static final String PEARL = "net.minecraft.entity.item.EntityEnderPearl";
    private static final String HOOKS = "com/exiledradio/backportcore/pearl/ThrowableHooks";
    private static final String PEARLS = "com/exiledradio/backportcore/pearl/EnderPearls";
    private static final String THROWABLE_DESC = "(Lnet/minecraft/entity/projectile/EntityThrowable;)V";
    private static final String VEC = "net/minecraft/util/math/Vec3d";
    private static final String RESULT = "Lnet/minecraft/util/math/RayTraceResult;";
    private static final String TRACE_DESC = "(L" + VEC + ";L" + VEC + ";)" + RESULT;

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        if (THROWABLE.equals(transformedName)) {
            return throwable(basicClass);
        }
        if (PEARL.equals(transformedName)) {
            return pearl(basicClass);
        }
        return basicClass;
    }

    private static byte[] throwable(byte[] basicClass) {
        String what = "today's thrown projectiles (EntityThrowable.onUpdate)";
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "onUpdate", "func_70071_h_", "()V");
        if (m == null) {
            Asm.skipped("P180", what, "method not found");
            return basicClass;
        }
        AbstractInsnNode firstVec = null;
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() == Opcodes.NEW && VEC.equals(((TypeInsnNode) n).desc)) {
                firstVec = n;
                break;
            }
        }
        List<MethodInsnNode> traces = Asm.calls(m, Opcodes.INVOKEVIRTUAL, "net/minecraft/world/World", "rayTraceBlocks", "func_72933_a", TRACE_DESC);
        List<MethodInsnNode> positions = Asm.calls(m, Opcodes.INVOKEVIRTUAL, null, "setPosition", "func_70107_b", "(DDD)V");
        if (firstVec == null || traces.size() != 1 || positions.isEmpty()) {
            Asm.skipped("P180", what, "unexpected shape (new Vec3d " + (firstVec != null) + ", ray traces " + traces.size()
                    + ", setPosition calls " + positions.size() + ")");
            return basicClass;
        }
        // The trace's two ends, loaded from locals just before the call: the hook after it needs them again.
        MethodInsnNode trace = traces.get(0);
        AbstractInsnNode to = trace.getPrevious();
        AbstractInsnNode from = to == null ? null : to.getPrevious();
        if (from == null || to.getOpcode() != Opcodes.ALOAD || from.getOpcode() != Opcodes.ALOAD) {
            Asm.skipped("P180", what, "the ray trace's ends are not two locals");
            return basicClass;
        }
        InsnList before = new InsnList();
        before.add(new VarInsnNode(Opcodes.ALOAD, 0));
        before.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "beforeMove", THROWABLE_DESC, false));
        m.instructions.insertBefore(firstVec, before);

        InsnList traced = new InsnList();
        traced.add(new VarInsnNode(Opcodes.ALOAD, 0));
        traced.add(new VarInsnNode(Opcodes.ALOAD, ((VarInsnNode) from).var));
        traced.add(new VarInsnNode(Opcodes.ALOAD, ((VarInsnNode) to).var));
        traced.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "rayTrace",
                "(" + RESULT + "Lnet/minecraft/entity/projectile/EntityThrowable;L" + VEC + ";L" + VEC + ";)" + RESULT, false));
        m.instructions.insert(trace, traced);

        // The last setPosition(posX, posY, posZ): its receiver and three arguments are loaded just before it.
        MethodInsnNode last = positions.get(positions.size() - 1);
        AbstractInsnNode receiver = last;
        int fields = 0;
        int loads = 0;
        for (AbstractInsnNode n = last.getPrevious(); n != null; n = n.getPrevious()) {
            if (n.getOpcode() == Opcodes.GETFIELD) {
                fields++;
            } else if (n.getOpcode() == Opcodes.ALOAD && ((VarInsnNode) n).var == 0) {
                // three loads for the fields' owner, the fourth is setPosition's receiver
                if (++loads == 4 && fields == 3) {
                    receiver = n;
                    break;
                }
            } else if (n.getType() != AbstractInsnNode.LINE) {
                break;
            }
        }
        if (receiver == last) {
            Asm.skipped("P180", what, "the last setPosition is not setPosition(this.posX, this.posY, this.posZ)");
            return basicClass;
        }
        InsnList after = new InsnList();
        after.add(new VarInsnNode(Opcodes.ALOAD, 0));
        after.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "afterMove", THROWABLE_DESC, false));
        m.instructions.insertBefore(receiver, after);
        Asm.applied("P180", what);
        return Asm.write(node);
    }

    private static byte[] pearl(byte[] basicClass) {
        String what = "ender pearl owners (EntityEnderPearl.onUpdate)";
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "onUpdate", "func_70071_h_", "()V");
        if (m == null) {
            Asm.skipped("P181", what, "method not found");
            return basicClass;
        }
        List<MethodInsnNode> found = Asm.calls(m, Opcodes.INVOKEVIRTUAL, null, "getThrower", "func_85052_h", "()Lnet/minecraft/entity/EntityLivingBase;");
        if (found.size() != 1) {
            Asm.skipped("P181", what, found.size() + " getThrower calls, expected 1");
            return basicClass;
        }
        m.instructions.set(found.get(0), new MethodInsnNode(Opcodes.INVOKESTATIC, PEARLS, "throwerForTick",
                "(Lnet/minecraft/entity/item/EntityEnderPearl;)Lnet/minecraft/entity/EntityLivingBase;", false));
        Asm.applied("P181", what);
        return Asm.write(node);
    }
}
