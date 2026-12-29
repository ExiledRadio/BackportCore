# An armor trim

A pattern (stripes) and a material (green slime) for the smithing table.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/armor-trim.zip)

## You need

Backport Core 1.9.2. Trails & Tales Backport.

## Install

Copy the `config` and `resourcepacks` folders into your game folder (the one with `mods` in it).
Then start the game, open Options > Resource Packs and turn on **MyTrims**.

On a server, the `config` folder goes in the server's folder. Players still need the resource pack.

## See that it works

At a smithing table: paper, any armor piece, and a slimeball. `/backporttweaks armortrims` lists `mytrims:stripes` and `mytrims:slime`.

## Make it your own

| File | What it is |
|---|---|
| `config/.../data/mytrims/trim_pattern/stripes.json` | The pattern: its picture, the item used as template, its name. |
| `config/.../data/mytrims/trim_material/slime.json` | The material: its colors, its item, its name. |
| `resourcepacks/MyTrims/assets/mytrims/textures/trims/models/armor/stripes.png` | Helmet, chestplate and boots, 64 x 32. |
| `.../models/armor/stripes_leggings.png` | Leggings, 64 x 32. |
| `.../color_palettes/slime.png` | 8 x 1 pixels: the lightest color on the left, the darkest on the right. |

Draw the pattern with only these grays on a see-through background. Each becomes one color of the palette, in this order:
`#E0E0E0` `#C0C0C0` `#A0A0A0` `#808080` `#606060` `#404040` `#202020` `#000000`

This map shows which part of the picture goes on which part of the armor:

![Which part of the picture goes on which part of the armor](armor-map.png)

After you change a file, restart the game. A resource pack (pictures, sounds, names) only needs F3 + T.

## Different from newer Minecraft

- No atlas file and no smithing recipe are needed.
- The template must be an item that exists and isn't another pattern's template.

---
Tested on Backport Core 1.9.5 with Trails & Tales Backport 1.3.1. [All examples](../README.md)
