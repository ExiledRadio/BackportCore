package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P97 (docs/PATCHES.md): tile entity ids follow their blocks' renames. {@code TileEntity.create(World,
 * NBTTagCompound)} starts with {@code TileIds.rename(nbt)}, which rewrites the saved {@code id} of a supplied block's
 * tile when its block was renamed between Core's copy and its owner's (supply/tile/TileIds). No branch, so no frame.
 */
public final class TileIdsTransformer implements IClassTransformer {

    static final String PATCH = "P97";
    private static final String WHAT = "tile entity ids follow supplied-block renames (TileEntity.create)";
    private static final String TARGET = "net.minecraft.tileentity.TileEntity";
    private static final String DESC = "(Lnet/minecraft/world/World;Lnet/minecraft/nbt/NBTTagCompound;)Lnet/minecraft/tileentity/TileEntity;";
    private static final String HOOK = "com/exiledradio/backportcore/supply/tile/TileIds";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, "create", "func_190200_a", DESC);
        if (m == null || (m.access & Opcodes.ACC_STATIC) == 0) {
            Asm.skipped(PATCH, WHAT, "method not found");
            return basicClass;
        }
        InsnList head = new InsnList();
        head.add(new VarInsnNode(Opcodes.ALOAD, 1));
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK, "rename", "(Lnet/minecraft/nbt/NBTTagCompound;)V", false));
        m.instructions.insert(head);
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
