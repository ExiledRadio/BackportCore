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

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Patches PA1-PA10 (docs/PATCHES.md, "Attributes"): today's entity attributes read where today's game reads them
 * ({@code attribute.CoreAttributes}). One transformer for the stream, one patch id per place; every hook returns
 * 1.12.2's own value while the attribute is at its default.
 *
 * <ul>
 *   <li>PA1 {@code Entity.setSize}: the size asked for, at the entity's scale.</li>
 *   <li>PA2 every {@code getEyeHeight()}: worked out at the unscaled height, then scaled once.</li>
 *   <li>PA3 {@code EntityLivingBase.travel}: gravity's constants (0.08, the elytra's -0.08 and 0.06, lava's and
 *       water's 0.02).</li>
 *   <li>PA4 {@code EntityLivingBase.travel}: water movement efficiency with Depth Strider.</li>
 *   <li>PA5 {@code EntityLivingBase.decreaseAirSupply}: the oxygen bonus.</li>
 *   <li>PA6 {@code EnchantmentProtection.getFireTimeForEntity}: burning time.</li>
 *   <li>PA7 {@code BlockSoulSand.onEntityCollision}: movement efficiency.</li>
 *   <li>PA8 {@code NetHandlerPlayServer.processUseEntity}: the server's entity reach.</li>
 *   <li>PA9 {@code EntityRenderer.getMouseOver} (client): the entity reach.</li>
 *   <li>PA10 {@code MovementInputFromOptions.updatePlayerMoveState} (client): sneaking speed.</li>
 * </ul>
 */
public final class AttributesTransformer implements IClassTransformer {

    static final String HOOKS = "com/exiledradio/backportcore/attribute/AttributeHooks";
    static final String CLIENT = "com/exiledradio/backportcore/attribute/client/AttributeClient";
    private static final String ENTITY = "net/minecraft/entity/Entity";
    private static final String ELB = "net/minecraft/entity/EntityLivingBase";

