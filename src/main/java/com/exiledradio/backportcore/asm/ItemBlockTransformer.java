package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P122 (docs/PATCHES.md): the mushroom blocks, the mushroom stem, farmland and the dirt path in 1.13's creative
 * menu and under their 1.13 names ({@code creative.MushroomBlocks}). Two heads in {@code ItemBlock}:
 * <ul>
 *   <li><b>P122-sub</b>, {@code getSubItems}: {@code if (MushroomBlocks.subItems(this, tab, items)) return;}</li>
 *   <li><b>P122-name</b>, {@code getTranslationKey(ItemStack)}: {@code String k = MushroomBlocks.translationKey(this,
 *       stack); if (k != null) return k;}</li>
 * </ul>
 * Both hooks answer for those four blocks' items only and leave every other item block to vanilla.
 */
public final class ItemBlockTransformer implements IClassTransformer {

    static final String PATCH = "P122";
    private static final String WHAT = "1.13's mushroom blocks, stem, farmland and dirt path items (ItemBlock)";
    private static final String TARGET = "net.minecraft.item.ItemBlock";
    private static final String HOOKS = "com/exiledradio/backportcore/creative/MushroomBlocks";
    private static final String ITEM_BLOCK = "Lnet/minecraft/item/ItemBlock;";
    private static final String STACK = "Lnet/minecraft/item/ItemStack;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (!TARGET.equals(transformedName) || basicClass == null) {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        MethodNode sub = Asm.method(node, "getSubItems", "func_150895_a",
                "(Lnet/minecraft/creativetab/CreativeTabs;Lnet/minecraft/util/NonNullList;)V");
        MethodNode key = Asm.method(node, "getTranslationKey", "func_77667_c", "(" + STACK + ")Ljava/lang/String;");
        if (sub == null || key == null) {
            Asm.skipped(PATCH, WHAT, "method not found");
            return basicClass;
        }
        InsnList loads = new InsnList();
        loads.add(new VarInsnNode(Opcodes.ALOAD, 0));
        loads.add(new VarInsnNode(Opcodes.ALOAD, 1));
        loads.add(new VarInsnNode(Opcodes.ALOAD, 2));
        InsnList ret = new InsnList();
        ret.add(new InsnNode(Opcodes.RETURN));
        AsmUtil.headReturnIf(sub, loads, HOOKS, "subItems",
                "(" + ITEM_BLOCK + "Lnet/minecraft/creativetab/CreativeTabs;Lnet/minecraft/util/NonNullList;)Z", ret);

        InsnList head = new InsnList();
        head.add(new VarInsnNode(Opcodes.ALOAD, 0));
        head.add(new VarInsnNode(Opcodes.ALOAD, 1));
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "translationKey", "(" + ITEM_BLOCK + STACK + ")Ljava/lang/String;", false));
        head.add(new InsnNode(Opcodes.DUP));
        LabelNode go = new LabelNode();
        head.add(new JumpInsnNode(Opcodes.IFNULL, go));
        head.add(new InsnNode(Opcodes.ARETURN));
        head.add(go);
        head.add(new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[] {"java/lang/String"}));
        head.add(new InsnNode(Opcodes.POP));
        key.instructions.insert(head);
        Asm.applied(PATCH, WHAT);
        return Asm.write(node);
    }
}
