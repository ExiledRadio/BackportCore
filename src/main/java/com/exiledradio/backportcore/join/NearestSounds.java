package com.exiledradio.backportcore.join;

import net.minecraft.util.ResourceLocation;

import javax.annotation.Nullable;

/** The vanilla 1.12.2 sound nearest to one of Core's or a mod's, by its name. @since 1.9.0 */
final class NearestSounds {

    private NearestSounds() {
    }

    /** @return the vanilla sound, or null when nothing is near */
    @Nullable
    static ResourceLocation of(ResourceLocation id) {
        String path = id.getPath();
        int dot = path.lastIndexOf('.');
        String what = dot < 0 ? "" : path.substring(dot + 1);
        if (path.startsWith("block.")) {
            String block = path.substring(6, Math.max(6, dot));
            switch (what) {
                case "break":
                case "step":
                case "place":
                case "hit":
                case "fall":
                    return new ResourceLocation("minecraft", "block." + material(block) + "." + what);
                case "open":
                case "close":
                    return new ResourceLocation("minecraft", (block.contains("trapdoor") ? "block.wooden_trapdoor."
                            : block.contains("door") ? "block.wooden_door." : block.contains("gate") ? "block.fence_gate." : "block.chest.") + what);
                case "click_on":
                case "click_off":
                    return new ResourceLocation("minecraft", "block.wood_button." + what);
                case "use":
                    return new ResourceLocation("minecraft", block.equals("bell") ? "block.note.bell" : "block.anvil.use");
                case "crackle":
                    return new ResourceLocation("minecraft", "block.fire.ambient");
                default:
                    return null;
            }
        }
        if (path.startsWith("item.axe.")) {
            return new ResourceLocation("minecraft", "block.wood.hit");
        }
        if (path.startsWith("entity.goat.")) {
            return new ResourceLocation("minecraft", "entity.sheep." + ("screaming".equals(what) ? "ambient" : what));
        }
        return path.startsWith("entity.") && ("hurt".equals(what) || "death".equals(what))
                ? new ResourceLocation("minecraft", "entity.generic." + what) : null;
    }

    private static String material(String b) {
        if (has(b, "wood", "bamboo", "sign", "shelf", "bookshelf", "stem", "ladder", "barrel", "planks")) {
            return "wood";
        }
        if (has(b, "leaves", "sapling", "grass", "flower", "roots", "moss", "azalea", "fungus", "vine", "sprouts", "leaf", "crop", "plant", "coral", "wart",
                "nylium", "shroomlight", "sponge")) {
            return "grass";
        }
        if (has(b, "copper", "chain", "lantern", "netherite", "metal", "iron")) {
            return "metal";
        }
        if (has(b, "sand", "soul")) {
            return "sand";
        }
        if (has(b, "gravel", "mud", "dirt")) {
            return "gravel";
        }
        if (has(b, "wool", "froglight", "carpet")) {
            return "cloth";
        }
        if (has(b, "glass", "amethyst", "ice", "pot")) {
            return "glass";
        }
        if (has(b, "slime", "honey", "sculk")) {
            return "slime";
        }
        return "stone";
    }

    private static boolean has(String b, String... words) {
        for (String w : words) {
            if (b.contains(w)) {
                return true;
            }
        }
        return false;
    }
}
