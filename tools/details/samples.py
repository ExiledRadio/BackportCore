"""samples.py - two values, as SNBT, for every field tools/details/generate.py finds. Neither is the field's default
where that can be helped."""

U = '[I;1,2,3,4]'
V = '[I;5,6,7,8]'
STONE = '{Name:"minecraft:stone"}'
OAK = '{Name:"minecraft:oak_stairs",Properties:{facing:"east",half:"top",shape:"straight",waterlogged:"false"}}'
BOOL = ('1b', '0b')
POS = ('[I;1,64,2]', '[I;3,70,4]')
TICKS = ('100', '300')
SMALL = ('3', '9')
IDS = (U, V)


def item(i, n=1, extra=''):
    return '{id:"minecraft:%s",count:%d%s}' % (i, n, extra)


def slotted(*stacks):
    return '[' + ','.join('{Slot:%db,%s' % (i, s[1:]) for i, s in enumerate(stacks)) + ']'


def same(pair, *names):
    return {n: pair for n in names}


NAMED = item('diamond_sword', 1, ',components:{"minecraft:damage":7,"minecraft:custom_name":"Blade","minecraft:enchantments":{"minecraft:sharpness":3}}')
OFFER = ('{Recipes:[{buy:{id:"minecraft:emerald",count:%d},sell:{id:"minecraft:bread",count:6},uses:2,maxUses:16,rewardExp:1b,xp:3,'
         'priceMultiplier:0.05f,specialPrice:0,demand:1}]}')
SIGN = '{messages:["%s","b",{text:"c",color:"red"},""],color:"%s",has_glowing_text:%s}'
LISTENER = ('{event_delay:3,selector:{tick:-1L}}', '{event_delay:0,selector:{tick:-1L}}')
TEXT = ('{text:"Aye",color:"red"}', '"Bee"')

# field -> (value, another value); <class>.<field> wins over <field>.
SAMPLES = {}
SAMPLES.update(same(
    BOOL, 'OnGround', 'Invulnerable', 'CustomNameVisible', 'Silent', 'NoGravity', 'Glowing', 'HasVisualFire', 'FallFlying', 'CanPickUpLoot',
    'PersistenceRequired', 'LeftHanded', 'NoAI', 'AgeLocked', 'Sitting', 'Bred', 'EatingHaystack', 'Tame', 'ChestedHorse', 'Sheared', 'sheared',
    'FromBucket', 'from_bucket', 'HasNectar', 'HasStung', 'IsChickenJockey', 'GotFish', 'Sleeping', 'Crouching', 'IsScreamingGoat', 'HasLeftHorn',
    'HasRightHorn', 'SkeletonTrap', 'has_egg', 'Trusting', 'boosting', 'age_locked', 'Johnny', 'dangerous', 'powered', 'ignited',
    'IsImmuneToZombification', 'CannotBeHunted', 'CannotHunt', 'IsBaby', 'PlayerCreated', 'wasOnGround', 'PatrolLeader', 'Patrolling',
    'CanJoinRaid', 'Pumpkin', 'CanBreakDoors', 'VillagerDataFinalized', 'Invisible', 'Small', 'ShowArms', 'NoBasePlate', 'Marker',
    'default_background', 'see_through', 'shadow', 'ShowBottom', 'HurtEntities', 'DropItem', 'CancelDrop', 'ShotAtAngle', 'LeftOwner', 'HasBeenShot',
    'inGround', 'crit', 'DealtDamage', 'response', 'Fixed', 'FlippedRotation', 'HasTicked', 'Enabled', 'immovable', 'hide_description',
    'TrackOutput', 'UpdateLastExecution', 'conditionMet', 'auto', 'extending', 'source', 'align_items_to_bottom', 'allow_op_features', 'is_waxed',
    'ignoreEntities', 'strict', 'showair', 'showboundingbox', 'ExactTeleport'))
SAMPLES.update(same(POS, 'home_pos', 'hive_pos', 'flower_pos', 'wander_target', 'patrol_target', 'anchor_pos', 'bound_pos', 'beam_target', 'exit_portal'))
SAMPLES.update(same(IDS, 'last_hurt_by_player', 'last_hurt_by_mob', 'LoveCause', 'Owner', 'angry_at', 'owner', 'ConversionPlayer', 'Thrower', 'Target', 'creaking'))
SAMPLES.update(same(TICKS, 'InLove', 'AngerTime', 'DuplicationCooldown', 'Moistness', 'Lifetime', 'InWaterTime', 'StrayConversionTime', 'Invul',
                    'cooking_total_time', 'BrewTime'))
