# Game patches

Backport Core is a normal mod with a small coremod inside. Where Forge has no event for something the backports need, the coremod changes
the game's bytecode while the class loads. This page lists every such patch by its number, the one you find in comments (`P46`) and in the log.

Looking for what Core does to a class, for example because your mod or mixin touches it too? Search this page for the class name.

## How a patch works

* A patch has a **transformer** in `asm/`, which changes the class, and in most cases a **hook**, an ordinary static Java method that holds the
  logic. The transformer only adds or redirects a call.
* The hook gives back 1.12.2's own answer until a backport, a setting or a data pack asks for something else.
* A transformer checks first that the method looks as expected. If another mod changed it, the patch is left out as a whole, 1.12.2's
  behavior stays, and the log says why: `P46 ...: ...; patch skipped, vanilla behavior kept.` `util/PatchCheck` then names the mods that change
  the same class.
* Calls stay in place where possible and only their result is passed on, so that a mixin aimed at the same call still finds it.
* All transformers run in the order of the list in [`BackportCorePlugin`](../src/main/java/com/exiledradio/backportcore/asm/BackportCorePlugin.java),
  after Forge's own renaming and after Fluidlogged API (sorting index 1500). Methods are therefore found by their MCP name in a development
  environment and by their SRG name in a real game.
