# Duplicate code and assets across the family (audit, 2026-12-02)

Scope: the ten mods on `release-1128` (Core 1.6.0, C&C 1.3.0, WU 1.3.0, UA, V&P, BB, NU, T&T 1.1.0, TT, GD).
Method: a token-similarity scan of every `src/main/java` file pair across mods (score = shared 5-line shingles over
the smaller file; anything ≥ 0.75 with ≥ 13 shared shingles listed), plus a byte and pixel hash of every asset.
Line counts are the files' lengths on `release-1128`.

Rule recap: one mod owns each feature; every mod works on its own, so a non-owner may carry a copy, and copies drift.
Moving a copy into Core needs the supplied-blocks / debug-stick pattern: one registry name in Core, `MissingMappings`
remaps for every old name (blocks, items, entities, sounds, tiles), lang moved, saved NBT identical.

Risk: **low** = no registry names or saved data involved; **medium** = registry names move (remaps needed, tested
pattern exists); **high** = worldgen or saved data that could change existing worlds or seeds.
Effort: **S** < half a day, **M** 1-2 days, **L** several days with cross-version world tests.

## Done in this round

| Item | Files | Lines removed | Branch |
|---|---|---|---|
| Goat (C&C owner, WU copy) moved into Core as `backportcore:goat` | C&C and WU `goat/EntityGoat` (530/513), `EntityAIGoatRam` (293/293), `EntityAIGoatLongJump` (224/223), `client/ModelGoat` (109/109), `RenderGoat`; 17 sound events, 59+3 oggs and the texture in each; 190 lang lines in each | ~2,300 Java, 2 × 62 oggs | `claude/core-goat` (Core, C&C, WU) |
| T&T `woodcopy` (stripped log copies, dead since Core 1.5.1 owns them) | `woodcopy/` (296 lines), 36 json, 12 textures, 278 lang lines, `tools/woodcopy` | ~680 | `claude/tnt-dead-woodcopy` (T&T) |