SAMPLES.update(same(SMALL, 'last_hurt_by_player_memory_time', 'ticks_since_last_hurt_by_mob', 'current_impulse_context_reset_grace_time',
                    'still_timeout', 'boost_time', 'AttackTick', 'StunTick', 'RoarTick', 'WaitTime', 'ReapplicationDelay', 'DurationOnUse',
                    'interpolation_duration', 'teleport_duration', 'Warmup', 'Count', 'Life', 'DisplayOffset', 'Steps', 'OutputSignal',
                    'last_vibration_frequency', 'MaxNearbyEntities'))
SAMPLES.update(same(('10', '30'), 'TicksSincePollination', 'CannotEnterHiveTicks', 'DarkTicksRemaining', 'MoreCarrotTicks', 'SkeletonTrapTime',
                    'pickup_timer', 'DragonDeathTime', 'TimeInOverworld', 'SpellTicks', 'Time', 'FallHurtMax', 'fuse', 'total_fuel', 'countdown', 'Temper'))
SAMPLES.update(same(('500', '900'), 'scute_time', 'EggLayTime', 'life_ticks', 'ConversionTime', 'DrownedConversionTime'))
SAMPLES.update(same(('1', '3'), 'CropsGrownSincePollination', 'Wave', 'RaidId', 'last_interacted_slot', 'warning_level', 'placement_priority',
                    'selection_priority', 'Page', 'posX', 'posZ', 'sizeX', 'sizeY', 'sizeZ', 'SuccessCount'))
