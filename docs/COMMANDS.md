# Commands and game rules

What Backport Core and the backports add to 1.12.2's commands and game rules, against current Java (26.3, the newest
release; 26.4-pre-1's code was checked against 26.3's jars and no command or rule changed). Audited 2026-12-01 on
`release-1128` (Core 1.6.0, UA 1.4.0, V&P 2.8.2, BB 1.3.0, NU 1.3.0, C&C 1.3.0, WU 1.3.0, TT 1.2.0, T&T 1.1.0,
GD 1.2.0). Short names: UA Update Aquatic, V&P Village & Pillage, BB Buzzy Bees, NU Nether Update, C&C Caves & Cliffs,
WU Wild Update, T&T Trails & Tales, TT Tricky Trials, GD Game Drops.

## Game rules

1.21.11 (25w44a) moved the game rules into a registry and renamed them: `doDaylightCycle` became
`minecraft:advance_time` (Mojang's `GameRuleRegistryFix`). 26.1 folded `doFireTick` and
`allowFireTicksAwayFromPlayer` into `fire_spread_radius_around_player`, and dropped `spawnChunkRadius`,
`gameLoopFunction` and `entitiesWithPassengersCanUsePortals`. 26.3 has these 59 rules:

| 26.3 id | Type | Default | Bounds | Category | 1.12-era name(s) | Who adds it here |
|---|---|---|---|---|---|---|
| `advance_time` | bool | true | - | updates | `doDaylightCycle` | 1.12.2 |
| `advance_weather` | bool | true | - | updates | `doWeatherCycle` | 1.12.2 |
| `allow_entering_nether_using_portals` | bool | true | - | misc | `allowEnteringNetherUsingPortals` | TT |
| `block_drops` | bool | true | - | drops | `doTileDrops` | 1.12.2 |
| `block_explosion_drop_decay` | bool | true | - | drops | `blockExplosionDropDecay` | WU |
| `command_blocks_work` | bool | true | - | misc | `enableCommandBlocks`, `commandBlocksEnabled` | TT |
| `command_block_output` | bool | true | - | chat | `commandBlockOutput` | 1.12.2 |
| `drowning_damage` | bool | true | - | player | `drowningDamage` | BB |
| `elytra_movement_check` | bool | true | - | player | `disableElytraMovementCheck` (turned around) | 1.12.2 |
| `ender_pearls_vanish_on_death` | bool | true | - | player | `enderPearlsVanishOnDeath` | T&T |
| `entity_drops` | bool | true | - | drops | `doEntityDrops` | 1.12.2 |
| `fall_damage` | bool | true | - | player | `fallDamage` | BB |
| `fire_damage` | bool | true | - | player | `fireDamage` | BB |
| `fire_spread_radius_around_player` | int | 128 | >= -1 | updates | `doFireTick`, `allowFireTicksAwayFromPlayer` | 1.12.2 + TT |
| `forgive_dead_players` | bool | true | - | mobs | `forgiveDeadPlayers` | NU |
| `freeze_damage` | bool | true | - | player | `freezeDamage` | Core (C&C, GD) |
| `global_sound_events` | bool | true | - | misc | `globalSoundEvents` | WU |
| `immediate_respawn` | bool | false | - | player | `doImmediateRespawn` | BB |
| `keep_inventory` | bool | false | - | player | `keepInventory` | 1.12.2 |
| `lava_source_conversion` | bool | false | - | updates | `lavaSourceConversion` | WU |
| `limited_crafting` | bool | false | - | player | `doLimitedCrafting` | 1.12.2 |
| `locator_bar` | bool | true | - | player | `locatorBar` | TT |
| `log_admin_commands` | bool | true | - | chat | `logAdminCommands` | 1.12.2 |
| `max_block_modifications` | int | 32768 | >= 1 | misc | `commandModificationBlockLimit` | WU |
| `max_command_forks` | int | 65536 | >= 0 | misc | `maxCommandForkCount` | **not in the family** |
| `max_command_sequence_length` | int | 65536 | >= 0 | misc | `maxCommandChainLength` | 1.12.2 |
| `max_entity_cramming` | int | 24 | >= 0 | mobs | `maxEntityCramming` | 1.12.2 |
| `max_minecart_speed` | int | 8 | 1..1000 | misc | `minecartMaxSpeed` | **not in the family** |
| `max_snow_accumulation_height` | int | 1 | 0..8 | updates | `snowAccumulationHeight` | WU |
| `mob_drops` | bool | true | - | drops | `doMobLoot` | 1.12.2 |
| `mob_explosion_drop_decay` | bool | true | - | drops | `mobExplosionDropDecay` | WU |
| `mob_griefing` | bool | true | - | mobs | `mobGriefing` | 1.12.2 |
| `natural_health_regeneration` | bool | true | - | player | `naturalRegeneration` | 1.12.2 |
| `player_movement_check` | bool | true | - | player | `disablePlayerMovementCheck` (turned around) | **not in the family** |
| `players_nether_portal_creative_delay` | int | 0 | >= 0 | player | `playersNetherPortalCreativeDelay` | T&T |
| `players_nether_portal_default_delay` | int | 80 | >= 0 | player | `playersNetherPortalDefaultDelay` | T&T |
| `players_sleeping_percentage` | int | 100 | >= 0 | player | `playersSleepingPercentage` | C&C |
| `projectiles_can_break_blocks` | bool | true | - | drops | `projectilesCanBreakBlocks` | T&T |
| `pvp` | bool | true | - | player | `pvp` | TT |
| `raids` | bool | true | - | mobs | `disableRaids` (turned around) | V&P |
| `random_tick_speed` | int | 3 | >= 0 | updates | `randomTickSpeed` | 1.12.2 |
| `reduced_debug_info` | bool | false | - | misc | `reducedDebugInfo` | 1.12.2 |
| `respawn_radius` | int | 10 | >= 0 | player | `spawnRadius` | 1.12.2 |
| `send_command_feedback` | bool | true | - | chat | `sendCommandFeedback` | 1.12.2 |
| `show_advancement_messages` | bool | true | - | chat | `announceAdvancements` | 1.12.2 |
| `show_death_messages` | bool | true | - | chat | `showDeathMessages` | 1.12.2 |
| `spawner_blocks_work` | bool | true | - | misc | `spawnerBlocksEnabled` | TT |
| `spawn_mobs` | bool | true | - | spawning | `doMobSpawning` | 1.12.2 |
| `spawn_monsters` | bool | true | - | spawning | `spawnMonsters` | TT |
| `spawn_patrols` | bool | true | - | spawning | `doPatrolSpawning` | V&P |
| `spawn_phantoms` | bool | true | - | spawning | `doInsomnia` | BB, UA |
| `spawn_wandering_traders` | bool | true | - | spawning | `doTraderSpawning` | V&P |
| `spawn_wardens` | bool | true | - | spawning | `doWardenSpawning` | WU |
| `spectators_generate_chunks` | bool | true | - | player | `spectatorsGenerateChunks` | 1.12.2 |
| `spread_vines` | bool | true | - | updates | `doVinesSpread` | WU |
| `tnt_explodes` | bool | true | - | misc | `tntExplodes` | TT |
| `tnt_explosion_drop_decay` | bool | false | - | drops | `tntExplosionDropDecay` | WU |
| `universal_anger` | bool | false | - | mobs | `universalAnger` | NU |
| `water_source_conversion` | bool | true | - | updates | `waterSourceConversion` | WU |

1.12-era rules current Java no longer has, which keep their own name here:

| Name | Added by | Why it stays |
|---|---|---|
| `gameLoopFunction` | 1.12.2 | 1.13 replaced it with the `#minecraft:tick` function tag, which 1.12.2 lacks. |
| `spawnChunkRadius` | T&T (1.20.5) | 1.21.9 removed spawn chunks; a world with T&T still has them. |
| `doFireTick`, `allowFireTicksAwayFromPlayer` | 1.12.2, TT | Hidden from `/gamerule`: `fire_spread_radius_around_player` shows both. They keep working when typed. |
| `fireSpreadRadiusAroundPlayer` | Core | Where Core keeps a radius other than 0, -1 and 128. Hidden. |

### One rule, two names (`gamerules/GameRuleNames`, patch P96)

Every name method of 1.12.2's `GameRules` (`getString`, `getBoolean`, `getInt`, `hasRule`, `areSameType`,
`setOrCreateGameRule`, `addGameRule`) starts with `if (GameRuleNames.isAlias(name)) return
GameRuleNames.<method>(this, name, ...)`. A current name (`advance_time`, or `minecraft:advance_time`) is answered
from the old one, in the same `GameRules`. So:

