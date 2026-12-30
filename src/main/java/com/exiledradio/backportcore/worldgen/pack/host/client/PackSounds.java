package com.exiledradio.backportcore.worldgen.pack.host.client;

import com.exiledradio.backportcore.presentation.client.GameMusic;
import com.exiledradio.backportcore.util.ResourceIds;
import com.exiledradio.backportcore.worldgen.pack.host.Looks;
import com.exiledradio.backportcore.worldgen.pack.host.PackBiomes;
import com.exiledradio.backportcore.worldgen.pack.host.PackDimension;
import com.exiledradio.backportcore.worldgen.pack.host.PackWorlds;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.audio.ISound;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** What data packs' biomes and dimensions sound like: a loop, sounds now and then, the one heard in the dark, music. */
@SideOnly(Side.CLIENT)
public final class PackSounds {
    private static final Map<String, SoundEvent> EVENTS = new HashMap<String, SoundEvent>();
    private final Random random = new Random();
    private final List<Loop> loops = new ArrayList<Loop>();
    private float mood;

    PackSounds() {
    }

    /** A biome's loop: it rises over two seconds and falls as the player leaves. */
    private static final class Loop extends MovingSound {
        private int at;
        private int step = 1;

        Loop(SoundEvent event) {
            super(event, SoundCategory.AMBIENT);
            this.repeat = true;
            this.repeatDelay = 0;
            this.volume = 0.01F;
            this.attenuationType = ISound.AttenuationType.NONE;
        }

        void on(boolean here) {
            this.step = here ? 1 : -1;
        }

        @Override
        public void update() {
            this.at = Math.min(40, this.at + this.step);
            this.volume = Math.max(0.01F, Math.min(1.0F, this.at / 40.0F));
            if (this.at < 0 || Minecraft.getMinecraft().world == null) {
                this.donePlaying = true;
            }
        }
    }

    /** Today's sound, as whatever installed has it. */
    @Nullable
    static SoundEvent sound(JsonElement e) {
        String name = e.isJsonObject() ? e.getAsJsonObject().get("sound_id").getAsString() : e.getAsString();
        ResourceLocation id = ResourceIds.of(name);
        SoundEvent known = EVENTS.get(id.toString());
        if (known != null) {
            return known;
        }
        if (Minecraft.getMinecraft().getSoundHandler().getAccessor(id) != null) {
            known = new SoundEvent(id);
        } else {
            for (Map.Entry<ResourceLocation, SoundEvent> s : ForgeRegistries.SOUND_EVENTS.getEntries()) {
                if (s.getKey().getPath().equals(id.getPath()) && s.getKey().getNamespace().endsWith("backport")) {
                    known = s.getValue();
                }
            }
            known = known == null ? new SoundEvent(id) : known;
        }
        EVENTS.put(id.toString(), known);
        return known;
    }

    @Nullable
    private static JsonElement here(World world, BlockPos pos, String attribute, String effect) {
        PackDimension in = PackWorlds.dimension(world.provider.getDimension());
        JsonElement timed = in == null ? null : in.timeline.at(attribute, world.getWorldTime());
        if (timed != null) {
            return timed;
        }
        Looks l = PackLooks.at(world, pos);
        JsonElement e = l == null ? null : l.attribute(attribute);
        if (e == null && l != null) {
            e = l.effect(effect);
        }
        if (e == null) {
            e = in == null ? null : in.looks.attribute(attribute);
        }
        return e;
    }

