"""Drafts the Varied Commodities skirt trim pictures (40 x 9, the skirt unrolled, its front in the middle) from each
pattern's vanilla leggings texture: the waistband (the leggings body box's bottom rows) along the top, the legs' motif
along the hem. A draft is a starting point; the shipped pictures are reviewed (and hand-edited) in game.

Usage: python -I skirt_draft.py <out dir> <leggings texture dir>... (the first directory holding <pattern>_leggings.png
wins). Writes <out dir>/<pattern>.png.
"""
import os
import sys

from PIL import Image

PATTERNS = ["coast", "dune", "eye", "host", "raiser", "rib", "sentry", "shaper", "silence", "snout", "spire", "tide",
            "vex", "ward", "wayfinder", "wild", "bolt", "flow"]
W, H, QUARTER = 40, 9, 10


def column(img, u, rows):
    return [img.getpixel((u, v)) for v in rows]


def ring_body(img, rows):
    """The leggings body box around, as seen from the front: side, front, side, back (24 columns)."""
    return [column(img, u, rows) for u in range(16, 40)]


def ring_legs(img, rows):
    """Both legs around: right outer, right front, left front, left outer, left back, right back (the left leg is the
    right one mirrored)."""
    r = lambda us: [column(img, u, rows) for u in us]
    return (r(range(0, 4)) + r(range(4, 8)) + r(range(7, 3, -1)) + r(range(3, -1, -1))
            + r(range(15, 11, -1)) + r(range(12, 16)))


def solid(px):
    return px[3] >= 128


def widen(cols, n, before, after):
    """cols to n columns, centered; a padding texel is set where the edge texel and the neighbour's touching texel
    on that row both are (a line runs on), else clear."""
    pad = n - len(cols)
    left, right = pad // 2, pad - pad // 2
    clear = (0, 0, 0, 0)
    out = []
    for i in range(left):
        out.append([cols[0][y] if solid(cols[0][y]) and solid(before[y]) else clear for y in range(len(cols[0]))])
    out += cols
    for i in range(right):
        out.append([cols[-1][y] if solid(cols[-1][y]) and solid(after[y]) else clear for y in range(len(cols[0]))])
    return out


def unroll(ring):
    """A 24-column ring (side 4, front 8, side 4, back 8) to 40 columns with the front in the middle."""
    side_a, front, side_b, back = ring[0:4], ring[4:12], ring[12:16], ring[16:24]
    back1, back2 = back[:4], back[4:]
    q_back2 = widen(back2, 5, back1[-1], side_a[0])
    q_a = widen(side_a, QUARTER, back2[-1], front[0])
    q_front = widen(front, QUARTER, side_a[-1], side_b[0])
    q_b = widen(side_b, QUARTER, front[-1], back1[0])
    q_back1 = widen(back1, 5, side_b[-1], back2[0])
    return q_back2 + q_a + q_front + q_b + q_back1


def bbox_rows(cols):
    rows = [y for y in range(len(cols[0])) if any(solid(c[y]) for c in cols)]
    return (rows[0], rows[-1]) if rows else None


def draft(img):
    belt = unroll(ring_body(img, range(16, 32)))
    legs = unroll(ring_legs(img, range(16, 32)))
    out = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    b = bbox_rows(belt)
    top = 0
    if b:
        lo, hi = b
        hi = min(hi, lo + 4)
        for x in range(W):
            for i, y in enumerate(range(lo, hi + 1)):
                if solid(belt[x][y]):
                    out.putpixel((x, i), belt[x][y])
        top = hi - lo + 2
    l = bbox_rows(legs)
    if l:
        lo, hi = l
        room = H - top
        if hi - lo + 1 > room:
            lo = hi - room + 1
        start = H - (hi - lo + 1)
        for x in range(W):
            for i, y in enumerate(range(lo, hi + 1)):
                if solid(legs[x][y]) and out.getpixel((x, start + i))[3] == 0:
                    out.putpixel((x, start + i), legs[x][y])
    return out


def main():
    out_dir, sources = sys.argv[1], sys.argv[2:]
    os.makedirs(out_dir, exist_ok=True)
    for p in PATTERNS:
        for d in sources:
            f = os.path.join(d, p + "_leggings.png")
            if os.path.exists(f):
                draft(Image.open(f).convert("RGBA")).save(os.path.join(out_dir, p + ".png"))
                break
        else:
            print("no leggings texture for", p)


if __name__ == "__main__":
    main()
