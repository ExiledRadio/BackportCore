# A new cow and a new wolf

A blue cow and a dark wolf that spawn in plains and forests.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/mob-variants.zip)

## You need

Backport Core 1.9.2. Tricky Trials Backport for the cow, Trails & Tales Backport for the wolf.

## Install

Copy the `config` and `resourcepacks` folders into your game folder (the one with `mods` in it).
Then start the game, open Options > Resource Packs and turn on **MyMobs**.

On a server, the `config` folder goes in the server's folder. Players still need the resource pack.

## See that it works

```
/modern summon cow ~ ~ ~ {variant:"mymobs:blueberry"}
/modern summon wolf ~ ~ ~ {variant:"mymobs:night"}
```
In new land, some cows and wolves in plains and forests look like this too.

## Make it your own

- Pictures: `resourcepacks/MyMobs/assets/mymobs/textures/entity/`. A wolf has three: wild, tame and angry.
- Where they spawn: `spawn_conditions` in `config/.../data/mymobs/cow_variant/blueberry.json`. The highest `priority` that fits wins.
- `model` for a cow, pig or chicken is `normal`, `cold` or `warm`.
- Pigs, chickens, cats and frogs work the same way (`pig_variant`, `chicken_variant`, `cat_variant`, `frog_variant`). Cats need
  Village & Pillage Backport, frogs Wild Update Backport.

After you change a file, restart the game. A resource pack (pictures, sounds, names) only needs F3 + T.

## Different from newer Minecraft

- The files are the same as today's. A brand new mob needs a mod.

---
Tested on Backport Core 1.9.2 with Tricky Trials Backport 1.4.2 and Trails & Tales Backport 1.3.0. [All examples](../README.md)
