"""OptiFine's default connected glass, rebuilt from each texture layer's own glass.

    python -I tools/textures/optifine_ctm.py                  adds the tiles to every layer that has glass
    python -I tools/textures/optifine_ctm.py --verify T B     rebuilds OptiFine's own tiles from 1.12.2's glass
                                                              (B: 1.12.2's textures/blocks) and compares them
                                                              with OptiFine's (T: its mcpatcher/ctm/default)

tools/modern-textures/generate.py (the 1.14 layer) and build.py (the later ones) call add() for each layer they
write, so the tiles never go stale.

Why: OptiFine's Connected Textures has built-in tiles for glass, the 16 stained glasses and their panes (the same
tiles; panes use them on their sides), bookshelves and sandstone, under assets/minecraft/mcpatcher/ctm/default/.
It uses them whenever the texture it would replace comes from the default pack, and it does not count a mod's
pack (Core's layers are one) as anything but the default. Its tiles are 1.12.2 art, so placed glass showed
1.12.2's streaks over our 1.14 glass. The tiles are ordinary atlas sprites read through the resource manager, so a
layer that has the same paths wins over OptiFine's: OptiFine's own .properties (which blocks, the 47-tile layout)
stay, only the pictures are ours. A resource pack the player picks that has its own glass still turns OptiFine's
default off, as it always did.

Each OptiFine glass tile is the glass texture with some of its one-pixel frame painted in the glass's inside color
(a side joined to the next block loses its frame). MASKS is that table, read from OptiFine HD U G5's tiles; --verify
shows it gives back exactly OptiFine's tiles from 1.12.2's glass. Bookshelves (tiles 12-15) and sandstone (66) are
hand-drawn and cannot be rebuilt by a rule, so a layer that changes those gets tiles that are just its own texture:
no joining, as in vanilla, and no 1.12.2 art.
"""
import io
import os
import shutil
import sys
from collections import Counter

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(os.path.dirname(HERE))
PACKS = os.path.join(REPO, 'src', 'main', 'resources', 'backportcore_packs')
BLOCKS = 'assets/minecraft/textures/blocks/'
CTM = 'assets/minecraft/mcpatcher/ctm/default/'

COLORS = 'white orange magenta light_blue yellow lime pink gray silver cyan purple blue brown green red black'.split()
# (folder under CTM, the texture its tiles are made from); the plain glass's tiles sit in CTM itself
GLASS = [('', 'glass')] + [('%d_glass_%s/' % (i, c), 'glass_' + c) for i, c in enumerate(COLORS)]
COPIES = [('12', 'bookshelf'), ('13', 'bookshelf'), ('14', 'bookshelf'), ('15', 'bookshelf'),
          ('66', 'sandstone_normal')]

# tile: frame pixels painted in the inside color; top and bottom rows left to right, left and right columns top to
# bottom ('#' painted). A 16x16 texture; the frame is scaled for larger ones.
MASKS = {
    0: ('................', '................', '................', '................'),
    1: ('................', '................', '................', '.##############.'),
    2: ('................', '................', '.##############.', '.##############.'),
    3: ('................', '................', '.##############.', '................'),
    4: ('................', '.##############.', '................', '.##############.'),
    5: ('................', '.##############.', '.##############.', '................'),
    6: ('.##############.', '.##############.', '................', '.##############.'),
    7: ('................', '.##############.', '.##############.', '.##############.'),
    8: ('.###############', '.##############.', '.##############.', '###############.'),
    9: ('.##############.', '.###############', '.##############.', '.###############'),
    10: ('###############.', '###############.', '################', '.##############.'),
    11: ('################', '.##############.', '###############.', '###############.'),
    16: ('................', '.##############.', '................', '................'),
    17: ('................', '.###############', '................', '.###############'),
    18: ('................', '################', '.###############', '.###############'),
    19: ('................', '###############.', '.###############', '................'),
    20: ('.##############.', '................', '................', '.##############.'),
    21: ('.##############.', '................', '.##############.', '................'),
    22: ('.##############.', '................', '.##############.', '.##############.'),
    23: ('.##############.', '.##############.', '.##############.', '................'),
    24: ('###############.', '.##############.', '###############.', '.##############.'),
    25: ('.##############.', '###############.', '.###############', '.##############.'),
    26: ('.##############.', '################', '.###############', '.###############'),
    27: ('.###############', '.###############', '.##############.', '################'),
    32: ('.##############.', '.##############.', '................', '................'),
    33: ('.###############', '.###############', '................', '################'),
    34: ('################', '################', '################', '################'),
    35: ('###############.', '###############.', '################', '................'),
    36: ('.##############.', '.###############', '................', '.###############'),
    37: ('................', '###############.', '.###############', '.##############.'),
    38: ('.###############', '.##############.', '................', '###############.'),
    39: ('................', '.###############', '.##############.', '.###############'),
    40: ('################', '###############.', '################', '###############.'),
    41: ('################', '.###############', '###############.', '################'),
    42: ('.###############', '###############.', '.###############', '###############.'),
    43: ('###############.', '.###############', '###############.', '.###############'),
    48: ('.##############.', '................', '................', '................'),
    49: ('.###############', '................', '................', '###############.'),
    50: ('################', '................', '###############.', '###############.'),
    51: ('###############.', '................', '###############.', '................'),
    52: ('.###############', '................', '.##############.', '###############.'),
    53: ('###############.', '.##############.', '###############.', '................'),
    54: ('###############.', '................', '###############.', '.##############.'),
    55: ('.##############.', '###############.', '.###############', '................'),
    56: ('###############.', '################', '################', '.###############'),
    57: ('.###############', '################', '.###############', '################'),
    58: ('.##############.', '.##############.', '.##############.', '.##############.'),
}


