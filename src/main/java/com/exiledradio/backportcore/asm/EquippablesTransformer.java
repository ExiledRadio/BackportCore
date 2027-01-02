package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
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
 * <li>{@code LayerArmorBase.renderArmorLayer}, {@code LayerElytra}, {@code LayerCustomHead}, {@code LayerSaddle},
 *     {@code LayerLlamaDecor} and {@code LayerCape.doRenderLayer}: what is worn, as the asset says ({@code WornEquipment});</li>
 * <li>{@code EntityLivingBase.updateElytra}, {@code EntityPlayerSP.onLivingUpdate},
 *     {@code NetHandlerPlayServer.processEntityAction} and {@code ItemElytra.isUsable}: what has the {@code glider}
 *     component counts as an elytra, in any slot its {@code equippable} names. Vanilla's own calls stay where they
 *     are, for other mods' hooks;</li>
 * <li>{@code ItemStack.interactWithEntity}, {@code EntityLiving.updateEquipmentIfNeeded}, {@code Item.isValidArmor},
 *     {@code BlockDispenser.getBehavior} and {@code ItemArmor.dispenseArmor}: what goes on whom;</li>
 * <li>{@code ArmorProperties.applyArmor}: {@code damage_on_hurt};</li>
 * <li>{@code AbstractHorse}, {@code EntityHorse}, {@code EntityLlama} and {@code ContainerHorseInventory}'s saddle slot:
 *     what is a saddle or armor to a horse, and {@code AnimalGear} told of a change.</li>
 * </ul>
 */
public final class EquippablesTransformer implements IClassTransformer {

