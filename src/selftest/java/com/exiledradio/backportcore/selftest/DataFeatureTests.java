package com.exiledradio.backportcore.selftest;

import com.exiledradio.backportcore.mcfunction.nbt.EntityNbt;
import com.exiledradio.backportcore.structure.DataFeatures;
import com.exiledradio.backportcore.structure.ModernTemplate;
import com.exiledradio.backportcore.structure.TemplatePlacement;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.nbt.JsonToNBT;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import java.util.Random;

import static com.exiledradio.backportcore.selftest.SelfTestRunner.check;
import static com.exiledradio.backportcore.selftest.SelfTestRunner.then;

/** A data pack's own features ({@link DataFeatures}), chest halves in structures, and today's entity NBT on mobs. */
final class DataFeatureTests {

    private DataFeatureTests() {
    }

    private static JsonElement json(String s) {
        return new JsonParser().parse(s.replace('\'', '"'));
    }

    private static int count(WorldServer w, BlockPos from, BlockPos to, Block block) {
        int n = 0;
        for (BlockPos p : BlockPos.getAllInBox(from, to)) {
            if (w.getBlockState(p).getBlock() == block) {
                n++;
            }
        }
        return n;
    }

    private static void clear(WorldServer w, BlockPos floor) {
        for (BlockPos p : BlockPos.getAllInBox(floor.add(-6, 0, -6), floor.add(6, 12, 6))) {
            w.setBlockState(p, p.getY() == floor.getY() ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState(), 2);
        }
    }