*   The value is stored once, under the 1.12-era name. Setting either name sets it; reading either reads it.
    `world.getGameRules().getBoolean("doDaylightCycle")` from any mod, vanilla's own code included, sees what
    `/gamerule advance_time false` set.
*   `level.dat`, command blocks, functions and other mods keep the old names. `writeToNBT` is untouched and writes
    the old keys only, so a world opens without the family with its values, and a value changed without the family
    reads through the new name when the family is back.
*   `raids`, `elytra_movement_check` and `player_movement_check` are turned around (`raids` is `!disableRaids`).
*   `fire_spread_radius_around_player` reads 0 while `doFireTick` is off, -1 while `allowFireTicksAwayFromPlayer` is
    on or the world lacks it (1.12.2's fire ticks anywhere), else the radius (128 by default). Setting it sets those
    rules, as `GameRuleRegistryFix` reads them. TT's fire uses the radius (`GameRuleTweaks.fireSpreadRadius`).
*   A mod that adds a rule under a current name (`addGameRule("minecraft:spawn_phantoms", ...)`) gets the old one: a
    world that has it keeps its value. The `Backport check` line names the class.

Why a patch on `GameRules`: 1.12.2 has no rule registry, and its rules map is keyed by the typed string. Storing a
second entry for the new name would write both to `level.dat`, and `NBTTagCompound` reads them back in hash order, so
a stale copy could win. Sharing one `GameRules.Value` object under both names breaks as soon as a mod calls
`addGameRule` again (it puts a new object) and cannot turn `disableRaids` around. Answering at the method head keeps
one value, needs no change to saves, and covers every caller, including vanilla's.

### What `/gamerule` shows (`command/GameRuleCommand`)

Core registers its own `/gamerule` (1.12.2's, subclassed). From the 1.21.11 look on (`Presentation.isAtLeast`) and
with the Game Rule Names setting on (`commands.gameRuleNames`, default on):

*   Tab suggests each rule's current name, unqualified and with `minecraft:` (26.3's command tree has both). An old
    name is left out only when current Java has a rule for it under another name. Rules current Java lacks
    (`gameLoopFunction`, `spawnChunkRadius`, other mods' rules) keep their own names.
*   `/gamerule` with no argument (1.12.2's list) and `/gamerule <rule>` answer with the current name.
*   Numbers are checked against 26.3's bounds (`random_tick_speed` from 0, `max_snow_accumulation_height` 0 to 8,
    `fire_spread_radius_around_player` from -1).
*   A change is announced to other mods under the stored (old) name: vanilla's `reducedDebugInfo` packet and Forge's
    `GameRuleChangeEvent` listeners see the name they know.

Before 1.21.11, or with the setting off, the old names are shown; the current ones still work when typed.

GD turns on 26.3's messages (`changes.gameRuleMessages`) through `GameRuleCommand.modernMessages`: "Game rule %s is
currently set to %s", "Game rule %s is now set to %s", the error "Game rule %s is already set to %s", and a boolean's
result is 1 or 0. GD 1.2.0 had its own `/gamerule` for this; Core's replaced it (two mods registering `/gamerule`
means the last one wins).

1.12.2 behavior kept on purpose: the value is the rest of the line; `/gamerule <new rule> <value>` creates a rule
(datapacks and command blocks rely on it); `commands.gamerule.norule` for an unknown query; 1.12.2's boolean and
number error keys.

The Game Rules screen (`gamerules/client/GameRulesScreen`) shows each rule's current id in its tooltip, as 26.3's
screen does. It still edits `doFireTick` and `allowFireTicksAwayFromPlayer` as two switches.

### Other mods' rules

Scanned 2026-12-01: 828 jars in every 1.12.2 instance and test rig on this PC (RLCraft, Dregora, RLCraft Revamped,
Scape and Fight, the `G:\VBPTest` rigs). The Project Ozone 3 and E2Eu mods folders were empty. ExtraUtilities,
Corail Tombstone, Somnia, SleepingOverhaul and Better Weather were not installed anywhere. No mod adds a current rule
under a third name, so there is nothing to pair by hand (`GameRuleNames.pair` stays an API).

| Mod | Rule | How it meets ours |
|---|---|---|
| Farmer's Future Delight 1.6.1 | `minecraft:spawn_phantoms`, `minecraft:raids`, `minecraft:spawn_patrols`, `minecraft:spawn_wandering_traders`, `minecraft:immediate_respawn`, `minecraft:drowning_damage`, `minecraft:fall_damage`, `minecraft:fire_damage`, `minecraft:universal_anger`, `minecraft:forgive_dead_players` | Exact 26.3 ids, which are P96 aliases. Its `hasRule` finds the family's rule and it adds nothing; without the family its `addGameRule` creates the old name. It then reads and sets `doInsomnia`, `disableRaids` (turned around) and so on. Checked on a copy of `G:\VBPTestfdconv` (`G:\VBPTest\grn-ffd`): either name sets the one value, and `level.dat` has only the old names. |
| Farmer's Future Delight 1.4.6 and 1.6.1 | `playersSleepingPercentage`, `projectilesCanBreakBlocks`, `tntExplosionDropDecay` | The same names as Core's, T&T's and WU's: one rule, whichever adds it first. |
| Phantoms 1.0.0a | `doInsomnia` | Same name as UA's and BB's (both check `hasRule`). |
| PaperFixes 2.0.1 | `spawnChunkRadius` | Same name as T&T's. 26.3 has none, so it keeps its name. |
| Essential 1.5.2 | `pvp` | Same name in 1.21.9 and 26.3, so no alias. Essential adds it without `hasRule` (its own default at each load); that is between it and TT, not the names. |
| GlobalGameRules 2.2.7 (RLCraft, Dregora) | every rule in `getRules()` | `getRules()` lists the old names only, so its config keeps one entry per rule. |
| LittleMaidReengaged FirisPatch | the whole set, through NBT | NBT has the old names only. |
| Quark, Scaling Health, MrCrayfish's guns, SRParasites, NTM | `quark_allowDropoff`, `ScalingHealthDifficulty`, `gunGriefing`, `srpForceHarlequin`, `dial*` | No 26.3 counterpart: their own names, shown as they are. |

Readers of vanilla's names keep working, since the old names are untouched. Among them: Comforts (`doDaylightCycle`
for its sleeping bag), Fluidlogged API (`doFireTick`), Lycanites, Ice and Fire, Champions, RLTweaker, first aid,
Future MC, Deeper Depths, Oceanic Expanse, Quark, Mekanism, and the many `keepInventory` readers. Serene Seasons and
Morpheus read no game rules.

