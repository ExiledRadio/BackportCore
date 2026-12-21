package com.exiledradio.backportcore.client.posteffect;

import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.resources.IResource;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.SimpleResource;
import net.minecraft.util.ResourceLocation;

import org.apache.commons.io.IOUtils;
import org.lwjgl.opengl.Pbuffer;
import org.lwjgl.opengl.PixelFormat;

import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Dev only: a pack that brings some of a version's own shader files, linked as Core links it ({@link ShaderFiles#linkCore}),
 * with no window and no game. Every shader Core draws with, by the fragment shader alone, the vertex shader alone, both, one
 * include, and nothing. Arguments: the folder with {@code versions/VERSION/client.jar}. {@code -Dbackportcore.glsl120=true}: translated.
 */
public final class ShaderLinkCheck {

    private static ZipFile game;
    private static String given = "";

    private static String text(String path) {
        try {
            ZipEntry e = game.getEntry("assets/minecraft/" + path);
            return e == null ? null : IOUtils.toString(game.getInputStream(e), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    private static final IResourceManager PACK = new IResourceManager() {
        @Override
        public Set<String> getResourceDomains() {
            return Collections.singleton("minecraft");
        }

        @Override
        public IResource getResource(ResourceLocation l) throws IOException {
            String s = l.getPath().matches(given) ? text(l.getPath()) : null;
            if (s == null) {
                throw new FileNotFoundException(l.toString());
            }
            return new SimpleResource("a pack", l, new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8)), null, null);
        }

        @Override
        public List<IResource> getAllResources(ResourceLocation l) throws IOException {
            return Collections.singletonList(getResource(l));
        }
    };

    public static void main(String[] a) throws Exception {
        net.minecraft.init.Bootstrap.register();
        Pbuffer screen = new Pbuffer(16, 16, new PixelFormat(), null, null);
        screen.makeCurrent();
        OpenGlHelper.initializeTextures();
        int good = 0;
        int bad = 0;
        for (ChainFile.Era era : ChainFile.Era.values()) {
            if (era == ChainFile.Era.V1165) {
                continue;
            }
            game = new ZipFile(a[0] + "/versions/" + era.folder + "/client.jar");
            List<String> names = new ArrayList<String>();
            for (java.util.Enumeration<? extends ZipEntry> e = game.entries(); e.hasMoreElements();) {
                String n = e.nextElement().getName();
                if (n.startsWith("assets/minecraft/shaders/core/") && n.endsWith(".fsh") && OwnShaderFiles.has(era, n.substring("assets/minecraft/".length()))) {
                    names.add(n.substring("assets/minecraft/shaders/core/".length(), n.length() - 4));
                }
            }
            int g = 0;
            for (String name : names) {
                CoreSource.Space space = "lightmap".equals(name) ? CoreSource.Space.SCREEN : "clouds".equals(name)
                        || "rendertype_clouds".equals(name) && era.compareTo(ChainFile.Era.V1218) >= 0 ? CoreSource.Space.VIEW
                        : "terrain".equals(name) || name.matches("rendertype_(solid|cutout|cutout_mipped|translucent|tripwire)") ? CoreSource.Space.CHUNK : CoreSource.Space.MODEL;
                String vertex = !"lightmap".equals(name) ? name : era == ChainFile.Era.V264 ? "screentriangle"
                        : era.compareTo(ChainFile.Era.V12110) >= 0 ? "screenquad" : "blit_screen";
                Map<String, String> defines = new HashMap<String, String>();
                if ("rendertype_end_portal".equals(name)) {
                    defines.put("PORTAL_LAYERS", "15");
                } else if (name.matches("entity|item|terrain")) {
                    defines.put("ALPHA_CUTOUT", "0.1");
                }
                for (String some : new String[] {"shaders/core/" + name + ".fsh", "shaders/core/" + name + ".vsh", "shaders/core/" + name + "\\..sh",
                        "shaders/include/(fog|light|globals).glsl", "none"}) {
                    given = some;
                    List<String> errors = new ArrayList<String>();
                    ShaderProgram p = new ShaderFiles(PACK).linkCore(new ResourceLocation("core/" + vertex), new ResourceLocation("core/" + name), era, space, defines, errors);
                    if (p != null && errors.isEmpty()) {
                        g++;
                        p.delete();
                    } else {
                        bad++;
                        System.out.println("BAD " + era.folder + " " + name + ", the pack has " + some + (p == null ? "" : " (works with another version's)") + ": "
                                + errors.toString().replace('\n', ' '));
                    }
                }
            }
            System.out.println(era.folder + ": " + g + " of " + names.size() * 5 + " link");
            good += g;
            game.close();
        }
        System.out.println("all: " + good + " link, " + bad + " do not; " + (ShaderProgram.direct() ? "as written" : "in GLSL 1.20"));
        screen.destroy();
        System.exit(bad == 0 ? 0 : 1);
    }

    private ShaderLinkCheck() {
    }
}
