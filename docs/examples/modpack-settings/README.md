# Settings for a modpack

The settings a modpack changes most: the look of the title screen, its two links, structures that must not generate, how common the
backports' biomes are, and turning off a command.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/modpack-settings.zip)

## You need

Backport Core 1.9.2.

## Install

- **New pack:** copy the `config` folder into your game folder (the one with `mods` in it).
- **Pack you already started once:** you have a `config/backportcore.cfg`. Don't replace it: change the same lines in it.

The game fills in every other setting the first time it starts.

## See that it works

The title screen looks like 1.16's. `/swing` is an unknown command. With the [structure](../structure/) example also
installed, new chunks have no `mypack:my_house`.

## Make it your own

| Setting | What it does |
|---|---|
| `lookVersion` | Which version's menus and sounds to show, such as `1.16`. Empty: the newest backport's. [More](../../LOOK_VERSIONS.md) |
| `giveFeedbackLink`, `reportBugsLink` | The web pages the title screen's links open. |
| `blacklist` | Structures that don't generate. `mypack:*` is all of a pack's. |
| `weights` | How common each biome is. 1 is normal, 0 is never. |
| `commands` | Any of Core's commands, on or off. |

You can change all of it in the game too: Mods > Backport Core > Config. Then copy your `config/backportcore.cfg` into the pack.

For your own title screen picture: [title-panorama](../title-panorama/).

---
Tested on @T@. [All examples](../README.md)
