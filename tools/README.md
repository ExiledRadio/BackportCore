# Tools

Scripts that write Core's data files and textures, compare Core with vanilla, or check the code. The mod is built without them: what they write
is in the repository.

Python 3.10 or later. The texture tools also need `pip install pillow numpy`. Run them from the root of the repository.

## Where the tools look for Minecraft

No tool knows a path of its own. Set these variables as needed; a tool that misses one stops and says so. `minecraft_files.py` reads them.

| Variable | Folder |
|---|---|
| `MC_JARS` | one folder per Minecraft version with `client.jar` or `<version>.jar` in it (and `server.jar` for 1.12.2). The launcher's `.minecraft/versions` works |
| `MC_ASSETS` | the launcher's `.minecraft/assets`, for sounds |
| `MC_1122_SOURCE` | 1.12.2's decompiled source with MCP names, the folder that holds `net/` |
| `JAVA_8`, `JAVA_17`, `JAVA_21`, `JAVA_25` | the JDKs, to run the game's data generators |
| `BACKPORT_LANG_CACHE` | where downloaded language files are kept (default `MojangLang` in your home folder) |

A tool that takes a jar or folder on its command line says so in its first lines, with an example.

Never commit a jar or a file taken unchanged out of one, unless the table below names the tool that puts it there.

## For every change

| Tool | What it does | Needs |
|---|---|---|
| `codecheck/codecheck.py` | checks [CODE_STYLE.md](../docs/CODE_STYLE.md) | git |
| `codecheck/imports.py` | turns full class names in the code into imports | |
| `codecheck/sameclasses.py` | shows that a clean-up left the compiled classes the same | two folders of classes, a JDK (`JAVAP_HOME`) |
| `codecheck/users.py` | checks that everything the released backports use is still there | compiled classes, a folder with the backports' jars |
| `sideonly_scan.py` | finds common code that calls something only a client has, which crashes a server | Forge's MCP-named jar, the mod's dev jar |
| `examples.py` | zips `docs/examples` again after a change there | |
| `liquidblocks/build.py` | `src/main/resources/assets/backportcore/compat/liquid_blocks.json`: other mods' blocks that hold liquids | a clone of [Fluidlogged-API-Configs](https://github.com/jbredwards/Fluidlogged-API-Configs) (public domain) |
| `lang/build_langs.py` | writes and checks the language files, with Mojang's own words for vanilla's things | internet on the first run |

## For a new Minecraft version

Run these again with the new jar. "Writes" is below `src/main/resources/assets/backportcore/` unless it says otherwise.

| Tool | Writes | Needs |
|---|---|---|
| `catalog/build.py` | `catalog/`: every block and item since 1.13 | internet, `MC_JARS`, the four JDKs, the backports' jars |
| `datapacks/formats.py` | prints the table of data pack formats, to be copied into `datapack/PackFormats` | `MC_JARS` |
| `datapacks/former.py` | `worldgen/former.txt`: world generation data that a later version dropped | a folder of data archives (see the file) |
| `flattening/modern.py` | `structure/modern_blocks.txt` and `modern_ids.txt`: what today's game accepts, for exported structures | the new version's data reports |
| `supplied-blocks/generate.py`, `recipes.py` | `supplied/`: table, models, textures and recipes of the decorative copies | the new client jar and more (see the files) |
| `tags/make_vanilla_tags.py` | `src/main/resources/data/minecraft/tags/`: vanilla's tags with 1.12.2's ids | the new client jar |
| `enchantments/make_builtin_enchantments.py` | the built-in enchantment files and their tags | the new client jar |
| `recipes/build_unlocks.py` | `recipes/unlocks.txt`: which item unlocks which recipe | the new client jar |
| `creative/CreativeOrder264.java`, then `build_order_263.py --version <version>` | `creative/order_26_4.txt`: today's creative order | the server jar with its libraries, Java 25 |
| `textures/build.py` (with `layers.py` and `tables.py`), `eggs.py` | `src/main/resources/backportcore_packs/modern-<version>/`: vanilla's textures as that version has them | `MC_JARS` |
| `textures/pack_names.py` (with the other `pack_*.py` and `models112.py`) | `structure/texture_names.txt`, `texture_layouts.txt`, `sound_names.txt`: how a later resource pack is read | `MC_JARS`, `MC_ASSETS`, `MC_1122_SOURCE` |
| `textures/pack_models.py`, then `more_items.py` | `modernpacks/vanilla/`: vanilla's block and item models for such packs | `MC_JARS` |
| `textures/family.py <folder with the backports' jars>`, after `build.py` | the same layers for the backports' own copies of vanilla's textures, and `textures/family_report.txt` | `MC_JARS`, the backports' jars |
| `textures/optifine_ctm.py` | connected glass for each texture layer; `build.py` calls it too | |
| `mojang_sounds/generate.py` | `src/main/resources/backportcore/mojang_sounds.txt`: the sounds Core downloads from Mojang | internet, the backports' jars |
| `shaders/write_shaders.py` | `shader_files/`: Core's own halves for resource packs' shaders | |
| `looks/make_viewer.py` | the pages in `docs/looks/view` and the gallery in `docs/LOOK_VERSIONS.md` | |
| `details/generate.py` (with `samples.py`) | the list the self-test `details` checks | data reports, decompiled source |

