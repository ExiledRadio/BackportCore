package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P196 (docs/PATCHES.md): the {@code minecraft:equippable} component and resource packs' equipment assets. Each
 * hook stands at the head of its method and leaves a stack without either to 1.12.2.
 * <ul>
 * <li>{@code EntityLiving.getSlotForItemStack}: the component's slot;</li>
 * <li>{@code LayerArmorBase.renderArmorLayer}, {@code LayerElytra}, {@code LayerCustomHead} and
 *     {@code LayerCape.doRenderLayer}: what is worn, as the asset says ({@code WornEquipment});</li>
 * <li>{@code EntityLivingBase.updateElytra}, {@code EntityPlayerSP.onLivingUpdate},
 *     {@code NetHandlerPlayServer.processEntityAction} and {@code ItemElytra.isUsable}: what has the {@code glider}
 *     component counts as an elytra. Vanilla's own calls stay where they are, for other mods' hooks.</li>
 * </ul>
 */
public final class EquippablesTransformer implements IClassTransformer {

    static final String PATCH = "P196";
    private static final String COMMON = "com/exiledradio/backportcore/worn/Equippables";
    private static final String CLIENT = "com/exiledradio/backportcore/worn/client/WornEquipment";
    private static final String LAYERS = "net/minecraft/client/renderer/entity/layers/";
    private static final String LIVING = "Lnet/minecraft/entity/EntityLivingBase;";
    private static final String PLAYER = "Lnet/minecraft/client/entity/AbstractClientPlayer;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.entity.EntityLiving": {
                ClassNode node = Asm.read(basicClass);
                MethodNode m = Asm.method(node, "getSlotForItemStack", "func_184640_d",
                        "(Lnet/minecraft/item/ItemStack;)Lnet/minecraft/inventory/EntityEquipmentSlot;");
                if (m == null) {
                    Asm.skipped(PATCH, "equippable (EntityLiving)", "getSlotForItemStack not found");
                    return basicClass;
                }
                InsnList h = new InsnList();
                LabelNode own = new LabelNode();
                h.add(new VarInsnNode(Opcodes.ALOAD, 0));
                h.add(new MethodInsnNode(Opcodes.INVOKESTATIC, COMMON, "slot", m.desc, false));
                h.add(new InsnNode(Opcodes.DUP));
                h.add(new JumpInsnNode(Opcodes.IFNULL, own));
                h.add(new InsnNode(Opcodes.ARETURN));
                h.add(own);
                h.add(new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[] {"net/minecraft/inventory/EntityEquipmentSlot"}));
                h.add(new InsnNode(Opcodes.POP));
                m.instructions.insert(h);
                Asm.applied(PATCH, "equippable (EntityLiving)");
                return Asm.write(node);
            }
            case "net.minecraft.entity.EntityLivingBase":
                return glide(basicClass, "updateElytra", "func_184616_r", "()V");
            case "net.minecraft.client.entity.EntityPlayerSP":
                return glide(basicClass, "onLivingUpdate", "func_70636_d", "()V");
            case "net.minecraft.network.NetHandlerPlayServer":
                return glide(basicClass, "processEntityAction", "func_147357_a", "(Lnet/minecraft/network/play/client/CPacketEntityAction;)V");
            case "net.minecraft.item.ItemElytra": {
                ClassNode node = Asm.read(basicClass);
                MethodNode m = Asm.method(node, "isUsable", "func_185069_d", "(Lnet/minecraft/item/ItemStack;)Z");
                if (m == null) {
                    Asm.skipped(PATCH, "glider (ItemElytra)", "isUsable not found");
                    return basicClass;
                }
                InsnList h = new InsnList();
                LabelNode own = new LabelNode();
                h.add(new VarInsnNode(Opcodes.ALOAD, 0));
                h.add(new MethodInsnNode(Opcodes.INVOKESTATIC, COMMON, "unbreaking", m.desc, false));
                h.add(new JumpInsnNode(Opcodes.IFEQ, own));
                h.add(new InsnNode(Opcodes.ICONST_1));
                h.add(new InsnNode(Opcodes.IRETURN));
                h.add(own);
                h.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
                m.instructions.insert(h);
                Asm.applied(PATCH, "glider (ItemElytra)");
                return Asm.write(node);
            }
            case "net.minecraft.client.renderer.entity.layers.LayerArmorBase":
                return head(basicClass, "renderArmorLayer", "func_188361_a", "(" + LIVING + "FFFFFFFLnet/minecraft/inventory/EntityEquipmentSlot;)V", "armor");
            case "net.minecraft.client.renderer.entity.layers.LayerElytra":
                return head(basicClass, "doRenderLayer", "func_177141_a", "(" + LIVING + "FFFFFFF)V", "elytra");
            case "net.minecraft.client.renderer.entity.layers.LayerCustomHead":
                return head(basicClass, "doRenderLayer", "func_177141_a", "(" + LIVING + "FFFFFFF)V", "head");
            case "net.minecraft.client.renderer.entity.layers.LayerCape":
                return head(basicClass, "doRenderLayer", "func_177141_a", "(" + PLAYER + "FFFFFFF)V", "cape");
            default:
                return basicClass;
        }
    }

    /** {@code stack.getItem() == Items.ELYTRA}: {@code Equippables.elytra(item, stack)} stands in for the item. */
    private static byte[] glide(byte[] basicClass, String mcp, String srg, String desc) {
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, mcp, srg, desc);
        String what = "glider (" + node.name.substring(node.name.lastIndexOf('/') + 1) + ")";
        if (m != null) {
            for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
                AbstractInsnNode next = i.getNext();
                if (i instanceof MethodInsnNode && ((MethodInsnNode) i).desc.equals("()Lnet/minecraft/item/Item;")
                        && next instanceof FieldInsnNode && (((FieldInsnNode) next).name.equals("ELYTRA") || ((FieldInsnNode) next).name.equals("field_185160_cR"))
                        && i.getPrevious() instanceof VarInsnNode && i.getPrevious().getOpcode() == Opcodes.ALOAD) {
                    InsnList h = new InsnList();
                    h.add(new VarInsnNode(Opcodes.ALOAD, ((VarInsnNode) i.getPrevious()).var));
                    h.add(new MethodInsnNode(Opcodes.INVOKESTATIC, COMMON, "elytra",
                            "(Lnet/minecraft/item/Item;Lnet/minecraft/item/ItemStack;)Lnet/minecraft/item/Item;", false));
                    m.instructions.insert(i, h);
                    Asm.applied(PATCH, what);
                    return Asm.write(node);
                }
            }
        }
        Asm.skipped(PATCH, what, mcp + " has no elytra check");
        return basicClass;
    }

    private static byte[] head(byte[] basicClass, String mcp, String srg, String desc, String hook) {
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, mcp, srg, desc);
        String what = "equippable (" + node.name.substring(node.name.lastIndexOf('/') + 1) + ")";
        if (m == null) {
            Asm.skipped(PATCH, what, mcp + " not found");
            return basicClass;
        }
        InsnList h = new InsnList();
        LabelNode own = new LabelNode();
        String with;
        if (hook.equals("cape")) {
            h.add(new VarInsnNode(Opcodes.ALOAD, 1));
            with = "(" + PLAYER + ")Z";
        } else if (hook.equals("head")) {
            h.add(new VarInsnNode(Opcodes.ALOAD, 0));
            h.add(new VarInsnNode(Opcodes.ALOAD, 1));
            h.add(new VarInsnNode(Opcodes.FLOAD, 8));
            with = "(L" + LAYERS + "LayerCustomHead;" + LIVING + "F)Z";
        } else {
            h.add(new VarInsnNode(Opcodes.ALOAD, 0));
            int i = 1;
            for (Type t : Type.getArgumentTypes(desc)) {
                h.add(new VarInsnNode(t.getOpcode(Opcodes.ILOAD), i++));
            }
            with = "(L" + LAYERS + (hook.equals("armor") ? "LayerArmorBase;" : "LayerElytra;") + desc.substring(1, desc.length() - 1) + "Z";
        }
        h.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CLIENT, hook, with, false));
        h.add(new JumpInsnNode(Opcodes.IFEQ, own));
        h.add(new InsnNode(Opcodes.RETURN));
        h.add(own);
        h.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        m.instructions.insert(h);
        Asm.applied(PATCH, what);
        return Asm.write(node);
    }
}
