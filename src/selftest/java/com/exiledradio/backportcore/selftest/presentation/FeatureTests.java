package com.exiledradio.backportcore.selftest.presentation;

import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.locator.LocatorBar;
import com.exiledradio.backportcore.locator.LocatorMath;
import com.exiledradio.backportcore.presentation.Feature;
import com.exiledradio.backportcore.presentation.Features;
import com.exiledradio.backportcore.presentation.Presentation;
import com.exiledradio.backportcore.presentation.option.PresentationOption;
import com.exiledradio.backportcore.presentation.versions.Look115;
import com.exiledradio.backportcore.presentation.versions.Look118;
import com.exiledradio.backportcore.presentation.versions.Look121;
import com.exiledradio.backportcore.presentation.versions.Look264;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.MobEffects;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionEffect;
import net.minecraft.scoreboard.ScorePlayerTeam;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.GameType;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;

import java.lang.reflect.Field;
import java.util.UUID;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * Core 1.5.0's single features ({@code presentation.Features}, {@code CoreConfig.features}) and 1.21.6's locator bar
 * ({@code locator.LocatorBar}, {@code LocatorMath}): the settings' resolution, the server's waypoint rules with fake
 * players, and the bar's arithmetic against 1.21.11's.
 */
public final class FeatureTests {

    private FeatureTests() {
    }

