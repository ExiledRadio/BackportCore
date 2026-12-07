"""GUI sheets 1.20.2 split into sprites, put back together in 1.12.2's layout from a pack's files (client.modernpacks).

1.20.2 moved most of the GUI into textures/gui/sprites/: whole sheets (icons, widgets, bars, toasts ...) went, and
container screens kept only their background. For each 1.12.2 sheet this finds where every 1.20.2 sprite sits in
1.20.1's sheet (same drawings, so an exact match) and what of the sheet 1.20.2's own file still holds. A pack's sheet
is then its 1.20.2+ background with its sprites on top at those places; whatever the pack has none of keeps the look
of the packs below it. lines() reports, per sheet, the share of 1.20.1's painted pixels the copies rebuild.
"""
import io
import json
import os
import sys
import zipfile

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from pack_mobs import JAR  # noqa: E402

JAR.setdefault('1.20.1', 'G:/MCDownloads/minecraft-1.20.1/client.jar')
OLD, NEW = '1.20.1', '1.20.2'
FORMAT = 18  # 1.20.2
T = 'assets/minecraft/textures/'

# 1.12.2 sheets (1.20.1 has them whole under the same name) and the sprite folders to look in first.
SHEETS = {
    'gui/icons': ['hud/', 'icon/', 'container/'], 'gui/widgets': ['widget/', 'hud/', 'icon/'], 'gui/bars': ['boss_bar/'],
    'gui/toasts': ['toast/'], 'gui/book': ['widget/'], 'gui/recipe_book': ['recipe_book/'],
    'gui/advancements/widgets': ['advancements/'], 'gui/advancements/tabs': ['advancements/'],
    'gui/resource_packs': ['transferable_list/'], 'gui/server_selection': ['server_list/', 'icon/'],
    'gui/world_selection': ['world_list/'], 'gui/spectator_widgets': ['spectator/'], 'gui/stream_indicator': [],
    'gui/container/stats_icons': ['statistics/', 'container/'], 'gui/container/creative_inventory/tabs': ['container/creative_inventory/'],
    'gui/container/anvil': ['container/anvil/'], 'gui/container/beacon': ['container/beacon/'],
    'gui/container/brewing_stand': ['container/brewing_stand/'], 'gui/container/crafting_table': ['recipe_book/'],
    'gui/container/enchanting_table': ['container/enchanting_table/'], 'gui/container/furnace': ['container/furnace/', 'recipe_book/'],
    'gui/container/horse': ['container/horse/'], 'gui/container/inventory': ['container/inventory/', 'recipe_book/', 'hud/'],
}
# Later names of a sprite of the same size: {1.20.2 sprite: [later names]}.
ALIASES = {'container/horse/armor_slot': ['container/slot'], 'container/horse/saddle_slot': ['container/slot'],
           'container/horse/llama_armor_slot': ['container/slot']}
# Sprites vanilla draws exactly as another one: tried last, so the place goes to the sprite 1.12.2 means there
# (1.20.2's slider is the disabled button's drawing, its unreachable server icon the unknown ping's).
AVOID = {'widget/slider', 'server_list/incompatible', 'server_list/unreachable', 'icon/ping_unknown'}
MIN_PIXELS = 6  # smaller sprites match too many places to tell


def zf(ver):
    return zipfile.ZipFile(JAR[ver])


def load(z, path):
    try:
        return np.array(Image.open(io.BytesIO(z.read(path))).convert('RGBA'), dtype=np.int16)
    except KeyError:
        return None


def sprites(z):
    out = {}
    for n in z.namelist():
        if n.startswith(T + 'gui/sprites/') and n.endswith('.png'):
            name = n[len(T + 'gui/sprites/'):-4]
            meta = None
            if n + '.mcmeta' in z.namelist():
                meta = json.loads(z.read(n + '.mcmeta'))
            if meta and 'animation' in meta:
                continue
            out[name] = load(z, n)
    return out


def places(sheet, sp):
    """@return [(x, y)] where sprite sp's painted pixels equal sheet's"""
    h, w = sp.shape[:2]
    H, W = sheet.shape[:2]
    if h > H or w > W:
        return []
    mask = sp[:, :, 3] > 0
    if mask.sum() < MIN_PIXELS:
        return []
    ys, xs = np.nonzero(mask)
    y0, x0 = ys[0], xs[0]
    first = sp[y0, x0]
    cand = np.argwhere(np.all(sheet[y0:H - h + 1 + y0, x0:W - w + 1 + x0] == first, axis=2))
    out = []
    for cy, cx in cand:
        win = sheet[cy:cy + h, cx:cx + w]
        if np.array_equal(win[mask], sp[mask]):
            out.append((int(cx), int(cy)))
    return out


def solve():
    zo, zn = zf(OLD), zf(NEW)
    sps = sprites(zn)
    out = {}
    for sheet, prefixes in SHEETS.items():
        old = load(zo, T + sheet + '.png')
        if old is None:
            continue
        base = load(zn, T + sheet + '.png')
        covered = np.zeros(old.shape[:2], bool)
        copies = []
        painted = old[:, :, 3] > 0
        if base is not None and base.shape == old.shape:
            same = np.all(base == old, axis=2) & painted
            covered |= same
            copies.append((sheet, (0, 0, old.shape[1], old.shape[0]), (0, 0), old.shape[1]))
        names = sorted(sps, key=lambda n: (n in AVOID, not any(n.startswith(p) for p in prefixes), 'blinking' in n, -sps[n].size, n))
        for n in names:
            sp = sps[n]
            for x, y in places(old, sp):
                h, w = sp.shape[:2]
                region = covered[y:y + h, x:x + w]
                m = sp[:, :, 3] > 0
                if region[m].all():
                    continue  # already rebuilt there
                covered[y:y + h, x:x + w] |= m
                copies.append(('|'.join('gui/sprites/' + a for a in [n] + ALIASES.get(n, [])), (0, 0, w, h), (x, y), w))
        share = covered[painted].mean() if painted.any() else 1.0
        out[sheet] = (old.shape[1], old.shape[0], copies, share)
    return out


def conversions(min_share=0.5):
    """@return {1.12.2 sheet: (width, height, format, base width, copies)} for sheets rebuilt well enough"""
    out = {}
    for sheet, (w, h, copies, share) in solve().items():
        if share >= min_share and copies:
            out[sheet] = (w, h, FORMAT, w, [(src, r, 'n', d, sw) for src, r, d, sw in copies])
    return out


if __name__ == '__main__':
    for sheet, (w, h, copies, share) in solve().items():
        print('%-45s %3dx%-3d %3d copies %5.1f%% rebuilt' % (sheet, w, h, len(copies), 100 * share))
