"""Vanilla's newest block states and block models, for the blocks 1.12.2 had (client.modernpacks.ModernBlockModels).

A modern pack that draws a block its own way ships that block's block state, or some of the models it uses, and
leans on vanilla's for the rest (parents such as block/cube_all, the block state of a block whose model it only
retextures). This copies, from the newest jar, every block state of a block the Flattening table knows (today's
names) and every model those reach, parents included, as they are:

    src/main/resources/assets/backportcore/modernpacks/vanilla/blockstates/<block>.json
    src/main/resources/assets/backportcore/modernpacks/vanilla/models/<path>.json

the item model definitions (1.21.4's items/) of the items 1.12.2 had, with the models they reach
(client.modernpacks.ModernItemModels):

    src/main/resources/assets/backportcore/modernpacks/vanilla/items/<item>.json

and the font's providers (client.modernpacks.ModernFonts).

    python -I tools/textures/pack_models.py

The output folder is emptied first, so run more_items.py afterwards.
"""
import json
import os
import shutil
import sys
import zipfile

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
from minecraft_files import jar  # noqa: E402

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
NEWEST = '26.3'
JAR112 = os.path.expanduser('~/.gradle/caches/minecraft/net/minecraft/minecraft/1.12.2/minecraft-1.12.2.jar')
STRUCTURE = os.path.join(REPO, 'src', 'main', 'resources', 'assets', 'backportcore', 'structure')
OUT = os.path.join(REPO, 'src', 'main', 'resources', 'assets', 'backportcore', 'modernpacks', 'vanilla')
# Flattening.upgrade: names vanilla changed after 1.13.2.
RENAMES = {'minecraft:stone_slab': 'minecraft:smooth_stone_slab', 'minecraft:sign': 'minecraft:oak_sign',
           'minecraft:wall_sign': 'minecraft:oak_wall_sign', 'minecraft:grass_path': 'minecraft:dirt_path',
           'minecraft:grass': 'minecraft:short_grass', 'minecraft:chain': 'minecraft:iron_chain'}
EXTRA = ['minecraft:water_cauldron']  # a cauldron holding water (Flattening.upgrade)


def blocks():
    names = set(EXTRA)
    with open(os.path.join(STRUCTURE, 'flattening.txt'), encoding='utf-8') as f:
        for line in f:
            if line.startswith('#') or not line.strip():
                continue
            name = line.split('\t')[0].split('[')[0]
            names.add(RENAMES.get(name, name))
    return sorted(names)


def ref(name):
    """'minecraft:block/x', 'block/x' -> 'minecraft/block/x'"""
    ns, _, path = name.rpartition(':')
    return (ns or 'minecraft') + '/' + path


def items():
    """Today's names of 1.12.2's items: its item models' names, renamed by structure/item_names.txt, and the blocks."""
    names = set()
    with open(os.path.join(STRUCTURE, 'item_names.txt'), encoding='utf-8') as f:
        for line in f:
            if line.startswith('#') or not line.strip():
                continue
            names.add(line.split()[0])
    old = zipfile.ZipFile(JAR112)
    for n in old.namelist():
        if n.startswith('assets/minecraft/models/item/') and n.endswith('.json'):
            names.add(n[len('assets/minecraft/models/item/'):-5])
    for b in blocks():
        names.add(b.rpartition(':')[2])
    return sorted(names)


def item_models(node, out):
    """Every model an item model definition can draw, but armor trims' (1.12.2 has no trim to pick them by)."""
    if isinstance(node, dict):
        if node.get('property', '').endswith('trim_material'):
            item_models(node.get('fallback'), out)
            return
        for k, v in node.items():
            if k in ('model', 'base') and isinstance(v, str):
                out.append(v)
            else:
                item_models(v, out)
    elif isinstance(node, list):
        for v in node:
            item_models(v, out)


def models_of(state):
    out = []

    def apply(a):
        for v in (a if isinstance(a, list) else [a]):
            out.append(v['model'])
    for v in state.get('variants', {}).values():
        apply(v)
    for part in state.get('multipart', []):
        apply(part['apply'])
    return out


def main():
    z = zipfile.ZipFile(jar(NEWEST))
    have = set(z.namelist())
    if os.path.isdir(OUT):
        shutil.rmtree(OUT)
    todo, done, states = [], set(), 0
    for b in blocks():
        ns, _, name = b.partition(':')
        path = 'assets/%s/blockstates/%s.json' % (ns, name)
        if path not in have:
            print('no block state:', b)
            continue
        data = z.read(path)
        dst = os.path.join(OUT, 'blockstates', name + '.json')
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        with open(dst, 'wb') as f:
            f.write(data)
        states += 1
        todo += models_of(json.loads(data))
    item_count = 0
    for i in items():
        path = 'assets/minecraft/items/%s.json' % i
        if path not in have:
            continue
        data = z.read(path)
        dst = os.path.join(OUT, 'items', i + '.json')
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        with open(dst, 'wb') as f:
            f.write(data)
        item_count += 1
        item_models(json.loads(data), todo)
    while todo:
        m = ref(todo.pop())
        if m in done or m.startswith('minecraft/builtin/'):
            continue
        done.add(m)
        ns, _, path = m.partition('/')
        src = 'assets/%s/models/%s.json' % (ns, path)
        if src not in have:
            print('no model:', m)
            continue
        data = z.read(src)
        dst = os.path.join(OUT, 'models', path + '.json')
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        with open(dst, 'wb') as f:
            f.write(data)
        parent = json.loads(data).get('parent')
        if parent:
            todo.append(parent)
    print('%d block states, %d items, %d models' % (states, item_count, len(done)))
    # The font's providers (client.modernpacks.ModernFonts).
    for f in ('font/default.json', 'font/include/default.json'):
        dst = os.path.join(OUT, f)
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        with open(dst, 'wb') as out:
            out.write(z.read('assets/minecraft/' + f))


if __name__ == '__main__':
    main()
