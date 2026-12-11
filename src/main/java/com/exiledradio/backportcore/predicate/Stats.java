package com.exiledradio.backportcore.predicate;

import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.loot.ModernLoot;
import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.backportcore.tag.EntityTypeTag;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.StatBase;
import net.minecraft.stats.StatList;
import net.minecraftforge.fml.common.registry.EntityEntry;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A player predicate's {@code stats}: each of today's statistics as 1.12.2 counts it. A statistic 1.12.2 never keeps for
 * a thing that exists counts 0, as today's game would for something never done; one Core cannot name is false.
 *
 * @since 1.9.0
 */
final class Stats {

    /** Today's custom statistics whose 1.12.2 name is not their camel case. */
    private static final Map<String, String> CUSTOM = new HashMap<String, String>();

    static {
        CUSTOM.put("play_time", "playOneMinute");
        CUSTOM.put("walk_under_water_one_cm", "diveOneCm");
        CUSTOM.put("eat_cake_slice", "cakeSlicesEaten");
        CUSTOM.put("fill_cauldron", "cauldronFilled");
        CUSTOM.put("use_cauldron", "cauldronUsed");
        CUSTOM.put("clean_armor", "armorCleaned");
        CUSTOM.put("clean_banner", "bannerCleaned");
        CUSTOM.put("interact_with_brewingstand", "brewingstandInteraction");
        CUSTOM.put("interact_with_beacon", "beaconInteraction");
        CUSTOM.put("inspect_dropper", "dropperInspected");
        CUSTOM.put("inspect_hopper", "hopperInspected");
        CUSTOM.put("inspect_dispenser", "dispenserInspected");
        CUSTOM.put("play_noteblock", "noteblockPlayed");
        CUSTOM.put("tune_noteblock", "noteblockTuned");
        CUSTOM.put("pot_flower", "flowerPotted");
        CUSTOM.put("trigger_trapped_chest", "trapChestTriggered");
        CUSTOM.put("open_enderchest", "enderchestOpened");
        CUSTOM.put("enchant_item", "itemEnchanted");
        CUSTOM.put("play_record", "recordPlayed");
        CUSTOM.put("interact_with_furnace", "furnaceInteraction");
        CUSTOM.put("interact_with_crafting_table", "craftingTableInteraction");
        CUSTOM.put("open_chest", "chestOpened");
        CUSTOM.put("sleep_in_bed", "sleepInBed");
        CUSTOM.put("open_shulker_box", "shulkerBoxOpened");
    }

    private Stats() {
    }

    static boolean test(JsonArray stats, EntityPlayerMP player, @Nullable PackFormat format) {
        for (JsonElement e : stats) {
            if (!e.isJsonObject()) {
                return false;
            }
            JsonObject s = e.getAsJsonObject();
            String type = ModernLoot.name(ModernLoot.string(s, "type", ""));
            String id = ModernLoot.string(s, "stat", "");
            int value;
            if ("custom".equals(type)) {
                String name = ModernLoot.name(id);
                String legacy = CUSTOM.containsKey(name) ? CUSTOM.get(name) : camel(name);
                StatBase stat = StatList.getOneShotStat("stat." + legacy);
                if (stat == null) {
                    return ModernPredicates.unread("statistic " + id);
                }
                value = player.getStatFile().readStat(stat);
            } else if ("killed".equals(type) || "killed_by".equals(type)) {
                EntityEntry entry = EntityTypeTag.legacy(id);
                if (entry == null) {
                    return ModernPredicates.unread("statistic " + type + " " + id);
                }
                EntityList.EntityEggInfo egg = EntityList.ENTITY_EGGS.get(entry.getRegistryName());
                StatBase stat = egg == null ? null : "killed".equals(type) ? egg.killEntityStat : egg.entityKilledByStat;
                value = stat == null ? 0 : player.getStatFile().readStat(stat);
            } else if ("mined".equals(type)) {
                List<IBlockState> states = ModernPalette.legacyStates(full(id));
                if (states.isEmpty()) {
                    return ModernPredicates.unread("statistic mined " + id);
                }
                Block block = states.get(0).getBlock();
                StatBase stat = StatList.getBlockStats(block);
                value = stat == null ? 0 : player.getStatFile().readStat(stat);
            } else {
                ItemStack stack = ModernLoot.item(id, format);
                if (stack.isEmpty()) {
                    return ModernPredicates.unread("statistic " + type + " " + id);
                }
                Item item = stack.getItem();
                StatBase stat;
                switch (type) {
                    case "crafted":
                        stat = StatList.getCraftStats(item);
                        break;
                    case "used":
                        stat = StatList.getObjectUseStats(item);
                        break;
                    case "broken":
                        stat = StatList.getObjectBreakStats(item);
                        break;
                    case "picked_up":
                        stat = StatList.getObjectsPickedUpStats(item);
                        break;
                    case "dropped":
                        stat = StatList.getDroppedObjectStats(item);
                        break;
                    default:
                        return ModernPredicates.unread("statistic type " + type);
                }
                value = stat == null ? 0 : player.getStatFile().readStat(stat);
            }
            if (!ModernPredicates.within(s.get("value"), value)) {
                return false;
            }
        }
        return true;
    }

    private static String camel(String snake) {
        StringBuilder b = new StringBuilder();
        boolean up = false;
        for (char c : snake.toCharArray()) {
            if (c == '_') {
                up = true;
            } else {
                b.append(up ? Character.toUpperCase(c) : c);
                up = false;
            }
        }
        return b.toString();
    }

    private static String full(String id) {
        return id.indexOf(':') < 0 ? "minecraft:" + id : id;
    }
}
