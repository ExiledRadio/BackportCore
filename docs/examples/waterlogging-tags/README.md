# Which blocks hold water

Levers and stone buttons hold water. Spruce stairs no longer do.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/waterlogging-tags.zip)

## You need

Backport Core 1.9.2.

## Install

Copy the `config` folder into your game folder (the one with `mods` in it).

On a server, only the server needs it.

## See that it works

Sneak and use a water bucket on a lever: the lever sits in the water. Do the same on spruce stairs: the water goes beside them.

## Make it your own

Two lists of blocks in `config/.../MyWater/data/backportcore/tags/block/`: `waterloggable.json` and
`never_waterloggable.json`. Other mods' blocks work too, by their id.

After you change a file, restart the game. A resource pack (pictures, sounds, names) only needs F3 + T.

## Different from newer Minecraft

- These two tags are Core's own. In newer Minecraft each block decides in code. [More about waterlogging](../../WATERLOGGING.md).

---
Tested on Backport Core 1.9.2. [All examples](../README.md)
