# Functions: commands in a file

A starter kit, a jump boost, a countdown, and a macro. All in today's command syntax.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/functions.zip)

## You need

Backport Core 1.9.2.

## Install

Copy the `config` folder into your game folder (the one with `mods` in it).

On a server, only the server needs it.

## See that it works

- `/reload` shows green text: "My Functions loaded". The same function runs when the world opens, before anybody has joined to read it.
- `/trigger myf.kit` gives the kit, once per player.
- Jump ten times for a short speed boost.
- `/function myfunctions:countdown`
- `/function myfunctions:ring {block:"minecraft:gold_block",mob:"minecraft:pig"}`

## Make it your own

| File in `config/.../MyFunctions/data/` | What it does |
|---|---|
| `minecraft/tags/function/load.json` | Functions to run when the world opens. |
| `minecraft/tags/function/tick.json` | Functions to run 20 times a second. Keep them short. |
| `myfunctions/function/*.mcfunction` | The functions, one command per line, without the `/`. |

`/reload` reads changed functions without a restart.

After you change a file, restart the game. A resource pack (pictures, sounds, names) only needs F3 + T.

## Different from newer Minecraft

- In chat, 1.12.2's own syntax still counts. `/modern <command>` runs one line in today's syntax, handy for trying a line.
- [Which commands work](../../DATA_PACKS.md).

---
Tested on Backport Core 1.9.5. [All examples](../README.md)
