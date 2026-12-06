package com.exiledradio.backportcore.compat.dregora;

import java.lang.reflect.Field;
import java.util.List;

import com.exiledradio.backportcore.BackportCore;

import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

/**
 * RLCraft Dregora's quests that ask the player to stand in one of its OTG biomes (Abyssal Rift and the three city
 * ruins), pointed at the biomes {@link DregoraBiomes} adds when the overworld is another world type: OTG's biome ids
 * never turn up there. Changed in the loaded quest database only (Better Questing's location task's biome), each time
 * the server starts, so an OTG world and the pack's default quests stay as they are.
 */
final class DregoraQuests {
    private DregoraQuests() {
    }

    /** From server start, once the overworld is loaded. */
    static void retarget() {
        World overworld = DimensionManager.getWorld(0);
        if (overworld == null || !DregoraWorlds.otherWorldType(overworld) || DregoraBiomes.all().length == 0) {
            return;
        }
        try {
            Class<?> api = Class.forName("betterquesting.api.api.QuestingAPI");
            Object key = Class.forName("betterquesting.api.api.ApiReference").getField("QUEST_DB").get(null);
            Object db = api.getMethod("getAPI", Class.forName("betterquesting.api.api.ApiKey")).invoke(null, key);
            int changed = 0;
            for (Object entry : (List<?>) db.getClass().getMethod("getEntries").invoke(db)) {
                Object quest = entry.getClass().getMethod("getValue").invoke(entry);
                Object tasks = quest.getClass().getMethod("getTasks").invoke(quest);
                for (Object t : (List<?>) tasks.getClass().getMethod("getEntries").invoke(tasks)) {
                    Object task = t.getClass().getMethod("getValue").invoke(t);
                    Field biome = field(task.getClass(), "biome");
                    if (biome == null || biome.getType() != String.class) {
                        continue;
                    }
                    String to = DregoraBiomes.replacement((String) biome.get(task));
                    if (to != null) {
                        biome.set(task, to);
                        changed++;
                    }
                }
            }
            BackportCore.LOGGER.info("Dregora: {} biome quest tasks pointed at this world's blight biomes.", changed);
        } catch (ReflectiveOperationException | RuntimeException e) {
            BackportCore.LOGGER.warn("Dregora: could not point the biome quests at this world's blight biomes.", e);
        }
    }

    private static Field field(Class<?> c, String name) {
        for (; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                // Up the hierarchy.
            }
        }
        return null;
    }
}
