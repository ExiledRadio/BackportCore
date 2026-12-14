package com.exiledradio.backportcore.worldgen.pack.gen;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A pack's folder, the one with {@code data} in it. */
public class Folder implements Layer {
    private final File data;

    public Folder(File pack) {
        this.data = new File(pack, "data");
    }

    @Override
    public JsonElement json(String namespace, String folder, String path) {
        File file = new File(this.data, namespace + "/" + folder + "/" + path + ".json");
        if (!file.isFile()) {
            return null;
        }
        try (Reader in = new InputStreamReader(Files.newInputStream(file.toPath()), StandardCharsets.UTF_8)) {
            return new JsonParser().parse(in);
        } catch (IOException e) {
            return this.bad(file, e);
        } catch (JsonParseException e) {
            return this.bad(file, e);
        }
    }

    /** A file that can't be read: as if it were not there. */
    protected JsonElement bad(File file, Exception e) {
        return null;
    }

    @Override
    public List<String> ids(String folder) {
        List<String> out = new ArrayList<String>();
        File[] namespaces = this.data.listFiles();
        if (namespaces != null) {
            Arrays.sort(namespaces);
            for (File ns : namespaces) {
                walk(new File(ns, folder), ns.getName() + ":", out);
            }
        }
        return out;
    }

    private static void walk(File dir, String prefix, List<String> out) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        Arrays.sort(files);
        for (File f : files) {
            String name = f.getName();
            if (f.isDirectory()) {
                walk(f, prefix + name + "/", out);
            } else if (name.endsWith(".json")) {
                out.add(prefix + name.substring(0, name.length() - 5));
            }
        }
    }
}
