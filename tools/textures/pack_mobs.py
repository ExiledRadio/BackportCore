"""Mob textures a later version re-laid-out, rebuilt in 1.12.2's layout from a pack's files (client.modernpacks).

For each, 1.12.2's model (models112, read from the decompiled model classes) says which faces the texture is drawn
with. solve() finds each face of the last vanilla texture in the old layout inside the first vanilla texture in the
new one: the whole box moved (preferred), or the face alone, flipped or not. A conversion is kept only when it
rebuilds the old vanilla texture exactly wherever the model draws it, and when every later jar's texture in the new
layout still has those faces where the solution reads them. pack_names.py writes the copies into texture_layouts.txt.
"""
import io
import os
import sys
import zipfile
from collections import Counter

from PIL import Image, ImageOps

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import models112  # noqa: E402

G = 'G:/MCDownloads/'
JAR = {
    '1.12.2': G + 'client-1.12.2/client.jar', '1.19.2': G + 'minecraft-1.19.2/client.jar',
    '1.19.3': G + 'minecraft-1.19.3/client.jar', '1.20.2': G + 'minecraft-1.20.2/client.jar',
    '1.20.4': G + 'minecraft-1.20.4/client.jar', '1.20.6': G + 'minecraft-1.20.6/client.jar',
    '1.21.3': G + 'minecraft-1.21.3/client.jar', '1.21.4': G + 'minecraft-1.21.4/client.jar',
    '1.21.5': G + 'minecraft-1.21.5/client.jar', '1.21.11': G + 'minecraft-1.21.11/client.jar',
    '26.1': G + 'minecraft-26.1/client.jar', '26.1.2': G + 'minecraft-26.1.2/client.jar',
    '26.2': G + 'minecraft-26.2/client.jar', '26.3': G + 'minecraft-26.3/client.jar',
}
# pack format of the first version of each new layout
FORMAT = {'1.21.4': 46, '1.19.3': 12, '1.20.2': 18, '1.20.3': 22, '1.21.5': 55, '26.1': 76, '26.2': 88}

FLIPS = {'n': lambda i: i, 'h': ImageOps.mirror, 'v': ImageOps.flip, 'hv': lambda i: ImageOps.flip(ImageOps.mirror(i))}

# 1.12.2 texture: (1.12.2 model, old jar, old name, new jar (first new layout), [new name per later jar], format)
MOBS = {
    'entity/cow/cow': ('ModelCow', '1.21.4', 'entity/cow/cow', '1.21.5',
                       ['entity/cow/temperate_cow', 'entity/cow/cow_temperate'], '1.21.5'),
    'entity/cow/mooshroom': ('ModelCow', '1.21.4', 'entity/cow/red_mooshroom', '1.21.5',
                             ['entity/cow/red_mooshroom', 'entity/cow/mooshroom_red'], '1.21.5'),
    'entity/pig/pig': ('ModelPig', '1.21.4', 'entity/pig/pig', '1.21.5',
                       ['entity/pig/temperate_pig', 'entity/pig/pig_temperate'], '1.21.5'),
    'entity/pig/pig_saddle': ('ModelPig', '1.21.4', 'entity/pig/pig_saddle', '1.21.5',
                              ['entity/equipment/pig_saddle/saddle'], '1.21.5'),
    'entity/slime/magmacube': ('ModelMagmaCube', '1.21.3', 'entity/slime/magmacube', '1.21.4',
                               ['entity/slime/magmacube'], '1.21.4'),
    # 26.2 drew signs as block models: the same pixels on a 32x32 sheet.
    'entity/sign': ('ModelSign', '26.1.2', 'entity/signs/oak', '26.2', ['block/oak_sign'], '26.2'),
    # The backports' hanging signs (1.20's model, as 26.1's HangingSignRenderer builds it: board, wall plank, chains).
    'entity/signs/hanging/oak': ((64, 32, [(0, 12, 14, 10, 2), (0, 0, 16, 2, 4), (0, 6, 3, 6, 0), (6, 6, 3, 6, 0),
                                           (14, 6, 12, 6, 0)]),
                                 '26.1.2', 'entity/signs/hanging/oak', '26.2', ['block/oak_hanging_sign'], '26.2'),
}
# The backports' signs of every wood (entity/signs/<wood>, entity/signs/hanging/<wood>): oak's layout, each wood's file.
WOODS = ['oak', 'spruce', 'birch', 'jungle', 'acacia', 'dark_oak', 'crimson', 'warped', 'mangrove', 'bamboo', 'cherry',
         'pale_oak', 'poplar']
