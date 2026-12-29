package com.exiledradio.backportcore.gametest;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.WorldFiles;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;
import java.io.File;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Today's {@code test_environment} and {@code test_instance} registries, read from datapack files: mod jars and
 * Core's structure packs ({@code config/backportcore/structures/}, {@link DataPacks}), then the world's folder data
 * packs ({@code <world>/datapacks/}), a later file replacing an earlier one of the same id. Read when a server starts
 * and again when an id is asked for that is not known (so a new file is found without a restart). Since Core 1.8.0.
 */
public final class GameTestRegistry {

    private static Map<ResourceLocation, TestEnvironment> environments = Collections.emptyMap();
    private static Map<ResourceLocation, GameTestInstance> instances = Collections.emptyMap();
    private static boolean loaded;

    private GameTestRegistry() {
    }

    /** Reads every file again. */
    public static synchronized void reload() {
        // A world pack written while the server runs (Save Structure's tests) is found, as before packs were listed.
        PackRepository.forgetWorldPacks();
        Map<ResourceLocation, JsonElement> envFiles = files("test_environment");
        Map<ResourceLocation, TestEnvironment> envs = new LinkedHashMap<ResourceLocation, TestEnvironment>();
        // Environments name others: read each when first asked for (a loop is refused).
        List<ResourceLocation> reading = new ArrayList<ResourceLocation>();
        Function<ResourceLocation, TestEnvironment>[] lookup = new Function[1];
        lookup[0] = id -> {
            TestEnvironment known = envs.get(id);
            if (known != null || !envFiles.containsKey(id) || reading.contains(id)) {
                return known;
            }
            reading.add(id);
            try {
                TestEnvironment e = TestEnvironment.read(envFiles.get(id), lookup[0]);
                if (e != null) {
                    e.id = id;
                    envs.put(id, e);
                }
                return e;
            } catch (RuntimeException ex) {
                BackportCore.LOGGER.error("Could not read test environment {}: {}", id, ex.toString());
                return null;
            } finally {
                reading.remove(id);
            }
        };
        for (ResourceLocation id : envFiles.keySet()) {
            lookup[0].apply(id);
        }
        Map<ResourceLocation, GameTestInstance> tests = new LinkedHashMap<ResourceLocation, GameTestInstance>();
        for (Map.Entry<ResourceLocation, JsonElement> e : files("test_instance").entrySet()) {
            try {
                tests.put(e.getKey(), GameTestInstance.read(e.getKey(), e.getValue().getAsJsonObject(), lookup[0]));
            } catch (RuntimeException ex) {
                BackportCore.LOGGER.error("Could not read test instance {}: {}", e.getKey(), ex.toString());
            }
        }
        environments = envs;
        instances = tests;
        loaded = true;
    }

    private static Map<ResourceLocation, JsonElement> files(String folder) {
        Map<ResourceLocation, JsonElement> out = new LinkedHashMap<ResourceLocation, JsonElement>();
        for (Map.Entry<ResourceLocation, String> e : DataPacks.list(folder, ".json").entrySet()) {
            JsonElement json = DataPacks.json(e.getValue());
            if (json != null) {
                out.put(e.getKey(), json);
            }
        }
        for (Map.Entry<ResourceLocation, File> e : WorldFiles.list(folder, ".json").entrySet()) {
            try (Reader r = new InputStreamReader(Files.newInputStream(e.getValue().toPath()), StandardCharsets.UTF_8)) {
                out.remove(e.getKey());
                out.put(e.getKey(), new JsonParser().parse(r));
            } catch (Exception ex) {
                BackportCore.LOGGER.error("Could not read {}: {}", e.getValue(), ex.toString());
            }
        }
        return out;
    }

    private static synchronized void ensure() {
        if (!loaded) {
            reload();
        }
    }

    /** @return the test of this id, reading the files again once if it is not known */
    @Nullable
    public static synchronized GameTestInstance get(@Nullable ResourceLocation id) {
        if (id == null) {
            return null;
        }
        ensure();
        GameTestInstance t = instances.get(id);
        if (t == null) {
            reload();
            t = instances.get(id);
        }
        return t;
    }

    /** Every test, in id order. */
    public static synchronized Collection<GameTestInstance> all() {
        ensure();
        List<GameTestInstance> out = new ArrayList<GameTestInstance>(instances.values());
        out.sort((a, b) -> a.id.toString().compareTo(b.id.toString()));
        return out;
    }

    /** @return the environment of this id, or null */
    @Nullable
    public static synchronized TestEnvironment environment(ResourceLocation id) {
        ensure();
        return environments.get(id);
    }
}
