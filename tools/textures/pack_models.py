"""Vanilla's newest block states and block models, for the blocks 1.12.2 had (client.modernpacks.ModernBlockModels).

A modern pack that draws a block its own way ships that block's block state, or some of the models it uses, and
leans on vanilla's for the rest (parents such as block/cube_all, the block state of a block whose model it only
retextures). This copies, from the newest jar, every block state of a block the Flattening table knows (today's
names) and every model those reach, parents included, as they are:

    src/main/resources/assets/backportcore/modernpacks/vanilla/blockstates/<block>.json
    src/main/resources/assets/backportcore/modernpacks/vanilla/models/<path>.json

    python -I tools/textures/pack_models.py
"""
import json
import os
import shutil
import zipfile

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
JAR = 'G:/MCDownloads/minecraft-26.3/client.jar'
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
    z = zipfile.ZipFile(JAR)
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
    print('%d block states, %d models' % (states, len(done)))


if __name__ == '__main__':
    main()
