package com.exiledradio.backportcore.selftest.client;

import com.exiledradio.backportcore.BackportCore;
import com.exiledradio.backportcore.client.modernpacks.PackItems;
import com.exiledradio.backportcore.worn.Equippables;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityArmorStand;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityItemFrame;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Item models by definition and by overrides, and worn equipment, in the world of {@link ClientPackFxTests}: {@code items}
 * asks my own test packs (fxitems, fxold) what each stack is drawn with and takes pictures; {@code look} gives what
 * {@code BACKPORTCORE_PACKFX_GIVE} lists (a file, one command a line) and shows it in every way an item is shown.
 */
public final class ClientItemModelTests {

    private final ClientPackFxTests t;

    public ClientItemModelTests(ClientPackFxTests t) {
        this.t = t;
    }

    private static final String ON = "minecraft:paper[item_model=\"fxitems:";

    /** Item, how it is shown, what draws it. */
    private static final String[][] CASES = {
            {ON + "red\"]", "GUI", "fxitems:item/red"},
            {ON + "floats\",custom_model_data={floats:[9.0f,1.5f]}]", "GUI", "fxitems:item/green"},
            {ON + "floats\",custom_model_data={floats:[0.0f,3.0f]}]", "GUI", "fxitems:item/blue"},
            {ON + "floats\",custom_model_data={floats:[9.0f]}]", "GUI", "fxitems:item/red"},
            {ON + "flags\",custom_model_data={flags:[true]}]", "GUI", "fxitems:item/green"},
            {ON + "flags\",custom_model_data={flags:[false]}]", "GUI", "fxitems:item/red"},
            {ON + "flags\"]", "GUI", "fxitems:item/red"},
            {ON + "strings\",custom_model_data={strings:[\"a\"]}]", "GUI", "fxitems:item/green"},
            {ON + "strings\",custom_model_data={strings:[\"c\"]}]", "GUI", "fxitems:item/blue"},
            {ON + "strings\"]", "GUI", "fxitems:item/red"},
            {ON + "colors\",custom_model_data={colors:[16744448]}]", "GUI", "fxitems:item/white*ff8000"},
            {ON + "colors\",custom_model_data={colors:[[1.0f,0.0f,1.0f]]}]", "GUI", "fxitems:item/white*ff00ff"},
            {ON + "colors\"]", "GUI", "fxitems:item/white*ff"},
            {ON + "boxtint\",dyed_color=255]", "GUI", "fxitems:item/box*ff"},
            {ON + "boxtint\"]", "GUI", "fxitems:item/box*ff00"},
            {"iron_pickaxe[item_model=\"fxitems:broken\",damage=249]", "GUI", "fxitems:item/green"},
            {"iron_pickaxe[item_model=\"fxitems:broken\",damage=248]", "GUI", "fxitems:item/red"},
            {"iron_pickaxe[item_model=\"fxitems:damaged\",damage=1]", "GUI", "fxitems:item/green"},
            {"iron_pickaxe[item_model=\"fxitems:damaged\"]", "GUI", "fxitems:item/red"},
            {ON + "has\",unbreakable={}]", "GUI", "fxitems:item/green"},
            {ON + "has\"]", "GUI", "fxitems:item/red"},
            {"apple[item_model=\"fxitems:hasfood\"]", "GUI", "fxitems:item/green"},
            {"apple[item_model=\"fxitems:hasfoodown\"]", "GUI", "fxitems:item/red"},
            {"stick[item_model=\"fxitems:hasfood\"]", "GUI", "fxitems:item/red"},
            {"iron_pickaxe[item_model=\"fxitems:predicate\",damage=9]", "GUI", "fxitems:item/green"},
            {"iron_pickaxe[item_model=\"fxitems:predicate\",damage=2]", "GUI", "fxitems:item/red"},
            {ON + "rarity\",rarity=\"epic\"]", "GUI", "fxitems:item/green"},
            {ON + "rarity\",rarity=\"uncommon\"]", "GUI", "fxitems:item/blue"},
            {ON + "rarity\"]", "GUI", "fxitems:item/red"},
            {ON + "context\"]", "GUI", "fxitems:item/green"},
            {ON + "context\"]", "GROUND", "fxitems:item/blue"},
            {ON + "context\"]", "FIXED", "fxitems:item/blue"},
            {ON + "context\"]", "HEAD", "fxitems:item/yellow"},
            {ON + "context\"]", "THIRD_PERSON_RIGHT_HAND", "fxitems:item/purple"},
            {ON + "context\"]", "FIRST_PERSON_RIGHT_HAND", "fxitems:item/white"},
            {ON + "hand\"]", "GUI", "fxitems:item/blue"},
            {ON + "who\"]", "GUI", "fxitems:item/green"},
            {ON + "where\"]", "GUI", "fxitems:item/green"},
            {ON + "clock\"]", "GUI", "fxitems:item/green"},
            {ON + "state\",block_state={honey_level:\"2\"}]", "GUI", "fxitems:item/green"},
            {ON + "state\"]", "GUI", "fxitems:item/red"},
            {"iron_helmet[item_model=\"fxitems:trim\",trim={pattern:\"minecraft:coast\",material:\"minecraft:gold\"}]", "GUI", "fxitems:item/green"},
            {"iron_helmet[item_model=\"fxitems:trim\"]", "GUI", "fxitems:item/red"},
            {ON + "count\"] 5", "GUI", "fxitems:item/green"},
            {ON + "count\"] 63", "GUI", "fxitems:item/blue"},
            {ON + "count\"] 64", "GUI", "fxitems:item/purple"},
            {ON + "countshare\"] 32", "GUI", "fxitems:item/green"},
            {ON + "countshare\"] 1", "GUI", "fxitems:item/red"},
            {"iron_pickaxe[item_model=\"fxitems:damage\",damage=100]", "GUI", "fxitems:item/green"},
            {"iron_pickaxe[item_model=\"fxitems:damage\",damage=200]", "GUI", "fxitems:item/blue"},
            {"iron_pickaxe[item_model=\"fxitems:damagescaled\",damage=10]", "GUI", "fxitems:item/green"},
            {"iron_pickaxe[item_model=\"fxitems:damagescaled\",damage=9]", "GUI", "fxitems:item/red"},
            {ON + "day\"]", "GUI", "fxitems:item/green"},
            {ON + "selected\"]", "GUI", "fxitems:item/green"},
            {ON + "seen\"]", "GUI", "fxitems:item/green"},
            {ON + "using\"]", "GUI", "fxitems:item/red"},
            {ON + "use\"]", "GUI", "fxitems:item/red"},
            {ON + "key\"]", "GUI", "fxitems:item/red"},
            {ON + "layers\"]", "GUI", "fxitems:item/blue,fxitems:item/red"},
            {ON + "nothing\"]", "GUI", ""},
            {ON + "gone\"]", "GUI", "fxitems:item/nowhere"},
            {ON + "bad\"]", "GUI", "missing"},
            {ON + "unheard_of\"]", "GUI", "missing"},
            {ON + "vanilla\"]", "GUI", "minecraft:item/diamond_sword"},
            {ON + "vanillablock\"]", "GUI", "minecraft:block/furnace"},
            {"minecraft:paper[item_model=\"minecraft:diamond\"]", "GUI", "minecraft:diamond"},
            {ON + "sp_creeper\"]", "GUI", "minecraft:item/template_skull@"},
            {"golden_apple", "GUI", "fxitems:item/yellow"},
            {"golden_apple", "GROUND", "fxitems:item/box"},
            {"minecraft:paper[custom_model_data={floats:[1.0f]}]", "GUI", "fxold:item/red"},
            {"minecraft:paper[custom_model_data={floats:[6.0f]}]", "GUI", "fxold:item/green"},
            {"minecraft:paper[custom_model_data={floats:[1000001.0f]}]", "GUI", "fxold:item/blue"},
            {"minecraft:paper{CustomModelData:5}", "GUI", "fxold:item/green"},
            {"minecraft:paper", "GUI", "minecraft:item/paper"},
            {"iron_helmet[trim={pattern:\"minecraft:coast\",material:\"minecraft:gold\"}]", "GUI", "fxold:item/green"},
            {"iron_helmet[trim={pattern:\"minecraft:coast\",material:\"minecraft:iron\"}]", "GUI", "fxold:item/red"},
            {"iron_helmet[damage=3,custom_model_data={floats:[7.0f]}]", "GUI", "fxold:item/blue"},
            {"iron_helmet[custom_model_data={floats:[7.0f]}]", "GUI", "minecraft:item/iron_helmet"},
            {"stick", "GUI", null},
    };

