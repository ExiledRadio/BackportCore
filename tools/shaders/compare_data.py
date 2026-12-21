#!/usr/bin/env python3
"""Compares Core's own shader files with the game's: names, pairing files and default settings, and the screen effects.

    python tools/shaders/compare_data.py <folder with versions/<version>/client.jar>
"""
import json, os, re, sys, zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import write_shaders as w


def numbers(x):
    if isinstance(x, dict):
        return {k: numbers(v) for k, v in x.items()}
    if isinstance(x, list):
        return [numbers(v) for v in x]
    try:
        return round(float(x), 6)
    except (TypeError, ValueError):
        return x


def settings(o, key):
    x = {i['name']: (i.get('type'), i.get('count'), numbers(i.get('values'))) for i in o.get('uniforms', []) if isinstance(i, dict)}
    return x if key == 'uniforms' else sorted(i['name'] for i in o.get('samplers', []))


bad = checked = 0
for v, version in enumerate(w.VERSIONS):
    z = zipfile.ZipFile(os.path.join(sys.argv[1], 'versions', version, 'client.jar'))
    names = set(z.namelist())
    for path in sorted(w.FILES):
        t = w.file(path, v)
        if t is None:
            continue
        checked += 1
        full = 'assets/minecraft/' + path
        if full not in names:
            print(version, path, 'is not in the game')
            bad += 1
            continue
        if not path.endswith('.json'):
            continue
        ours, theirs = json.loads(t), json.loads(z.read(full))
        said = []
        for k in ('vertex', 'fragment', 'defines', 'blend') if path.startswith('shaders') else ('targets', 'passes'):
            a, b = numbers(ours.get(k)), numbers(theirs.get(k))
            if k in ('vertex', 'fragment'):
                a, b = (str(x).replace('minecraft:', '') for x in (a, b))
            if a != b and not (path.startswith('shaders/core') and k == 'blend'):
                said.append('%s: ours %s, the game %s' % (k, a, b))
        if '/core/' not in path and path.startswith('shaders'):
            for k in ('uniforms', 'samplers'):
                a, b = settings(ours, k), settings(theirs, k)
                if a != b:
                    said.append('%s: ours %s, the game %s' % (k, a if k == 'samplers' else {x: a[x] for x in a if a.get(x) != b.get(x)},
                                                             b if k == 'samplers' else {x: b[x] for x in b if a.get(x) != b.get(x)}))
        if said:
            bad += 1
            print(version, path, '; '.join(said)[:900])
print('%d files, %d differ' % (checked, bad))