At the first server start Core logs one line, `Backport check: game rule names: ...`: whether the current names are
shown, each rule another mod added under a current name (with the class that added it and the old name it became),
the hand-made pairs, and the rules that keep their own names.

One case P96 cannot order: a world saved by FFD 1.6.1 without the family has both `minecraft:spawn_phantoms` and
`doInsomnia` in `level.dat`. The first load reads both into the one rule in NBT order, so if they differ either value
may win. FFD copies its value from `doInsomnia` when it first adds the rule, so they differ only if one was changed
afterwards. From the next save on, only `doInsomnia` is written.

## Commands

Every command below is still in 26.3, so nothing was removed. Permission levels match 26.3.

| Command | Mod | Syntax (26.3's argument names) | Feedback keys | Against 26.3 |
|---|---|---|---|---|
| `/gamerule` | Core | `gamerule <rule> [<value>]` | `commands.gamerule.query`, `.set`, `.not_set` (GD); 1.12.2's otherwise | See above. |
| `/tick` | Core | `tick query\|rate <rate>\|step [stop\|<time>]\|sprint (stop\|<time>)\|freeze\|unfreeze` | `commands.tick.*` | Same. `query.rate.*` show on one line: 26.3's text has a line break a `.lang` value cannot hold. |
| `/random` | Core | `random (value\|roll) <range> [<sequence>]`, `random reset (*\|<sequence>) [<seed> [<includeWorldSeed> [<includeSequenceId>]]]` | `commands.random.*` | Same. A non-op naming a sequence gets 1.12.2's permission error, not a parse error. |
| `/attribute` | Core | `attribute <target> <attribute> get [<scale>]`, `... base (get [<scale>]\|set <value>\|reset)`, `... modifier (add <id> <value> <operation>\|remove <id>\|value get <id> [<scale>])` | `commands.attribute.*` | Today's ids, 1.12.2's names too. A modifier id is stored as the 1.12.2 modifier's name with a UUID made from it. Only Core's and 1.12.2's attributes (API "Attributes"). |
| `/dialog` | Core (data packs on) | `dialog show <targets> <dialog>`, `dialog clear <targets>` | `commands.dialog.show.*`, `commands.dialog.clear.*` | `<dialog>` is an id or the dialog written out as JSON or SNBT. A client without Core 1.9.0+ gets it as chat. |
| `/ride` | Core | `ride <target> mount <vehicle>`, `ride <target> dismount` | `commands.ride.*` | Same. |
| `/rotate` | Core | `rotate <target> <rotation>`, `rotate <target> facing <facingLocation>`, `rotate <target> facing entity <facingEntity> [eyes\|feet]` | `commands.rotate.success` | Same. |
| `/spectate` | Core | `spectate [<target> [<player>]]` | `commands.spectate.*` | Same. |
| `/teammsg`, `/tm` | Core | `teammsg <message>` | `chat.type.team.*` | Same. No chat filtering (1.19's signed chat is not in 1.12.2). |
| `/effect` | Core (`commands.modernSyntax`) | `effect give <targets> <effect> [<seconds>\|infinite] [<amplifier>] [<hideParticles>]`, `effect clear [<targets>] [<effect>]` | `commands.effect.give.*`, `commands.effect.clear.*` | Same, with `infinite` (patch P134: never counts down, shows as "∞" from the 1.19.4 look on). 1.12.2's `effect <player> <effect>\|clear ...` still works, and 1.12.2's effect numbers are taken. A player named `give` or `clear`: the modern form wins when the line reads as one. Result: the entities changed. A higher-level effect replaces an infinite one for good (1.12.2 has no hidden effects to return to). |
| `/experience`, `/xp` | Core (`commands.modernSyntax`) | `experience (add\|set) <targets> <amount> [points\|levels]`, `experience query <target> (points\|levels)` | `commands.experience.*` | Same; `/xp` takes it too. 1.12.2's `xp <amount>[L] [<player>]` still works with its own messages. A negative `add ... points` takes points back across levels, as 26.3. Result: the players changed, or the queried value. |
| `/tp`, `/teleport` | Core (`commands.modernSyntax`) | `tp <targets> <location> facing <facingLocation>`, `tp <targets> <location> facing entity <facingEntity> [eyes\|feet]` | `commands.teleport.success.location.*`, `commands.teleport.invalidPosition` | Same for the `facing` forms. Every 1.12.2 form (none has `facing` as its fifth word) runs 1.12.2's command and messages. Coordinates are relative to the command's position, as 26.3; same dimension only. |
| `/enchant` | Core (`commands.modernSyntax`) | `enchant <targets> <enchantment> [<level>]` | `commands.enchant.*` | Same: `minecraft:` names (1.12.2's numbers still taken), any living entity's main hand, one message for a selector, 26.3's errors. |
| `/clear` | Core (`commands.modernSyntax`) | `clear [<targets> [<item> [<maxCount>]]]` | `commands.clear.success.*`, `.test.*`, `clear.failed.*` | Plain item ids and 26.3's messages; `maxCount` 0 counts without removing. The third word stays 1.12.2's data value (`clear @a stone 1` means stone:1), so 26.3's `<maxCount>` is the fourth: `clear <targets> <item> -1 <maxCount>`. 1.12.2's NBT argument stays; 26.3's item predicates need 1.20.5's components. |
| `/weather` | Core (`commands.modernSyntax`) | `weather (clear\|rain\|thunder) [<duration>]` | `commands.weather.set.*` | 26.3's units (`600t`, `30s`, `1d`). A bare number stays 1.12.2's seconds (26.3 reads it as ticks), so old command blocks keep their meaning. No duration: 26.3's random lengths. Result: the duration typed, in ticks (-1 when none). |
| `/setworldspawn`, `/spawnpoint` | Core (`commands.modernSyntax`) | `setworldspawn [<pos> [<angle>]]`, `spawnpoint [<targets> [<pos> [<angle>]]]` | `commands.setworldspawn.success.new`, `commands.spawnpoint.success.*.new` | 26.3's messages with the dimension. 1.12.2 keeps no spawn angle, so the angle is checked and not kept (the message shows 0.0). `spawnpoint <targets>` alone keeps 1.12.2's meaning (each player's own position) and message. |
| `/defaultgamemode`, `/difficulty` | Core (`commands.modernSyntax`) | `defaultgamemode <gamemode>`, `difficulty [<difficulty>]` | `commands.defaultgamemode.success`, `commands.difficulty.*` | Same: names suggested, 1.12.2's numbers and letters still taken. `difficulty` alone tells it; setting the one already set fails. With forced game mode on, `defaultgamemode` moves the players not already in it. |
| `/tag` | Core (`commands.modernSyntax`) | `tag <targets> (add <name>\|remove <name>\|list)` | `commands.tag.*` | Same tags as 1.12.2's `scoreboard players tag`, which still works. `list` on one tagless entity says "There are no tags on the 0 entities", as 26.3 does. |
| `/team` | Core (`commands.modernSyntax`) | `team list [<team>]`, `team add <team> [<displayName>]`, `team (remove\|empty) <team>`, `team join <team> [<members>]`, `team leave <members>`, `team modify <team> <option> <value>` | `commands.team.*`, `team.notFound` | 26.3's subcommands on 1.12.2's teams; `scoreboard teams` still works on the same teams. Team names up to 16 characters and prefix/suffix up to 16, display names up to 32 (1.12.2's limits). A display name, prefix or suffix may be JSON text; it is stored as formatted text. |
| `/swing` | Core | `swing [<targets> [mainhand\|offhand [<animation> [<duration>]]]]` | `commands.swing.*` | Same. |
| `/test` | Core | `test run <tests> [<numberOfTimes> [<untilFailed> [<rotationSteps> [<testsPerRow>]]]]`, `runmultiple <tests> [<amount>]`, `runthese\|runclosest\|runthat [<numberOfTimes> [<untilFailed>]]`, `runfailed [<onlyRequiredTests>] ...`, `verify <tests>`, `locate <tests>`, `resetclosest\|resetthese\|resetthat`, `clearthat\|clearthese\|clearall [<radius>]`, `stop`, `pos [<var>]`, `create <id> [<width> [<height> <depth>]]`, `export <test>`, `exportclosest\|exportthese\|exportthat` | `commands.test.*` | 1.21.5's, plus the export subcommands 1.21.5 keeps for development builds. Searches loaded chunks only; `pos` suggests the line instead of copying it. Setting: `test`. |
| `/locate` | Core | `locate structure <structure>`, `locate biome <biome>`, `locate poi <poi>` | `commands.locate.*` | Same. Tab completes by prefix, word and namespace (1.12.2's Tab). |
| `/seed` | Core | `seed` | `commands.seed.success` | Same from the 1.15 look on (copyable). |
| `/time` | GD (UA before 26.x) | `time [of <clock>] set\|add\|pause\|resume\|rate\|query ...` | `commands.time.*` | Same, plus 1.12.2's `query daytime` and `query day` for old command blocks. UA's is 1.13's. |
| `/unpublish` | GD | `unpublish` | `commands.unpublish.*` | Same: integrated server only. |
| `/give` | UA | `give <targets> <item> [<count>] [<data>] [<dataTag>]` | `commands.give.success.single`, `.multiple`, `.failed.toomanyitems` | Same messages. 1.12.2's metadata and NBT arguments stay (26.3's `item[...]` components need 1.20.5's item model). |
| `/gamemode` | GD | `gamemode <gamemode> [<target>]` | `commands.gamemode.success.*` | Same, plus 1.12.2's `0`-`3` and `s/c/a/sp` for old command blocks. |
| `/advancement` | GD | `advancement (grant\|revoke) <targets> ...` | `commands.advancement.*` | Same, plus 1.12.2's `test`. |
| `/raid` | V&P | `raid ...` | own | 26.3 registers `/raid` only in development builds. |

Fixed in this pass (1.6.0 / GD 1.2.0 / UA 1.4.0):

*   `/ride`, `/rotate` and `/spectate` take one entity or player. 1.12.2 ran them once per selector match
    (`/ride @e mount X`); now a selector matching more than one fails with `argument.entity.toomany` /
    `argument.player.toomany`, no match with `argument.entity.notfound.entity` / `.player`, and `/spectate` from
    the console with `permissions.requires.player` (`command/Args.entity`, `player`, `self`).
*   `/teammsg` sets its result (the players told).
*   `/locate`'s usage names `biome` and `poi`.
*   `/give` (UA): 26.3's "Gave %s %s to %s" and "... to %s players" (one message for a selector), and "Can't give
    more than %s of %s".
*   `/unpublish` (GD) is no longer on dedicated servers, and its usage text was a mangled path.
*   `/time` (GD): `query` suggests timelines only for the overworld's clock; an unknown clock is named by its id.

Setting `commands.modernSyntax` (on): 26.3's syntax is taken alongside 1.12.2's, for the commands that changed shape
(the rows marked `commands.modernSyntax` above). The old forms keep working, so old command blocks are safe. Off: vanilla 1.12.2's commands.

Not possible in 1.12.2: brigadier's parse errors with the `<--[HERE]` marker; the `@n` selector; selector
suggestions in Tab (1.12.2 suggests player names for every command).

### Family-own commands

No 26.3 counterpart: `/backporttweaks`, `/futuremc` (Core), `/village`, `/discount`, `/forgive`, `/librarian`,
`/wanderingtrader`, roll messages (V&P), `/netherbiomes` (NU), `/cavesandcliffs` (C&C).
