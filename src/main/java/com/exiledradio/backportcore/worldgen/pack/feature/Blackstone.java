package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import java.util.HashMap;
import java.util.Map;

/** Makes a ruin of stone one of blackstone, for the nether. */
final class Blackstone extends Processor {
    private static final Map<String, State> TO = new HashMap<String, State>();

    static {
        put("blackstone", "cobblestone", "mossy_cobblestone");
        put("polished_blackstone", "stone");
        put("polished_blackstone_bricks", "stone_bricks", "mossy_stone_bricks");
        put("blackstone_stairs", "cobblestone_stairs", "mossy_cobblestone_stairs");
        put("polished_blackstone_stairs", "stone_stairs");
        put("polished_blackstone_brick_stairs", "stone_brick_stairs", "mossy_stone_brick_stairs");
        put("blackstone_slab", "cobblestone_slab", "mossy_cobblestone_slab");
        put("polished_blackstone_slab", "smooth_stone_slab", "stone_slab");
        put("polished_blackstone_brick_slab", "stone_brick_slab", "mossy_stone_brick_slab");
        put("polished_blackstone_brick_wall", "stone_brick_wall", "mossy_stone_brick_wall");
        put("blackstone_wall", "cobblestone_wall", "mossy_cobblestone_wall");
        put("chiseled_polished_blackstone", "chiseled_stone_bricks");
        put("cracked_polished_blackstone_bricks", "cracked_stone_bricks");
        put("iron_chain", "iron_bars");
    }

    private static void put(String to, String... from) {
        for (String block : from) {
            TO.put("minecraft:" + block, State.of("minecraft:" + to));
        }
    }

    @Override
    Template.Block block(Region r, Placing how, Pos reference, Pos inTemplate, Template.Block b) {
        State to = TO.get(b.state.block);
        if (to == null) {
            return b;
        }
        // Only these three come along; the corners of stairs and the sides of walls are found anew.
        for (String name : new String[] {"facing", "half", "type"}) {
            if (b.state.has(name)) {
                to = to.with(name, b.state.get(name));
            }
        }
        return b.with(to);
    }
}
