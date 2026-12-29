package com.exiledradio.backportcore.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Patch P275: JourneyMap 6 cuts a mob's face for its map out of the mob's renderer, its model and its texture. Some of
 * the family's renderers gave it none: Game Drops Backport's stand-in for the animals with newer babies has no model
 * (blank pins, and errors in the log for horses), and where the family draws with another model or texture than the
 * renderer in the map says (the newer horses, villagers, wolves, mooshrooms) it cut scraps or nothing. JourneyMap is
 * given the renderer that has the face: in its {@code MobIconCache} and {@code EntityHelper}, each
 * {@code RenderManager.getEntityRenderObject(entity)} call becomes one of {@code horse.client.MapFaces}.
 */
public final class JourneyMapFacesTransformer implements IClassTransformer {

    static final String PATCH = "P275";
    private static final String WHAT = "JourneyMap's mob faces";
    private static final String MANAGER = "net/minecraft/client/renderer/entity/RenderManager";
    private static final String RENDER = "Lnet/minecraft/client/renderer/entity/Render;";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || transformedName == null || !transformedName.startsWith("journeymap.client.")) {
            return basicClass;
        }
        String hook;
        if ("journeymap.client.render.draw.MobIconCache".equals(transformedName)) {
            hook = "face";
        } else if ("journeymap.client.model.entity.EntityHelper".equals(transformedName)) {
            hook = "renderer";
        } else {
            return basicClass;
        }
        ClassNode node = Asm.read(basicClass);
        int calls = 0;
        for (MethodNode m : node.methods) {
            for (MethodInsnNode call : Asm.calls(m, Opcodes.INVOKEVIRTUAL, MANAGER, "getEntityRenderObject", "func_78713_a",
                    "(Lnet/minecraft/entity/Entity;)" + RENDER)) {
                // The manager and the mob are the hook's two arguments, so the stack stays as it was.
                m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, "com/exiledradio/backportcore/horse/client/MapFaces",
                        hook, "(L" + MANAGER + ";Lnet/minecraft/entity/Entity;)" + RENDER, false));
                calls++;
            }
        }
        if (calls == 0) {
            return basicClass; // JourneyMap 5 has pictures of its own
        }
        Asm.applied(PATCH, WHAT + " (" + node.name.substring(node.name.lastIndexOf('/') + 1) + ")");
        return Asm.write(node);
    }
}
