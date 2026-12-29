package com.exiledradio.backportcore.selftest.mcfunction;

import com.exiledradio.backportcore.asm.Asm;
import com.exiledradio.backportcore.mcfunction.Engine;
import com.exiledradio.backportcore.mcfunction.FunctionTestAccess;
import com.exiledradio.backportcore.mcfunction.Source;

import net.minecraft.command.ICommandSender;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.scoreboard.IScoreCriteria;
import net.minecraft.scoreboard.ScoreObjective;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.ScoreboardSaveData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/**
 * DP Test 1 play-test fixes: commands in functions send no feedback (BlazeandCave's tick functions flooded chat), and
 * score holder names longer than 40 (P182; BlazeandCave keeps scores on advancement ids). Group {@code playtestfixes}.
 */
public final class FunctionFeedbackTests {

    static final String OBJ = "bcst_chat";
    static final String LONG = "blazeandcave:adventure/do_you_want_to_trade";

    private FunctionFeedbackTests() {
    }

    /** A sender like an op typing in chat: level 4, feedback on, keeps what it is told. */
    static final class Recorder implements ICommandSender {
        final MinecraftServer server;
        final World world;
        final List<String> heard = new ArrayList<String>();

        Recorder(MinecraftServer server, World world) {
            this.server = server;
            this.world = world;
        }

        @Override
        public String getName() {
            return "bcst_chat";
        }

        @Override
        public void sendMessage(ITextComponent component) {
            heard.add(component.getUnformattedText());
        }

        @Override
        public boolean canUseCommand(int permLevel, String commandName) {
            return true;
        }

        @Override
        public World getEntityWorld() {
            return world;
        }

        @Override
        public MinecraftServer getServer() {
            return server;
        }

        @Override
        public BlockPos getPosition() {
            return world.getSpawnPoint();
        }

        @Override
        public Vec3d getPositionVector() {
            return new Vec3d(world.getSpawnPoint());
        }

        @Override
        public boolean sendCommandFeedback() {
            return true;
        }
    }

    public static void schedule() {
        then(1, "playtest chat: commands in a function send no feedback", world -> {
            MinecraftServer server = world.getMinecraftServer();
            Recorder r = new Recorder(server, world);
            Source s = Source.of(r);
            Engine.get().run(s, "scoreboard objectives add " + OBJ + " dummy");
            r.heard.clear();
            Engine.get().run(s, "scoreboard players set #typed " + OBJ + " 1");
            check("playtest chat: a typed command still answers its runner", r.heard.size() == 1, r.heard);
            r.heard.clear();
            boolean ok = FunctionTestAccess.call(s, "scoreboard players set #fn " + OBJ + " 2", "scoreboard players add #fn " + OBJ + " 1",
                    "advancement revoke @a everything", "gamerule doFireTick true", "xp add @a 0", "function bcst_chat:missing");
            check("playtest chat: function lines (modern and 1.12.2 commands, failures too) tell the runner nothing", r.heard.isEmpty(), ok + " " + r.heard);
            Scoreboard sb = world.getScoreboard();
            check("playtest chat: the silent lines still ran", sb.getOrCreateScore("#fn", sb.getObjective(OBJ)).getScorePoints() == 3,
                    sb.getOrCreateScore("#fn", sb.getObjective(OBJ)).getScorePoints());
        });
        then(1, "playtest chat: score holder names longer than 40 (P182)", world -> {
            check("P182 applied to Scoreboard and ScoreboardSaveData", "applied".equals(Asm.state("P182-scoreboard")) && "applied".equals(Asm.state("P182-save")), Asm.state("P182-scoreboard") + " " + Asm.state("P182-save"));
            MinecraftServer server = world.getMinecraftServer();
            Source s = Source.of(server).withSilent();
            int r = Engine.get().run(s, "scoreboard players add " + LONG + " " + OBJ + " 5");
            Scoreboard sb = world.getScoreboard();
            ScoreObjective o = sb.getObjective(OBJ);
            check("playtest chat: scoreboard players add <44-character name> works", r == 5 && sb.getOrCreateScore(LONG, o).getScorePoints() == 5,
                    r + " " + sb.getOrCreateScore(LONG, o).getScorePoints());
            // scoreboard.dat: write and read back through 1.12.2's own save data
            Scoreboard a = new Scoreboard();
            ScoreObjective ao = a.addScoreObjective("x", IScoreCriteria.DUMMY);
            a.getOrCreateScore(LONG + "/and_more_than_eighty_characters_long_too", ao).setScorePoints(7);
            ScoreboardSaveData save = new ScoreboardSaveData();
            save.setScoreboard(a);
            NBTTagCompound tag = save.writeToNBT(new NBTTagCompound());
            Scoreboard b = new Scoreboard();
            ScoreboardSaveData load = new ScoreboardSaveData();
            load.setScoreboard(b);
            load.readFromNBT(tag);
            ScoreObjective bo = b.getObjective("x");
            check("playtest chat: a long score name saves and loads (scoreboard.dat)", bo != null
                    && b.entityHasObjective(LONG + "/and_more_than_eighty_characters_long_too", bo)
                    && b.getOrCreateScore(LONG + "/and_more_than_eighty_characters_long_too", bo).getScorePoints() == 7, tag);
            sb.removeObjective(o);
        });
    }
}
