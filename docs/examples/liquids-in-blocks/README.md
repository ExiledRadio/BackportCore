# Lava and other liquids in blocks

An empty cauldron holds lava and keeps it in. Oak and birch fences take water but no lava. Liquids run through an iron trapdoor up and down only.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/liquids-in-blocks.zip)

## You need

Backport Core 1.9.6. Not with Fluidlogged API, which has its own settings.

## Install

1. Copy the `config` folder into your game folder (the one with `mods` in it).
2. In Core's settings, under Waterlogging, set Liquids in Blocks to All (in `config/backportcore.cfg`: `S:liquids=ALL`).

On a server and in single player alike: the server's settings count, and players need the same `config` folder to see it right.

## See that it works

Use a lava bucket on an empty cauldron: the lava sits in it, glows, and does not run out. An empty bucket takes it back. Use the lava bucket on
an oak fence: the lava goes beside it. On a stone slab it goes in, and runs out of it.

## Make it your own

The rules are in `config/.../MyLiquids/data/my_liquids/backportcore/liquid_blocks/my_rules.json`. Other mods' blocks and liquids work too, by their
id. `/backportcore water rules` tells what the block you stand in can hold. After a change, `/reload` is enough.

To let liquids run through fences and slabs by themselves, turn on Flowing Liquids in Blocks in the same settings.

## Different from newer Minecraft

- In newer Minecraft blocks hold water only. [All settings and keys](../../WATERLOGGING.md).

---
Tested on Backport Core 1.9.6. [All examples](../README.md)