    static void schedule() {
        then(1, "data features", w -> {
            BlockPos spawn = w.getSpawnPoint();
            BlockPos floor = new BlockPos(spawn.getX(), 200, spawn.getZ());
            Random random = new Random(7L);
            clear(w, floor);
            // Dungeons and Taverns' mine_log_base and plank_base: from a pillar's foot down to the ground.
            String through = "'allowed_placement':{'type':'any_of','predicates':[{'type':'matching_blocks','offset':[0,1,0],"
                    + "'blocks':['air','water']},{'type':'matching_block_tag','offset':[0,1,0],'tag':'minecraft:leaves'}]},";
            String log = "{'type':'minecraft:block_column'," + through + "'prioritize_tip':true,'direction':'down','layers':[{'height':100,"
                    + "'provider':{'type':'weighted','entries':[{'data':{'id':'minecraft:oak_log'},'weight':1}]}}]}";
            w.setBlockState(floor.up(3), Blocks.LEAVES.getDefaultState(), 2);
            w.setBlockState(floor.add(0, 2, 0), Blocks.FLOWING_WATER.getDefaultState(), 2);
            Boolean placed = DataFeatures.place(w, floor.up(5), random, json("{'feature':" + log + ",'placement':[]}"));
            check("data features: a block column fills down to the ground", Boolean.TRUE.equals(placed)
                    && count(w, floor.up(), floor.up(5), Blocks.LOG) == 5, count(w, floor.up(), floor.up(5), Blocks.LOG));
            check("data features: and leaves the ground", w.getBlockState(floor).getBlock() == Blocks.STONE);

            clear(w, floor);
            String planks = "{'type':'block_column'," + through + "'prioritize_tip':false,'direction':'down','layers':["
                    + "{'height':2,'provider':{'type':'simple','state':{'id':'oak_planks','properties':{}}}},"
                    + "{'height':98,'provider':{'id':'oak_log'}}]}";
            DataFeatures.place(w, floor.up(5), random, json(planks));
            check("data features: layers are cut from the far end", count(w, floor.up(4), floor.up(5), Blocks.PLANKS) == 2
                    && count(w, floor.up(), floor.up(3), Blocks.LOG) == 3);

            clear(w, floor);
            DataFeatures.place(w, floor.up(), random, json("'minecraft:pile_hay'"));
            int hay = count(w, floor.add(-4, 1, -4), floor.add(4, 2, 4), Blocks.HAY_BLOCK);
            check("data features: vanilla's hay pile", hay >= 3 && hay <= 60, hay);

            clear(w, floor);
            // Before 26.3: config, simple_state_provider, random_offset.
            String old = "{'type':'minecraft:simple_block','config':{'to_place':{'type':'minecraft:simple_state_provider','state':"
                    + "{'Name':'minecraft:gold_block'}}}}";
            DataFeatures.place(w, floor.up(), random, json("{'feature':" + old + ",'placement':[{'type':'count','count':40},"
                    + "{'type':'random_offset','xz_spread':{'type':'trapezoid','min':-3,'max':3,'plateau':0},'y_spread':0},"
                    + "{'type':'block_predicate_filter','predicate':{'type':'all_of','predicates':[{'type':'replaceable'},"
                    + "{'type':'has_sturdy_face','offset':[0,-1,0],'direction':'up'}]}}]}"));
            int gold = count(w, floor.add(-3, 1, -3), floor.add(3, 1, 3), Blocks.GOLD_BLOCK);
            check("data features: placement and the older names", gold > 8 && gold <= 40
                    && count(w, floor.add(-6, 2, -6), floor.add(6, 8, 6), Blocks.GOLD_BLOCK) == 0, gold);

            clear(w, floor);
            DataFeatures.place(w, floor.up(), random, json("{'type':'overlay','features':[{'feature':{'type':'nothing_here'},'placement':[]},"
                    + "{'feature':{'type':'simple_block','to_place':{'id':'iron_block'}},'placement':["
                    + "{'type':'environment_scan','direction_of_search':'up','max_steps':4,'target_condition':"
                    + "{'type':'not','predicate':{'type':'matching_blocks','offset':[0,-2,0],'blocks':'air'}}}]}]}"));
            check("data features: a part nothing reads leaves the others", count(w, floor.up(), floor.up(6), Blocks.IRON_BLOCK) == 1);
            check("data features: an unknown feature is left out", DataFeatures.place(w, floor.up(), random, json("'bcst:none'")) == null
                    && DataFeatures.place(w, floor.up(), random, json("{'type':'bcst:none'}")) == null && !DataFeatures.has("bcst:none"));
            clear(w, floor);
        });

        then(1, "chest halves in structures", w -> {
            BlockPos at = new BlockPos(w.getSpawnPoint().getX(), 210, w.getSpawnPoint().getZ());
            String chest = "{Name:\"minecraft:chest\",Properties:{facing:\"north\",type:\"%s\",waterlogged:\"false\"}}";
            NBTTagCompound nbt = JsonToNBT.getTagFromJson("{DataVersion:3953,size:[5,1,1],entities:[],palette:["
                    + String.format(chest, "left") + "," + String.format(chest, "right") + "," + String.format(chest, "single")
                    + "],blocks:[{state:0,pos:[0,0,0]},{state:1,pos:[1,0,0]},{state:2,pos:[3,0,0]},{state:2,pos:[4,0,0]}]}");
            ModernTemplate t = ModernTemplate.read(new ResourceLocation(SelfTestMod.MOD_ID, "chests"), nbt);
            for (Rotation r : Rotation.values()) {
                for (BlockPos p : BlockPos.getAllInBox(at.add(-5, 0, -5), at.add(5, 0, 5))) {
                    w.setBlockToAir(p);
                }
                t.place(w, at, TemplatePlacement.of(r, net.minecraft.util.Mirror.NONE));
                // North-facing: the left half's other is clockwise, east; the right half's is west.
                boolean ok = pair(w, at, r, 0) == r.rotate(net.minecraft.util.EnumFacing.EAST).getIndex()
                        && pair(w, at, r, 1) == r.rotate(net.minecraft.util.EnumFacing.WEST).getIndex()
                        && pair(w, at, r, 3) == -1 && pair(w, at, r, 4) == -1;
                check("chest halves: stored for Update Aquatic Backport, turned " + r, ok,
                        pair(w, at, r, 0) + " " + pair(w, at, r, 1) + " " + pair(w, at, r, 3) + " " + pair(w, at, r, 4));
            }
            for (BlockPos p : BlockPos.getAllInBox(at.add(-5, 0, -5), at.add(5, 0, 5))) {
                w.setBlockToAir(p);
            }
        });

        then(1, "today's entity NBT", w -> {
            NBTTagCompound legacy = EntityNbt.toLegacy(JsonToNBT.getTagFromJson("{id:\"minecraft:zombie\",Health:90.0f,"
                    + "attributes:[{id:\"max_health\",base:90.0d},{id:\"minecraft:attack_damage\",base:7.0d}],drop_chances:{mainhand:0.0f},"
                    + "equipment:{mainhand:{id:\"stick\",count:1}},Tags:[\"boss\"]}"));
            Entity e = EntityList.createEntityFromNBT(legacy, w);
            boolean ok = e instanceof EntityZombie;
            EntityZombie z = ok ? (EntityZombie) e : null;
            check("entity NBT: attributes", ok && z.getMaxHealth() == 90.0F && z.getHealth() == 90.0F
                    && z.getEntityAttribute(net.minecraft.entity.SharedMonsterAttributes.ATTACK_DAMAGE).getBaseValue() == 7.0D, legacy);
            check("entity NBT: equipment, drop chances and tags", ok && z.getItemStackFromSlot(EntityEquipmentSlot.MAINHAND).getItem() == Items.STICK
                    && z.writeToNBT(new NBTTagCompound()).getTagList("HandDropChances", 5).getFloatAt(0) == 0.0F && z.getTags().contains("boss"), legacy);
        });
    }

    private static int pair(WorldServer w, BlockPos at, Rotation r, int x) {
        TileEntity te = w.getTileEntity(at.add(new BlockPos(x, 0, 0).rotate(r)));
        return te == null || !te.getTileData().hasKey("UpdateAquaticChestPair") ? -9 : te.getTileData().getByte("UpdateAquaticChestPair");
    }
}
