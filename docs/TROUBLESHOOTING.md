# Troubleshooting: search your log for...

Backport Core writes a line starting with `Backport check:` when it finds something that commonly breaks the
backports. Each line names the mod, its version and its jar, and says what to do. Search `logs/latest.log` (or the
crash report) for `Backport check` to see them all, or for one of the phrases below. Send us the line instead of the
whole log.

Each line is written once, and again only if what it says changes.

| Search for | Where | What it means |
| --- | --- | --- |
| `crash comes from` | crash report, `Backport Core` section; a server's log too | The mod whose code the crash is in. It says whether that is a backport. Not a backport: report it to that mod first, or try without it. |
| `crash comes from a mixin of` | crash report | Another mod's mixin failed. Report it to that mod first. |
| `which Backport Core patches` | crash report | The crash names a class one of Core's patches changes. Send this line to the backports. |
| `the block or item id limit was hit` | crash report | The game ran out of block ids (4096). Lists the mods with the most blocks. Install JEID or REID. |
| `block ids used` | log, at startup | Block ids used out of 4096, and the mods using the most. A warning from 90%: install JEID or REID, or remove a mod with many blocks. |
| `is held by` | log, at startup | Another mod took a vanilla block entity id, such as `minecraft:mob_spawner` (Apotheosis). Those blocks lose their contents on reload. Remove or update that mod. |
| `vanilla entries replaced by` | log, at startup | A mod replaced vanilla blocks, items or entities. If one of them acts wrong with a backport, try without that mod. |
| `Backport check: patch` | log, at startup | One of Core's patches was skipped because another mod changed the same class first. That feature keeps 1.12.2's behavior. Lists the mods that change classes before Core and the mixin configs aimed at that class. |
| `horse look` | log, at startup | Another mod draws horses, donkeys, mules or skeleton or zombie horses (its own renderer, or a render layer on vanilla's). Backport Core leaves that animal 1.12.2's model and textures instead of the newer ones. |
| `vex look` | log, at startup | Another mod draws the vex (its own renderer, or a render layer on vanilla's). Backport Core leaves it 1.12.2's model and textures instead of 1.19.3's. |
| `has a texture for 1.12.2's horse model` | log, when a horse wears it | Another mod's horse armor is drawn for 1.12.2's horse model, so the newer model does not show it. Turn off Core's modern textures to see it. |
| `generation (world type` | log, when a server starts | Who generates the overworld, the nether and the end. A backport's biomes or structures missing in a dimension usually means another mod generates it. |
| `from mods that are not installed` | log, when a world loads | The world has blocks or items from mods that are gone, or that a mod renamed. Put the mod back, or loading anyway deletes them. |

Lines from the backports, with their own phrases:

| Search for | Mod | What it means |
| --- | --- | --- |
| `Extended height` | Caves & Cliffs Backport | Whether y -64 to 319 is on. When it is off, the line names the mod that stopped it (Alfheim or Phosphor of another version, Galacticraft and others). |
| `so the backports leave them alone` | Backport Core | A HUD mod draws its own bars, so the backports' air bubbles or locator bar step aside. |

## Testing these lines

`-Dbackportcore.check.testcrash=mod,mixin,backport,vanilla,ids` builds a made-up crash report of each kind once a
server has started, without crashing, and logs it. `-Dbackportcore.check.blocklimit=N` pretends the block limit is N,
for the `block ids used` warning.
