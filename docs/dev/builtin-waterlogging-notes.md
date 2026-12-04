# Built-in waterlogging (no Fluidlogged API) — working notes

Task: Core gets its own waterlogging for every world (0-255 and C&C extended -64..319); no mod needs Fluidlogged API (FL);
FL stays supported (soft `after:`). Branch feat/music-split in every repo. Resume from "Progress" below.

## Audit (2026-12-03)
### Hard references to FL
- Core: build.gradle `deobfCompile curse.maven:fluidlogged-api-485654:8445863` (compile only, never shaded);
  mcmod.info `"dependencies": ["fluidlogged_api"]` (informational; CurseForge relation "required");
  @Mod `dependencies = "after:fluidlogged_api@[3.3.3,)"` (soft already).
- Every backport build.gradle: same deobfCompile (dev runs), most with `-PnoFluidlogged` to drop it from run classpaths.
  No backport @Mod/mcmod.info names FL. Villager's build only adds it without -PnoFluidlogged.
- Classes naming FL types (all loaded only by name / when FL present):
  - Core waterlog/fluidlogged/*: FluidloggedWater (WaterBackend), FluidloggedWaterloggable (IFluidloggable bridge, P19 adds it
    to every `implements Waterloggable` class), WaterRules (FluidloggableEvent rules for vanilla blocks, VANILLA/SNEAK/ALWAYS),
    SectionFluidStates (P20: FL store per 16-block section in extended worlds, saves `backportcore:extended` beside FL's `data`).
  - Core asm: WaterloggableTransformer (P19), ExtendedFluidStatesTransformer (P20), FluidDisplaceTransformer (P95, FL's flow vs doors).
  - Wild changes/LeavesWater (FluidloggableEvent, registered if Loader.isModLoaded("fluidlogged_api")).
  - TT asm/DoorWaterTransformer (P25, FL's flow vs TT doors) + PatchCheck list.
  - UA common/fluidlogged/FluidloggedAccess (ShallowWater calls it when Waterlogging.isAvailable()) — MUST change: with a
    built-in backend isAvailable() is true without FL.
  - UA water/client/WaterClient wraps FL's BakedModelFluid by class name (harmless without FL).
- `Waterlogging.isAvailable()` users (mean "blocks can hold water"): Core campfire, sea pickle, SwimMovement; Nether soul
  campfire; Wild sculk vein; C&C LushCaveGenerator, Soil, FluidUpdates, ModernGenerator, CubicGenerator; UA PseudoWater.active(),
  LegacyWater, WaterSpawning, ShallowWater.

### Existing "extended-height waterlogging"
Not standalone: SectionFluidStates is a replacement *store* plugged into FL (IFluidStateCapability), so FL still does
render/flow/buckets/entities. Without FL nothing holds water (WaterBackend.NONE) and KeptWater carries the FL chunk entry
(`ForgeCaps."fluidlogged_api:fluid_states"`) through saves untouched.
FL save format: {version:2, data:[{pos:int(char x|z<<4|y<<8) or long BlockPos, id:"minecraft:water", meta?}],
"backportcore:extended":[same, long pos]}; oldest format: list of {id,pos long}.

### UA pseudo-water (no FL)
PseudoWater.active() = !Waterlogging.isAvailable() at block construction: kelp/seagrass/bubble column ARE water material
with LEVEL 0; coral/fans/conduit get a WATERLOGGED meta bit; SURFACE drawn-only property; ShaderWater (ebd0d1e) tags the
pseudo surface as water for OptiFine. LegacyWater converts pseudo metadata to real water when blocks can hold water
(the same path a user installing FL later takes).

## Design
- `Waterlogging` facade unchanged for mods. Backends: FL (when installed: defer to it, unchanged = safest, no double
  storage), BUILTIN (Core's own, when FL absent and config `waterlogging.builtIn` true, default), NONE (config off).
  `isAvailable()` = blocks can hold water; new `isFluidloggedApi()` = FL installed; new `fluidState(world,pos)`.
- Storage: chunk capability registered under FL's own key `fluidlogged_api:fluid_states`, FL's format (long positions,
  y 0-255 in `data`, others in `backportcore:extended`): FL worlds load natively, worlds saved by Core load in FL again.
  Non-water / flowing entries are kept raw and re-saved. Bitset per section, y -64..319.
- Sync: chunk watch -> full list; each change -> one position to watchers. Client only takes server data (no inference).
- Hooks (coremod, only when FL absent):
  - World.setBlockState head/returns: keep water when a holder replaces a holder or is placed into a source; air into a
    waterlogged spot leaves a water source (flowing_water level 0 with flag 1, so it spreads); flag 32 = dry.
  - Fluid view: in BlockLiquid/BlockDynamicLiquid/BlockFluidRenderer (+ farmland, reeds, concrete powder) every getBlockState
    returns water for a waterlogged position -> flow, source counts, heights, no internal faces.
  - BlockLiquid.shouldSideBeRendered head: water inside a holder hides faces against the holder's own solid faces.
  - Block.isEntityInsideMaterial / isAABBInsideMaterial / isAABBInsideLiquid / getBlockLiquidHeight / getStateAtViewpoint
    heads: swimming, drowning, boats, fog for waterlogged positions.
  - Render: canRenderInLayer (every class declaring it, + Block) also says TRANSLUCENT for holders;
    BlockRendererDispatcher.renderBlock head draws the water (renderBlock(water)) there -> OptiFine pushes water's
    mc_Entity itself (BlockFluidRenderer), skips the holder model when it isn't translucent itself.
  - Water ticks: own per-world queue; NeighborNotifyEvent or new live water -> 5 ticks later spread like a vanilla source
    (reflection on BlockDynamicLiquid's private flow methods), respecting faces (waterFlowsThrough / SOLID faces).
  - Buckets: FillBucketEvent (fill from / empty into holders).
  - Chunk(World, ChunkPrimer, x, z) end: primer water moved into the chunk store.

## Progress (Dec 3, 8:15 PM EST): phase 1 shipped on feat/music-split (1ccdcde)
- Patches P106-P117 (built-in only, none with Fluidlogged API): fluid view, setBlockState, entity hooks, layers, draw,
  faces, model-less holders, sponges (P113), pistons carry water (P114), pathfinding (P115), flowing water stops at
  holders (P116), light (P117 World/Chunk light reads; a block's own getLightOpacity unchanged).
- Buckets (event at LOW priority, after mods' own): empty bucket drains (REQUIRED blocks go with it, as with FL;
  UA cancels for kelp/seagrass); water bucket on a holder already holding water empties, no change; aimed at a solid
  face, it targets the space in front. Dispensers do the same. Block snapshot restore gives water back.
- /backportcore water get|set|count|dump; F3 "Waterlogged:" line.
- Self-tests: builtinwater (55), builtinwaterreload (FL<->Core both ways, extended -60/300, lava kept), waterbench.
  Run with -PnoFluidlogged; extended: -PwithMods=<C&C dev jar> -PwithCoremods=...HeightCorePlugin, level-type
  cavesandcliffs. Use a server-port other than 25565 (other agents run servers).
- Bench (warm): 1,000 kept-water ticks 0.31 ms; fluid view +3-7 ns; change packet 10 B; 512 B per section.
- UA water self-tests: 1058/1058 without FL, 1059/1059 with FL. OptiFine diag rig: all water blue with and without FL.
- Not done: ocean chunk-gen overhead, Celeritas/Nothirium/Vintagium, UA legacy pseudo-water -> built-in conversion
  run on a real old world (mechanism is UA's LegacyWater, keyed on isAvailable()).

## Play-test fixes (2026-12-04, played without Fluidlogged API)
1. Crash: UA merged wip/ua-lookfeel-nofl into feat/music-split (100b678). Scan of non-test code for hard Fluidlogged API refs:
   Core (waterlog/fluidlogged/*, loaded only by name when FL present; WaterloggableTransformer/ExtendedFluidStates check FL first;
   FluidDisplaceTransformer only targets an FL class), UA (FluidloggedAccess behind isFluidloggedApi; WaterClient by class name),
   Wild (LeavesWater registered only if fluidlogged_api loaded), Tricky Trials (string targets only). No unguarded refs found.
2. Sponges: WaterloggingEvent.Drain with Cause.SPONGE. P113 now swaps BlockSponge.absorb's getBlockState for WaterHooks.spongeView,
   which fires Drain when the sponge reaches kept water; cancelled -> block reads dry (not counted, not searched through), and is
   remembered for that world tick so neighbor-update re-absorbs don't re-ask (the earlier StackOverflow). Self-test 14c: cancelled
   (water kept, sponge stays dry, not asked again), allowed (dried, sponge wet). builtinwater 72/72 without FL.
4. Trapdoors (done before leaves): WaterTicks.passes uses 26.3's trapdoor shapes (closed: DOWN or UP by half; open: facing.getOpposite()).
   New P118: BlockDynamicLiquid.updateTick pushes its pos (WaterHooks.enterLiquid/leaveLiquid), and view(access,pos,liquid) hides kept
   water from an adjacent ticking liquid when the holder's face toward it is closed, so water under a closed trapdoor is no longer fed
   from above (the "flows through" bug), and doesn't count it as a source. Self-tests "builtin 16": closed/open/dry-under-source/walled,
   open then close again. builtinwater 85/85 without FL.
3. Leaves: P111 hook (WaterRender.liquidSide) treated leaves' SOLID face shape as hiding their own water, so no water face was drawn.
   New WaterRender.occludesOwnWater: BlockLeaves (vanilla + modded subclasses) never occlude kept water (26.3 noOcclusion).
   Fancy: water visible through leaf gaps; fast: opaque leaf faces cover it, as current Java. OptiFine rig (scene -Drig.scene=leaves,
   rigmod change): before = no blue in waterlogged row; after fancy+diag = blue (water ID) through leaves; fast = covered; no-shader
   fancy = water texture visible. Shots in /workspace/mods/leaves-shots/.
5. Core self-test runner: WaterTests, WaterRuleTests, VanillaWaterTests and DeepWaterTests import Fluidlogged API
   classes and crashed the full suite without it (NoClassDefFoundError on FluidState at DeepWaterTests <clinit>).
   SelfTestRunner now skips those groups when Fluidlogged API is not installed (and skips BuiltinWaterTests when it is),
   and schedules BuiltinWaterTests in the full no-FL suite. BuiltinWaterTests itself is fine: its FlCheck nested class
   is only touched when Fluidlogged API is present.
   Core full suite after that (2026-12-04):
   - Without Fluidlogged API: started clean (no FluidState crash), 3729 pass, 10 fail. Failures: 2x Forge SRG jar missing
     (environmental); 4 tests that still assume Fluidlogged API is installed (dev P1/P2 "beside Fluidlogged API", P20
     "Fluidlogged API not installed", in-water spawning); world/fortress cascading generation (8, 4). Not from the
     play-test waterlogging fixes.
   - With Fluidlogged API: 3827 pass, 3 fail (2x Forge SRG jar, 1 flaky "tick rate 8"). Builtin water tests skipped as intended.
6. UA full suite vs new Core 1.7.0-dev (worktree of UA feat/music-split 100b678, port 25612):
   - Without Fluidlogged API: 19398 pass, 2 fail (map_icons.png; cold ruin predicted ground 19 of 46). LookFeel no longer crashes.
   - With Fluidlogged API: 23075 pass, 2 fail (map_icons.png; [trident] drowned throws hit for 8 (0 of 6) — not a waterlogging failure).
7. Clean release jars (no -Pselftest), on the PC at C:\Users\Radio\Downloads\music-split\ (America/New_York, 6:50 AM):
   - Backport-Core-1.7.0.jar (61,002,193 bytes), SHA-256 23b52087b41ade9ed6ce9b2d06cdef7f5a80d4dd08b11e02c43eae1f773ae706
   - Backport-UpdateAquatic-1.5.0.jar (28,422,123 bytes), SHA-256 17d757db5895e9eeeb6ada2d15c7c72525e0418eb6829311947a73b16394bcef
   Core was split into 30 MB parts, rejoined, hashes matched, parts deleted. V&P jar left untouched.
   BackportCore/eclipse removed after the test runs.
