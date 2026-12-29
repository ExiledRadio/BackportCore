#!/usr/bin/env python3
"""Test packs from the game's own shaders, for your own tests only: they are Mojang's files, so never for a repository or a release.

For each version two packs: "all" has every shader file of that version, "half" only its fragment shaders, so that Core's
files must fill in the rest. Both must look the same in the game (selftest ClientPackFxTests, "versions"; then --compare).

    python tools/shaders/version_packs.py <folder with versions/<version>/client.jar> <resourcepacks folder>
    python tools/shaders/version_packs.py --compare <screenshots folder>
"""
import json, os, re, sys, zipfile

PACKS = {'1.14.4': 4, '1.16.5': 6, '1.17': 7, '1.20.1': 15, '1.21.1': 34, '1.21.4': 46, '1.21.5': 55, '1.21.8': 64, '1.21.10': 69, '1.21.11': 75, '26.1': 84, '26.2': 88,
         '26.3': 97, '26.4': 104}


def make(clients, out):
    for v, format in PACKS.items():
        z = zipfile.ZipFile(os.path.join(clients, 'versions', v, 'client.jar'))
        for kind in ('all', 'half'):
            with zipfile.ZipFile(os.path.join(out, 'bc-%s-%s.zip' % (v, kind)), 'w', zipfile.ZIP_DEFLATED) as o:
                pack = {'pack_format': format, 'description': 'test'}
                if format > 64:
                    pack = {'min_format': format, 'max_format': format, 'description': 'test'}
                o.writestr('pack.mcmeta', json.dumps({'pack': pack}))
                for n in z.namelist():
                    p = n[len('assets/minecraft/'):]
                    if n.startswith('assets/minecraft/') and p.startswith(('shaders/', 'post_effect/')) and not n.endswith('/') and (
                            kind == 'all' or p.endswith('.fsh')):
                        o.writestr(n, z.read(n))


def compare(folder):
    from PIL import Image, ImageChops, ImageStat
    bad = 0
    for f in sorted(os.listdir(folder)):
        m = re.match(r'v-(.*)-half-(\w+)\.png$', f)
        if not m:
            continue
        a, b = (Image.open(os.path.join(folder, 'v-%s-%s-%s.png' % (m.group(1), k, m.group(2)))).convert('RGB') for k in ('all', 'half'))
        plain = Image.open(os.path.join(folder, 'v-none-%s.png' % m.group(2))).convert('RGB')

        def off(x, y):
            d = ImageChops.difference(x, y).convert('L')
            return sum(ImageStat.Stat(d).mean), sum(d.histogram()[17:]) * 100.0 / (d.width * d.height)
        mean, part = off(a, b)
        said = off(a, plain)
        flag = '' if part < 1.5 else '   <-- LOOK'
        bad += bool(flag)
        print('%-9s %-8s half against all: %.2f mean, %.2f%% of the picture; all against no pack: %.2f, %.1f%%%s' % (m.group(1), m.group(2), mean, part, said[0], said[1], flag))
    print('%d to look at' % bad)


if __name__ == '__main__':
    compare(sys.argv[2]) if sys.argv[1] == '--compare' else make(sys.argv[1], sys.argv[2])
