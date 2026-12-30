package com.exiledradio.backportcore.mcfunction.nbt;

import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

/**
 * What {@code /data} shows has some things under two names, today's and an older version's ({@code lit_time_remaining}
 * and {@code BurnTime}, an item's {@code count} and {@code Count}), so packs of either find theirs. When a pack changes
 * one, the other still holds the old value: this drops it, so the change is what gets written.
 *
 * @since 1.9.0
 */
final class BothNames {

    private static final String[][] BLOCK = {{"lit_time_remaining", "BurnTime"}, {"cooking_time_spent", "CookTime"},
            {"cooking_total_time", "CookTimeTotal"}, {"front_text", "Text1", "Text2", "Text3", "Text4"},
            {"primary_effect", "Primary"}, {"secondary_effect", "Secondary"}, {"lock", "Lock"},
            {"profile", "Owner", "ExtraType"}, {"patterns", "Patterns"}, {"exit_portal", "ExitPortal"}, {"bees", "Bees"},
            {"flower_pos", "FlowerPos"}};

    private static final String[][] ENTITY = {{"equipment", "ArmorItems", "HandItems"}, {"active_effects", "ActiveEffects"},
            {"attributes", "Attributes"}, {"drop_chances", "ArmorDropChances", "HandDropChances"},
            {"fall_distance", "FallDistance"}, {"fuse", "Fuse", "TNTFuse"}, {"life_ticks", "LifeTicks"}, {"has_egg", "HasEgg"},
                    {"block_pos", "TileX", "TileY", "TileZ"},
            {"bound_pos", "BoundX", "BoundY", "BoundZ"}, {"anchor_pos", "AX", "AY", "AZ"},
            {"home_pos", "HomePosX", "HomePosY", "HomePosZ"}, {"beam_target", "BeamTarget"}, {"hive_pos", "HivePos"},
            {"flower_pos", "FlowerPos"}, {"patrol_target", "PatrolTarget"}, {"wander_target", "WanderTarget"},
            {"Owner", "OwnerUUID", "OwnerUUIDMost", "OwnerUUIDLeast", "OwnerMost", "OwnerLeast"},
            {"LoveCause", "LoveCauseMost", "LoveCauseLeast"}, {"ConversionPlayer", "ConversionPlayerMost", "ConversionPlayerLeast"},
            {"angry_at", "AngryAtMost", "AngryAtLeast", "HurtBy"}, {"anger_end_time", "AngerTime", "Anger"}, {"BlockState", "Block", "Data"},
            {"DisplayState", "DisplayTile", "DisplayData"}, {"carriedBlockState", "carried", "carriedData"},
            {"inBlockState", "inTile", "inData"}, {"leash", "Leash"}, {"variant", "CatType"}, {"Trusted", "TrustedUUIDs"},
            {"potion_contents", "Potion", "Color", "Effects"}, {"custom_particle", "Particle"}, {"size", "Size"},
            {"age", "Age"}, {"age_locked", "AgeLocked"}};

    private BothNames() {
    }

    static void block(NBTTagCompound before, NBTTagCompound after) {
        settle(before, after, BLOCK, false);
        items(before, after);
    }

    static void entity(NBTTagCompound before, NBTTagCompound after) {
        settle(before, after, ENTITY, true);
        items(before, after);
    }

    /** @param keepOld which to keep where neither changed: an entity's own, since a modifier's UUID is not in today's */
    private static void settle(NBTTagCompound before, NBTTagCompound after, String[][] names, boolean keepOld) {
        for (String[] n : names) {
            boolean old = false;
            boolean oldChanged = false;
            for (int i = 1; i < n.length; i++) {
                old |= after.hasKey(n[i]);
                oldChanged |= changed(before, after, n[i]);
            }
            if (!old && !oldChanged) {
                continue;
            }
            if ((oldChanged || keepOld && old) && !changed(before, after, n[0])) {
                after.removeTag(n[0]);
            } else if (after.hasKey(n[0]) || before.hasKey(n[0])) {
                for (int i = 1; i < n.length; i++) {
                    after.removeTag(n[i]);
                }
            }
        }
    }

    private static boolean changed(NBTTagCompound before, NBTTagCompound after, String key) {
        NBTBase a = before.getTag(key);
        NBTBase b = after.getTag(key);
        return before.hasKey(key) != after.hasKey(key) || a != null && !a.equals(b);
    }

    private static void items(NBTBase before, NBTBase after) {
        if (before instanceof NBTTagCompound && after instanceof NBTTagCompound) {
            NBTTagCompound a = (NBTTagCompound) before;
            NBTTagCompound b = (NBTTagCompound) after;
            if (b.hasKey("id", 8) && b.hasKey("Count", 99) && b.hasKey("count", 99) && a.hasKey("Count", 99)) {
                if (changed(a, b, "Count") && !changed(a, b, "count")) {
                    b.removeTag("count");
                }
                if (changed(a, b, "components")) {
                    b.removeTag("tag");
                } else if (changed(a, b, "tag")) {
                    b.removeTag("components");
                }
                return;
            }
            for (String k : a.getKeySet()) {
                if (b.hasKey(k)) {
                    items(a.getTag(k), b.getTag(k));
                }
            }
        } else if (before instanceof NBTTagList && after instanceof NBTTagList) {
            NBTTagList a = (NBTTagList) before;
            NBTTagList b = (NBTTagList) after;
            for (int i = 0; i < Math.min(a.tagCount(), b.tagCount()); i++) {
                items(a.get(i), b.get(i));
            }
        }
    }
}
