# Advancements

A tab of four advancements with rewards: experience, loot, and a function that gives a drink.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/advancements.zip)

## You need

Backport Core 1.9.2.

## Install

Copy the `config` folder into your game folder (the one with `mods` in it).

On a server, only the server needs it.

## See that it works

- Open advancements (L): there is a tab named My Pack.
- Have 16 bread at once to get Baker.
- `/advancement grant @p only myadvancements:snow_day` shows the hidden one with its function.

## Make it your own

The files are in `config/.../MyAdvancements/data/myadvancements/advancement/`. `parent` says what it hangs from, `display` how it
looks, `criteria` what the player must do, `rewards` what they get. With several criteria all are needed.

After you change a file, restart the game. A resource pack (pictures, sounds, names) only needs F3 + T.

## Different from newer Minecraft

- A trigger for something 1.12.2 doesn't have never happens, but the pack still loads.
- Biomes use today's names (`minecraft:snowy_plains`, not `ice_flats`).

---
Tested on Backport Core 1.9.5. [All examples](../README.md)