def painted(tile, size):
    """@return the pixels of a size x size tile painted in the inside color (the frame is size/16 thick)."""
    top, bottom, left, right = MASKS[tile]
    s = size // 16
    out = set()
    for i in range(16):
        for marks, at in ((top, lambda i: (i, 0)), (bottom, lambda i: (i, 15)),
                          (left, lambda i: (0, i)), (right, lambda i: (15, i))):
            if marks[i] == '#':
                x, y = at(i)
                out.update((x * s + dx, y * s + dy) for dx in range(s) for dy in range(s))
    return out


def inside_color(im):
    """@return the color most of the glass's inside has (clear for plain glass, the tint for stained glass)."""
    w, h = im.size
    s = w // 16
    px = im.load()
    return Counter(px[x, y] for x in range(s, w - s) for y in range(s, h - s)).most_common(1)[0][0]


def tiles(glass):
    """@return {tile: image} for one glass texture (only its first frame if it is animated)."""
    w = glass.size[0]
    glass = glass.crop((0, 0, w, w)) if glass.size[1] != w else glass
    if w % 16:
        raise ValueError('glass is %dx%d' % glass.size)
    fill = inside_color(glass)
    out = {}
    for n in MASKS:
        t = glass.copy()
        px = t.load()
        for p in painted(n, w):
            px[p] = fill
        out[n] = t
    return out


def png(im):
    b = io.BytesIO()
    im.save(b, 'PNG', optimize=True)
    return b.getvalue()


def add(layer_dir, files):
    """Writes the tiles for the glass, bookshelf and sandstone textures in files (a layer's paths) into layer_dir.

    @return the paths written, to go in the layer's index.txt
    """
    have = set(files)
    written = []

    def put(rel, data):
        p = os.path.join(layer_dir, rel)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        with open(p, 'wb') as f:
            f.write(data)
        written.append(rel)

    for folder, tex in GLASS:
        src = BLOCKS + tex + '.png'
        if src in have:
            with open(os.path.join(layer_dir, src), 'rb') as f:
                glass = Image.open(io.BytesIO(f.read())).convert('RGBA')
            for n, t in tiles(glass).items():
                put('%s%s%d.png' % (CTM, folder, n), png(t))
    for n, tex in COPIES:
        src = BLOCKS + tex + '.png'
        if src in have:
            with open(os.path.join(layer_dir, src), 'rb') as f:
                im = Image.open(io.BytesIO(f.read())).convert('RGBA')
            w = im.size[0]
            put('%s%s.png' % (CTM, n), png(im.crop((0, 0, w, w))))
    return written


def add_to_layer(name):
    """Rebuilds the tiles of one written layer (backportcore_packs/<name>) and its index.txt."""
    d = os.path.join(PACKS, name)
    index = os.path.join(d, 'index.txt')
    with open(index, encoding='utf-8') as f:
        lines = [l.strip() for l in f if l.strip()]
    files = [l for l in lines if not l.startswith(CTM)]
    shutil.rmtree(os.path.join(d, CTM), ignore_errors=True)
    written = add(d, files)
    if not written and len(files) == len(lines):
        return 0
    with open(index, 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(sorted(files + written)) + '\n')
    return len(written)


def verify(tiles_dir, blocks_dir):
    bad = 0
    for folder, tex in GLASS:
        glass = Image.open(os.path.join(blocks_dir, tex + '.png')).convert('RGBA')
        for n, t in tiles(glass).items():
            theirs = Image.open(os.path.join(tiles_dir, folder, '%d.png' % n)).convert('RGBA')
            if list(theirs.getdata()) != list(t.getdata()):
                print('differs:', folder + str(n))
                bad += 1
    print('%d of %d tiles differ from OptiFine\'s' % (bad, len(GLASS) * len(MASKS)))
    return bad == 0


def main():
    if '--verify' in sys.argv:
        i = sys.argv.index('--verify')
        sys.exit(0 if verify(sys.argv[i + 1], sys.argv[i + 2]) else 1)
    for name in sorted(os.listdir(PACKS)):
        if name.startswith('modern') and os.path.isfile(os.path.join(PACKS, name, 'index.txt')):
            n = add_to_layer(name)
            if n:
                print('%s: %d OptiFine tiles' % (name, n))


if __name__ == '__main__':
    main()
