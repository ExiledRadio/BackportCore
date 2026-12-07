#!/usr/bin/env python3
"""build.py - Backport Core's modern block and item catalog (docs/PLAN_DATA_PACKS.md, Phase C).

Never edit the generated files by hand; rerun this tool.

    python -I tools/catalog/build.py fetch      download each version's server jar (cached)
    python -I tools/catalog/build.py reports    run each jar's data generator (--reports), cached
    python -I tools/catalog/build.py build      write src/main/resources/assets/backportcore/catalog/*.tsv
    python -I tools/catalog/build.py check      compare the catalog with Core's older tables (no writing)
    python -I tools/catalog/build.py all        the four in order

Options: --cache G:/MCDownloads/catalog (jars and reports), --family <folder of the family's release jars>
(owners; default the Backport264Test instance's mods folder), --javap <javap.exe>.

Sources:
  * versions: one server jar per release that starts a data pack format or a content drop (VERSIONS below), from
    Mojang's piston-meta. Their data generator's reports: blocks.json (every block, its states, the default state)
    and registries.json (every id of every registry).
  * physical columns (shape, hardness, resistance, sound, light, map color, tool and level): 26.x's Blocks.class
    through javap, by tools/supplied-blocks/generate.py's interpreter (imported, unchanged).
  * tags: each jar's data/minecraft/tags (block and item), kept per range of versions where they are the same.
  * renames: the data fixers' block and item renames since 1.13 (RENAMES below, checked against the reports: the old
    id must leave the registry in the version the new one arrives).
  * 1.12.2: structure/flattening.txt and structure/item_names.txt, as they are.
  * family: owner = the earliest family jar with the block or item (tools/supplied-blocks/owners.txt first);
    supplied = in supplied/blocks.txt.

Writes assets/backportcore/catalog/: versions.tsv, blocks.tsv, items.tsv, renames.tsv, tags.tsv, and
tools/catalog/diff.txt (what changed since the last build).
"""
import hashlib
import importlib.util
import json
import os
import shutil
import subprocess
import sys
import urllib.request
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
RES = os.path.join(ROOT, 'src', 'main', 'resources', 'assets', 'backportcore')
OUT = os.path.join(RES, 'catalog')
MANIFEST = 'https://piston-meta.mojang.com/mc/game/version_manifest_v2.json'

# The first release of every data pack format and content drop: where ids can appear or go.
VERSIONS = ['1.13', '1.14', '1.15', '1.16', '1.16.2', '1.17', '1.18', '1.18.2', '1.19', '1.19.3', '1.19.4', '1.20',
            '1.20.2', '1.20.3', '1.20.5', '1.21', '1.21.2', '1.21.4', '1.21.5', '1.21.6', '1.21.9', '1.21.11',
            '26.1', '26.2', '26.3']

# Renames since 1.13 by the data fixers (ItemRenameFix / BlockRenameFix): (data version, old, new, block?, item?).
RENAMES = [
    (1490, 'melon_block', 'melon', True, True),
    (1802, 'stone_slab', 'smooth_stone_slab', True, True),
    (1802, 'sign', 'oak_sign', True, True),
    (1802, 'wall_sign', 'oak_wall_sign', True, False),
    (2680, 'grass_path', 'dirt_path', True, True),
    (3692, 'grass', 'short_grass', True, True),
    (3814, 'scute', 'turtle_scute', False, True),
    (4541, 'chain', 'iron_chain', True, True),
]

# Old ids a later version gave to something else: 1.14's stone_slab is the plain stone slab.
REUSED = {'stone_slab'}

FAMILY_DEFAULT = 'E:/MinecraftInstances/Backport264Test/minecraft/mods'
JDKS = [((1, 0), 'C:/Program Files/Java/jdk-1.8/bin/java.exe'),
        ((1, 17), 'C:/Program Files/Java/jdk-17/bin/java.exe'),
        ((1, 20, 5), 'C:/Program Files/Java/jdk-21.0.11/bin/java.exe'),
        ((26,), 'C:/Program Files/Java/jdk-25.0.3/bin/java.exe')]


def vkey(v):
    return tuple(int(x) for x in v.split('.'))


def java_for(v):
    exe = None
    for since, path in JDKS:
        if vkey(v) >= since:
            exe = path
    return exe


def arg(a, k, d=None):
    return a[a.index(k) + 1] if k in a else d


