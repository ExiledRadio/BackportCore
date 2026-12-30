# Villager trades

New farmers sell golden carrots and buy flint, on top of what they had.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/villager-trades.zip)

## You need

Backport Core 1.9.2. Village & Pillage Backport.

## Install

Copy the `config` folder into your game folder (the one with `mods` in it).

On a server, only the server needs it.

## See that it works

Put down a composter and `/summon villager` next to it. After some seconds the villager is a farmer. This pack lets a level 1 farmer offer
4 trades, picked at random, so look at a few.

## Make it your own

| File in `config/.../MyTrades/data/` | What it is |
|---|---|
| `mytrades/villager_trade/farmer/*.json` | One trade each: `wants`, `gives`, `max_uses`, `xp`. |
| `minecraft/tags/villager_trade/farmer/level_1.json` | Adds them to the farmer's level 1. |
| `minecraft/trade_set/farmer/level_1.json` | How many trades that level offers (`amount`). Delete this file to keep 2. |

For another villager, use its name (`librarian`, `mason`, ...) and a level from 1 to 5.

After you change a file, restart the game. A resource pack (pictures, sounds, names) only needs F3 + T.

## Different from newer Minecraft

- These files are new in Minecraft 26.1. Older data packs have no way to change trades.
- Villagers you met before keep their trades.

---
Tested on Backport Core 1.9.5 with Village & Pillage Backport 2.11.2. [All examples](../README.md)