    private static final String[] SHOWN = {"red", "purple", "anim", "odd", "box", "boxtint", "huge_cut", "huge", "layers", "vanilla", "vanillablock", "gone",
            "sp_creeper", "sp_dragon", "sp_chest", "sp_mychest", "sp_shulker", "sp_banner", "sp_shield", "sp_trident", "sp_conduit", "sp_pot",
            "sp_bell", "sp_book", "sp_end", "sp_bed", "context"};

    private static void player(Minecraft mc, String command) throws Exception {
        ClientPackFxTests.command(mc, command);
    }

    void items() {
        for (String[] c : CASES) {
            t.then(1, mc -> {
                player(mc, "clear @p");
                player(mc, "give @p " + c[0]);
            });
            t.then(5, mc -> {
                mc.player.inventory.currentItem = 0;
                ItemStack s = mc.player.getHeldItemMainhand();
                List<String> d = s.isEmpty() ? null : PackItems.describe(s, mc.world, mc.player, TransformType.valueOf(c[1]));
                String got = d == null ? null : String.join(",", d);
                if (c[0].contains("trim={") && com.exiledradio.backportcore.smithing.ArmorTrims.patterns().stream().noneMatch(p -> p.id.getPath().equals("coast"))) {
                    return; // needs Trails & Tales
                }
                if (c[0].contains(":day")) {
                    float a = mc.world.getCelestialAngle(1);
                    c[2] = "fxitems:item/" + (a < 0.7F ? "red" : a < 0.9F ? "green" : "blue");
                }
                t.check(c[0] + " " + c[1], !s.isEmpty() && (c[2] == null ? got == null : c[2].equals(got)), got + " " + s + " " + s.getTagCompound());
            });
        }
        t.then(1, mc -> {
            player(mc, "clear @p");
            player(mc, "give @p paper[lore=[{translate:\"item.apple.name\",color:\"dark_green\"},\"as is\"]]");
        });
        t.then(5, mc -> {
            List<String> tip = mc.player.getHeldItemMainhand().getTooltip(mc.player, net.minecraft.client.util.ITooltipFlag.TooltipFlags.NORMAL);
            t.check("lore in the player's language", tip.contains("\u00a75\u00a7o\u00a72Apple") && tip.contains("\u00a75\u00a7oas is"), tip);
        });
        t.then(5, mc -> {
            player(mc, "clear @p");
            for (String s : SHOWN) {
                player(mc, "give @p " + ON + s + "\"]");
            }
        });
        t.then(5, mc -> player(mc, "gamemode survival @p"));
        t.then(20, mc -> mc.displayGuiScreen(new net.minecraft.client.gui.inventory.GuiInventory(mc.player)));
        t.shoot("items-inventory");
        t.then(5, mc -> {
            player(mc, "gamemode creative @p");
            mc.displayGuiScreen(null);
            player(mc, "clear @p");
        });
        for (String s : new String[] {"purple", "box", "sp_shield"}) {
            t.then(5, mc -> player(mc, "give @p " + ON + s + "\"]"));
            t.then(5, mc -> {
                mc.player.inventory.currentItem = 0;
                shelf(mc, SHOWN, s);
            });
            t.then(25, mc -> {
            });
            t.shoot("items-hand-" + s);
            t.then(5, mc -> player(mc, "clear @p"));
        }
        worn();
        gear("fxitems:robe", true);
        crumbs();
        use();
    }