    private static final byte[] EYE_MCP = "getEyeHeight".getBytes(StandardCharsets.UTF_8);
    private static final byte[] EYE_SRG = "func_70047_e".getBytes(StandardCharsets.UTF_8);

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.entity.Entity":
                return entity(basicClass);
            case "net.minecraft.entity.EntityLivingBase":
                return living(basicClass);
            case "net.minecraft.enchantment.EnchantmentProtection":
                return fire(basicClass);
            case "net.minecraft.block.BlockSoulSand":
                return soulSand(basicClass);
            case "net.minecraft.network.NetHandlerPlayServer":
                return serverReach(basicClass);
            case "net.minecraft.client.renderer.EntityRenderer":
                return clientReach(basicClass);
            case "net.minecraft.util.MovementInputFromOptions":
                return sneaking(basicClass);
            default:
                return contains(basicClass, EYE_SRG) || contains(basicClass, EYE_MCP) ? eyes(EyeHeightTransformer.modPlayer(basicClass)) : basicClass;
        }
    }

    private static boolean contains(byte[] bytes, byte[] word) {
        outer:
        for (int i = 0, end = bytes.length - word.length; i <= end; i++) {
            for (int j = 0; j < word.length; j++) {
                if (bytes[i + j] != word[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    /** PA1 on Entity, plus PA2 on Entity's own {@code getEyeHeight}. */
    private static byte[] entity(byte[] bytes) {
        ClassNode node = Asm.read(bytes);
        MethodNode size = Asm.method(node, "setSize", "func_70105_a", "(FF)V");
        boolean changed = false;
        if (size == null) {
            Asm.skipped("PA1", "scale: the box (Entity.setSize)", "setSize(FF)V not found");
        } else {
            InsnList head = new InsnList();
            head.add(new VarInsnNode(Opcodes.ALOAD, 0));
            head.add(new VarInsnNode(Opcodes.FLOAD, 1));
            head.add(new VarInsnNode(Opcodes.FLOAD, 2));
            head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "sizeWidth", "(L" + ENTITY + ";FF)F", false));
            head.add(new VarInsnNode(Opcodes.FSTORE, 1));
            head.add(new VarInsnNode(Opcodes.ALOAD, 0));
            head.add(new VarInsnNode(Opcodes.FLOAD, 2));
            head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "sizeHeight", "(L" + ENTITY + ";F)F", false));
            head.add(new VarInsnNode(Opcodes.FSTORE, 2));
            size.instructions.insert(head);
            Asm.applied("PA1", "scale: the box (Entity.setSize)");
            changed = true;
        }
        if (wrapEyes(node)) {
            Asm.applied("PA2", "scale: eye height (getEyeHeight)");
            changed = true;
        } else {
            Asm.skipped("PA2", "scale: eye height (getEyeHeight)", "Entity.getEyeHeight()F not found");
        }
        return changed ? Asm.write(node) : bytes;
    }

    /** PA2 on any other class declaring {@code getEyeHeight()F} (vanilla's mobs and modded ones). */
    private static byte[] eyes(byte[] bytes) {
        ClassNode node;
        try {
            node = Asm.read(bytes);
        } catch (RuntimeException e) {
            return bytes;
        }
        if ((node.access & Opcodes.ACC_INTERFACE) != 0 || !wrapEyes(node)) {
            return bytes;
        }
        return Asm.write(node);
    }

    private static boolean wrapEyes(ClassNode node) {
        boolean any = false;
        for (MethodNode m : node.methods) {
            if (!"()F".equals(m.desc) || (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) != 0
                    || !AsmUtil.named(m.name, "getEyeHeight", "func_70047_e")) {
                continue;
            }
            List<AbstractInsnNode> returns = new ArrayList<AbstractInsnNode>();
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.FRETURN) {
                    returns.add(insn);
                }
            }
            if (returns.isEmpty()) {
                continue;
            }
            InsnList head = new InsnList();
            head.add(new VarInsnNode(Opcodes.ALOAD, 0));
            head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "eyeEnter", "(Ljava/lang/Object;)V", false));
            m.instructions.insert(head);
            // Only the value on the stack: EntityPlayer's shipped frames mark "this" unusable at its return.
            for (AbstractInsnNode ret : returns) {
                m.instructions.insertBefore(ret, new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "eyeExit", "(F)F", false));
            }
            any = true;
        }
        return any;
    }

    /** PA3, PA4, PA5 on EntityLivingBase (after Core's own P1, which takes water's 0.02 through a hook). */
    private static byte[] living(byte[] bytes) {
        ClassNode node = Asm.read(bytes);
        boolean changed = false;
        MethodNode travel = Asm.method(node, "travel", "func_191986_a", "(FFF)V");
        if (travel == null) {
            Asm.skipped("PA3", "gravity (EntityLivingBase.travel)", "travel(FFF)V not found");
            Asm.skipped("PA4", "water movement efficiency (EntityLivingBase.travel)", "travel(FFF)V not found");
        } else {
            List<AbstractInsnNode> pulls = new ArrayList<AbstractInsnNode>();
            int down = 0;
            int glide = 0;
            for (AbstractInsnNode insn : travel.instructions.toArray()) {
                if (insn instanceof LdcInsnNode) {
                    Object c = ((LdcInsnNode) insn).cst;
                    if (Double.valueOf(0.08D).equals(c)) {
                        down++;
                        pulls.add(insn);
                    } else if (Double.valueOf(-0.08D).equals(c) || Double.valueOf(0.06D).equals(c)) {
                        glide++;
                        pulls.add(insn);
                    } else if (Double.valueOf(0.02D).equals(c)) {
                        pulls.add(insn);
                    }
                } else if (insn instanceof MethodInsnNode && Asm.HOOKS.equals(((MethodInsnNode) insn).owner)
                        && "waterGravity".equals(((MethodInsnNode) insn).name)) {
                    pulls.add(insn); // P1's water pull
                }
            }
            if (down != 1 || glide != 2 || pulls.size() != 5) {
                Asm.skipped("PA3", "gravity (EntityLivingBase.travel)", "unexpected shape (" + down + " 0.08D, " + glide
                        + " elytra constants, " + pulls.size() + " in all)");
            } else {
                for (AbstractInsnNode at : pulls) {
                    InsnList scale = new InsnList();
                    scale.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    scale.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "gravity", "(DL" + ELB + ";)D", false));
                    travel.instructions.insert(at, scale);
                }
                Asm.applied("PA3", "gravity (EntityLivingBase.travel)");
                changed = true;
            }
            List<MethodInsnNode> strider = AsmUtil.calls(travel, Opcodes.INVOKESTATIC, null, "getDepthStriderModifier",
                    "func_185294_d", "(L" + ELB + ";)I");
            AbstractInsnNode toFloat = strider.size() == 1 ? AsmUtil.next(strider.get(0)) : null;
            if (toFloat == null || toFloat.getOpcode() != Opcodes.I2F) {
                Asm.skipped("PA4", "water movement efficiency (EntityLivingBase.travel)", "unexpected shape ("
                        + strider.size() + " getDepthStriderModifier calls)");
            } else {
                InsnList add = new InsnList();
                add.add(new VarInsnNode(Opcodes.ALOAD, 0));
                add.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "waterEfficiency", "(FL" + ELB + ";)F", false));
                travel.instructions.insert(toFloat, add);
                Asm.applied("PA4", "water movement efficiency (EntityLivingBase.travel)");
                changed = true;
            }
        }
        changed |= wrapEyes(node);
        MethodNode air = Asm.method(node, "decreaseAirSupply", "func_70682_h", "(I)I");
        if (air == null) {
            Asm.skipped("PA5", "oxygen bonus (EntityLivingBase.decreaseAirSupply)", "decreaseAirSupply(I)I not found");
        } else {
            InsnList test = new InsnList();
            test.add(new VarInsnNode(Opcodes.ALOAD, 0));
            test.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "ownsAir", "(L" + ELB + ";)Z", false));
            InsnList body = new InsnList();
            body.add(new VarInsnNode(Opcodes.ALOAD, 0));
            body.add(new VarInsnNode(Opcodes.ILOAD, 1));
            body.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "decreaseAir", "(L" + ELB + ";I)I", false));
            body.add(new InsnNode(Opcodes.IRETURN));
            if (AsmUtil.ifAtHead(node, air, test, body)) {
                Asm.applied("PA5", "oxygen bonus (EntityLivingBase.decreaseAirSupply)");
                changed = true;
            } else {
                Asm.skipped("PA5", "oxygen bonus (EntityLivingBase.decreaseAirSupply)", "method starts on a frame");
            }
        }
        return changed ? Asm.write(node) : bytes;
    }

    /** PA6. */
    private static byte[] fire(byte[] bytes) {
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "getFireTimeForEntity", "func_92093_a", "(L" + ELB + ";I)I");
        if (m == null) {
            Asm.skipped("PA6", "burning time (EnchantmentProtection.getFireTimeForEntity)", "method not found");
            return bytes;
        }
        InsnList head = new InsnList();
        head.add(new VarInsnNode(Opcodes.ALOAD, 0));
        head.add(new VarInsnNode(Opcodes.ILOAD, 1));
        head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "burnTicks", "(L" + ELB + ";I)I", false));
        head.add(new VarInsnNode(Opcodes.ISTORE, 1));
        m.instructions.insert(head);
        Asm.applied("PA6", "burning time (EnchantmentProtection.getFireTimeForEntity)");
        return Asm.write(node);
    }

    /** PA7. */
    private static byte[] soulSand(byte[] bytes) {
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "onEntityCollision", "func_180634_a",
                "(Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;L" + ENTITY + ";)V");
        List<LdcInsnNode> slow = m == null ? new ArrayList<LdcInsnNode>() : AsmUtil.constants(m, 0.4D);
        if (slow.size() != 2) {
            Asm.skipped("PA7", "movement efficiency (BlockSoulSand)", "unexpected shape (" + slow.size() + " 0.4D)");
            return bytes;
        }
        for (LdcInsnNode at : slow) {
            InsnList ease = new InsnList();
            ease.add(new VarInsnNode(Opcodes.ALOAD, 4));
            ease.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "soulSand", "(DL" + ENTITY + ";)D", false));
            m.instructions.insert(at, ease);
        }
        Asm.applied("PA7", "movement efficiency (BlockSoulSand)");
        return Asm.write(node);
    }

    /** PA8. */
    private static byte[] serverReach(byte[] bytes) {
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "processUseEntity", "func_147340_a", "(Lnet/minecraft/network/play/client/CPacketUseEntity;)V");
        List<LdcInsnNode> far = m == null ? new ArrayList<LdcInsnNode>() : AsmUtil.constants(m, 36.0D);
        List<LdcInsnNode> hidden = m == null ? new ArrayList<LdcInsnNode>() : AsmUtil.constants(m, 9.0D);
        if (far.size() != 1 || hidden.size() != 1) {
            Asm.skipped("PA8", "entity interaction range (NetHandlerPlayServer.processUseEntity)", "unexpected shape");
            return bytes;
        }
        for (LdcInsnNode at : new LdcInsnNode[] {far.get(0), hidden.get(0)}) {
            InsnList grow = new InsnList();
            grow.add(new VarInsnNode(Opcodes.ALOAD, 0));
            grow.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "entityReachSq",
                    "(DLnet/minecraft/network/NetHandlerPlayServer;)D", false));
            m.instructions.insert(at, grow);
        }
        Asm.applied("PA8", "entity interaction range (NetHandlerPlayServer.processUseEntity)");
        return Asm.write(node);
    }

    /** PA9. */
    private static byte[] clientReach(byte[] bytes) {
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "getMouseOver", "func_78473_a", "(F)V");
        List<LdcInsnNode> three = m == null ? new ArrayList<LdcInsnNode>() : AsmUtil.constants(m, 3.0D);
        List<LdcInsnNode> six = m == null ? new ArrayList<LdcInsnNode>() : AsmUtil.constants(m, 6.0D);
        List<MethodInsnNode> extended = m == null ? new ArrayList<MethodInsnNode>()
                : AsmUtil.calls(m, Opcodes.INVOKEVIRTUAL, null, "extendedReach", "func_78749_i", "()Z");
        if (three.size() != 2 || six.size() != 1 || extended.size() != 1) {
            Asm.skipped("PA9", "entity interaction range (EntityRenderer.getMouseOver)", "unexpected shape ("
                    + three.size() + " 3.0D, " + six.size() + " 6.0D, " + extended.size() + " extendedReach)");
            return bytes;
        }
        List<LdcInsnNode> reach = new ArrayList<LdcInsnNode>(three);
        reach.add(six.get(0));
        for (LdcInsnNode at : reach) {
            m.instructions.insert(at, new MethodInsnNode(Opcodes.INVOKESTATIC, CLIENT, "entityReach", "(D)D", false));
        }
        m.instructions.insert(extended.get(0), new MethodInsnNode(Opcodes.INVOKESTATIC, CLIENT, "extendedReach", "(Z)Z", false));
        Asm.applied("PA9", "entity interaction range (EntityRenderer.getMouseOver)");
        return Asm.write(node);
    }

    /** PA10. */
    private static byte[] sneaking(byte[] bytes) {
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "updatePlayerMoveState", "func_78898_a", "()V");
        List<LdcInsnNode> slow = m == null ? new ArrayList<LdcInsnNode>() : AsmUtil.constants(m, 0.3D);
        if (slow.size() != 2) {
            Asm.skipped("PA10", "sneaking speed (MovementInputFromOptions)", "unexpected shape (" + slow.size() + " 0.3D)");
            return bytes;
        }
        for (LdcInsnNode at : slow) {
            m.instructions.insert(at, new MethodInsnNode(Opcodes.INVOKESTATIC, CLIENT, "sneakingSpeed", "(D)D", false));
        }
        Asm.applied("PA10", "sneaking speed (MovementInputFromOptions)");
        return Asm.write(node);
    }
}
