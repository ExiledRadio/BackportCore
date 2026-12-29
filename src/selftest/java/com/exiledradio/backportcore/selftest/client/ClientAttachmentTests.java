package com.exiledradio.backportcore.selftest.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.attachment.Attachments;
import com.exiledradio.backportcore.selftest.SelfTestRunner;
import com.exiledradio.backportcore.selftest.entity.AttachmentTests;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;

/**
 * Data attachments on a client (the integrated world): a synced value set on the server reaches the client's copy
 * of the player, the world, the player's chunk and a pig; an owner-only value reaches the player; an unsynced one
 * does not; a pig that already has a value when it spawns brings it along (start tracking); a removal clears the
 * client's copy. Runs after {@link ClientPreviewTests}.
 */
@SideOnly(Side.CLIENT)
public final class ClientAttachmentTests {

    static boolean done;
    private static int step;
    private static int wait;
    private static int pigId = -1;
    private static int bornId = -1;

    private ClientAttachmentTests() {
    }

    private static void server(Minecraft mc, java.util.function.Consumer<EntityPlayerMP> task) {
        MinecraftServer server = mc.getIntegratedServer();
        server.addScheduledTask(() -> task.accept(server.getPlayerList().getPlayerByUUID(mc.player.getUniqueID())));
    }

    static void tick(Minecraft mc) {
        if (done) {
            return;
        }
        if (++wait < 20) {
            return;
        }
        wait = 0;
        try {
            run(mc);
        } catch (RuntimeException e) {
            SelfTestRunner.fail("client attachments: step " + step + " threw", e);
            BackportCore.LOGGER.error("client attachments step {} threw", step, e);
            done = true;
        }
    }

    private static void run(Minecraft mc) {
        switch (step++) {
            case 0:
                server(mc, player -> {
                    WorldServer world = player.getServerWorld();
                    AttachmentTests.POINTS.set(player, 99);
                    AttachmentTests.SECRET.set(player, true);
                    AttachmentTests.HOME.set(player, new BlockPos(5, 6, 7));
                    AttachmentTests.REGION.set(world, "client world");
                    AttachmentTests.REGION.set(world.getChunk(player.getPosition()), "client chunk");
                    EntityPig pig = new EntityPig(world);
                    pig.setPosition(player.posX + 2, player.posY, player.posZ);
                    pig.setNoAI(true);
                    world.spawnEntity(pig);
                    pigId = pig.getEntityId();
                    EntityPig born = new EntityPig(world);
                    born.setPosition(player.posX - 2, player.posY, player.posZ);
                    born.setNoAI(true);
                    AttachmentTests.POINTS.set(born, 1234);
                    world.spawnEntity(born);
                    bornId = born.getEntityId();
                });
                break;
            case 1:
                server(mc, player -> AttachmentTests.POINTS.set(player.world.getEntityByID(pigId), 55));
                break;
            case 2: {
                check("client attachments: a tracking value reaches the client's player", AttachmentTests.POINTS.getExisting(mc.player) != null
                        && AttachmentTests.POINTS.getExisting(mc.player) == 99, AttachmentTests.POINTS.getExisting(mc.player));
                check("client attachments: an owner value reaches its player", Boolean.TRUE.equals(AttachmentTests.SECRET.getExisting(mc.player)));
                check("client attachments: an unsynced value stays on the server", !AttachmentTests.HOME.has(mc.player));
                check("client attachments: a world value", "client world".equals(AttachmentTests.REGION.getExisting(mc.world)),
                        AttachmentTests.REGION.getExisting(mc.world));
                check("client attachments: a chunk value", "client chunk".equals(AttachmentTests.REGION.getExisting(mc.world.getChunk(mc.player.getPosition()))));
                Entity pig = mc.world.getEntityByID(pigId);
                check("client attachments: a change on a tracked pig", pig != null && Integer.valueOf(55).equals(AttachmentTests.POINTS.getExisting(pig)),
                        pig == null ? "no pig" : AttachmentTests.POINTS.getExisting(pig));
                Entity born = mc.world.getEntityByID(bornId);
                check("client attachments: a value set before spawning comes with the pig (start tracking)",
                        born != null && Integer.valueOf(1234).equals(AttachmentTests.POINTS.getExisting(born)),
                        born == null ? "no pig" : AttachmentTests.POINTS.getExisting(born));
                check("client attachments: Core's capability on client holders", Attachments.holder(mc.player) != null && Attachments.holder(mc.world) != null);
                server(mc, player -> {
                    AttachmentTests.POINTS.remove(player);
                    AttachmentTests.REGION.remove(player.world);
                });
                break;
            }
            case 3:
                check("client attachments: a removal clears the client's copy", !AttachmentTests.POINTS.has(mc.player)
                        && !AttachmentTests.REGION.has(mc.world));
                server(mc, player -> {
                    AttachmentTests.SECRET.remove(player);
                    AttachmentTests.HOME.remove(player);
                    AttachmentTests.REGION.remove(player.world.getChunk(player.getPosition()));
                    for (int id : new int[] {pigId, bornId}) {
                        Entity e = player.world.getEntityByID(id);
                        if (e != null) {
                            e.setDead();
                        }
                    }
                });
                done = true;
                break;
            default:
                done = true;
                break;
        }
    }
}
