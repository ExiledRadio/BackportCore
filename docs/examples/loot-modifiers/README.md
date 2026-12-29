# Small changes to loot

Adds to loot without replacing it, so it works together with other mods and packs.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/loot-modifiers.zip)

## You need

Backport Core 1.9.2.

## Install

Copy the `config` folder into your game folder (the one with `mods` in it).

On a server, only the server needs it.

## See that it works

- Skeletons drop three times the arrows.
- Creepers you kill drop 1 or 2 TNT half the time.
- Dirt gives 2 clay balls.
- Every vanilla loot chest has a golden apple.

## Make it your own

The files are in `config/.../MyModifiers/data/mymodifiers/loot_modifiers/`, one change each.

| `type` | What it does |
|---|---|
| `backportcore:add_item` | Adds an item: `item`, `count`, `chance`. |
| `backportcore:multiply_count` | Multiplies how many: `match`, `factor`. |
| `backportcore:replace_item` | Swaps an item: `match`, `with`. |
| `backportcore:add_table` | Rolls another loot table too: `table`, `rolls`. |

`table_id` says which loot to change: `minecraft:entities/<mob>`, `minecraft:blocks/<block>` or `minecraft:chests/*`.

After you change a file, restart the game. A resource pack (pictures, sounds, names) only needs F3 + T.

## Different from newer Minecraft

- Newer Minecraft has no loot modifiers. These are Core's, close to those of Forge and NeoForge, and need no list file.

---
Tested on Backport Core 1.9.2. [All examples](../README.md)
