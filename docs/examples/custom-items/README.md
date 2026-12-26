# Items with their own name, picture and powers

A Ruby Blade (a strong sword that never breaks) and a Paper Crown you can wear. Each is a normal item, changed by its
recipe. No mod needed.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/custom-items.zip)

## You need

Backport Core 1.9.2.

## Install

Copy the `config` and `resourcepacks` folders into your game folder (the one with `mods` in it).
Then start the game, open Options > Resource Packs and turn on **MyItems**.

On a server, the `config` folder goes in the server's folder. Players still need the resource pack.

## See that it works

- Ruby Blade: two redstone blocks over a stick, in one column.
- Paper Crown: gold nugget, nothing, gold nugget over three paper. Put it in the helmet slot.

## Make it your own

| File | What to change |
|---|---|
| `config/.../data/myitems/recipe/*.json` | Under `components`: name, lore, damage, speed, what slot it is worn in. `id` is the item it is made from. |
| `resourcepacks/MyItems/assets/myitems/textures/item/*.png` | The pictures, 16 x 16. |
| `.../models/item/*.json` | How it is held or worn. |
| `.../items/*.json` | Links the name in `minecraft:item_model` to the model. |

After you change a file, restart the game. A resource pack (pictures, sounds, names) only needs F3 + T.

## Different from newer Minecraft

- It is still a diamond sword or a sheet of paper to other mods: recipes that take paper take the crown.
- 1.12.2 needs no new item for this, but it can't make a whole new item from a pack. For that you need a mod: see the
  [example mod](../example-mod/).

---
Tested on Backport Core 1.9.2. [All examples](../README.md)