SAMPLES.update(same(('0.5f', '2.0f'), 'view_range', 'shadow_radius', 'shadow_strength', 'width', 'height'))
SAMPLES.update(same(('0.1d', '0.2d'), 'PushX', 'PushZ', 'TXD', 'TYD', 'TZD'))
SAMPLES.update(same(('100L', '300L'), 'HuntingCooldown', 'LastRestock', 'LastGossipDecay', 'TheEndGatewayBlockEntity.Age'))
SAMPLES.update(same(('5L', '9L'), 'DeathLootTableSeed', 'LootTableSeed', 'seed'))
SAMPLES.update(same(('1', '2'), 'Variant', 'PuffState', 'RestocksToday', 'playlist_position'))
SAMPLES.update(same(('2', '4'), 'Size', 'size'))
SAMPLES.update(same(TEXT, 'CustomName', 'text', 'description', 'LastOutput'))
SAMPLES.update(same(LISTENER, 'listener'))
SAMPLES.update(same((STONE, OAK), 'block_state', 'BlockState', 'inBlockState', 'DisplayState', 'blockState', 'carriedBlockState'))
SAMPLES.update(same(('"bcst:one"', '"bcst:two"'), 'name', 'target', 'pool'))
SAMPLES.update(same((SIGN % ('a', 'red', '1b'), SIGN % ('z', 'blue', '0b')), 'front_text', 'back_text'))
SAMPLES.update(same(('3b', '9b'), 'CollarColor', 'Color', 'FoodLevel'))
SAMPLES.update(same(('1b', '4b'), 'AttachFace', 'Dir', 'Facing', 'hit_direction'))
SAMPLES.update({
    # every entity
    'Passengers': ('[{id:"minecraft:chicken"}]', '[{id:"minecraft:bat"}]'), 'fall_distance': ('3.5d', '6.0d'), 'Fire': ('40s', '90s'),
    'Motion': ('[0.1d,0.2d,0.0d]', '[0.0d,0.3d,0.1d]'), 'Rotation': ('[90.0f,10.0f]', '[180.0f,20.0f]'),
    'Air': ('100', '200'), 'invulnerable_time': ('7', '13'), 'PortalCooldown': ('11', '22'), 'TicksFrozen': ('20', '50'),
    'data': ('{a:1}', '{b:{c:"x"}}'), 'Tags': ('["one","two"]', '["three"]'),
    # living things
    'AbsorptionAmount': ('2.0f', '4.0f'), 'Health': ('1.0f', '0.5f'), 'HurtTime': ('3s', '6s'), 'DeathTime': ('1s', '2s'),
    'attributes': ('[{id:"minecraft:movement_speed",base:0.4d}]',
                   '[{id:"minecraft:movement_speed",base:0.2d,modifiers:[{id:"a:b",amount:0.5d,operation:"add_value"}]},{id:"minecraft:max_health",base:30.0d}]'),
    'active_effects': ('[{id:"minecraft:speed",amplifier:1b,duration:600,show_particles:0b}]',
                       '[{id:"minecraft:strength",amplifier:2b,duration:-1,ambient:1b}]'),
    'equipment': ('{head:%s,mainhand:%s}' % (item('diamond_helmet'), NAMED), '{feet:%s,offhand:%s}' % (item('iron_boots'), item('shield'))),
    'drop_chances': ('{head:0.0f,mainhand:2.0f}', '{feet:1.0f,offhand:0.5f}'), 'home_radius': ('8', '16'),
    'DeathLootTable': ('"minecraft:entities/zombie"', '"minecraft:entities/cow"'),
    'leash': ('[I;0,64,0]', '[I;1,64,1]'), 'sleeping_pos': ('[I;0,64,0]', '[I;1,64,1]'),
    'Brain': ('{memories:{"minecraft:golem_detected_recently":{value:1b,ttl:50L}}}', '{memories:{}}'),
    'current_explosion_impact_pos': ('[1.0d,2.0d,3.0d]', '[4.0d,5.0d,6.0d]'),
    'locator_bar_icon': ('{style:"minecraft:default"}', '{style:"minecraft:bowtie",color:255}'),
    # animals
    'Age': ('-200', '-900'), 'age': ('-200', '-900'), 'ForcedAge': ('40', '80'), 'anger_end_time': ('100000L', '900000L'),
    'Items': (slotted(item('bread', 3), NAMED), slotted(item('oak_planks', 5))),
    'variant': ('"minecraft:%(variant_a)s"', '"minecraft:%(variant_b)s"'), 'sound_variant': ('"minecraft:%(sound_a)s"', '"minecraft:%(sound_b)s"'),
    'state': ('"rolling"', '"scared"'), 'LastPoseTick': ('-100L', '50L'), 'Trusted': ('[[I;1,2,3,4]]', '[[I;5,6,7,8]]'),
    'Fox.Type': ('"snow"', '"red"'), 'MushroomCow.Type': ('"brown"', '"red"'),
    'stew_effects': ('[{id:"minecraft:speed",duration:100}]', '[{id:"minecraft:blindness",duration:60}]'),
    'Horse.Variant': ('259', '516'), 'TropicalFish.Variant': ('65536', '917504'), 'Strength': ('2', '5'),
    'MainGene': ('"lazy"', '"playful"'), 'HiddenGene': ('"brown"', '"weak"'), 'RabbitType': ('1', '4'), 'type': ('"small"', '"large"'),
    'DespawnDelay': ('1000', '3000'),
    'item_based_steering': ('{boosting:1b,boost_time:3,boost_time_total:200}', '{boosting:0b,boost_time:0,boost_time_total:0}'),
    'boost_time_total': ('100', '200'), 'Inventory': ('[%s]' % item('bread', 3), '[%s]' % item('carrot', 2)),
    'weather_state': ('"exposed"', '"oxidized"'), 'next_weather_age': ('1000L', '9000L'),
    # monsters and golems
    'BatFlags': ('1b', '0b'), 'Fuse': ('20s', '40s'), 'ExplosionRadius': ('2b', '5b'), 'DragonPhase': ('3', '5'),
    'sitting_damage_received': ('3.0f', '9.0f'), 'ExplosionPower': ('2b', '5b'), 'Peek': ('30b', '100b'),
    'anger': ('{suspects:[{uuid:[I;1,2,3,4],anger:40}]}', '{suspects:[]}'),
    'VillagerData': ('{profession:"minecraft:librarian",level:3,type:"minecraft:desert"}', '{profession:"minecraft:butcher",level:2,type:"minecraft:snow"}'),
    'Offers': (OFFER % 1, OFFER % 4), 'Xp': ('30', '90'), 'Gossips': ('[{Type:"minor_negative",Value:25,Target:[I;1,2,3,4]}]', '[]'),
    # things
    'Duration': ('300', '900'), 'RadiusOnUse': ('0.5f', '1.5f'), 'RadiusPerTick': ('0.01f', '0.02f'), 'Radius': ('2.0f', '5.0f'),
    'potion_duration_scale': ('0.5f', '0.25f'), 'custom_particle': ('{type:"minecraft:flame"}', '{type:"minecraft:heart"}'),
    'potion_contents': ('{potion:"minecraft:healing"}', '{potion:"minecraft:poison",custom_color:255}'), 'DisabledSlots': ('1', '4144959'),
    'Pose': ('{Head:[10.0f,20.0f,30.0f],LeftArm:[1.0f,2.0f,3.0f]}', '{Body:[5.0f,6.0f,7.0f],RightLeg:[9.0f,8.0f,7.0f]}'),
    'block_pos': ('[I;0,64,0]', '[I;0,64,0]'), 'color': ('"red"', '"blue"'), 'billboard': ('"fixed"', '"center"'),
    'brightness': ('{sky:15,block:15}', '{sky:3,block:7}'), 'item': (NAMED, item('bread')), 'item_display': ('"head"', '"gui"'),
    'alignment': ('"left"', '"right"'), 'start_interpolation': ('0', '5'),
    'transformation': ('{translation:[1.0f,2.0f,3.0f],left_rotation:[0.0f,0.0f,0.0f,1.0f],scale:[2.0f,2.0f,2.0f],right_rotation:[0.0f,0.0f,0.0f,1.0f]}',
                       '{translation:[0.0f,0.5f,0.0f],left_rotation:[0.0f,1.0f,0.0f,0.0f],scale:[1.0f,3.0f,1.0f],right_rotation:[0.0f,0.0f,0.0f,1.0f]}'),
    'glow_color_override': ('255', '65280'), 'line_width': ('50', '300'), 'text_opacity': ('100b', '-100b'), 'background': ('255', '65280'),
    'Value': ('3s', '9s'), 'ExperienceOrb.Health': ('3s', '4s'), 'ExperienceOrb.Age': ('100s', '300s'), 'ItemEntity.Health': ('3s', '4s'),
    'ItemEntity.Age': ('100s', '300s'), 'PickupDelay': ('10s', '30s'), 'Item': (NAMED, item('bread', 3)), 'EyeOfEnder.Item': (item('ender_eye'), item('diamond')),
    'FallHurtAmount': ('3.0f', '9.0f'), 'TileEntityData': ('{CustomName:"Chest"}', '{CustomName:"Box"}'), 'LifeTime': ('20', '30'),
    'FireworksItem': (item('firework_rocket', 1, ',components:{"minecraft:fireworks":{flight_duration:2b}}'), item('firework_rocket')),
    'can_break': ('[{blocks:"minecraft:stone"}]', '[]'), 'acceleration_power': ('0.2d', '0.3d'), 'life': ('100s', '300s'), 'shake': ('3b', '5b'),
    'damage': ('3.0d', '6.0d'), 'PierceLevel': ('1b', '3b'), 'pickup': ('1b', '2b'),
    'SoundEvent': ('"minecraft:item.trident.hit"', '"minecraft:item.crossbow.hit"'), 'weapon': (item('bow'), item('crossbow')),
    'attack': ('{player:[I;1,2,3,4],timestamp:5L}', '{player:[I;5,6,7,8],timestamp:9L}'),
    'interaction': ('{player:[I;1,2,3,4],timestamp:5L}', '{player:[I;5,6,7,8],timestamp:9L}'),
    'ItemRotation': ('1b', '3b'), 'ItemDropChance': ('0.5f', '0.25f'), 'facing': ('1b', '2b'), 'MinecartFurnace.Fuel': ('100s', '300s'),
    'PrimedTnt.fuse': ('10s', '30s'), 'explosion_power': ('2.0f', '8.0f'), 'explosion_speed_factor': ('2.0f', '3.0f'),
    'spawn_item_after_ticks': ('1000L', '3000L'), 'profile': ('"Steve"', '{name:"Alex",id:[I;1,2,3,4]}'),
    'hidden_layers': ('["cape"]', '["hat","jacket"]'), 'main_hand': ('"left"', '"right"'), 'pose': ('"crouching"', '"swimming"'),
    'LootTable': ('"minecraft:chests/simple_dungeon"', '"minecraft:chests/desert_pyramid"'),
    'Delay': ('50s', '90s'), 'MinSpawnDelay': ('100', '150'), 'MaxSpawnDelay': ('300', '900'), 'SpawnCount': ('2', '6'),
    'RequiredPlayerRange': ('8', '32'), 'SpawnRange': ('2', '8'),
    'SpawnData': ('{entity:{id:"minecraft:zombie",IsBaby:1b}}',
                  '{entity:{id:"minecraft:spider"},custom_spawn_rules:{block_light_limit:[I;0,15],sky_light_limit:[I;0,15]}}'),
    'SpawnPotentials': ('[{weight:3,data:{entity:{id:"minecraft:zombie"}}},{weight:1,data:{entity:{id:"minecraft:spider"}}}]',
                        '[{weight:1,data:{entity:{id:"minecraft:skeleton"}}}]'),
    'Command': ('"say hi"', '"time set day"'), 'LastExecution': ('10L', '30L'),
    # block entities
    'components': ('{"minecraft:custom_data":{a:1}}', '{"minecraft:custom_data":{b:2}}'),
    'lock': ('{components:{"minecraft:custom_name":"Key"}}', '{items:"minecraft:stick"}'),
    'cooking_time_spent': ('30', '90'), 'lit_time_remaining': ('300', '900'), 'lit_total_time': ('1600', '800'), 'speed_multiplier': ('2.0f', '3.0f'),
    'RecipesUsed': ('{"minecraft:iron_ingot_from_smelting_iron_ore":3}', '{}'), 'total_brew_time': ('200', '600'),
    'BrewingStandBlockEntity.Fuel': ('5', '15'), 'CookingTimes': ('[I;10,20,0,0]', '[I;0,0,30,40]'), 'CookingTotalTimes': ('[I;600,600,0,0]', '[I;0,0,300,300]'),
    'CampfireBlockEntity.Items': (slotted(item('potato')), slotted(item('beef'), item('chicken'))),
    'ChiseledBookShelfBlockEntity.Items': (slotted(item('book')), slotted(item('book'), item('enchanted_book'))),
    'BrewingStandBlockEntity.Items': (slotted(item('potion', 1, ',components:{"minecraft:potion_contents":{potion:"minecraft:healing"}}')), slotted(item('glass_bottle'))),
    'crafting_ticks_remaining': ('3', '6'), 'disabled_slots': ('[I;1,3]', '[I;8]'), 'triggered': ('1', '0'), 'TransferCooldown': ('3', '7'),
    'sherds': ('["minecraft:angler_pottery_sherd","minecraft:brick","minecraft:brick","minecraft:brick"]',
               '["minecraft:brick","minecraft:arms_up_pottery_sherd","minecraft:brick","minecraft:brick"]'),
    'final_state': ('"minecraft:stone"', '"minecraft:oak_stairs[facing=east]"'), 'joint': ('"aligned"', '"rollable"'),
    'RecordItem': (item('music_disc_cat'), item('music_disc_13')), 'ticks_since_song_started': ('10L', '30L'),
    'Book': (item('written_book', 1, ',components:{"minecraft:written_book_content":{title:"T",author:"A",pages:["p1","p2","p3","p4","p5"]}}'),
             item('writable_book', 1, ',components:{"minecraft:writable_book_content":{pages:["p1","p2","p3","p4"]}}')),
    'progress': ('0.5f', '1.0f'), 'cursors': ('[{pos:[I;1,64,2],charge:5}]', '[]'),
    'note_block_sound': ('"minecraft:entity.creeper.primed"', '"minecraft:entity.cow.ambient"'),
    'patterns': ('[{pattern:"minecraft:creeper",color:"red"},{pattern:"minecraft:border",color:"light_gray"}]', '[{pattern:"minecraft:stripe_top",color:"blue"}]'),
    'author': ('"Ann"', '"Bob"'), 'metadata': ('"m1"', '"m2"'), 'posY': ('2', '5'), 'rotation': ('"CLOCKWISE_90"', '"CLOCKWISE_180"'),
    'mirror': ('"LEFT_RIGHT"', '"FRONT_BACK"'), 'StructureBlockEntity.mode': ('"LOAD"', '"CORNER"'), 'integrity': ('0.5f', '0.25f'),
    'mode': ('"log"', '"accept"'), 'message': ('"m1"', '"m2"'),
    'TestInstanceBlockEntity.data': ('{test:"bcst:one",size:[I;1,1,1],rotation:"none",ignore_entities:0b,status:"cleared"}',
                                     '{test:"bcst:two",size:[I;1,2,1],rotation:"180",ignore_entities:1b,status:"running"}'),
    'errors': ('[{pos:[I;1,64,2],text:"y"}]', '[{pos:[I;1,64,2],text:"x"}]'),
    'bees': ('[{entity_data:{id:"minecraft:bee",HasNectar:1b},ticks_in_hive:100,min_ticks_in_hive:2400}]',
             '[{entity_data:{id:"minecraft:bee"},ticks_in_hive:5,min_ticks_in_hive:600}]'),
    'server_data': ('{rewarded_players:[[I;1,2,3,4]],state_updating_resumes_at:5L}', '{rewarded_players:[[I;5,6,7,8]]}'),
    'config': ('{loot_table:"minecraft:chests/trial_chambers/reward",key_item:{id:"minecraft:trial_key",count:1}}',
               '{loot_table:"minecraft:chests/trial_chambers/reward_ominous",key_item:{id:"minecraft:ominous_trial_key",count:1},activation_range:6.0d,deactivation_range:8.0d}'),
    'shared_data': ('{display_item:{id:"minecraft:emerald",count:1}}', '{display_item:{id:"minecraft:bread",count:1}}'),
    'normal_config': ('{spawn_range:3,total_mobs:4.0f,simultaneous_mobs:2.0f,ticks_between_spawn:30,spawn_potentials:[{weight:1,data:{entity:{id:"minecraft:zombie"}}}]}',
                      '{spawn_range:6,spawn_potentials:[{weight:1,data:{entity:{id:"minecraft:spider"}}}]}'),
    'ominous_config': ('{spawn_range:3,total_mobs:4.0f}', '{spawn_range:6}'), 'required_player_range': ('8', '20'), 'target_cooldown_length': ('1000', '3000'),
    'primary_effect': ('"minecraft:speed"', '"minecraft:haste"'), 'secondary_effect': ('"minecraft:regeneration"', '"minecraft:speed"'),
})

