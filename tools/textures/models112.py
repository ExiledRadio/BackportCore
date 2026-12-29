"""1.12.2's entity model boxes, read from the decompiled model classes: which parts of a texture a model draws.

boxes(model) -> [(u, v, dx, dy, dz)] for every addBox with literal sizes, after the class's parents (a field a subclass
assigns again replaces the parent's). faces(box) -> the six face rectangles of a box in the texture.
"""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
from minecraft_files import source_1122  # noqa: E402

MODELS = 'net/minecraft/client/model/'

NUM = r'(-?\d+(?:\.\d+)?)F?'
NEW = re.compile(r'(?:this\.)?([\w\[\]]+)\s*=\s*\(?new ModelRenderer\(this(?:,\s*(\d+),\s*(\d+))?\)')
OFFSET = re.compile(r'(?:this\.)?([\w\[\]]+)\.setTextureOffset\((\d+),\s*(\d+)\)')
BOX = re.compile(r'(?:this\.)?([\w\[\]]+)(?:\.setTextureOffset\((\d+),\s*(\d+)\))?\.addBox\(\s*' + NUM + r',\s*' + NUM + r',\s*'
                 + NUM + r',\s*(\d+),\s*(\d+),\s*(\d+)')
SIZE = re.compile(r'textureWidth\s*=\s*(\d+);|textureHeight\s*=\s*(\d+);|ModelBase\w*\(.*?\)\s*{|super\([^)]*?,\s*(\d+),\s*(\d+)\)')
CHAIN = re.compile(r'\.setTextureOffset\((\d+),\s*(\d+)\)\.addBox\(\s*' + NUM + r',\s*' + NUM + r',\s*' + NUM
                   + r',\s*(\d+),\s*(\d+),\s*(\d+)')


def _source(model):
    with open(os.path.join(source_1122(), MODELS, model + '.java'), encoding='utf-8') as f:
        return f.read()


def parent(model):
    m = re.search(r'class \w+ extends (\w+)', _source(model))
    return m.group(1) if m and os.path.exists(os.path.join(source_1122(), MODELS, m.group(1) + '.java')) and m.group(1) != 'ModelBase' else None


def binds(model, p):
    """@return {parameter of p's constructor: int} from model's super(...) call (ModelQuadruped's leg height)"""
    sig = re.search(r'public ' + p + r'\(([^)]*)\)', _source(p))
    call = re.search(r'super\(([^)]*)\)', _source(model))
    if not sig or not call:
        return {}
    names = [a.split()[-1] for a in sig.group(1).split(',') if a.strip()]
    args = [a.strip() for a in call.group(1).split(',')]
    return {n: a for n, a in zip(names, args) if re.fullmatch(r'\d+', a)}


def parts(model, bound=None):
    """@return ({field: [box]}, texture width, texture height)"""
    p = parent(model)
    fields, w, h = parts(p, binds(model, p)) if p else ({}, 64, 32)
    fields = {k: list(v) for k, v in fields.items()}
    src = _source(model)
    for name, value in (bound or {}).items():
        src = re.sub(r'(?<![\w.])' + name + r'(?![\w(])', value, src)
    m = re.search(r'textureWidth\s*=\s*(\d+)', src)
    w = int(m.group(1)) if m else w
    m = re.search(r'textureHeight\s*=\s*(\d+)', src)
    h = int(m.group(1)) if m else h
    m = re.search(r'setTextureSize\((\d+),\s*(\d+)\)', src)
    if m:
        w, h = int(m.group(1)), int(m.group(2))
    uv = {}
    for line in src.split(';'):
        n = NEW.search(line)
        if n:
            fields[n.group(1)] = []
            uv[n.group(1)] = (int(n.group(2) or 0), int(n.group(3) or 0))
        o = OFFSET.search(line)
        b = BOX.search(line)
        if b:
            name = b.group(1)
            if b.group(2) is not None:
                uv[name] = (int(b.group(2)), int(b.group(3)))
            elif o and o.group(1) == name:
                uv[name] = (int(o.group(2)), int(o.group(3)))
            u, v = uv.get(name, (0, 0))
            fields.setdefault(name, []).append((u, v, int(b.group(7)), int(b.group(8)), int(b.group(9))))
            # a chain of more setTextureOffset(..).addBox(..) on one line
            for c in list(CHAIN.finditer(line))[1:] if b.group(2) is not None else CHAIN.finditer(line[b.end():]):
                fields[name].append((int(c.group(1)), int(c.group(2)), int(c.group(6)), int(c.group(7)), int(c.group(8))))
        elif o:
            uv[o.group(1)] = (int(o.group(2)), int(o.group(3)))
    return fields, w, h


# Boxes built in loops, which the reader cannot follow: {model: [box]}.
EXTRA = {
    'ModelMagmaCube': [({2: 24, 3: 24}.get(i, 0), {2: 10, 3: 19}.get(i, i), 8, 1, 8) for i in range(8)],
}


def boxes(model):
    fields, w, h = parts(model)
    out = list(EXTRA.get(model, []))
    for bs in fields.values():
        for b in bs:
            if b not in out:
                out.append(b)
    return out, w, h


def faces(box):
    u, v, dx, dy, dz = box
    return {
        'up': (u + dz, v, dx, dz), 'down': (u + dz + dx, v, dx, dz),
        'west': (u, v + dz, dz, dy), 'north': (u + dz, v + dz, dx, dy),
        'east': (u + dz + dx, v + dz, dz, dy), 'south': (u + dz + dx + dz, v + dz, dx, dy)}


def coverage(model):
    """@return (width, height, set of (x, y)) the model draws"""
    bs, w, h = boxes(model)
    px = set()
    for b in bs:
        for (x, y, fw, fh) in faces(b).values():
            for yy in range(y, y + fh):
                for xx in range(x, x + fw):
                    if 0 <= xx < w and 0 <= yy < h:
                        px.add((xx, yy))
    return w, h, px


if __name__ == '__main__':
    import sys
    for m in sys.argv[1:]:
        bs, w, h = boxes(m)
        print(m, w, h, len(bs), bs[:12])
