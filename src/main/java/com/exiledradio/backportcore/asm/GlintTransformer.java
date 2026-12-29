package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.19.4's Glint Speed and Glint Strength options (docs/PATCHES.md). Each value passes through a static call of
 * {@code presentation.versions.LookHooks} that returns the same type, so the frames stay valid.
 * <ul>
 *   <li>P74, items, {@code RenderItem.renderEffect}: each of its two {@code Minecraft.getSystemTime()} results through
 *       {@code glintTime}, each of its two {@code -8372020} colors through {@code glintColor}.</li>
 *   <li>P75, armor and elytra, {@code LayerArmorBase.renderEnchantedGlint}: its clock {@code ticksExisted + partialTicks}
 *       through {@code glintTicks} before it is stored, and the glint color's three constants
 *       {@code 0.38F, 0.19F, 0.608F} through {@code glintComponent}.</li>
 * </ul>
 *
 * <p>Until Core 1.4.7 these were Wild Update Backport's own patches. While an older jar of it, which still patches the
 * methods themselves, is on the class path, the patches are left to that jar ({@link OlderBackports}).
 */
public final class GlintTransformer implements IClassTransformer {

    private static final String HOOKS = "com/exiledradio/backportcore/presentation/versions/LookHooks";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.client.renderer.RenderItem":
                return OlderBackports.has(OlderBackports.WILD_UPDATE, "P74") ? basicClass : itemGlint(basicClass);
            case "net.minecraft.client.renderer.entity.layers.LayerArmorBase":
                return OlderBackports.has(OlderBackports.WILD_UPDATE, "P75") ? basicClass : armorGlint(basicClass);
            default:
                return basicClass;
        }
    }

    private static byte[] itemGlint(byte[] bytes) {
        String what = "item glint (RenderItem.renderEffect)";
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "renderEffect", "func_191966_a", "(Lnet/minecraft/client/renderer/block/model/IBakedModel;)V");
        if (m == null) {
            Asm.skipped("P74", what, "method not found");
            return bytes;
        }
        List<MethodInsnNode> clocks = Asm.calls(m, Opcodes.INVOKESTATIC, "net/minecraft/client/Minecraft", "getSystemTime", "func_71386_F", "()J");
        List<AbstractInsnNode> colors = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i instanceof LdcInsnNode && Integer.valueOf(-8372020).equals(((LdcInsnNode) i).cst)) {
                colors.add(i);
            }
        }
        if (clocks.size() != 2 || colors.size() != 2) {
            Asm.skipped("P74", what, clocks.size() + " clocks, " + colors.size() + " colors");
            return bytes;
        }
        for (AbstractInsnNode c : clocks) {
            m.instructions.insert(c, hook("glintTime", "(J)J"));
        }
        for (AbstractInsnNode c : colors) {
            m.instructions.insert(c, hook("glintColor", "(I)I"));
        }
        Asm.applied("P74", what);
        return Asm.write(node);
    }

    private static byte[] armorGlint(byte[] bytes) {
        String what = "armor glint (LayerArmorBase.renderEnchantedGlint)";
        ClassNode node = Asm.read(bytes);
        MethodNode m = Asm.method(node, "renderEnchantedGlint", "func_188364_a",
                "(Lnet/minecraft/client/renderer/entity/RenderLivingBase;Lnet/minecraft/entity/EntityLivingBase;"
                        + "Lnet/minecraft/client/model/ModelBase;FFFFFFF)V");
        if (m == null) {
            Asm.skipped("P75", what, "method not found");
            return bytes;
        }
        // The clock: the first FSTORE, which must follow the read of ticksExisted.
        AbstractInsnNode store = null;
        boolean ticks = false;
        for (AbstractInsnNode i = m.instructions.getFirst(); i != null; i = i.getNext()) {
            if (i instanceof FieldInsnNode && i.getOpcode() == Opcodes.GETFIELD
                    && Asm.named(((FieldInsnNode) i).name, "ticksExisted", "field_70173_aa")) {
                ticks = true;
            }
            if (i.getOpcode() == Opcodes.FSTORE) {
                store = i;
                break;
            }
        }
        List<LdcInsnNode> r = Asm.constants(m, 0.38F);
        List<LdcInsnNode> g = Asm.constants(m, 0.19F);
        List<LdcInsnNode> b = Asm.constants(m, 0.608F);
        if (!ticks || store == null || r.size() != 1 || g.size() != 1 || b.size() != 1) {
            Asm.skipped("P75", what, "unexpected shape");
            return bytes;
        }
        m.instructions.insertBefore(store, hook("glintTicks", "(F)F"));
        for (AbstractInsnNode c : new AbstractInsnNode[] {r.get(0), g.get(0), b.get(0)}) {
            m.instructions.insert(c, hook("glintComponent", "(F)F"));
        }
        Asm.applied("P75", what);
        return Asm.write(node);
    }

    private static MethodInsnNode hook(String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, name, desc, false);
    }
}
