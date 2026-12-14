package com.exiledradio.backportcore.worldgen.pack.feature;

import com.exiledradio.backportcore.worldgen.pack.block.Dir;
import com.exiledradio.backportcore.worldgen.pack.block.State;
import com.exiledradio.backportcore.worldgen.pack.block.Pos;
import com.exiledradio.backportcore.worldgen.pack.noise.Rng;

/** Stone bricks of an old ruin: some crack, some grow moss, some are worn down to stairs. */
final class Aging extends Processor {
    private static final State CRACKED = State.of("minecraft:cracked_stone_bricks");
    private static final State MOSSY = State.of("minecraft:mossy_stone_bricks");
    private static final State STAIRS = State.of("minecraft:stone_brick_stairs");
    private static final State MOSSY_STAIRS = State.of("minecraft:mossy_stone_brick_stairs");
    private static final State MOSSY_SLAB = State.of("minecraft:mossy_stone_brick_slab");
    private static final State MOSSY_WALL = State.of("minecraft:mossy_stone_brick_wall");
    private static final State STONE_SLAB = State.of("minecraft:stone_slab");
    private static final State BRICK_SLAB = State.of("minecraft:stone_brick_slab");
    private static final State CRYING = State.of("minecraft:crying_obsidian");

    private final float moss;

    Aging(float moss) {
        this.moss = moss;
    }

    @Override
    Template.Block block(Region r, Placing how, Pos reference, Pos inTemplate, Template.Block b) {
        Rng random = how.random(b.pos);
        State s = b.state;
        if (s.is("minecraft:stone_bricks") || s.is("minecraft:stone") || s.is("minecraft:chiseled_stone_bricks")) {
            if (random.nextFloat() >= 0.5F) {
                return b;
            }
            State stairs = turned(STAIRS, random);
            State mossy = turned(MOSSY_STAIRS, random);
            return b.with(this.pick(random, CRACKED, stairs, MOSSY, mossy));
        }
        if (r.in(s, "stairs")) {
            return random.nextFloat() >= 0.5F ? b : b.with(this.pick(random, STONE_SLAB, BRICK_SLAB, MOSSY_STAIRS.like(s), MOSSY_SLAB));
        }
        if (r.in(s, "slabs") || r.in(s, "walls")) {
            return random.nextFloat() < this.moss ? b.with((r.in(s, "slabs") ? MOSSY_SLAB : MOSSY_WALL).like(s)) : b;
        }
        return s.is("minecraft:obsidian") && random.nextFloat() < 0.15F ? b.with(CRYING) : b;
    }

    private static State turned(State stairs, Rng random) {
        State s = stairs.with("facing", Dir.name(Dir.randomAround(random)));
        return s.with("half", random.nextInt(2) == 0 ? "top" : "bottom");
    }

    private State pick(Rng random, State a, State b, State mossyA, State mossyB) {
        boolean mossy = random.nextFloat() < this.moss;
        return random.nextInt(2) == 0 ? mossy ? mossyA : a : mossy ? mossyB : b;
    }
}
