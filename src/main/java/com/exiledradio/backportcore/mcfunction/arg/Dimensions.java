package com.exiledradio.backportcore.mcfunction.arg;

import com.exiledradio.backportcore.brigadier.arguments.ArgumentType;
import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;
import com.exiledradio.backportcore.mcfunction.Errors;
import com.exiledradio.backportcore.mcfunction.Source;

import net.minecraft.util.ResourceLocation;
import net.minecraft.world.DimensionType;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;

/**
 * Today's {@code dimension} ids for 1.12.2's dimensions: {@code minecraft:overworld}, {@code minecraft:the_nether},
 * {@code minecraft:the_end}, and a mod's dimension by its type name ({@code <mod>:<name>} or {@code minecraft:<name>}).
 *
 * @since 1.9.0
 */
public final class Dimensions {

    private Dimensions() {
    }

    public static ArgumentType<ResourceLocation> dimension() {
        return Ids.id();
    }

    public static WorldServer world(CommandContext<Source> ctx, String name) throws CommandSyntaxException {
        ResourceLocation id = Ids.id(ctx, name);
        WorldServer w = find(ctx.getSource(), id);
        if (w == null) {
            throw Errors.UNKNOWN_DIMENSION.create(id);
        }
        return w;
    }

    @Nullable
    public static WorldServer find(Source s, ResourceLocation id) {
        com.exiledradio.backportcore.worldgen.pack.host.PackDimension pack = com.exiledradio.backportcore.worldgen.pack.host.PackWorlds.dimension(id.toString());
        if (pack != null) {
            com.exiledradio.backportcore.worldgen.pack.host.PackWorlds.keep(pack.number);
            return s.server.getWorld(pack.number);
        }
        for (WorldServer w : s.server.worlds) {
            if (id.equals(id(w)) || id.getPath().equals(w.provider.getDimensionType().getName())) {
                return w;
            }
        }
        return null;
    }

    public static ResourceLocation id(WorldServer w) {
        int dim = w.provider.getDimension();
        if (dim == 0) {
            return new ResourceLocation("minecraft", "overworld");
        }
        if (dim == -1) {
            return new ResourceLocation("minecraft", "the_nether");
        }
        if (dim == 1) {
            return new ResourceLocation("minecraft", "the_end");
        }
        com.exiledradio.backportcore.worldgen.pack.host.PackDimension pack = com.exiledradio.backportcore.worldgen.pack.host.PackWorlds.dimension(dim);
        if (pack != null) {
            return com.exiledradio.backportcore.util.ResourceIds.of(pack.id);
        }
        DimensionType t = w.provider.getDimensionType();
        String name = t.getName().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_");
        return new ResourceLocation("minecraft", name);
    }

    public static String name(WorldServer w) {
        return id(w).toString();
    }
}
