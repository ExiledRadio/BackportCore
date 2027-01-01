package com.exiledradio.backportcore.selftest;

import com.exiledradio.backportcore.asm.Asm;
import com.exiledradio.backportcore.asm.ExtendedFluidStatesTransformer;
import com.exiledradio.backportcore.map.MapIcons;
import com.exiledradio.backportcore.waterlog.Waterlogging;

import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.passive.IAnimals;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.launchwrapper.IClassTransformer;
import net.minecraft.launchwrapper.Launch;
import net.minecraft.tileentity.BannerPattern;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldEntitySpawner;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.storage.MapDecoration;
import net.minecraftforge.common.util.EnumHelper;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.BasicVerifier;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * docs/PATCHES.md: every patch applies, in this dev environment alongside Fluidlogged API's transformers, and
 * on the SRG-named classes a real game runs (Forge's own srgBin jar from the Gradle cache).
 *
 * <p>The client classes are never loaded on a dedicated server, so their bytes go through the class loader's
 * transformer chain by hand here (every transformer except Forge's side check, which would refuse them);
 * the result is checked for the hook calls and for a consistent stack in every method.
 */
public final class PatchTests {

    private static final String SRG_JAR = System.getProperty("user.home")
            + "/.gradle/caches/minecraft/net/minecraftforge/forge/1.12.2-14.23.5.2847/stable/39/forge-1.12.2-14.23.5.2847-srgBin.jar";


    /** class, patch, hook names that must appear, each with its count */
    private static final Object[][] CLASSES = {
            {"net.minecraft.entity.EntityLivingBase", "P1", new String[] {"beforeTravel", "waterSlowDown", "waterGravity"}},
            {"net.minecraft.client.entity.EntityPlayerSP", "P2", new String[] {"beforeLivingUpdate"}},
            {"net.minecraft.client.model.ModelBiped", "P3", new String[] {"beforeAngles", "afterHead", "afterAngles"}},
            {"net.minecraft.client.renderer.entity.RenderPlayer", "P4", new String[] {"applyRotations"}},
            {"net.minecraft.client.renderer.EntityRenderer", "P5", new String[] {"cameraEyeHeight"}},
            {"net.minecraft.client.gui.GuiMainMenu", "P6", new String[] {"renderSkybox", "drawGradient*2"}},
            {"net.minecraft.client.Minecraft", "P7", new String[] {"processKeyF3"}},
            {"net.minecraft.world.biome.BiomeProvider", "P8", new String[] {"findBiomePosition"}},
            {"net.minecraft.world.gen.structure.MapGenVillage", "P9", new String[] {"villageBiomes"}},
            {"net.minecraft.world.gen.layer.GenLayer", "P10", new String[] {"similarBiomes"}},
            {"net.minecraft.world.gen.layer.GenLayerBiomeEdge", "P11", new String[] {"canBeNeighbors"}},
            {"net.minecraft.client.gui.GuiButton", "P12", new String[] {"buttonTextColor*2"}},
            {"net.minecraftforge.fml.client.config.GuiButtonExt", "P12", new String[] {"buttonTextColor*2"}},
            {"net.minecraft.client.gui.GuiIngame", "P13", new String[] {"drawChat"}},
            {"net.minecraftforge.client.GuiIngameForge", "P13", new String[] {"drawChat"}},
            {"net.minecraft.client.gui.GuiChat", "P14", new String[] {"chatComponent*2", "chatBoxColor"}},
            {"net.minecraft.client.renderer.RenderGlobal", "P15", new String[] {"skyColor", "cloudHeight*2"}},
            {"net.minecraft.client.renderer.EntityRenderer", "P16", new String[] {"skyColor", "cloudLayer*2"}},
            {"net.minecraft.client.renderer.RenderGlobal", "P17", new String[] {"nearbyDistanceSq", "needsImmediateUpdate*2"}},
            {"net.minecraft.client.renderer.RenderGlobal", "P18", new String[] {"terrainStart"}},
            {"net.minecraft.client.gui.GuiScreen", "P31", new String[] {"menuDirt", "menuWorldGradient"}},
            {"net.minecraft.client.gui.GuiSlot", "P31", new String[] {"listBackground", "listOverlay*2", "listMaxScroll"}},
            {"net.minecraft.client.Minecraft", "P32", new String[] {"narratorCtrl"}},
            {"net.minecraft.entity.player.EntityPlayer", "P33", new String[] {"eyesFor", "eyeHeight"}},
            {"net.minecraft.world.storage.MapDecoration", "P34", new String[] {"render"}},
            {"net.minecraft.block.BlockPane", "P35", new String[] {"torchOnPane"}},
            {"net.minecraft.world.biome.Biome", "P36", new String[] {"switchIndex"}},
            {"net.minecraft.world.WorldEntitySpawner", "P37", new String[] {"feet", "head"}},
            {"net.minecraft.server.MinecraftServer", "P38", new String[] {"msPerTick*4", "runTick*2", "functions"}},
            {"net.minecraft.world.World", "P39", new String[] {"skipEntity", "updateTile"}},
            {"net.minecraft.world.WorldServer", "P39", new String[] {"frozenWorldTick"}},
            {"net.minecraft.client.multiplayer.WorldClient", "P40", new String[] {"setTotalWorldTime", "setWorldTime"}},
            {"net.minecraft.client.Minecraft", "P40", new String[] {"updateParticles", "animateTick"}},
            {"net.minecraft.client.renderer.entity.RenderManager", "P40", new String[] {"entityPartialTicks"}},
            {"net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher", "P40", new String[] {"tilePartialTicks"}},
            {"net.minecraft.block.BlockJukebox", "P41", new String[] {"has", "signal"}},
            {"net.minecraft.client.Minecraft", "P42", new String[] {"borderlessToggle"}},
            {"net.minecraft.world.biome.BiomeColorHelper", "P44", new String[] {"colorBiome"}},
            {"net.minecraft.world.biome.BiomeColorHelper", "P68", new String[] {"low*2", "high*2", "count*3"}},
            {"net.minecraft.world.storage.MapData", "P43", new String[] {"enter", "facing"}},
            {"net.minecraft.world.World", "P46", new String[] {"entityArea", "tileLoaded"}},
            {"net.minecraft.world.WorldServer", "P46", new String[] {"scheduledTickLoaded", "randomTickChunks"}},
            {"net.minecraft.client.gui.inventory.GuiContainerCreative", "P47", new String[] {"tabCount", "openTab", "tabsOnPage*2",
                    "pageOf", "searchTooltipTab", "isMouseOverTab", "renderCreativeInventoryHoveringText", "drawTab"}},
            {"net.minecraft.client.gui.toasts.GuiToast$ToastInstance", "P50", new String[] {"toastTime"}},
            {"net.minecraft.client.gui.GuiSubtitleOverlay", "P50", new String[] {"subtitleTime", "subtitleFade"}},
            {"net.minecraft.client.gui.GuiIngame", "P50", new String[] {"highlightTicks"}},
            {"net.minecraft.client.Minecraft", "P51", new String[] {"closeRequested"}},
            // Paulscode's library is not in Forge's SRG jar: the dev chain checks it.
            {"paulscode.sound.libraries.LibraryLWJGLOpenAL", "P52", new String[] {"createAL"}},
            {"net.minecraft.client.gui.GuiTextField", "P61", new String[] {"textFieldFrame"}},
            {"net.minecraft.client.gui.GuiOptionSlider", "P62", new String[] {"sliderHandleRow*2"}},
            {"net.minecraft.client.gui.GuiSlider", "P62", new String[] {"sliderHandleRow*2"}},
            {"net.minecraft.client.gui.GuiScreenOptionsSounds$Button", "P62", new String[] {"sliderHandleRow*2"}},
            {"net.minecraftforge.fml.client.config.GuiSlider", "P62", new String[] {"sliderHandleRow"}},
            {"net.minecraft.client.renderer.InventoryEffectRenderer", "P57", new String[] {"inventoryEffects"}},
            {"net.minecraft.client.gui.recipebook.GuiRecipeBook", "P58", new String[] {"recipeSearchBox"}},
            {"net.minecraft.client.gui.GuiSubtitleOverlay", "P59", new String[] {"subtitleBoxColor"}},
            {"net.minecraft.client.Minecraft", "P60", new String[] {"profilerPie"}},
            {"net.minecraft.client.renderer.EntityRenderer", "P65", new String[] {"modernLightmap"}},
            // P66 (the icon on vanilla's toast) and P94 (crafting recipes to Core's one toast): one transformer.
            {"net.minecraft.client.gui.toasts.RecipeToast", "P94", new String[] {"recipeToastIcon", "recipeUnlocked"}},
            {"net.minecraftforge.fml.common.AutomaticEventSubscriber", "P121", new String[] {"sorted"}},
            {"net.minecraft.item.ItemBlock", "P122", new String[] {"subItems", "translationKey"}},
            {"net.minecraft.client.renderer.EntityRenderer", "P73", new String[] {"damageTilt"}},
            {"net.minecraft.client.renderer.RenderItem", "P74", new String[] {"glintTime*2", "glintColor*2"}},
            {"net.minecraft.client.renderer.entity.layers.LayerArmorBase", "P75", new String[] {"glintTicks", "glintComponent*3"}},
            {"net.minecraft.client.Minecraft", "P76", new String[] {"pickedBlock*2"}},
            {"net.minecraft.client.gui.inventory.GuiInventory", "P78", new String[] {"inventoryPreview"}},
            {"net.minecraft.client.gui.inventory.GuiContainerCreative", "P78", new String[] {"creativePreview"}},
            // P79 adds a test, no hook call: the class must change and verify.
            {"net.minecraft.entity.EntityLivingBase", "P79", new String[] {}},
            {"net.minecraft.entity.Entity", "P80", new String[] {"landed"}},
            {"net.minecraft.block.BlockCauldron", "P81", new String[] {"rainFill"}},
            {"net.minecraft.world.World", "P82", new String[] {"blockDestroyed"}},
            {"net.minecraft.entity.EntityLivingBase", "P83", new String[] {"stoppedUsing"}},
            {"net.minecraft.block.BlockPistonBase", "P84", new String[] {"tileEntityStopsPiston"}},
            {"net.minecraft.block.BlockPistonBase", "P85", new String[] {"destroyedByPiston"}},
            {"net.minecraft.world.WorldServer", "P86", new String[] {"decides", "enoughDeepSleeping", "sleepersChanged"}},
            {"net.minecraft.world.GameRules", "P96", new String[] {"isAlias*7", "getString", "getBoolean", "getInt", "hasRule", "areSameType", "setOrCreateGameRule", "addGameRule"}},
            {"net.minecraft.world.WorldEntitySpawner", "P90", new String[] {"allowed"}},
            {"net.minecraft.client.gui.GuiButton", "P92", new String[] {"button"}},
            {"net.minecraft.client.gui.GuiButtonImage", "P92", new String[] {"button"}},
            {"net.minecraftforge.fml.client.config.GuiButtonExt", "P92", new String[] {"button"}},
            {"net.minecraft.client.gui.GuiTextField", "P92", new String[] {"textField"}},
            {"net.minecraft.client.gui.GuiSlot", "P92", new String[] {"list"}},
            // Every return of writeTemplate (five in 1.12.2's) hands its result on.
            {"net.minecraft.world.gen.structure.template.TemplateManager", "P98", new String[] {"beforeWriteTemplate", "afterWriteTemplate*5"}},
            // launchIntegratedServer's one Thread.sleep(200L) between loading-screen frames.
            {"net.minecraft.client.Minecraft", "P100", new String[] {"worldLoadWait"}},
            // P472 only takes "final" off a field.
            {"net.minecraft.tileentity.BannerPattern", "P472", new String[] {}},
            {"net.minecraft.world.storage.MapDecoration$Type", "P472", new String[] {}},
            {"net.minecraft.entity.projectile.EntityArrow", "P99", new String[] {"arrowTraceStart", "arrowTraceEnd", "arrowStuckBox"}},
            // Every return of getNamedIdFrom (four in 1.12.2's) goes through the alias lookup.
            {"net.minecraft.item.ItemMonsterPlacer", "P101", new String[] {"eggId*4"}},
            // Forge's makeBakedQuad (the one that does the work) passes its UVs through shrink once.
            {"net.minecraft.client.renderer.block.model.FaceBakery", "P119", new String[] {"shrink"}},
            // P120: the atlas load, the holder's two sizes, the slot placement and both animation uploads.
            {"net.minecraft.client.renderer.texture.TextureMap", "P120", new String[] {"atlasBegin", "atlasUpload"}},
            {"net.minecraft.client.renderer.texture.Stitcher$Holder", "P120-holder", new String[] {"paddedWidth", "paddedHeight"}},
            {"net.minecraft.client.renderer.texture.Stitcher", "P120-slots", new String[] {"slotSprite"}},
            {"net.minecraft.client.renderer.texture.TextureAtlasSprite", "P120-anim", new String[] {"atlasUpload*2"}},
            {"net.minecraft.client.gui.GuiIngame", "P165", new String[] {"sidebar"}},
            {"net.minecraft.client.gui.GuiPlayerTabOverlay", "P165", new String[] {"tab"}},
            {"net.minecraft.client.renderer.entity.RenderPlayer", "P165", new String[] {"belowName"}},
            {"net.minecraft.entity.player.EntityPlayer", "P166", new String[] {"shieldBlocked"}},
            {"net.minecraft.entity.EntityLivingBase", "P166", new String[] {"resisting"}},
            {"net.minecraft.advancements.critereon.VillagerTradeTrigger", "P170", new String[] {"villagerTrade"}},
            {"net.minecraft.advancements.critereon.CuredZombieVillagerTrigger", "P170", new String[] {"curedZombieVillager"}},
            {"net.minecraft.advancements.critereon.SummonedEntityTrigger", "P170", new String[] {"summonedEntity"}},
            {"net.minecraft.advancements.critereon.BrewedPotionTrigger", "P170", new String[] {"brewedPotion"}},
            {"net.minecraft.advancements.critereon.EnterBlockTrigger", "P170", new String[] {"enterBlock"}},
            {"net.minecraft.advancements.critereon.ItemDurabilityTrigger", "P170", new String[] {"itemDurabilityChanged"}},
            {"net.minecraft.entity.projectile.EntityThrowable", "P180", new String[] {"beforeMove", "rayTrace", "afterMove"}},
            // applyArmor wears out the piece that took the hit, then every piece for what armor points absorbed.
            {"net.minecraftforge.common.ISpecialArmor$ArmorProperties", "P196", new String[] {"worn*2"}},
    };

    /**
     * Calls of the game that a patch works around but has to leave in place, since a mod's mixin {@code @Redirect} on one
     * stops the game when it is gone: class, patch, MCP name, SRG name, descriptor, how many.
     */
    private static final Object[][] KEPT_CALLS = {
            // Aqua Acrobatics (EntityThrowableMixin).
            {"net.minecraft.entity.projectile.EntityThrowable", "P180", "rayTraceBlocks", "func_72933_a",
                    "(Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Vec3d;)Lnet/minecraft/util/math/RayTraceResult;", 1},
            // Better Hurt Timer and Worse Hurt Timer (DamageSpecialArmorMixin).
            {"net.minecraftforge.common.ISpecialArmor$ArmorProperties", "P196", "damageItem", "func_77972_a",
                    "(ILnet/minecraft/entity/EntityLivingBase;)V", 2},
    };

    private PatchTests() {
    }

    static void schedule() {
        then(1, "patches in the running game", world -> {
            check("P1 applied when EntityLivingBase loaded (dev, beside Fluidlogged API)", "applied".equals(Asm.state("P1")), Asm.state("P1"));
            check("coremod is registered with FML", isTransformerRegistered(), "");
            // Before the SRG run below, which reports P46 skipped on vanilla's (Forge-less) World.
            check("P46 applied when World and WorldServer loaded", "applied".equals(Asm.state("P46")), Asm.state("P46"));
            check("P91 applied with P46 (waiting ticks kept by chunk)", "applied".equals(Asm.state("P91")), Asm.state("P91"));
        });
        then(1, "P36: a creature type added after the spawn list switch ran", world -> {
            check("P36 applied when Biome loaded", "applied".equals(Asm.state("P36")), Asm.state("P36"));
            Biome plains = Biomes.PLAINS;
            plains.getSpawnableList(EnumCreatureType.MONSTER); // the switch has run: its table exists
            int before = EnumCreatureType.values().length;
            EnumCreatureType late = EnumHelper.addCreatureType("BACKPORTCORE_SELFTEST_LATE", IAnimals.class, 0, Material.AIR, true, false);
            check("late type is past the table's end (ordinal " + late.ordinal() + ", " + before + " types when the switch ran)",
                    late.ordinal() >= before, late.ordinal());
            List<Biome.SpawnListEntry> list = null;
            String error = null;
            try {
                list = plains.getSpawnableList(late);
            } catch (RuntimeException e) {
                error = e.toString();
            }
            check("getSpawnableList(late type) returns Forge's empty modded list instead of throwing",
                    list != null && list.isEmpty(), error);
            check("the same list comes back the second time (Forge's modSpawnableLists)", list != null && list == plains.getSpawnableList(late), "");
            check("vanilla types still get their own lists", plains.getSpawnableList(EnumCreatureType.CREATURE) == plains.getSpawnableList(EnumCreatureType.CREATURE)
                    && !plains.getSpawnableList(EnumCreatureType.CREATURE).isEmpty(), "");
        });
        then(1, "P472: constants added after values() is compiled", world -> {
            // Far more calls than Java needs to compile values(), and a pause for the compiler's own thread to finish.
            int patterns = 0;
            int markers = 0;
            for (int round = 0; round < 20; round++) {
                for (int i = 0; i < 20000; i++) {
                    patterns = countPatterns();
                    markers = countMarkers();
                }
                try {
                    Thread.sleep(10);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            BannerPattern pattern = EnumHelper.addEnum(BannerPattern.class, "BACKPORT_SELFTEST_LATE", new Class<?>[] {String.class, String.class},
                    "selftest_late", "bcst_late");
            check("P472 applied when BannerPattern loaded", "applied".equals(Asm.state("P472")), Asm.state("P472"));
            check("P472: a banner pattern added late is in values()", pattern != null && countPatterns() == patterns + 1
                    && BannerPattern.values()[patterns] == pattern, patterns + " -> " + countPatterns());
            MapDecoration.Type marker = MapIcons.get("selftest_late", MapIcons.LIGHT_GRAY);
            check("P472: a map marker added late is in values()", countMarkers() == markers + 1
                    && MapDecoration.Type.values()[markers] == marker, markers + " -> " + countMarkers());
        });
        then(1, "P37: no ground spawn in a block that holds water", world -> {
            check("P37 applied when WorldEntitySpawner loaded", "applied".equals(Asm.state("P37")), Asm.state("P37"));
            EntityLiving.SpawnPlacementType ground = EntityLiving.SpawnPlacementType.ON_GROUND;
            BlockPos floor = new BlockPos(4400, 150, 4400);
            BlockPos feet = floor.up();
            BlockPos head = feet.up();
            world.setBlockState(floor, Blocks.GRASS.getDefaultState(), 2);
            world.setBlockState(feet, Blocks.AIR.getDefaultState(), 2);
            world.setBlockState(head, Blocks.AIR.getDefaultState(), 2);
            world.setBlockState(head.up(), Blocks.AIR.getDefaultState(), 2);
            check("control: grass with air above is a ground spawn spot", WorldEntitySpawner.canCreatureTypeSpawnBody(ground, world, feet), "");
            world.setBlockState(feet, TestBlocks.optional.getDefaultState(), 2);
            check("control: the same block dry (not liquid material, not a full cube) is still a spot",
                    !Waterlogging.hasWater(world, feet) && WorldEntitySpawner.canCreatureTypeSpawnBody(ground, world, feet), world.getBlockState(feet));
            Waterlogging.setWater(world, feet, true, 2);
            check("the feet block holds water (kelp, seagrass, waterlogged)", Waterlogging.hasWater(world, feet), world.getBlockState(feet));
            check("water held at the feet: no ground spawn (1.13's fluid check)", !WorldEntitySpawner.canCreatureTypeSpawnBody(ground, world, feet), "");
            // Dry: air alone leaves the block's water behind, and water at the feet would refuse the spawn by itself.
            world.setBlockState(feet, Blocks.AIR.getDefaultState(), 2 | Waterlogging.REMOVE_WATER);
            check("control: the feet are air again", world.isAirBlock(feet), world.getBlockState(feet));
            Waterlogging.placeWithWater(world, head, TestBlocks.optional.getDefaultState(), 2);
            Waterlogging.setWater(world, head, true, 2);
            check("water held at the head: no ground spawn", Waterlogging.hasWater(world, head)
                    && !WorldEntitySpawner.canCreatureTypeSpawnBody(ground, world, feet), world.getBlockState(head));
            world.setBlockState(head, Blocks.WATER.getDefaultState(), 2);
            check("in-water spawning is unchanged: water over water", world.setBlockState(feet, Blocks.WATER.getDefaultState(), 2)
                    && world.setBlockState(floor, Blocks.WATER.getDefaultState(), 2)
                    && WorldEntitySpawner.canCreatureTypeSpawnBody(EntityLiving.SpawnPlacementType.IN_WATER, world, feet), "");
            for (BlockPos p : new BlockPos[] {floor, feet, head}) {
                world.setBlockState(p, Blocks.AIR.getDefaultState(), 2);
            }
        });
        then(1, "P273: a sound file that cannot be opened is skipped", world -> {
            // The sound thread's own steps (LibraryLWJGLOpenAL.loadSound): initialize, readAll, cleanup.
            if (paulscode.sound.SoundSystemConfig.getLogger() == null) {
                // A server has none, and the codec logs through it.
                paulscode.sound.SoundSystemConfig.setLogger(new paulscode.sound.SoundSystemLogger());
            }
            java.io.File broken = new java.io.File("p273-broken.ogg").getAbsoluteFile();
            try {
                java.nio.file.Files.write(broken.toPath(), new byte[20000]);
                unopened("a missing file", new java.io.File("no-such-sound.ogg").getAbsoluteFile());
                check("P273 applied when CodecJOrbis loaded", "applied".equals(Asm.state("P273")), Asm.state("P273"));
                unopened("a damaged file", broken);
            } catch (Exception e) {
                check("P273: the test ran", false, e);
            } finally {
                broken.delete();
            }
        });
        then(1, "P274: JourneyMap cuts only the markers on vanilla's sheet", world -> {
            // Its code, as short as it can be: the sheet's name, then every type.
            org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
            String type = "net/minecraft/world/storage/MapDecoration$Type";
            w.visit(org.objectweb.asm.Opcodes.V1_8, org.objectweb.asm.Opcodes.ACC_PUBLIC, "journeymap/client/texture/TextureCache", null, "java/lang/Object", null);
            org.objectweb.asm.MethodVisitor v = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_STATIC, "cut", "()[L" + type + ";", null, null);
            v.visitCode();
            v.visitLdcInsn("textures/map/map_icons.png");
            v.visitInsn(org.objectweb.asm.Opcodes.POP);
            v.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESTATIC, type, "values", "()[L" + type + ";", false);
            v.visitInsn(org.objectweb.asm.Opcodes.ARETURN);
            v.visitMaxs(0, 0);
            v.visitEnd();
            w.visitEnd();
            String map = "journeymap.client.texture.TextureCache";
            byte[] out = new com.exiledradio.backportcore.asm.JourneyMapMarkersTransformer().transform(map, map, w.toByteArray());
            Object[] cut;
            try {
                cut = (Object[]) new ClassLoader(PatchTests.class.getClassLoader()) {
                    Class<?> of(byte[] b) {
                        return defineClass(map, b, 0, b.length);
                    }
                }.of(out).getMethod("cut").invoke(null);
            } catch (ReflectiveOperationException | LinkageError e) {
                check("P274: the patched code runs", false, e);
                return;
            }
            net.minecraft.world.storage.MapDecoration.Type own = com.exiledradio.backportcore.map.MapIcons.get("plains_village", com.exiledradio.backportcore.map.MapIcons.LIGHT_GRAY);
            java.util.List<Object> got = java.util.Arrays.asList(cut);
            check("P274: vanilla's ten markers", got.containsAll(java.util.Arrays.asList(net.minecraft.world.storage.MapDecoration.Type.values()).subList(0, 10)), got);
            check("P274: none of the backports'", !got.contains(own) && got.size() <= 16, got);
        });
        then(1, "P275: JourneyMap asks Core for the renderer with the face", world -> {
            String manager = "net/minecraft/client/renderer/entity/RenderManager";
            String desc = "(Lnet/minecraft/entity/Entity;)Lnet/minecraft/client/renderer/entity/Render;";
            for (String name : new String[] {"journeymap.client.render.draw.MobIconCache", "journeymap.client.model.entity.EntityHelper",
                    "journeymap.client.render.draw.Other"}) {
                org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
                w.visit(org.objectweb.asm.Opcodes.V1_8, org.objectweb.asm.Opcodes.ACC_PUBLIC, name.replace('.', '/'), null, "java/lang/Object", null);
                org.objectweb.asm.MethodVisitor v = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_STATIC,
                        "of", "(L" + manager + ";" + desc.substring(1), null, null);
                v.visitCode();
                v.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
                v.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 1);
                v.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKEVIRTUAL, manager, "func_78713_a", desc, false);
                v.visitInsn(org.objectweb.asm.Opcodes.ARETURN);
                v.visitMaxs(0, 0);
                v.visitEnd();
                w.visitEnd();
                org.objectweb.asm.tree.ClassNode node = new org.objectweb.asm.tree.ClassNode();
                new org.objectweb.asm.ClassReader(new com.exiledradio.backportcore.asm.JourneyMapFacesTransformer()
                        .transform(name, name, w.toByteArray())).accept(node, 0);
                String called = null;
                for (org.objectweb.asm.tree.AbstractInsnNode n = node.methods.get(0).instructions.getFirst(); n != null; n = n.getNext()) {
                    if (n instanceof org.objectweb.asm.tree.MethodInsnNode) {
                        called = ((org.objectweb.asm.tree.MethodInsnNode) n).name;
                    }
                }
                String want = name.endsWith("Cache") ? "face" : name.endsWith("Helper") ? "renderer" : "func_78713_a";
                check("P275: " + name.substring(name.lastIndexOf('.') + 1), want.equals(called), called);
            }
        });
        then(1, "P90: spawn rules checked before the mob is built", world -> {
            check("P90 applied when WorldEntitySpawner loaded", "applied".equals(Asm.state("P90")), Asm.state("P90"));
            Biome.SpawnListEntry giant = new Biome.SpawnListEntry(net.minecraft.entity.monster.EntityGiantZombie.class, 1, 1, 1);
            Biome.SpawnListEntry pig = new Biome.SpawnListEntry(net.minecraft.entity.passive.EntityPig.class, 1, 1, 1);
            BlockPos low = new BlockPos(4400, 40, 4400);
            BlockPos high = new BlockPos(4400, 90, 4400);
            com.exiledradio.backportcore.worldgen.SpawnPrechecks.register(net.minecraft.entity.monster.EntityGiantZombie.class,
                    (w, pos) -> pos.getY() < 64);
            check("a registered check refuses its positions",
                    !com.exiledradio.backportcore.worldgen.SpawnPrechecks.allowed(true, world, giant, low), "");
            check("and allows the others", com.exiledradio.backportcore.worldgen.SpawnPrechecks.allowed(true, world, giant, high), "");
            check("the world's refusal stays a refusal",
                    !com.exiledradio.backportcore.worldgen.SpawnPrechecks.allowed(false, world, giant, high), "");
            check("a mob with no check keeps the world's answer",
                    com.exiledradio.backportcore.worldgen.SpawnPrechecks.allowed(true, world, pig, low), "");
        });
        then(1, "P37: chunk generation's animals stay out of a kelp bed", world -> {
            // 16 x 16 columns at y 200: stone, two plant blocks (a kelp column's shape), then water or air.
            int wet = bed(world, 4800, true);
            int dry = bed(world, 4832, false);
            check("generation spawning on the dry bed still places animals (the path works)", dry > 0, dry);
            check("no animal placed in the waterlogged bed", wet == 0, wet);
        });
        then(1, "patches through the dev transformer chain", world -> {
            for (Object[] c : CLASSES) {
                String name = (String) c[0];
                byte[] raw = Launch.classLoader.getClassBytes(name);
                if (!check("dev bytes of " + name, raw != null)) {
                    continue;
                }
                byte[] out = raw;
                for (IClassTransformer t : Launch.classLoader.getTransformers()) {
                    if (t.getClass().getName().endsWith("SideTransformer")) {
                        continue;
                    }
                    out = t.transform(name, name, out);
                }
                verify("dev " + c[1], name, out, (String[]) c[2]);
                verifyKept("dev " + c[1], name, out);
                if (name.endsWith("EntityPlayerSP")) {
                    check("dev P2 beside Fluidlogged API: its own sprint hook is still there",
                            countCalls(read(out), "canFlyDisableSprint") == 1, countCalls(read(out), "canFlyDisableSprint"));
                }
                if (name.endsWith("EntityLivingBase")) {
                    check("dev P1 beside Fluidlogged API: it still patched travel", countOwner(read(out), "git/jbredwards/fluidlogged_api") > 0, "");
                }
            }
        });
        then(1, "P20 on Chunk (dev and SRG names)", world -> {
            String state = Asm.state("P20");
            boolean cc = Launch.classLoader.findResource("com/exiledradio/cavesandcliffsbackport/height/Heights.class") != null;
            check("P20 " + (cc ? "applied with" : "left out without") + " Caves & Cliffs Backport",
                    cc ? "applied".equals(state) : "Caves & Cliffs Backport not installed".equals(state), state);
            byte[] dev = Launch.classLoader.getClassBytes("net.minecraft.world.chunk.Chunk");
            if (check("dev bytes of Chunk", dev != null)) {
                verifyP20("dev P20", ExtendedFluidStatesTransformer.patch(dev));
            }
            File jar = new File(SRG_JAR);
            if (jar.isFile()) {
                try (ZipFile zip = new ZipFile(jar)) {
                    ZipEntry entry = zip.getEntry("net/minecraft/world/chunk/Chunk.class");
                    if (check("SRG bytes of Chunk", entry != null)) {
                        verifyP20("SRG P20", ExtendedFluidStatesTransformer.patch(readAll(zip.getInputStream(entry))));
                    }
                }
            }
        });
        then(1, "patches on SRG names", world -> {
            File jar = new File(SRG_JAR);
            if (!check("Forge's SRG jar in the Gradle cache", jar.isFile(), SRG_JAR)) {
                return;
            }
            try (ZipFile zip = new ZipFile(jar)) {
                for (Object[] c : CLASSES) {
                    String name = (String) c[0];
                    if (name.startsWith("paulscode.")) {
                        continue;
                    }
                    if (name.startsWith("net.minecraftforge.")) {
                        // Forge's own classes are not in the SRG jar: Forge ships them with Mojang's obfuscated
                        // references, and FML's remapper gives them the same SRG names before these transformers
                        // run. The transformer matches both names; the dev chain above checks the shape.
                        continue;
                    }
                    ZipEntry entry = zip.getEntry(name.replace('.', '/') + ".class");
                    if (!check("SRG bytes of " + name, entry != null)) {
                        continue;
                    }
                    byte[] raw = readAll(zip.getInputStream(entry));
                    byte[] out = transformer((String) c[1]).transform(name, name, raw);
                    if ("P47".equals(c[1]) && name.endsWith(".GuiContainerCreative")) {
                        // Forge pages the creative tabs (Arrays.copyOfRange, the tab count); the SRG jar is vanilla's,
                        // which has neither. The patch must leave it alone there; the dev chain above checks the patch.
                        check("SRG P47 on unpaged GuiContainerCreative: left alone (Forge's paging missing)", out == raw, Asm.state("P47"));
                        continue;
                    }
                    if ("P119".equals(c[1])) {
                        // Forge adds the ITransformation makeBakedQuad; the SRG jar is vanilla's, which has only the
                        // ModelRotation one. The patch must leave it alone there; the dev chain above checks the patch.
                        check("SRG P119 on unpatched FaceBakery: left alone (Forge's overload missing)", out == raw, Asm.state("P119"));
                        continue;
                    }
                    if (name.endsWith(".MapDecoration")) {
                        // Forge adds MapDecoration.render(int); the SRG jar is vanilla's, which has none. The patch
                        // must leave it alone there; the dev chain above checks the patch.
                        check("SRG P34 on unpatched MapDecoration: left alone (Forge's render missing)", out == raw,
                                Asm.state("P34"));
                        continue;
                    }
                    if ("P46".equals(c[1])) {
                        // Forge's block entity check (isBlockLoaded(pos, false)) and getPersistentChunkIterable are
                        // Forge's patches; the SRG jar is vanilla's. P46 must leave it alone there, and the SRG names
                        // it looks for must be vanilla's.
                        check("SRG P46 on unpatched " + name + ": left alone (Forge's calls missing)", out == raw, Asm.state("P46"));
                        ClassNode n = read(raw);
                        boolean isWorld = name.endsWith(".World");
                        int srg = 0;
                        for (MethodNode m : n.methods) {
                            if (m.name.equals(isWorld ? "func_72866_a" : "func_72955_a")) {
                                for (AbstractInsnNode insn : m.instructions.toArray()) {
                                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals(isWorld ? "func_175663_a" : "func_175707_a")) {
                                        srg++;
                                    }
                                }
                            }
                        }
                        check("SRG P46: " + (isWorld ? "updateEntityWithOptionalForce calls func_175663_a" : "tickUpdates calls func_175707_a") + " once",
                                srg == 1, srg);
                        if (!isWorld) {
                            int put = 0;
                            boolean pending = false;
                            for (MethodNode m : n.methods) {
                                pending |= m.name.equals("func_175712_a") && m.desc.equals("(Lnet/minecraft/world/gen/structure/StructureBoundingBox;Z)Ljava/util/List;");
                                if (m.name.equals("func_72955_a")) {
                                    for (AbstractInsnNode insn : m.instructions.toArray()) {
                                        if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals("func_175684_a")) {
                                            put++;
                                        }
                                    }
                                }
                            }
                            check("SRG P91: tickUpdates puts back with func_175684_a once, getPendingBlockUpdates is func_175712_a",
                                    put == 1 && pending, put + " " + pending);
                        }
                        continue;
                    }
                    if (name.endsWith(".WorldEntitySpawner") && "P37".equals(c[1])) {
                        // Forge moves the spawn spot check into canCreatureTypeSpawnBody; the SRG jar is vanilla's,
                        // where it is still in canCreatureTypeSpawnAtLocation. P37 must leave it alone there, and
                        // the SRG name it looks for must be the one vanilla's check calls (twice). (P90's entry, the
                        // same class, is checked as a patch below.)
                        check("SRG P37 on unpatched WorldEntitySpawner: left alone (Forge's canCreatureTypeSpawnBody missing)",
                                out == raw, Asm.state("P37"));
                        int srgCalls = 0;
                        for (MethodNode m : read(raw).methods) {
                            for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                                if (insn instanceof MethodInsnNode && "func_185331_a".equals(((MethodInsnNode) insn).name)) {
                                    srgCalls++;
                                }
                            }
                        }
                        check("SRG P37: vanilla's spot check calls func_185331_a (isValidEmptySpawnBlock) twice", srgCalls == 2, srgCalls);
                        continue;
                    }
                    if (name.endsWith(".GuiSlot") && "P31".equals(c[1])) {
                        // The SRG jar is vanilla's, without Forge's binary patches; P31's list half swaps Forge's
                        // drawContainerBackground call, which a real game has (Forge patches before any transformer).
                        // On vanilla's bytes it must leave the class alone; the dev chain above checks the patch.
                        check("SRG P31 on unpatched GuiSlot: left alone (Forge's drawContainerBackground missing)", out == raw,
                                Asm.state("P31-list"));
                        continue;
                    }
                    check("SRG " + c[1] + " transformed", out != raw, Asm.state((String) c[1]));
                    verify("SRG " + c[1], name, out, (String[]) c[2]);
                    verifyKept("SRG " + c[1], name, out);
                }
            }
        });
    }

    /** Counts one by one, as the game's own searches do, so that Java compiles {@code values()} into this method. */
    private static int countPatterns() {
        int count = 0;
        for (BannerPattern ignored : BannerPattern.values()) {
            count++;
        }
        return count;
    }

    private static int countMarkers() {
        int count = 0;
        for (MapDecoration.Type ignored : MapDecoration.Type.values()) {
            count++;
        }
        return count;
    }

    private static void unopened(String what, java.io.File file) throws Exception {
        final paulscode.sound.ICodec codec = (paulscode.sound.ICodec) Class.forName("paulscode.sound.codecs.CodecJOrbis").newInstance();
        final java.net.URL url = file.toURI().toURL();
        final Object[] end = {"still reading"};
        final boolean[] opened = {true};
        Thread t = new Thread(() -> {
            try {
                opened[0] = codec.initialize(url);
                Object sound = codec.readAll();
                codec.cleanup();
                end[0] = sound;
            } catch (Throwable e) {
                end[0] = e;
            }
        }, "P273 test");
        t.setDaemon(true);
        t.start();
        t.join(5000L);
        check("control: " + what + " does not open", !opened[0], "");
        check(what + " ends with no sound and no error (the sound thread looped for ever, and the game froze)", !t.isAlive() && end[0] == null, end[0]);
    }

    private static boolean isTransformerRegistered() {
        for (IClassTransformer t : Launch.classLoader.getTransformers()) {
            if (t.toString().contains("com.exiledradio.backportcore.asm.") || t.getClass().getName().contains("com.exiledradio.backportcore.asm.")) {
                return true;
            }
        }
        return false;
    }

    /** Builds a 16 x 16 bed at (x, 200, x), runs chunk generation's animal spawning over it, and counts what it placed. */
    private static int bed(net.minecraft.world.World world, int x0, boolean water) {
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = x0; z < x0 + 16; z++) {
                world.setBlockState(new BlockPos(x, 200, z), Blocks.STONE.getDefaultState(), 2);
                for (int y = 201; y <= 202; y++) {
                    BlockPos p = new BlockPos(x, y, z);
                    world.setBlockState(p, TestBlocks.plant.getDefaultState(), 2);
                    if (water) {
                        Waterlogging.setWater(world, p, true, 2);
                    }
                }
                for (int y = 203; y <= 206; y++) {
                    world.setBlockState(new BlockPos(x, y, z), water ? Blocks.WATER.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
                }
            }
        }
        java.util.Random random = new java.util.Random(37L);
        for (int i = 0; i < 400; i++) {
            WorldEntitySpawner.performWorldGenSpawning(world, Biomes.PLAINS, x0, x0, 16, 16, random);
        }
        net.minecraft.util.math.AxisAlignedBB box = new net.minecraft.util.math.AxisAlignedBB(x0, 199, x0, x0 + 16, 210, x0 + 16);
        List<net.minecraft.entity.passive.EntityAnimal> placed = world.getEntitiesWithinAABB(net.minecraft.entity.passive.EntityAnimal.class, box);
        for (net.minecraft.entity.passive.EntityAnimal a : placed) {
            a.setDead();
        }
        return placed.size();
    }

    private static IClassTransformer transformer(String patch) throws Exception {
        String cls;
        switch (patch) {
            case "P1": cls = "WaterTravelTransformer"; break;
            case "P2": cls = "PlayerSprintTransformer"; break;
            case "P3": cls = "BipedAnglesTransformer"; break;
            case "P4": cls = "PlayerRotationsTransformer"; break;
            case "P6": cls = "TitlePanoramaTransformer"; break;
            case "P7": cls = "DebugKeysTransformer"; break;
            case "P8": cls = "BiomeSearchTransformer"; break;
            case "P9": cls = "VillageBiomeTransformer"; break;
            case "P10": case "P11": cls = "BiomeNeighborsTransformer"; break;
            case "P12": case "P58": case "P61": case "P62": cls = "WidgetLooksTransformer"; break;
            case "P13": case "P14": cls = "ChatTransformer"; break;
            case "P15": case "P16": cls = "SkyColorTransformer"; break;
            case "P17": cls = "ChunkRebuildsTransformer"; break;
            case "P18": cls = "CameraTerrainTransformer"; break;
            case "P31": cls = "MenuBackgroundTransformer"; break;
            case "P32": cls = "NarratorHotkeyTransformer"; break;
            case "P33": cls = "EyeHeightTransformer"; break;
            case "P34": cls = "MapIconTransformer"; break;
            case "P35": cls = "PaneTorchTransformer"; break;
            case "P36": cls = "SpawnListSwitchTransformer"; break;
            case "P37": cls = "GroundSpawnTransformer"; break;
            case "P38": case "P39": case "P40": cls = "TickCommandTransformer"; break;
            case "P41": cls = "JukeboxSignalTransformer"; break;
            case "P42": cls = "FullscreenTransformer"; break;
            case "P44": cls = "BiomeColorTransformer"; break;
            case "P68": cls = "BiomeBlendTransformer"; break;
            case "P43": cls = "MapFacingTransformer"; break;
            case "P46": cls = "SimulationDistanceTransformer"; break;
            case "P47": cls = "CreativeTabsTransformer"; break;
            case "P50": cls = "NotificationTimeTransformer"; break;
            case "P51": cls = "QuitShortcutsTransformer"; break;
            case "P52": cls = "SoundDeviceTransformer"; break;
            case "P273": cls = "UnopenedSoundTransformer"; break;
            case "P274": cls = "JourneyMapMarkersTransformer"; break;
            case "P275": cls = "JourneyMapFacesTransformer"; break;
            case "P57": cls = "InventoryEffectsTransformer"; break;
            case "P59": cls = "SubtitleBoxTransformer"; break;
            case "P60": cls = "ProfilerPieTransformer"; break;
            case "P65": cls = "LightmapTransformer"; break;
            case "P66": case "P94": cls = "RecipeToastTransformer"; break;
            case "P73": cls = "DamageTiltTransformer"; break;
            case "P74": case "P75": cls = "GlintTransformer"; break;
            case "P76": cls = "PickBlockTransformer"; break;
            case "P78": cls = "InventoryPreviewTransformer"; break;
            case "P79": cls = "ElytraLookUpTransformer"; break;
            case "P80": case "P81": case "P82": case "P83": cls = "GameEventSourcesTransformer"; break;
            case "P84": case "P85": cls = "PistonTransformer"; break;
            case "P86": case "P87": cls = "SleepTransformer"; break;
            case "P96": cls = "GameRuleNamesTransformer"; break;
            case "P90": cls = "SpawnPrecheckTransformer"; break;
            case "P92": cls = "CursorShapesTransformer"; break;
            case "P98": cls = "StructureSaveTransformer"; break;
            case "P100": cls = "WorldLoadWaitTransformer"; break;
            case "P99": cls = "ArrowShapesTransformer"; break;
            case "P101": cls = "SpawnEggAliasTransformer"; break;
            case "P119": cls = "TextureEdgeTransformer"; break;
            case "P120": case "P120-holder": case "P120-slots": case "P120-anim": cls = "AtlasPaddingTransformer"; break;
            case "P121": cls = "SubscriberOrderTransformer"; break;
            case "P122": cls = "ItemBlockTransformer"; break;
            case "P472": cls = "EnumValuesTransformer"; break;
            case "P165": cls = "ScoreDrawTransformer"; break;
            case "P166": cls = "ModernStatsTransformer"; break;
            case "P180": cls = "ThrowableTransformer"; break;
            case "P196": cls = "EquippablesTransformer"; break;
            case "P170": cls = "NativeTriggersTransformer"; break;
            default: cls = "CameraHeightTransformer"; break;
        }
        return (IClassTransformer) Class.forName("com.exiledradio.backportcore.asm." + cls).newInstance();
    }

    private static void verify(String label, String name, byte[] out, String[] hooks) {
        ClassNode node = read(out);
        for (String spec : hooks) {
            // "name*2": that many calls; otherwise exactly one.
            int star = spec.indexOf('*');
            String hook = star < 0 ? spec : spec.substring(0, star);
            int want = star < 0 ? 1 : Integer.parseInt(spec.substring(star + 1));
            check(label + ": " + want + " call(s) to " + hook, countCalls(node, hook) == want, countCalls(node, hook));
        }
        String bad = null;
        for (MethodNode m : node.methods) {
            try {
                new Analyzer<BasicValue>(new BasicVerifier()).analyze(node.name, m);
            } catch (Exception e) {
                bad = m.name + m.desc + ": " + e.getMessage();
                break;
            }
        }
        check(label + ": every method of " + name + " verifies", bad == null, bad);
    }

    /** The calls of {@link #KEPT_CALLS} are still in the class this patch was checked on. */
    private static void verifyKept(String label, String name, byte[] out) {
        for (Object[] kept : KEPT_CALLS) {
            if (!name.equals(kept[0]) || !label.endsWith(" " + kept[1])) {
                continue;
            }
            int count = 0;
            for (MethodNode m : read(out).methods) {
                for (AbstractInsnNode insn : m.instructions.toArray()) {
                    if (insn instanceof MethodInsnNode && (((MethodInsnNode) insn).name.equals(kept[2]) || ((MethodInsnNode) insn).name.equals(kept[3]))
                            && ((MethodInsnNode) insn).desc.equals(kept[4])) {
                        count++;
                    }
                }
            }
            check(label + ": " + kept[2] + " is still called, for other mods' mixins", count == (Integer) kept[5], count);
        }
    }

    /** Every return of Chunk(World, int, int) calls SectionFluidStates.install first, and the class verifies. */
    private static void verifyP20(String label, byte[] out) {
        ClassNode node = read(out);
        int returns = 0;
        int calls = 0;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("<init>") || !m.desc.equals("(Lnet/minecraft/world/World;II)V")) {
                continue;
            }
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn.getOpcode() == org.objectweb.asm.Opcodes.RETURN) {
                    returns++;
                    AbstractInsnNode before = insn.getPrevious();
                    while (before != null && before.getOpcode() < 0) {
                        before = before.getPrevious();
                    }
                    if (before instanceof MethodInsnNode && ((MethodInsnNode) before).name.equals("install")
                            && ((MethodInsnNode) before).owner.endsWith("waterlog/fluidlogged/SectionFluidStates")) {
                        calls++;
                    }
                }
            }
        }
        check(label + ": install before each of Chunk(World, int, int)'s returns", returns > 0 && calls == returns,
                calls + "/" + returns);
        String bad = null;
        for (MethodNode m : node.methods) {
            try {
                new Analyzer<BasicValue>(new BasicVerifier()).analyze(node.name, m);
            } catch (Exception e) {
                bad = m.name + m.desc + ": " + e.getMessage();
                break;
            }
        }
        check(label + ": every method of Chunk verifies", bad == null, bad);
    }

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    private static int countCalls(ClassNode node, String hook) {
        int n = 0;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn instanceof MethodInsnNode && hook.equals(((MethodInsnNode) insn).name)
                        && ((((MethodInsnNode) insn).owner.startsWith("com/exiledradio/backportcore/pose/")
                        || ((MethodInsnNode) insn).owner.startsWith("com/exiledradio/backportcore/presentation/")
                        || ((MethodInsnNode) insn).owner.startsWith("com/exiledradio/backportcore/worldgen/")
                        || ((MethodInsnNode) insn).owner.startsWith("com/exiledradio/backportcore/render/")
                        || ((MethodInsnNode) insn).owner.startsWith("com/exiledradio/backportcore/map/")
                        || ((MethodInsnNode) insn).owner.startsWith("com/exiledradio/backportcore/mechanics/")
                        || ((MethodInsnNode) insn).owner.startsWith("com/exiledradio/backportcore/gamerules/")
                        || ((MethodInsnNode) insn).owner.startsWith("com/exiledradio/backportcore/command/")
                        || ((MethodInsnNode) insn).owner.startsWith("com/exiledradio/backportcore/mcfunction/")
                        || ((MethodInsnNode) insn).owner.startsWith("com/exiledradio/backportcore/simulation/")
                        || ((MethodInsnNode) insn).owner.startsWith("com/exiledradio/backportcore/creative/")
                        || ((MethodInsnNode) insn).owner.startsWith("com/exiledradio/backportcore/gameevent/")
                        || ((MethodInsnNode) insn).owner.startsWith("com/exiledradio/backportcore/advancement/")
                        || ((MethodInsnNode) insn).owner.startsWith("com/exiledradio/backportcore/structure/")
                        || ((MethodInsnNode) insn).owner.startsWith("com/exiledradio/backportcore/shape/")
                        || ((MethodInsnNode) insn).owner.startsWith("com/exiledradio/backportcore/ownership/")
                        || ((MethodInsnNode) insn).owner.startsWith("com/exiledradio/backportcore/pearl/")
                        || ((MethodInsnNode) insn).owner.startsWith("com/exiledradio/backportcore/worn/")
                        || ((MethodInsnNode) insn).owner.startsWith("com/exiledradio/backportcore/util/"))
                        || ((MethodInsnNode) insn).owner.startsWith("git/jbredwards/"))) {
                    n++;
                }
            }
        }
        return n;
    }

    private static int countOwner(ClassNode node, String ownerPrefix) {
        int n = 0;
        for (MethodNode m : node.methods) {
            if (!m.name.equals("travel") && !m.name.equals("func_191986_a")) {
                continue;
            }
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.startsWith(ownerPrefix)) {
                    n++;
                }
            }
        }
        return n;
    }

    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int r;
        while ((r = in.read(buf)) > 0) {
            out.write(buf, 0, r);
        }
        in.close();
        return out.toByteArray();
    }
}
