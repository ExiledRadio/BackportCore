package com.exiledradio.backportcore.gametest;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.structure.ModernTemplate;
import com.exiledradio.backportcore.structure.TemplatePlacement;
import com.exiledradio.backportcore.structure.WorldFiles;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mirror;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.structure.template.Template;
import net.minecraft.world.gen.structure.template.TemplateManager;

import javax.annotation.Nullable;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Test structures, as today's {@code StructureTemplateManager} finds them for a test: the world's own first (what a
 * test instance block's Save Structure wrote, {@code <world>/structures/<path>.nbt} as 1.12.2 saves, or a world data
 * pack's), then mod jars and Core's structure packs ({@code data/<ns>/structure/<path>.nbt}), read by
 * {@link ModernTemplate} so today's files work as well as 1.12.2's. Since Core 1.8.0.
 */
public final class TestStructures {

    private TestStructures() {
    }

    /** @return the test's structure, or null if there is none */
    @Nullable
    public static ModernTemplate get(ResourceLocation structure) {
        File file = WorldFiles.template(structure);
        if (file != null) {
            // Read fresh each time: Save Structure may have just written it.
            try (InputStream in = new FileInputStream(file)) {
                return ModernTemplate.read(structure, CompressedStreamTools.readCompressed(in));
            } catch (Exception e) {
                BackportCore.LOGGER.error("Could not read structure file {}.", file, e);
                return null;
            }
        }
        ModernTemplate t = ModernTemplate.load(structure);
        BlockPos size = t.size();
        return size.getX() <= 0 || size.getY() <= 0 || size.getZ() <= 0 ? null : t;
    }

    /** @return the size of a test's structure, or null if the test or its structure is unknown */
    @Nullable
    public static BlockPos size(WorldServer world, ResourceLocation testId) {
        GameTestInstance test = GameTestRegistry.get(testId);
        ModernTemplate t = test == null ? null : get(test.structure());
        return t == null ? null : t.size();
    }

    /** Today's {@code StructureTemplate.placeInWorld} for a test: from the start corner, turned by {@code rotation}. */
    public static void place(WorldServer world, ModernTemplate template, BlockPos startCorner, Rotation rotation, boolean ignoreEntities) {
        template.place(world, startCorner, TemplatePlacement.of(rotation, Mirror.NONE)
                .entities(!ignoreEntities).keepWater(false).keepJigsaws(true));
    }

    /**
     * Today's {@code StructureBlockEntity.saveStructure} for a test instance block: the blocks (and entities, unless
     * ignored) from {@code pos} with {@code size}, written as a 1.12.2 structure block writes them.
     */
    public static boolean save(WorldServer world, ResourceLocation id, BlockPos pos, BlockPos size, boolean ignoreEntities) {
        MinecraftServer server = world.getMinecraftServer();
        TemplateManager manager = world.getStructureTemplateManager();
        Template t = manager.getTemplate(server, id);
        t.takeBlocksFromWorld(world, pos, size, !ignoreEntities, null);
        t.setAuthor("");
        return manager.writeTemplate(server, id);
    }

    /**
     * Today's {@code TestInstanceBlockEntity.export}: the saved structure as text NBT, under
     * {@code gametest/<namespace>/structure/<path>.snbt} in the game folder (today's game writes the same layout to its
     * test sources folder).
     *
     * @return the file written, or null
     */
    @Nullable
    public static File export(WorldServer world, ResourceLocation id) {
        File from = WorldFiles.template(id);
        if (from == null) {
            return null;
        }
        try (InputStream in = new FileInputStream(from)) {
            NBTTagCompound tag = CompressedStreamTools.readCompressed(in);
            File base = world.getMinecraftServer() == null ? new File(".") : world.getMinecraftServer().getDataDirectory();
            File out = new File(base, "gametest/" + id.getNamespace() + "/structure/" + id.getPath() + ".snbt");
            File parent = out.getParentFile();
            if (!parent.isDirectory() && !parent.mkdirs()) {
                return null;
            }
            Files.write(out.toPath(), tag.toString().getBytes(StandardCharsets.UTF_8));
            return out;
        } catch (Exception e) {
            BackportCore.LOGGER.error("Could not export structure {}.", id, e);
            return null;
        }
    }
}