# entity type -> two of its variants, two of its sound variants
VARIANTS = {'painting': ('kebab', 'skeleton'), 'cat': ('tabby', 'siamese'), 'frog': ('temperate', 'cold'), 'zombie_nautilus': ('temperate', 'warm'),
            'wolf': ('ashen', 'black'), 'pig': ('cold', 'warm'), 'cow': ('cold', 'warm'), 'chicken': ('cold', 'warm')}
SOUNDS = {'cat': ('classic', 'royal'), 'wolf': ('angry', 'big'), 'pig': ('classic', 'big'), 'cow': ('classic', 'moody'), 'chicken': ('classic', 'picky')}

# field -> what else it needs to mean anything: a loot table for its seed, a mob for a spawner's delay. <class>.<field>
# wins over <field> here too. Added to the data of both values.
WITH = {}
WITH.update(same('LootTable:"minecraft:chests/simple_dungeon"', 'LootTableSeed'))
WITH.update(same('DeathLootTable:"minecraft:entities/zombie"', 'DeathLootTableSeed'))
WITH.update(same('SpawnData:{entity:{id:"minecraft:zombie"}}', 'Delay', 'MinSpawnDelay', 'MaxSpawnDelay', 'SpawnCount', 'MaxNearbyEntities',
                 'RequiredPlayerRange', 'SpawnRange'))
