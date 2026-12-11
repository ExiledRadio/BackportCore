package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P155 (docs/PATCHES.md): world data pack recipes in recipe book packets. At the start of
 * {@code ForgeHooks.sendRecipeBook(connection, state, recipes, display, guiOpen, filtering)}, both lists pass through
 * {@code WorldRecipes.visible(connection, list)}, which leaves out a world recipe whose registry id the player's client
 * never heard of (one a {@code /reload} added after it joined, on a client without Core). Straight-line code at the
 * method's start that stores the same type back into the parameter slots, so the frames stay valid.
 */
public final class WorldRecipeBookTransformer implements IClassTransformer {

    static final String PATCH = "P155";
    private static final String WHAT = "world data pack recipes in recipe book packets (ForgeHooks.sendRecipeBook)";
    private static final String TARGET = "net.minecraftforge.common.ForgeHooks";
    private static final String HOOK = "com/exiledradio/backportcore/recipe/WorldRecipes";
    private static final String CONNECTION = "Lnet/minecraft/network/NetHandlerPlayServer;";
    private static final String DESC = "(" + CONNECTION + "Lnet/minecraft/network/play/server/SPacketRecipeBook$State;Ljava/util/List;Ljava/util/List;ZZ)V";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "sendRecipeBook", "sendRecipeBook", DESC);
        if (m == null || (m.access & Opcodes.ACC_STATIC) == 0) {
            Asm.skipped(PATCH, WHAT, "sendRecipeBook not found");
            return basicClass;
        }
        InsnList head = new InsnList();
        for (int slot : new int[] {2, 3}) {
            head.add(new VarInsnNode(Opcodes.ALOAD, 0));
            head.add(new VarInsnNode(Opcodes.ALOAD, slot));
            head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "visible", "(" + CONNECTION + "Ljava/util/List;)Ljava/util/List;", false));
            head.add(new VarInsnNode(Opcodes.ASTORE, slot));
        }
        m.instructions.insert(head);
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
