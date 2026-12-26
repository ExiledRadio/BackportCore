# Loot tables

Zombies and gravel drop other things, and a new chest table called `myloot:chests/treasure`.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/loot-tables.zip)

## You need

Backport Core 1.9.2.

## Install

Copy the `config` folder into your game folder (the one with `mods` in it).

On a server, only the server needs it.

## See that it works

- Gravel always gives 2 flint. With Silk Touch it gives gravel.
- Zombies give up to 2 rotten flesh, and an emerald one time in four when a player kills them.
- `/setblock ~ ~1 ~ chest 0 replace {LootTable:"myloot:chests/treasure"}` puts a treasure chest above you. At night it
  has an ender pearl too.

## Make it your own

| File in `config/.../MyLoot/data/` | What it is |
|---|---|
| `minecraft/loot_table/entities/zombie.json` | A mob's drops. |
| `minecraft/loot_table/blocks/gravel.json` | A block's drops. |
| `myloot/loot_table/chests/treasure.json` | A new table, for your own chests and structures. |
| `myloot/item_modifier/guard_gear.json` | Changes to an item that several tables can share. |
| `myloot/predicate/at_night.json` | A condition that several tables can share. |

After you change a file, restart the game. A resource pack (pictures, sounds, names) only needs F3 + T.

## Different from newer Minecraft

- A file with a vanilla name replaces the whole table. To only add something, use [loot modifiers](../loot-modifiers/).
- 1.12.2 has no block tables of its own. Core uses yours in place of the block's normal drops.

---
Tested on Backport Core 1.9.2. [All examples](../README.md)