    /** Frames on a wall, items on the ground, stands with the item on the head and in both hands. */
    private static void shelf(Minecraft mc, String[] names, String hand) throws Exception {
        List<ItemStack> stacks = new ArrayList<ItemStack>();
        ClientPackFxTests.server(mc, m -> {
            for (String n : names) {
                player(m, "clear @p");
                player(m, "give @p " + ON + n + "\"]");
                stacks.add(ClientPackFxTests.player(m).inventory.getStackInSlot(0).copy());
            }
            player(m, "clear @p");
        });
        shelf(mc, stacks);
        player(mc, "give @p " + ON + hand + "\"]");
    }

    private static void clean(WorldServer w) {
        for (Entity e : new ArrayList<Entity>(w.loadedEntityList)) {
            if (!(e instanceof EntityPlayerMP)) {
                e.setDead();
            }
        }
    }

    private static void shelf(Minecraft mc, List<ItemStack> stacks) throws Exception {
        ClientPackFxTests.server(mc, m -> {
            WorldServer w = m.getIntegratedServer().getWorld(0);
            clean(w);
            int i = 0;
            for (ItemStack s : stacks) {
                if (s.isEmpty() || i >= 27) {
                    continue;
                }
                BlockPos wall = new BlockPos(4 - i % 9, 4 + i / 9, 8);
                w.setBlockState(wall, net.minecraft.init.Blocks.STONE.getDefaultState());
                EntityItemFrame f = new EntityItemFrame(w, wall.north(), EnumFacing.NORTH);
                f.setDisplayedItem(s.copy());
                w.spawnEntity(f);
                if (i < 9) {
                    EntityItem e = new EntityItem(w, 4.5 - i, 4.2, 4.5, s.copy());
                    e.motionX = e.motionY = e.motionZ = 0;
                    e.setInfinitePickupDelay();
                    w.spawnEntity(e);
                }
                i++;
            }
        });
    }