WITH.update({
    'Page': 'Book:' + SAMPLES['Book'][0], 'ItemRotation': 'Item:' + item('bread'), 'ItemDropChance': 'Item:' + item('bread'),
    'DisplayOffset': 'DisplayState:' + STONE, 'ConversionPlayer': 'ConversionTime:200', 'home_pos': 'home_radius:8', 'home_radius': 'home_pos:[I;1,64,2]',
    'FallHurtAmount': 'HurtEntities:1b', 'FallHurtMax': 'HurtEntities:1b', 'Temper': 'Tame:0b',
    'anger_end_time': 'angry_at:' + U, 'AngerTime': 'angry_at:' + U, 'angry_at': 'anger_end_time:30000L',
    'ZombieVillager.Xp': 'ConversionTime:-1', 'ZombieVillager.Gossips': 'ConversionTime:-1', 'ZombieVillager.Offers': 'ConversionTime:-1',
    'AbstractChestedHorse.Items': 'ChestedHorse:1b', 'AbstractChestedHorse.ChestedHorse': '', 'Llama.Items': 'ChestedHorse:1b',
})
SAMPLES.update({'anger_end_time': ('20000L', '30000L'), 'ThrownTrident.item': (item('trident'), item('trident', 1, ',components:{"minecraft:damage":9}'))})
SAMPLES.update({'AbstractThrownPotion.Item': (item('splash_potion', 1, ',components:{"minecraft:potion_contents":{potion:"minecraft:swiftness"}}'),
                                              item('lingering_potion', 1, ',components:{"minecraft:potion_contents":{potion:"minecraft:poison"}}'))})
SAMPLES['ThrownSplashPotion.Item'] = SAMPLES['ThrownLingeringPotion.Item'] = SAMPLES['AbstractThrownPotion.Item']
WITH['acceleration_power'] = 'Motion:[0.0d,0.1d,0.0d]'
