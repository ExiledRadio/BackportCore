# runs 20 times a second: keep it short

# anyone may type  /trigger myf.kit
scoreboard players enable @a myf.kit
execute as @a[scores={myf.kit=1..}] run function myfunctions:kit

# every 10th jump gives a short boost
execute as @a[scores={myf.jumps=10..}] at @s run function myfunctions:boost