    /** One of {@code audio/ambient_sounds}' parts, or its older name under {@code effects}. */
    @Nullable
    private static JsonElement part(World world, BlockPos pos, String today, String before) {
        JsonElement all = here(world, pos, "audio/ambient_sounds", before);
        if (all == null) {
            return null;
        }
        Looks l = PackLooks.at(world, pos);
        if (l != null && all == l.effect(before)) {
            return all;
        }
        return all.isJsonObject() ? all.getAsJsonObject().get(today) : null;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || mc.player == null) {
            this.loops.clear();
            this.mood = 0.0F;
            EVENTS.clear();
            return;
        }
        if (mc.isGamePaused() || !PackBiomes.looked() && PackWorlds.dimension(mc.world.provider.getDimension()) == null) {
            return;
        }
        BlockPos at = new BlockPos(mc.player.posX, mc.player.posY + mc.player.getEyeHeight(), mc.player.posZ);
        JsonElement loop = part(mc.world, at, "loop", "ambient_sound");
        SoundEvent want = loop == null ? null : sound(loop);
        boolean found = false;
        for (Iterator<Loop> it = this.loops.iterator(); it.hasNext(); ) {
            Loop l = it.next();
            boolean same = want != null && l.getSoundLocation().equals(want.getSoundName());
            l.on(same);
            if (l.isDonePlaying()) {
                it.remove();
            } else {
                found |= same;
            }
        }
        if (want != null && !found) {
            Loop l = new Loop(want);
            this.loops.add(l);
            mc.getSoundHandler().playSound(l);
        }
        JsonElement additions = part(mc.world, at, "additions", "additions_sound");
        if (additions != null) {
            for (JsonElement a : additions.isJsonArray() ? additions.getAsJsonArray() : one(additions)) {
                JsonObject o = a.getAsJsonObject();
                if (this.random.nextDouble() < o.get("tick_chance").getAsDouble()) {
                    mc.getSoundHandler().playSound(new PositionedSoundRecord(sound(o.get("sound")).getSoundName(), SoundCategory.AMBIENT, 1.0F, 1.0F, false, 0,
                            ISound.AttenuationType.NONE, 0.0F, 0.0F, 0.0F));
                }
            }
        }
        this.mood(mc, at);
    }

    private static JsonArray one(JsonElement e) {
        JsonArray out = new JsonArray();
        out.add(e);
        return out;
    }

    /** The sound of the dark: the longer the places around have no light, the nearer it comes. 1.12.2 has its own for the cave. */
    private void mood(Minecraft mc, BlockPos at) {
        JsonElement e = part(mc.world, at, "mood", "mood_sound");
        if (e == null) {
            return;
        }
        JsonObject o = e.getAsJsonObject();
        String name = o.get("sound").isJsonPrimitive() ? o.get("sound").getAsString() : "";
        if (name.endsWith("ambient.cave") && mc.world.provider.hasSkyLight()) {
            return;
        }
        int extent = o.get("block_search_extent").getAsInt();
        int side = extent * 2 + 1;
        BlockPos pos = at.add(this.random.nextInt(side) - extent, this.random.nextInt(side) - extent, this.random.nextInt(side) - extent);
        int sky = mc.world.getLightFor(EnumSkyBlock.SKY, pos);
        if (sky > 0) {
            this.mood -= sky / 15.0F * 0.001F;
        } else {
            this.mood -= (mc.world.getLightFor(EnumSkyBlock.BLOCK, pos) - 1) / (float) o.get("tick_delay").getAsInt();
        }
        if (this.mood >= 1.0F) {
            double dx = pos.getX() + 0.5D - at.getX();
            double dy = pos.getY() + 0.5D - at.getY();
            double dz = pos.getZ() + 0.5D - at.getZ();
            double far = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double to = far + o.get("offset").getAsDouble();
            far = Math.max(far, 0.01D);
            mc.getSoundHandler().playSound(new PositionedSoundRecord(sound(o.get("sound")), SoundCategory.AMBIENT, 1.0F, 1.0F,
                    (float) (at.getX() + dx / far * to), (float) (at.getY() + dy / far * to), (float) (at.getZ() + dz / far * to)));
            this.mood = 0.0F;
        } else {
            this.mood = Math.max(this.mood, 0.0F);
        }
    }

    /** After every version's choice: what a pack says plays where the player is. */
    public static void music(GameMusic.Situation s) {
        if (s.mc.world == null || s.mc.player == null || !PackBiomes.looked() && PackWorlds.dimension(s.mc.world.provider.getDimension()) == null
                || s.mc.ingameGUI.getBossOverlay().shouldPlayEndBossMusic()) {
            return;
        }
        BlockPos at = new BlockPos(s.mc.player.posX, s.mc.player.posY + s.mc.player.getEyeHeight(), s.mc.player.posZ);
        JsonElement e = here(s.mc.world, at, "audio/background_music", "music");
        if (e == null) {
            return;
        }
        if (e.isJsonArray()) {
            // 1.21.4 to 1.21.10: one of several by weight; the list's first as long as the place is the same would never change.
            JsonArray all = e.getAsJsonArray();
            if (all.size() == 0) {
                return;
            }
            e = all.get((int) (s.mc.world.getTotalWorldTime() / 6000L % all.size())).getAsJsonObject().get("data");
        }
        JsonObject o = e.getAsJsonObject();
        if (!o.has("sound")) {
            boolean creative = s.mc.player.capabilities.isCreativeMode && s.mc.player.capabilities.allowFlying;
            JsonElement pick = s.mc.player.isInsideOfMaterial(Material.WATER) && o.has("underwater") ? o.get("underwater")
                    : creative && o.has("creative") ? o.get("creative") : o.get("default");
            if (pick == null) {
                return;
            }
            o = pick.getAsJsonObject();
        }
        SoundEvent event = sound(o.get("sound"));
        if (event != null && s.mc.getSoundHandler().getAccessor(event.getSoundName()) != null) {
            s.choose(new GameMusic.Track(event, o.get("min_delay").getAsInt(), o.get("max_delay").getAsInt(),
                    o.has("replace_current_music") && o.get("replace_current_music").getAsBoolean()));
        }
    }
}
