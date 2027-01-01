"""Adds the backports' own copies of vanilla's textures to the texture layers, as later versions redrew them.

    python -I tools/textures/family.py <folder with the backports' jars>

A backport ships a texture as the version it brings has it: Village & Pillage's white dye is 1.14's. When a later
backport is installed, vanilla's own textures move on with the layers (build.py), and so must these, or 12 of 16 dyes
look new and 4 look old. Run it after build.py, which writes the layers afresh, and after a backport adds textures.

Only block and item sprites: they are stitched one by one, so a new picture always fits the model. Only a texture
whose pixels are vanilla's of some version, under the same name: what a backport drew itself stays. Mobs, signs and
GUI sheets are left out, since a later version's may need its own model. LEFT_OUT has the rest, with the reason.
Files go to backportcore_packs/modern-<line>/assets/<backport>/..., which client.ModernTextures puts above the backports' jars.
"""
import io
import json
import os
import shutil
import sys
import zipfile

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from layers import REPO, Jar, pixel_hash  # noqa: E402
from png_rgba import keyed_to_rgba  # noqa: E402
from tables import EGG_LINE, JARS, LINES  # noqa: E402

PACKS = os.path.join(REPO, 'src', 'main', 'resources', 'backportcore_packs')
REPORT = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'family_report.txt')
FOLDERS = {'blocks': 'block', 'block': 'block', 'items': 'item', 'item': 'item'}

LEFT_OUT = {
    'item/leather_horse_armor': 'two layers since 1.21.11; the backport\'s model draws one',
}


def sprites(folder):
    """@return {(backport, its texture's path, vanilla's name): pixel hash} of the block and item sprites in the jars"""
    out = {}
    for name in sorted(os.listdir(folder)):
        if not name.endswith('.jar') or name.startswith('Backport-Core'):
            continue
        with zipfile.ZipFile(os.path.join(folder, name)) as z:
            for n in z.namelist():
                p = n.split('/')
                if len(p) == 5 and p[0] == 'assets' and p[1] != 'minecraft' and p[2] == 'textures' and p[3] in FOLDERS \
                        and p[4].endswith('.png'):
                    out[p[1], n, FOLDERS[p[3]] + '/' + p[4][:-4]] = pixel_hash(Image.open(io.BytesIO(z.read(n))).convert('RGBA'))
    return out


def fits(im, meta):
    w, h = im.size
    return h == w or h % w == 0 and meta is not None and 'animation' in json.loads(meta.decode('utf-8'))


def clean():
    """Takes out what an earlier run added."""
    for line, _ in LINES[1:]:
        d = os.path.join(PACKS, 'modern-' + line)
        index = os.path.join(d, 'index.txt')
        if not os.path.isfile(index):
            continue
        for domain in os.listdir(os.path.join(d, 'assets')):
            if domain != 'minecraft':
                shutil.rmtree(os.path.join(d, 'assets', domain))
        with open(index, encoding='utf-8') as f:
            keep = [l for l in f.read().splitlines() if l.startswith('assets/minecraft/')]
        write_index(d, keep)


def write_index(d, files):
    with open(os.path.join(d, 'index.txt'), 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(files) + '\n')


def main(folder):
    clean()
    shown = sprites(folder)
    known = set()  # the sprites seen as some version's: only these follow vanilla from then on
    report, left = [], set()
    for line, release in LINES:
        jar = Jar(release, JARS[release])
        files = {}
        for key, old in sorted(shown.items()):
            _, path, name = key
            if name not in jar.tex:
                continue
            new = jar.hash(name)
            if new == old:
                known.add(key)
            elif key in known:
                meta = jar.mcmeta(name)
                why = LEFT_OUT.get(name) or (None if fits(jar.image(name), meta) else 'no square picture and no animation')
                if why:
                    left.add('%-5s %s: %s' % (line, path, why))
                    continue
                files[path] = keyed_to_rgba(jar.png(name))
                if meta is not None:
                    files[path + '.mcmeta'] = meta
                shown[key] = new
                report.append('%-5s %s <- %s %s' % (line, path, release, name))
        jar.drop_images()
        if files:
            add(line, files)
    write_layers()
    with open(REPORT, 'w', encoding='utf-8', newline='\n') as f:
        f.write('# Written by family.py.\n\n## In the layers\n' + '\n'.join(report) + '\n\n## Left out\n' + '\n'.join(sorted(left)) + '\n')
    print('%d textures, %d left out' % (len(report), len(left)))


def add(line, files):
    d = os.path.join(PACKS, 'modern-' + line)
    for r, data in files.items():
        p = os.path.join(d, r)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        with open(p, 'wb') as f:
            f.write(data)
    index = os.path.join(d, 'index.txt')
    have = []
    if os.path.isfile(index):
        with open(index, encoding='utf-8') as f:
            have = f.read().splitlines()
    write_index(d, sorted(set(have) | set(files)))


def write_layers():
    """layers.txt as build.py writes it, with a line that has only backports' textures too"""
    path = os.path.join(PACKS, 'layers.txt')
    with open(path, encoding='utf-8') as f:
        head = f.readline()
    lines = []
    for line, _ in LINES[1:]:
        index = os.path.join(PACKS, 'modern-' + line, 'index.txt')
        if os.path.isfile(index) and os.path.getsize(index) > 1:
            lines.append(line)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        f.write(head + ''.join(line + '\n' for line in lines + [EGG_LINE]))


if __name__ == '__main__':
    main(sys.argv[1])
