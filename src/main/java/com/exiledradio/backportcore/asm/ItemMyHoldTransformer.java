package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patches P102 and P103: Item My Hold - Reforged (client only, {@code de.bene2212.holdmyitems}) holding the
 * backports' items the way it holds vanilla's. Only that mod's classes are touched; without it nothing loads.
 *
 * <ul>
 *   <li><b>P102</b>, {@code HMITags.isCombinationStepSoundBlock(IBlockState)} (and {@code isWoolCarpet}, a sideways nudge): it sends every cloth block (wool,
 *       carpet) down its flat-item path instead of drawing the block. Vanilla has no cloth slab or stair, so Game
 *       Drops' wool slabs and stairs were drawn as tilted, oddly sized items while every other slab and stair is a
 *       small block in the hand. At its start, {@code compat.client.ItemMyHoldHooks.heldAsBlock(state)} returning
 *       true makes it answer false for a backport's slab or stair only.</li>
 *   <li><b>P103</b> {@code HandModelCache.<clinit>} and <b>P104</b> {@code HeldItemRenderer.isPufferfishItem}: they take
 *       {@code minecraft:fish} metadata 2 for the pufferfish, but 2 is the clownfish (today's tropical fish) and 3
 *       the pufferfish, so a held tropical fish became a 3D pufferfish and the pufferfish stayed flat. The 2 is
 *       made a 3 in both.</li>
 * </ul>
 */
public final class ItemMyHoldTransformer implements IClassTransformer {

    static final String P_CLOTH = "P102";
    static final String P_STATE = "P105";
    static final String P_FISH_MODEL = "P103";
    static final String P_FISH_SWAY = "P104";
    private static final String WHAT_CLOTH = "Item My Hold - Reforged draws the backports' wool slabs and stairs as blocks "
            + "(HMITags.isCombinationStepSoundBlock)";
    private static final String WHAT_FISH = "Item My Hold - Reforged's pufferfish hand model is the pufferfish's, not the "
            + "tropical fish's (fish metadata 3, not 2)";
    private static final String WHAT_STATE = "Item My Hold - Reforged holds the state its item places, not the block's "
            + "state of the item's damage (PoseFix.heldState)";
    private static final String POSE = "de.bene2212.holdmyitems.client.PoseFix";
    private static final String TAGS = "de.bene2212.holdmyitems.util.HMITags";
    private static final String CACHE = "de.bene2212.holdmyitems.client.HandModelCache";
    private static final String RENDERER = "de.bene2212.holdmyitems.client.HeldItemRenderer";
    static final String HOOKS = "com/exiledradio/backportcore/compat/client/ItemMyHoldHooks";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        if (TAGS.equals(transformedName)) {
            return cloth(basicClass);
        }
        if (POSE.equals(transformedName)) {
            return state(basicClass);
        }
        if (CACHE.equals(transformedName)) {
            return fish(basicClass, P_FISH_MODEL, "<clinit>", "()V", true);
        }
        if (RENDERER.equals(transformedName)) {
            return fish(basicClass, P_FISH_SWAY, "isPufferfishItem", "(Lnet/minecraft/item/ItemStack;)Z", false);
        }
        return basicClass;
    }

    static byte[] cloth(byte[] basicClass) {
        ClassNode node = Asm.read(basicClass);
        // isWoolCarpet nudges a cloth item sideways before either path; a slab or stair drawn as a block is not.
        String[] names = {"isCombinationStepSoundBlock", "isWoolCarpet"};
        MethodNode[] methods = new MethodNode[names.length];
        for (int k = 0; k < names.length; k++) {
            methods[k] = Asm.method(node, names[k], names[k], "(Lnet/minecraft/block/state/IBlockState;)Z");
            if (methods[k] == null || (methods[k].access & Opcodes.ACC_STATIC) == 0) {
                Asm.skipped(P_CLOTH, WHAT_CLOTH, "static " + names[k] + "(IBlockState) not found");
                return basicClass;
            }
        }
        for (MethodNode m : methods) {
            InsnList test = new InsnList();
            test.add(new VarInsnNode(Opcodes.ALOAD, 0));
            test.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "heldAsBlock",
                    "(Lnet/minecraft/block/state/IBlockState;)Z", false));
            InsnList body = new InsnList();
            body.add(new InsnNode(Opcodes.ICONST_0));
            body.add(new InsnNode(Opcodes.IRETURN));
            if (!AsmUtil.ifAtHead(node, m, test, body)) {
                Asm.skipped(P_CLOTH, WHAT_CLOTH, m.name + " starts on a frame");
                return basicClass;
            }
        }
        Asm.applied(P_CLOTH, WHAT_CLOTH);
        return Asm.write(node);
    }

    /**
     * P105: {@code PoseFix.heldState(ItemBlock, ItemStack)} starts with {@code if (ItemMyHoldHooks.heldStateWrong(item,
     * stack)) return ItemMyHoldHooks.heldState(item, stack);}.
     */
    static byte[] state(byte[] basicClass) {
        ClassNode node = Asm.read(basicClass);
        String desc = "(Lnet/minecraft/item/ItemBlock;Lnet/minecraft/item/ItemStack;)Lnet/minecraft/block/state/IBlockState;";
        MethodNode m = Asm.method(node, "heldState", "heldState", desc);
        if (m == null || (m.access & Opcodes.ACC_STATIC) == 0) {
            Asm.skipped(P_STATE, WHAT_STATE, "static heldState(ItemBlock, ItemStack) not found");
            return basicClass;
        }
        InsnList test = new InsnList();
        test.add(new VarInsnNode(Opcodes.ALOAD, 0));
        test.add(new VarInsnNode(Opcodes.ALOAD, 1));
        test.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "heldStateWrong",
                "(Lnet/minecraft/item/ItemBlock;Lnet/minecraft/item/ItemStack;)Z", false));
        InsnList body = new InsnList();
        body.add(new VarInsnNode(Opcodes.ALOAD, 0));
        body.add(new VarInsnNode(Opcodes.ALOAD, 1));
        body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "heldState", desc, false));
        body.add(new InsnNode(Opcodes.ARETURN));
        if (!AsmUtil.ifAtHead(node, m, test, body)) {
            Asm.skipped(P_STATE, WHAT_STATE, "heldState starts on a frame");
            return basicClass;
        }
        Asm.applied(P_STATE, WHAT_STATE);
        return Asm.write(node);
    }

    /**
     * Makes the one metadata 2 in the method a 3: in {@code <clinit>} the {@code ICONST_2} right after the constant
     * "pufferfish_hand", in {@code isPufferfishItem} its only {@code ICONST_2}.
     */
    static byte[] fish(byte[] basicClass, String patch, String method, String desc, boolean afterName) {
        ClassNode node = Asm.read(basicClass);
        MethodNode m = null;
        for (MethodNode candidate : node.methods) {
            if (method.equals(candidate.name) && desc.equals(candidate.desc)) {
                m = candidate;
            }
        }
        if (m == null) {
            Asm.skipped(patch, WHAT_FISH, method + desc + " not found in " + node.name);
            return basicClass;
        }
        AbstractInsnNode two = null;
        int found = 0;
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
            if (afterName) {
                if (i instanceof LdcInsnNode && "pufferfish_hand".equals(((LdcInsnNode) i).cst)) {
                    AbstractInsnNode next = AsmUtil.next(i);
                    if (next != null && next.getOpcode() == Opcodes.ICONST_2) {
                        two = next;
                        found++;
                    }
                }
            } else if (i.getOpcode() == Opcodes.ICONST_2) {
                two = i;
                found++;
            }
        }
        if (found != 1) {
            Asm.skipped(patch, WHAT_FISH, "expected one metadata 2 in " + node.name + "." + method + ", found " + found);
            return basicClass;
        }
        m.instructions.set(two, new InsnNode(Opcodes.ICONST_3));
        Asm.applied(patch, WHAT_FISH);
        return Asm.write(node);
    }
}
