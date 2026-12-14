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
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Patch P195 (docs/PATCHES.md): items drawn with the models later packs choose by what the stack carries
 * ({@code ItemModelHooks}). Each hook stands at the head of its method and returns at once for a stack no pack defines.
 * <ul>
 * <li>{@code RenderItem.getItemModelWithOverrides}: the stack's model, if a picked pack has one;</li>
 * <li>{@code RenderItem.renderItem(ItemStack, IBakedModel)}: draws such a model;</li>
 * <li>{@code ForgeHooksClient.shouldCauseReequipAnimation}: {@code hand_animation_on_swap};</li>
 * <li>{@code ItemRenderer.renderItemInFirstPerson}: {@code swap_animation_scale};</li>
 * <li>{@code EntityLivingBase.updateItemUse}, {@code renderBrokenItemStack} and {@code ParticleBreaking}: crumbs of the
 *     model's particle picture.</li>
 * </ul>
 */
public final class ItemModelsTransformer implements IClassTransformer {

    static final String PATCH = "P195";
    private static final String HOOKS = "com/exiledradio/backportcore/client/modernpacks/ItemModelHooks";
    private static final String CRUMBS = "com/exiledradio/backportcore/item/Crumbs";
    private static final String LIVING = "Lnet/minecraft/entity/EntityLivingBase;";
    private static final String STACK = "Lnet/minecraft/item/ItemStack;";
    private static final String MODEL = "Lnet/minecraft/client/renderer/block/model/IBakedModel;";
    private static final String ASKS = STACK + "Lnet/minecraft/world/World;Lnet/minecraft/entity/EntityLivingBase;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null) {
            return basicClass;
        }
        switch (transformedName) {
            case "net.minecraft.client.renderer.RenderItem": {
                ClassNode node = Asm.read(basicClass);
                MethodNode get = Asm.method(node, "getItemModelWithOverrides", "func_184393_a", "(" + ASKS + ")" + MODEL);
                MethodNode draw = Asm.method(node, "renderItem", "func_180454_a", "(" + STACK + MODEL + ")V");
                if (get == null || draw == null) {
                    Asm.skipped(PATCH, "item models (RenderItem)", (get == null ? "getItemModelWithOverrides" : "renderItem") + " not found");
                    return basicClass;
                }
                InsnList h = new InsnList();
                LabelNode own = new LabelNode();
                load(h, 1, 2, 3);
                h.add(call("model", "(" + ASKS + ")" + MODEL));
                h.add(new InsnNode(Opcodes.DUP));
                h.add(new JumpInsnNode(Opcodes.IFNULL, own));
                h.add(new InsnNode(Opcodes.ARETURN));
                h.add(own);
                h.add(new FrameNode(Opcodes.F_SAME1, 0, null, 1, new Object[] {"net/minecraft/client/renderer/block/model/IBakedModel"}));
                h.add(new InsnNode(Opcodes.POP));
                get.instructions.insert(h);

                h = new InsnList();
                own = new LabelNode();
                load(h, 1, 2);
                h.add(call("draw", "(" + STACK + MODEL + ")Z"));
                h.add(new JumpInsnNode(Opcodes.IFEQ, own));
                h.add(new InsnNode(Opcodes.RETURN));
                h.add(own);
                h.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
                draw.instructions.insert(h);
                Asm.applied(PATCH, "item models (RenderItem)");
                return Asm.write(node);
            }
            case "net.minecraft.client.renderer.ItemRenderer": {
                ClassNode node = Asm.read(basicClass);
                MethodNode m = Asm.method(node, "renderItemInFirstPerson", "func_187457_a",
                        "(Lnet/minecraft/client/entity/AbstractClientPlayer;FFLnet/minecraft/util/EnumHand;F" + STACK + "F)V");
                if (m == null) {
                    Asm.skipped(PATCH, "item models (ItemRenderer)", "renderItemInFirstPerson not found");
                    return basicClass;
                }
                InsnList h = new InsnList();
                h.add(new VarInsnNode(Opcodes.FLOAD, 7));
                h.add(new VarInsnNode(Opcodes.ALOAD, 6));
                h.add(call("equip", "(F" + STACK + ")F"));
                h.add(new VarInsnNode(Opcodes.FSTORE, 7));
                m.instructions.insert(h);
                Asm.applied(PATCH, "item models (ItemRenderer)");
                return Asm.write(node);
            }
            case "net.minecraft.entity.EntityLivingBase": {
                ClassNode node = Asm.read(basicClass);
                MethodNode[] both = {Asm.method(node, "updateItemUse", "func_184584_a", "(" + STACK + "I)V"),
                        Asm.method(node, "renderBrokenItemStack", "func_70669_a", "(" + STACK + ")V")};
                for (MethodNode m : both) {
                    if (m == null) {
                        Asm.skipped(PATCH, "item models (EntityLivingBase)", "updateItemUse or renderBrokenItemStack not found");
                        return basicClass;
                    }
                }
                for (MethodNode m : both) {
                    for (AbstractInsnNode i : m.instructions.toArray()) {
                        if (i.getOpcode() == Opcodes.RETURN) {
                            InsnList h = new InsnList();
                            load(h, 0);
                            h.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CRUMBS, "done", "(" + LIVING + ")V", false));
                            m.instructions.insertBefore(i, h);
                        }
                    }
                    InsnList h = new InsnList();
                    load(h, 0, 1);
                    h.add(new MethodInsnNode(Opcodes.INVOKESTATIC, CRUMBS, "fly", "(" + LIVING + STACK + ")V", false));
                    m.instructions.insert(h);
                }
                Asm.applied(PATCH, "item models (EntityLivingBase)");
                return Asm.write(node);
            }
            case "net.minecraft.client.particle.ParticleBreaking": {
                ClassNode node = Asm.read(basicClass);
                for (MethodNode m : node.methods) {
                    if (m.name.equals("<init>") && m.desc.equals("(Lnet/minecraft/world/World;DDDLnet/minecraft/item/Item;I)V")) {
                        for (AbstractInsnNode i : m.instructions.toArray()) {
                            if (i.getOpcode() == Opcodes.RETURN) {
                                InsnList h = new InsnList();
                                load(h, 0, 1);
                                for (int d = 2; d < 8; d += 2) {
                                    h.add(new VarInsnNode(Opcodes.DLOAD, d));
                                }
                                load(h, 8);
                                h.add(new VarInsnNode(Opcodes.ILOAD, 9));
                                h.add(call("crumb", "(Lnet/minecraft/client/particle/Particle;Lnet/minecraft/world/World;DDDLnet/minecraft/item/Item;I)V"));
                                m.instructions.insertBefore(i, h);
                            }
                        }
                        Asm.applied(PATCH, "item models (ParticleBreaking)");
                        return Asm.write(node);
                    }
                }
                Asm.skipped(PATCH, "item models (ParticleBreaking)", "constructor not found");
                return basicClass;
            }
            case "net.minecraftforge.client.ForgeHooksClient": {
                ClassNode node = Asm.read(basicClass);
                MethodNode m = Asm.method(node, "shouldCauseReequipAnimation", "shouldCauseReequipAnimation", "(" + STACK + STACK + "I)Z");
                if (m == null) {
                    Asm.skipped(PATCH, "item models (ForgeHooksClient)", "shouldCauseReequipAnimation not found");
                    return basicClass;
                }
                InsnList h = new InsnList();
                LabelNode own = new LabelNode();
                load(h, 0, 1);
                h.add(call("atOnce", "(" + STACK + STACK + ")Z"));
                h.add(new JumpInsnNode(Opcodes.IFEQ, own));
                h.add(new InsnNode(Opcodes.ICONST_0));
                h.add(new InsnNode(Opcodes.IRETURN));
                h.add(own);
                h.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
                m.instructions.insert(h);
                Asm.applied(PATCH, "item models (ForgeHooksClient)");
                return Asm.write(node);
            }
            default:
                return basicClass;
        }
    }

    private static void load(InsnList to, int... locals) {
        for (int i : locals) {
            to.add(new VarInsnNode(Opcodes.ALOAD, i));
        }
    }

    private static MethodInsnNode call(String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, name, desc, false);
    }
}
