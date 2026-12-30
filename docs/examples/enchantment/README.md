# New enchantments

Frostbite for swords (more damage, and it slows what you hit) and Swift for boots (you run faster).

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/enchantment.zip)

## You need

Backport Core 1.9.2.

## Install

Copy the `config` folder into your game folder (the one with `mods` in it).

On a server, only the server needs it.

## See that it works

- Creative inventory: search `Frostbite` or `Swift` for the books.
- They also come up in the enchanting table and in librarian trades.

## Make it your own

| File in `config/.../MyEnchantments/data/` | What it is |
|---|---|
| `myenchants/enchantment/*.json` | One enchantment each: `supported_items`, `max_level`, `weight` (how common), `effects`. |
| `minecraft/tags/enchantment/in_enchanting_table.json` | Which ones the enchanting table gives. Left out: treasure only. |
| `minecraft/tags/enchantment/tradeable.json` | Which ones villagers sell. |

`{"type": "minecraft:linear", "base": 1, "per_level_above_first": 1}` means 1 at level I, 2 at level II, 3 at level III.
[The effects Core can run](../../DATA_PACKS.md#enchantments).

After you change a file, restart the game. A resource pack (pictures, sounds, names) only needs F3 + T.

## Different from newer Minecraft

- A pack you remove leaves its enchantment as an empty placeholder, so old tools keep their other enchantments.
- Effects 1.12.2 has no place for, such as crossbow charge time, are skipped and named in `logs/debug.log`.

---
Tested on Backport Core 1.9.5. [All examples](../README.md)