    public static void schedule() {
        then(1, "features: settings", world -> {
            check("features: ON, OFF, DEFAULT resolve to true, false, follow the look",
                    Boolean.TRUE.equals(Features.resolve(CoreConfig.FeatureSetting.ON))
                            && Boolean.FALSE.equals(Features.resolve(CoreConfig.FeatureSetting.OFF))
                            && Features.resolve(CoreConfig.FeatureSetting.DEFAULT) == null);
            check("features: an override wins over the look, DEFAULT asks it",
                    Features.on(Boolean.TRUE, () -> false) && !Features.on(Boolean.FALSE, () -> true)
                            && Features.on((Boolean) null, () -> true) && !Features.on((Boolean) null, () -> false));
            // Every feature reads its own field of CoreConfig.features.
            boolean fields = true;
            String bad = "";
            for (Feature f : Feature.values()) {
                try {
                    Field field = CoreConfig.FeatureSettings.class.getField(f.field());
                    Object before = field.get(CoreConfig.features);
                    field.set(CoreConfig.features, CoreConfig.FeatureSetting.ON);
                    boolean on = f.setting() == CoreConfig.FeatureSetting.ON;
                    field.set(CoreConfig.features, CoreConfig.FeatureSetting.OFF);
                    boolean off = f.setting() == CoreConfig.FeatureSetting.OFF;
                    field.set(CoreConfig.features, before);
                    if (!on || !off) {
                        fields = false;
                        bad += f + " ";
                    }
                } catch (ReflectiveOperationException e) {
                    fields = false;
                    bad += f + "(no field) ";
                }
            }
            check("features: each feature reads its config field", fields, bad);
            // 1.19.3 default skins: floorMod(uuid.hashCode(), 18), slim nine then wide nine (DefaultPlayerSkin).
            check("features: default skin pick matches 1.19.3 (hash 0 slim Alex, 9 wide Alex, -1 wide Zuri)",
                    com.exiledradio.backportcore.client.DefaultSkins.index(new java.util.UUID(0L, 0L)) == 0
                            && com.exiledradio.backportcore.client.DefaultSkins.slim(0)
                            && com.exiledradio.backportcore.client.DefaultSkins.index(new java.util.UUID(0L, 9L)) == 9
                            && !com.exiledradio.backportcore.client.DefaultSkins.slim(9)
                            && com.exiledradio.backportcore.client.DefaultSkins.index(new java.util.UUID(0L, 0xFFFFFFFFL)) == 17);
            int settings = 0;
            for (Field field : CoreConfig.FeatureSettings.class.getFields()) {
                // The category's other fields (attachToFullBlocks, 1.8.1) are not features.
                settings += field.getType() == CoreConfig.FeatureSetting.class ? 1 : 0;
            }
            check("features: 18 features, one config field each", Feature.values().length == 18 && settings == 18, settings);
            // A mod's request fills DEFAULT; the player's ON or OFF wins.
            Features.setForTests(Feature.LOCATOR_BAR, CoreConfig.FeatureSetting.DEFAULT);
            Features.request(Feature.LOCATOR_BAR, true);
            boolean asked = Features.setting(Feature.LOCATOR_BAR) == CoreConfig.FeatureSetting.ON;
            Features.setForTests(Feature.LOCATOR_BAR, CoreConfig.FeatureSetting.OFF);
            boolean player = Features.setting(Feature.LOCATOR_BAR) == CoreConfig.FeatureSetting.OFF;
            Features.setForTests(Feature.LOCATOR_BAR, CoreConfig.FeatureSetting.ON);
            check("features: a dedicated server never overrides (every feature is the client's)", Features.override(Feature.LOCATOR_BAR) == null);
            Features.setForTests(null, null);
            check("features: a mod's request fills DEFAULT, the player's setting wins", asked && player);
            // The option-gated features are tied to their options.
            check("features: options tied to their features",
                    Look115.TOGGLE_SNEAK.feature() == Feature.SNEAK_SPRINT_TOGGLES && Look115.TOGGLE_SPRINT.feature() == Feature.SNEAK_SPRINT_TOGGLES
                            && Look118.AUTOSAVE_INDICATOR.feature() == Feature.AUTOSAVE_INDICATOR
                            && Presentation.NOTIFICATION_TIME.feature() == Feature.NOTIFICATION_TIME
                            && Look121.INACTIVITY_FPS_LIMIT.feature() == Feature.REDUCE_FPS_WHEN_INACTIVE
                            && Look121.HIGH_CONTRAST_OUTLINE.feature() == Feature.HIGH_CONTRAST_OUTLINE
                            && Look121.INVERT_MOUSE_X.feature() == Feature.INVERT_MOUSE_X && Look121.SPRINT_WINDOW.feature() == Feature.SPRINT_WINDOW
                            && Look121.SAVE_CHAT_DRAFTS.feature() == Feature.CHAT_DRAFTS && Look264.IMPROVED_FOG.feature() == Feature.IMPROVED_FOG);
            // Each tied option's version is the feature's.
            boolean versions = true;
            for (PresentationOption o : new PresentationOption[] {Look115.TOGGLE_SNEAK, Look118.AUTOSAVE_INDICATOR, Presentation.NOTIFICATION_TIME,
                    Look121.INACTIVITY_FPS_LIMIT, Look121.INVERT_MOUSE_X, Look264.IMPROVED_FOG}) {
                versions &= o.since() != null && o.since().equals(o.feature().since());
            }
            check("features: a tied option's version is its feature's", versions);
        });

        then(1, "locator bar: arithmetic", world -> {
            check("locator: sprites by distance (128, 332: default_0 to default_3)",
                    LocatorMath.sprite(0) == 0 && LocatorMath.sprite(127.9F) == 0 && LocatorMath.sprite(128) == 1 && LocatorMath.sprite(229) == 1
                            && LocatorMath.sprite(231) == 2 && LocatorMath.sprite(331.9F) == 2 && LocatorMath.sprite(332) == 3
                            && LocatorMath.sprite(Float.POSITIVE_INFINITY) == 3);
            check("locator: on the bar within (-60, 60]", LocatorMath.onBar(60) && LocatorMath.onBar(0) && !LocatorMath.onBar(-60)
                    && !LocatorMath.onBar(60.01) && LocatorMath.onBar(-59.99));
            check("locator: offsets floor(d * 173 / 120)", LocatorMath.offset(60) == 86 && LocatorMath.offset(-59.9) == -87 && LocatorMath.offset(0) == 0,
                    LocatorMath.offset(60) + " " + LocatorMath.offset(-59.9));
            // Facing south (yaw 0): a player to the south is straight ahead, one to the east is on the left (-90).
            check("locator: angles as 1.21.11's (south ahead, east left)",
                    Math.abs(LocatorMath.yawToCamera(0.0F, LocatorMath.degreesOf(0, 0, 0, 10))) < 1e-4
                            && Math.abs(LocatorMath.yawToCamera(0.0F, LocatorMath.degreesOf(0, 0, 10, 0)) + 90.0) < 1e-4
                            && Math.abs(LocatorMath.yawToCamera(-90.0F, LocatorMath.degreesOf(0, 0, 10, 0))) < 1e-4,
                    LocatorMath.yawToCamera(0.0F, LocatorMath.degreesOf(0, 0, 10, 0)));
            check("locator: setBrightness(0.9) as ARGB's", LocatorMath.setBrightness(0xFF808080, 0.9F) == 0xFFE6E6E6
                    && LocatorMath.setBrightness(0xFFFF0000, 0.9F) == 0xFFE60000 && LocatorMath.setBrightness(0xFF102040, 0.9F) == 0xFF3973E6,
                    Integer.toHexString(LocatorMath.setBrightness(0xFF102040, 0.9F)));
            UUID id = UUID.fromString("00000000-0000-0000-0000-000000000001");
            check("locator: a team color is opaque, else the id's at 0.9", LocatorMath.color(id, 0xFF5555) == 0xFFFF5555
                    && LocatorMath.color(id, -1) == LocatorMath.setBrightness(0xFF000000 | id.hashCode() & 0xFFFFFF, 0.9F));
            check("locator: horizon arrows (looking up: down)", LocatorMath.horizon(0, 70) == LocatorMath.Pitch.NONE
                    && LocatorMath.horizon(-80, 70) == LocatorMath.Pitch.DOWN && LocatorMath.horizon(80, 70) == LocatorMath.Pitch.UP);
            check("locator: point arrows (ahead and high: up; ahead level: none; ahead and low: down)",
                    LocatorMath.point(0, 64, 0, 0, 0, 70, 0, 164, 10) == LocatorMath.Pitch.UP
                            && LocatorMath.point(0, 64, 0, 0, 0, 70, 0, 64, 10) == LocatorMath.Pitch.NONE
                            && LocatorMath.point(0, 64, 0, 0, 0, 70, 0, 0, 10) == LocatorMath.Pitch.DOWN);
        });

        then(1, "locator bar: server waypoints", world -> {
            FakePlayer a = FakePlayerFactory.get(world, new GameProfile(UUID.fromString("0000000a-0000-0000-0000-000000000001"), "[LocatorA]"));
            FakePlayer b = FakePlayerFactory.get(world, new GameProfile(UUID.fromString("0000000b-0000-0000-0000-000000000002"), "[LocatorB]"));
            a.ticksExisted = 10;
            b.ticksExisted = 10;
            mode(a, GameType.SURVIVAL);
            mode(b, GameType.SURVIVAL);
            // b is in a's view within two chunks of a.
            LocatorBar.ChunkView view = (receiver, cx, cz) -> Math.abs(cx - receiver.chunkCoordX) <= 2 && Math.abs(cz - receiver.chunkCoordZ) <= 2;
            place(a, 0.5, 70, 0.5);
            place(b, 10.5, 70, 0.5);
            LocatorBar.Waypoint near = LocatorBar.connect(b, a, null, view);
            check("locator: a player in view is its block", near != null && near.type == LocatorBar.Type.BLOCK && near.x == 10 && near.y == 70,
                    near == null ? null : near.type);
            place(b, 100.5, 70, 0.5);
            LocatorBar.Waypoint mid = LocatorBar.connect(b, a, null, view);
            check("locator: beyond view, its chunk", mid != null && mid.type == LocatorBar.Type.CHUNK && mid.x == 6 && mid.z == 0, mid == null ? null : mid.type);
            place(b, 400.5, 70, 0.5);
            LocatorBar.Waypoint far = LocatorBar.connect(b, a, null, view);
            check("locator: past 332 blocks, its angle", far != null && far.type == LocatorBar.Type.ANGLE, far == null ? null : far.type);
            // A block connection holds while the source walks out of view (vanilla breaks it only on a jump of 2+).
            place(b, 47.5, 70, 0.5);
            LocatorBar.Waypoint held = LocatorBar.connect(b, a, null, view);
            place(b, 64.5, 70, 0.5);
            LocatorBar.Waypoint jumped = LocatorBar.connect(b, a, held, view);
            place(b, 48.5, 70, 0.5);
            LocatorBar.Waypoint walked = LocatorBar.connect(b, a, held, view);
            check("locator: a block waypoint holds as it walks, re-picks after a jump",
                    held != null && held.type == LocatorBar.Type.BLOCK && walked != null && walked.type == LocatorBar.Type.BLOCK && walked.x == 48
                            && jumped != null && jumped.type == LocatorBar.Type.CHUNK, jumped == null ? null : jumped.type);
            place(b, 10.5, 70, 0.5);
            b.setSneaking(true);
            boolean sneaking = LocatorBar.connect(b, a, null, view) == null;
            b.setSneaking(false);
            // Into the map: a fake player has no connection to send the effect on.
            b.getActivePotionMap().put(MobEffects.INVISIBILITY, new PotionEffect(MobEffects.INVISIBILITY, 100));
            boolean invisible = LocatorBar.connect(b, a, null, view) == null;
            b.getActivePotionMap().remove(MobEffects.INVISIBILITY);
            b.setItemStackToSlot(EntityEquipmentSlot.HEAD, new ItemStack(Blocks.PUMPKIN));
            boolean pumpkin = LocatorBar.connect(b, a, null, view) == null;
            b.setItemStackToSlot(EntityEquipmentSlot.HEAD, new ItemStack(Items.SKULL, 1, 4));
            boolean head = LocatorBar.connect(b, a, null, view) == null;
            b.setItemStackToSlot(EntityEquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
            boolean helmet = LocatorBar.connect(b, a, null, view) != null;
            b.setItemStackToSlot(EntityEquipmentSlot.HEAD, ItemStack.EMPTY);
            check("locator: hidden sneaking, invisible, under a pumpkin or a head; a helmet shows",
                    sneaking && invisible && pumpkin && head && helmet, sneaking + " " + invisible + " " + pumpkin + " " + head + " " + helmet);
            mode(b, GameType.SPECTATOR);
            boolean hiddenSpectator = LocatorBar.connect(b, a, null, view) == null;
            mode(a, GameType.SPECTATOR);
            boolean seenBySpectator = LocatorBar.connect(b, a, null, view) != null;
            mode(a, GameType.SURVIVAL);
            mode(b, GameType.SURVIVAL);
            check("locator: a spectator is seen only by spectators", hiddenSpectator && seenBySpectator);
            Scoreboard board = world.getScoreboard();
            ScorePlayerTeam team = board.getTeam("bcst_locator");
            if (team == null) {
                team = board.createTeam("bcst_locator");
            }
            team.setColor(TextFormatting.RED);
            board.addPlayerToTeam(b.getName(), team.getName());
            int red = LocatorBar.teamColor(b);
            team.setColor(TextFormatting.BLACK);
            int black = LocatorBar.teamColor(b);
            board.removePlayerFromTeams(b.getName());
            board.removeTeam(team);
            check("locator: team colors (red 0xFF5555, black 0x303030, none -1)", red == 0xFF5555 && black == 0x303030 && LocatorBar.teamColor(b) == -1,
                    Integer.toHexString(red) + " " + Integer.toHexString(black));
            check("locator: no waypoint for oneself", LocatorBar.connect(a, a, null, view) == null);
            // The packet's round trip.
            ByteBuf buf = Unpooled.buffer();
            LocatorBar.Waypoint[] all = {near, mid, far};
            boolean same = true;
            for (LocatorBar.Waypoint w : all) {
                w.write(buf);
            }
            for (LocatorBar.Waypoint w : all) {
                same &= w.equals(LocatorBar.Waypoint.read(buf));
            }
            check("locator: waypoints read back as written", same);
            boolean was = LocatorBar.ruleOn(world);
            world.getGameRules().setOrCreateGameRule("locatorBar", "false");
            boolean off = !LocatorBar.ruleOn(world);
            world.getGameRules().setOrCreateGameRule("locatorBar", "true");
            check("locator: the locatorBar game rule (on when unset)", was && off && LocatorBar.ruleOn(world));
        });
    }

    /** The game mode without its packets (a fake player has no connection). */
    private static void mode(FakePlayer p, GameType type) {
        net.minecraftforge.fml.common.ObfuscationReflectionHelper.setPrivateValue(net.minecraft.server.management.PlayerInteractionManager.class,
                p.interactionManager, type, "field_73091_c");
    }

    private static void place(EntityPlayer p, double x, double y, double z) {
        p.setPosition(x, y, z);
        p.chunkCoordX = (int) Math.floor(x) >> 4;
        p.chunkCoordZ = (int) Math.floor(z) >> 4;
    }
}
