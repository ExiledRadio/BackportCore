#!/usr/bin/env python3
"""Vanilla's models that modernpacks/vanilla/models leaves out, in one file for packs that build on them
(PackItems): modernpacks/vanilla/more_items.json. Usage: more_items.py <client.jar>"""
import json, os, sys, zipfile

V = os.path.join(os.path.dirname(__file__), '../../src/main/resources/assets/backportcore/modernpacks/vanilla/')
PLAIN = ('generated', 'handheld', 'handheld_rod')
z = zipfile.ZipFile(sys.argv[1])
have = {k + '/' + f for k in ('item', 'block') for f in os.listdir(V + 'models/' + k)}
out = {'models': {}}
for k in PLAIN:
    out[k] = []
for x in sorted(z.namelist()):
    if x.startswith('assets/minecraft/models/') and x.endswith('.json') and x[24:] not in have:
        j = json.loads(z.read(x))
        path = x[24:-5]
        n = path.split('/')[-1]
        p = j.get('parent', '').split('/')[-1]
        if path.startswith('item/') and p in PLAIN and set(j) == {'parent', 'textures'} and j['textures'] == {'layer0': 'minecraft:item/' + n}:
            out[p].append(n)
        else:
            out['models'][path] = j
with open(V + 'more_items.json', 'w', encoding='utf8', newline='\n') as f:
    json.dump(out, f, separators=(',', ':'))
    f.write('\n')
print({k: len(v) for k, v in out.items()})
