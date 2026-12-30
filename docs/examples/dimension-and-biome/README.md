# A dimension, a biome and a world type

A purple meadow biome with gold rocks, pumpkin fields and extra emeralds. You can visit it as its own dimension, or make a whole
world of it.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/dimension-and-biome.zip)

## You need

Backport Core 1.9.2.

## Install

Copy the `config` and `resourcepacks` folders into your game folder (the one with `mods` in it).
Then start the game, open Options > Resource Packs and turn on **MyWorlds**.

On a server, the `config` folder goes in the server's folder. Players still need the resource pack.

## See that it works

- `/modern execute in myworlds:meadow run tp @s 0 120 0` takes you to the dimension.
- Create New World > World > World Type: Plum Meadow. (With the look of 1.19.3 or older: More World Options > World Type.)

## Make it your own

| File in `config/.../MyWorlds/data/myworlds/` | What it is |
|---|---|
| `dimension/meadow.json` | The dimension. |
| `worldgen/biome/plum_meadow.json` | The biome: colors, mobs (`spawners`), what grows (`features`, 11 steps in order). |
| `worldgen/configured_feature/*.json` | What is placed: a rock, a field, an ore vein. |
| `worldgen/placed_feature/*.json` | Where and how often. |
| `worldgen/world_preset/meadow.json` | The world type. |

Colors are whole numbers: `11520255` is `#AFC8FF`. Any color picker with a "decimal" value works.

After you change a file, restart the game. A resource pack (pictures, sounds, names) only needs F3 + T.

## Different from newer Minecraft

- Only new chunks change.
- Hills and seas are the normal overworld's. 1.12.2 starts players some blocks off the start point, so near a shore that can be in
  the water.
- `minecraft/tags/worldgen/world_preset/normal.json` puts the world type in the list, as today.

---
Tested on Backport Core 1.9.5. [All examples](../README.md)
