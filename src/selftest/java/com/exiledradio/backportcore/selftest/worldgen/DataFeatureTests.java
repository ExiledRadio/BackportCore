package com.exiledradio.backportcore.selftest.worldgen;

import com.exiledradio.backportcore.mcfunction.nbt.EntityNbt;
import com.exiledradio.backportcore.selftest.SelfTestMod;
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
public final class DataFeatureTests {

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

    /** An entity of a structure file that hangs in a block, at today's place: a 32nd off the side it is on. */
    private static String hung(String id, int[] in, String more) {
        net.minecraft.util.EnumFacing f = more.startsWith("facing") ? net.minecraft.util.EnumFacing.byHorizontalIndex(more.charAt(7) - '0')
                : net.minecraft.util.EnumFacing.byIndex(more.charAt(7) - '0');
        return "{blockPos:[" + in[0] + "," + in[1] + "," + in[2] + "],pos:[" + (in[0] + 0.5 - f.getXOffset() * 0.46875) + "d," + (in[1] + 0.5) + "d,"
                + (in[2] + 0.5 - f.getZOffset() * 0.46875) + "d],nbt:{id:\"minecraft:" + id + "\",block_pos:[I;8,-58,47]," + more + "}}";
    }

    public static void schedule() {
        structureContent();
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

        then(1, "frames, paintings and leaves in structures", w -> {
            BlockPos at = new BlockPos(w.getSpawnPoint().getX(), 210, w.getSpawnPoint().getZ());
            // Leaves with a frame on each side (two share each corner's block), as Enchants Plus' Christmas tree has them.
            StringBuilder e = new StringBuilder();
            // Leaves at 1 0 1, 0 0 1 and 1 0 0. The block at 2 0 0 has none south or west of it but 1 0 0.
            int[][] cells = {{0, 0, 2}, {1, 0, 2}, {2, 0, 1}, {2, 0, 0}};
            int[] sides = {3, 3, 5, 5};
            for (int i = 0; i < 4; i++) {
                e.append(i == 0 ? "" : ",").append(hung("item_frame", cells[i], "Facing:" + sides[i] + "b,Invisible:1b,Item:{id:\"minecraft:stone\",count:1}"));
            }
            // Two frames in the corner's block, 0 0 0: one on the leaves south of it, one on those east of it.
            e.append(',').append(hung("item_frame", new int[] {0, 0, 0}, "Facing:2b,Item:{id:\"minecraft:stone\",count:1}"));
            e.append(',').append(hung("item_frame", new int[] {0, 0, 0}, "Facing:4b,Item:{id:\"minecraft:stone\",count:1}"));
            e.append(',').append(hung("painting", new int[] {2, 0, 3}, "facing:2b,variant:\"minecraft:aztec2\""));
            NBTTagCompound nbt = JsonToNBT.getTagFromJson("{DataVersion:4671,size:[3,1,5],palette:[{Name:\"minecraft:oak_leaves\",Properties:"
                    + "{persistent:\"true\",distance:\"7\"}},{Name:\"minecraft:oak_leaves\",Properties:{persistent:\"false\"}},{Name:\"minecraft:stone\"}],"
                    + "blocks:[{state:0,pos:[1,0,1]},{state:0,pos:[0,0,1]},{state:1,pos:[1,0,0]},{state:2,pos:[2,0,4]}],entities:[" + e + "]}");
            ModernTemplate t = ModernTemplate.read(new ResourceLocation(SelfTestMod.MOD_ID, "frames"), nbt);
            for (Rotation r : Rotation.values()) {
                for (net.minecraft.util.Mirror m : net.minecraft.util.Mirror.values()) {
                    net.minecraft.util.math.AxisAlignedBB all = new net.minecraft.util.math.AxisAlignedBB(at).grow(8);
                    for (net.minecraft.entity.EntityHanging h : w.getEntitiesWithinAABB(net.minecraft.entity.EntityHanging.class, all)) {
                        h.setDead();
                        w.removeEntityDangerously(h);
                    }
                    for (BlockPos p : BlockPos.getAllInBox(at.add(-6, 0, -6), at.add(6, 0, 6))) {
                        w.setBlockToAir(p);
                    }
                    t.place(w, at, TemplatePlacement.of(r, m));
                    int hung = 0;
                    int hidden = 0;
                    String wrong = "";
                    for (net.minecraft.entity.EntityHanging h : w.getEntitiesWithinAABB(net.minecraft.entity.EntityHanging.class, all)) {
                        hung++;
                        hidden += h.isInvisible() ? 1 : 0;
                        boolean fixed = com.exiledradio.backportcore.entity.HangingRules.isFixed(h);
                        if (!h.onValidSurface() || !fixed && w.isAirBlock(h.getHangingPosition().offset(h.facingDirection.getOpposite()))) {
                            wrong += h + " facing " + h.facingDirection + "; ";
                        }
                        if (h instanceof net.minecraft.entity.item.EntityPainting
                                && ((net.minecraft.entity.item.EntityPainting) h).art != net.minecraft.entity.item.EntityPainting.EnumArt.AZTEC_2) {
                            wrong += "picture " + ((net.minecraft.entity.item.EntityPainting) h).art;
                        }
                    }
                    check("structure frames and paintings stay on the wall they were on: " + r + " " + m, hung == 7 && hidden == 4 && wrong.isEmpty(),
                            hung + " hung, " + hidden + " invisible; " + wrong);
                }
            }
            net.minecraft.block.state.IBlockState kept = com.exiledradio.backportcore.structure.ModernPalette
                    .resolve("minecraft:oak_leaves[persistent=true]").state;
            net.minecraft.block.state.IBlockState grown = com.exiledradio.backportcore.structure.ModernPalette
                    .resolve("minecraft:oak_leaves[persistent=false]").state;
            check("structure leaves marked persistent never decay", !kept.getValue(net.minecraft.block.BlockLeaves.DECAYABLE)
                    && grown.getValue(net.minecraft.block.BlockLeaves.DECAYABLE), kept);
            for (net.minecraft.entity.Entity h : w.getEntitiesWithinAABB(net.minecraft.entity.EntityHanging.class,
                    new net.minecraft.util.math.AxisAlignedBB(at).grow(8))) {
                h.setDead();
            }
            for (BlockPos p : BlockPos.getAllInBox(at.add(-6, 0, -6), at.add(6, 0, 6))) {
                w.setBlockToAir(p);
            }
            net.minecraft.entity.item.EntityItemFrame f = new net.minecraft.entity.item.EntityItemFrame(w, at, net.minecraft.util.EnumFacing.NORTH);
            NBTTagCompound data = new NBTTagCompound();
            f.writeEntityToNBT(data);
            data.setBoolean("Invisible", true);
            data.setBoolean("Fixed", true);
            f.readEntityFromNBT(data);
            data = new NBTTagCompound();
            f.writeEntityToNBT(data);
            check("item frames keep Invisible and Fixed", f.isInvisible() && data.getBoolean("Invisible") && data.getBoolean("Fixed")
                    && f.onValidSurface() && !f.attackEntityFrom(net.minecraft.util.DamageSource.GENERIC, 1), data);
            check("a structure's bed has its tile entity, with no data of its own",
                    com.exiledradio.backportcore.structure.StructureSteps.tile(w, at, Blocks.BED.getDefaultState()
                            .withProperty(net.minecraft.block.BlockBed.PART, net.minecraft.block.BlockBed.EnumPartType.HEAD), null)
                            instanceof net.minecraft.tileentity.TileEntityBed);
        });

        then(1, "leads seen from either end", w -> {
            BlockPos at = new BlockPos(w.getSpawnPoint().getX(), 210, w.getSpawnPoint().getZ());
            net.minecraft.entity.passive.EntityCow mob = new net.minecraft.entity.passive.EntityCow(w);
            EntityZombie holder = new EntityZombie(w);
            mob.setPosition(at.getX() + 4, at.getY(), at.getZ());
            holder.setPosition(at.getX(), at.getY(), at.getZ());
            w.spawnEntity(mob);
            w.spawnEntity(holder);
            boolean none = com.exiledradio.backportcore.entity.LeadSync.leads(mob).isEmpty()
                    && com.exiledradio.backportcore.entity.LeadSync.leads(holder).isEmpty();
            mob.setLeashHolder(holder, true);
            check("a lead is sent with the mob on it and with its holder", none && com.exiledradio.backportcore.entity.LeadSync.leads(mob).size() == 1
                    && com.exiledradio.backportcore.entity.LeadSync.leads(holder).size() == 1);
            mob.clearLeashed(false, false);
            mob.setDead();
            holder.setDead();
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

    /** Structures' mobs, spawners, loot tables and villager pools by today's names. */
    static void structureContent() {
        then(1, "structures' mobs, spawners, loot and pools", w -> {
            NBTTagCompound golem = EntityNbt.toLegacyMob(JsonToNBT.getTagFromJson("{id:\"minecraft:iron_golem\",Health:100.0f,"
                    + "Attributes:[{Name:\"minecraft:generic.movement_speed\",Base:0.3d}]}"));
            check("structure mob: today's id and old attribute names", "minecraft:villager_golem".equals(golem.getString("id"))
                    && "generic.movementSpeed".equals(golem.getTagList("Attributes", 10).getCompoundTagAt(0).getString("Name")), golem);
            NBTTagCompound smith = JsonToNBT.getTagFromJson("{id:\"minecraft:villager\",VillagerData:{profession:\"minecraft:weaponsmith\",level:3,type:\"minecraft:snow\"}}");
            Entity v = EntityList.createEntityFromNBT(EntityNbt.toLegacyMob(smith), w);
            boolean villager = v instanceof net.minecraft.entity.passive.EntityVillager;
            if (villager) {
                EntityNbt.initialSpawn((net.minecraft.entity.EntityLiving) v, smith);
            }
            NBTTagCompound saved = villager ? v.writeToNBT(new NBTTagCompound()) : new NBTTagCompound();
            check("structure villager: keeps the file's profession", villager && "minecraft:smith".equals(saved.getString("ProfessionName"))
                    && saved.getInteger("Career") == 2 && saved.getInteger("CareerLevel") == 3
                    && !saved.getCompoundTag("Offers").getTagList("Recipes", 10).isEmpty()
                    && "snow".equals(saved.getCompoundTag("ForgeData").getCompoundTag("villagerbackport").getString("Type")), saved);

            NBTTagCompound tile = JsonToNBT.getTagFromJson("{SpawnData:{entity:{id:\"minecraft:cave_spider\"}},SpawnPotentials:[{weight:3,data:{entity:{id:\"minecraft:husk\"}}}]}");
            com.exiledradio.backportcore.supply.tile.ModernTileData.upgrade(tile, null, 4440);
            BlockPos at = new BlockPos(40, 120, 40);
            w.setBlockState(at, Blocks.MOB_SPAWNER.getDefaultState());
            TileEntity te = w.getTileEntity(at);
            NBTTagCompound full = te.writeToNBT(new NBTTagCompound());
            full.removeTag("SpawnPotentials");
            full.merge(tile);
            te.readFromNBT(full);
            NBTTagCompound back = te.writeToNBT(new NBTTagCompound());
            check("structure spawner: today's SpawnData and SpawnPotentials", "minecraft:cave_spider".equals(back.getCompoundTag("SpawnData").getString("id"))
                    && back.getTagList("SpawnPotentials", 10).getCompoundTagAt(0).getInteger("Weight") == 3
                    && "minecraft:husk".equals(back.getTagList("SpawnPotentials", 10).getCompoundTagAt(0).getCompoundTag("Entity").getString("id")), back);
            w.setBlockToAir(at);

            ResourceLocation named = new ResourceLocation("chests/backportcore_test");
            com.exiledradio.backportcore.structure.ModernPalette.lootTable(named.toString(), net.minecraft.world.storage.loot.LootTableList.ENTITIES_SQUID);
            check("loot table a backport has under its own name", w.getLootTableManager().getLootTableFromLocation(named)
                    == w.getLootTableManager().getLootTableFromLocation(net.minecraft.world.storage.loot.LootTableList.ENTITIES_SQUID), "");
            if (net.minecraftforge.fml.common.Loader.isModLoaded("updateaquaticbackport")) {
                check("shipwreck loot by today's name", w.getLootTableManager().getLootTableFromLocation(new ResourceLocation("chests/shipwreck_supply"))
                        != net.minecraft.world.storage.loot.LootTable.EMPTY_LOOT_TABLE, "");
            }

            for (String pool : new String[] {"plains/villagers", "taiga/villagers", "snowy/villagers", "common/cats", "common/iron_golem", "common/animals", "plains/decor"}) {
                com.exiledradio.backportcore.structure.JigsawPools.Pool p = com.exiledradio.backportcore.structure.JigsawPools.pool(new ResourceLocation("village/" + pool));
                check("vanilla's village pool " + pool, p != null && p.size() > 0, p);
            }
            ResourceLocation piece = com.exiledradio.backportcore.structure.JigsawPools.templateId(new ResourceLocation("village/plains/villagers/unemployed"));
            BlockPos ground = new BlockPos(48, 120, 48);
            ModernTemplate.load(piece).place(w, ground, TemplatePlacement.of(Rotation.NONE, net.minecraft.util.Mirror.NONE).finalizeEntities(true));
            java.util.List<net.minecraft.entity.passive.EntityVillager> found = w.getEntitiesWithinAABB(net.minecraft.entity.passive.EntityVillager.class,
                    new net.minecraft.util.math.AxisAlignedBB(ground).grow(3));
            check("vanilla's village villager piece spawns its villager", found.size() == 1, piece + " " + found);
            for (Entity e : found) {
                e.setDead();
            }

            boolean books = true;
            for (net.minecraft.enchantment.Enchantment e : net.minecraftforge.fml.common.registry.ForgeRegistries.ENCHANTMENTS) {
                net.minecraft.item.ItemStack book = net.minecraft.item.ItemEnchantedBook.getEnchantedItemStack(new net.minecraft.enchantment.EnchantmentData(e, 1));
                String owner = book.getItem().getCreatorModId(book);
                String path = e.getClass().getName();
                if (!"minecraft".equals(e.getRegistryName().getNamespace())) {
                    continue; // a data pack's own: its namespace
                }
                boolean right = path.startsWith("net.minecraft.") ? "minecraft".equals(owner) : !path.startsWith("com.exiledradio.") || path.contains("." + owner + ".");
                if (!right) {
                    check("book of " + e.getRegistryName(), false, owner);
                    books = false;
                }
            }
            check("enchanted books show the mod they come from", books, "");
        });
    }

    private static int pair(WorldServer w, BlockPos at, Rotation r, int x) {
        TileEntity te = w.getTileEntity(at.add(new BlockPos(x, 0, 0).rotate(r)));
        return te == null || !te.getTileData().hasKey("UpdateAquaticChestPair") ? -9 : te.getTileData().getByte("UpdateAquaticChestPair");
    }
}
