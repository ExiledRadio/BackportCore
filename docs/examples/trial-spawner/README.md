# A trial spawner with your mobs

Armored knights and spiders for trial spawners, with their own rewards, and a harder set for ominous trials. Half of the
melee spawners in new trial chambers use them.

[Download the zip](https://github.com/ExiledRadio/BackportCore/raw/main/docs/examples/zips/trial-spawner.zip)

## You need

Backport Core 1.9.2. Tricky Trials Backport.

## Install

Copy the `config` folder into your game folder (the one with `mods` in it).

On a server, only the server needs it.

## See that it works

In survival, stand near one:
```
/modern setblock ~ ~ ~4 trial_spawner{normal_config:"mytrials:knight/normal",ominous_config:"mytrials:knight/ominous"}
```

## Make it your own

| File | What it is |
|---|---|
| `config/.../data/mytrials/trial_spawner/knight/normal.json` | Which mobs, how many, and the reward. |
| `.../knight/ominous.json` | The same for ominous trials. |
| `.../loot_table/equipment/*.json` | What the mobs wear. |
| `.../loot_table/rewards/knight.json` | What players get. |
| `config/trickytrialsbackport/trials/chambers.json` | Which spawners in trial chambers use them. |

[Everything `chambers.json` can do](https://github.com/ExiledRadio/TrickyTrialsBackport/blob/main/docs/TRIAL_CHAMBERS_MODPACKS.md),
with vaults and other mods' mobs.

After you change a file, restart the game. A resource pack (pictures, sounds, names) only needs F3 + T.

## Different from newer Minecraft

- `chambers.json` is the backport's own. In newer Minecraft you would replace the chamber's building blocks instead.

---
Tested on Backport Core 1.9.2 with Tricky Trials Backport 1.4.2 (the ominous set not yet). [All examples](../README.md)
