package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P214 (docs/PATCHES.md): water in other mods' models takes the biome's water color. Vanilla's
 * {@code FaceBakery.makeBakedQuad} (the {@code ModelRotation} overload calls Forge's) passes its result through
 * {@code WaterTint.quad(quad)}; {@code BlockColors.colorMultiplier} and
 * {@code ItemColors.colorMultiplier} answer {@code WaterTint.TINT} themselves, before any mod's handler.
 */
public final class WaterTintTransformer implements IClassTransformer {

    static final String PATCH = "P214";
    private static final String HOOKS = "com/exiledradio/backportcore/render/client/WaterTint";
    /** {@code WaterTint.TINT}, which this class may not load. */
    private static final int TINT = 0x57A7E4;
    private static final String QUAD = "Lnet/minecraft/client/renderer/block/model/BakedQuad;";
    private static final String SPRITE = "Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;";
    private static final String BAKE = "(Lorg/lwjgl/util/vector/Vector3f;Lorg/lwjgl/util/vector/Vector3f;"
            + "Lnet/minecraft/client/renderer/block/model/BlockPartFace;" + SPRITE + "Lnet/minecraft/util/EnumFacing;"
            + "Lnet/minecraftforge/common/model/ITransformation;Lnet/minecraft/client/renderer/block/model/BlockPartRotation;ZZ)" + QUAD;
    private static final String POS = "Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/util/math/BlockPos;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        if ("net.minecraft.client.renderer.block.model.FaceBakery".equals(transformedName)) {
            return bakery(basicClass);
        }
        if ("net.minecraft.client.renderer.color.BlockColors".equals(transformedName)) {
            return colors(basicClass, "func_186724_a", "(Lnet/minecraft/block/state/IBlockState;" + POS + "I)I", 4, true);
        }
        if ("net.minecraft.client.renderer.color.ItemColors".equals(transformedName)) {
            return colors(basicClass, "func_186728_a", "(Lnet/minecraft/item/ItemStack;I)I", 2, false);
        }
        return basicClass;
    }

    private static byte[] bakery(byte[] file) {
        String what = "water in models (FaceBakery.makeBakedQuad)";
        ClassNode node = Asm.read(file);
        MethodNode m = Asm.method(node, "makeBakedQuad", "func_178414_a", BAKE);
        if (m == null) {
            Asm.skipped(PATCH, what, "method not found");
            return file;
        }
        int done = 0;
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i.getOpcode() == Opcodes.ARETURN) {
                m.instructions.insertBefore(i, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "quad", "(" + QUAD + ")" + QUAD, false));
                done++;
            }
        }
        if (done == 0) {
            Asm.skipped(PATCH, what, "no return");
            return file;
        }
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }

    private static byte[] colors(byte[] file, String srg, String desc, int tint, boolean block) {
        String what = "water in models (" + (block ? "BlockColors" : "ItemColors") + ".colorMultiplier)";
        ClassNode node = Asm.read(file);
        MethodNode m = Asm.method(node, "colorMultiplier", srg, desc);
        if (m == null) {
            Asm.skipped(PATCH, what, "method not found");
            return file;
        }
        InsnList in = new InsnList();
        LabelNode on = new LabelNode();
        in.add(new VarInsnNode(Opcodes.ILOAD, tint));
        in.add(new LdcInsnNode(TINT));
        in.add(new JumpInsnNode(Opcodes.IF_ICMPNE, on));
        if (block) {
            in.add(new VarInsnNode(Opcodes.ALOAD, 2));
            in.add(new VarInsnNode(Opcodes.ALOAD, 3));
            in.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "block", "(" + POS + ")I", false));
        } else {
            in.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "item", "()I", false));
        }
        in.add(new InsnNode(Opcodes.IRETURN));
        in.add(on);
        in.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        m.instructions.insert(in);
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }
}
