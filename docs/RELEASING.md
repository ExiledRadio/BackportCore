# Releasing a family mod

Steps for any release of Backport Core or a backport. The update-notice step is easy to skip, so it comes first.

## 1. Update notices (every release, any mod)

Two places in **Backport Core's repository** say what each family mod's latest version is. Both must name the
version you are about to upload, for every mod in the release, or players are told they are up to date when they
are not (Core 1.4.7 went out with the table still naming Core 1.4.6 and the JSONs Core 1.4.4).

- `src/main/java/com/exiledradio/backportcore/settings/Family.java`, `MEMBERS`: the last argument of each
  `Member` is its latest version. The settings screen's notices fall back to it. It only reaches players in a
  Core release.
- `updates/<modid>.json`: Forge's update JSON, which every family mod's `@Mod(updateJSON)` reads from Core's
  `main` on GitHub at startup. Set `1.12.2-latest`, `1.12.2-recommended` and the `1.12.2` entry to the new
  version. It reaches players as soon as Core's `main` is pushed, with no Core release.

Releasing Core itself counts: its own `backportcore` entry must name the Core version being released.

Check before uploading:

```
grep -n 'new Member' src/main/java/com/exiledradio/backportcore/settings/Family.java
grep -H '1.12.2-latest' updates/*.json
```

Each line should show the version on its way to CurseForge (or the one already live there). Changing
`Family.java` after Core's release jar is built means building Core again, and any change after a release bumps
Core's version.

After the uploads are approved, push Core's `main` so the JSONs go live. Check one:

```
curl -s https://raw.githubusercontent.com/ExiledRadio/BackportCore/main/updates/backportcore.json
```

## 2. Build and test

- Build with `-PdeployDir=` (empty) so nothing installs into a modpack.
- Self-tests from a fresh world (delete the `level-name` world in `eclipse/server.properties` first): `./gradlew
  runServer -Pselftest`, then the client suite (`runClient -Pselftest=client` in Core).
- Build the release jar **after** the last test run: test runs rewrite `build/libs/` with the self-test classes
  in it. The jar must have 0 `/selftest/` entries and SRG (`func_`) names.
- Build from a clean working tree. Uncommitted debug edits end up in the jar.

## Jar names

Every family release jar is `Backport-<Name>-<version>.jar` (`release_jar_name` in each repo's
`gradle.properties`), so the jars sort together in a mods folder. The rename came from a tester's request
on 2026-12-01.

| Mod | Jar |
|---|---|
| Backport Core | `Backport-Core` |
| Update Aquatic | `Backport-UpdateAquatic` |
| Village & Pillage | `Backport-VillageAndPillage` |
| Buzzy Bees | `Backport-BuzzyBees` |
| Nether Update | `Backport-NetherUpdate` |
| Caves & Cliffs | `Backport-CavesAndCliffs` |
| Wild Update | `Backport-WildUpdate` |
| Tricky Trials | `Backport-TrickyTrials` |
| Trails & Tales | `Backport-TrailsAndTales` |
| Game Drops | `Backport-GameDrops` |
| Dynamic Trees - Backport | `Backport-DynamicTrees` |

- **Dev and sources jars keep `mod_archives_name`** (`BackportCore-<version>-dev.jar` and so on), because other
  repos' `deps/` and `compile name:` lines use it.
- **The first release with the new names:** every mod's changelog gets this line: "The jar is now named
  `Backport-<Name>-<version>.jar`. If you install by hand, delete the old `<OldName>-*.jar` first, or Forge
  stops with a duplicate mod error." Mod ids, saves and configs don't change.

## 3. Stage and upload

- `E:\MincraftModding\Releases\<Mod>-<version>\`: the jar, `NOTES.md` (player changelog plus Install), and the
  description and changelog copies. Move older folders to `superseded\`.
- Upload to CurseForge with the previous file's settings (Release, 1.12.2, Forge, Java 8, Client and Server,
  default relations), with `NOTES.md` as the Markdown changelog.
- Core: also a GitHub release `v<version>` with the jar.
- Then step 1's push.
