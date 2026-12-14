package com.exiledradio.backportcore.datapack;

import com.exiledradio.backportcore.BackportCore;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * A world's zipped packs ({@code datapacks/Some Pack.zip}), unpacked once into {@code <world>/backportcore/unpacked/}:
 * a world's packs are asked for single files all the time, which a folder answers at once. A zip that changed is
 * unpacked again, and one that is gone takes its folder with it. The zip itself is never touched.
 *
 * @since 1.9.0
 */
final class UnpackedPacks {
    private UnpackedPacks() {
    }

    private static File home(File world) {
        return new File(new File(world, "backportcore"), "unpacked");
    }

    /** What the folder was made from; beside it, as a file inside would be one of the pack's. */
    private static File stamp(File folder) {
        return new File(folder.getParentFile(), folder.getName() + ".txt");
    }

    /** @param zip in a world's {@code datapacks} @return its folder, or the zip where it cannot be unpacked */
    static File folder(File zip) {
        File home = home(zip.getAbsoluteFile().getParentFile().getParentFile());
        File folder = new File(home, zip.getName());
        String from = zip.length() + " " + zip.lastModified();
        try {
            if (folder.isDirectory() && stamp(folder).isFile() && from.equals(new String(Files.readAllBytes(stamp(folder).toPath()), StandardCharsets.UTF_8))) {
                return folder;
            }
            long t = System.nanoTime();
            Files.deleteIfExists(stamp(folder).toPath());
            NewWorldPacks.delete(folder);
            NewWorldPacks.unpack(zip, folder);
            Files.write(stamp(folder).toPath(), from.getBytes(StandardCharsets.UTF_8));
            BackportCore.LOGGER.info("Data pack {} unpacked into {} in {} ms.", zip.getName(), home, (System.nanoTime() - t) / 1000000L);
            return folder;
        } catch (IOException | RuntimeException e) {
            BackportCore.LOGGER.error("Data pack {} could not be unpacked into {}; only some of it is read.", zip, home, e);
            return zip;
        }
    }

    /** Deletes the folders of zips that are gone. */
    static void tidy(File world) {
        File[] all = home(world).listFiles();
        if (all == null) {
            return;
        }
        for (File f : all) {
            if (f.isDirectory() && !new File(new File(world, "datapacks"), f.getName()).isFile()) {
                NewWorldPacks.delete(f);
                stamp(f).delete();
            }
        }
    }
}
