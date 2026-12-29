package com.exiledradio.backportcore.selftest.structure;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.locate.StructureLocate;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.structure.DataStructures;
import com.exiledradio.backportcore.structure.JigsawPools;
import com.exiledradio.backportcore.structure.ScatteredStructure;
import com.exiledradio.backportcore.structure.StructureOverrides;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.gen.structure.StructureComponent;

import java.util.List;
import java.util.Map;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Real overhaul packs (W1), only with {@code -PselftestOnly=realpacks} and the packs copied into
 * {@code eclipse/config/backportcore/datapacks/} by hand (tools/w1/README: Dungeons and Taverns' splinters, Hopo's
 * three, Improved Pillager Outpost). Each pack present is checked: what it replaces, and that each of its structures is
 * found and lays out.
 */
public final class RealPackTests {

    private RealPackTests() {
    }

    private static boolean has(List<String> packs, String part) {
        for (String p : packs) {
            if (p.contains(part)) {
                return true;
            }
        }
        return false;
    }

    public static void schedule() {
        then(1, "real packs: what they replace", world -> {
            List<String> packs = DataPacks.dropInNames();
            BackportCore.LOGGER.info("Real packs: {}; {}; skipped {}", packs, StructureOverrides.describe(), DataStructures.skipped());
            check("real packs: some are installed", !packs.isEmpty(), packs);
            String[][] dnt = {{"stronghold-overhaul", "minecraft:stronghold"}, {"woodland-mansion", "minecraft:mansion"},
                    {"swamp-hut", "minecraft:swamp_hut"}, {"ocean-monument", "minecraft:monument"}, {"jungle-temple", "minecraft:jungle_pyramid"},
                    {"desert-temple", "minecraft:desert_pyramid"}, {"nether-fortress", "minecraft:fortress"}, {"mineshaft-overhaul", "minecraft:mineshaft"}};
            for (String[] p : dnt) {
                if (has(packs, p[0])) {
                    check("real packs: " + p[0] + " replaces " + p[1], StructureOverrides.replaced().contains(p[1]), StructureOverrides.describe());
                }
            }
            Map<ResourceLocation, DataStructures.SetDef> sets = DataStructures.sets();
            if (has(packs, "stronghold-overhaul")) {
                DataStructures.SetDef s = sets.get(new ResourceLocation("minecraft:strongholds"));
                check("real packs: DnT strongholds are 219 on rings", s != null && s.placement.rings() != null && s.placement.rings().count == 219, s);
            }
            if (has(packs, "pillager-outpost-overhaul") || has(packs, "ancient-city")) {
                check("real packs: DnT outposts and ancient cities load", (!has(packs, "pillager-outpost-overhaul")
                        || sets.containsKey(new ResourceLocation("minecraft:pillager_outposts")))
                        && (!has(packs, "ancient-city") || sets.containsKey(new ResourceLocation("minecraft:ancient_cities"))), sets.keySet());
            }
            if (has(packs, "hopo-better-ruined-portals")) {
                check("real packs: Hopo's portals load, its vanilla ruined_portal (a hardcoded type) is left", sets.containsKey(new ResourceLocation("hopo:portal_ruined"))
                        && !StructureOverrides.overridden("minecraft:ruined_portal"), sets.keySet());
            }
            if (has(packs, "improved-pillager-outpost")) {
                check("real packs: Improved Pillager Outpost's pools are read", JigsawPools.pool(new ResourceLocation("ipo:pillager_outpost/towers")) != null
                        && JigsawPools.pool(new ResourceLocation("minecraft:pillager_outpost/features")) != null);
            }
        });

        then(1, "real packs: each structure is found and lays out", world -> {
            BlockPos spawn = world.getSpawnPoint();
            StringBuilder report = new StringBuilder();
            int laid = 0;
            int failed = 0;
            for (DataStructures.SetDef set : DataStructures.sets().values()) {
                if (set.id.getNamespace().startsWith("bcst")) {
                    continue;
                }
                for (DataStructures.JigsawDef def : set.structures) {
                    if (!def.dimensions.contains(0)) {
                        continue;
                    }
                    String id = def.id.toString();
                    StructureLocate.Found f;
                    try {
                        f = StructureLocate.nearest(world, spawn, id, 40, false);
                    } catch (StructureLocate.Unavailable e) {
                        f = null;
                    }
                    if (f == null) {
                        report.append(id).append(": none within 40 regions; ");
                        continue;
                    }
                    ScatteredStructure s = ScatteredStructure.of(world, set.kind);
                    DataStructures.Start start = s instanceof DataStructures.Generator
                            ? ((DataStructures.Generator) s).startAt(world, f.pos.getX() >> 4, f.pos.getZ() >> 4) : null;
                    List<StructureComponent> pieces = start == null ? null : start.pieces();
                    report.append(id).append(" at ").append(f.pos.getX()).append(',').append(f.pos.getZ()).append(": ")
                            .append(pieces == null ? "no start" : pieces.size() + " pieces").append("; ");
                    if (pieces != null && !pieces.isEmpty()) {
                        laid++;
                    } else {
                        failed++;
                    }
                }
            }
            BackportCore.LOGGER.info("Real packs laid out: {}", report);
            check("real packs: every structure found lays out", failed == 0 && laid > 0, report);
        });
    }
}
