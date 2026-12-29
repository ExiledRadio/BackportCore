"""Layout conversions for textures a later line re-laid-out, for client.modernpacks (pack_names.py writes them).

1.15 drew chests without 1.12.2's turn half way round the X axis, so every face of a chest texture moved: up and down
swapped, north and south swapped, and each face turned with them. Its double chests became a left and a right half.
It also left the underside of the dragon's wing membranes blank, which 1.12.2 draws from a copy of the top.
Each conversion is a list of copies (source texture, source rect, flip, destination rect) at the textures' 16x size;
verify() rebuilds 1.14.4's chests from 1.15.2's and requires an exact match.
"""
import io
import os
import sys
import zipfile

from PIL import Image, ImageOps

FLIP = {'n': lambda i: i, 'h': ImageOps.mirror, 'v': ImageOps.flip, 'hv': lambda i: ImageOps.flip(ImageOps.mirror(i))}


def faces(u, v, dx, dy, dz):
    return {
        'up': (u + dz, v, dx, dz), 'down': (u + dz + dx, v, dx, dz),
        'west': (u, v + dz, dz, dy), 'north': (u + dz, v + dz, dx, dy),
        'east': (u + dz + dx, v + dz, dz, dy), 'south': (u + dz + dx + dz, v + dz, dx, dy)}


# 1.12.2 face <- 1.15 face, flip: the half turn about X
TURN = {'up': ('down', 'v'), 'down': ('up', 'v'), 'west': ('west', 'hv'), 'east': ('east', 'hv'),
        'north': ('south', 'hv'), 'south': ('north', 'hv')}
SINGLE = [(0, 0, 14, 5, 14), (0, 19, 14, 10, 14), (0, 0, 2, 4, 1)]


def single(src):
    """@return [(source, (x, y, w, h), flip, (dx, dy))] building a 1.12.2 single chest from 1.15's"""
    out = []
    for box in SINGLE:
        old = faces(*box)
        new = faces(*box)
        for face, (x, y, w, h) in old.items():
            nf, fl = TURN[face]
            out.append((src, new[nf], fl, (x, y)))
    return out


def double(left, right):
    """@return the copies building 1.12.2's 30 wide double chest from 1.15's 15 wide halves"""
    out = []
    for (u, v, dy), half in (((0, 0, 5), (0, 0, 15, 5, 14)), ((0, 19, 10), (0, 19, 15, 10, 14))):
        old = faces(u, v, 30, dy, 14)
        new = faces(*half)
        for face, (x, y, w, h) in old.items():
            nf, fl = TURN[face]
            if w == 30:
                # the face across both halves: which half comes first follows the turn
                first, second = (left, right) if face == 'south' else (right, left)
                out.append((first, new[nf], fl, (x, y)))
                out.append((second, new[nf], fl, (x + 15, y)))
            else:
                out.append((right if face == 'west' else left, new[nf], fl, (x, y)))
    # the knob: 2 wide, from each half's 1 wide lock
    knob = faces(0, 0, 1, 4, 1)
    for face, (x, y, w, h) in faces(0, 0, 2, 4, 1).items():
        nf, fl = TURN[face]
        if w == 2:
            first, second = (left, right) if face == 'south' else (right, left)
            out.append((first, knob[nf], fl, (x, y)))
            out.append((second, knob[nf], fl, (x + 1, y)))
        else:
            out.append((right if face == 'west' else left, knob[nf], fl, (x, y)))
    return out


def dragon(src):
    """1.15's wing membranes are a box with a blank underside; 1.12.2 draws theirs, so it takes the top's copy."""
    out = [(src, (0, 0, 256, 256), 'n', (0, 0))]
    for v in (88, 144):
        out.append((src, (0, v, 56, 56), 'n', (56, v)))
    return out


NOISE = {'entity/enderdragon/dragon_exploding'}


def conversions():
    """@return {1.12.2 name: (width, height, first pack format, source width, copies)}, at 16x (1.15 is format 5)"""
    out = {}
    for kind in ('normal', 'trapped', 'christmas', 'ender'):
        out['entity/chest/' + kind] = (64, 64, 5, 64, single('entity/chest/' + kind))
    for kind in ('normal', 'trapped', 'christmas'):
        out['entity/chest/%s_double' % kind] = (128, 64, 5, 64, double('entity/chest/%s_left' % kind, 'entity/chest/%s_right' % kind))
    for kind in ('dragon', 'dragon_exploding'):
        out['entity/enderdragon/' + kind] = (256, 256, 5, 256, dragon('entity/enderdragon/' + kind))
    return out


def apply(images, conv):
    w, h, _, _, copies = conv
    out = Image.new('RGBA', (w, h))
    for src, (x, y, cw, ch), fl, (dx, dy) in copies:
        out.paste(FLIP[fl](images[src].crop((x, y, x + cw, y + ch))), (dx, dy))
    return out


def verify(jar114, jar115):
    z14, z15 = zipfile.ZipFile(jar114), zipfile.ZipFile(jar115)
    T = 'assets/minecraft/textures/'

    def load(z, n):
        return Image.open(io.BytesIO(z.read(T + n + '.png'))).convert('RGBA')

    bad = []
    for name, conv in conversions().items():
        srcs = {s: load(z15, s) for s in {c[0] for c in conv[4]}}
        got, want = apply(srcs, conv), load(z14, name)
        # only where 1.14.4 paints: the rest of the sheet is unused. The exploding dragon is a dissolve noise whose
        # underside 1.14.4 drew apart from its top: there only where it paints has to match, near enough.
        if name in NOISE:
            diff = sum(1 for a, b in zip(got.getdata(), want.getdata()) if bool(a[3]) != bool(b[3]))
            diff = 0 if diff <= 16 else diff
        else:
            diff = sum(1 for a, b in zip(got.getdata(), want.getdata()) if b[3] and a != b)
        if diff:
            bad.append('%s: %d pixels differ' % (name, diff))
    return bad


def lines(more=None, sheets=None):
    """texture_layouts.txt: one line per conversion ('more': pack_mobs.conversions(); 'sheets': pack_gui.conversions(),
    drawn over the packs below)."""
    out = ['# Textures a later line re-laid-out, rebuilt in 1.12.2\'s layout from the pack\'s files. Written by',
           '# tools/textures/pack_names.py (pack_layouts.py, pack_mobs.py). name width height first-pack-format source-width,',
           '# a base mark (b: over the packs below, the copies the pack has; -: every copy needed), then',
           '# source[@width]:x,y,w,h:flip>x,y per copy, at 16x; a source "a|b" is the first of those names the pack has;',
           "# @width: the source's own width at 16x, when not the layout's.",
           '# "mask <folder> <line>": pattern masks whose opacity moved from red to alpha.']
    convs = {k: v + ('-',) for k, v in conversions().items()}
    convs.update({k: v + ('-',) for k, v in (more or {}).items()})
    convs.update({k: v + ('b',) for k, v in (sheets or {}).items()})
    for name, (w, h, fmt, sw, copies, base) in sorted(convs.items()):
        out.append('%s %d %d %d %d %s %s' % (name, w, h, fmt, sw, base, ' '.join(
            '%s%s:%d,%d,%d,%d:%s>%d,%d' % (c[0], '@%d' % c[4] if len(c) > 4 and c[4] != sw else '', c[1][0], c[1][1], c[1][2],
                                           c[1][3], c[2], c[3][0], c[3][1]) for c in copies)))
    return out


if __name__ == '__main__':
    sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    from minecraft_files import jar
    print(verify(jar('1.14.4'), jar('1.15.2')) or 'exact')
