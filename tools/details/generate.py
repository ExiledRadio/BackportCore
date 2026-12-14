#!/usr/bin/env python3
"""generate.py - what the "details" self-test (selftest/details) checks: every block state property and every block
entity and entity field today's game reads.

    python tools/details/generate.py <reports folder> <decompiled source root>

The reports are the server jar's data generator's (tools/catalog/build.py keeps them in its cache); the source is that
jar's net/minecraft/world/{entity,level/block} packages, decompiled. Fields are the string names each class hands to
ValueInput: its own, its parents' and its interfaces'. samples.py holds two values for each; a field with none stops
the tool, so a new version's fields cannot go unseen.

Writes src/selftest/resources/assets/backportcore_selftest/details/: states.tsv (block, default state, properties) and
fields.tsv (entity or block_entity, type, block, field, the class that reads it, two values).
"""
import json
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from samples import SAMPLES, SOUNDS, VARIANTS, WITH  # noqa: E402

OUT = os.path.join(HERE, '..', '..', 'src', 'selftest', 'resources', 'assets', 'backportcore_selftest', 'details')

READS = ('read|getBooleanOr|getByteOr|getShortOr|getShort|getIntOr|getInt|getLongOr|getLong|getFloatOr|getDoubleOr|getString|'
         'getStringOr|getIntArray|child|childOrEmpty|childrenList|childrenListOrEmpty|list|listOrEmpty')
PATTERN = re.compile(r'\b\w+\s*\.(?:<[^;()]*?>)?(' + READS + r')\(\s*("[^"]+"|[A-Z_]{3,})'
                     r'|(\w+\.\w+)\(\s*\w*[iI]nput\w*,\s*("[^"]+"|[A-Z_]{3,})|(readVariant)\(')

# Read by a helper class the holder calls, not by a parent: holder class -> helper classes.
HELPERS = {'Mob': ['Leashable'], 'SpawnerBlockEntity': ['BaseSpawner'], 'MinecartSpawner': ['BaseSpawner'],
           'BaseContainerBlockEntity': ['LockCode'], 'BeaconBlockEntity': ['LockCode'],
           'RandomizableContainerBlockEntity': ['ContainerEntity', 'ContainerHelper'], 'ShulkerBoxBlockEntity': ['ContainerHelper'],
           'AbstractFurnaceBlockEntity': ['ContainerHelper'], 'BrewingStandBlockEntity': ['ContainerHelper'],
           'CampfireBlockEntity': ['ContainerHelper'], 'ChiseledBookShelfBlockEntity': ['ContainerHelper'],
           'ShelfBlockEntity': ['ContainerHelper'], 'AbstractMinecartContainer': ['ContainerEntity', 'ContainerHelper'],
           'AbstractChestBoat': ['ContainerEntity', 'ContainerHelper'], 'SculkCatalystBlockEntity': ['SculkSpreader'],
           'CommandBlockEntity': ['BaseCommandBlock'], 'MinecartCommandBlock': ['BaseCommandBlock'], 'AbstractBoat': ['Leashable'],
           'DecoratedPotBlockEntity': ['ContainerEntity']}
# Read at another level than the holder's own data (or where it stands, which a structure decides).
NOT_FIELDS = {('BaseSpawner', 'id'), ('BaseSpawner', 'Pos'), ('BlockEntity', 'x'), ('BlockEntity', 'y'), ('BlockEntity', 'z'),
              ('BlockEntity', 'id'), ('Entity', 'Pos'), ('Entity', 'UUID'), ('Entity', 'Team'), ('ItemBasedSteering', 'boosting'),
              ('ItemBasedSteering', 'boost_time'), ('ItemBasedSteering', 'boost_time_total'), ('BeehiveBlockEntity', 'HasNectar')}
# Read through a MapCodec or a name held elsewhere: class -> fields.
EXTRA = {'TrialSpawnerBlockEntity': ['normal_config', 'ominous_config', 'required_player_range', 'target_cooldown_length'],
         'BaseCommandBlock': ['Command', 'SuccessCount', 'TrackOutput', 'UpdateLastExecution', 'CustomName', 'LastOutput', 'LastExecution'],
         'BeaconBlockEntity': ['primary_effect', 'secondary_effect', 'CustomName'], 'Leashable': ['leash'], 'LockCode': ['lock'],
         'BaseContainerBlockEntity': ['CustomName'], 'BannerBlockEntity': ['CustomName'], 'EnchantingTableBlockEntity': ['CustomName'],
         'SkullBlockEntity': ['custom_name'], 'Zombie': ['InWaterTime', 'DrownedConversionTime'], 'Skeleton': ['StrayConversionTime']}
SAMPLES['custom_name'] = SAMPLES['CustomName']
# Display's three kinds are one file: the fields only one of them has.
DISPLAY = {'text_display': ['line_width', 'text_opacity', 'background', 'alignment', 'text', 'default_background', 'see_through', 'shadow'],
           'block_display': ['block_state'], 'item_display': ['item', 'item_display']}
SKIP = ('minecraft:player', 'minecraft:fishing_bobber', 'minecraft:lightning_bolt')


