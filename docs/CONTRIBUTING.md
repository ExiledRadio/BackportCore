# Working on Backport Core

How Core is put together, and how to add to it. [README.md](../README.md#building) says how to build and test, and
[CODE_STYLE.md](CODE_STYLE.md) how the code should read; read that one before your first change.

* [How Core starts](#how-core-starts)
* [Where things live](#where-things-live)
* [Add a patch](#add-a-patch)
* [Add a data pack feature](#add-a-data-pack-feature)
* [Test it](#test-it)
* [Words the code uses](#words-the-code-uses)

## How Core starts

| When | Class | What happens |
|---|---|---|
| The game is launched, before any mod | [`asm/BackportCorePlugin`](../src/main/java/com/exiledradio/backportcore/asm/BackportCorePlugin.java) | Forge finds the coremod by its name in the jar's manifest and takes its list `TRANSFORMERS`. From here on, each class of the game passes through them as it loads. |
| Forge builds the mods | [`BackportCore`](../src/main/java/com/exiledradio/backportcore/BackportCore.java), constructor | Settings that a backport used to have move into Core's file, before Forge reads that file into [`CoreConfig`](../src/main/java/com/exiledradio/backportcore/CoreConfig.java). |
| Construction | `BackportCore.construct` | `presentation/versions/CoreLooks` registers what each version looks like. On a client the built-in resource packs go in, just before the game loads its resources for the first time. |
| Pre-init | `BackportCore.preInit` | Every feature is switched on: network channels, event handlers, entities. Blocks and items follow in Forge's registry events. The backports register their own things in Core. |
| Init and post-init | `BackportCore.init`, `postInit` | What needs every mod's blocks: hidden duplicates, creative tabs, recipes, ore names. |
| Load complete | `BackportCore.loadComplete` | The packs in `config/backportcore/datapacks` are read: `structure/DataStructures`, `tag/Tags`, `datapack/registry/DataRegistries`, `enchantment/ModernEnchantments`. The checks write their "Backport check" lines to the log. |
| A world is about to open | `BackportCore.serverAboutToStart`, [`datapack/WorldPacks`](../src/main/java/com/exiledradio/backportcore/datapack/WorldPacks.java) | `datapack/PackRepository` takes the world's own choice of packs. Then `worldgen/pack/host/PackWorlds` adds their biomes and dimensions, and their structures, enchantments and registries are read, all before the first chunk. |
| The server starts | `BackportCore.serverStarting`, `serverStarted` | Commands are registered. The world's tags and recipes are read, then its functions. |
| The world closes | `BackportCore.serverStopped` | What the world's packs added is taken out again. |

A dedicated server goes through the same steps without the lines that say "on a client". A single-player world runs the last four steps each time
it is opened, in the same game, so nothing of one world may stay behind for the next.

## Where things live

Everything is under `src/main/java/com/exiledradio/backportcore`, in a package named after its feature. Each has a `package-info.java` that says
what belongs in it and which neighbor to look at instead. Code that only a client may load is in a `client` package inside the feature's own.

| Looking for | Packages |
|---|---|
| Start-up and settings | `BackportCore`, `CoreConfig`, `config`, `settings` |
| Changes to the game's classes | `asm`; what they do is in the feature's package |
| Data packs | `datapack` (finding and switching packs, `registry`, `codec`, `component`), `recipe`, `loot`, `advancement`, `predicate`, `tag`, `enchantment`, `mcfunction`, `emulated`, `catalog` |
| Structures | `structure`, `terrain` (how high the ground will be), `spacing` (other mods' structures), `locate` |
| World generation | `worldgen`; `worldgen.pack` for a data pack's biomes and dimensions |
| Looks | `presentation` (what each version changed), `presentation.client` (drawing it), `client` (textures), `client.modernpacks` (resource packs of newer versions) |
| Water and light | `waterlog`, `water` (colors), `light` |
| Players and mobs | `pose`, `entity`, `attribute`, `freeze`, `gameevent`, `worn`, `goat`, `horse`, `vex` |
| Play and commands | `mechanics`, `command`, `gamerules`, `simulation`, `locator`, `map`, `sound` |
| What the backports share | `ownership`, `shared`, `supply`, `duplicate`, `migrate`, `wood`, `boat`, `copper`, `trade`, `smithing`, `creative`, `speleothem` |
| Other mods | `compat`, `hud`, `tweak` |
| Players without Core | `join` |
| Checks and helpers | `util` |

Outside the Java code:

| Folder | Holds |
|---|---|
| `src/main/resources/assets/backportcore` | Core's own textures, tables and text |
| `src/main/resources/backportcore_packs` | vanilla's textures for each version |
| `src/main/resources/data` | the tags and registry files that Core ships |
| `src/selftest` | the tests; only compiled in with `-Pselftest=all` |
| `tools` | scripts that write the tables and textures ([tools/README.md](../tools/README.md)) |
| `docs` | [API.md](API.md) for mods, [DATA_PACKS.md](DATA_PACKS.md) for packs, [PATCHES.md](PATCHES.md) for the coremod, and a page for each bigger feature |

## Add a patch

First look for another way. A Forge event, a registry or a subclass is easier to read and cannot break with another coremod. A patch is for what
none of them reaches.

Patch P22 is a good one to copy: menus run at 60 frames a second instead of 30 when the game looks like 1.21.2 or later.

1. **Write what it does as normal Java**, in the feature's package. The hook gets vanilla's value and gives it back unless the rule applies. This
   is in `presentation/client/PresentationHooks`:

   ```java
   /** P22: the frame rate of a menu without a world: 1.21.2's 60 once a backport of 1.21.2 or later is installed. */
   public static int menuFramerate(int vanilla) {
       return Presentation.isAtLeast(LookArea.MENUS, "1.21.2") ? 60 : vanilla;
   }
   ```

2. **Write the transformer**, [`asm/MenuFramerateTransformer`](../src/main/java/com/exiledradio/backportcore/asm/MenuFramerateTransformer.java). Take the next free
   number from [PATCHES.md](PATCHES.md). A transformer always goes through the same steps, with the helpers in
   [`asm/Asm`](../src/main/java/com/exiledradio/backportcore/asm/Asm.java):

   * Return the bytes unchanged for every class but its own.
   * Find the method with `Asm.method`, by both of its names: MCP's in a development environment (`getLimitFramerate`) and SRG's in a real
     game (`func_90020_K`).
   * Check that the code looks as expected, here that there is exactly one constant 30. If not, call `Asm.skipped` with the reason and return
     the bytes unchanged. The game then starts without this patch, and the log says why.
   * Insert the call, call `Asm.applied`, and return `Asm.write(node)`.

   `Asm.wrapCalls`, `swapCalls` and `wrapConstants` already do the common changes.

3. **Add the class to `TRANSFORMERS`** in `asm/BackportCorePlugin`. The list is in the order they run. Put yours under the heading of its subject. If it changes a
   method that another one changes too, say in a comment why it stands where it does.

4. **Test it.** `selftest/PatchTests` runs the transformers over the game's classes under both kinds of names: add a row with the class, the number
   and the hooks that must be called in it. Then test what a player would notice, in the group of that feature.

5. **Add it to [PATCHES.md](PATCHES.md)**, in the index and under its subject. `python tools/codecheck/codecheck.py` fails while it is missing.

Do not name a class of the game in a transformer other than as text. Loading it there would load it before it is patched.

## Add a data pack feature

Paintings show the whole way: a file `data/<namespace>/painting_variant/<name>.json` adds a painting.

1. **Look up the format.** The [Minecraft Wiki](https://minecraft.wiki/) describes each file, and `tools/datapacks/formats.py` shows which version has which
   folder. Folders and fields were renamed over the years, and a pack of an older format still has to load.

2. **Write a class that holds one entry and reads it.** Most of today's files are lists of named things, and
   [`datapack/registry/DataRegistry`](../src/main/java/com/exiledradio/backportcore/datapack/registry/DataRegistry.java) does the work for those: it finds the
   files in mod jars, drop-in packs and the world's packs, in the right order.
   [`PaintingVariants`](../src/main/java/com/exiledradio/backportcore/datapack/registry/PaintingVariants.java) makes one with its folder and a reader:

   ```java
   public static final DataRegistry<Variant> REGISTRY = new DataRegistry<Variant>("painting_variant", false,
           PaintingVariants::read, "painting_variant");
   ```

   `false` says that clients need it too, so it is sent to them. `true` is for something only the server uses, such as trades; `/reload` then
   reads it again.

3. **Say what cannot be read.** The reader gets a `Notes`. Call `notes.skip("size 17x1 is outside 1 to 16")` and return null: the log names the
   file and the reason, and the rest of the pack still loads. An exception does the same, with a less helpful sentence.

4. **Add it to `DataRegistries.touch`**, which makes every registry known. `/datapack report` then counts its files as read.

5. **Use it.** Whatever draws or places a painting asks the registry when it needs an entry, never once at start-up, because another world has
   other packs. If something has to be worked out in advance, do it in `DataRegistries.afterLoad`.

6. **Test it.** `selftest/datapack/RegistryPackTests` writes a small pack with a good painting, one that is too big and one that replaces vanilla's, and checks
   what came of each.

7. **Tell pack makers**: a row in [DATA_PACKS.md](DATA_PACKS.md) and an example in [examples](examples/README.md), as
   [painting](examples/painting/) is.

Files that are not a list of named things have their own readers: recipes in `recipe/PackRecipes` and `WorldRecipes`, loot tables in `loot`,
functions in `mcfunction`, structures in `structure/DataStructures`, dimensions and biomes in `worldgen.pack`.

## Test it

[README.md](../README.md#testing) has the commands. A test class has a `schedule()` method with steps that run on the server's thread, a tick or more apart:

```java
then(1, "registries: a pack's painting", world -> check("it is 4 wide", wide.width == 4, wide));
```

A new class needs a row in `SelfTest`, the full run's list, and a name in `SelfTestGroups`, so it can be run alone. Some tests are skipped, depending on
whether Fluidlogged API is there: `-PnoFluidlogged` runs with Core's own waterlogging instead.

Before you commit:

```bash
./gradlew build
./gradlew runServer -Pselftest=all -PselftestOnly=<your groups>
python tools/codecheck/codecheck.py
```

A change that should only make the code easier to read must leave the compiled classes the same. Copy `build/classes/java/main` before it, and compare
with `python tools/codecheck/sameclasses.py <before> <after>`.

Never change a name that worlds, packs or other mods hold: registry names, NBT keys, settings, network messages and their order, and the classes in
[API.md](API.md).

## Words the code uses

| Word | Meaning |
|---|---|
| backport | a mod of the family that brings one update, such as Update Aquatic Backport |
| family | all the backports together with Core |
| modern, today's | the newest Minecraft version the code follows, 26.x |
| P22 | the number of a patch in [PATCHES.md](PATCHES.md) |
| hook | the method that a patch calls |
| look version | the version whose menus and textures the game shows: the newest backport's, or the one a pack picks |
| revision | one version's form of a screen or a texture |
| owner | the backport that registers a block which several need (`ownership`) |
| supplied block | a copy with the right look but little behavior, for when its owner is not installed (`supply`) |
| shared block | a real block that Core registers itself for several backports (`shared`) |
| kept water, holder | water inside a block that is not water, and the block it is in (`waterlog`) |
| drop-in pack, global pack | a data pack in `config/backportcore/datapacks`, for every world |
| world pack | a data pack in a world's own `datapacks` folder |
| pack format | the number in `pack.mcmeta` that says which version a pack was made for |
| flattening | 1.13's change from one block with numbered variants to a block for each. `structure/flattening.txt` translates between the two |
| palette | the list of block names at the start of a structure file |
| extended height | worlds from y -64 to 319, which Caves & Cliffs Backport makes |
| emulated | made from what 1.12.2 has, because it has no such thing itself (`emulated`) |
| MCP name, SRG name | the readable name of a method in development, and the numbered one in a real game |
