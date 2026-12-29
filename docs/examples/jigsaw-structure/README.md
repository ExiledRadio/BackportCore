# A structure of several pieces

A hall with two rooms joined on by jigsaw blocks. For big builds, and for ones that come out different each time.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/jigsaw-structure.zip)

## You need

Backport Core 1.9.2.

## Install

Copy the `config` folder into your game folder (the one with `mods` in it).

On a server, only the server needs it.

## See that it works

Make a new world (not superflat), then:
```
/locate structure myjigsaw:my_hall
/place structure myjigsaw:my_hall
```
Before Core 1.9.5, `/place` only works while you stand in one of its biomes.

## Make it your own

Look at the [simple structure](../structure/) first: spacing, biomes and heights are the same.

How the pieces join: a jigsaw block sits at the edge of each piece, facing out.

| Block | Target Pool | Name | Target Name | Turns into |
|---|---|---|---|---|
| In `hall.nbt` | `myjigsaw:rooms` | `myjigsaw:hall_out` | `myjigsaw:room_in` | `minecraft:cobblestone` |
| In `room.nbt`, facing the hall | `minecraft:empty` | `myjigsaw:room_in` | `minecraft:empty` | `minecraft:oak_planks` |
| In `room.nbt`, far end | `myjigsaw:rooms` | `myjigsaw:room_out` | `myjigsaw:room_in` | `minecraft:stone_bricks` |

*Target Pool* is the list the next piece comes from. *Target Name* is the *Name* of the block it joins to.

1. `/give @p backportcore:jigsaw`. Click the side of a block at the edge of your piece, then right click the jigsaw block and fill it in.
2. Save each piece with a structure block (at most 32 x 32 x 32 each) and put the files in `config/.../myjigsaw/data/myjigsaw/structure/`.
3. For more kinds of room, add entries to `elements` in `worldgen/template_pool/rooms.json`. `weight` is how often each is picked.
4. `size` in `worldgen/structure/my_hall.json` is how many times pieces may be added, 0 to 20.

After you change a file, restart the game. A resource pack (pictures, sounds, names) only needs F3 + T.

## Different from newer Minecraft

- The jigsaw block is `backportcore:jigsaw` in `/give`. In files it is `minecraft:jigsaw`, as today.
- When you rename the pack, change the names in the jigsaw blocks too and save the pieces again.

---
Tested on Backport Core 1.9.2. [All examples](../README.md)
