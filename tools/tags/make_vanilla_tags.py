"""Builds src/main/resources/data/minecraft/tags/{block,item,entity_type,fluid}/: today's vanilla tags with 1.12.2's
ids, for Backport Core's tags (tag/Tags).

Every tag of today's jar is mapped entry by entry:

- Blocks through the Flattening table (assets/backportcore/structure/flattening.txt, read backwards): today's
  oak_log is 1.12.2's log with variant=oak, written `minecraft:log[variant=oak]`. A tag that covers every
  metadata of a 1.12.2 block names the block alone (`minecraft:wool`).
- Items through item_names.txt (today's name to 1.12.2's id and metadata): `minecraft:wool@14`. An item 1.12.2 has
  under today's name with no metadata variants is named alone, any metadata (tools keep their damage).
- Entity types through the renames since 1.12.2 (zombie_pigman is zombified_piglin) and 1.12.2's EntityList.
- Fluids: water and lava.

A block or item 1.12.2 lacks that a backport adds (assets/backportcore/supplied/blocks.txt names its owner) goes
in as two optional entries, the owner's block and Core's supplied copy. Anything else 1.12.2 lacks is left out, and
so is a tag that ends up empty (with every reference to it).

Usage (python -I; Windows paths):

    python -I tools/tags/make_vanilla_tags.py <26.x client or server jar> <forgeSrc-1.12.2-...-sources.jar> .
"""
import itertools
import json
import os
import re
import shutil
import sys
import zipfile

REGISTRIES = ['block', 'item', 'entity_type', 'fluid']

# 1.13.2's block names (the Flattening table's left column) that changed since.
BLOCK_RENAMES = {
    'grass_path': 'dirt_path',      # 1.17
    'grass': 'short_grass',         # 1.20.3
    'sign': 'oak_sign',             # 1.14
    'wall_sign': 'oak_wall_sign',   # 1.14
    'stone_slab': 'smooth_stone_slab',  # 1.14
}

# Today's entity names to 1.12.2's.
ENTITY_RENAMES = {
    'zombified_piglin': 'zombie_pigman', 'snow_golem': 'snowman', 'iron_golem': 'villager_golem',
    'evoker': 'evocation_illager', 'vindicator': 'vindication_illager', 'illusioner': 'illusion_illager',
    'end_crystal': 'ender_crystal', 'command_block_minecart': 'commandblock_minecart',
    'firework_rocket': 'fireworks_rocket', 'experience_orb': 'xp_orb', 'experience_bottle': 'xp_bottle',
    'eye_of_ender': 'eye_of_ender_signal', 'evoker_fangs': 'evocation_fangs', 'splash_potion': 'potion',
    'lingering_potion': 'potion', 'oak_boat': 'boat', 'spruce_boat': 'boat', 'birch_boat': 'boat',
    'jungle_boat': 'boat', 'acacia_boat': 'boat', 'dark_oak_boat': 'boat',
}

FLUIDS = {'water': 'water', 'flowing_water': 'water', 'lava': 'lava', 'flowing_lava': 'lava'}


def parse_state(s):
    """`minecraft:log[axis=y,variant=oak]` -> ('log', {'axis': 'y', 'variant': 'oak'})"""
    m = re.match(r'minecraft:([a-z0-9_]+)(?:\[(.*)\])?$', s)
    props = {}
    if m.group(2):
        for kv in m.group(2).split(','):
            k, v = kv.split('=')
            props[k] = v
    return m.group(1), props


def load_flattening(path):
    """today's block -> list of 1.12.2 canonical states; 1.12.2 block -> every canonical state."""
    modern = {}
    universe = {}
    with open(path, encoding='utf-8') as f:
        for line in f:
            if line.startswith('#') or not line.strip():
                continue
            cols = line.rstrip('\r\n').split('\t')
            if len(cols) < 2 or not cols[0].startswith('minecraft:'):
                continue  # a 1.13 state no 1.12.2 metadata became; skulls (%%FILTER_ME%%, set by their tile)
            name = parse_state(cols[0])[0]
            name = BLOCK_RENAMES.get(name, name)
            legacy, props = parse_state(cols[1])
            if legacy == 'double_plant' and props.get('half') == 'upper':
                # 1.12.2 keeps the variant in the lower half's metadata only: the upper half's (8-11) reads as a
                # sunflower whatever it is, so no entry can name it. Tags have the lower half of each tall plant.
                continue
            state = (legacy, tuple(sorted(props.items())))
            modern.setdefault(name, []).append(state)
            universe.setdefault(legacy, [])
            if state not in universe[legacy]:
                universe[legacy].append(state)
    return modern, universe


