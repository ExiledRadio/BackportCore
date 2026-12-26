# the starter kit, once per player
scoreboard players set @s myf.kit 0
execute if entity @s[tag=myf.had_kit] run return run tellraw @s {"text":"You already had your kit.","color":"red"}
tag @s add myf.had_kit
give @s minecraft:iron_pickaxe[custom_name={"text":"Starter Pick","color":"yellow"},enchantments={"minecraft:efficiency":1}]
give @s minecraft:bread 8
tellraw @s {"text":"Have fun!","color":"yellow"}