The goat copies had drifted both ways: WU's lacked C&C's `setSize` re-centering fix, the walking long jump (1.18.2),
powder snow spawning and baby goats; C&C's lacked 1.19's horn snapping (WU did it by reflection on C&C's goat). The
one goat now has all of it; WU hands Core the horn rule (`Goats.setHornSnapping`), C&C wraps the renderer for babies
(`GoatClient.setWrapper`).

Old spawn eggs: 1.12.2 hatches an egg only by a name in `EntityList.ENTITY_EGGS`, so an egg saved with
`cavesandcliffsbackport:goat` would have stayed blank after the remap. Patch P101 (`ownership/EntityAliases`) makes
`ItemMonsterPlacer.getNamedIdFrom` follow Forge's alias to the current name; the egg's tag is unchanged. It works for
any remapped entity, so later moves (#1) get it for free.

Checked on worlds saved by the `release-1128` mods and opened with this branch (`goatcarry`, a screaming one-horned
named goat with set cooldowns plus a spawn egg in a chest; the goat must save back tag for tag): old C&C alone → new
C&C; old WU alone → new WU; old WU alone → new WU + new C&C; old C&C + old WU → both new. All 14/14.

## Still duplicated (biggest first)

| # | Copy | Mods, files (lines) | Risk | Fix | Effort |
|---|---|---|---|---|---|
| 1 | **Crossbow** (V&P owns, NU copies for piglins) | `ItemCrossbow` 400/391 (0.87), `EntityCrossbowFirework` 266/266 (0.92), `CrossbowClient` 193/186, `Piercing` 152/146 (0.98), `CrossbowEnchantment` 51/51, crossbow arrows | medium: item, entity and enchantment names move; NU's firework entity has no remap path today (see #13) | Core `crossbow/` supplied on request like the goat; remap `netherupdatebackport:crossbow`, `villagerbackport:crossbow`, both firework entities, enchantments (`Enchantment` registry remaps; enchantment ids on items are numeric, check `ench` tags survive) | L |
| 2 | **Babies package** (render wrapper for baby mobs) | C&C, GD, NU, V&P, BB, UA: `BabyRender` 50 ×4 (identical), `BabyWrapper` 92-119, `BabyHeadLayer` 109 ×3, `BabyHumanoidModel` 345/385, `BabyModels` 63-90, `OverlayLayer` 84 | low: client only, no names | Core `client/babies` library; each mod keeps its models, registers through Core | M |
| 3 | **T&T smithing copies** (amethyst/geode/copper for trim materials without C&C/TT) | `smithing/copy/`: `GeodeGenerator` 249 (0.91 vs C&C 248), `noise/ImprovedNoise` 116, `OctaveNoise` 117, `LegacyRandom` 96, `DoubleNoise` 43 (1.00 vs C&C `terrain/core`), `BlockAmethyst`/`Cluster`, `AmethystEvents`, `CopperOreGenerator` 90 (also TT 89), `BlockCopperOre` 51 (also TT 50); ~1,750 lines | high: worldgen; geodes and ore must place identically or seeds change | noise classes first (pure functions, low risk, S); geode/copper blocks as Core supplied blocks + shared generators with a seed-parity self-test | noise S, rest L |
| 4 | **`common/Owners`** | identical core in 8 mods (73-121 lines) | low | Core `ownership/Owners` helper with `present/ours/theirs` and the mod-id constants; each mod keeps a thin wrapper (its own mod id) | S |
| 5 | **Region layer** | C&C `terrain/core/RegionLayer` 208 vs NU `biome/RegionLayer` 209 (0.99) | high: biome placement | shared class in Core, byte-for-byte; seed-parity test before/after | M |
| 6 | **Water mob pathing** | C&C `AxolotlNodeProcessor` 233 / `AxolotlNavigator` 97 vs UA `TurtleNodeProcessor` 236 / `TurtleNavigator` 106 (0.93-0.96) | low | Core `ai/AmphibiousNodeProcessor` | S |
| 7 | **Smithing table container/GUI** | NU `ContainerSmithingTable` 205 vs V&P 205 (0.87), `GuiSmithingTable` | medium: tile/container ids | Core supplied smithing table (Core already draws the preview) | M |
| 8 | **Weathering** (copper oxidation) | C&C `copper/Weathering` 134 vs TT 178 (0.95) | medium: block states | Core `Weathering` helper; blocks stay with their owner | S |
| 9 | **Bamboo** | V&P vs T&T `BlockBamboo`, `BambooFeature` 84/86 (0.94), `JungleBamboo` 67/65 | high: worldgen + block names | Core supplied block + shared feature | M |
| 10 | **Seamless held/item models** | C&C `SeamlessSpyglassModel` 155, V&P `SeamlessItemModel` 152, TT `SeamlessHeldModel` 130 (0.90) | low: client only | Core `client/SeamlessHeldModel` | S |
| 11 | **Small shared helpers** | `CenterSupport` 66 ×3 (C&C/NU/V&P), `AxeStripping` (GD/T&T/TT), `BlockShapedSlab` 159 (GD/TT, 0.78), `SwitchTables` 55 (C&C/UA), sign renderers 118-120 (NU/WU/V&P), `Placement114/115` 49 | low | Core helpers, one per PR | S each |
| 12 | **Sculk sensor** (T&T vs WU), **soul campfire** (NU vs Core campfire), **leaves** (poplar/cherry/pale oak), `DeepslateCopies` in WU (572) vs Core `ModernWall` | medium | case by case; WU's deepslate copies belong with the supplied-blocks move | M-L |
| 13 | **Core `CopyRemapping` has no entity remap** | `ownership/CopyRemapping` handles blocks, items, potions/effects only | medium: any copied entity (NU's crossbow firework) loses its saved entities when the owner takes over | add `MissingMappings<EntityEntry>` with the same owner rules; needed before #1 | S |

## Assets

About 120 MB of duplicate bytes across the family's jars.

| Copy | Size | Risk | Fix | Effort |
|---|---|---|---|---|
| Title panoramas: each mod ships its version's panorama, and Core's `look/<version>` has the same pictures (pixel-identical; the PNGs differ in bytes only) | ~42 MB | low | drop the mods' copies, use Core's. Needs: each mod's `LookFeelSelfTest` and client tests assert mod-namespace faces, the generator tools write them, and `Presentation.panoramas()` lists the duplicates twice in the rotation | M |
| C&C and T&T game music (same 1.18/1.20 tracks) | ~34 MB | low: sound event names | Core sound events + remap of the old sound names (the goat's sound remap is the pattern) | M |
| Goat sounds and texture (C&C/WU) | done | | | |

### Found while auditing (not fixed)

*   **Adding C&C to a WU-only world leaves 32 sound events unmapped**: WU's deepslate copies' sounds
    (`wildupdatebackport:block.deepslate_*`, `polished_deepslate.*`) have no remap when the copies stand aside, so
    Forge reports "Unidentified mapping from registry minecraft:soundevents" and asks to confirm on load. Not caused
    by the goat (its 17 sounds remap; WU's deepslate code is unchanged on this branch). Fix with the deepslate move (#12), or a sound remap to
    C&C's names in WU's `DeepslateCopies` (S).

*   **GD's `lookAndFeel.panorama` toggle does nothing**: Core's `CoreLooks.panoramas()` registers the same
    panorama whenever any backport of that version or newer is installed, so turning GD's off still shows it.
    Decide whether the toggle should mean "not this version's panorama" (then Core must ask the mods) or remove it.
*   **Mixed old/new goat combos** (documented in the changelogs): an older WU (< 1.3.0) with the new C&C has no horn
    snapping (old WU looked up `cavesandcliffsbackport:goat` by reflection); the new WU with an older C&C 1.2.x
    has no horn snapping either (Core steps aside for the old C&C goat, which has no hook). Goats load and work in
    both; only the horn drop is missing.
