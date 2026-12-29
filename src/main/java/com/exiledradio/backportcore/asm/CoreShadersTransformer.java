package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Patch P194 (docs/PATCHES.md): tells {@code CoreShaders} what 1.12.2 draws, for resource packs' modern core shaders.
 * Each method in the table below (the sky, clouds, entities, terrain, text, items and so on) calls
 * {@code begin(what)} first and {@code end()} before every return;
 * {@code GlStateManager.glDrawArrays} and {@code callList} call {@code before} and {@code after} the same way, and
 * {@code WorldVertexBufferUploader.draw} asks {@code lines} first. A method that throws leaves its mark until the next
 * frame clears it. Without such a pack each hook returns at once. A method that is not there is skipped on its own.
 */
public final class CoreShadersTransformer implements IClassTransformer {

    static final String PATCH = "P194";
    private static final String HOOKS = "com/exiledradio/backportcore/client/posteffect/CoreShaders";
    private static final String R = "net.minecraft.client.renderer.";

    /** Class, name, SRG name, descriptor (a part of it), what (CoreShaders' numbers; a name for a hook of its own). */
    private static final String[][] METHODS = {
        {R + "RenderGlobal", "renderSky", "func_174976_a", "(FI)V", "1"},
        {R + "RenderGlobal", "renderClouds", "func_180447_b", "(FIDDD)V", "2"},
        {R + "RenderGlobal", "renderEntities", "func_180446_a", "(Lnet/minecraft/entity/Entity;", "3"},
        {R + "RenderGlobal", "renderBlockLayer", "func_174982_a", "(Lnet/minecraft/util/BlockRenderLayer;)V", "terrain"},
        {R + "RenderGlobal", "drawSelectionBox", "func_72731_b", "(Lnet/minecraft/entity/player/EntityPlayer;", "5"},
        {R + "RenderGlobal", "renderWorldBorder", "func_180449_a", "(Lnet/minecraft/entity/Entity;F)V", "6"},
        {R + "RenderGlobal", "drawBlockDamageTexture", "func_174981_a", "(Lnet/minecraft/client/renderer/Tessellator;", "7"},
        {"net.minecraft.client.particle.ParticleManager", "renderParticles", "func_78874_a", "(Lnet/minecraft/entity/Entity;F)V", "8"},
        {"net.minecraft.client.particle.ParticleManager", "renderLitParticles", "func_78872_b", "(Lnet/minecraft/entity/Entity;F)V", "8"},
        {R + "EntityRenderer", "renderRainSnow", "func_78474_d", "(F)V", "9"},
        {R + "EntityRenderer", "renderHand", "func_78476_b", "(FI)V", "10"},
        {"net.minecraft.client.gui.FontRenderer", "renderString", "func_180455_b", "(Ljava/lang/String;FFIZ)I", "11"},
        {R + "RenderItem", "renderModel", "func_191967_a", "(Lnet/minecraft/client/renderer/block/model/IBakedModel;ILnet/minecraft/item/ItemStack;)V", "12"},
        {R + "RenderItem", "renderEffect", "func_191966_a", "(Lnet/minecraft/client/renderer/block/model/IBakedModel;)V", "13"},
        {R + "entity.layers.LayerArmorBase", "renderEnchantedGlint", "func_188364_a", "(", "13"},
        {R + "entity.layers.LayerArmorBase", "renderArmorLayer", "func_188361_a", "(", "19"},
        {R + "tileentity.TileEntityEndPortalRenderer", "render", "func_192841_a", "(Lnet/minecraft/tileentity/TileEntityEndPortal;", "14"},
        {R + "tileentity.TileEntityBeaconRenderer", "renderBeamSegment", "func_188205_a", "(DDDDDDII[FDD)V", "15"},
        {R + "entity.RenderLiving", "renderLeash", "func_110827_b", "(Lnet/minecraft/entity/EntityLiving;", "16"},
        {R + "entity.Render", "renderShadow", "func_76975_c", "(Lnet/minecraft/entity/Entity;", "17"},
        {R + "entity.RenderLightningBolt", "doRender", "func_76986_a", "(Lnet/minecraft/entity/effect/EntityLightningBolt;", "18"},
        {R + "GlStateManager", "glDrawArrays", "func_187439_f", "(III)V", "before"},
        {R + "GlStateManager", "callList", "func_179148_o", "(I)V", "beforeList"},
        {R + "ActiveRenderInfo", "updateRenderInfo", "func_74583_a", "(Lnet/minecraft/entity/", "camera"},
        {R + "WorldVertexBufferUploader", "draw", "func_181679_a", "(Lnet/minecraft/client/renderer/BufferBuilder;)V", "lines"},
    };

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null || !transformedName.startsWith("net.minecraft.client.")) {
            return basicClass;
        }
        ClassNode node = null;
        int changed = 0;
        for (String[] t : METHODS) {
            if (!t[0].equals(transformedName)) {
                continue;
            }
            node = node == null ? Asm.read(basicClass) : node;
            String what = "core shaders (" + t[0].substring(t[0].lastIndexOf('.') + 1) + "." + t[1] + ")";
            MethodNode m = find(node, t);
            if (m == null) {
                Asm.skipped(PATCH, what, t[1] + " not found");
                continue;
            }
            hook(m, t[4]);
            changed++;
            Asm.applied(PATCH, what);
        }
        return changed == 0 ? basicClass : Asm.write(node);
    }

    /** The last one that fits: Forge's {@code updateRenderInfo(Entity, boolean)} follows vanilla's, which calls it. */
    private static MethodNode find(ClassNode node, String[] t) {
        MethodNode found = null;
        for (MethodNode m : node.methods) {
            if (Asm.named(m.name, t[1], t[2]) && m.desc.startsWith(t[3]) && (m.access & (Opcodes.ACC_BRIDGE | Opcodes.ACC_ABSTRACT)) == 0
                    && (found == null || !found.desc.startsWith("(Lnet/minecraft/entity/Entity;"))) {
                found = m;
            }
        }
        return found;
    }

    private static void hook(MethodNode m, String what) {
        if ("lines".equals(what)) {
            LabelNode draw = new LabelNode();
            InsnList head = new InsnList();
            head.add(new VarInsnNode(Opcodes.ALOAD, 1));
            head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, "lines", "(Lnet/minecraft/client/renderer/BufferBuilder;)Z", false));
            head.add(new JumpInsnNode(Opcodes.IFEQ, draw));
            head.add(new InsnNode(Opcodes.RETURN));
            head.add(draw);
            head.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            m.instructions.insert(head);
            return;
        }
        boolean camera = "camera".equals(what);
        boolean draw = what.startsWith("before");
        if (!camera) {
            InsnList head = new InsnList();
            if (draw) {
                head.add(call(what, "()V"));
            } else if ("terrain".equals(what)) {
                head.add(new VarInsnNode(Opcodes.ALOAD, 1));
                head.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "net/minecraft/util/BlockRenderLayer", "ordinal", "()I", false));
                head.add(call("terrain", "(I)V"));
            } else {
                head.add(new IntInsnNode(Opcodes.BIPUSH, Integer.parseInt(what)));
                head.add(call("begin", "(I)V"));
            }
            m.instructions.insert(head);
        }
        List<AbstractInsnNode> returns = new ArrayList<AbstractInsnNode>();
        for (AbstractInsnNode n = m.instructions.getFirst(); n != null; n = n.getNext()) {
            if (n.getOpcode() >= Opcodes.IRETURN && n.getOpcode() <= Opcodes.RETURN) {
                returns.add(n);
            }
        }
        for (AbstractInsnNode n : returns) {
            m.instructions.insertBefore(n, call(camera ? "camera" : draw ? "after" : "end", "()V"));
        }
    }

    private static MethodInsnNode call(String name, String desc) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, name, desc, false);
    }
}
