# CraftTweaker scripts

One small script per system: stonecutter, smoker, blast furnace, campfire, fletching table, composter, smithing table, trades, loom,
water colors, copper waxing, armor trims and piglin bartering.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/crafttweaker.zip)

## You need

Backport Core 1.9.2 and [CraftTweaker](https://www.curseforge.com/minecraft/mc-mods/crafttweaker) 4.1. Each script only runs when the
backport it is for is installed. `piglin_bartering.zs` also needs
[LootTweaker](https://www.curseforge.com/minecraft/mc-mods/loottweaker).

## Install

Copy the `scripts` folder into your game folder (the one with `mods` in it). Keep only the files you want. On a server, the server and
every player need the same scripts.

## See that it works

- `crafttweaker.log` in the game folder has no lines with `ERROR`.
- `/backporttweaks` lists the systems. `/backporttweaks stonecutter minecraft:gravel` shows sand.
- `/backporttweaks villagertrades minecraft:farmer/farmer 1` shows a diamond for 5 emeralds.

## Make it your own

| File | What it changes |
|---|---|
| `stations.zs` | Stonecutter, smoker, blast furnace, campfire, fletching table, composter |
| `smithing.zs` | Smithing table upgrades |
| `trades.zs` | Villagers and the wandering trader |
| `loom.zs` | Banner patterns in the loom |
| `water_colors.zs` | Water and underwater fog, per biome |
| `copper_and_raw_ores.zs` | What waxes copper, raw ores in other mods' machines |
| `armor_trims.zs` | Trim materials and patterns |
| `piglin_bartering.zs` | What piglins give for gold |

Every handler has `add`, `remove` and `removeAll`. To see an item's name, hold it and run `/ct hand`. Restart the game after a change.
[The full list, with all parameters](../../CRAFTTWEAKER.md).

---
Tested on Backport Core 1.9.2 with every backport installed, CraftTweaker 4.1.20.704 and LootTweaker 0.3.1. Not tried by hand: the fletching table and water
colors. [All examples](../README.md)
