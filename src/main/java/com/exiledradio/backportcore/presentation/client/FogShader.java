package com.exiledradio.backportcore.presentation.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.client.posteffect.ShaderProgram;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.apache.commons.io.IOUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

/**
 * One of Core's own fog shaders ({@code assets/backportcore/shaders/fog}), compiled when it is first needed. One the
 * driver refuses is told in the log once; 1.12.2's own fog is drawn then.
 */
@SideOnly(Side.CLIENT)
final class FogShader {

    private static final String FOLDER = "/assets/backportcore/shaders/fog/";

    private final String name;
    private boolean tried;
    @Nullable
    private ShaderProgram program;

    /** @param name the two files' name, without {@code .vsh} and {@code .fsh} */
    FogShader(String name) {
        this.name = name;
    }

    /** @return the program, or null when it can't run here */
    @Nullable
    ShaderProgram program() {
        if (!this.tried) {
            this.tried = true;
            List<String> errors = new ArrayList<String>();
            try {
                this.program = ShaderProgram.linkFixed(read(this.name + ".vsh"), read(this.name + ".fsh"), errors);
            } catch (IOException e) {
                errors.add(e.toString());
            }
            if (this.program == null) {
                BackportCore.LOGGER.warn("Modern fog: the {} shader doesn't run on this graphics driver, 1.12.2's fog stays for it: {}", this.name, errors);
            }
        }
        return this.program;
    }

    private static String read(String file) throws IOException {
        try (InputStream in = FogShader.class.getResourceAsStream(FOLDER + file)) {
            if (in == null) {
                throw new IOException(FOLDER + file + " is not in Backport Core's jar");
            }
            return IOUtils.toString(in, StandardCharsets.UTF_8);
        }
    }
}
