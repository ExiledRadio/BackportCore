package com.exiledradio.backportcore.selftest.datapack;

import com.exiledradio.backportcore.datapack.PackFormat;
import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.component.Components;
import com.exiledradio.backportcore.datapack.registry.DataRegistries;
import com.exiledradio.backportcore.datapack.registry.JukeboxSongs;
import com.exiledradio.backportcore.mechanics.JukeboxSignal;
import com.exiledradio.backportcore.mechanics.Jukeboxes;
import com.exiledradio.backportcore.selftest.entity.PoseTests;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.block.BlockJukebox;
import net.minecraft.block.BlockJukebox.TileEntityJukebox;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/** A pack's songs and the {@code jukebox_playable} component in a jukebox. Group {@code songs}. */
public final class SongTests {

    private static final PackFormat F26 = PackFormat.of(107);
    private static final PackFormat F121 = PackFormat.of(48);
    private static final BlockPos AT = new BlockPos(40, 120, 40);

    private SongTests() {
    }

    private static File pack() {
        return new File(PackRepository.globalFolder(), "bcst_dp_songs");
    }

    private static void write(String path, String text) throws IOException {
        File f = new File(pack(), path);
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), text.getBytes(StandardCharsets.UTF_8));
    }

    private static ItemStack with(ItemStack stack, String json, PackFormat format) {
        return Components.apply(stack, new JsonParser().parse(json).getAsJsonObject(), format);
    }

    private static ItemStack jingle() {
        return with(new ItemStack(Items.STICK), "{\"minecraft:jukebox_playable\":\"bcst:jingle\"}", F26);
    }

    private static PlayerInteractEvent.RightClickBlock click(EntityPlayerMP p, BlockPos at) {
        PlayerInteractEvent.RightClickBlock e = new PlayerInteractEvent.RightClickBlock(p, EnumHand.MAIN_HAND, at, EnumFacing.UP, new Vec3d(0.5, 1.0, 0.5));
        MinecraftForge.EVENT_BUS.post(e);
        return e;
    }

    public static void schedule() {
        then(1, "songs: setup", world -> {
            write("pack.mcmeta", "{\"pack\":{\"pack_format\":48,\"description\":\"songs\"}}");
            write("data/bcst/jukebox_song/jingle.json", "{\"sound_event\":{\"sound_id\":\"bcst:jingle\",\"range\":16.0},"
                    + "\"description\":{\"text\":\"A jingle\",\"color\":\"gold\"},\"length_in_seconds\":1.21,\"comparator_output\":9}");
            write("data/bcst/jukebox_song/broken.json", "{\"sound_event\":\"bcst:jingle\",\"description\":\"x\",\"length_in_seconds\":0,\"comparator_output\":9}");
            PackRepository.reload();
            com.exiledradio.backportcore.structure.DataPacks.scanDropIns();
            com.exiledradio.backportcore.tag.Tags.filesChanged();
            DataRegistries.load();
        });
        then(1, "songs: stacks", world -> {
            ItemStack s = jingle();
            JukeboxSongs.Song song = JukeboxSongs.song(s);
            check("songs: a stack plays its component's song", song != null && "bcst:jingle".equals(song.soundEvent.toString())
                    && song.comparatorOutput == 9 && JukeboxSongs.lengthTicks(s) == 25 && JukeboxSongs.custom(s) && JukeboxSongs.playable(s), s.getTagCompound());
            check("songs: a length of 0 is left out", JukeboxSongs.REGISTRY.get("bcst:broken") == null, JukeboxSongs.REGISTRY.notes());
            check("songs: the stack's component in commands and files", "\"bcst:jingle\"".equals(String.valueOf(
                    Components.encode(s).get("minecraft:jukebox_playable"))), Components.encode(s));
            ItemStack old = with(new ItemStack(Items.STICK), "{\"jukebox_playable\":{\"song\":\"bcst:jingle\",\"show_in_tooltip\":false}}", F121);
            check("songs: 1.21's form, hidden in the tooltip", "bcst:jingle".equals(JukeboxSongs.songId(old))
                    && (old.getTagCompound().getInteger("HideFlags") & 32) != 0, old.getTagCompound());
            NBTTagCompound saved = s.writeToNBT(new NBTTagCompound());
            check("songs: kept in a saved stack", "bcst:jingle".equals(JukeboxSongs.songId(new ItemStack(saved))), saved);
            ItemStack gone = with(new ItemStack(Items.STICK), "{\"jukebox_playable\":\"bcst:none\"}", F26);
            check("songs: a song no pack has does not play", !JukeboxSongs.playable(gone) && JukeboxSignal.signal(gone) == 0, null);
            ItemStack mute = with(new ItemStack(Items.RECORD_13), "{\"!jukebox_playable\":{}}", F26);
            check("songs: a disc without the component does not play", !JukeboxSongs.playable(mute), mute.getTagCompound());
            ItemStack own = with(new ItemStack(Items.RECORD_13), "{\"jukebox_playable\":\"minecraft:13\"}", F26);
            check("songs: a disc's own song changes nothing", !own.hasTagCompound() && !JukeboxSongs.custom(own), own.getTagCompound());
            ItemStack cat = with(new ItemStack(Items.RECORD_CAT), "{\"jukebox_playable\":\"bcst:jingle\"}", F26);
            check("songs: a disc with another song plays that", JukeboxSignal.signal(cat) == 9 && JukeboxSongs.lengthTicks(cat) == 25, cat.getTagCompound());
            JsonObject test = new JsonParser().parse("{\"minecraft:jukebox_playable\":{\"song\":\"bcst:jingle\"}}").getAsJsonObject();
            check("songs: the jukebox_playable predicate", Components.matchesPredicates(s, test, F26)
                    && !Components.matchesPredicates(new ItemStack(Items.RECORD_13), test, F26), null);
        });
        then(1, "songs: a jukebox", SongTests::jukebox);
        then(1, "songs: hoppers", SongTests::hoppers);
        then(1, "songs: cleanup", world -> {
            File[] none = {pack()};
            delete(none[0]);
            PackRepository.reload();
            com.exiledradio.backportcore.structure.DataPacks.scanDropIns();
            com.exiledradio.backportcore.tag.Tags.filesChanged();
            DataRegistries.load();
            check("songs: without the pack the stack is a stick", !JukeboxSongs.playable(jingle()), null);
        });
    }

    private static TileEntityJukebox place(World w, BlockPos at) {
        w.setBlockToAir(at);
        w.setBlockState(at, Blocks.JUKEBOX.getDefaultState());
        TileEntityJukebox te = (TileEntityJukebox) w.getTileEntity(at);
        Jukeboxes.tick(te);
        return te;
    }

    private static void jukebox(WorldServer w) {
        TileEntityJukebox te = place(w, AT);
        EntityPlayerMP p = PoseTests.player(w, "Songs");
        p.setPosition(AT.getX() + 1.5, AT.getY(), AT.getZ() + 0.5);
        ItemStack held = jingle();
        held.setCount(3);
        p.setHeldItem(EnumHand.MAIN_HAND, held);
        p.setSneaking(true);
        check("songs: a sneaking player puts nothing in", !click(p, AT).isCanceled() && te.getRecord().isEmpty(), te.getRecord());
        p.setSneaking(false);
        PlayerInteractEvent.RightClickBlock e = click(p, AT);
        check("songs: a click puts one in", e.isCanceled() && e.getCancellationResult() == EnumActionResult.SUCCESS
                && te.getRecord().getItem() == Items.STICK && te.getRecord().getCount() == 1 && p.getHeldItemMainhand().getCount() == 2
                && w.getBlockState(AT).getValue(BlockJukebox.HAS_RECORD), te.getRecord() + " " + p.getHeldItemMainhand());
        check("songs: it plays, with a signal of 15", Jukeboxes.isPlaying(te) && w.getRedstonePower(AT, EnumFacing.EAST) == 15,
                w.getRedstonePower(AT, EnumFacing.EAST));
        check("songs: the comparator gives the song's output", w.getBlockState(AT).getComparatorInputOverride(w, AT) == 9, null);
        check("songs: a second one does not go in", !click(p, AT).isCanceled() && p.getHeldItemMainhand().getCount() == 2, null);
        for (int i = 0; i < 10; i++) {
            Jukeboxes.tick(te);
        }
        // Saved and loaded in the middle of the song: it goes on.
        NBTTagCompound tag = te.writeToNBT(new NBTTagCompound());
        TileEntityJukebox again = new TileEntityJukebox();
        again.setWorld(w);
        again.readFromNBT(tag);
        check("songs: a saved jukebox goes on with its song", Jukeboxes.isPlaying(again) && Jukeboxes.ticks(again) == 10
                && "bcst:jingle".equals(JukeboxSongs.songId(again.getRecord())), tag);
        for (int i = 10; i < 45; i++) {
            Jukeboxes.tick(te);
        }
        check("songs: still playing 45 ticks in", Jukeboxes.isPlaying(te), Jukeboxes.ticks(te));
        Jukeboxes.tick(te);
        check("songs: over one second after its 25 ticks", !Jukeboxes.isPlaying(te) && w.getRedstonePower(AT, EnumFacing.EAST) == 0
                && !te.getRecord().isEmpty() && w.getBlockState(AT).getComparatorInputOverride(w, AT) == 9, Jukeboxes.ticks(te));
        Jukeboxes.tick(te);
        check("songs: it does not start again by itself", !Jukeboxes.isPlaying(te), null);
        Blocks.JUKEBOX.onBlockActivated(w, AT, w.getBlockState(AT), p, EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 1.0F, 0.5F);
        Jukeboxes.tick(te);
        check("songs: a click takes it out", te.getRecord().isEmpty() && !Jukeboxes.isPlaying(te)
                && w.getBlockState(AT).getComparatorInputOverride(w, AT) == 0, te.getRecord());
        // Two jukeboxes at once.
        TileEntityJukebox two = place(w, AT.east(3));
        Jukeboxes.insert(w, AT, jingle());
        Jukeboxes.insert(w, AT.east(3), with(new ItemStack(Items.PAPER), "{\"jukebox_playable\":\"minecraft:ward\"}", F26));
        for (int i = 0; i < 46; i++) {
            Jukeboxes.tick(te);
            Jukeboxes.tick(two);
        }
        check("songs: two jukeboxes, each its own song", !Jukeboxes.isPlaying(te) && Jukeboxes.isPlaying(two), null);
        // 1.12.2's disc is 1.12.2's, without a backport that says otherwise.
        place(w, AT);
        te = (TileEntityJukebox) w.getTileEntity(AT);
        Jukeboxes.insert(w, AT, new ItemStack(Items.RECORD_13));
        Jukeboxes.tick(te);
        check("songs: 1.12.2's discs stay 1.12.2's", !Jukeboxes.isPlaying(te) && !te.getTileData().hasKey("backportcore:jukebox"), te.getTileData());
        w.setBlockToAir(AT.east(3));
        w.setBlockToAir(AT);
    }

    private static void hoppers(WorldServer w) {
        // What the clicks above threw out lies at a random spot; the hopper would take it.
        for (net.minecraft.entity.item.EntityItem e : w.getEntitiesWithinAABB(net.minecraft.entity.item.EntityItem.class,
                new net.minecraft.util.math.AxisAlignedBB(AT).grow(6.0D))) {
            w.removeEntityDangerously(e);
        }
        TileEntityJukebox te = place(w, AT);
        w.setBlockState(AT.up(), Blocks.HOPPER.getDefaultState());
        TileEntityHopper top = (TileEntityHopper) w.getTileEntity(AT.up());
        ItemStack s = jingle();
        s.setCount(2);
        top.setInventorySlotContents(0, new ItemStack(Items.DIAMOND));
        top.setInventorySlotContents(1, s);
        top.update();
        check("songs: a hopper puts one in, and only a song", te.getRecord().getItem() == Items.STICK && Jukeboxes.isPlaying(te)
                && top.getStackInSlot(0).getItem() == Items.DIAMOND && top.getStackInSlot(1).getCount() == 1,
                te.getRecord() + " " + Jukeboxes.isPlaying(te) + " " + top.getStackInSlot(0) + " " + top.getStackInSlot(1));
        w.setBlockToAir(AT.up());
        BlockPos below = AT.down();
        w.setBlockState(below, Blocks.HOPPER.getDefaultState());
        ((TileEntityHopper) w.getTileEntity(below)).update();
        check("songs: the signal locks a hopper below while it plays", !te.getRecord().isEmpty() && w.isBlockPowered(below), null);
        for (int i = 0; i < 46; i++) {
            Jukeboxes.tick(te);
        }
        w.setBlockToAir(below);
        w.setBlockState(below, Blocks.HOPPER.getDefaultState());
        TileEntityHopper bottom = (TileEntityHopper) w.getTileEntity(below);
        bottom.update();
        check("songs: after the song it takes the item out", te.getRecord().isEmpty() && "bcst:jingle".equals(JukeboxSongs.songId(bottom.getStackInSlot(0)))
                && !w.getBlockState(AT).getValue(BlockJukebox.HAS_RECORD), bottom.getStackInSlot(0));
        bottom.clear();
        w.setBlockToAir(below);
        w.setBlockToAir(AT);
    }

    private static void delete(File f) {
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) {
                delete(c);
            }
        }
        f.delete();
    }
}