* [CONTRIBUTING.md](CONTRIBUTING.md#add-a-patch) shows how to add one.

Names below are MCP names. A class without a mod's name in front is Minecraft's or Forge's. Numbers that are missing are not in use. In comments, a number that comes
with a backport's name ("Trails & Tales' P24") is that backport's own patch and not listed here. `PA1` to `PA10` are the entity attributes.

One change has no number: [`asm/SafeWeakMapsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SafeWeakMapsTransformer.java) replaces
`WeakHashMap` in the backports' own classes with Core's `util/SafeWeakMap`, because a mod that ticks mobs on several threads can lock up a plain
one. It changes no class of the game.

## Index by number

| Patch | Subject | Game class and method |
|---|---|---|
| [P1](#p1-movement-in-water) | Movement in water | EntityLivingBase.travel |
| [P2](#p2-sprinting-in-water) | Sprinting in water | EntityPlayerSP.onLivingUpdate |
| [P3](#p3-swimming-and-crawling-limbs) | Swimming and crawling limbs | ModelBiped.setRotationAngles |
| [P4](#p4-the-body-lies-along-the-swim) | The body lies along the swim | RenderPlayer.applyRotations |
| [P5](#p5-the-camera-eases-to-a-new-height) | The camera eases to a new height | EntityRenderer.orientCamera |
| [P6](#p6-title-panorama) | Title panorama | GuiMainMenu.drawScreen |
| [P7](#p7-f3-key-combinations) | F3 key combinations | Minecraft.runTickKeyboard |
| [P8](#p8-biome-search-of-strongholds-and-the-spawn-point) | Biome search of strongholds and the spawn point | BiomeProvider.findBiomePosition |
| [P9](#p9-where-villages-start) | Where villages start | MapGenVillage.canSpawnStructureAtCoords |
| [P10](#p10-similar-biomes) | Similar biomes | GenLayer.biomesEqualOrMesaPlateau |
| [P11](#p11-mountain-edges) | Mountain edges | GenLayerBiomeEdge.canBiomesBeNeighbors |
| [P12](#p12-button-label-colors) | Button label colors | GuiButton.drawButton, GuiButtonExt.drawButton |
| [P13](#p13-drawing-the-chat) | Drawing the chat | GuiIngame.renderGameOverlay, GuiIngameForge.renderChat |
| [P14](#p14-the-chat-screen) | The chat screen | GuiChat.drawScreen, mouseClicked |
| [P15](#p15-sky-color-and-cloud-height) | Sky color and cloud height | RenderGlobal.renderSky, renderClouds, renderCloudsFancy |
| [P16](#p16-fog-color-and-the-cloud-layer) | Fog color and the cloud layer | EntityRenderer.updateFogColor, renderWorldPass |
| [P17](#p17-which-chunks-are-rebuilt-at-once) | Which chunks are rebuilt at once | RenderGlobal.setupTerrain, updateChunks |
| [P18](#p18-terrain-search-in-third-person) | Terrain search in third person | RenderGlobal.setupTerrain |
| [P19](#p19-cores-waterloggable-blocks-for-fluidlogged-api) | Core's waterloggable blocks for Fluidlogged API | every class that implements Core's Waterloggable |
| [P20](#p20-water-outside-y-0-to-255) | Water outside y 0 to 255 | Chunk constructor |
| [P21](#p21-dyed-candles-at-quarks-enchanting-table) | Dyed candles at Quark's enchanting table | Quark: TileMatrixEnchanter.getEnchantPowerAt |
| [P22](#p22-frame-rate-of-menus) | Frame rate of menus | Minecraft.getLimitFramerate |
| [P23](#p23-highlighted-slot) | Highlighted slot | GuiContainer.drawScreen |
| [P24](#p24-sunrise-and-sunset) | Sunrise and sunset | EntityRenderer.updateFogColor, RenderGlobal.renderSky |
| [P25](#p25-clouds-move-with-the-worlds-time) | Clouds move with the world's time | RenderGlobal.renderClouds, renderCloudsFancy |
| [P26](#p26-cloud-distance) | Cloud Distance | RenderGlobal.renderClouds, renderCloudsFancy |
| [P27](#p27-weather-effect-radius) | Weather Effect Radius | EntityRenderer.renderRainSnow |
| [P28](#p28-chunk-fade) | Chunk Fade | ChunkRenderContainer.preRenderChunk, RenderGlobal.renderBlockLayer |
| [P497](#p497-modern-fog-over-the-blocks) | Modern fog over the blocks | RenderGlobal.renderBlockLayer |
| [P498](#p498-no-blue-plane-under-the-horizon) | No blue plane under the horizon | RenderGlobal.renderSky |
| [P29](#p29-title-logo) | Title logo | GuiMainMenu.drawScreen |
| [P30](#p30-f3-and-f3--c-as-key-binds) | F3 and F3 + C as key binds | Minecraft.runTickKeyboard |
| [P31](#p31-menu-backgrounds) | Menu backgrounds | GuiScreen.drawBackground, drawWorldBackground; GuiSlot.drawScreen |
| [P32](#p32-narrator-hotkey) | Narrator hotkey | Minecraft.dispatchKeypresses |
| [P33](#p33-crouching-eye-height) | Crouching eye height | EntityPlayer.getEyeHeight, and that of mods' player classes |
| [P34](#p34-new-map-icons) | New map icons | MapDecoration.render |
| [P35](#p35-torches-on-panes-and-bars) | Torches on panes and bars | BlockPane.canPlaceTorchOnTop (added) |
| [P36](#p36-creature-types-added-late) | Creature types added late | Biome.getSpawnableList |
| [P37](#p37-no-ground-mobs-in-water) | No ground mobs in water | WorldEntitySpawner.canCreatureTypeSpawnBody |
| [P38](#p38-tick-rate) | Tick rate | MinecraftServer.run, updateTimeLightAndEntities |
| [P39](#p39-frozen-ticks) | Frozen ticks | WorldServer.tick; World.updateEntityWithOptionalForce, updateEntities |
| [P40](#p40-the-client-while-time-stands-still) | The client while time stands still | WorldClient.tick; Minecraft.runTick; RenderManager.renderEntityStatic; TileEntityRendererDispatcher.render |
| [P41](#p41-comparator-signal-of-new-discs) | Comparator signal of new discs | BlockJukebox.getComparatorInputOverride |
| [P42](#p42-borderless-fullscreen) | Borderless fullscreen | Minecraft.toggleFullscreen |
| [P43](#p43-a-player-beside-the-map) | A player beside the map | MapData.updateDecorations |
| [P44](#p44-grass-foliage-and-water-colors-of-underground-biomes) | Grass, foliage and water colors of underground biomes | BiomeColorHelper.getColorAtPos |
| [P45](#p45-logos-in-the-mod-list) | Logos in the mod list | GuiModList$Info.drawHeader |
| [P46](#p46-simulation-distance) | Simulation distance | World.updateEntityWithOptionalForce, updateEntities; WorldServer.tickUpdates, updateBlocks |
| [P47](#p47-1193s-creative-tabs) | 1.19.3's creative tabs | GuiContainerCreative: initGui, drawScreen, drawGuiContainerBackgroundLayer, renderToolTip and more |
| [P50](#p50-notification-time) | Notification Time | GuiToast$ToastInstance.render, GuiSubtitleOverlay.renderSubtitles, GuiIngame.updateTick |
| [P51](#p51-quit-shortcuts) | Quit shortcuts | Minecraft.runGameLoop |
| [P52](#p52-sound-device-and-directional-audio) | Sound device and Directional Audio | Paulscode: LibraryLWJGLOpenAL.init |
| [P57](#p57-active-effects-beside-the-inventory) | Active effects beside the inventory | InventoryEffectRenderer.drawScreen |
| [P58](#p58-search-box-of-the-recipe-book) | Search box of the recipe book | GuiRecipeBook.render |
| [P59](#p59-background-of-subtitles) | Background of subtitles | GuiSubtitleOverlay.renderSubtitles |
| [P60](#p60-profiler-pie) | Profiler pie | Minecraft.runGameLoop |
| [P61](#p61-frame-of-a-text-field) | Frame of a text field | GuiTextField.drawTextBox |
| [P62](#p62-handle-of-a-slider) | Handle of a slider | GuiOptionSlider, GuiSlider, GuiScreenOptionsSounds$Button and Forge's GuiSlider: mouseDragged |
| [P65](#p65-261s-lightmap) | 26.1's lightmap | EntityRenderer.updateLightmap |
| [P65B](#p65b-bloodmoons-red-light) | Bloodmoon's red light | Bloodmoon's change to EntityRenderer.updateLightmap |
| [P66](#p66-icon-on-the-recipe-toast) | Icon on the recipe toast | RecipeToast.draw |
| [P67](#p67-moved-render-chunks-are-rebuilt) | Moved render chunks are rebuilt | RenderChunk.setPosition |
| [P68](#p68-biome-blend) | Biome Blend | BiomeColorHelper.getColorAtPos |
| [P68b](#p68b-biome-blend-with-optifine) | Biome Blend with OptiFine | OptiFine: CustomColors.getSmoothColorMultiplier |
| [P70](#p70-portal-wobble) | Portal wobble | EntityRenderer.setupCameraTransform |
| [P71](#p71-entity-distance) | Entity Distance | RenderGlobal.setupTerrain |
| [P73](#p73-tilt-when-hurt) | Tilt when hurt | EntityRenderer.hurtCameraEffect |
| [P74](#p74-glint-on-items) | Glint on items | RenderItem.renderEffect |
| [P75](#p75-glint-on-armor) | Glint on armor | LayerArmorBase.renderEnchantedGlint |
| [P76](#p76-ctrl--pick-block) | Ctrl + pick block | Minecraft.storeTEInStack |
| [P77](#p77-silent-mobs) | Silent mobs | NetHandlerPlayClient, EntityAIBreakDoor, EntityWither, ItemChorusFruit |
| [P78](#p78-the-player-in-the-inventory) | The player in the inventory | GuiInventory and GuiContainerCreative: drawGuiContainerBackgroundLayer |
| [P79](#p79-gliding-straight-up) | Gliding straight up | EntityLivingBase.travel |
| [P80](#p80-vibrations-landing) | Vibrations: landing | Entity.updateFallState |
| [P81](#p81-vibrations-rain-in-a-cauldron) | Vibrations: rain in a cauldron | BlockCauldron.fillWithRain |
| [P82](#p82-vibrations-a-block-destroyed-without-a-player) | Vibrations: a block destroyed without a player | World.destroyBlock |
| [P83](#p83-vibrations-an-item-no-longer-used) | Vibrations: an item no longer used | EntityLivingBase.resetActiveHand |
| [P84](#p84-pistons-and-registered-blocks) | Pistons and registered blocks | BlockPistonBase.canPush |
| [P85](#p85-blocks-broken-by-a-piston) | Blocks broken by a piston | BlockPistonBase.doMove |
| [P86](#p86-enough-players-asleep) | Enough players asleep | WorldServer.areAllPlayersAsleep |
| [P87](#p87-sleeping-players-announced) | Sleeping players announced | WorldServer.updateAllPlayersSleepingFlag |
| [P90](#p90-spawn-rules-before-the-mob-is-made) | Spawn rules before the mob is made | WorldEntitySpawner.findChunksForSpawning |
| [P91](#p91-scheduled-ticks-out-of-range) | Scheduled ticks out of range | WorldServer.tickUpdates, getPendingBlockUpdates |
| [P92](#p92-mouse-cursors) | Mouse cursors | GuiButton.drawButton and every override of it; GuiTextField.drawTextBox; GuiSlot.drawScreen |
| [P93](#p93-which-mod-a-crash-comes-from) | Which mod a crash comes from | CrashReport constructor, saveToFile |
| [P94](#p94-one-toast-for-all-recipes) | One toast for all recipes | RecipeToast.addOrUpdate |
| [P95](#p95-doors-signs-ladders-and-sugar-cane-stop-water) | Doors, signs, ladders and sugar cane stop water | Fluidlogged API: ISpecializedFluidNeighborInfo$Vanilla.canDisplaceI |
| [P96](#p96-new-game-rule-names) | New game rule names | GameRules: the seven methods that take a name |
| [P97](#p97-tile-entities-of-renamed-blocks) | Tile entities of renamed blocks | TileEntity.create |
| [P98](#p98-saved-structures-in-todays-format) | Saved structures in today's format | TemplateManager.writeTemplate |
| [P99](#p99-arrows-and-blocks-of-several-boxes) | Arrows and blocks of several boxes | EntityArrow.onUpdate |
| [P100](#p100-loading-screen-of-a-world) | Loading screen of a world | Minecraft.launchIntegratedServer |
| [P101](#p101-spawn-eggs-of-renamed-entities) | Spawn eggs of renamed entities | ItemMonsterPlacer.getNamedIdFrom |
| [P103](#p103-item-my-hold-model-of-the-pufferfish) | Item My Hold: model of the pufferfish | Item My Hold: HandModelCache |
| [P104](#p104-item-my-hold-movement-of-the-pufferfish) | Item My Hold: movement of the pufferfish | Item My Hold: HeldItemRenderer.isPufferfishItem |
| [P105](#p105-item-my-hold-held-blocks) | Item My Hold: held blocks | Item My Hold: PoseFix.heldState |
| [P106](#p106-neighbors-see-kept-water) | Neighbors see kept water | BlockLiquid, BlockDynamicLiquid, BlockStaticLiquid, BlockFluidRenderer, BlockFarmland, BlockReed and more |
| [P107](#p107-setting-a-block) | Setting a block | World.setBlockState |
| [P108](#p108-entities-in-kept-water) | Entities in kept water | Block.isEntityInsideMaterial, isAABBInsideMaterial, isAABBInsideLiquid, getBlockLiquidHeight and more |
| [P109](#p109-drawing-kept-water-the-layer) | Drawing kept water: the layer | canRenderInLayer in Block and every class that overrides it |
| [P110](#p110-drawing-kept-water-the-block) | Drawing kept water: the block | BlockRendererDispatcher.renderBlock |
| [P111](#p111-drawing-kept-water-the-faces) | Drawing kept water: the faces | BlockLiquid.shouldSideBeRendered |
| [P112](#p112-drawing-kept-water-invisible-blocks) | Drawing kept water: invisible blocks | RenderChunk.rebuildChunk |
| [P113](#p113-sponges) | Sponges | BlockSponge.absorb |
| [P114](#p114-pistons-carry-water) | Pistons carry water | BlockPistonBase.doMove |
| [P115](#p115-paths-through-kelp-and-seagrass) | Paths through kelp and seagrass | SwimNodeProcessor, WalkNodeProcessor |
| [P116](#p116-flowing-water-stops-at-waterloggable-blocks) | Flowing water stops at waterloggable blocks | BlockDynamicLiquid.isBlocked |
| [P117](#p117-kept-water-dims-light) | Kept water dims light | World and Chunk: the light engine's reads of a block's opacity |
| [P118](#p118-water-behind-a-closed-face) | Water behind a closed face | BlockDynamicLiquid.updateTick |
| [P119](#p119-edges-of-textures) | Edges of textures | FaceBakery.makeBakedQuad |
| [P120](#p120-room-around-textures-for-anisotropic-filtering) | Room around textures for Anisotropic filtering | TextureMap.loadTextureAtlas, finishLoading; Stitcher$Holder; Stitcher.getStichSlots and more |
| [P121](#p121-the-same-block-ids-in-every-new-world) | The same block ids in every new world | AutomaticEventSubscriber.inject |
| [P122](#p122-mushroom-blocks-farmland-and-paths-in-the-creative-menu) | Mushroom blocks, farmland and paths in the creative menu | ItemBlock.getSubItems, getTranslationKey |
| [P123](#p123-cores-light-engine) | Core's light engine | World.checkLightFor; Chunk.getLightFor, getLightSubtracted; SPacketChunkData constructor and more |
| [P124](#p124-room-for-mobs-placed-with-new-chunks) | Room for mobs placed with new chunks | WorldEntitySpawner.performWorldGenSpawning |
| [P125](#p125-default-skins) | Default skins | DefaultPlayerSkin.getDefaultSkin, getSkinType |
| [P126](#p126-light-on-slabs-and-stairs) | Light on slabs and stairs | ChunkCache.getLightForExt, World.getLightFromNeighborsFor |
| [P127](#p127-cores-light-engine-instead-of-alfheim-phosphor-and-hesperus) | Core's light engine instead of Alfheim, Phosphor and Hesperus | the mixin configs of those mods; Phosphor: LightingEnginePlugin; World |
| [P128](#p128-tab-completion-cannot-crash-the-game) | Tab completion cannot crash the game | CommandHandler.getTabCompletions |
| [P130](#p130-one-feature-of-another-mod-at-a-time) | One feature of another mod at a time | WorldGenerator classes named with FeatureGates.target: generate |
| [P131](#p131-ice-and-fires-sea-serpent) | Ice and Fire's sea serpent | Ice and Fire: EntitySeaSerpent.isWaterBlock |
| [P132](#p132-world-type-on-open-terrain-generators-screen) | World type on Open Terrain Generator's screen | Open Terrain Generator: KeyEntry.drawEntry, mousePressed; OTGGuiDimensionList.confirmClicked |
| [P133](#p133-smooth-water-colors) | Smooth water colors | BlockFluidRenderer.renderFluid |
| [P134](#p134-infinite-effects) | Infinite effects | PotionEffect.onUpdate; SPacketEntityEffect constructor; Potion.getPotionDurationString |
| [P135](#p135-block-ticks-that-make-chunks) | Block ticks that make chunks | WorldServer.getPendingBlockUpdates |
| [P136](#p136-fancy-block-particles-place-animation) | Fancy Block Particles' place animation | Fancy Block Particles: FBPAnimationDummyBlock.getLightValue, getLightOpacity (added) |
| [P137](#p137-optifine-and-later-resource-packs) | OptiFine and later resource packs | OptiFine: Config.getResourcePacks |
| [P138](#p138-search-past-chunks-that-are-not-built) | Search past chunks that are not built | CompiledChunk.DUMMY.isVisible |
| [P139](#p139-optifines-build-queue) | OptiFine's build queue | OptiFine's RenderGlobal.setupTerrain |
| [P140](#p140-torches-buttons-and-levers-on-more-blocks) | Torches, buttons and levers on more blocks | BlockTorch, BlockButton |
| [P142](#p142-loot-tables-from-data-packs) | Loot tables from data packs | LootTableManager$Loader.load |
| [P143](#p143-advancements-from-data-packs) | Advancements from data packs | AdvancementManager.reload |
| [P144](#p144-which-recipe-wins) | Which recipe wins | CraftingManager.findMatchingRecipe, findMatchingResult, getRemainingItems |
| [P150](#p150-enchantment-values) | Enchantment values | Enchantment and every subclass: getMaxLevel, getMinEnchantability, canApply and the other getters |
| [P151](#p151-enchantment-weight) | Enchantment weight | EnchantmentData constructor |
| [P152](#p152-attacker-and-target) | Attacker and target | EntityPlayer.attackTargetEntityWithCurrentItem, EntityMob.attackEntityAsMob |
| [P153](#p153-item-damage) | Item damage | ItemStack.attemptDamageItem |
| [P155](#p155-recipes-a-client-does-not-know) | Recipes a client does not know | ForgeHooks.sendRecipeBook |
| [P160](#p160-structures-replaced-by-a-data-pack) | Structures replaced by a data pack | every class that defines canSpawnStructureAtCoords or getNearestStructurePos |
| [P165](#p165-score-formats-and-names) | Score formats and names | GuiIngame.renderScoreboard, GuiPlayerTabOverlay.drawScoreboardValues, RenderPlayer.renderEntityName |
| [P166](#p166-damage-statistics) | Damage statistics | EntityPlayer.damageShield, EntityLivingBase.applyPotionDamageCalculations |
| [P170](#p170-triggers-for-data-pack-advancements) | Triggers for data pack advancements | trigger in VillagerTradeTrigger, CuredZombieVillagerTrigger, SummonedEntityTrigger and more |
| [P180](#p180-thrown-projectiles) | Thrown projectiles | EntityThrowable.onUpdate |
| [P181](#p181-ender-pearls-and-their-owner) | Ender pearls and their owner | EntityEnderPearl.onUpdate |
| [P182](#p182-long-names-on-the-scoreboard) | Long names on the scoreboard | Scoreboard.getOrCreateScore, ScoreboardSaveData.readScores, SPacketUpdateScore.readPacketData |
| [P183](#p183-using-the-last-item-of-a-stack) | Using the last item of a stack | ForgeHooks.onPlaceItemIntoWorld |
| [P184](#p184-walking-on-the-bottom-of-water) | Walking on the bottom of water | WalkNodeProcessor.getSafePoint |
| [P185](#p185-iron-golems-fight-back) | Iron golems fight back | EntityAITarget.isSuitableTarget; EntityAIAttackMelee.shouldContinueExecuting, startExecuting, resetTask |
| [P186](#p186-paths-through-open-doors) | Paths through open doors | WalkNodeProcessor.getPathNodeTypeRaw |
| [P187](#p187-mobs-that-open-and-break-doors) | Mobs that open and break doors | EntityAIDoorInteract.getBlockDoor |
| [P190](#p190-the-mod-of-an-enchanted-book) | The mod of an enchanted book | ForgeHooks.getDefaultCreatorModId |
| [P191](#p191-item-frames) | Item frames | EntityHanging.onValidSurface; EntityItemFrame; RenderItemFrame.doRender |
| [P192](#p192-jukebox-power) | Jukebox power | BlockJukebox.canProvidePower, getWeakPower, isSideSolid (added) |
| [P193](#p193-post-effects) | Post effects | EntityRenderer.updateCameraAndRender |
| [P194](#p194-core-shaders-of-resource-packs) | Core shaders of resource packs | RenderGlobal, EntityRenderer, ParticleManager, FontRenderer, RenderItem, GlStateManager and more |
| [P195](#p195-item-models-of-later-packs) | Item models of later packs | RenderItem.getItemModelWithOverrides, renderItem; ForgeHooksClient.shouldCauseReequipAnimation and more |
| [P196](#p196-equippable-items-and-equipment-assets) | Equippable items and equipment assets | EntityLiving, EntityLivingBase, EntityPlayerSP, NetHandlerPlayServer, ItemElytra, ItemStack, Item and more |
| [P200](#p200-items-for-players-without-core) | Items for players without Core | PacketBuffer.writeItemStack |
| [P201](#p201-texts-for-players-without-core) | Texts for players without Core | PacketBuffer.writeTextComponent |
| [P202](#p202-what-a-refused-player-reads) | What a refused player reads | FMLCommonHandler.handleServerHandshake, FMLNetworkHandler.checkModList |
| [P203](#p203-registries-sent-on-joining) | Registries sent on joining | FMLHandshakeServerState (the waiting state) |
| [P210](#p210-advancements-about-features-that-are-off) | Advancements about features that are off | ForgeHooks.loadAdvancements |
| [P211](#p211-fluid-reads-from-two-threads) | Fluid reads from two threads | Fluidlogged API: FluidStateCapabilityVanilla |
| [P214](#p214-water-in-other-mods-models) | Water in other mods' models | FaceBakery.makeBakedQuad, BlockColors.colorMultiplier, ItemColors.colorMultiplier |
| [P230](#p230-volume-of-later-versions-sounds) | Volume of later versions' sounds | SoundManager.getClampedVolume |
| [P231](#p231-which-volume-slider-a-mob-uses) | Which volume slider a mob uses | Entity.getSoundCategory |
| [P232](#p232-sound-of-rain) | Sound of rain | EntityRenderer.addRainParticles |
| [P233](#p233-how-far-thunder-is-heard) | How far thunder is heard | EntityLightningBolt.onUpdate |
| [P260](#p260-biome-numbers-past-255) | Biome numbers past 255 | Chunk; AnvilChunkLoader; FMLContainer; JourneyMap 5: ChunkMD |
| [P270](#p270-teleports-by-an-offset) | Teleports by an offset | NetHandlerPlayClient.handlePlayerPosLook |
| [P271](#p271-moving-on-inside-a-block) | Moving on inside a block | NetHandlerPlayServer.processPlayer |
| [P272](#p272-still-water-stays-still) | Still water stays still | BlockStaticLiquid.neighborChanged |
| [P273](#p273-a-sound-file-that-cannot-be-opened) | A sound file that cannot be opened | Paulscode: CodecJOrbis.readAll, cleanup |
| [P274](#p274-journeymap-new-map-icons) | JourneyMap: new map icons | JourneyMap 6: TextureCache |
| [P275](#p275-journeymap-faces-of-mobs) | JourneyMap: faces of mobs | JourneyMap 6: EntityHelper, MobIconCache |
| [P336](#p336-entity-searches-in-huge-boxes) | Entity searches in huge boxes | World.getEntitiesInAABBexcluding, World.getEntitiesWithinAABB |
| [P360](#p360-thousands-of-advancements-under-one-root) | Thousands of advancements under one root | PlayerAdvancements.ensureVisibility |
| [P361](#p361-the-start-of-the-game) | The start of the game | Forge: SplashProgress$2.run |
| [P437](#p437-mo-bends-and-cores-poses) | Mo' Bends and Core's poses | Mo' Bends: EntityRenderHandler |
| [P470](#p470-the-start-on-android-launchers) | The start on Android launchers | Forge: FMLClientHandler, SplashProgress |
| [P471](#p471-a-mods-packet-for-the-host-of-a-lan-world) | A mod's packet for the host of a LAN world | NetHandlerPlayServer.sendPacket |
| [P472](#p472-banner-patterns-and-map-markers-added-late) | Banner patterns and map markers added late | BannerPattern, MapDecoration.Type |
| [P473](#p473-dimensions-from-data-packs) | Dimensions from data packs | WorldServer.createChunkProvider |
| [P474](#p474-liquids-move-in-and-out-of-blocks) | Liquids move in and out of blocks | BlockDynamicLiquid, BlockFluidBase, BlockFluidClassic, BlockFluidFinite and every class below them |
| [P475](#p475-lava-beside-kept-water) | Lava beside kept water | BlockLiquid.checkForMixing |
| [P476](#p476-kept-lava-glows) | Kept lava glows | World, Phosphor's and Alfheim's LightingEngine: the reads of a block's light |
| [P477](#p477-kept-fluids-touch-entities) | Kept fluids touch entities | Entity.doBlockCollisions |
| [P478](#p478-wet-blocks-do-not-burn) | Wet blocks do not burn | BlockFire |
| [P479](#p479-containers-and-pumps) | Containers and pumps | Forge: FluidUtil.getFluidHandler, tryPickUpFluid, tryPlaceFluid |
| [P480](#p480-redstone-power-of-kept-fluids) | Redstone power of kept fluids | World.getRedstonePower |
| [P481](#p481-liquids-in-structure-blocks) | Liquids in structure blocks | Template: takeBlocksFromWorld, writeToNBT, read, addBlocksToWorld |
| [P482](#p482-liquids-and-clone) | Liquids and /clone | CommandClone.execute |
| [P483](#p483-faces-of-a-kept-fluid) | Faces of a kept fluid | BlockFluidBase.shouldSideBeRendered |
| [P484](#p484-the-fluid-that-ticks) | The fluid that ticks | BlockFluidClassic.updateTick, BlockFluidFinite.updateTick |
| [P485](#p485-walls-of-116s-shape) | Walls of 1.16's shape | BlockWall: getActualState, getBoundingBox, getExtendedState |
| [PA1](#pa1-scale-the-box) | Scale: the box | Entity.setSize |
| [PA2](#pa2-scale-eye-height) | Scale: eye height | getEyeHeight in Entity and every subclass |
| [PA3](#pa3-gravity) | Gravity | EntityLivingBase.travel |
| [PA4](#pa4-water-movement-efficiency) | Water movement efficiency | EntityLivingBase.travel |
| [PA5](#pa5-oxygen-bonus) | Oxygen bonus | EntityLivingBase.decreaseAirSupply |
| [PA6](#pa6-burning-time) | Burning time | EnchantmentProtection.getFireTimeForEntity |
| [PA7](#pa7-movement-efficiency) | Movement efficiency | BlockSoulSand.onEntityCollision |
| [PA8](#pa8-entity-reach-on-the-server) | Entity reach on the server | NetHandlerPlayServer.processUseEntity |
| [PA9](#pa9-entity-reach-on-the-client) | Entity reach on the client | EntityRenderer.getMouseOver |
| [PA10](#pa10-sneaking-speed) | Sneaking speed | MovementInputFromOptions.updatePlayerMoveState |

## Player movement and poses

### P1: Movement in water

* **Where:** EntityLivingBase.travel
* **What and why:** A swimming player's vertical motion turns toward the look, sprinting in water slows by 0.9 instead of 0.8, and water pulls down less (not at all while sprinting), as in 1.13 and 1.14. Forge fires no event inside `travel`; a tick event would act a tick late or after the collisions.
* **Transformer:** [`asm/WaterTravelTransformer`](../src/main/java/com/exiledradio/backportcore/asm/WaterTravelTransformer.java). **Hooks:** [`pose/MovementHooks`](../src/main/java/com/exiledradio/backportcore/pose/MovementHooks.java)

### P2: Sprinting in water

* **Where:** EntityPlayerSP.onLivingUpdate
* **What and why:** One call before `super.onLivingUpdate()`, after vanilla's own sprint and flight checks. There a backport's rules decide whether the player starts sprinting in water, keeps sprinting at a wall while swimming, and sinks while sneaking.
* **Transformer:** [`asm/PlayerSprintTransformer`](../src/main/java/com/exiledradio/backportcore/asm/PlayerSprintTransformer.java). **Hooks:** [`pose/client/ClientHooks`](../src/main/java/com/exiledradio/backportcore/pose/client/ClientHooks.java)

### P3: Swimming and crawling limbs

* **Where:** ModelBiped.setRotationAngles
* **What and why:** Four calls that remember the head's angle, blend it, and add the swim stroke to arms and legs as 1.14's `BipedModel` does. It is done in the shared biped model so that armor follows the body.
* **Transformer:** [`asm/BipedAnglesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BipedAnglesTransformer.java). **Hooks:** [`pose/client/ClientHooks`](../src/main/java/com/exiledradio/backportcore/pose/client/ClientHooks.java)

### P4: The body lies along the swim

* **Where:** RenderPlayer.applyRotations
* **What and why:** A swimming or crawling player's body is turned along the look, inside the renderer's own matrix, so that the name tag and the shadow stay where they were.
* **Transformer:** [`asm/PlayerRotationsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/PlayerRotationsTransformer.java). **Hooks:** [`pose/client/ClientHooks`](../src/main/java/com/exiledradio/backportcore/pose/client/ClientHooks.java)

### P5: The camera eases to a new height

* **Where:** EntityRenderer.orientCamera
* **What and why:** The camera glides to the new eye height over a few ticks instead of jumping, as 1.14's. Picking blocks and mobs still uses the real eye height.
* **Transformer:** [`asm/CameraHeightTransformer`](../src/main/java/com/exiledradio/backportcore/asm/CameraHeightTransformer.java). **Hooks:** [`pose/client/ClientHooks`](../src/main/java/com/exiledradio/backportcore/pose/client/ClientHooks.java)

### P18: Terrain search in third person

* **Where:** RenderGlobal.setupTerrain
* **What and why:** The search for visible terrain starts at the camera, as in 1.14, instead of at the player's eyes. Otherwise a camera behind a low swimmer could look into terrain that was never drawn.
* **Transformer:** [`asm/CameraTerrainTransformer`](../src/main/java/com/exiledradio/backportcore/asm/CameraTerrainTransformer.java). **Hooks:** [`pose/client/ClientHooks`](../src/main/java/com/exiledradio/backportcore/pose/client/ClientHooks.java)

### P33: Crouching eye height

* **Where:** EntityPlayer.getEyeHeight, and that of mods' player classes
* **What and why:** With 1.14's short crouch on, the eyes are at 1.27 whenever the player is in the 1.5-block box, also when a low ceiling and not the key holds them down. A mod's own player class with a `getEyeHeight` of its own (Galacticraft's) gets the same.
* **Transformer:** [`asm/EyeHeightTransformer`](../src/main/java/com/exiledradio/backportcore/asm/EyeHeightTransformer.java). **Hooks:** [`pose/MovementHooks`](../src/main/java/com/exiledradio/backportcore/pose/MovementHooks.java)

### P79: Gliding straight up

* **Where:** EntityLivingBase.travel
* **What and why:** Adds 1.16.5's test for a horizontal look of length 0 to the elytra code. With OptiFine's Fast Math the division gave a position that is not a number, and the server kicked the player with "Invalid move player packet received".
* **Transformer:** [`asm/ElytraLookUpTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ElytraLookUpTransformer.java). No hook: the change is in the bytecode alone.

### P270: Teleports by an offset

* **Where:** NetHandlerPlayClient.handlePlayerPosLook
* **What and why:** `/tp @s ~ ~-0.0001 ~` no longer makes the view jump. The last tick's position, which the view is drawn from, moves along by the same offset, as since 1.21.2.
* **Transformer:** [`asm/RelativeTeleportTransformer`](../src/main/java/com/exiledradio/backportcore/asm/RelativeTeleportTransformer.java). **Hooks:** [`mechanics/client/RelativeTeleport`](../src/main/java/com/exiledradio/backportcore/mechanics/client/RelativeTeleport.java)

### P271: Moving on inside a block

* **Where:** NetHandlerPlayServer.processPlayer
* **What and why:** A player who is already inside a block may keep moving in it, as on today's server. 1.12.2 set them back; data packs that sink players through a floor need this. Not for a player whose gravity another mod has turned.
* **Transformer:** [`asm/InsideBlocksTransformer`](../src/main/java/com/exiledradio/backportcore/asm/InsideBlocksTransformer.java). **Hooks:** [`mechanics/InsideBlocks`](../src/main/java/com/exiledradio/backportcore/mechanics/InsideBlocks.java)

### P437: Mo' Bends and Core's poses

* **Where:** Mo' Bends: EntityRenderHandler
* **What and why:** Mo' Bends knows no swimming pose and drew swimmers standing up near the surface. A player who swims, crawls or spins is left to Core for that draw.
* **Transformer:** [`asm/MoBendsPosesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/MoBendsPosesTransformer.java). **Hooks:** [`pose/client/MoBendsPoses`](../src/main/java/com/exiledradio/backportcore/pose/client/MoBendsPoses.java)

## Entity attributes

### PA1: Scale: the box

* **Where:** Entity.setSize
* **What and why:** The size asked for is multiplied by the entity's scale.
* **Transformer:** [`asm/AttributesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/AttributesTransformer.java). **Hooks:** [`attribute/AttributeHooks`](../src/main/java/com/exiledradio/backportcore/attribute/AttributeHooks.java)

### PA2: Scale: eye height

* **Where:** getEyeHeight in Entity and every subclass
* **What and why:** The eye height is worked out at the unscaled height and then scaled once.
* **Transformer:** [`asm/AttributesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/AttributesTransformer.java). **Hooks:** [`attribute/AttributeHooks`](../src/main/java/com/exiledradio/backportcore/attribute/AttributeHooks.java)

### PA3: Gravity

* **Where:** EntityLivingBase.travel
* **What and why:** The constants for falling, gliding, lava and water follow the gravity attribute.
* **Transformer:** [`asm/AttributesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/AttributesTransformer.java). **Hooks:** [`attribute/AttributeHooks`](../src/main/java/com/exiledradio/backportcore/attribute/AttributeHooks.java)

### PA4: Water movement efficiency

* **Where:** EntityLivingBase.travel
* **What and why:** The attribute is added to Depth Strider.
* **Transformer:** [`asm/AttributesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/AttributesTransformer.java). **Hooks:** [`attribute/AttributeHooks`](../src/main/java/com/exiledradio/backportcore/attribute/AttributeHooks.java)

### PA5: Oxygen bonus

* **Where:** EntityLivingBase.decreaseAirSupply
* **What and why:** The attribute decides how often a breath is used up, together with Respiration.
* **Transformer:** [`asm/AttributesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/AttributesTransformer.java). **Hooks:** [`attribute/AttributeHooks`](../src/main/java/com/exiledradio/backportcore/attribute/AttributeHooks.java)

### PA6: Burning time

* **Where:** EnchantmentProtection.getFireTimeForEntity
* **What and why:** The attribute changes how long an entity burns, together with Fire Protection.
* **Transformer:** [`asm/AttributesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/AttributesTransformer.java). **Hooks:** [`attribute/AttributeHooks`](../src/main/java/com/exiledradio/backportcore/attribute/AttributeHooks.java)

### PA7: Movement efficiency

* **Where:** BlockSoulSand.onEntityCollision
* **What and why:** The attribute weakens the slowdown of soul sand.
* **Transformer:** [`asm/AttributesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/AttributesTransformer.java). **Hooks:** [`attribute/AttributeHooks`](../src/main/java/com/exiledradio/backportcore/attribute/AttributeHooks.java)

### PA8: Entity reach on the server

* **Where:** NetHandlerPlayServer.processUseEntity
* **What and why:** The distance at which the server accepts a hit or a use follows the attribute.
* **Transformer:** [`asm/AttributesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/AttributesTransformer.java). **Hooks:** [`attribute/AttributeHooks`](../src/main/java/com/exiledradio/backportcore/attribute/AttributeHooks.java)

### PA9: Entity reach on the client

* **Where:** EntityRenderer.getMouseOver
* **What and why:** The distance at which the crosshair finds an entity follows the attribute.
* **Transformer:** [`asm/AttributesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/AttributesTransformer.java). **Hooks:** [`attribute/client/AttributeClient`](../src/main/java/com/exiledradio/backportcore/attribute/client/AttributeClient.java)

### PA10: Sneaking speed

* **Where:** MovementInputFromOptions.updatePlayerMoveState
* **What and why:** The 0.3 of sneaking follows the attribute.
* **Transformer:** [`asm/AttributesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/AttributesTransformer.java). **Hooks:** [`attribute/client/AttributeClient`](../src/main/java/com/exiledradio/backportcore/attribute/client/AttributeClient.java)

## Mobs and other entities

### P77: Silent mobs

* **Where:** NetHandlerPlayClient, EntityAIBreakDoor, EntityWither, ItemChorusFruit
* **What and why:** 1.12.2 still made some sounds for silent mobs: picking up an item, breaking a door, the wither breaking blocks, chorus fruit. With a 26.4 backport they are quiet, as 26.4 fixed it.
* **Transformer:** [`asm/SilentSoundsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SilentSoundsTransformer.java). **Hooks:** [`mechanics/SilentSounds`](../src/main/java/com/exiledradio/backportcore/mechanics/SilentSounds.java), [`mechanics/client/SilentSoundsClient`](../src/main/java/com/exiledradio/backportcore/mechanics/client/SilentSoundsClient.java)

### P180: Thrown projectiles

* **Where:** EntityThrowable.onUpdate
* **What and why:** Snowballs, eggs, potions and ender pearls move and look for blocks in the order of today's `ThrowableProjectile.tick`. The game's own `rayTraceBlocks` call stays in place and only its result goes through a hook, because Aqua Acrobatics redirects that call.
* **Transformer:** [`asm/ThrowableTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ThrowableTransformer.java). **Hooks:** [`pearl/ThrowableHooks`](../src/main/java/com/exiledradio/backportcore/pearl/ThrowableHooks.java)

### P181: Ender pearls and their owner

* **Where:** EntityEnderPearl.onUpdate
* **What and why:** The thrower is found by UUID each tick, so that a pearl still belongs to a player who left and came back. Stasis chambers need this.
* **Transformer:** [`asm/ThrowableTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ThrowableTransformer.java). **Hooks:** [`pearl/EnderPearls`](../src/main/java/com/exiledradio/backportcore/pearl/EnderPearls.java)

### P184: Walking on the bottom of water

* **Where:** WalkNodeProcessor.getSafePoint
* **What and why:** A mob that cannot swim, such as an iron golem, gets a path along the ground under the water. 1.12.2 leads it over the surface, where it sinks and then turns in place below a point it never reaches.
* **Transformer:** [`asm/WaterFloorPathTransformer`](../src/main/java/com/exiledradio/backportcore/asm/WaterFloorPathTransformer.java). **Hooks:** [`entity/WaterFloorPath`](../src/main/java/com/exiledradio/backportcore/entity/WaterFloorPath.java)

### P185: Iron golems fight back

* **Where:** EntityAITarget.isSuitableTarget; EntityAIAttackMelee.shouldContinueExecuting, startExecuting, resetTask
* **What and why:** A golem fights whoever hits it, however far its village is, and without a wait of up to a second left over from its last fight.
* **Transformer:** [`asm/GolemFightTransformer`](../src/main/java/com/exiledradio/backportcore/asm/GolemFightTransformer.java). **Hooks:** [`entity/GolemFight`](../src/main/java/com/exiledradio/backportcore/entity/GolemFight.java)

### P186: Paths through open doors

* **Where:** WalkNodeProcessor.getPathNodeTypeRaw
* **What and why:** Mobs plan paths through doors that are open, and a door that opens by hand (copper) counts as a wooden one.
* **Transformer:** [`asm/DoorPathTransformer`](../src/main/java/com/exiledradio/backportcore/asm/DoorPathTransformer.java). **Hooks:** [`entity/DoorPath`](../src/main/java/com/exiledradio/backportcore/entity/DoorPath.java)

### P187: Mobs that open and break doors

* **Where:** EntityAIDoorInteract.getBlockDoor
* **What and why:** The same rule for villagers, who open doors, and for zombies and vindicators, who break them.
* **Transformer:** [`asm/DoorPathTransformer`](../src/main/java/com/exiledradio/backportcore/asm/DoorPathTransformer.java). **Hooks:** [`entity/DoorPath`](../src/main/java/com/exiledradio/backportcore/entity/DoorPath.java)

### P191: Item frames

* **Where:** EntityHanging.onValidSurface; EntityItemFrame; RenderItemFrame.doRender
* **What and why:** Adds the `Fixed` and `Invisible` tags of 1.16: a fixed frame stays where it is, and an invisible one draws only its item. Structures and commands made for later versions use both.
* **Transformer:** [`asm/ItemFrameTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ItemFrameTransformer.java). **Hooks:** [`entity/HangingRules`](../src/main/java/com/exiledradio/backportcore/entity/HangingRules.java), [`entity/client/InvisibleFrames`](../src/main/java/com/exiledradio/backportcore/entity/client/InvisibleFrames.java)

### P231: Which volume slider a mob uses

* **Where:** Entity.getSoundCategory
* **What and why:** A mob whose sounds moved to another slider in a later version uses that one.
* **Transformer:** [`asm/SoundLevelsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SoundLevelsTransformer.java). **Hooks:** [`sound/ModernSounds`](../src/main/java/com/exiledradio/backportcore/sound/ModernSounds.java)

### P336: Entity searches in huge boxes

* **Where:** World.getEntitiesInAABBexcluding, World.getEntitiesWithinAABB
* **What and why:** 1.12.2 looks through every chunk position in the box, loaded or not, so a mod's endless box froze the game. A box wider than 1,024 blocks is cut to the area where entities are.
* **Transformer:** [`asm/EntitySearchTransformer`](../src/main/java/com/exiledradio/backportcore/asm/EntitySearchTransformer.java). **Hooks:** [`entity/EntityBoxes`](../src/main/java/com/exiledradio/backportcore/entity/EntityBoxes.java)

## Items, equipment and effects

### P101: Spawn eggs of renamed entities

* **Where:** ItemMonsterPlacer.getNamedIdFrom
* **What and why:** An egg saved with an entity's old name still works. The tag of the egg is not changed.
* **Transformer:** [`asm/SpawnEggAliasTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SpawnEggAliasTransformer.java). **Hooks:** [`ownership/EntityAliases`](../src/main/java/com/exiledradio/backportcore/ownership/EntityAliases.java)

### P134: Infinite effects

* **Where:** PotionEffect.onUpdate; SPacketEntityEffect constructor; Potion.getPotionDurationString
* **What and why:** 1.19.4's infinite effects: the duration does not count down, is sent to the client as infinite, and is shown as an infinity sign from the 1.19.4 look on.
* **Transformer:** [`asm/InfiniteEffectsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/InfiniteEffectsTransformer.java). **Hooks:** [`command/InfiniteEffects`](../src/main/java/com/exiledradio/backportcore/command/InfiniteEffects.java), [`presentation/client/EffectDurations`](../src/main/java/com/exiledradio/backportcore/presentation/client/EffectDurations.java)

### P190: The mod of an enchanted book

* **Where:** ForgeHooks.getDefaultCreatorModId
* **What and why:** The backports' enchantments keep their `minecraft:` ids, so Forge named Minecraft as their mod. The book now names the backport.
* **Transformer:** [`asm/CreatorModTransformer`](../src/main/java/com/exiledradio/backportcore/asm/CreatorModTransformer.java). **Hooks:** [`enchantment/EnchantmentOwner`](../src/main/java/com/exiledradio/backportcore/enchantment/EnchantmentOwner.java)

### P196: Equippable items and equipment assets

* **Where:** EntityLiving, EntityLivingBase, EntityPlayerSP, NetHandlerPlayServer, ItemElytra, ItemStack, Item, ItemArmor, BlockDispenser, ArmorProperties, AbstractHorse, EntityHorse, EntityLlama, ContainerHorseInventory and the armor, elytra, head, saddle, llama and cape layers
* **What and why:** An item with a `minecraft:equippable` or `glider` component can be worn, glided with, dispensed and put on animals, and is drawn as the resource pack's equipment asset says. A stack without them is left to 1.12.2. `ArmorProperties.applyArmor` keeps its `damageItem` calls, because Better Hurt Timer and Worse Hurt Timer redirect them.
* **Transformer:** [`asm/EquippablesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/EquippablesTransformer.java). **Hooks:** [`worn/Equippables`](../src/main/java/com/exiledradio/backportcore/worn/Equippables.java), [`worn/AnimalGear`](../src/main/java/com/exiledradio/backportcore/worn/AnimalGear.java), [`worn/client/WornEquipment`](../src/main/java/com/exiledradio/backportcore/worn/client/WornEquipment.java)

## Enchantments from data packs

### P150: Enchantment values

* **Where:** Enchantment and every subclass: getMaxLevel, getMinEnchantability, canApply and the other getters
* **What and why:** The value a getter returns passes through a hook, which changes it only where a data pack changed that field. Mods override these getters, so every subclass is patched.
* **Transformer:** [`asm/EnchantmentsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/EnchantmentsTransformer.java). **Hooks:** [`enchantment/EnchantmentHooks`](../src/main/java/com/exiledradio/backportcore/enchantment/EnchantmentHooks.java)

### P151: Enchantment weight

* **Where:** EnchantmentData constructor
* **What and why:** The weight used by the enchanting table and loot can come from a data pack.
* **Transformer:** [`asm/EnchantmentsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/EnchantmentsTransformer.java). **Hooks:** [`enchantment/EnchantmentHooks`](../src/main/java/com/exiledradio/backportcore/enchantment/EnchantmentHooks.java)

### P152: Attacker and target

* **Where:** EntityPlayer.attackTargetEntityWithCurrentItem, EntityMob.attackEntityAsMob
* **What and why:** The hooks learn who hits whom while damage bonuses are added up, for effects that test the target.
* **Transformer:** [`asm/EnchantmentsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/EnchantmentsTransformer.java). **Hooks:** [`enchantment/EnchantmentHooks`](../src/main/java/com/exiledradio/backportcore/enchantment/EnchantmentHooks.java)

### P153: Item damage

* **Where:** ItemStack.attemptDamageItem
* **What and why:** The damage an item takes passes through the pack's effects first (`item_damage`, as Unbreaking).
* **Transformer:** [`asm/EnchantmentsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/EnchantmentsTransformer.java). **Hooks:** [`enchantment/EnchantmentHooks`](../src/main/java/com/exiledradio/backportcore/enchantment/EnchantmentHooks.java)

## Blocks

### P35: Torches on panes and bars

* **Where:** BlockPane.canPlaceTorchOnTop (added)
* **What and why:** Torches stand on glass panes and iron bars, as since 1.14.3, once a backport turns that on.
* **Transformer:** [`asm/PaneTorchTransformer`](../src/main/java/com/exiledradio/backportcore/asm/PaneTorchTransformer.java). **Hooks:** [`mechanics/BlockRules`](../src/main/java/com/exiledradio/backportcore/mechanics/BlockRules.java)

### P41: Comparator signal of new discs

* **Where:** BlockJukebox.getComparatorInputOverride
* **What and why:** 1.12.2 works out the signal from its own list of discs. A disc registered with Core gives the signal it has today.
* **Transformer:** [`asm/JukeboxSignalTransformer`](../src/main/java/com/exiledradio/backportcore/asm/JukeboxSignalTransformer.java). **Hooks:** [`mechanics/JukeboxSignal`](../src/main/java/com/exiledradio/backportcore/mechanics/JukeboxSignal.java)

### P84: Pistons and registered blocks

* **Where:** BlockPistonBase.canPush
* **What and why:** A piston may move a block with a tile entity if the block's mod registered it for that.
* **Transformer:** [`asm/PistonTransformer`](../src/main/java/com/exiledradio/backportcore/asm/PistonTransformer.java). **Hooks:** [`mechanics/PistonRules`](../src/main/java/com/exiledradio/backportcore/mechanics/PistonRules.java)

### P85: Blocks broken by a piston

* **Where:** BlockPistonBase.doMove
* **What and why:** A block a piston destroys gets 1.21.5's breaking effects besides its drop.
* **Transformer:** [`asm/PistonTransformer`](../src/main/java/com/exiledradio/backportcore/asm/PistonTransformer.java). **Hooks:** [`mechanics/PistonRules`](../src/main/java/com/exiledradio/backportcore/mechanics/PistonRules.java)

### P97: Tile entities of renamed blocks

* **Where:** TileEntity.create
* **What and why:** When a block moves between Core's copy and its owner's, the id its tile entity was saved under is changed as well. Forge has no missing-mapping event for tile entities.
* **Transformer:** [`asm/TileIdsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/TileIdsTransformer.java). **Hooks:** [`supply/tile/TileIds`](../src/main/java/com/exiledradio/backportcore/supply/tile/TileIds.java)

### P99: Arrows and blocks of several boxes

* **Where:** EntityArrow.onUpdate
* **What and why:** Arrows hit and stick to the real shape of a `ShapedBlock` instead of the one box 1.12.2 knows.
* **Transformer:** [`asm/ArrowShapesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ArrowShapesTransformer.java). **Hooks:** [`shape/ShapeHooks`](../src/main/java/com/exiledradio/backportcore/shape/ShapeHooks.java)

### P140: Torches, buttons and levers on more blocks

* **Where:** BlockTorch, BlockButton
* **What and why:** They can go on the sides of glass, glowstone, ice, sea lanterns, beacons and leaves, as since 1.13.
* **Transformer:** [`asm/AttachToFullBlocksTransformer`](../src/main/java/com/exiledradio/backportcore/asm/AttachToFullBlocksTransformer.java). **Hooks:** [`block/AttachToFullBlocks`](../src/main/java/com/exiledradio/backportcore/block/AttachToFullBlocks.java)

### P192: Jukebox power

* **Where:** BlockJukebox.canProvidePower, getWeakPower, isSideSolid (added)
* **What and why:** A jukebox gives a redstone signal of 15 while it plays, as today's does.
* **Transformer:** [`asm/JukeboxSignalTransformer`](../src/main/java/com/exiledradio/backportcore/asm/JukeboxSignalTransformer.java). **Hooks:** [`mechanics/Jukeboxes`](../src/main/java/com/exiledradio/backportcore/mechanics/Jukeboxes.java)

## Water and waterlogging

### P19: Core's waterloggable blocks for Fluidlogged API

* **Where:** every class that implements Core's Waterloggable
* **What and why:** With Fluidlogged API installed the class also gets Fluidlogged API's interface. The backports therefore need no reference to it in their source and load without it.
* **Transformer:** [`asm/WaterloggableTransformer`](../src/main/java/com/exiledradio/backportcore/asm/WaterloggableTransformer.java). **Hooks:** [`waterlog/fluidlogged/FluidloggedWaterloggable`](../src/main/java/com/exiledradio/backportcore/waterlog/fluidlogged/FluidloggedWaterloggable.java)

### P20: Water outside y 0 to 255

* **Where:** Chunk constructor
* **What and why:** Fluidlogged API stores heights in eight bits. In Caves & Cliffs Backport's taller worlds a chunk gets a store with one container per section. Only with both mods installed.
* **Transformer:** [`asm/ExtendedFluidStatesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ExtendedFluidStatesTransformer.java). **Hooks:** [`waterlog/fluidlogged/SectionFluidStates`](../src/main/java/com/exiledradio/backportcore/waterlog/fluidlogged/SectionFluidStates.java)

### P95: Doors, signs, ladders and sugar cane stop water

* **Where:** Fluidlogged API: ISpecializedFluidNeighborInfo$Vanilla.canDisplaceI
* **What and why:** Fluidlogged API 3.3.3 has vanilla's check the wrong way round, so water washed these blocks away when they were dry.
* **Transformer:** [`asm/FluidDisplaceTransformer`](../src/main/java/com/exiledradio/backportcore/asm/FluidDisplaceTransformer.java). No hook: the change is in the bytecode alone.

### P106: Neighbors see kept water

* **Where:** BlockLiquid, BlockDynamicLiquid, BlockStaticLiquid, BlockFluidRenderer, BlockFarmland, BlockReed, BlockConcretePowder, BlockLilyPad, BlockSponge, ItemLilyPad, ItemGlassBottle
* **What and why:** P106 to P118 are Core's built-in waterlogging, which keeps water beside a block. They are not applied when Fluidlogged API is installed. In these methods a block that keeps water reads as still water.
* **Transformer:** [`asm/BuiltinWaterTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BuiltinWaterTransformer.java). **Hooks:** [`waterlog/builtin/WaterHooks`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/WaterHooks.java)

### P107: Setting a block

* **Where:** World.setBlockState
* **What and why:** Called before and after a block is set, so that its water stays, moves or goes. `P107b` (`WorldClient.invalidateRegionAndSetBlock`) tells the server's changes from the client's own, and `P107c` (`ForgeHooks.onBlockBreakEvent`) shows the water at once when a block is broken.
* **Transformer:** [`asm/BuiltinWaterTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BuiltinWaterTransformer.java). **Hooks:** [`waterlog/builtin/WaterHooks`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/WaterHooks.java)

### P108: Entities in kept water

* **Where:** Block.isEntityInsideMaterial, isAABBInsideMaterial, isAABBInsideLiquid, getBlockLiquidHeight, getStateAtViewpoint, modifyAcceleration
* **What and why:** Swimming, drowning, currents and the view under water work inside a waterlogged block.
* **Transformer:** [`asm/BuiltinWaterTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BuiltinWaterTransformer.java). **Hooks:** [`waterlog/builtin/WaterHooks`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/WaterHooks.java)

### P109: Drawing kept water: the layer

* **Where:** canRenderInLayer in Block and every class that overrides it
* **What and why:** A block that keeps water is also drawn in the water's layer.
* **Transformer:** [`asm/BuiltinWaterTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BuiltinWaterTransformer.java). **Hooks:** [`waterlog/builtin/client/WaterRender`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/client/WaterRender.java)

### P110: Drawing kept water: the block

* **Where:** BlockRendererDispatcher.renderBlock
* **What and why:** Draws the water in the water's layer and the block in its own.
* **Transformer:** [`asm/BuiltinWaterTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BuiltinWaterTransformer.java). **Hooks:** [`waterlog/builtin/client/WaterRender`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/client/WaterRender.java)

### P111: Drawing kept water: the faces

* **Where:** BlockLiquid.shouldSideBeRendered
* **What and why:** No water face is drawn between water and a waterlogged neighbor.
* **Transformer:** [`asm/BuiltinWaterTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BuiltinWaterTransformer.java). **Hooks:** [`waterlog/builtin/client/WaterRender`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/client/WaterRender.java)

### P112: Drawing kept water: invisible blocks

* **Where:** RenderChunk.rebuildChunk
* **What and why:** A waterlogged block that has no model of its own, such as a sign, still gets its water drawn.
* **Transformer:** [`asm/BuiltinWaterTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BuiltinWaterTransformer.java). **Hooks:** [`waterlog/builtin/client/WaterRender`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/client/WaterRender.java)

### P113: Sponges

* **Where:** BlockSponge.absorb
* **What and why:** A sponge takes the water out of a waterlogged block and leaves the block.
* **Transformer:** [`asm/BuiltinWaterTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BuiltinWaterTransformer.java). **Hooks:** [`waterlog/builtin/WaterHooks`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/WaterHooks.java)

### P114: Pistons carry water

* **Where:** BlockPistonBase.doMove
* **What and why:** A pushed block takes its kept water along. A block the piston destroys leaves its water behind.
* **Transformer:** [`asm/BuiltinWaterTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BuiltinWaterTransformer.java). **Hooks:** [`waterlog/builtin/WaterHooks`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/WaterHooks.java)

### P115: Paths through kelp and seagrass

* **Where:** SwimNodeProcessor, WalkNodeProcessor
* **What and why:** Water in a block without a collision box counts as water when a mob plans its path.
* **Transformer:** [`asm/BuiltinWaterTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BuiltinWaterTransformer.java). **Hooks:** [`waterlog/builtin/WaterHooks`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/WaterHooks.java)

### P116: Flowing water stops at waterloggable blocks

* **Where:** BlockDynamicLiquid.isBlocked
* **What and why:** Flowing water does not wash away a block that can hold water.
* **Transformer:** [`asm/BuiltinWaterTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BuiltinWaterTransformer.java). **Hooks:** [`waterlog/builtin/WaterHooks`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/WaterHooks.java)

### P117: Kept water dims light

* **Where:** World and Chunk: the light engine's reads of a block's opacity
* **What and why:** A waterlogged block dims light at least as much as water. `P117b` is the same for sky light down a column (`Chunk.getBlockLightOpacity`), `P117c` for the light engine of Phosphor and Alfheim.
* **Transformer:** [`asm/BuiltinWaterTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BuiltinWaterTransformer.java). **Hooks:** [`waterlog/builtin/WaterHooks`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/WaterHooks.java)

### P118: Water behind a closed face

* **Where:** BlockDynamicLiquid.updateTick
* **What and why:** Flowing water does not see kept water through a closed side, such as the bottom of a closed trapdoor.
* **Transformer:** [`asm/BuiltinWaterTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BuiltinWaterTransformer.java). **Hooks:** [`waterlog/builtin/WaterHooks`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/WaterHooks.java)

### P131: Ice and Fire's sea serpent

* **Where:** Ice and Fire: EntitySeaSerpent.isWaterBlock
* **What and why:** The serpent took a kelp forest for solid ground and twitched in place. Open blocks that keep water count as water for it.
* **Transformer:** [`asm/SeaSerpentWaterTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SeaSerpentWaterTransformer.java). **Hooks:** [`compat/SeaSerpentWater`](../src/main/java/com/exiledradio/backportcore/compat/SeaSerpentWater.java)

### P211: Fluid reads from two threads

* **Where:** Fluidlogged API: FluidStateCapabilityVanilla
* **What and why:** Fluidlogged API 3.3.3 checks a position and then reads it. If the last waterlogged block went in between, the client crashed with "Tesselating block in world".
* **Transformer:** [`asm/FluidReadsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/FluidReadsTransformer.java). **Hooks:** [`waterlog/fluidlogged/FluidReads`](../src/main/java/com/exiledradio/backportcore/waterlog/fluidlogged/FluidReads.java)

### P272: Still water stays still

* **Where:** BlockStaticLiquid.neighborChanged
* **What and why:** 1.12.2 turns still water into flowing water and back whenever a neighbor changes, and each turn redraws the chunk for every client near. Water that has nowhere to flow now stays as it is; a growing kelp forest kept the client redrawing without end.
* **Transformer:** [`asm/CalmWaterTransformer`](../src/main/java/com/exiledradio/backportcore/asm/CalmWaterTransformer.java). **Hooks:** [`waterlog/CalmWater`](../src/main/java/com/exiledradio/backportcore/waterlog/CalmWater.java)

### P474: Liquids move in and out of blocks

* **Where:** BlockDynamicLiquid, BlockFluidBase, BlockFluidClassic, BlockFluidFinite and every class below them
* **What and why:** P474 to P484 are the part of Core's own waterlogging for lava, other mods' fluids and flowing liquids, and like P106 to P118 they are not applied when Fluidlogged API is installed. A liquid that ticks sees its own kind in the blocks that keep it, and what it sets changes the kept liquid and not the block.
* **Transformer:** [`asm/KeptLiquidTransformer`](../src/main/java/com/exiledradio/backportcore/asm/KeptLiquidTransformer.java). **Hooks:** [`waterlog/builtin/LiquidHooks`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/LiquidHooks.java)

### P475: Lava beside kept water

* **Where:** BlockLiquid.checkForMixing
* **What and why:** With the setting `mixThroughClosedSides` off, lava hardens only where the water can touch it.
* **Transformer:** [`asm/KeptLiquidTransformer`](../src/main/java/com/exiledradio/backportcore/asm/KeptLiquidTransformer.java). **Hooks:** [`waterlog/builtin/WaterHooks`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/WaterHooks.java)

### P476: Kept lava glows

* **Where:** World, Phosphor's and Alfheim's LightingEngine: the reads of a block's light
* **What and why:** A block that keeps a glowing liquid gives its light.
* **Transformer:** [`asm/KeptLiquidTransformer`](../src/main/java/com/exiledradio/backportcore/asm/KeptLiquidTransformer.java). **Hooks:** [`waterlog/builtin/LiquidHooks`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/LiquidHooks.java)

### P477: Kept fluids touch entities

* **Where:** Entity.doBlockCollisions
* **What and why:** What another mod's fluid does to those who stand in it, it does from inside a block too.
* **Transformer:** [`asm/KeptLiquidTransformer`](../src/main/java/com/exiledradio/backportcore/asm/KeptLiquidTransformer.java). **Hooks:** [`waterlog/builtin/LiquidHooks`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/LiquidHooks.java)

### P478: Wet blocks do not burn

* **Where:** BlockFire
* **What and why:** Fire takes a block that keeps water for one that cannot burn, as in current Java.
* **Transformer:** [`asm/KeptLiquidTransformer`](../src/main/java/com/exiledradio/backportcore/asm/KeptLiquidTransformer.java). **Hooks:** [`waterlog/builtin/LiquidHooks`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/LiquidHooks.java)

### P479: Containers and pumps

* **Where:** Forge: FluidUtil.getFluidHandler, tryPickUpFluid, tryPlaceFluid
* **What and why:** Other mods' tanks, pumps and dispensers take a kept liquid out of a block and put one in.
* **Transformer:** [`asm/KeptLiquidTransformer`](../src/main/java/com/exiledradio/backportcore/asm/KeptLiquidTransformer.java). **Hooks:** [`waterlog/builtin/LiquidContainers`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/LiquidContainers.java)

### P480: Redstone power of kept fluids

* **Where:** World.getRedstonePower
* **What and why:** A fluid that gives redstone power gives it from inside a block too.
* **Transformer:** [`asm/KeptLiquidTransformer`](../src/main/java/com/exiledradio/backportcore/asm/KeptLiquidTransformer.java). **Hooks:** [`waterlog/builtin/LiquidHooks`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/LiquidHooks.java)

### P481: Liquids in structure blocks

* **Where:** Template: takeBlocksFromWorld, writeToNBT, read, addBlocksToWorld
* **What and why:** A structure block saves the liquids with the blocks (`backportcore:liquids` in the file) and places them again.
* **Transformer:** [`asm/KeptLiquidTransformer`](../src/main/java/com/exiledradio/backportcore/asm/KeptLiquidTransformer.java). **Hooks:** [`waterlog/builtin/LiquidHooks`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/LiquidHooks.java)

### P482: Liquids and /clone

* **Where:** CommandClone.execute
* **What and why:** The copies hold what the blocks held.
* **Transformer:** [`asm/KeptLiquidTransformer`](../src/main/java/com/exiledradio/backportcore/asm/KeptLiquidTransformer.java). **Hooks:** [`waterlog/builtin/LiquidHooks`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/LiquidHooks.java)

### P483: Faces of a kept fluid

* **Where:** BlockFluidBase.shouldSideBeRendered
* **What and why:** No face between two blocks that keep the same fluid, nor behind the block's own closed side.
* **Transformer:** [`asm/KeptLiquidTransformer`](../src/main/java/com/exiledradio/backportcore/asm/KeptLiquidTransformer.java). **Hooks:** [`waterlog/builtin/client/WaterRender`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/client/WaterRender.java)

### P484: The fluid that ticks

* **Where:** BlockFluidClassic.updateTick, BlockFluidFinite.updateTick
* **What and why:** P118 for other mods' fluids: marks where the fluid is, so that it runs through open sides only.
* **Transformer:** [`asm/KeptLiquidTransformer`](../src/main/java/com/exiledradio/backportcore/asm/KeptLiquidTransformer.java). **Hooks:** [`waterlog/builtin/WaterHooks`](../src/main/java/com/exiledradio/backportcore/waterlog/builtin/WaterHooks.java)

## Walls

### P485: Walls of 1.16's shape

* **Where:** BlockWall: getActualState, getBoundingBox, getExtendedState
* **What and why:** 1.12.2 leaves a gap of two pixels under a second row of wall and puts a post under every block. With a backport of 1.16 or later, 1.12.2's walls and mods' walls built on them follow 1.16's rule. The tall side is told to the model alone, so states, saves and resource packs stay as they are.
* **Transformer:** [`asm/WallShapeTransformer`](../src/main/java/com/exiledradio/backportcore/asm/WallShapeTransformer.java). **Hooks:** [`block/WallRules`](../src/main/java/com/exiledradio/backportcore/block/WallRules.java), [`block/client/WallModels`](../src/main/java/com/exiledradio/backportcore/block/client/WallModels.java)

## Light

### P65: 26.1's lightmap

* **Where:** EntityRenderer.updateLightmap
* **What and why:** From the 26.1 look on, Core works out the light colors itself and skips the rest of the method.
* **Transformer:** [`asm/LightmapTransformer`](../src/main/java/com/exiledradio/backportcore/asm/LightmapTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P65B: Bloodmoon's red light

* **Where:** Bloodmoon's change to EntityRenderer.updateLightmap
* **What and why:** Bloodmoon expects the three colors in fixed local variables, which Cleanroom's build has elsewhere; the game crashed at startup. Bloodmoon's calls are moved to where the colors are. Registered from the coremod itself, because it has to run after Bloodmoon's transformer, so it is not in the list of transformers.
* **Transformer:** [`asm/BloodmoonLightmapTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BloodmoonLightmapTransformer.java). No hook: the change is in the bytecode alone.

### P123: Core's light engine

* **Where:** World.checkLightFor; Chunk.getLightFor, getLightSubtracted; SPacketChunkData constructor; AnvilChunkLoader.saveChunk; PlayerChunkMapEntry.sendToPlayers
* **What and why:** Light checks are collected and worked off together instead of one position at a time. Light that is still waiting is finished before a chunk is read, saved or sent. The setting is `lighting.engine`.
* **Transformer:** [`asm/LightEngineTransformer`](../src/main/java/com/exiledradio/backportcore/asm/LightEngineTransformer.java). **Hooks:** [`light/LightEngine`](../src/main/java/com/exiledradio/backportcore/light/LightEngine.java)

### P126: Light on slabs and stairs

* **Where:** ChunkCache.getLightForExt, World.getLightFromNeighborsFor
* **What and why:** With the light engine on, the client lights blocks that are not full cubes by their shape.
* **Transformer:** [`asm/LightShapesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/LightShapesTransformer.java). **Hooks:** [`light/client/LightShapes`](../src/main/java/com/exiledradio/backportcore/light/client/LightShapes.java)

### P127: Core's light engine instead of Alfheim, Phosphor and Hesperus

* **Where:** the mixin configs of those mods; Phosphor: LightingEnginePlugin; World
* **What and why:** Two light engines cannot share a world, so with `lighting.engine` on the mixins of the other one are switched off before they are read. `LightTakeover` does it when the coremod is built, and `PhosphorOffTransformer` where the mixin version cannot drop a config. `World` keeps the field Alfheim adds, because other mods set it by name.
* **Transformer:** [`asm/LightTakeover`](../src/main/java/com/exiledradio/backportcore/asm/LightTakeover.java), [`asm/PhosphorOffTransformer`](../src/main/java/com/exiledradio/backportcore/asm/PhosphorOffTransformer.java), [`asm/LightEngineTransformer`](../src/main/java/com/exiledradio/backportcore/asm/LightEngineTransformer.java). No hook: the change is in the bytecode alone.

### P136: Fancy Block Particles' place animation

* **Where:** Fancy Block Particles: FBPAnimationDummyBlock.getLightValue, getLightOpacity (added)
* **What and why:** During the animation the mod puts a stand-in block in the world. It now has the light of the block being placed, so the surroundings do not flicker.
* **Transformer:** [`asm/FbpPlaceLightTransformer`](../src/main/java/com/exiledradio/backportcore/asm/FbpPlaceLightTransformer.java). **Hooks:** [`compat/client/FbpPlaceLight`](../src/main/java/com/exiledradio/backportcore/compat/client/FbpPlaceLight.java)

## Natural spawning, biomes and world generation

### P8: Biome search of strongholds and the spawn point

* **Where:** BiomeProvider.findBiomePosition
* **What and why:** From 1.13 the search counts every matching place, not only those it keeps, so it draws other random numbers and all strongholds lie elsewhere. The body is replaced; the hook runs 1.12.2's own loop until a backport of 1.13 or later is installed.
* **Transformer:** [`asm/BiomeSearchTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BiomeSearchTransformer.java). **Hooks:** [`worldgen/WorldgenHooks`](../src/main/java/com/exiledradio/backportcore/worldgen/WorldgenHooks.java)

### P9: Where villages start

* **Where:** MapGenVillage.canSpawnStructureAtCoords
* **What and why:** The biome of a village is read at the place the newest installed version reads it.
* **Transformer:** [`asm/VillageBiomeTransformer`](../src/main/java/com/exiledradio/backportcore/asm/VillageBiomeTransformer.java). **Hooks:** [`worldgen/WorldgenHooks`](../src/main/java/com/exiledradio/backportcore/worldgen/WorldgenHooks.java)

### P10: Similar biomes

* **Where:** GenLayer.biomesEqualOrMesaPlateau
* **What and why:** The hills, edge and shore layers compare biomes by 1.16's rule once a backport of 1.16 is installed.
* **Transformer:** [`asm/BiomeNeighborsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BiomeNeighborsTransformer.java). **Hooks:** [`worldgen/WorldgenHooks`](../src/main/java/com/exiledradio/backportcore/worldgen/WorldgenHooks.java)

### P11: Mountain edges

* **Where:** GenLayerBiomeEdge.canBiomesBeNeighbors
* **What and why:** The same for the test that decides mountain edges.
* **Transformer:** [`asm/BiomeNeighborsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BiomeNeighborsTransformer.java). **Hooks:** [`worldgen/WorldgenHooks`](../src/main/java/com/exiledradio/backportcore/worldgen/WorldgenHooks.java)

### P36: Creature types added late

* **Where:** Biome.getSpawnableList
* **What and why:** The compiled switch over `EnumCreatureType` has a table as long as the enum was when it first ran. A type a mod adds later was past its end and crashed the game; it now takes the default branch.
* **Transformer:** [`asm/SpawnListSwitchTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SpawnListSwitchTransformer.java). **Hooks:** [`worldgen/SpawnListHooks`](../src/main/java/com/exiledradio/backportcore/worldgen/SpawnListHooks.java)

### P37: No ground mobs in water

* **Where:** WorldEntitySpawner.canCreatureTypeSpawnBody
* **What and why:** A spot for a land mob may not hold water, as since 1.13. Kelp and other waterlogged blocks looked empty to 1.12.2.
* **Transformer:** [`asm/GroundSpawnTransformer`](../src/main/java/com/exiledradio/backportcore/asm/GroundSpawnTransformer.java). **Hooks:** [`worldgen/GroundSpawnHooks`](../src/main/java/com/exiledradio/backportcore/worldgen/GroundSpawnHooks.java)

### P44: Grass, foliage and water colors of underground biomes

* **Where:** BiomeColorHelper.getColorAtPos
* **What and why:** The biome is asked for at the block's height too, so that a cave biome registered by a backport colors its own plants and water.
* **Transformer:** [`asm/BiomeColorTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BiomeColorTransformer.java). **Hooks:** [`worldgen/UndergroundBiomes`](../src/main/java/com/exiledradio/backportcore/worldgen/UndergroundBiomes.java)

### P90: Spawn rules before the mob is made

* **Where:** WorldEntitySpawner.findChunksForSpawning
* **What and why:** Rules that need no mob are checked first, as in current Java. 1.12.2 builds a mob for every attempt and throws most of them away, which was the larger part of the backports' time on an idle server.
* **Transformer:** [`asm/SpawnPrecheckTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SpawnPrecheckTransformer.java). **Hooks:** [`worldgen/SpawnPrechecks`](../src/main/java/com/exiledradio/backportcore/worldgen/SpawnPrechecks.java)

### P124: Room for mobs placed with new chunks

* **Where:** WorldEntitySpawner.performWorldGenSpawning
* **What and why:** The whole box of the mob has to be free, not only its two blocks. Horses were placed half inside a hill and suffocated.
* **Transformer:** [`asm/WorldGenSpawnRoomTransformer`](../src/main/java/com/exiledradio/backportcore/asm/WorldGenSpawnRoomTransformer.java). **Hooks:** [`worldgen/GroundSpawnHooks`](../src/main/java/com/exiledradio/backportcore/worldgen/GroundSpawnHooks.java)

### P130: One feature of another mod at a time

* **Where:** WorldGenerator classes named with FeatureGates.target: generate
* **What and why:** Some mods build many structures from one generator (Ice and Fire). The gate lets each one be spaced out on its own. `FeatureGateTargets` holds the names.
* **Transformer:** [`asm/FeatureGateTransformer`](../src/main/java/com/exiledradio/backportcore/asm/FeatureGateTransformer.java). **Hooks:** [`spacing/FeatureGates`](../src/main/java/com/exiledradio/backportcore/spacing/FeatureGates.java)

### P135: Block ticks that make chunks

* **Where:** WorldServer.getPendingBlockUpdates
* **What and why:** A structure made during a block tick removed entries from the list the server was walking through, and the server crashed with a ConcurrentModificationException. The entries now stay in the list.
* **Transformer:** [`asm/TickListGuardTransformer`](../src/main/java/com/exiledradio/backportcore/asm/TickListGuardTransformer.java). **Hooks:** [`simulation/TickListGuard`](../src/main/java/com/exiledradio/backportcore/simulation/TickListGuard.java)

### P160: Structures replaced by a data pack

* **Where:** every class that defines canSpawnStructureAtCoords or getNearestStructurePos
* **What and why:** The method is renamed and wrapped, so that a data pack can replace or remove one of 1.12.2's structures, in the world and in searches for the nearest one.
* **Transformer:** [`asm/StructureGateTransformer`](../src/main/java/com/exiledradio/backportcore/asm/StructureGateTransformer.java). **Hooks:** [`structure/StructureOverrides`](../src/main/java/com/exiledradio/backportcore/structure/StructureOverrides.java)

### P260: Biome numbers past 255

* **Where:** Chunk; AnvilChunkLoader; FMLContainer; JourneyMap 5: ChunkMD
* **What and why:** A chunk keeps biome ids in one byte. The numbers above 255 are kept beside it, and beside `level.dat`, so that a game without Core still opens the world. Chunks saved with Roughly Enough IDs or Just Enough IDs are read as well.
* **Transformer:** [`asm/WideBiomesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/WideBiomesTransformer.java). **Hooks:** [`worldgen/WideBiomes`](../src/main/java/com/exiledradio/backportcore/worldgen/WideBiomes.java), [`worldgen/BiomeNumbers`](../src/main/java/com/exiledradio/backportcore/worldgen/BiomeNumbers.java), [`worldgen/ReidSections`](../src/main/java/com/exiledradio/backportcore/worldgen/ReidSections.java)

### P473: Dimensions from data packs

* **Where:** WorldServer.createChunkProvider
* **What and why:** A dimension that a data pack describes gets Core's chunk generator. Every other dimension gets its own.
* **Transformer:** [`asm/PackWorldsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/PackWorldsTransformer.java). **Hooks:** [`worldgen/pack/host/PackWorlds`](../src/main/java/com/exiledradio/backportcore/worldgen/pack/host/PackWorlds.java)

## World, server and commands

### P38: Tick rate

* **Where:** MinecraftServer.run, updateTimeLightAndEntities
* **What and why:** The server loop runs at the rate `/tick` sets, and sprints. `P38b` does the same for the limit after which the server reports that it cannot keep up.
* **Transformer:** [`asm/TickCommandTransformer`](../src/main/java/com/exiledradio/backportcore/asm/TickCommandTransformer.java). **Hooks:** [`command/tick/TickHooks`](../src/main/java/com/exiledradio/backportcore/command/tick/TickHooks.java)

### P39: Frozen ticks

* **Where:** WorldServer.tick; World.updateEntityWithOptionalForce, updateEntities
* **What and why:** While `/tick freeze` is on, the world, its entities and its block entities stand still. Players go on.
* **Transformer:** [`asm/TickCommandTransformer`](../src/main/java/com/exiledradio/backportcore/asm/TickCommandTransformer.java). **Hooks:** [`command/tick/TickHooks`](../src/main/java/com/exiledradio/backportcore/command/tick/TickHooks.java)

### P46: Simulation distance

* **Where:** World.updateEntityWithOptionalForce, updateEntities; WorldServer.tickUpdates, updateBlocks
* **What and why:** Entities, block entities, scheduled ticks, random ticks and lightning are limited to 1.18's simulation distance, apart from the render distance.
* **Transformer:** [`asm/SimulationDistanceTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SimulationDistanceTransformer.java). **Hooks:** [`simulation/SimulationDistance`](../src/main/java/com/exiledradio/backportcore/simulation/SimulationDistance.java)

### P80: Vibrations: landing

* **Where:** Entity.updateFallState
* **What and why:** P80 to P83 report things to sculk sensors that Forge has no event for. This one is entities other than living ones hitting the ground.
* **Transformer:** [`asm/GameEventSourcesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/GameEventSourcesTransformer.java). **Hooks:** [`gameevent/GameEventHooks`](../src/main/java/com/exiledradio/backportcore/gameevent/GameEventHooks.java)

### P81: Vibrations: rain in a cauldron

* **Where:** BlockCauldron.fillWithRain
* **What and why:** See P80.
* **Transformer:** [`asm/GameEventSourcesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/GameEventSourcesTransformer.java). **Hooks:** [`gameevent/GameEventHooks`](../src/main/java/com/exiledradio/backportcore/gameevent/GameEventHooks.java)

### P82: Vibrations: a block destroyed without a player

* **Where:** World.destroyBlock
* **What and why:** See P80.
* **Transformer:** [`asm/GameEventSourcesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/GameEventSourcesTransformer.java). **Hooks:** [`gameevent/GameEventHooks`](../src/main/java/com/exiledradio/backportcore/gameevent/GameEventHooks.java)

### P83: Vibrations: an item no longer used

* **Where:** EntityLivingBase.resetActiveHand
* **What and why:** See P80.
* **Transformer:** [`asm/GameEventSourcesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/GameEventSourcesTransformer.java). **Hooks:** [`gameevent/GameEventHooks`](../src/main/java/com/exiledradio/backportcore/gameevent/GameEventHooks.java)

### P86: Enough players asleep

* **Where:** WorldServer.areAllPlayersAsleep
* **What and why:** The night passes when the share of players in 1.17's `playersSleepingPercentage` sleeps.
* **Transformer:** [`asm/SleepTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SleepTransformer.java). **Hooks:** [`mechanics/SleepRules`](../src/main/java/com/exiledradio/backportcore/mechanics/SleepRules.java)

### P87: Sleeping players announced

* **Where:** WorldServer.updateAllPlayersSleepingFlag
* **What and why:** Tells the players how many sleep and how many are needed.
* **Transformer:** [`asm/SleepTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SleepTransformer.java). **Hooks:** [`mechanics/SleepRules`](../src/main/java/com/exiledradio/backportcore/mechanics/SleepRules.java)

### P91: Scheduled ticks out of range

* **Where:** WorldServer.tickUpdates, getPendingBlockUpdates
* **What and why:** 1.12.2 put a tick it could not run back in the queue on every tick, thousands of them over new terrain. They wait in their chunk instead, and are still saved with it.
* **Transformer:** [`asm/SimulationDistanceTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SimulationDistanceTransformer.java). **Hooks:** [`simulation/HeldTicks`](../src/main/java/com/exiledradio/backportcore/simulation/HeldTicks.java)

### P96: New game rule names

* **Where:** GameRules: the seven methods that take a name
* **What and why:** 1.21.11's names, such as `minecraft:advance_time`, work as other names of 1.12.2's rules.
* **Transformer:** [`asm/GameRuleNamesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/GameRuleNamesTransformer.java). **Hooks:** [`gamerules/GameRuleNames`](../src/main/java/com/exiledradio/backportcore/gamerules/GameRuleNames.java)

### P98: Saved structures in today's format

* **Where:** TemplateManager.writeTemplate
* **What and why:** When a structure block saves, a copy that current Java can load is written to the world's `generated` folder.
* **Transformer:** [`asm/StructureSaveTransformer`](../src/main/java/com/exiledradio/backportcore/asm/StructureSaveTransformer.java). **Hooks:** [`structure/ModernExport`](../src/main/java/com/exiledradio/backportcore/structure/ModernExport.java)

### P128: Tab completion cannot crash the game

* **Where:** CommandHandler.getTabCompletions
* **What and why:** A command that answers null or throws on half-typed text stopped the server. It now gives an empty list, and the log names the command once.
* **Transformer:** [`asm/TabCompleteTransformer`](../src/main/java/com/exiledradio/backportcore/asm/TabCompleteTransformer.java). **Hooks:** [`command/TabCompleteGuard`](../src/main/java/com/exiledradio/backportcore/command/TabCompleteGuard.java)

### P166: Damage statistics

* **Where:** EntityPlayer.damageShield, EntityLivingBase.applyPotionDamageCalculations
* **What and why:** Counts today's statistics for damage blocked by a shield and resisted, which Forge has no event for.
* **Transformer:** [`asm/ModernStatsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ModernStatsTransformer.java). **Hooks:** [`mcfunction/ModernStats`](../src/main/java/com/exiledradio/backportcore/mcfunction/ModernStats.java)

### P182: Long names on the scoreboard

* **Where:** Scoreboard.getOrCreateScore, ScoreboardSaveData.readScores, SPacketUpdateScore.readPacketData
* **What and why:** The limit of 40 characters is lifted. Data packs keep scores under names as long as an advancement's id.
* **Transformer:** [`asm/ScoreNamesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ScoreNamesTransformer.java). No hook: the change is in the bytecode alone.

### P183: Using the last item of a stack

* **Where:** ForgeHooks.onPlaceItemIntoWorld
* **What and why:** Forge counted the use after the item was gone, as a use of air. It now counts the item that was placed.
* **Transformer:** [`asm/ModernStatsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ModernStatsTransformer.java). **Hooks:** [`mcfunction/ModernStats`](../src/main/java/com/exiledradio/backportcore/mcfunction/ModernStats.java)

### P233: How far thunder is heard

* **Where:** EntityLightningBolt.onUpdate
* **What and why:** 1.12.2 plays thunder at full volume for everyone in the dimension. With a 1.17 backport only players within 256 blocks hear it, or within the view distance if that is less.
* **Transformer:** [`asm/SoundLevelsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SoundLevelsTransformer.java). **Hooks:** [`sound/Thunder`](../src/main/java/com/exiledradio/backportcore/sound/Thunder.java)

## Recipes, loot and advancements

### P142: Loot tables from data packs

* **Where:** LootTableManager$Loader.load
* **What and why:** A loot table 1.12.2 has no file for is looked up in the data packs.
* **Transformer:** [`asm/PackLootTablesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/PackLootTablesTransformer.java). **Hooks:** [`loot/PackLootTables`](../src/main/java/com/exiledradio/backportcore/loot/PackLootTables.java)

### P143: Advancements from data packs

* **Where:** AdvancementManager.reload
* **What and why:** The packs' advancements are added to 1.12.2's before the tree is built, so that they can have each other as parents.
* **Transformer:** [`asm/PackAdvancementsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/PackAdvancementsTransformer.java). **Hooks:** [`advancement/PackAdvancements`](../src/main/java/com/exiledradio/backportcore/advancement/PackAdvancements.java)

### P144: Which recipe wins

* **Where:** CraftingManager.findMatchingRecipe, findMatchingResult, getRemainingItems
* **What and why:** When two recipes fit the grid, 1.12.2 takes the first one registered and today's game the first by name. Only with `recipes.modernRecipeOrder` on.
* **Transformer:** [`asm/RecipeOrderTransformer`](../src/main/java/com/exiledradio/backportcore/asm/RecipeOrderTransformer.java). **Hooks:** [`recipe/RecipeOrder`](../src/main/java/com/exiledradio/backportcore/recipe/RecipeOrder.java)

### P155: Recipes a client does not know

* **Where:** ForgeHooks.sendRecipeBook
* **What and why:** A recipe that `/reload` added after a player joined is left out of the recipe book packet for a client that never heard of it.
* **Transformer:** [`asm/WorldRecipeBookTransformer`](../src/main/java/com/exiledradio/backportcore/asm/WorldRecipeBookTransformer.java). **Hooks:** [`recipe/WorldRecipes`](../src/main/java/com/exiledradio/backportcore/recipe/WorldRecipes.java)

### P170: Triggers for data pack advancements

* **Where:** trigger in VillagerTradeTrigger, CuredZombieVillagerTrigger, SummonedEntityTrigger, BrewedPotionTrigger, EnterBlockTrigger, ItemDurabilityTrigger
* **What and why:** Each also fires Core's `backportcore:modern` trigger, for conditions that 1.12.2's trigger cannot test.
* **Transformer:** [`asm/NativeTriggersTransformer`](../src/main/java/com/exiledradio/backportcore/asm/NativeTriggersTransformer.java). **Hooks:** [`advancement/NativeTriggers`](../src/main/java/com/exiledradio/backportcore/advancement/NativeTriggers.java)

### P210: Advancements about features that are off

* **Where:** ForgeHooks.loadAdvancements
* **What and why:** An advancement about a block or item that a backport's settings switched off is left out quietly instead of logged as an error.
* **Transformer:** [`asm/OffAdvancementsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/OffAdvancementsTransformer.java). **Hooks:** [`advancement/OffAdvancements`](../src/main/java/com/exiledradio/backportcore/advancement/OffAdvancements.java)

### P360: Thousands of advancements under one root

* **Where:** PlayerAdvancements.ensureVisibility
* **What and why:** 1.12.2 calls the method inside itself for each parent and child, which ended in a StackOverflowError. They are now done one after another.
* **Transformer:** [`asm/AdvancementVisibilityTransformer`](../src/main/java/com/exiledradio/backportcore/asm/AdvancementVisibilityTransformer.java). **Hooks:** [`advancement/VisibilityQueue`](../src/main/java/com/exiledradio/backportcore/advancement/VisibilityQueue.java)

## Joining, packets and registration

### P121: The same block ids in every new world

* **Where:** AutomaticEventSubscriber.inject
* **What and why:** Forge registers a mod's `@Mod.EventBusSubscriber` classes in a random order, which changed the numbers of blocks and items from world to world. They are sorted by class name.
* **Transformer:** [`asm/SubscriberOrderTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SubscriberOrderTransformer.java). **Hooks:** [`util/SubscriberOrder`](../src/main/java/com/exiledradio/backportcore/util/SubscriberOrder.java)

### P200: Items for players without Core

* **Where:** PacketBuffer.writeItemStack
* **What and why:** P200 to P203 let a player without Core, or with an older one, join a server whose data packs add entries. An unknown item is sent as the nearest vanilla one.
* **Transformer:** [`asm/JoinWithoutCoreTransformer`](../src/main/java/com/exiledradio/backportcore/asm/JoinWithoutCoreTransformer.java). **Hooks:** [`join/JoinHooks`](../src/main/java/com/exiledradio/backportcore/join/JoinHooks.java)

### P201: Texts for players without Core

* **Where:** PacketBuffer.writeTextComponent
* **What and why:** A translation key the client lacks is sent as English words.
* **Transformer:** [`asm/JoinWithoutCoreTransformer`](../src/main/java/com/exiledradio/backportcore/asm/JoinWithoutCoreTransformer.java). **Hooks:** [`join/JoinHooks`](../src/main/java/com/exiledradio/backportcore/join/JoinHooks.java)

### P202: What a refused player reads

* **Where:** FMLCommonHandler.handleServerHandshake, FMLNetworkHandler.checkModList
* **What and why:** The message names the mods to install. The log calls the two parts `P202-vanilla` and `P202-modded`.
* **Transformer:** [`asm/JoinWithoutCoreTransformer`](../src/main/java/com/exiledradio/backportcore/asm/JoinWithoutCoreTransformer.java). **Hooks:** [`join/Refusals`](../src/main/java/com/exiledradio/backportcore/join/Refusals.java)

### P203: Registries sent on joining

* **Where:** FMLHandshakeServerState (the waiting state)
* **What and why:** Entries the client cannot know are kept out of the list, so that Forge does not refuse the player.
* **Transformer:** [`asm/JoinWithoutCoreTransformer`](../src/main/java/com/exiledradio/backportcore/asm/JoinWithoutCoreTransformer.java). **Hooks:** [`join/ClientViews`](../src/main/java/com/exiledradio/backportcore/join/ClientViews.java)

### P471: A mod's packet for the host of a LAN world

* **Where:** NetHandlerPlayServer.sendPacket
* **What and why:** The host's game and the server share one program, and the host freed the data of a packet that other players still needed; they were disconnected with "refCnt: 0". The host gets a copy.
* **Transformer:** [`asm/HostPacketTransformer`](../src/main/java/com/exiledradio/backportcore/asm/HostPacketTransformer.java). **Hooks:** [`join/HostPackets`](../src/main/java/com/exiledradio/backportcore/join/HostPackets.java)

### P472: Banner patterns and map markers added late

* **Where:** BannerPattern, MapDecoration.Type (the field `$VALUES`)
* **What and why:** Forge adds a constant to an enum by putting a longer array into its final field `$VALUES`. Java compiles `values()` after some use and then never reads a final field again, so a pattern that a data pack added later was missing from every list, in the game's own code too. The field is no longer final.
* **Transformer:** [`asm/EnumValuesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/EnumValuesTransformer.java)

## Screens, menus and the HUD

### P6: Title panorama

* **Where:** GuiMainMenu.drawScreen
* **What and why:** Draws the panorama of the newest installed version, sharp and slowly turning as since 1.13, and that version's overlay in place of the two gradients.
* **Transformer:** [`asm/TitlePanoramaTransformer`](../src/main/java/com/exiledradio/backportcore/asm/TitlePanoramaTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P12: Button label colors

* **Where:** GuiButton.drawButton, GuiButtonExt.drawButton
* **What and why:** White from 1.15 on, hovered or not.
* **Transformer:** [`asm/WidgetLooksTransformer`](../src/main/java/com/exiledradio/backportcore/asm/WidgetLooksTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P13: Drawing the chat

* **Where:** GuiIngame.renderGameOverlay, GuiIngameForge.renderChat
* **What and why:** The chat is drawn as the newest installed version draws it.
* **Transformer:** [`asm/ChatTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ChatTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P14: The chat screen

* **Where:** GuiChat.drawScreen, mouseClicked
* **What and why:** Clicks and hovers find the line where P13 drew it, and the input box has the version's color.
* **Transformer:** [`asm/ChatTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ChatTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P22: Frame rate of menus

* **Where:** Minecraft.getLimitFramerate
* **What and why:** Menus without a world run at 60 frames a second instead of 30 from 1.21.2 on.
* **Transformer:** [`asm/MenuFramerateTransformer`](../src/main/java/com/exiledradio/backportcore/asm/MenuFramerateTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P23: Highlighted slot

* **Where:** GuiContainer.drawScreen
* **What and why:** From 1.21.2 on, a frame behind and in front of the item instead of a white square over it.
* **Transformer:** [`asm/SlotHighlightTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SlotHighlightTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P29: Title logo

* **Where:** GuiMainMenu.drawScreen
* **What and why:** The logo, the edition line and the splash text are placed as the version that drew the logo places them.
* **Transformer:** [`asm/TitleLogoTransformer`](../src/main/java/com/exiledradio/backportcore/asm/TitleLogoTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P31: Menu backgrounds

* **Where:** GuiScreen.drawBackground, drawWorldBackground; GuiSlot.drawScreen
* **What and why:** 1.20.5's blurred background, and its look of lists, in place of the dirt.
* **Transformer:** [`asm/MenuBackgroundTransformer`](../src/main/java/com/exiledradio/backportcore/asm/MenuBackgroundTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P42: Borderless fullscreen

* **Where:** Minecraft.toggleFullscreen
* **What and why:** 26.1's fullscreen as a window without a border. Left alone where a launcher or Cleanroom has its own method.
* **Transformer:** [`asm/FullscreenTransformer`](../src/main/java/com/exiledradio/backportcore/asm/FullscreenTransformer.java). **Hooks:** [`presentation/client/BorderlessFullscreen`](../src/main/java/com/exiledradio/backportcore/presentation/client/BorderlessFullscreen.java)

### P45: Logos in the mod list

* **Where:** GuiModList$Info.drawHeader
* **What and why:** Opened from a world, Forge's mod list drew the logos almost black. The color is now set before they are drawn.
* **Transformer:** [`asm/ModListLogoTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ModListLogoTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P47: 1.19.3's creative tabs

* **Where:** GuiContainerCreative: initGui, drawScreen, drawGuiContainerBackgroundLayer, renderToolTip, isMouseOverTab, renderCreativeInventoryHoveringText, drawTab
* **What and why:** The places of the tabs, their pages and their tooltips come from Core once the 1.19.3 tabs are on.
* **Transformer:** [`asm/CreativeTabsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/CreativeTabsTransformer.java). **Hooks:** [`creative/client/CreativeScreenHooks`](../src/main/java/com/exiledradio/backportcore/creative/client/CreativeScreenHooks.java)

### P50: Notification Time

* **Where:** GuiToast$ToastInstance.render, GuiSubtitleOverlay.renderSubtitles, GuiIngame.updateTick
* **What and why:** 1.19.4's option decides how long toasts, subtitles and the name of the held item stay.
* **Transformer:** [`asm/NotificationTimeTransformer`](../src/main/java/com/exiledradio/backportcore/asm/NotificationTimeTransformer.java). **Hooks:** [`presentation/client/NotificationTime`](../src/main/java/com/exiledradio/backportcore/presentation/client/NotificationTime.java)

### P57: Active effects beside the inventory

* **Where:** InventoryEffectRenderer.drawScreen
* **What and why:** The effects are drawn where and how 1.18 and later draw them.
* **Transformer:** [`asm/InventoryEffectsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/InventoryEffectsTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P58: Search box of the recipe book

* **Where:** GuiRecipeBook.render
* **What and why:** With 1.16's hint text and 1.20.5's position.
* **Transformer:** [`asm/WidgetLooksTransformer`](../src/main/java/com/exiledradio/backportcore/asm/WidgetLooksTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P59: Background of subtitles

* **Where:** GuiSubtitleOverlay.renderSubtitles
* **What and why:** 1.14's Text Background option applies to subtitles too.
* **Transformer:** [`asm/SubtitleBoxTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SubtitleBoxTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P60: Profiler pie

* **Where:** Minecraft.runGameLoop
* **What and why:** The pie of Shift + F3 is drawn at the GUI scale instead of in plain pixels.
* **Transformer:** [`asm/ProfilerPieTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ProfilerPieTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P61: Frame of a text field

* **Where:** GuiTextField.drawTextBox
* **What and why:** White while the field is focused, as since 1.16.
* **Transformer:** [`asm/WidgetLooksTransformer`](../src/main/java/com/exiledradio/backportcore/asm/WidgetLooksTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P62: Handle of a slider

* **Where:** GuiOptionSlider, GuiSlider, GuiScreenOptionsSounds$Button and Forge's GuiSlider: mouseDragged
* **What and why:** The handle lights up under the mouse, as since 1.14.
* **Transformer:** [`asm/WidgetLooksTransformer`](../src/main/java/com/exiledradio/backportcore/asm/WidgetLooksTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P66: Icon on the recipe toast

* **Where:** RecipeToast.draw
* **What and why:** A small crafting table in the corner, as since 1.13.
* **Transformer:** [`asm/RecipeToastTransformer`](../src/main/java/com/exiledradio/backportcore/asm/RecipeToastTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P78: The player in the inventory

* **Where:** GuiInventory and GuiContainerCreative: drawGuiContainerBackgroundLayer
* **What and why:** From 1.20.2 on, the player is centered in the box and cut off at its edges.
* **Transformer:** [`asm/InventoryPreviewTransformer`](../src/main/java/com/exiledradio/backportcore/asm/InventoryPreviewTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P92: Mouse cursors

* **Where:** GuiButton.drawButton and every override of it; GuiTextField.drawTextBox; GuiSlot.drawScreen
* **What and why:** 1.21.9's cursors over buttons, text fields and lists. Mods' buttons often draw themselves, so every override is patched.
* **Transformer:** [`asm/CursorShapesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/CursorShapesTransformer.java). **Hooks:** [`presentation/client/CursorShapes`](../src/main/java/com/exiledradio/backportcore/presentation/client/CursorShapes.java)

### P94: One toast for all recipes

* **Where:** RecipeToast.addOrUpdate
* **What and why:** A crafting recipe and a smelting recipe unlocked together share one toast.
* **Transformer:** [`asm/RecipeToastTransformer`](../src/main/java/com/exiledradio/backportcore/asm/RecipeToastTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P100: Loading screen of a world

* **Where:** Minecraft.launchIntegratedServer
* **What and why:** The screen is redrawn every 16 ms instead of every 200 ms, so that the chunk grid fills smoothly.
* **Transformer:** [`asm/WorldLoadWaitTransformer`](../src/main/java/com/exiledradio/backportcore/asm/WorldLoadWaitTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P122: Mushroom blocks, farmland and paths in the creative menu

* **Where:** ItemBlock.getSubItems, getTranslationKey
* **What and why:** These blocks are listed, and named as since 1.13. The log calls the two parts `P122-sub` and `P122-name`.
* **Transformer:** [`asm/ItemBlockTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ItemBlockTransformer.java). **Hooks:** [`creative/MushroomBlocks`](../src/main/java/com/exiledradio/backportcore/creative/MushroomBlocks.java)

### P125: Default skins

* **Where:** DefaultPlayerSkin.getDefaultSkin, getSkinType
* **What and why:** 1.19.3's nine default skins, wide and slim.
* **Transformer:** [`asm/DefaultSkinTransformer`](../src/main/java/com/exiledradio/backportcore/asm/DefaultSkinTransformer.java). **Hooks:** [`client/DefaultSkins`](../src/main/java/com/exiledradio/backportcore/client/DefaultSkins.java)

### P132: World type on Open Terrain Generator's screen

* **Where:** Open Terrain Generator: KeyEntry.drawEntry, mousePressed; OTGGuiDimensionList.confirmClicked
* **What and why:** OTG's create-world screen always made an OTG world. Its Preset button now also goes through the other world types.
* **Transformer:** [`asm/OtgWorldTypeTransformer`](../src/main/java/com/exiledradio/backportcore/asm/OtgWorldTypeTransformer.java). **Hooks:** [`compat/client/OtgWorldTypeChoice`](../src/main/java/com/exiledradio/backportcore/compat/client/OtgWorldTypeChoice.java)

### P165: Score formats and names

* **Where:** GuiIngame.renderScoreboard, GuiPlayerTabOverlay.drawScoreboardValues, RenderPlayer.renderEntityName
* **What and why:** Today's number formats and display names of scores, in the sidebar, the player list and below names.
* **Transformer:** [`asm/ScoreDrawTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ScoreDrawTransformer.java). **Hooks:** [`mcfunction/client/ScoreDraw`](../src/main/java/com/exiledradio/backportcore/mcfunction/client/ScoreDraw.java)

### P361: The start of the game

* **Where:** Forge: SplashProgress$2.run
* **What and why:** The loading screen looks like the one of that version's Forge. The drawing is added after Forge's own.
* **Transformer:** [`asm/StartScreenTransformer`](../src/main/java/com/exiledradio/backportcore/asm/StartScreenTransformer.java). **Hooks:** [`presentation/client/start/ForgeStartScreen`](../src/main/java/com/exiledradio/backportcore/presentation/client/start/ForgeStartScreen.java)

### P470: The start on Android launchers

* **Where:** Forge: FMLClientHandler, SplashProgress and other classes used while the game starts; Android launchers only
* **What and why:** The launchers turn Forge's start screen off, as it draws from a second graphics context and they have one. The game's own thread draws the start's window instead, between two pieces of its work. Only calls that ask for a picture are added.
* **Transformer:** [`asm/StartTickTransformer`](../src/main/java/com/exiledradio/backportcore/asm/StartTickTransformer.java). **Hooks:** [`presentation/client/start/MainThreadStart`](../src/main/java/com/exiledradio/backportcore/presentation/client/start/MainThreadStart.java)

## Keys, window and sound

### P7: F3 key combinations

* **Where:** Minecraft.runTickKeyboard
* **What and why:** A version can add, change and remove combinations. `processKeyF3` is private and runs before Forge's key event, so a mod cannot do this from outside.
* **Transformer:** [`asm/DebugKeysTransformer`](../src/main/java/com/exiledradio/backportcore/asm/DebugKeysTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P30: F3 and F3 + C as key binds

* **Where:** Minecraft.runTickKeyboard
* **What and why:** The method names the two keys by number. The numbers go through 1.21.11's Debug key binds.
* **Transformer:** [`asm/DebugBindsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/DebugBindsTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P32: Narrator hotkey

* **Where:** Minecraft.dispatchKeypresses
* **What and why:** 1.20.2's option turns off Ctrl + B.
* **Transformer:** [`asm/NarratorHotkeyTransformer`](../src/main/java/com/exiledradio/backportcore/asm/NarratorHotkeyTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P51: Quit shortcuts

* **Where:** Minecraft.runGameLoop
* **What and why:** With 26.3's option off, Alt + F4 (Cmd + Q on macOS) does not close the game.
* **Transformer:** [`asm/QuitShortcutsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/QuitShortcutsTransformer.java). **Hooks:** [`presentation/client/QuitShortcuts`](../src/main/java/com/exiledradio/backportcore/presentation/client/QuitShortcuts.java)

### P52: Sound device and Directional Audio

* **Where:** Paulscode: LibraryLWJGLOpenAL.init
* **What and why:** OpenAL is opened on the chosen device, and with or without directional audio.
* **Transformer:** [`asm/SoundDeviceTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SoundDeviceTransformer.java). **Hooks:** [`presentation/client/SoundDevices`](../src/main/java/com/exiledradio/backportcore/presentation/client/SoundDevices.java)

### P230: Volume of later versions' sounds

* **Where:** SoundManager.getClampedVolume
* **What and why:** A sound that a later version made quieter or moved to another slider follows that version.
* **Transformer:** [`asm/SoundLevelsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SoundLevelsTransformer.java). **Hooks:** [`sound/client/SoundLevels`](../src/main/java/com/exiledradio/backportcore/sound/client/SoundLevels.java)

### P232: Sound of rain

* **Where:** EntityRenderer.addRainParticles
* **What and why:** 1.16's rain in place of 1.12.2's.
* **Transformer:** [`asm/SoundLevelsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SoundLevelsTransformer.java). **Hooks:** [`sound/client/RainSounds`](../src/main/java/com/exiledradio/backportcore/sound/client/RainSounds.java)

### P273: A sound file that cannot be opened

* **Where:** Paulscode: CodecJOrbis.readAll, cleanup
* **What and why:** The sound thread read such a file for ever while holding the lock of the sound system, and the game froze at its next sound. The sound is now skipped.
* **Transformer:** [`asm/UnopenedSoundTransformer`](../src/main/java/com/exiledradio/backportcore/asm/UnopenedSoundTransformer.java). No hook: the change is in the bytecode alone.

## Sky, weather and camera

### P15: Sky color and cloud height

* **Where:** RenderGlobal.renderSky, renderClouds, renderCloudsFancy
* **What and why:** Both go through `FogPipeline`, where each installed version adds its changes in order.
* **Transformer:** [`asm/SkyColorTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SkyColorTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P16: Fog color and the cloud layer

* **Where:** EntityRenderer.updateFogColor, renderWorldPass
* **What and why:** The fog uses the same sky color as P15, and the test whether the camera is above the clouds uses the same height.
* **Transformer:** [`asm/SkyColorTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SkyColorTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P24: Sunrise and sunset

* **Where:** EntityRenderer.updateFogColor, RenderGlobal.renderSky
* **What and why:** The glow and the fog's tint go through `FogPipeline`; 1.21.11 dims them in rain.
* **Transformer:** [`asm/SunriseTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SunriseTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P25: Clouds move with the world's time

* **Where:** RenderGlobal.renderClouds, renderCloudsFancy
* **What and why:** From 1.21.11 on, every player sees the clouds in the same place.
* **Transformer:** [`asm/CloudTimeTransformer`](../src/main/java/com/exiledradio/backportcore/asm/CloudTimeTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P26: Cloud Distance

* **Where:** RenderGlobal.renderClouds, renderCloudsFancy
* **What and why:** 1.21.6's option decides how far clouds are drawn.
* **Transformer:** [`asm/CloudDistanceTransformer`](../src/main/java/com/exiledradio/backportcore/asm/CloudDistanceTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P27: Weather Effect Radius

* **Where:** EntityRenderer.renderRainSnow
* **What and why:** 1.21.11's option decides how far rain and snow are drawn.
* **Transformer:** [`asm/WeatherRadiusTransformer`](../src/main/java/com/exiledradio/backportcore/asm/WeatherRadiusTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P70: Portal wobble

* **Where:** EntityRenderer.setupCameraTransform
* **What and why:** Scaled by 1.16's Distortion Effects option. Left to an older Nether Update Backport that still does it itself.
* **Transformer:** [`asm/PortalWobbleTransformer`](../src/main/java/com/exiledradio/backportcore/asm/PortalWobbleTransformer.java). **Hooks:** [`presentation/versions/Look116`](../src/main/java/com/exiledradio/backportcore/presentation/versions/Look116.java)

### P73: Tilt when hurt

* **Where:** EntityRenderer.hurtCameraEffect
* **What and why:** Scaled by 1.19.4's Damage Tilt option. P73 to P76 are left to an older backport that still does them itself.
* **Transformer:** [`asm/DamageTiltTransformer`](../src/main/java/com/exiledradio/backportcore/asm/DamageTiltTransformer.java). **Hooks:** [`presentation/versions/LookHooks`](../src/main/java/com/exiledradio/backportcore/presentation/versions/LookHooks.java)

### P193: Post effects

* **Where:** EntityRenderer.updateCameraAndRender
* **What and why:** The effects of `/posteffect` are drawn after the world and the hand and before the GUI.
* **Transformer:** [`asm/PostEffectsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/PostEffectsTransformer.java). **Hooks:** [`mcfunction/client/PostEffectsClient`](../src/main/java/com/exiledradio/backportcore/mcfunction/client/PostEffectsClient.java)

## Drawing blocks and chunks

### P17: Which chunks are rebuilt at once

* **Where:** RenderGlobal.setupTerrain, updateChunks
* **What and why:** 1.12.2 rebuilds every changed chunk near the camera on the render thread, which costs frames. The setting `rendering.blockUpdates` leaves that to the player's own changes, or to none, as 1.18.2's Chunk Builder option.
* **Transformer:** [`asm/ChunkRebuildsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ChunkRebuildsTransformer.java). **Hooks:** [`render/client/ChunkRebuildHooks`](../src/main/java/com/exiledradio/backportcore/render/client/ChunkRebuildHooks.java)

### P28: Chunk Fade

* **Where:** ChunkRenderContainer.preRenderChunk, RenderGlobal.renderBlockLayer
* **What and why:** New chunks fade in, as 1.21.11's option says.
* **Transformer:** [`asm/ChunkFadeTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ChunkFadeTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P497: Modern fog over the blocks

* **Where:** RenderGlobal.renderBlockLayer
* **What and why:** 1.21.6 puts a pale haze over far land besides the fog at the render distance, and 26.4 fades that edge into the sky behind it. 1.12.2's one linear fog can do neither, so a small shader draws the blocks while that fog applies.
* **Transformer:** [`asm/TerrainFogTransformer`](../src/main/java/com/exiledradio/backportcore/asm/TerrainFogTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P498: No blue plane under the horizon

* **Where:** RenderGlobal.renderSky
* **What and why:** 1.12.2's sky ends with a dark blue plane at sea level, which shows below the horizon where the land fades out. Today's sky has none, so it is left out while the modern fog is on.
* **Transformer:** [`asm/SkySeaPlaneTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SkySeaPlaneTransformer.java). **Hooks:** [`presentation/client/PresentationHooks`](../src/main/java/com/exiledradio/backportcore/presentation/client/PresentationHooks.java)

### P67: Moved render chunks are rebuilt

* **Where:** RenderChunk.setPosition
* **What and why:** 1.12.2 empties a render chunk that moves along with the camera, but does not mark it for a rebuild. 1.18.2 does.
* **Transformer:** [`asm/RenderChunkMoveTransformer`](../src/main/java/com/exiledradio/backportcore/asm/RenderChunkMoveTransformer.java). No hook: the change is in the bytecode alone.

### P68: Biome Blend

* **Where:** BiomeColorHelper.getColorAtPos
* **What and why:** The area over which grass, leaf and water colors are averaged follows 1.13's option.
* **Transformer:** [`asm/BiomeBlendTransformer`](../src/main/java/com/exiledradio/backportcore/asm/BiomeBlendTransformer.java). **Hooks:** [`presentation/versions/BiomeBlend`](../src/main/java/com/exiledradio/backportcore/presentation/versions/BiomeBlend.java)

### P68b: Biome Blend with OptiFine

* **Where:** OptiFine: CustomColors.getSmoothColorMultiplier
* **What and why:** OptiFine has its own averaging for water and custom colors, which P68 does not reach.
* **Transformer:** [`asm/OptiFineBiomeBlendTransformer`](../src/main/java/com/exiledradio/backportcore/asm/OptiFineBiomeBlendTransformer.java). **Hooks:** [`presentation/versions/BiomeBlend`](../src/main/java/com/exiledradio/backportcore/presentation/versions/BiomeBlend.java)

### P119: Edges of textures

* **Where:** FaceBakery.makeBakedQuad
* **What and why:** The picture is pulled in a little at the edge of a face, as since 1.14, so that no line of the neighbor in the atlas shows.
* **Transformer:** [`asm/TextureEdgeTransformer`](../src/main/java/com/exiledradio/backportcore/asm/TextureEdgeTransformer.java). **Hooks:** [`render/client/TextureEdgeHooks`](../src/main/java/com/exiledradio/backportcore/render/client/TextureEdgeHooks.java)

### P120: Room around textures for Anisotropic filtering

* **Where:** TextureMap.loadTextureAtlas, finishLoading; Stitcher$Holder; Stitcher.getStichSlots; TextureAtlasSprite.updateAnimation, updateAnimationInterpolated
* **What and why:** Anisotropic filtering reads past the edge of a texture. Each one gets a border in the atlas. The log calls the other parts `P120-holder`, `P120-slots` and `P120-anim`; nothing is padded unless all four fit.
* **Transformer:** [`asm/AtlasPaddingTransformer`](../src/main/java/com/exiledradio/backportcore/asm/AtlasPaddingTransformer.java). **Hooks:** [`render/client/AtlasPadding`](../src/main/java/com/exiledradio/backportcore/render/client/AtlasPadding.java)

### P133: Smooth water colors

* **Where:** BlockFluidRenderer.renderFluid
* **What and why:** 1.12.2 gives a water block one color, so borders between biomes show steps. The colors are blended across the face.
* **Transformer:** [`asm/SmoothWaterTransformer`](../src/main/java/com/exiledradio/backportcore/asm/SmoothWaterTransformer.java). **Hooks:** [`render/client/SmoothWater`](../src/main/java/com/exiledradio/backportcore/render/client/SmoothWater.java)

### P138: Search past chunks that are not built

* **Where:** CompiledChunk.DUMMY.isVisible
* **What and why:** The search for visible terrain stopped at a chunk that was not built yet, so a fast flyer saw holes. With `rendering.fillNearbyFirst` it goes on.
* **Transformer:** [`asm/ChunkSearchTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ChunkSearchTransformer.java). **Hooks:** [`render/client/ChunkSearchHooks`](../src/main/java/com/exiledradio/backportcore/render/client/ChunkSearchHooks.java)

### P139: OptiFine's build queue

* **Where:** OptiFine's RenderGlobal.setupTerrain
* **What and why:** The chunks nearest the camera are built first (`rendering.fillNearbyFirst`).
* **Transformer:** [`asm/OptiFineQueueTransformer`](../src/main/java/com/exiledradio/backportcore/asm/OptiFineQueueTransformer.java). **Hooks:** [`render/client/OptiFineQueueHooks`](../src/main/java/com/exiledradio/backportcore/render/client/OptiFineQueueHooks.java)

### P214: Water in other mods' models

* **Where:** FaceBakery.makeBakedQuad, BlockColors.colorMultiplier, ItemColors.colorMultiplier
* **What and why:** Water inside a sink or barrel takes the biome's color, like the water in the world.
* **Transformer:** [`asm/WaterTintTransformer`](../src/main/java/com/exiledradio/backportcore/asm/WaterTintTransformer.java). **Hooks:** [`render/client/WaterTint`](../src/main/java/com/exiledradio/backportcore/render/client/WaterTint.java)

## Drawing entities, items and maps

### P34: New map icons

* **Where:** MapDecoration.render
* **What and why:** Icons newer than 1.12.2 are drawn from pictures of their own; the old sheet has no room.
* **Transformer:** [`asm/MapIconTransformer`](../src/main/java/com/exiledradio/backportcore/asm/MapIconTransformer.java). **Hooks:** [`map/MapIcons`](../src/main/java/com/exiledradio/backportcore/map/MapIcons.java)

### P40: The client while time stands still

* **Where:** WorldClient.tick; Minecraft.runTick; RenderManager.renderEntityStatic; TileEntityRendererDispatcher.render
* **What and why:** With `/tick freeze`, particles stop and entities are drawn without moving between two ticks.
* **Transformer:** [`asm/TickCommandTransformer`](../src/main/java/com/exiledradio/backportcore/asm/TickCommandTransformer.java). **Hooks:** [`command/tick/client/ClientTicks`](../src/main/java/com/exiledradio/backportcore/command/tick/client/ClientTicks.java)

### P43: A player beside the map

* **Where:** MapData.updateDecorations
* **What and why:** The marker of a player off the map turns with the player, as in 26.3.
* **Transformer:** [`asm/MapFacingTransformer`](../src/main/java/com/exiledradio/backportcore/asm/MapFacingTransformer.java). **Hooks:** [`map/MapFacing`](../src/main/java/com/exiledradio/backportcore/map/MapFacing.java)

### P71: Entity Distance

* **Where:** RenderGlobal.setupTerrain
* **What and why:** 1.16's option decides how far entities are drawn.
* **Transformer:** [`asm/EntityDistanceTransformer`](../src/main/java/com/exiledradio/backportcore/asm/EntityDistanceTransformer.java). **Hooks:** [`presentation/versions/Look116`](../src/main/java/com/exiledradio/backportcore/presentation/versions/Look116.java)

### P74: Glint on items

* **Where:** RenderItem.renderEffect
* **What and why:** 1.19.4's Glint Speed and Glint Strength.
* **Transformer:** [`asm/GlintTransformer`](../src/main/java/com/exiledradio/backportcore/asm/GlintTransformer.java). **Hooks:** [`presentation/versions/LookHooks`](../src/main/java/com/exiledradio/backportcore/presentation/versions/LookHooks.java)

### P75: Glint on armor

* **Where:** LayerArmorBase.renderEnchantedGlint
* **What and why:** The same for armor and elytra.
* **Transformer:** [`asm/GlintTransformer`](../src/main/java/com/exiledradio/backportcore/asm/GlintTransformer.java). **Hooks:** [`presentation/versions/LookHooks`](../src/main/java/com/exiledradio/backportcore/presentation/versions/LookHooks.java)

### P76: Ctrl + pick block

* **Where:** Minecraft.storeTEInStack
* **What and why:** The item no longer gets the "(+NBT)" line, as since 1.20.5.
* **Transformer:** [`asm/PickBlockTransformer`](../src/main/java/com/exiledradio/backportcore/asm/PickBlockTransformer.java). **Hooks:** [`presentation/versions/LookHooks`](../src/main/java/com/exiledradio/backportcore/presentation/versions/LookHooks.java)

### P194: Core shaders of resource packs

* **Where:** RenderGlobal, EntityRenderer, ParticleManager, FontRenderer, RenderItem, GlStateManager, WorldVertexBufferUploader and others: the methods that draw
* **What and why:** Marks what the game draws (sky, terrain, text, a glint), so that a pack's shader of the same kind can take over. Without such a pack each call returns at once.
* **Transformer:** [`asm/CoreShadersTransformer`](../src/main/java/com/exiledradio/backportcore/asm/CoreShadersTransformer.java). **Hooks:** [`client/posteffect/CoreShaders`](../src/main/java/com/exiledradio/backportcore/client/posteffect/CoreShaders.java)

### P195: Item models of later packs

* **Where:** RenderItem.getItemModelWithOverrides, renderItem; ForgeHooksClient.shouldCauseReequipAnimation; ItemRenderer.renderItemInFirstPerson; EntityLivingBase.updateItemUse, renderBrokenItemStack; ParticleBreaking
* **What and why:** Items are drawn with the model a later pack chooses by what the stack carries.
* **Transformer:** [`asm/ItemModelsTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ItemModelsTransformer.java). **Hooks:** [`client/modernpacks/ItemModelHooks`](../src/main/java/com/exiledradio/backportcore/client/modernpacks/ItemModelHooks.java), [`item/Crumbs`](../src/main/java/com/exiledradio/backportcore/item/Crumbs.java)

## Other mods and the crash report

### P21: Dyed candles at Quark's enchanting table

* **Where:** Quark: TileMatrixEnchanter.getEnchantPowerAt
* **What and why:** Quark only knows its own candle block, which Core hides beside the backports' candles. Theirs now have the same influence.
* **Transformer:** [`asm/QuarkCandlesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/QuarkCandlesTransformer.java). **Hooks:** [`compat/QuarkCandles`](../src/main/java/com/exiledradio/backportcore/compat/QuarkCandles.java)

### P93: Which mod a crash comes from

* **Where:** CrashReport constructor, saveToFile
* **What and why:** Forge does not show the crash to the parts that write the report. Core needs it to name the mod.
* **Transformer:** [`asm/CrashReportTransformer`](../src/main/java/com/exiledradio/backportcore/asm/CrashReportTransformer.java). **Hooks:** [`util/CrashCheck`](../src/main/java/com/exiledradio/backportcore/util/CrashCheck.java)

### P103: Item My Hold: model of the pufferfish

* **Where:** Item My Hold: HandModelCache
* **What and why:** The mod takes the tropical fish for the pufferfish; the item damage is corrected from 2 to 3.
* **Transformer:** [`asm/ItemMyHoldTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ItemMyHoldTransformer.java). No hook: the change is in the bytecode alone.

### P104: Item My Hold: movement of the pufferfish

* **Where:** Item My Hold: HeldItemRenderer.isPufferfishItem
* **What and why:** The same number in a second place.
* **Transformer:** [`asm/ItemMyHoldTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ItemMyHoldTransformer.java). No hook: the change is in the bytecode alone.

### P105: Item My Hold: held blocks

* **Where:** Item My Hold: PoseFix.heldState
* **What and why:** The mod takes an item's damage for the block's metadata, so dyed slabs and stairs were held in the wrong color. The state the item would place is held instead.
* **Transformer:** [`asm/ItemMyHoldTransformer`](../src/main/java/com/exiledradio/backportcore/asm/ItemMyHoldTransformer.java). **Hooks:** [`compat/client/ItemMyHoldHooks`](../src/main/java/com/exiledradio/backportcore/compat/client/ItemMyHoldHooks.java)

### P137: OptiFine and later resource packs

* **Where:** OptiFine: Config.getResourcePacks
* **What and why:** OptiFine takes the packs from the list, not from the game's resource manager. It now gets Core's view of a pack, with 1.12.2's names, so connected textures fit.
* **Transformer:** [`asm/OptiFinePacksTransformer`](../src/main/java/com/exiledradio/backportcore/asm/OptiFinePacksTransformer.java). **Hooks:** [`client/modernpacks/ModernPacks`](../src/main/java/com/exiledradio/backportcore/client/modernpacks/ModernPacks.java)

### P274: JourneyMap: new map icons

* **Where:** JourneyMap 6: TextureCache
* **What and why:** JourneyMap cuts an icon out of the old sheet for every map icon there is. With many new ones it read past the end and every world crashed.
* **Transformer:** [`asm/JourneyMapMarkersTransformer`](../src/main/java/com/exiledradio/backportcore/asm/JourneyMapMarkersTransformer.java). **Hooks:** [`map/MapIcons`](../src/main/java/com/exiledradio/backportcore/map/MapIcons.java)

### P275: JourneyMap: faces of mobs

* **Where:** JourneyMap 6: EntityHelper, MobIconCache
* **What and why:** JourneyMap makes a mob's face from its renderer. Some of the backports' renderers had none to offer, so it is given the one that has it.
* **Transformer:** [`asm/JourneyMapFacesTransformer`](../src/main/java/com/exiledradio/backportcore/asm/JourneyMapFacesTransformer.java). **Hooks:** [`horse/client/MapFaces`](../src/main/java/com/exiledradio/backportcore/horse/client/MapFaces.java)
