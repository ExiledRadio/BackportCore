package com.exiledradio.backportcore.client.posteffect;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;

import org.apache.commons.io.IOUtils;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Shader files as a pack of some version sees them: the resource packs' own, else vanilla's of that version, which Core
 * brings ({@code assets/backportcore/shaders/vanilla/}).
 */
final class ShaderFiles implements ChainFile.Json {

    private final IResourceManager manager;
    /** True once a resource pack's own include went into a shader. */
    boolean ownInclude;

    ShaderFiles(IResourceManager manager) {
        this.manager = manager;
    }

    @Nullable
    String text(ResourceLocation file) {
        try (IResource r = com.exiledradio.backportcore.client.modernpacks.ModernPacks.shaderFile(this.manager, file)) {
            return IOUtils.toString(r.getInputStream(), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** @return the file: a resource pack's, else the version's */
    @Nullable
    private String find(ResourceLocation file, ChainFile.Era era) {
        String s = text(file);
        this.ownInclude |= s != null && file.getPath().startsWith("shaders/include/");
        if (s == null && "minecraft".equals(file.getNamespace()) && file.getPath().startsWith("shaders/")) {
            s = text(new ResourceLocation("backportcore", "shaders/vanilla/" + era.folder + "/" + file.getPath().substring("shaders/".length())));
        }
        return s;
    }

    @Override
    @Nullable
    public JsonObject read(String kind, ResourceLocation id, ChainFile.Era era) {
        String s = find(new ResourceLocation(id.getNamespace(), "shaders/" + id.getPath() + ".json"), era);
        return s == null ? null : new JsonParser().parse(s).getAsJsonObject();
    }

    /**
     * Links a pair. A pack for several versions may say one and lean on another's vanilla shaders: the pack's own
     * version first, then the others, newest first.
     *
     * @param errors the first try's, when null comes back
     */
    @Nullable
    ShaderProgram link(ResourceLocation vertex, ResourceLocation fragment, ChainFile.Era era, String[] attributes, Map<String, String> defines,
            List<String> errors) {
        return link(vertex, fragment, era, null, attributes, defines, errors);
    }

    /** A {@code core} pair for 1.12.2's drawing ({@link CoreSource}). */
    @Nullable
    ShaderProgram linkCore(ResourceLocation vertex, ResourceLocation fragment, ChainFile.Era era, CoreSource.Space space, Map<String, String> defines,
            List<String> errors) {
        return link(vertex, fragment, era, space, new String[] {"Position"}, defines, errors);
    }

    @Nullable
    private ShaderProgram link(ResourceLocation vertex, ResourceLocation fragment, ChainFile.Era era, @Nullable CoreSource.Space space, String[] attributes,
            Map<String, String> defines, List<String> errors) {
        List<ChainFile.Era> order = new ArrayList<ChainFile.Era>();
        order.add(era);
        ChainFile.Era[] all = ChainFile.Era.values();
        for (int i = all.length - 1; i >= 0; i--) {
            if (all[i] != era) {
                order.add(all[i]);
            }
        }
        List<String> tried = new ArrayList<String>();
        for (ChainFile.Era e : order) {
            List<String> why = new ArrayList<String>();
            GlslSource.Files files = f -> find(f, e);
            GlslSource v = GlslSource.load(new ResourceLocation(vertex.getNamespace(), "shaders/" + vertex.getPath() + ".vsh"), files, why);
            GlslSource f = v == null ? null : GlslSource.load(new ResourceLocation(fragment.getNamespace(), "shaders/" + fragment.getPath() + ".fsh"), files, why);
            if (f != null) {
                String key = v.text + '\0' + f.text;
                if (tried.contains(key)) {
                    continue;
                }
                tried.add(key);
                ShaderProgram p;
                if (space == null) {
                    p = ShaderProgram.link(v, f, defines, attributes, why);
                } else {
                    v = CoreSource.adapt(v, true, space);
                    f = CoreSource.adapt(f, false, space);
                    p = space == CoreSource.Space.SCREEN ? ShaderProgram.link(v, f, defines, attributes, why)
                            : ShaderProgram.linkCore(v, f, defines, why);
                }
                if (p != null) {
                    return p;
                }
            }
            if (errors.isEmpty()) {
                errors.addAll(why);
            }
        }
        return null;
    }
}