def classes(root):
    """name -> (its file's source, its parents and interfaces)"""
    out = {}
    head = re.compile(r'(?:class|interface|record) (\w+)((?:[^{"]|\{(?=[^}]*\}\s*\())*?)\{')
    for d, _, files in os.walk(root):
        for f in files:
            if not f.endswith('.java'):
                continue
            s = open(os.path.join(d, f), encoding='utf-8').read()
            for m in head.finditer(s):
                name, rest = m.group(1), m.group(2)
                while True:  # generics, innermost first
                    flat = re.sub(r'<[^<>]*>', '', rest)
                    if flat == rest:
                        break
                    rest = flat
                parents = []
                for part in re.split(r'\b(?:extends|implements)\b', rest)[1:]:
                    parents += [p.strip().split('.')[-1] for p in part.split(',') if p.strip()]
                top = name == f[:-5]
                if top or name not in out:
                    out[name] = (s if top else '', parents)
    return out


def own_fields(name, source):
    out = []
    for m in PATTERN.finditer(source):
        key = '"variant"' if m.group(5) else m.group(4) or m.group(2)
        if not key.startswith('"'):
            c = re.search(r'String ' + key + r' = "([^"]+)"', source)
            if not c:
                continue
            key = c.group(1)
        key = key.strip('"')
        if re.match(r'^\w+$', key) and key not in out:
            out.append(key)
    return [k for k in out + [f for f in EXTRA.get(name, []) if f not in out] if (name, k) not in NOT_FIELDS]


def fields(name, all_classes, seen):
    out = []
    if name in seen or name not in all_classes and name not in EXTRA or name == 'VariantUtils':
        return out
    seen.add(name)
    source, parents = all_classes.get(name, ('', []))
    for key in own_fields(name, source):
        out.append((name, key))
    for p in parents + HELPERS.get(name, []):
        for e in fields(p, all_classes, seen):
            if e[1] not in [x[1] for x in out]:
                out.append(e)
    return out


def typed(t, cls, all_classes, missing):
    path = t.split(':')[1]
    out = []
    for owner, key in fields(cls, all_classes, set()) + [('Display', k) for k in DISPLAY.get(path, []) if path == 'text_display']:
        if owner == 'Display' and any(key in v for v in DISPLAY.values()) and key not in DISPLAY.get(path, []):
            continue
        if key in [x[0] for x in out]:
            continue
        pair = SAMPLES.get('%s.%s' % (cls, key)) or SAMPLES.get('%s.%s' % (owner, key)) or SAMPLES.get(key)
        if pair is None:
            missing.append('%s.%s (%s)' % (owner, key, t))
            continue
        if '%(' in pair[0]:
            v, s = VARIANTS.get(path, ('', '')), SOUNDS.get(path, ('', ''))
            pair = tuple(p % {'variant_a': v[0], 'variant_b': v[1], 'sound_a': s[0], 'sound_b': s[1]} for p in pair)
            if pair[0] == '"minecraft:"':
                missing.append('no %s for %s' % (key, t))
                continue
        with_ = WITH.get('%s.%s' % (cls, key), WITH.get('%s.%s' % (owner, key), WITH.get(key, '')))
        out.append((key, owner, pair[0], pair[1], with_ or '-'))
    return out


def main():
    reports, root = sys.argv[1], sys.argv[2]
    blocks = json.load(open(os.path.join(reports, 'blocks.json'), encoding='utf-8'))
    regs = json.load(open(os.path.join(reports, 'registries.json'), encoding='utf-8'))
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, 'states.tsv'), 'w', encoding='utf-8', newline='\n') as f:
        f.write('# block\tdefault\tproperties (generated by tools/details/generate.py)\n')
        for b in sorted(blocks):
            default = next(s for s in blocks[b]['states'] if s.get('default')).get('properties', {})
            f.write('%s\t%s\t%s\n' % (b, ','.join('%s=%s' % e for e in sorted(default.items())) or '-',
                                      ';'.join('%s=%s' % (k, '|'.join(v)) for k, v in sorted(blocks[b].get('properties', {}).items())) or '-'))

    all_classes = classes(root)
    missing, rows = [], []
    types = {}
    for m in re.finditer(r'EntityType<([\w.]+)> (\w+) = register\(', all_classes['EntityTypes'][0]):
        types['minecraft:' + m.group(2).lower()] = m.group(1).split('.')[-1]
    for t in sorted(regs['minecraft:entity_type']['entries']):
        if t not in SKIP:
            rows += [('entity', t, '-') + e for e in typed(t, types[t], all_classes, missing)]
    for m in re.finditer(r'BlockEntityType<([\w.]+)> (\w+) = register\((.*?)\);', all_classes['BlockEntityTypes'][0], re.S):
        t = 'minecraft:' + m.group(2).lower()
        names = [n for n in ('minecraft:' + x.lower() for x in re.findall(r'\bBlocks\.([A-Z_]+)\b', m.group(3))) if n in blocks]
        if not names:
            names = [b for b in ('minecraft:red_' + t[10:], t) if b in blocks]
        if t == 'minecraft:skull':
            names = ['minecraft:player_head']  # the only one with an owner
        if not names:
            missing.append('no block for ' + t)
        # Both ends of the type's blocks: the first is usually 1.12.2's, the last a backport's.
        for b in dict.fromkeys(names[:1] + names[-1:]):
            rows += [('block_entity', t, b) + e for e in typed(t, m.group(1), all_classes, missing)]
    if missing:
        sys.exit('\n'.join(sorted(set(missing))))
    with open(os.path.join(OUT, 'fields.tsv'), 'w', encoding='utf-8', newline='\n') as f:
        f.write('# kind\ttype\tblock\tfield\tread by\tone value\tanother\twith (generated by tools/details/generate.py)\n')
        for r in rows:
            f.write('\t'.join(r) + '\n')
    print(len(blocks), 'blocks,', len(rows), 'field rows,', len({(r[0], r[1]) for r in rows}), 'types')


if __name__ == '__main__':
    main()
