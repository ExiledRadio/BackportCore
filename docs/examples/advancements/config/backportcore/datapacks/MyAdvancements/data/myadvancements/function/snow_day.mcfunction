# runs as the player who earned the advancement
playsound minecraft:entity.player.levelup player @s ~ ~ ~ 1 0.6
tellraw @s {"text":"Take this hot drink!","color":"gold"}
give @s minecraft:rabbit_stew 1