## For comparing Core with vanilla and for tests

| Tool | What it does |
|---|---|
| `vanilla-oracle/Oracle*.java`, `DumpPools.java`, `RandomSequences263.java` | run vanilla's own classes and write down what they decide: biomes, structure starts, strongholds. Each file's head says how to run it |
| `vanilla-oracle/compare_overworld.py` | compares such a file with what Core's `seedcheck/OverworldDump` writes |
| `vanilla-oracle/pack_pools.py`, `tsrg_mcp.py` | helpers of the oracles: 1.16.5's pools for the self-test, and names for 1.13.2's jar |
| `vanilla-oracle/concentric_rings.py` | where 26.3 puts strongholds before it looks for a biome, for the self-test `overrides` |
| `datastructs/make_selftest_pack.py`, `oracle.py` | the data pack of the self-test for structures, and the values it expects |
| `shaders/compare.sh` (with `ShaderCompare.java`), `compare_data.py`, `version_packs.py` | draw Core's shader files and the game's and compare the pictures |
| `flat/selftest.sh` | the self-test for superflat worlds, in a superflat world |
| `iconcheck/iconcheck.py` | icons and names with features switched off, in a real client with the `iconcheck` test mod |

The self-test group `realpacks` runs with well-known data packs that cannot be in this repository. Download them from Modrinth into
`eclipse/config/backportcore/datapacks/`, keep their file names (`dungeons-and-taverns-stronghold-overhaul.zip`,
`hopo-better-ruined-portals.zip`, `improved-pillager-outpost.zip`), run `-PselftestOnly=realpacks`, and delete them afterwards.

## Done, kept to show where a file came from

These made something once. The version they read no longer changes, so there is no reason to run them again.

| Tool | Made |
|---|---|
| `modern-textures/generate.py`, `manual_map.py` | `src/main/resources/backportcore_packs/modern` and `classic`: 1.14's textures under 1.12.2's names |
| `flattening/extract.py`, `items.py`, `defaults.py` | `structure/flattening.txt`, `item_names.txt`, `defaults.txt`: 1.12.2's names and today's |
| `creative/build_tables.py`, `build_tabs_1193.py`, `CreativeOrder263.java` | `creative/`: the order of 1.19.2, the tabs of 1.19.3 and the order of 26.3 |
| `shared-blocks/copy_assets.py` | the files of the blocks that moved from two backports into Core 1.5.1 |
| `trims/skirt_draft.py`, `skirt_art.py` | armor trims for Varied Commodities' skirts. `skirt_art.py` holds the drawings: change them there |
| `startfont/MonocraftAtlas.java` | the font of the start screen, from Monocraft |
| `textures/png_rgba.py` | nothing of its own: turns a PNG into a form 1.12.2 can read, for the other tools and by hand |
