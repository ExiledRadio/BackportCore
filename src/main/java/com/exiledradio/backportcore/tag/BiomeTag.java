package com.exiledradio.backportcore.tag;

import com.exiledradio.backportcore.locate.BiomeLocate;
import com.exiledradio.backportcore.structure.DataTags;

import net.minecraft.util.ResourceLocation;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.util.Set;

/**
 * A biome tag: {@link DataTags}' members (today's biome ids, from the files and {@link BiomeLocate#tag}) as the
 * registered biomes that answer to them, by {@link BiomeLocate#id(Biome)} or registry name.
 *
 * @since 1.6.0
 */
public final class BiomeTag extends Tag<Biome> {

    BiomeTag(ResourceLocation id) {
        super(TagRegistry.BIOME, id);
    }

    @Override
    protected Contents<Biome> build(Set<String> visiting) {
        Contents<Biome> out = new Contents<Biome>();
        String id = id().toString();
        out.defined = DataTags.exists("worldgen/biome", id);
        Set<String> members = DataTags.members("worldgen/biome", id);
        for (Biome biome : ForgeRegistries.BIOMES) {
            if (members.contains(BiomeLocate.id(biome))
                    || biome.getRegistryName() != null && members.contains(biome.getRegistryName().toString())) {
                out.addWhole(biome);
            }
        }
        return out;
    }

    @Override
    protected boolean add(TagEntry entry, Contents<Biome> out) {
        throw new UnsupportedOperationException();
    }
}
