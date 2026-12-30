package com.exiledradio.backportcore.asm;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import net.minecraft.launchwrapper.IClassTransformer;

/**
 * Patch P336 (docs/PATCHES.md): entity searches in a box wider than anything loaded look only where entities are.
 * {@code World.getEntitiesInAABBexcluding} and {@code getEntitiesWithinAABB} start with
 * {@code box = entity.EntityBoxes.reach(this, box)}.
 */
public final class EntitySearchTransformer implements IClassTransformer {

    static final String PATCH = "P336";
    private static final String WHAT = "entity searches in huge boxes (World.getEntitiesInAABBexcluding, getEntitiesWithinAABB)";
    private static final String BOX = "Lnet/minecraft/util/math/AxisAlignedBB;";
    private static final String HOOK = "com/exiledradio/backportcore/entity/EntityBoxes";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!"net.minecraft.world.World".equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode excluding = Asm.method(node, "getEntitiesInAABBexcluding", "func_175674_a",
                "(Lnet/minecraft/entity/Entity;" + BOX + "Lcom/google/common/base/Predicate;)Ljava/util/List;");
        MethodNode within = Asm.method(node, "getEntitiesWithinAABB", "func_175647_a",
                "(Ljava/lang/Class;" + BOX + "Lcom/google/common/base/Predicate;)Ljava/util/List;");
        if (excluding == null || within == null) {
            Asm.skipped(PATCH, WHAT, "a method was not found");
            return basicClass;
        }
        for (MethodNode m : new MethodNode[] {excluding, within}) {
            InsnList first = new InsnList();
            first.add(new VarInsnNode(Opcodes.ALOAD, 0));
            first.add(new VarInsnNode(Opcodes.ALOAD, 2));
            first.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "reach", "(Lnet/minecraft/world/World;" + BOX + ")" + BOX, false));
            first.add(new VarInsnNode(Opcodes.ASTORE, 2));
            m.instructions.insert(first);
        }
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
