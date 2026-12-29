package com.exiledradio.backportcore.worldgen.pack.host;

import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.gen.ChunkGeneratorOverworld;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** The world type of a world made from a data pack's preset. Which one is in the world's generator options. */
public final class PackWorldType extends WorldType {
    /** Client: the options Create New World has chosen, for the button's text; null where no pack has a preset. */
    private static volatile String shown;

    PackWorldType() {
        super("data_pack");
    }

    @SideOnly(Side.CLIENT)
    @Override
    public String getTranslationKey() {
        String options = shown;
        return options == null ? super.getTranslationKey() : Presets.key(options);
    }

    @SideOnly(Side.CLIENT)
    @Override
    public boolean canBeCreated() {
        return shown != null;
    }

    /** Only for a dimension whose pack is gone. */
    @Override
    public IChunkGenerator getChunkGenerator(World world, String options) {
        return new ChunkGeneratorOverworld(world, world.getSeed(), world.getWorldInfo().isMapFeaturesEnabled(), "");
    }

    public static String shown() {
        return shown;
    }

    public static void setShown(String value) {
        shown = value;
    }
}