    private static EntityArmorStand stand(WorldServer w, double x, double z, float yaw) {
        EntityArmorStand a = new EntityArmorStand(w);
        a.setLocationAndAngles(x, 4, z, yaw, 0);
        net.minecraft.nbt.NBTTagCompound tag = new net.minecraft.nbt.NBTTagCompound();
        a.writeToNBT(tag);
        tag.setBoolean("ShowArms", true);
        tag.setBoolean("NoBasePlate", true);
        a.readFromNBT(tag);
        w.spawnEntity(a);
        return a;
    }

    private static ItemStack make(Minecraft m, String item) throws Exception {
        player(m, "clear @p");
        player(m, "give @p " + item);
        ItemStack s = ClientPackFxTests.player(m).inventory.getStackInSlot(0).copy();
        player(m, "clear @p");
        return s;
    }

    private void worn() {
        t.then(5, mc -> ClientPackFxTests.server(mc, m -> {
            WorldServer w = m.getIntegratedServer().getWorld(0);
            clean(w);
            for (int x = -4; x < 5; x++) {
                for (int y = 4; y < 7; y++) {
                    w.setBlockToAir(new BlockPos(x, y, 8));
                }
            }
            String robe = "asset_id:\"fxitems:robe\"}]";
            String[][] on = {
                    {"paper[equippable={slot:\"head\"," + robe, "stick[equippable={slot:\"chest\"," + robe, "paper[equippable={slot:\"legs\"," + robe,
                            "paper[equippable={slot:\"feet\"," + robe},
                    {ON + "box\"]", "stick[dyed_color=255,enchantment_glint_override=true,equippable={slot:\"chest\"," + robe, "", ""},
                    {"diamond_helmet", "diamond_chestplate", "diamond_leggings", "diamond_boots"},
                    {"iron_helmet[equippable={slot:\"head\"}]", "iron_chestplate[equippable={slot:\"chest\"}]", "iron_leggings", "iron_boots"},
                    {"iron_helmet[equippable={slot:\"head\",asset_id:\"minecraft:gold\"}]", "paper[equippable={slot:\"chest\",asset_id:\"leather\"}]",
                            "paper[dyed_color=255,equippable={slot:\"legs\",asset_id:\"leather\"}]", "paper[equippable={slot:\"feet\",asset_id:\"minecraft:chainmail\"}]"},
                    {ON + "context\"]", "paper[equippable={slot:\"chest\",asset_id:\"minecraft:elytra\"}]", "", ""},
            };
            EntityEquipmentSlot[] slots = {EntityEquipmentSlot.HEAD, EntityEquipmentSlot.CHEST, EntityEquipmentSlot.LEGS, EntityEquipmentSlot.FEET};
            for (int i = 0; i < on.length; i++) {
                for (int back = 0; back < 2; back++) {
                    EntityArmorStand a = stand(w, 4.0 - i * 1.4, 4.5 + back * 2.5, back == 0 ? 180 : 0);
                    for (int s = 0; s < 4; s++) {
                        if (!on[i][s].isEmpty()) {
                            ItemStack stack = make(m, on[i][s]);
                            if (back == 0) {
                                t.check("worn " + on[i][s], !stack.isEmpty(), stack.getTagCompound());
                            }
                            a.setItemStackToSlot(slots[s], stack);
                        }
                    }
                    a.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, make(m, ON + (i % 2 == 0 ? "box" : "purple") + "\"]"));
                    a.setItemStackToSlot(EntityEquipmentSlot.OFFHAND, make(m, ON + (i % 2 == 0 ? "sp_shield" : "context") + "\"]"));
                }
            }
        }));
        t.then(25, mc -> {
        });
        t.shoot("items-worn");
    }

    private static <T extends EntityLivingBase> T put(WorldServer w, T e, double x, double z, float yaw) {
        e.setLocationAndAngles(x, 4, z, yaw, 0);
        e.renderYawOffset = e.prevRenderYawOffset = e.rotationYawHead = e.prevRotationYawHead = yaw;
        if (e instanceof net.minecraft.entity.EntityLiving) {
            ((net.minecraft.entity.EntityLiving) e).setNoAI(true);
            ((net.minecraft.entity.EntityLiving) e).enablePersistence();
        }
        w.spawnEntity(e);
        return e;
    }

    /** Animals and babies in {@code asset}, or in vanilla's own gear, and trims on it. */
    void gear(String asset, boolean own) {
        t.then(5, mc -> ClientPackFxTests.server(mc, m -> {
            WorldServer w = m.getIntegratedServer().getWorld(0);
            clean(w);
            for (int x = -9; x < 10; x++) {
                for (int y = 4; y < 8; y++) {
                    for (int z = 3; z < 13; z++) {
                        w.setBlockToAir(new BlockPos(x, y, z));
                    }
                }
            }
            String[] as = own ? new String[] {asset, asset, asset, asset} : new String[] {"iron", "saddle", "red_carpet", "armadillo_scute"};
            ItemStack body = make(m, "stick[equippable={slot:\"body\",asset_id:\"" + as[0] + "\"}]");
            ItemStack saddle = make(m, "stick[equippable={slot:\"saddle\",asset_id:\"" + as[1] + "\"}]");
            ItemStack carpet = make(m, "stick[equippable={slot:\"body\",asset_id:\"" + as[2] + "\"}]");
            ItemStack wolfs = make(m, "iron_chestplate[damage=100,dyed_color=255,equippable={slot:\"body\",asset_id:\"" + as[3] + "\"}]");
            net.minecraft.entity.passive.AbstractHorse[] horses = {new net.minecraft.entity.passive.EntityHorse(w), new net.minecraft.entity.passive.EntityHorse(w),
                    new net.minecraft.entity.passive.EntityDonkey(w), new net.minecraft.entity.passive.EntityMule(w),
                    new net.minecraft.entity.passive.EntityZombieHorse(w), new net.minecraft.entity.passive.EntitySkeletonHorse(w)};
            for (int i = 0; i < horses.length; i++) {
                net.minecraft.entity.passive.AbstractHorse h = put(w, horses[i], 6.5 - i * 2.6, 9, 120);
                h.setHorseTamed(true);
                if (i != 1) {
                    com.exiledradio.backportcore.worn.AnimalGear.set(h, false, body.copy());
                }
                if (i != 0) {
                    com.exiledradio.backportcore.worn.AnimalGear.set(h, true, saddle.copy());
                }
            }
            net.minecraft.entity.passive.EntityLlama llama = put(w, new net.minecraft.entity.passive.EntityLlama(w), 5.2, 6, 120);
            com.exiledradio.backportcore.worn.AnimalGear.set(llama, false, carpet.copy());
            net.minecraft.entity.passive.EntityWolf wolf = put(w, new net.minecraft.entity.passive.EntityWolf(w), 3.4, 5.5, 120);
            com.exiledradio.backportcore.worn.AnimalGear.set(wolf, false, wolfs.copy());
            net.minecraft.entity.passive.EntityPig pig = put(w, new net.minecraft.entity.passive.EntityPig(w), 1.9, 5.5, 120);
            com.exiledradio.backportcore.worn.AnimalGear.set(pig, true, saddle.copy());
            String a = "asset_id:\"" + as[0] + "\"}";
            for (int i = 0; i < 2; i++) {
                net.minecraft.entity.monster.EntityZombie z = put(w, new net.minecraft.entity.monster.EntityZombie(w), 0.4 - i * 1.3, 5, 180 - i * 60);
                z.setChild(true);
                z.setItemStackToSlot(EntityEquipmentSlot.HEAD, make(m, "stick[equippable={slot:\"head\"," + a + "]"));
                z.setItemStackToSlot(EntityEquipmentSlot.CHEST, make(m, i == 0 ? "iron_chestplate" : "stick[equippable={slot:\"chest\"," + a + "]"));
                z.setItemStackToSlot(EntityEquipmentSlot.LEGS, make(m, "stick[equippable={slot:\"legs\"," + a + "]"));
                z.setItemStackToSlot(EntityEquipmentSlot.FEET, make(m, "stick[equippable={slot:\"feet\"," + a + "]"));
            }
        }));
        t.then(40, mc -> {
        });
        t.shoot(own ? "items-gear" : "items-gear-vanilla");
        t.then(5, mc -> ClientPackFxTests.server(mc, m -> {
            WorldServer w = m.getIntegratedServer().getWorld(0);
            clean(w);
            String a = "asset_id:\"" + (own ? asset : "iron") + "\"}";
            for (int i = 0; i < 2; i++) {
                net.minecraft.entity.passive.AbstractHorse h = put(w, i == 0 ? new net.minecraft.entity.passive.EntityZombieHorse(w)
                        : new net.minecraft.entity.passive.EntitySkeletonHorse(w), 4.8 - i * 2.2, 6, 120);
                com.exiledradio.backportcore.worn.AnimalGear.set(h, false, make(m, "stick[equippable={slot:\"body\"," + a + "]"));
                com.exiledradio.backportcore.worn.AnimalGear.set(h, true, make(m, "stick[equippable={slot:\"saddle\",asset_id:\"" + (own ? asset : "saddle") + "\"}]"));
            }
            String[] trims = {"trim={pattern:\"coast\",material:\"iron\"}", "trim={pattern:\"coast\",material:\"gold\"}", "trim={pattern:\"sentry\",material:\"iron\"}"};
            for (int i = 0; i < 3; i++) {
                EntityArmorStand s = stand(w, 0.8 - i * 1.3, 4.5, 180);
                for (String[] on : new String[][] {{"iron_helmet", "head"}, {"iron_chestplate", "chest"}, {"iron_leggings", "legs"}, {"iron_boots", "feet"}}) {
                    s.setItemStackToSlot(EntityEquipmentSlot.fromString(on[1]), make(m, on[0] + "[" + trims[i] + ",equippable={slot:\"" + on[1] + "\"," + a + "]"));
                }
            }
        }));
        t.then(40, mc -> {
        });
        t.shoot(own ? "items-trims" : "items-trims-vanilla");
    }

    private void crumbs() {
        t.then(5, mc -> {
            player(mc, "gamemode survival @p");
            player(mc, "clear @p");
            player(mc, "give @p apple[item_model=\"fxitems:green\"]");
        });
        t.then(10, mc -> {
            mc.player.inventory.currentItem = 0;
            for (String[] c : new String[][] {{"apple[item_model=\"fxitems:green\"]", "fxitems/item/green"}, {"apple", "items/apple"},
                    {"stick[item_model=\"fxitems:bad\"]", "missingno"}, {"stick[item_model=\"fxitems:nothing\"]", "missingno"}}) {
                ItemStack s = new ItemStack[] {make(mc, c[0])}[0];
                com.exiledradio.backportcore.item.Crumbs.fly(mc.player, s);
                net.minecraft.client.particle.Particle p = mc.effectRenderer.spawnEffectParticle(net.minecraft.util.EnumParticleTypes.ITEM_CRACK.getParticleID(),
                        mc.player.posX, mc.player.posY, mc.player.posZ, 0, 0, 0, net.minecraft.item.Item.getIdFromItem(s.getItem()), s.getMetadata());
                com.exiledradio.backportcore.item.Crumbs.done(mc.player);
                net.minecraft.client.renderer.texture.TextureAtlasSprite sprite = net.minecraftforge.fml.common.ObfuscationReflectionHelper
                        .getPrivateValue(net.minecraft.client.particle.Particle.class, p, "field_187119_C");
                t.check("crumbs of " + c[0], sprite.getIconName().contains(c[1]), sprite.getIconName());
            }
            player(mc, "give @p apple[item_model=\"fxitems:green\",food={nutrition:1,saturation:1,can_always_eat:true}] 5");
            ClientPackFxTests.server(mc, m -> {
                clean(m.getIntegratedServer().getWorld(0));
                ClientPackFxTests.player(m).getFoodStats().setFoodLevel(6);
            });
        });
        t.then(10, mc -> {
            mc.gameSettings.thirdPersonView = 2;
            net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), true);
            mc.playerController.processRightClick(mc.player, mc.world, EnumHand.MAIN_HAND);
        });
        t.then(20, mc -> {
        });
        t.shoot("items-crumbs");
        t.then(5, mc -> {
            mc.gameSettings.thirdPersonView = 0;
            net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), false);
        });
    }

    private void use() {
        t.then(5, mc -> {
            player(mc, "gamemode survival @p");
            player(mc, "clear @p");
            player(mc, "give @p stick[equippable={slot:\"head\",asset_id:\"fxitems:robe\",camera_overlay:\"fxitems:misc/visor\"}] 2");
        });
        t.then(10, mc -> {
            mc.player.inventory.currentItem = 0;
            mc.playerController.processRightClick(mc.player, mc.world, EnumHand.MAIN_HAND);
        });
        t.then(10, mc -> {
            ItemStack head = mc.player.getItemStackFromSlot(EntityEquipmentSlot.HEAD);
            t.check("a right click puts it on", Equippables.own(head) != null && head.getCount() == 1 && mc.player.getHeldItemMainhand().getCount() == 1,
                    head + " / " + mc.player.getHeldItemMainhand());
            ClientPackFxTests.server(mc, m -> {
                EntityPlayerMP p = ClientPackFxTests.player(m);
                t.check("and on the server", Equippables.own(p.getItemStackFromSlot(EntityEquipmentSlot.HEAD)) != null, p.inventory.armorInventory);
                t.check("the head slot takes it", p.inventoryContainer.getSlot(5).isItemValid(p.getHeldItemMainhand())
                        && !p.inventoryContainer.getSlot(6).isItemValid(p.getHeldItemMainhand()), "");
            });
        });
        t.shoot("items-overlay");
        t.then(5, mc -> {
            player(mc, "clear @p");
            player(mc, "give @p bundle");
            player(mc, "give @p crossbow");
            player(mc, "give @p bow[item_model=\"fxitems:use\"]");
            player(mc, "give @p arrow 9");
        });
        t.then(10, mc -> {
            EntityLivingBase p = mc.player;
            for (int i = 0; i < 3; i++) {
                ItemStack s = mc.player.inventory.getStackInSlot(i);
                if (!s.isEmpty()) {
                    BackportCore.LOGGER.info("PACKFX drawn {}: {}", s, PackItems.describe(s, mc.world, p, TransformType.GUI));
                }
            }
            mc.player.inventory.currentItem = slot(mc, "bow");
            net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), true);
            mc.playerController.processRightClick(mc.player, mc.world, EnumHand.MAIN_HAND);
        });
        t.then(10, mc -> t.check("use_duration while drawn", "[fxitems:item/green]".equals(drawn(mc)), drawn(mc) + " active " + mc.player.isHandActive()));
        t.then(20, mc -> {
            t.check("use_duration later", "[fxitems:item/blue]".equals(drawn(mc)), drawn(mc));
            net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), false);
            mc.playerController.onStoppedUsingItem(mc.player);
            player(mc, "gamemode creative @p");
        });
    }

    private static String drawn(Minecraft mc) {
        return String.valueOf(PackItems.describe(mc.player.getHeldItemMainhand(), mc.world, mc.player, TransformType.GUI));
    }

    private static int slot(Minecraft mc, String path) {
        for (int i = 0; i < 9; i++) {
            ItemStack s = mc.player.inventory.getStackInSlot(i);
            if (!s.isEmpty() && s.getItem().getRegistryName().getPath().equals(path)) {
                return i;
            }
        }
        return 0;
    }

    // ---- real packs

    /** The commands of the file BACKPORTCORE_PACKFX_GIVE; "---" starts another round of pictures. */
    void look() throws Exception {
        List<List<String>> rounds = new ArrayList<List<String>>();
        rounds.add(new ArrayList<String>());
        for (String l : Files.readAllLines(new File(System.getenv("BACKPORTCORE_PACKFX_GIVE")).toPath(), StandardCharsets.UTF_8)) {
            if (l.trim().equals("---")) {
                rounds.add(new ArrayList<String>());
            } else if (!l.trim().isEmpty()) {
                rounds.get(rounds.size() - 1).add(l.trim());
            }
        }
        t.then(5, mc -> t.check("items defined by the packs", PackItems.size() > 0 || PackItems.hasEquipment(), PackItems.size()));
        int n = 0;
        for (List<String> round : rounds) {
            String name = "look" + ++n;
            t.then(5, mc -> {
                player(mc, "gamemode survival @p");
                player(mc, "clear @p");
                for (String c : round) {
                    player(mc, c);
                }
            });
            t.then(40, mc -> {
                int own = 0;
                int all = 0;
                StringBuilder b = new StringBuilder();
                for (ItemStack s : mc.player.inventory.mainInventory) {
                    if (!s.isEmpty()) {
                        all++;
                        List<String> d = PackItems.describe(s, mc.world, mc.player, TransformType.GUI);
                        own += d != null ? 1 : 0;
                        b.append(s.getDisplayName()).append(" -> ").append(d).append("; ");
                        if (d != null && (d.contains("missing") || d.toString().contains("nowhere"))) {
                            t.check(name + " " + s.getDisplayName() + " has its model", false, s.getTagCompound());
                        }
                    }
                }
                t.check(name + " given and drawn by the packs", all > 0 && own > 0, own + " of " + all + ": " + b);
                mc.displayGuiScreen(new net.minecraft.client.gui.inventory.GuiInventory(mc.player));
            });
            t.shoot(name + "-inventory");
            t.then(5, mc -> {
                mc.displayGuiScreen(null);
                List<ItemStack> stacks = new ArrayList<ItemStack>();
                for (ItemStack s : mc.player.inventory.mainInventory) {
                    stacks.add(s.copy());
                }
                shelf(mc, stacks);
                ClientPackFxTests.server(mc, m -> dress(m.getIntegratedServer().getWorld(0), stacks));
            });
            t.then(40, mc -> mc.player.inventory.currentItem = 0);
            t.then(20, mc -> {
            });
            t.shoot(name + "-world");
        }
    }

    /** Every wearable on stands, four pieces a stand, front and back. */
    private static void dress(WorldServer w, List<ItemStack> stacks) {
        EntityArmorStand[] now = null;
        int n = 0;
        for (ItemStack s : stacks) {
            EntityEquipmentSlot slot = s.isEmpty() ? null : net.minecraft.entity.EntityLiving.getSlotForItemStack(s);
            if (slot == null || slot.getSlotType() != EntityEquipmentSlot.Type.ARMOR) {
                continue;
            }
            if (now == null || !now[0].getItemStackFromSlot(slot).isEmpty()) {
                if (n >= 5) {
                    break;
                }
                now = new EntityArmorStand[] {stand(w, 3.5 - n * 1.5, 5.2, 180), stand(w, 3.5 - n * 1.5, 6.8, 0)};
                n++;
            }
            now[0].setItemStackToSlot(slot, s.copy());
            now[1].setItemStackToSlot(slot, s.copy());
            if (now[0].getHeldItemMainhand().isEmpty()) {
                now[0].setItemStackToSlot(EntityEquipmentSlot.MAINHAND, s.copy());
            }
        }
    }
}
