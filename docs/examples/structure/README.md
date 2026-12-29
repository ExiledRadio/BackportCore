# A structure that generates by itself

One small house, about one every 12 by 12 chunks. Put your own build in its place.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/structure.zip)

## You need

Backport Core 1.9.2.

## Install

Copy the `config` folder into your game folder (the one with `mods` in it).

On a server, only the server needs it.

## See that it works

Make a new world (not superflat), then:
```
/locate structure mypack:my_house
/place structure mypack:my_house
```
`/place` puts one where you stand. Before Core 1.9.5 you must stand in one of its biomes, or it says "Failed to place structure".

## Make it your own

1. Build it, at most 32 x 32 x 32 blocks. A bigger one is cut with no message: use the [jigsaw example](../jigsaw-structure/).
2. `/give @p structure_block`, set it to Save, type a name in lower case, set the size, press SAVE.
3. Your file is `saves/<world>/generated/minecraft/structure/<name>.nbt`.
4. Put it over `config/.../mypack/data/mypack/structure/my_house.nbt`.

| Value | File in `worldgen/` | What it does |
|---|---|---|
| `spacing` | `structure_set/my_house.json` | How far apart, in chunks. 12 is common, 24 uncommon, 48 rare. |
| `separation` | same | The least distance between two. Must be smaller than `spacing`. |
| `salt` | same | Any number. Give each structure its own, or they all land in the same chunks. |
| `biomes` | `structure/my_house.json` | A list of today's biome names, or one tag: `"#minecraft:is_overworld"`. |
| `start_height` | same | `"absolute": 0` puts the lowest layer in the ground in place of the grass, 1 on top of it. Deeper: `"above_bottom": -3`. |
| `element_type` | `template_pool/my_house.json` | `single_pool_element`: air in your build clears the ground. `legacy_single_pool_element`: the ground stays, inside rooms too. |

Structure void blocks (id 217) always keep what is there. With WorldEdit: select the whole build and `//replace air 217`, then select only
the inside and `//replace 217 air`, then save.

To rename it, change `mypack` and `my_house` in the folder names, the file names and inside the three json files. Lower case only.

After you change a file, restart the game. A resource pack (pictures, sounds, names) only needs F3 + T.

## Different from newer Minecraft

- Superflat worlds never generate it.
- On Core 1.9.2 a negative `"absolute"` start height puts the build high in the air. Use `above_bottom`.

---
Tested on Backport Core 1.9.2. [All examples](../README.md)
