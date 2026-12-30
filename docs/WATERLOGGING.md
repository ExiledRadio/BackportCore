# Waterlogging in Backport Core

**Examples:** [waterlogging-tags](examples/waterlogging-tags/) (no code), [example-mod](examples/example-mod/) (Java).

Backport Core 1.7.0 has 1.13's waterlogging built in: a block can hold a water source, water flows out of it, and
buckets, dispensers, pistons, sponges, glass bottles, lily pads and mob pathfinding treat it as current Java does.
It works in every world and at every height (y -64 to 319 in Caves & Cliffs Backport's extended worlds).

[Fluidlogged API](https://www.curseforge.com/minecraft/mc-mods/fluidlogged-api) is **optional**. When it is
installed, it does the waterlogging and Core's own system stays off.

## Quick start

- **Players:** nothing to do. Install Backport Core and the backports you want. Fluidlogged API is not needed.
- **Pack makers:** to add or remove blocks, use the block tags below. If you are dropping Fluidlogged API from a pack, run
  `/backportcore water import` once to move its whitelist across.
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

## Commands (operators)

| Command | What it does |
|---|---|
| `/backportcore water [x y z]` | Shows which system is running, plus the block and the water at a position. |
| `/backportcore water set x y z true\|false` | Adds or removes a block's water. |
| `/backportcore water count [radius]` | Counts the blocks keeping water in loaded chunks (Core's system only). |
| `/backportcore water dump [x y z]` | Lists every waterlogged position in that chunk. |
| `/backportcore water import [file]` | Moves a Fluidlogged API whitelist (default `config/fluidlogged_api/whitelist.jsonc`) into the `backportcore:waterloggable` tag, in `config/backportcore/structures/fluidlogged_import/`. It lists anything it can't move: other fluids, unknown classes, `canFluidFlow`, `boxes`. Delete that folder to undo. |

With F3 open, the debug screen shows whether the targeted block holds water.

## Living with Fluidlogged API

- Both systems save water the same way, under the chunk key `fluidlogged_api:fluid_states`, version 2. Water outside
  y 0-255 goes in `backportcore:extended`. A world keeps its water when you add or remove Fluidlogged API.
- Core keeps other fluids saved by Fluidlogged API (lava, modded fluids) untouched. It doesn't use them, and they come
  back when Fluidlogged API is installed again.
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

- A block can implement `Waterloggable` to decide for itself. Its `Need` is OPTIONAL, or REQUIRED for kelp-like blocks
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

## FAQ

**Do I need Fluidlogged API?** No. It still works if you want it, for example for lava logging or its own compatibility list.

**My world used Fluidlogged API. Will removing it lose water?** No. The water is read from the same save data. Lava
and modded fluids sit unused until Fluidlogged API is back.

**A modded block should hold water but doesn't.** Add it to `backportcore:waterloggable`, or use `/backportcore water import`
if your pack had it in Fluidlogged API's whitelist.

**Do sponges fire `WaterloggingEvent`?** Yes: `Drain` with cause `SPONGE`. Cancelled, the sponge leaves that block alone.

**Shaders and OptiFine?** Water inside a block renders as water, with the water block id, with and without Fluidlogged API.

**Performance?** Measured in the self-test benchmark: about 3-7 ns more per water lookup, 512 bytes per chunk
section that holds water, a 10-byte packet per change, and 0.31 ms per 1,000 water ticks.
