package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.List;

/**
 * Patch P99 (docs/PATCHES.md): arrows and multi-box block shapes ({@code shape.ShapedBlock}). In
 * {@code EntityArrow.onUpdate} the one {@code world.rayTraceBlocks(Vec3d, Vec3d, boolean, boolean, boolean)} call goes to
 * {@code shape.ShapeHooks.arrowTrace} and the one {@code IBlockState.getCollisionBoundingBox(IBlockAccess, BlockPos)}
 * call to {@code arrowStuckBox}, each with the arrow ({@code this}) added as the last argument. Both answer as 1.12.2
 * does for every block that is not a {@code ShapedBlock}.
 *
 * <p>Straight-line code only: an {@code ALOAD 0} before each call and the call's owner changed. {@code EntityArrow} is
 * one of the classes Forge patches (its projectile impact event), so the shipped class is javac's, whose frames keep
 * {@code this} throughout; {@code this} is also read on the very next line at both places.
 */
public final class ArrowShapesTransformer implements IClassTransformer {

    static final String PATCH = "P99";
    private static final String WHAT = "arrows and multi-box block shapes (EntityArrow.onUpdate)";
    private static final String TARGET = "net.minecraft.entity.projectile.EntityArrow";
    private static final String HOOK = "com/exiledradio/backportcore/shape/ShapeHooks";
    private static final String TRACE_DESC = "(Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Vec3d;ZZZ)Lnet/minecraft/util/math/RayTraceResult;";
    private static final String BOX_DESC = "(Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/math/BlockPos;)Lnet/minecraft/util/math/AxisAlignedBB;";
    private static final String ARROW = "Lnet/minecraft/entity/projectile/EntityArrow;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "onUpdate", "func_70071_h_", "()V");
        if (m == null) {
            Asm.skipped(PATCH, WHAT, "method not found");
            return basicClass;
        }
        List<MethodInsnNode> traces = Asm.calls(m, Opcodes.INVOKEVIRTUAL, "net/minecraft/world/World", "rayTraceBlocks", "func_147447_a", TRACE_DESC);
        List<MethodInsnNode> boxes = Asm.calls(m, Opcodes.INVOKEINTERFACE, "net/minecraft/block/state/IBlockState",
                "getCollisionBoundingBox", "func_185890_d", BOX_DESC);
        if (traces.size() != 1 || boxes.size() != 1) {
            Asm.skipped(PATCH, WHAT, "expected one rayTraceBlocks and one getCollisionBoundingBox call, found "
                    + traces.size() + " and " + boxes.size());
            return basicClass;
        }
        swap(m, traces.get(0), "arrowTrace", "(Lnet/minecraft/world/World;" + TRACE_DESC.substring(1).replace(")L", ARROW + ")L"));
        swap(m, boxes.get(0), "arrowStuckBox", "(Lnet/minecraft/block/state/IBlockState;" + BOX_DESC.substring(1).replace(")L", ARROW + ")L"));
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }

    private static void swap(MethodNode m, MethodInsnNode call, String hook, String desc) {
        InsnList with = new InsnList();
        with.add(new VarInsnNode(Opcodes.ALOAD, 0));
        with.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, hook, desc, false));
        m.instructions.insertBefore(call, with);
        m.instructions.remove(call);
    }
}
