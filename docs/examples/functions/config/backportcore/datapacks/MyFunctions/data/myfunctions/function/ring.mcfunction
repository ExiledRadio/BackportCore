# a macro: every $(name) is filled in by the caller
# /function myfunctions:ring {block:"minecraft:gold_block",mob:"minecraft:pig"}
$setblock ~3 ~ ~ $(block)
$setblock ~-3 ~ ~ $(block)
$setblock ~ ~ ~3 $(block)
$setblock ~ ~ ~-3 $(block)
$summon $(mob) ~ ~1 ~
