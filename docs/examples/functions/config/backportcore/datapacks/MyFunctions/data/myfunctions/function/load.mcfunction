# runs once when the world opens and after /reload
scoreboard objectives add myf.deaths deathCount "Deaths"
scoreboard objectives add myf.jumps minecraft.custom:minecraft.jump
scoreboard objectives add myf.kit trigger
tellraw @a {"text":"My Functions loaded","color":"green"}
