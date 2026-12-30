# Waterlogging in Backport Core

**Examples:** [waterlogging-tags](examples/waterlogging-tags/), [liquids-in-blocks](examples/liquids-in-blocks/) (no code), [example-mod](examples/example-mod/) (Java).

Backport Core 1.7.0 has 1.13's waterlogging built in: a block can hold a water source, water flows out of it, and
buckets, dispensers, pistons, sponges, glass bottles, lily pads and mob pathfinding treat it as current Java does.
It works in every world and at every height (y -64 to 319 in Caves & Cliffs Backport's extended worlds).

From 1.9.6 blocks can hold **lava and other mods' liquids** too, and liquids can **run through blocks** at their own level. Both are off at first,
since current Java has neither: see [Lava, other liquids and flowing](#lava-other-liquids-and-flowing).

[Fluidlogged API](https://www.curseforge.com/minecraft/mc-mods/fluidlogged-api) is **optional**. When it is
installed, it does the waterlogging and Core's own system stays off.

## Quick start

- **Players:** nothing to do. Install Backport Core and the backports you want. Fluidlogged API is not needed.
- **Pack makers:** to add or remove blocks, use the block tags below. If you are dropping Fluidlogged API from a pack, run
  `/backportcore water import` once to move its whitelist and blacklist across.
- **Mod authors:** call `Waterlogging` (see [API.md](API.md#waterlogging-waterlogwaterloggable-waterlogwaterlogging)).
  It works the same with either system.

## Trapdoors

As current Java, a trapdoor holds water open or closed, and water crosses every face except the one its plate covers.
Closed on the floor, that's the bottom face: water flows out sideways but not down, and water above can't get in.
Closed at the top of a block, it's the top face. Open, it's the side the trapdoor lies against.

## Settings (`config/backportcore.cfg`, waterlogging)

| Setting | Default | What it does |
|---|---|---|
| `builtIn` | true | Core's own waterlogging when Fluidlogged API is absent. Off: blocks hold no water without Fluidlogged API (as before 1.7.0). Restart to apply. On a server the server's value decides: with it off there, clients draw no kept water; with it on there, a client needs it on too to see the water (its log says so). Stays off beside Update Aquatic Backport older than 1.5.0, which would crash with it (the log says so). |
| `vanillaBlocks` | VANILLA | VANILLA: stairs, slabs, fences, walls, panes, trapdoors, signs, chests, ladders, rails and leaves hold water. Doors, buttons and the rest stay dry. SNEAK: sneak to keep water in those dry blocks. ALWAYS: they hold water too. |
| `liquids` | WATER | WATER: blocks hold water sources, as in current Java. ALL: lava and every other mod's liquid too. |
| `flowingLiquids` | false | Liquids run into blocks that can hold them, through their open sides, and stand there at their own level. |
| `bucketUse` | ALWAYS | When a bucket fills or empties the block you point at: ALWAYS, NOT_SNEAKING or SNEAKING. Otherwise it pours beside the block. |
| `lavaBurnsBlocks` | true | Wood and other blocks that burn are eaten away in time by lava they hold (game rule `doFireTick`). |
| `mixThroughClosedSides` | true | Lava hardens beside a block that holds water, also through a closed side, as in current Java. Off: only where they can touch. |
| `otherModsBlocks` | true | About 140 mods' pipes, machines, lamps and slabs hold liquids, from a list made by Fluidlogged API's community. A server and its players need the same choice. |

All but `builtIn` apply at once. On a server, the server's `liquids`, `flowingLiquids` and `bucketUse` count for everyone on it.

## Lava, other liquids and flowing

Set `liquids` to ALL, and a slab, fence, pipe or any other block that holds water holds lava and other mods' liquids the same way:

- a bucket of it fills the block and an empty bucket takes it back, dispensers and other mods' pumps and tanks too;
- a block placed into a source keeps it, a broken one leaves it behind, and a piston carries it along;
- it runs out of the block's open sides, as that liquid runs anywhere else;
- lava in a block glows, burns who stands in it, sets fire to things around it, and eats away blocks that burn. Water that reaches it cools it
  away with a hiss, and the block stays;
- what another mod's liquid does to those who touch it, it does in a block too, and its redstone power comes out.

Set `flowingLiquids` too, and liquids no longer stop at a fence: they run into it, stand in it at their level and run on behind it, water as well.

Kelp, seagrass, coral and plants take water only. Water still boils away in the Nether, lava does not. Structure blocks and `/clone` copy the liquids.

Setting `liquids` back to WATER loses nothing: the other liquids stay in the save, unused, until it is ALL again.

## Choosing blocks: tags

Put these files in a mod jar or a drop-in pack under `config/backportcore/structures/<pack>/`:

```json
// data/backportcore/tags/block/waterloggable.json: these blocks hold water
{ "replace": false, "values": ["mymod:lantern", "#mymod:pipes", "othermod:lever[facing=north]"] }
```

```json
// data/backportcore/tags/block/never_waterloggable.json: these never do, whatever else says so
{ "replace": false, "values": ["minecraft:spruce_stairs"] }
```

A block's own `Waterloggable` answer wins over both. Tags reload with `/reload`. With Fluidlogged API installed, its
config decides instead.

## Choosing blocks and liquids: rules

For more than yes or no, a pack or mod has rules in `data/<namespace>/backportcore/liquid_blocks/<any name>.json`. A file holds one rule or a list:

```json
[
  { "blocks": ["mymod:pipe", "#mymod:frames"], "open_sides": ["up", "down"] },
  { "blocks": ["minecraft:cauldron"], "states": { "level": [0] }, "liquids": ["minecraft:lava"], "open_sides": false },
  { "blocks": ["minecraft:oak_fence"], "liquids": ["minecraft:lava"], "allow": false }
]
```

| Key | What it says |
|---|---|
| `blocks` | Block ids, 1.12.2's or today's (`minecraft:oak_fence`), and tags with `#`. |
| `classes` | Java classes: every block of that class. |
| `states` | Only these states: a property and the values that fit. |
| `liquids` | Only these liquids: `minecraft:water`, `minecraft:lava`, `anymod:oil` for the fluid called `oil`, or a fluid tag with `#`. Without it: all. |
| `allow` | `false`: these do not hold it. Without it: they do. |
| `open_sides` | The sides a liquid runs through: `true` for all, `false` for none, or a list. Without it: by the block's shape. |

The last rule that fits counts. Packs' rules come after Core's list for other mods' blocks, and a block's own `Waterloggable` answer and the
two tags above come before every rule. `/reload` reads them again. A rule for lava does nothing while `liquids` is WATER.

## Commands (operators)

| Command | What it does |
|---|---|
| `/backportcore water [x y z]` | Shows which system is running, plus the block and the water at a position. |
| `/backportcore water set x y z true\|false\|<liquid> [level]` | Gives a block water or another liquid (`lava`, `oil`), or takes it out (`false`). |
| `/backportcore water rules [x y z]` | How many rules are loaded, which liquids the block there can hold, and through which sides they run. |
| `/backportcore water count [radius]` | Counts the blocks keeping water and other liquids in loaded chunks (Core's system only). |
| `/backportcore water dump [x y z]` | Lists every waterlogged position in that chunk. |
| `/backportcore water import [file]` | Moves a Fluidlogged API whitelist (default `config/fluidlogged_api/whitelist.jsonc`), and the `blacklist.jsonc` beside it, into a tag and rules in `config/backportcore/structures/fluidlogged_import/`, with their fluids and `canFluidFlow`. It lists what it can't move: unknown classes and `boxes`. Delete that folder to undo. |

With F3 open, the debug screen shows whether the targeted block holds water.

## Living with Fluidlogged API

- Both systems save water the same way, under the chunk key `fluidlogged_api:fluid_states`, version 2. Water outside
  y 0-255 goes in `backportcore:extended`. A world keeps its water when you add or remove Fluidlogged API.
- Lava, modded fluids and flowing water saved by Fluidlogged API stay in the blocks when the settings above allow them. Otherwise Core
  leaves them in the save untouched, and they come back with Fluidlogged API or the setting.
- Never both at once: if Fluidlogged API is present, Core's patches are skipped (the log names each one).

## For mod authors

```java
// works with either system, and does nothing harmful with neither
if (Waterlogging.isAvailable() && Waterlogging.canHoldWater(state, world, pos)) {
    Waterlogging.placeWithWater(world, pos, state, 3);
}

// stop buckets and dispensers filling your pipes (Core's own system)
@SubscribeEvent
public void dryPipes(WaterloggingEvent.Fill event) {
    if (event.getState().getBlock() == MyBlocks.PIPE) event.setCanceled(true);
}
```

- `Waterlogging.getLiquid`, `canHoldLiquid` and `setLiquid` (1.9.6) are the same for every liquid, given as a block state such as
  `Blocks.LAVA.getDefaultState()`. `WaterloggingEvent.getLiquid()` says which one comes or goes.
- A block can implement `Waterloggable` to decide for itself, and `canHoldLiquid` for liquids other than water. Its `Need` is OPTIONAL, or REQUIRED for kelp-like blocks
  that break without water.
- Modern structure files (`.nbt`) with `waterlogged=true` keep their water when placed through Core.
- If you only need the API to compile, use `compileOnly 'com.exiledradio:backportcore-api:1.7.0'` (see API.md).

## How it works inside

`waterlog/Waterlogging` is what everyone calls. Behind it is one of three: Fluidlogged API (`waterlog/fluidlogged`), Core's own
(`waterlog/builtin`), or nothing when `builtIn` is off.

Core's own keeps a bit for each position beside the blocks of a chunk (`ChunkWater`) and never changes the block itself. Patches P106 to P118
([PATCHES.md](PATCHES.md#water-and-waterlogging)) make the game's own water code see still water in those places, so vanilla's flow, swimming and
drawing do the rest. The server tells clients about each change (`WaterNetwork`). Self-tests: `builtinwater` and `builtinwaterreload`, with
`-PnoFluidlogged`.

Other liquids, and water at any level, are kept as a block state beside the block. Such a liquid runs its own block's code from there
(`LiquidFlow`, patches P474 to P484), so lava creeps and another mod's liquid spreads as it does anywhere else. Self-test: `liquids`.

The list of other mods' blocks is made by `tools/liquidblocks/build.py` from
[Fluidlogged-API-Configs](https://github.com/jbredwards/Fluidlogged-API-Configs), which its authors gave to the public domain. Thanks to them.

## FAQ

**Do I need Fluidlogged API?** No. Core has lava, other mods' liquids, flowing liquids and the list of other mods' blocks too. It still works if you
want it, for example for its patches to single mods.

**Can lava go in blocks?** Yes: set `liquids` to ALL. Without that, blocks hold water only, as in current Java.

**My world used Fluidlogged API. Will removing it lose water?** No. The water is read from the same save data. Lava
and modded fluids are there with `liquids` ALL, and flowing ones with `flowingLiquids` too.

**A modded block should hold water but doesn't.** Add it to `backportcore:waterloggable`, or use `/backportcore water import`
if your pack had it in Fluidlogged API's whitelist.

**Do sponges fire `WaterloggingEvent`?** Yes: `Drain` with cause `SPONGE`. Cancelled, the sponge leaves that block alone.

**Shaders and OptiFine?** Water inside a block renders as water, with the water block id, with and without Fluidlogged API.

**Performance?** Measured in the self-test benchmark: about 3-7 ns more per water lookup, 512 bytes per chunk
section that holds water, a 10-byte packet per change, and 0.31 ms per 1,000 water ticks.
