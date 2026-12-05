package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;

/**
 * Patch P121 (docs/PATCHES.md): FML registers each mod's {@code @Mod.EventBusSubscriber} classes in class-name order.
 * {@code AutomaticEventSubscriber.inject} walks a {@code HashMultimap} of {@code ASMData}, which has no
 * {@code hashCode}, so the order changes on every start. A mod that registers blocks from more than one subscriber
 * class (every backport does) then gets different numeric block and item ids in each new world. The loop's one
 * {@code Set.iterator()} becomes {@code SubscriberOrder.sorted(Set)}.
 */
public final class SubscriberOrderTransformer implements IClassTransformer {

    static final String PATCH = "P121";
    private static final String WHAT = "@EventBusSubscriber classes in a fixed order (AutomaticEventSubscriber.inject)";
    private static final String TARGET = "net.minecraftforge.fml.common.AutomaticEventSubscriber";
    private static final String HOOK = "com/exiledradio/backportcore/util/SubscriberOrder";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode inject = Asm.method(node, "inject", "inject",
                "(Lnet/minecraftforge/fml/common/ModContainer;Lnet/minecraftforge/fml/common/discovery/ASMDataTable;"
                        + "Lnet/minecraftforge/fml/relauncher/Side;)V");
        if (inject == null) {
            Asm.skipped(PATCH, WHAT, "inject not found");
            return basicClass;
        }
        List<MethodInsnNode> loops = Asm.calls(inject, Opcodes.INVOKEINTERFACE, "java/util/Set", "iterator", "iterator",
                "()Ljava/util/Iterator;");
        if (loops.size() != 1) {
            Asm.skipped(PATCH, WHAT, "unexpected shape (" + loops.size() + " Set loops)");
            return basicClass;
        }
        // Same stack before and after (the set in, an iterator out): the frames stay valid.
        inject.instructions.set(loops.get(0), new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "sorted",
                "(Ljava/util/Set;)Ljava/util/Iterator;", false));
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