# Left out: 26.1's rabbits (redrawn and re-laid-out together: no part of the old drawing is found in the new sheet),
# 1.20.3's bat and 1.19.3's vex (new models; Core draws the vex with 1.19.3's model itself, vex.client.VexLook).

# Redrawn as well as moved: boxes placed by likeness (the cow's head and body kept their places in 1.21.5's 64x64
# sheet; its muzzle became a part of its own, so 1.12.2's head shows no nose).
LIKENESS = {'entity/cow/cow', 'entity/cow/mooshroom'}

# Faces vanilla's drawing leaves ambiguous (plain plank pixels found elsewhere too), placed by the later model's own
# faces instead, so a pack's drawing lands right: {texture: {destination at 16x: (source rectangle at 16x, flip)}}.
# The sign's west edge is 26.2's west face; the post's top, hidden in the board, takes its bottom.
FIX = {'entity/sign': {(0, 2): ((24, 16, 2, 12), 'n'), (2, 14): ((28, 30, 2, 2), 'v'), (4, 14): ((28, 30, 2, 2), 'v')}}

_cache = {}


def image(ver, name):
    key = (ver, name)
    if key not in _cache:
        z = _cache.setdefault(ver, zipfile.ZipFile(JAR[ver]))
        try:
            _cache[key] = Image.open(io.BytesIO(z.read('assets/minecraft/textures/%s.png' % name))).convert('RGBA')
        except KeyError:
            _cache[key] = None
    return _cache[key]


def crop(im, r):
    x, y, w, h = r
    return im.crop((x, y, x + w, y + h))


def painted(im):
    return im.getchannel('A').getbbox() is not None


def same(a, b):
    """equal wherever a paints"""
    return all(not pa[3] or pa == pb for pa, pb in zip(a.getdata(), b.getdata()))


def find(face, new, near):
    """@return [(x, y, flip)] where the face's pixels are in new, nearest to 'near' first"""
    fw, fh = face.size
    W, H = new.size
    hits = []
    for fl, f in FLIPS.items():
        img = f(face)
        for y in range(0, H - fh + 1):
            for x in range(0, W - fw + 1):
                if same(img, crop(new, (x, y, fw, fh))):
                    hits.append((x, y, fl))
    hits.sort(key=lambda h: (abs(h[0] - near[0]) + abs(h[1] - near[1]), h[2] != 'n'))
    return hits


