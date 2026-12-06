package com.exiledradio.backportcore.ownership;

import com.exiledradio.backportcore.settings.Family;

import net.minecraft.potion.Potion;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Effect ids as current Java names them. The family registers its later effects under {@code minecraft:}
 * ({@code minecraft:darkness}); before that they were under the mod's id ({@code wildupdatebackport:darkness}).
 * Commands take either.
 */
public final class EffectIds {

    private EffectIds() {
    }

    /**
     * @param name {@code darkness}, {@code minecraft:darkness} or a family mod's {@code wildupdatebackport:darkness}
     * @return the effect, or null when there is none by that name
     */
    @Nullable
    public static Potion resolve(@Nullable String name) {
        if (name == null || name.isEmpty()) {
            return null;
        }
        ResourceLocation id;
        try {
            id = new ResourceLocation(name);
        } catch (RuntimeException e) {
            return null;
        }
        Potion p = ForgeRegistries.POTIONS.getValue(id);
        if (p != null) {
            return p;
        }
        if (Family.get(id.getNamespace()) != null) {
            return ForgeRegistries.POTIONS.getValue(new ResourceLocation("minecraft", id.getPath()));
        }
        return null;
    }

    /** @return every registered effect id, sorted, for Tab completion */
    public static List<ResourceLocation> names() {
        List<ResourceLocation> out = new ArrayList<ResourceLocation>(ForgeRegistries.POTIONS.getKeys());
        out.sort((a, b) -> a.toString().compareTo(b.toString()));
        return out;
    }
}
