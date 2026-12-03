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
 * Patches P103 to P105: Item My Hold - Reforged (client only, {@code de.bene2212.holdmyitems}) holding the
 * backports' items the way it holds vanilla's. Only that mod's classes are touched; without it nothing loads.
 *
 * <ul>
 *   <li><b>P105</b>, {@code PoseFix.heldState(ItemBlock, ItemStack)}: Item My Hold holds {@code
 *       block.getStateFromMeta(item.getMetadata(damage))}. For Game Drops' wool slabs and stairs the item's damage is
 *       the dye color (0 to 15) but the block's metadata is a color index plus the half or facing bits, so cyan
 *       (9) was a top slab and an orange stair (1) was white, facing east; only white (0) was right. For a
 *       backport's block with subtypes the state the item places ({@code getStateForPlacement}, bottom half, the
 *       block's default facing) is held instead.</li>
 *   <li><b>P103</b> {@code HandModelCache.<clinit>} and <b>P104</b> {@code HeldItemRenderer.isPufferfishItem}: they take
 *       {@code minecraft:fish} metadata 2 for the pufferfish, but 2 is the clownfish (today's tropical fish) and 3
 *       the pufferfish, so a held tropical fish became a 3D pufferfish and the pufferfish stayed flat. The 2 is
 *       made a 3 in both.</li>
 * </ul>
 */
public final class ItemMyHoldTransformer implements IClassTransformer {

    static final String P_STATE = "P105";
    static final String P_FISH_MODEL = "P103";
    static final String P_FISH_SWAY = "P104";
    private static final String WHAT_FISH = "Item My Hold - Reforged's pufferfish hand model is the pufferfish's, not the "
            + "tropical fish's (fish metadata 3, not 2)";
    private static final String WHAT_STATE = "Item My Hold - Reforged holds the state its item places, not the block's "
            + "state of the item's damage (PoseFix.heldState)";
    private static final String POSE = "de.bene2212.holdmyitems.client.PoseFix";
    private static final String CACHE = "de.bene2212.holdmyitems.client.HandModelCache";
    private static final String RENDERER = "de.bene2212.holdmyitems.client.HeldItemRenderer";
    static final String HOOKS = "com/exiledradio/backportcore/compat/client/ItemMyHoldHooks";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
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