def solve(tex):
    model, over, oname, nver, nnames, _ = MOBS[tex]
    old, new = image(over, oname), image(nver, nnames[0])
    bs, mw, mh = models112.boxes(model) if isinstance(model, str) else (model[2], model[0], model[1])
    s = old.size[0] // mw
    if old.size[0] != mw * s or new.size[0] % (mw // 4):
        return None, 'old %s new %s vs model %dx%d' % (old.size, new.size, mw, mh)
    copies, missing = [], []
    approx = []
    for b in bs:
        fs = {f: tuple(c * s for c in r) for f, r in models112.faces(b).items()}
        # the whole box moved
        offsets = Counter()
        for f, r in fs.items():
            face = crop(old, r)
            if painted(face) and r[2] * r[3] > 1:
                for x, y, fl in find(face, new, r[:2])[:8]:
                    if fl == 'n':
                        offsets[(x - r[0], y - r[1])] += 1
        best = offsets.most_common(1)[0][0] if offsets else (0, 0)
        for f, r in fs.items():
            face = crop(old, r)
            if not painted(face):
                continue
            x, y = r[0] + best[0], r[1] + best[1]
            if 0 <= x and 0 <= y and x + r[2] <= new.size[0] and y + r[3] <= new.size[1] and same(face, crop(new, (x, y, r[2], r[3]))):
                copies.append(((x, y, r[2], r[3]), 'n', r[:2]))
                continue
            hits = find(face, new, (x, y))
            if hits:
                hx, hy, fl = hits[0]
                copies.append(((hx, hy, r[2], r[3]), fl, r[:2]))
            else:
                missing.append((b, f, r))
    # Faces redrawn since: the box's place in the new sheet where it is closest to the old drawing (whole box, as is).
    for b in {m[0] for m in missing}:
        fs = [(f, r) for bb, f, r in missing if bb == b]
        u, v, dx, dy, dz = (c * s for c in b)
        bw, bh = 2 * (dx + dz), dz + dy
        best = None
        for y in range(0, new.size[1] - bh + 1):
            for x in range(0, new.size[0] - bw + 1):
                d = 0
                for f, r in fs:
                    a = crop(old, r)
                    n = crop(new, (r[0] - u + x, r[1] - v + y, r[2], r[3]))
                    d += sum(abs(p[0] - q[0]) + abs(p[1] - q[1]) + abs(p[2] - q[2]) + (0 if q[3] else 765)
                             for p, q in zip(a.getdata(), n.getdata()) if p[3])
                if best is None or d < best[0]:
                    best = (d, x, y)
        n = sum(r[2] * r[3] for f, r in fs)
        approx.append((b, best[1] - u, best[2] - v, best[0] / max(1, n)))
        for f, r in fs:
            copies.append(((r[0] - u + best[1], r[1] - v + best[2], r[2], r[3]), 'n', r[:2]))
    return (copies, s), approx


def rebuild(new, copies, size):
    out = Image.new('RGBA', size)
    for (x, y, w, h), fl, (dx, dy) in copies:
        out.paste(FLIPS[fl](crop(new, (x, y, w, h))), (dx, dy))
    return out


def conversions():
    """@return {1.12.2 name: (width, height, first format, source width, copies)}; raises if a solution is not exact"""
    out = {}
    for tex, (model, over, oname, nver, nnames, first) in sorted(MOBS.items()):
        sol, approx = solve(tex)
        if sol is None:
            raise SystemExit('pack_mobs: %s: %s' % (tex, approx))
        if approx and tex not in LIKENESS:
            raise SystemExit('pack_mobs: %s: faces not found in %s %s: %s' % (tex, nver, nnames[0], approx))
        copies, s = sol
        fix = FIX.get(tex, {})
        copies = [((tuple(c * s for c in fix[tuple(c // s for c in d)][0]), fix[tuple(c // s for c in d)][1], d)
                   if tuple(c // s for c in d) in fix else (r, fl, d)) for r, fl, d in copies]
        old, new = image(over, oname), image(nver, nnames[0])
        src = '|'.join(nnames)
        out[tex] = (old.size[0] // s, old.size[1] // s, FORMAT[first], new.size[0] // s,
                    [(src, tuple(c // s for c in r), fl, tuple(c // s for c in d)) for r, fl, d in copies])
    for wood in WOODS:
        for key, old_src, new_src in (('entity/signs/', 'entity/sign', 'block/%s_sign'),
                                      ('entity/signs/hanging/', 'entity/signs/hanging/oak', 'block/%s_hanging_sign')):
            w, h, f, sw, copies = out[old_src]
            out[key + wood] = (w, h, f, sw, [(new_src % wood, r, fl, d) for _, r, fl, d in copies])
    return out


def report():
    ok = {}
    for tex in MOBS:
        sol, missing = solve(tex)
        if sol is None:
            print('%-30s skip: %s' % (tex, missing))
            continue
        copies, s = sol
        model, over, oname, nver, nnames, _ = MOBS[tex]
        old = image(over, oname)
        print('%-30s %d copies, boxes placed by likeness: %s' % (tex, len(copies), ['%s+%d,%d err %.0f' % a for a in missing]))
        ok[tex] = sol
        rebuild(image(nver, nnames[0]), copies, old.size).save('C:/Users/Radio/AppData/Local/Temp/claude/s/570375557455/scratchpad/mob-%s.png' % tex.replace('/', '_'))
        old.save('C:/Users/Radio/AppData/Local/Temp/claude/s/570375557455/scratchpad/mob-%s-old.png' % tex.replace('/', '_'))
    return ok


if __name__ == '__main__':
    report()