def load_item_names(path):
    out = {}
    subtyped = set()
    with open(path, encoding='utf-8') as f:
        for line in f:
            if line.startswith('#') or not line.strip():
                continue
            today, legacy, meta = line.split()
            out[today] = (legacy, int(meta))
            subtyped.add(legacy)
    return out, subtyped


def load_supplied(path):
    out = {}
    with open(path, encoding='utf-8') as f:
        for line in f:
            if line.startswith('#') or not line.strip():
                continue
            c = line.rstrip('\n').split('\t')
            owner = None if c[13] == '-' else c[13]
            out[c[0]] = (owner, c[14])
    return out


def legacy_items_and_entities(src_jar):
    z = zipfile.ZipFile(src_jar)
    item_java = z.read('net/minecraft/item/Item.java').decode('utf-8')
    blocks_java = z.read('net/minecraft/init/Blocks.java').decode('utf-8')
    entity_java = z.read('net/minecraft/entity/EntityList.java').decode('utf-8')
    fields = dict(re.findall(r'([A-Z0-9_]+) = (?:\([A-Za-z]+\))?getRegisteredBlock\("([a-z0-9_]+)"\)', blocks_java))
    items = set(re.findall(r'registerItem\(\d+, "([a-z0-9_]+)"', item_java))
    for field in re.findall(r'registerItemBlock\(Blocks\.([A-Z0-9_]+)', item_java):
        items.add(fields[field])
    items.discard('air')
    entities = set(re.findall(r'register\(\d+, "([a-z0-9_]+)"', entity_java))
    return items, entities


def cover(states, universe):
    """The fewest entries naming exactly these canonical states of one 1.12.2 block."""
    legacy = states[0][0]
    every = universe[legacy]
    keys = sorted({k for s in every for k, _ in s[1]})
    wanted = set(states)
    for size in range(len(keys) + 1):
        for subset in itertools.combinations(keys, size):
            proj = {tuple((k, v) for k, v in s[1] if k in subset) for s in wanted}
            covered = {s for s in every if tuple((k, v) for k, v in s[1] if k in subset) in proj}
            if covered == wanted:
                if legacy == 'double_plant' and subset:
                    # Name the lower half, or [variant=sunflower] would match every upper half too.
                    proj = {tuple(sorted(p + (('half', 'lower'),))) for p in proj}
                out = []
                for p in sorted(proj):
                    out.append('minecraft:' + legacy + ('[' + ','.join('%s=%s' % kv for kv in p) + ']' if p else ''))
                return out
    raise AssertionError(states)


def compress_items(values, item_metas):
    """`minecraft:wool@0` ... `@15` (every metadata 1.12.2 has) as `minecraft:wool`."""
    listed = {}
    for v in values:
        if isinstance(v, str) and '@' in v:
            name, meta = v.split('@')
            listed.setdefault(name, set()).add(int(meta))
    whole = {n for n, metas in listed.items() if metas >= item_metas.get(n[len('minecraft:'):], {None})}
    out = []
    for v in values:
        if isinstance(v, str) and '@' in v and v.split('@')[0] in whole:
            v = v.split('@')[0]
        if v not in out:
            out.append(v)
    return out


def family(name, supplied):
    if name not in supplied:
        return []
    owner, owner_name = supplied[name]
    out = []
    if owner:
        out.append({'id': '%s:%s' % (owner, owner_name), 'required': False})
    out.append({'id': 'backportcore:' + name, 'required': False})
    return out