    static final String PATCH = "P196";
    private static final String COMMON = "com/exiledradio/backportcore/worn/Equippables";
    private static final String CLIENT = "com/exiledradio/backportcore/worn/client/WornEquipment";
    private static final String LAYERS = "net/minecraft/client/renderer/entity/layers/";
    private static final String LIVING = "Lnet/minecraft/entity/EntityLivingBase;";
    private static final String PLAYER = "Lnet/minecraft/client/entity/AbstractClientPlayer;";
    private static final String STACK = "Lnet/minecraft/item/ItemStack;";
    private static final String SLOT = "Lnet/minecraft/inventory/EntityEquipmentSlot;";
    private static final String HORSE = "Lnet/minecraft/entity/passive/AbstractHorse;";
    private static final String GEAR = "com/exiledradio/backportcore/worn/AnimalGear";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.entity.EntityLiving":
                return mobSlot(basicClass);
            case "net.minecraft.entity.EntityLivingBase":
                return glide(basicClass, "updateElytra", "func_184616_r", "()V");
            case "net.minecraft.client.entity.EntityPlayerSP":
                return glide(basicClass, "onLivingUpdate", "func_70636_d", "()V");
            case "net.minecraft.network.NetHandlerPlayServer":
                return glide(basicClass, "processEntityAction", "func_147357_a", "(Lnet/minecraft/network/play/client/CPacketEntityAction;)V");
            case "net.minecraft.item.ItemStack": {
                ClassNode node = Asm.read(basicClass);
                test(node, "interactWithEntity", "func_111282_a", "(Lnet/minecraft/entity/player/EntityPlayer;" + LIVING + "Lnet/minecraft/util/EnumHand;)Z",
                        "interact", "(" + STACK + "Lnet/minecraft/entity/player/EntityPlayer;" + LIVING + ")Z", ret(1), 0, 1, 2);
                return Asm.write(node);
            }
            case "net.minecraft.item.Item": {
                ClassNode node = Asm.read(basicClass);
                test(node, "isValidArmor", "isValidArmor", "(" + STACK + SLOT + "Lnet/minecraft/entity/Entity;)Z", "barred",
                        "(" + STACK + "Lnet/minecraft/entity/Entity;)Z", ret(0), 1, 3);
                return Asm.write(node);
            }
            case "net.minecraft.block.BlockDispenser": {
                ClassNode node = Asm.read(basicClass);
                orNull(node, "getBehavior", "func_149940_a", "(" + STACK + ")Lnet/minecraft/dispenser/IBehaviorDispenseItem;", "behavior", 1);
                return Asm.write(node);
            }
            case "net.minecraft.item.ItemArmor": {
                ClassNode node = Asm.read(basicClass);
                orNull(node, "dispenseArmor", "func_185082_a", "(Lnet/minecraft/dispenser/IBlockSource;" + STACK + ")" + STACK, "dispenseArmor", 0, 1);
                return Asm.write(node);
            }
            case "net.minecraftforge.common.ISpecialArmor$ArmorProperties":
                return wear(basicClass);
            case "net.minecraft.entity.passive.AbstractHorse": {
                ClassNode node = Asm.read(basicClass);
                saddles(node, null);
                end(node, "updateHorseSlots", "func_110232_cE", "()V", "changed", "(" + HORSE + ")V");
                return Asm.write(node);
            }
            case "net.minecraft.inventory.ContainerHorseInventory$1":
                return saddleSlot(basicClass);
            case "net.minecraft.entity.passive.EntityHorse": {
                ClassNode node = Asm.read(basicClass);
                armor(node);
                end(node, "setHorseArmorStack", "func_146086_d", "(" + STACK + ")V", "armored", "(Lnet/minecraft/entity/passive/EntityHorse;)V");
                return Asm.write(node);
            }
            case "net.minecraft.entity.passive.EntityLlama": {
                ClassNode node = Asm.read(basicClass);
                armor(node);
                return Asm.write(node);
            }
            case "net.minecraft.item.ItemElytra":
                return usableElytra(basicClass);
            case "net.minecraft.client.renderer.entity.layers.LayerArmorBase":
                return head(basicClass, "renderArmorLayer", "func_188361_a", "(" + LIVING + "FFFFFFFLnet/minecraft/inventory/EntityEquipmentSlot;)V", "armor");
            case "net.minecraft.client.renderer.entity.layers.LayerElytra":
                return head(basicClass, "doRenderLayer", "func_177141_a", "(" + LIVING + "FFFFFFF)V", "elytra");
            case "net.minecraft.client.renderer.entity.layers.LayerCustomHead":
                return head(basicClass, "doRenderLayer", "func_177141_a", "(" + LIVING + "FFFFFFF)V", "head");
            case "net.minecraft.client.renderer.entity.layers.LayerSaddle":
                return head(basicClass, "doRenderLayer", "func_177141_a", "(Lnet/minecraft/entity/passive/EntityPig;FFFFFFF)V", "saddle");
            case "net.minecraft.client.renderer.entity.layers.LayerLlamaDecor":
                return head(basicClass, "doRenderLayer", "func_177141_a", "(Lnet/minecraft/entity/passive/EntityLlama;FFFFFFF)V", "carpet");
            case "net.minecraft.client.renderer.entity.layers.LayerCape":
                return head(basicClass, "doRenderLayer", "func_177141_a", "(" + PLAYER + "FFFFFFF)V", "cape");
            default:
                return basicClass;
        }
    }

    /** {@code EntityLiving}: the slot the component names, and what a mob picks up. */
    private static byte[] mobSlot(byte[] basicClass) {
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
        test(node, "updateEquipmentIfNeeded", "func_175445_a", "(Lnet/minecraft/entity/item/EntityItem;)V", "pickUp",
                "(Lnet/minecraft/entity/EntityLiving;Lnet/minecraft/entity/item/EntityItem;)Z", new InsnNode(Opcodes.RETURN), 0, 1);
        return Asm.write(node);
    }

    /** The saddle slot of {@code ContainerHorseInventory}, an anonymous class that keeps the horse in a field. */
    private static byte[] saddleSlot(byte[] basicClass) {
        ClassNode node = Asm.read(basicClass);
        for (FieldNode f : node.fields) {
            if (f.desc.equals(HORSE)) {
                saddles(node, f.name);
                return Asm.write(node);
            }
        }
        Asm.skipped(PATCH, "equippable (ContainerHorseInventory)", "no horse in the saddle slot");
        return basicClass;
    }

    /** {@code ItemElytra.isUsable}: a stack that never breaks can always glide. */
    private static byte[] usableElytra(byte[] basicClass) {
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

    private static String simple(ClassNode node) {
        return "equippable (" + node.name.substring(node.name.lastIndexOf('/') + 1) + ")";
    }

    private static InsnList load(int... vars) {
        InsnList h = new InsnList();
        for (int v : vars) {
            h.add(new VarInsnNode(Opcodes.ALOAD, v));
        }
        return h;
    }

    private static InsnNode[] ret(int value) {
        return new InsnNode[] {new InsnNode(value == 0 ? Opcodes.ICONST_0 : Opcodes.ICONST_1), new InsnNode(Opcodes.IRETURN)};
    }

    private static void test(ClassNode node, String mcp, String srg, String desc, String hook, String with, InsnNode ret, int... vars) {
        test(node, mcp, srg, desc, hook, with, new InsnNode[] {ret}, vars);
    }

    /** {@code if (Equippables.hook(vars)) return ret;} at the head. */
    private static void test(ClassNode node, String mcp, String srg, String desc, String hook, String with, InsnNode[] ret, int... vars) {
        MethodNode m = Asm.method(node, mcp, srg, desc);
        if (m == null) {
            Asm.skipped(PATCH, simple(node), mcp + " not found");
            return;
        }
        InsnList h = load(vars);
        LabelNode own = new LabelNode();
        h.add(new MethodInsnNode(Opcodes.INVOKESTATIC, COMMON, hook, with, false));
        h.add(new JumpInsnNode(Opcodes.IFEQ, own));
        for (InsnNode r : ret) {
            h.add(r);
        }
        h.add(own);
        h.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
        m.instructions.insert(h);
        Asm.applied(PATCH, simple(node));
    }

    /** {@code x = Equippables.hook(vars); if (x != null) return x;} at the head. */
    private static void orNull(ClassNode node, String mcp, String srg, String desc, String hook, int... vars) {
        MethodNode m = Asm.method(node, mcp, srg, desc);
        if (m == null) {
            Asm.skipped(PATCH, simple(node), mcp + " not found");
            return;
        }
        InsnList h = load(vars);
        LabelNode own = new LabelNode();
        h.add(new MethodInsnNode(Opcodes.INVOKESTATIC, COMMON, hook, desc, false));
        h.add(new InsnNode(Opcodes.DUP));
        h.add(new JumpInsnNode(Opcodes.IFNULL, own));
        h.add(new InsnNode(Opcodes.ARETURN));
        h.add(own);
        h.add(new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[] {Type.getReturnType(desc).getInternalName()}));
        h.add(new InsnNode(Opcodes.POP));
        m.instructions.insert(h);
        Asm.applied(PATCH, simple(node));
    }

    /** {@code AnimalGear.hook(this)} before every return. */
    private static void end(ClassNode node, String mcp, String srg, String desc, String hook, String with) {
        MethodNode m = Asm.method(node, mcp, srg, desc);
        if (m == null) {
            Asm.skipped(PATCH, simple(node), mcp + " not found");
            return;
        }
        for (AbstractInsnNode i : m.instructions.toArray()) {
            if (i.getOpcode() == Opcodes.RETURN) {
                InsnList h = load(0);
                h.add(new MethodInsnNode(Opcodes.INVOKESTATIC, GEAR, hook, with, false));
                m.instructions.insertBefore(i, h);
            }
        }
        Asm.applied(PATCH, simple(node));
    }

    /** {@code stack.getItem()} compared with {@code Items.SADDLE}: {@code Equippables.saddle(item, stack, horse)} stands in. */
    private static void saddles(ClassNode node, String horse) {
        int n = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode i : m.instructions.toArray()) {
                AbstractInsnNode next = i.getNext();
                if (i instanceof MethodInsnNode && ((MethodInsnNode) i).desc.equals("()Lnet/minecraft/item/Item;")
                        && next instanceof FieldInsnNode && Asm.named(((FieldInsnNode) next).name, "SADDLE", "field_151141_av")
                        && i.getPrevious() instanceof VarInsnNode && i.getPrevious().getOpcode() == Opcodes.ALOAD) {
                    InsnList h = load(((VarInsnNode) i.getPrevious()).var, 0);
                    if (horse != null) {
                        h.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, horse, HORSE));
                    }
                    h.add(new MethodInsnNode(Opcodes.INVOKESTATIC, COMMON, "saddle",
                            "(Lnet/minecraft/item/Item;" + STACK + HORSE + ")Lnet/minecraft/item/Item;", false));
                    m.instructions.insert(i, h);
                    n++;
                }
            }
        }
        if (n == 0) {
            Asm.skipped(PATCH, simple(node), "no saddle check");
        } else {
            Asm.applied(PATCH, simple(node));
        }
    }

    /** Head of {@code isArmor(ItemStack)}: {@code Equippables.armor}, below 0 for the method's own answer. */
    private static void armor(ClassNode node) {
        MethodNode m = Asm.method(node, "isArmor", "func_190682_f", "(" + STACK + ")Z");
        if (m == null) {
            Asm.skipped(PATCH, simple(node), "isArmor not found");
            return;
        }
        InsnList h = load(0, 1);
        LabelNode own = new LabelNode();
        h.add(new MethodInsnNode(Opcodes.INVOKESTATIC, COMMON, "armor", "(" + HORSE + STACK + ")I", false));
        h.add(new InsnNode(Opcodes.DUP));
        h.add(new JumpInsnNode(Opcodes.IFLT, own));
        h.add(new InsnNode(Opcodes.IRETURN));
        h.add(own);
        h.add(new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[] {Opcodes.INTEGER}));
        h.add(new InsnNode(Opcodes.POP));
        m.instructions.insert(h);
        Asm.applied(PATCH, simple(node));
    }

    /**
     * {@code stack.damageItem(n, entity)} in {@code applyArmor}: the stack goes through {@code Equippables.worn}, which
     * knows the source. The call itself stays in place, so another mod's mixin {@code @Redirect} on it still finds its
     * target: a redirect without one stops the game.
     */
    private static byte[] wear(byte[] basicClass) {
        ClassNode node = Asm.read(basicClass);
        int n = 0;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("applyArmor") || !m.desc.equals("(" + LIVING + "Lnet/minecraft/util/NonNullList;Lnet/minecraft/util/DamageSource;D)F")) {
                continue;
            }
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i instanceof MethodInsnNode && i.getOpcode() == Opcodes.INVOKEVIRTUAL && ((MethodInsnNode) i).owner.equals("net/minecraft/item/ItemStack")
                        && ((MethodInsnNode) i).desc.equals("(I" + LIVING + ")V")) {
                    // On the stack: the item stack, the amount, the entity. The entity is put aside and loaded again.
                    InsnList h = new InsnList();
                    h.add(new InsnNode(Opcodes.POP));
                    h.add(new InsnNode(Opcodes.SWAP));
                    h.add(new VarInsnNode(Opcodes.ALOAD, 2));
                    h.add(new MethodInsnNode(Opcodes.INVOKESTATIC, COMMON, "worn", "(" + STACK + "Lnet/minecraft/util/DamageSource;)" + STACK, false));
                    h.add(new InsnNode(Opcodes.SWAP));
                    h.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    m.instructions.insertBefore(i, h);
                    n++;
                }
            }
        }
        if (n == 0) {
            Asm.skipped(PATCH, simple(node), "applyArmor damages no item");
            return basicClass;
        }
        Asm.applied(PATCH, simple(node));
        return Asm.write(node);
    }

    /** {@code stack.getItem() == Items.ELYTRA}: {@code Equippables.elytra(item, stack)} stands in for the item, and the
     * chest's stack gives way to what there is to glide with ({@code Equippables.gliding}). */
    private static byte[] glide(byte[] basicClass, String mcp, String srg, String desc) {
        ClassNode node = Asm.read(basicClass);
        MethodNode m = Asm.method(node, mcp, srg, desc);
        String what = "glider (" + node.name.substring(node.name.lastIndexOf('/') + 1) + ")";
        if (m != null) {
            for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
                AbstractInsnNode next = i.getNext();
                if (i instanceof MethodInsnNode && ((MethodInsnNode) i).desc.equals("()Lnet/minecraft/item/Item;")
                        && next instanceof FieldInsnNode && Asm.named(((FieldInsnNode) next).name, "ELYTRA", "field_185160_cR")
                        && i.getPrevious() instanceof VarInsnNode && i.getPrevious().getOpcode() == Opcodes.ALOAD) {
                    InsnList h = new InsnList();
                    h.add(new VarInsnNode(Opcodes.ALOAD, ((VarInsnNode) i.getPrevious()).var));
                    h.add(new MethodInsnNode(Opcodes.INVOKESTATIC, COMMON, "elytra",
                            "(Lnet/minecraft/item/Item;Lnet/minecraft/item/ItemStack;)Lnet/minecraft/item/Item;", false));
                    m.instructions.insert(i, h);
                    anySlot(m, i, what);
                    Asm.applied(PATCH, what);
                    return Asm.write(node);
                }
            }
        }
        Asm.skipped(PATCH, what, mcp + " has no elytra check");
        return basicClass;
    }

    /** {@code who.getItemStackFromSlot(CHEST)} before {@code i}: its result through {@code Equippables.gliding(stack, who)}. */
    private static void anySlot(MethodNode m, AbstractInsnNode i, String what) {
        for (AbstractInsnNode c = i; c != null; c = c.getPrevious()) {
            if (c instanceof MethodInsnNode && ((MethodInsnNode) c).desc.equals("(" + SLOT + ")" + STACK) && c.getPrevious() instanceof FieldInsnNode) {
                InsnList h = load(0);
                AbstractInsnNode who = c.getPrevious().getPrevious();
                if (who instanceof FieldInsnNode && who.getOpcode() == Opcodes.GETFIELD) {
                    h.add(new FieldInsnNode(Opcodes.GETFIELD, ((FieldInsnNode) who).owner, ((FieldInsnNode) who).name, ((FieldInsnNode) who).desc));
                }
                h.add(new MethodInsnNode(Opcodes.INVOKESTATIC, COMMON, "gliding", "(" + STACK + LIVING + ")" + STACK, false));
                m.instructions.insert(c, h);
                return;
            }
        }
        Asm.skipped(PATCH, what, "the chest's stack not found");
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
        if (hook.equals("cape") || hook.equals("saddle") || hook.equals("carpet")) {
            h.add(new VarInsnNode(Opcodes.ALOAD, 1));
            with = "(" + Type.getArgumentTypes(desc)[0] + ")Z";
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