# ---- fetch

def fetch(cache):
    manifest = json.load(urllib.request.urlopen(MANIFEST))
    urls = {v['id']: v['url'] for v in manifest['versions']}
    for v in VERSIONS:
        d = os.path.join(cache, v)
        jar = os.path.join(d, 'server.jar')
        meta_path = os.path.join(d, 'version.json')
        if not os.path.isfile(meta_path):
            os.makedirs(d, exist_ok=True)
            with open(meta_path, 'wb') as f:
                f.write(urllib.request.urlopen(urls[v]).read())
        meta = json.load(open(meta_path, encoding='utf-8'))
        server = meta['downloads']['server']
        if os.path.isfile(jar) and sha1(jar) == server['sha1']:
            continue
        print('downloading %s server (%d KB)' % (v, server['size'] // 1024))
        tmp = jar + '.part'
        with urllib.request.urlopen(server['url']) as r, open(tmp, 'wb') as f:
            shutil.copyfileobj(r, f)
        if sha1(tmp) != server['sha1']:
            os.remove(tmp)
            sys.exit('bad download for ' + v)
        os.replace(tmp, jar)


def sha1(path):
    h = hashlib.sha1()
    with open(path, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()


# ---- reports

def reports(cache):
    for v in VERSIONS:
        d = os.path.join(cache, v)
        out = os.path.join(d, 'generated')
        if os.path.isfile(os.path.join(out, 'reports', 'blocks.json')):
            continue
        jar = os.path.join(d, 'server.jar')
        bundled = 'META-INF/versions.list' in zipfile.ZipFile(jar).namelist()
        java = java_for(v)
        if bundled:
            cmd = [java, '-DbundlerMainClass=net.minecraft.data.Main', '-jar', 'server.jar', '--reports', '--output', 'generated']
        else:
            cmd = [java, '-cp', 'server.jar', 'net.minecraft.data.Main', '--reports', '--output', 'generated']
        print('reports for %s' % v)
        r = subprocess.run(cmd, cwd=d, capture_output=True, text=True, timeout=900)
        if not os.path.isfile(os.path.join(out, 'reports', 'blocks.json')):
            print(r.stdout[-2000:], r.stderr[-2000:])
            sys.exit('no reports for ' + v)


def inner_jar(cache, v):
    """The jar that holds the game's data: the server jar, or the one bundled inside it (1.18 on)."""
    d = os.path.join(cache, v)
    z = zipfile.ZipFile(os.path.join(d, 'server.jar'))
    if 'META-INF/versions.list' not in z.namelist():
        return z
    for line in z.read('META-INF/versions.list').decode().split('\n'):
        parts = line.split('\t')
        if len(parts) == 3:
            import io
            return zipfile.ZipFile(io.BytesIO(z.read('META-INF/versions/' + parts[2])))
    sys.exit('no bundled jar in ' + v)



# ---- reading the versions

def load_versions(cache):
    """version -> {'blocks': {id: report entry}, 'items': [ids], 'data_version': n, 'format': (major, minor)}"""
    out = {}
    for v in VERSIONS:
        d = os.path.join(cache, v, 'generated', 'reports')
        blocks = json.load(open(os.path.join(d, 'blocks.json'), encoding='utf-8'))
        if os.path.isfile(os.path.join(d, 'registries.json')):
            regs = json.load(open(os.path.join(d, 'registries.json'), encoding='utf-8'))
            items = sorted(regs['minecraft:item']['entries'])
        else:  # 1.13 has no registries report; its items.json lists every item id
            items = sorted(json.load(open(os.path.join(d, 'items.json'), encoding='utf-8')))
        jar = inner_jar(cache, v)
        info = json.loads(jar.read('version.json')) if 'version.json' in jar.namelist() else {}
        pv = info.get('pack_version', 4)
        if isinstance(pv, int):
            fmt = (pv, 0)
        elif 'data_major' in pv:
            fmt = (pv['data_major'], pv.get('data_minor', 0))
        else:
            fmt = (pv.get('data', 4), 0)
        out[v] = {'blocks': blocks, 'items': items, 'data_version': info.get('world_version', 1519 if v == '1.13' else 0), 'format': fmt,
                  'tags': read_tags(jar)}
    return out


def read_tags(jar):
    """(registry, tag id) -> values as written (block and item tags; 1.21's singular folders read as the plural)."""
    out = {}
    for n in jar.namelist():
        if not n.startswith('data/minecraft/tags/') or not n.endswith('.json'):
            continue
        rest = n[len('data/minecraft/tags/'):-len('.json')]
        folder, _, path = rest.partition('/')
        reg = {'blocks': 'block', 'block': 'block', 'items': 'item', 'item': 'item'}.get(folder)
        if reg is None:
            continue
        values = json.loads(jar.read(n)).get('values', [])
        out[(reg, 'minecraft:' + path)] = json.dumps(values, separators=(',', ':'), sort_keys=True)
    return out


def class_strings(data):
    """Every UTF-8 constant of a class file."""
    import struct
    out = []
    count = struct.unpack('>H', data[8:10])[0]
    i, k = 10, 1
    while k < count:
        tag = data[i]
        if tag == 1:
            ln = struct.unpack('>H', data[i + 1:i + 3])[0]
            out.append(data[i + 3:i + 3 + ln].decode('utf-8', 'replace'))
            i += 3 + ln
        elif tag in (3, 4):
            i += 5
        elif tag in (5, 6):
            i += 9
            k += 1
        elif tag in (7, 8, 16, 19, 20):
            i += 3
        elif tag in (9, 10, 11, 12, 17, 18):
            i += 5
        elif tag == 15:
            i += 4
        else:
            raise ValueError('constant tag %d' % tag)
        k += 1
    return out


def legacy_names():
    """Block and item registry names 1.12.2 has: the string constants of its Block and Item classes."""
    path = 'G:/MCDownloads/minecraft-1.12.2-gen/server.jar'
    z = zipfile.ZipFile(path)
    names = set()
    for cls in ('aow.class', 'ain.class'):
        names |= {s for s in class_strings(z.read(cls)) if s.replace('_', '').isalpha() and s == s.lower()}
    return names


def flattening():
    """1.13 block id -> [(its 1.13 state's properties, the first 1.12.2 state it was made from)], in file order.
    flattening.txt names states as the data fixer's BlockStateData does, which is not always 1.13's final set
    (leaves' check_decay, tnt's unstable), so states are matched by best overlap, not by text."""
    out = {}
    for l in open(os.path.join(RES, 'structure', 'flattening.txt'), encoding='utf-8'):
        if l.startswith('#') or not l.strip():
            continue
        f = l.rstrip('\n').split('\t')
        if len(f) < 2:  # states made from no 1.12.2 state (upper open doors, all-false mushroom blocks) have none
            continue
        name, _, rest = f[0].partition('[')
        props = dict(kv.split('=') for kv in rest.rstrip(']').split(',')) if rest else {}
        out.setdefault(name, []).append((props, f[1]))
    return out


def legacy_state(flat, name, default):
    """The 1.12.2 state of a 1.13 block's default state: the flattening row that shares the most properties with it."""
    rows = flat.get(name)
    if not rows:
        return '-'
    best = max(rows, key=lambda r: sum(1 for k, v in r[0].items() if default.get(k) == v))
    return best[1]


def item_names():
    out = {}
    for l in open(os.path.join(RES, 'structure', 'item_names.txt'), encoding='utf-8'):
        if l.startswith('#') or not l.strip():
            continue
        today, legacy, meta = l.split()
        out['minecraft:' + today] = 'minecraft:%s@%s' % (legacy, meta)
    return out


def state_text(props):
    return ','.join('%s=%s' % kv for kv in sorted(props.items()))


def renamed_back(name):
    """A today's id under its 1.13 name, through the renames."""
    for _dv, old, new, _b, _i in reversed(RENAMES):
        if name == 'minecraft:' + new:
            name = 'minecraft:' + old
    return name


# ---- physical columns from 26.x

def physical(client_jar, javap):
    spec = importlib.util.spec_from_file_location('gen', os.path.join(ROOT, 'tools', 'supplied-blocks', 'generate.py'))
    gen = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(gen)
    import tempfile
    jar = zipfile.ZipFile(client_jar)
    tmp = tempfile.mkdtemp()
    bf = os.path.join(tmp, 'Blocks.class')
    with open(bf, 'wb') as o:
        o.write(jar.read('net/minecraft/world/level/block/Blocks.class'))
    text = gen.javap(javap, bf, verbose=True)
    interp = gen.Interp(gen.methods(text), gen.bootstraps(text), None)
    interp.run('<clinit>', [])
    tool, level = gen.tags(jar)
    classes = {}
    out = {}
    for name, rec in interp.blocks.items():
        p = rec['props']
        chain = gen.superchain(jar, tmp, javap, rec['cls'], classes)
        shape = gen.shape_of(chain, p)
        if shape == 'plant?':
            shape = 'plant'
        out['minecraft:' + name] = {
            'class': rec['cls'] or '-', 'shape': shape or '-',
            'hardness': '%g' % p.get('hardness', 0.0), 'resistance': '%g' % p.get('resistance', p.get('hardness', 0.0)),
            'sound': p.get('sound', 'STONE'), 'light': str(p.get('light', 0)), 'mapcolor': p.get('mapcolor', 'NONE'),
            'tool': tool.get(name, '-'), 'level': str(level.get(name, 0)), 'needs_tool': 'yes' if p.get('tool_required') else 'no'}
    shutil.rmtree(tmp, ignore_errors=True)
    # Wall blocks Blocks.class builds by copying their floor block's properties (wall signs, torches, banners,
    # heads, coral fans) take the floor block's numbers, as supplied/blocks.txt does.
    return out, gen


WALL_SHAPES = {'sign': 'wall_sign', 'hanging_sign': 'wall_hanging_sign', 'torch': 'wall_torch', 'banner': 'wall_banner'}


def floor_of(block_id):
    name = block_id[len('minecraft:'):]
    if '_wall_' in name:
        return 'minecraft:' + name.replace('_wall_', '_', 1)
    if name.startswith('wall_'):
        return 'minecraft:' + name[len('wall_'):]
    return None


def fill_walls(phys, ids):
    """Wall blocks the interpreter does not see (built as copies of the floor block) take the floor's columns."""
    for b in ids:
        floor = floor_of(b)
        if b in phys or floor not in phys:
            continue
        row = dict(phys[floor])
        row['shape'] = WALL_SHAPES.get(row['shape'], row['shape'])
        phys[b] = row


def family(folder, gen):
    """id -> owner modid: tools/supplied-blocks/owners.txt, else the earliest family jar with the block or item."""
    found = {}
    if folder and os.path.isdir(folder):
        for f in sorted(os.listdir(folder)):
            if not f.endswith('.jar'):
                continue
            with zipfile.ZipFile(os.path.join(folder, f)) as z:
                for n in z.namelist():
                    for kind in ('blockstates', 'models/item'):
                        pre = 'assets/'
                        if n.startswith(pre) and ('/%s/' % kind) in n and n.endswith('.json'):
                            mod = n[len(pre):].split('/')[0]
                            if mod in gen.FAMILY_ORDER:
                                name = n[n.index('/%s/' % kind) + len(kind) + 2:-5]
                                if '/' not in name:
                                    found.setdefault(name, set()).add(mod)
    owners = {}
    for name, mods in found.items():
        owners['minecraft:' + name] = next(m for m in gen.FAMILY_ORDER if m in mods)
    for l in open(os.path.join(ROOT, 'tools', 'supplied-blocks', 'owners.txt'), encoding='utf-8'):
        f = l.split()
        if f and not l.startswith('#'):
            owners['minecraft:' + f[0]] = f[1]
    return owners


def supplied():
    out = {}
    for l in open(os.path.join(RES, 'supplied', 'blocks.txt'), encoding='utf-8'):
        if l.startswith('#') or not l.strip():
            continue
        f = l.rstrip('\n').split('\t')
        out['minecraft:' + f[0]] = f
    return out


# ---- build

def span(present):
    """first and last version of a sorted list of versions an id is in ('-' for still there)."""
    first = present[0]
    last = present[-1]
    return first, '-' if last == VERSIONS[-1] else last


def build(cache, family_dir, javap):
    vs = load_versions(cache)
    newest = VERSIONS[-1]
    client = os.path.join('G:/MCDownloads', 'minecraft-' + newest, 'client.jar')
    phys, gen = physical(client, javap)
    owners = family(family_dir, gen)
    sup = supplied()
    for b, row in sup.items():
        if row[13] != '-':
            owners.setdefault(b, row[13])
    flat = flattening()
    inames = item_names()
    old = legacy_names()
    os.makedirs(OUT, exist_ok=True)

    # versions.tsv
    rows = ['# version\tdata_version\tpack_format']
    for v in VERSIONS:
        f = vs[v]['format']
        rows.append('%s\t%d\t%d.%d' % (v, vs[v]['data_version'], f[0], f[1]))
    write_tsv('versions.tsv', rows)

    # blocks.tsv
    block_ids = sorted({b for v in VERSIONS for b in vs[v]['blocks']})
    fill_walls(phys, block_ids)
    header = ('# id\tfirst\tlast\tclass\tshape\thardness\tresistance\tsound\tlight\tmapcolor\ttool\tlevel\tneeds_tool'
              '\towner\tsupplied\tlegacy\tdefault\tproperties')
    rows = [header]
    for b in block_ids:
        present = [v for v in VERSIONS if b in vs[v]['blocks']]
        first, last = span(present)
        rep = vs[present[-1]]['blocks'][b]
        props = rep.get('properties', {})
        default = next((s.get('properties', {}) for s in rep['states'] if s.get('default')), {})
        p = phys.get(b, {})
        legacy = '-'
        if '1.13' in present or b == 'minecraft:air':
            old13 = vs['1.13']['blocks'].get(b)
            d13 = next((s.get('properties', {}) for s in old13['states'] if s.get('default')), {}) if old13 else {}
            legacy = legacy_state(flat, b, d13)
        else:
            back = renamed_back(b)
            if back != b and back in vs['1.13']['blocks']:
                d13 = next((s.get('properties', {}) for s in vs['1.13']['blocks'][back]['states'] if s.get('default')), {})
                legacy = legacy_state(flat, back, d13)
        cols = [b, first, last, p.get('class', '-'), p.get('shape', '-'), p.get('hardness', '-'), p.get('resistance', '-'),
                p.get('sound', '-'), p.get('light', '-'), p.get('mapcolor', '-'), p.get('tool', '-'), p.get('level', '-'),
                p.get('needs_tool', '-'), owners.get(b, '-' if legacy == '-' else 'minecraft'), 'yes' if b in sup else 'no',
                legacy, state_text(default) or '-', ';'.join('%s=%s' % (k, '|'.join(v)) for k, v in sorted(props.items())) or '-']
        rows.append('\t'.join(cols))
    write_tsv('blocks.tsv', rows)

    # items.tsv
    item_ids = sorted({i for v in VERSIONS for i in vs[v]['items']})
    rows = ['# id\tfirst\tlast\tblock\towner\tlegacy']
    for i in item_ids:
        present = [v for v in VERSIONS if i in vs[v]['items']]
        first, last = span(present)
        is_block = 'yes' if i in vs[present[-1]]['blocks'] else 'no'
        if i in inames:
            legacy = inames[i]
        else:
            back = renamed_back(i)
            legacy = back + '@0' if back[len('minecraft:'):] in old and '1.13' in [v for v in VERSIONS if back in vs[v]['items']] else '-'
        owner = owners.get(i, 'minecraft' if legacy != '-' else '-')
        rows.append('\t'.join([i, first, last, is_block, owner, legacy]))
    write_tsv('items.tsv', rows)

    # renames.tsv, checked against the registries
    rows = ['# data_version\tfrom\tto\tregistries']
    for dv, a, b, is_block, is_item in RENAMES:
        regs = '+'.join(r for r, on in (('block', is_block), ('item', is_item)) if on)
        rows.append('%d\tminecraft:%s\tminecraft:%s\t%s' % (dv, a, b, regs))
        key = 'items' if is_item else 'blocks'
        arrive = next((v for v in VERSIONS if ('minecraft:' + b) in vs[v][key]), None)
        if arrive is None or (('minecraft:' + a) in vs[arrive][key] and a not in REUSED):
            print('rename %s -> %s: not seen leaving the registry when the new id arrives (%s)' % (a, b, arrive))
    write_tsv('renames.tsv', rows)

    # tags.tsv: each tag's values over runs of versions where they are the same
    rows = ['# registry\ttag\tfirst\tlast\tvalues']
    keys = sorted({k for v in VERSIONS for k in vs[v]['tags']})
    for key in keys:
        run_start, run_val, prev = None, None, None
        for v in VERSIONS + [None]:
            val = vs[v]['tags'].get(key) if v else None
            if val != run_val:
                if run_val is not None:
                    rows.append('\t'.join([key[0], key[1], run_start, '-' if prev == newest else prev, run_val]))
                run_start, run_val = v, val
            prev = v
    write_tsv('tags.tsv', rows)
    print('catalog: %d blocks, %d items, %d tag rows, %d versions' % (len(block_ids), len(item_ids), len(rows) - 1, len(VERSIONS)))


def write_tsv(name, rows):
    path = os.path.join(OUT, name)
    old = open(path, encoding='utf-8').read().splitlines() if os.path.isfile(path) else []
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(rows) + '\n')
    added = len(set(rows) - set(old))
    removed = len(set(old) - set(rows))
    with open(os.path.join(HERE, 'diff.txt'), 'a', encoding='utf-8', newline='\n') as f:
        f.write('%s: %d rows, %d new or changed, %d gone\n' % (name, len(rows) - 1, added, removed))


# ---- check

def check():
    """The catalog against Core's older tables: every number they share must agree."""
    sup = supplied()
    blocks = {}
    for l in open(os.path.join(OUT, 'blocks.tsv'), encoding='utf-8'):
        if l.startswith('#'):
            continue
        f = l.rstrip('\n').split('\t')
        blocks[f[0]] = f
    problems = []
    # supplied/blocks.txt: name shape material hardness resistance sound112 sound light mapcolor112 tool level needs_tool drop owner
    for b, s in sup.items():
        c = blocks.get(b)
        if c is None:
            problems.append('%s: supplied but not in the catalog' % b)
            continue
        pairs = [('shape', s[1], c[4]), ('hardness', s[3], c[5]), ('resistance', s[4], c[6]), ('light', s[7], c[8]),
                 ('tool', s[9], c[10]), ('level', s[10], c[11]), ('needs_tool', s[11], c[12]), ('owner', s[13], c[13])]
        for what, want, got in pairs:
            if want != got and not (what == 'shape' and s[1] in ('wall_sign', 'wall_hanging_sign', 'wall_torch', 'wall_banner')):
                problems.append('%s: %s %s in supplied/blocks.txt, %s in the catalog' % (b, what, want, got))
    flat = flattening()
    legacy = {b: f[15] for b, f in blocks.items() if f[15] != '-'}
    legacy_states = set(legacy.values())
    seen = {b for b in flat if b.startswith('minecraft:')}  # BlockStateData's skull rows are %%FILTER_ME%%
    missing = sorted(b for b in seen if b not in legacy and renamed_forward(b) not in legacy)
    for b in missing:
        problems.append('%s: in flattening.txt, no 1.12.2 column in the catalog' % b)
    inames = item_names()
    items = {}
    for l in open(os.path.join(OUT, 'items.tsv'), encoding='utf-8'):
        if not l.startswith('#'):
            f = l.rstrip('\n').split('\t')
            items[f[0]] = f
    for i, want in inames.items():
        if i not in items:
            continue  # a block with no item today (nether_portal): items.tsv has no row to compare
        if items[i][5] != want:
            problems.append('%s: item_names.txt says %s, the catalog %s' % (i, want, items[i][5] if i in items else 'nothing'))
    print('\n'.join(problems[:60]))
    print('check: %d problems (%d supplied blocks, %d flattening ids, %d item renames compared)' % (
        len(problems), len(sup), len(seen), len(inames)))
    return problems


def renamed_forward(name):
    for _dv, old, new, _b, _i in RENAMES:
        if name == 'minecraft:' + old:
            name = 'minecraft:' + new
    return name


if __name__ == '__main__' and len(sys.argv) > 1 and sys.argv[1] in ('build', 'check', 'all'):
    a = sys.argv[1:]
    c = arg(a, '--cache', 'G:/MCDownloads/catalog')
    if a[0] == 'all':
        fetch(c)
        reports(c)
    if a[0] in ('build', 'all'):
        if os.path.isfile(os.path.join(HERE, 'diff.txt')):
            os.remove(os.path.join(HERE, 'diff.txt'))
        build(c, arg(a, '--family', FAMILY_DEFAULT), arg(a, '--javap', 'C:/Program Files/Java/jdk-25.0.3/bin/javap.exe'))
    check()
    sys.exit(0)


if __name__ == '__main__' and len(sys.argv) > 1 and sys.argv[1] in ('fetch', 'reports'):
    a = sys.argv[1:]
    c = arg(a, '--cache', 'G:/MCDownloads/catalog')
    if a[0] == 'fetch':
        fetch(c)
    else:
        reports(c)
    sys.exit(0)