def main(jar, src_jar, repo):
    res = os.path.join(repo, 'src', 'main', 'resources')
    modern_blocks, universe = load_flattening(os.path.join(res, 'assets', 'backportcore', 'structure', 'flattening.txt'))
    item_names, subtyped = load_item_names(os.path.join(res, 'assets', 'backportcore', 'structure', 'item_names.txt'))
    supplied = load_supplied(os.path.join(res, 'assets', 'backportcore', 'supplied', 'blocks.txt'))
    legacy_items, legacy_entities = legacy_items_and_entities(src_jar)
    item_metas = {}
    for legacy, meta in item_names.values():
        item_metas.setdefault(legacy, set()).add(meta)

    z = zipfile.ZipFile(jar)
    raw = {r: {} for r in REGISTRIES}
    for n in z.namelist():
        m = re.match(r'data/minecraft/tags/(%s)/(.+)\.json$' % '|'.join(REGISTRIES), n)
        if m:
            raw[m.group(1)][m.group(2)] = json.loads(z.read(n).decode('utf-8'))

    def map_block(name):
        states = modern_blocks.get(name)
        if not states:
            return family(name, supplied)
        return [{'state': s} for s in states]

    def map_item(name):
        if name in item_names and item_names[name][0] in legacy_items:  # not 1.13 snapshots' *_bark
            legacy, meta = item_names[name]
            return ['minecraft:%s@%d' % (legacy, meta)]
        if name in legacy_items:
            return ['minecraft:%s@0' % name if name in subtyped else 'minecraft:' + name]
        return family(name, supplied)

    def map_entity(name):
        legacy = ENTITY_RENAMES.get(name, name)
        return ['minecraft:' + legacy] if legacy in legacy_entities else []

    def map_fluid(name):
        return ['minecraft:' + FLUIDS[name]] if name in FLUIDS else []

    mappers = {'block': map_block, 'item': map_item, 'entity_type': map_entity, 'fluid': map_fluid}
    written = 0
    for reg in REGISTRIES:
        tags = raw[reg]
        # First pass: each tag's own mapped entries and references.
        own = {}
        refs = {}
        for path, data in tags.items():
            entries = []
            r = []
            for v in data.get('values', []):
                vid = v['id'] if isinstance(v, dict) else v
                optional = isinstance(v, dict) and not v.get('required', True)
                if vid.startswith('#'):
                    ns, p = vid[1:].split(':')
                    if ns == 'minecraft':
                        r.append(p)
                    continue
                ns, p = vid.split(':')
                if ns != 'minecraft':
                    continue
                for e in mappers[reg](p):
                    if isinstance(e, dict) and 'state' in e:
                        entries.append(e)
                    elif isinstance(e, dict):
                        entries.append(e)
                    else:
                        entries.append({'id': e, 'required': False} if optional else e)
            own[path] = entries
            refs[path] = r
        # A tag is kept if it has entries of its own or references a kept tag.
        kept = {p for p in own if own[p]}
        changed = True
        while changed:
            changed = False
            for p in own:
                if p not in kept and any(x in kept for x in refs[p]):
                    kept.add(p)
                    changed = True
        out_dir = os.path.join(res, 'data', 'minecraft', 'tags', reg)
        if os.path.isdir(out_dir):
            shutil.rmtree(out_dir)
        for p in sorted(kept):
            values = ['#minecraft:' + x for x in refs[p] if x in kept]
            states = [e['state'] for e in own[p] if isinstance(e, dict) and 'state' in e]
            by_block = {}
            for s in states:
                by_block.setdefault(s[0], set()).add(s)
            for legacy in sorted(by_block):
                values.extend(cover(sorted(by_block[legacy]), universe))
            seen = set()
            for e in own[p]:
                if isinstance(e, dict) and 'state' in e:
                    continue
                key = json.dumps(e, sort_keys=True)
                if key not in seen:
                    seen.add(key)
                    values.append(e)
            if reg == 'item':
                values = compress_items(values, item_metas)
            # Duplicates (two of today's blocks that were one 1.12.2 block) once.
            uniq = []
            for v in values:
                if v not in uniq:
                    uniq.append(v)
            data = {'values': uniq}
            if tags[p].get('replace'):
                data['replace'] = True
            f = os.path.join(out_dir, p.replace('/', os.sep) + '.json')
            os.makedirs(os.path.dirname(f), exist_ok=True)
            with open(f, 'w', encoding='utf-8', newline='\n') as fh:
                json.dump(data, fh, indent=2)
                fh.write('\n')
            written += 1
        print('%s: %d of %d tags' % (reg, len(kept), len(tags)))
    print('%d files written' % written)


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2], sys.argv[3])
