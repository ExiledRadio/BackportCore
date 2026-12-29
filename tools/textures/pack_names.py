"""Builds the tables Core uses to read resource packs made for 1.13 and later (client.modernpacks).

    python -I tools/textures/pack_names.py

Writes src/main/resources/assets/backportcore/structure/:
  texture_names.txt  every 1.12.2 texture, with the names later release lines gave it and whether that line's file
                     still fits 1.12.2's models and UVs (build.misfit, the check the texture layers use)
  texture_layouts.txt  1.15's chests rebuilt in 1.12.2's layout (pack_layouts.py, checked against 1.14.4) and its
                     banner and shield pattern masks read as 1.12.2's
  sound_names.txt    sound events later versions renamed, today's name -> 1.12.2's, paired by their sound files

Texture names come from layers.follow (generate.py's 1.12.2 -> 1.14.4 names, then tables.RENAMES line by line).
Sound names come from the sounds.json of each asset index in INDEXES.
"""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from layers import REPO, ATLAS, load_jars, follow  # noqa: E402
from build import misfit, without_sprites, prefixed  # noqa: E402
from tables import ACCEPT, LINES, JARS  # noqa: E402
from minecraft_files import assets  # noqa: E402
from generate import LAYOUT_ONLY_115  # noqa: E402  (chests, the dragon, banner and shield patterns)
import pack_layouts  # noqa: E402
import pack_mobs  # noqa: E402
import pack_gui  # noqa: E402
import models112  # noqa: E402

# Pattern masks 1.15 made white with the opacity in alpha; 1.12.2 reads the opacity from red.
MASKS = ('entity/banner/', 'entity/shield/')

OUT = os.path.join(REPO, 'src', 'main', 'resources', 'assets', 'backportcore', 'structure')

# Never served from a modern pack, whatever its layout: (1.12.2 name or folder/, why).
PACK_EXCLUDE = [
    ('entity/villager/', 'villagers: 1.14 split them into biome and profession layers; Village & Pillage draws its own'),
    ('entity/zombie_villager/', 'zombie villagers: as villagers'),
    ('entity/zombie/zombie_villager', 'zombie villagers: as villagers'),
    ('entity/horse/', 'horses: Core picks the 1.14 or 1.12.2 model from which pack serves them (horse.client.HorseLook)'),
    ('blocks/water_', 'water: grayscale since 1.13, tinted by a per-biome water color 1.12.2 does not have'),
]

# Mob textures checked against the faces 1.12.2's model draws (models112) instead of the whole sheet: later lines
# cleared filler and hidden faces 1.12.2's sheets painted, which the whole-sheet check reads as parts moved.
MODEL_OF = {
    'entity/spider/spider': 'ModelSpider', 'entity/spider/cave_spider': 'ModelSpider',
    'entity/wither/wither': 'ModelWither', 'entity/wither/wither_invulnerable': 'ModelWither',
    'entity/skeleton/skeleton': 'ModelSkeleton', 'entity/guardian': 'ModelGuardian', 'entity/guardian_elder': 'ModelGuardian',
    'entity/iron_golem': 'ModelIronGolem', 'entity/bat': 'ModelBat', 'entity/illager/evoker': 'ModelIllager',
    'entity/illager/vindicator': 'ModelIllager', 'entity/illager/vex': 'ModelVex', 'entity/illager/vex_charging': 'ModelVex',
    'entity/sheep/sheep': 'ModelSheep2', 'entity/sheep/sheep_fur': 'ModelSheep1', 'entity/blaze': 'ModelBlaze',
    'entity/minecart': 'ModelMinecart', 'entity/bear/polarbear': 'ModelPolarBear', 'entity/armorstand/wood': 'ModelArmorStand',
    'entity/llama/llama_gray': 'ModelLlama', 'entity/bed/red': 'ModelBed', 'entity/witch': 'ModelWitch',
    'entity/sign': 'ModelSign', 'entity/zombie_pigman': 'ModelZombie', 'entity/slime/magmacube': 'ModelMagmaCube',
    'entity/cow/cow': 'ModelCow', 'entity/cow/mooshroom': 'ModelCow', 'entity/pig/pig': 'ModelPig', 'entity/pig/pig_saddle': 'ModelPig',
    'models/armor/chainmail_layer_1': 'ModelBiped', 'models/armor/chainmail_layer_2': 'ModelBiped',
    'models/armor/leather_layer_1_overlay': 'ModelBiped',
}
for _c in ('black', 'brown', 'caerbannog', 'gold', 'salt', 'toast', 'white', 'white_splotched'):
    MODEL_OF['entity/rabbit/' + _c] = 'ModelRabbit'
MODEL_LOST_MAX = 0.02
# More of the drawn faces may be blank, after a look: {1.12.2 name: (share, why)}.
MODEL_LOST_OK = {
    'entity/guardian': (0.35, "blank only on body faces the spikes' plates and side fins cover"),
    'entity/illager/evoker': (0.15, "blank only at the hat (32, 0), which 1.12.2's illager model never shows"),
    'entity/illager/vindicator': (0.15, 'as the evoker: the hidden hat'),
    'entity/minecart': (0.16, '1.18 cleared the contents plane (44, 10): the cart shows no floor patch inside'),
    'entity/armorstand/wood': (0.12, "1.19.3 trimmed the base plate's edges"),
    'entity/slime/magmacube': (0.05, 'a few edge pixels of the segments cleared in 1.20'),
    'entity/pig/pig_saddle': (0.2, 'a smaller saddle drawing'),
    'models/armor/chainmail_layer_1': (0.12, 'chain mesh: the holes are the drawing'),
    'models/armor/chainmail_layer_2': (0.65, 'chain mesh: the holes are the drawing'),
}
_coverage = {}


def model_misfit(o, old_im, new_im):
    """@return why new_im does not fit 1.12.2's model of o, or None"""
    if o not in _coverage:
        _coverage[o] = models112.coverage(MODEL_OF[o])
    mw, mh, px = _coverage[o]
    ow, oh = old_im.size
    w, h = new_im.size
    if ow * h != oh * w:
        return "size %dx%d does not scale to 1.12.2's %dx%d (new UV layout)" % (w, h, ow, oh)
    old_im, new_im = old_im.convert('RGBA'), new_im.convert('RGBA').resize((ow, oh), 0)
    pts = [(x * ow // mw, y * oh // mh) for x, y in px]
    pts = [p for p in pts if old_im.getpixel(p)[3]]
    lost = sum(1 for p in pts if not new_im.getpixel(p)[3]) / max(1, len(pts))
    if lost > MODEL_LOST_OK.get(o, (MODEL_LOST_MAX,))[0]:
        return "%.0f%% of the faces 1.12.2's model draws are blank now" % (100 * lost)
    return None


INDEXES = ['1.14', '1.15', '1.16', '1.18', '5', '17', '26', '29', '32', '34']


def pack_format(jar_path):
    import zipfile
    v = json.loads(zipfile.ZipFile(jar_path).read('version.json'))
    pv = v['pack_version']
    if isinstance(pv, int):
        return pv
    return pv.get('resource', pv.get('resource_major'))


def textures():
    jars = load_jars()
    old = jars['1.12.2']
    steps = follow(jars)
    lines = [line for line, _ in LINES]
    names = {}  # 1.12.2 name -> {modern name: ['.'] * len(lines)}
    for i, (line, cur, _) in enumerate(steps):
        jar = jars[line]
        for o, n in cur.items():
            marks = names.setdefault(o, {}).setdefault(n, ['.'] * len(lines))
            if prefixed(o, PACK_EXCLUDE) is not None:
                marks[i] = '-'
                continue
            if o.startswith(ATLAS):
                marks[i] = '+'
                continue
            if i > 0 and o.startswith(MASKS):
                marks[i] = '+'  # 1.15's white masks: read back as 1.12.2's gray ones (texture_layouts.txt)
                continue
            if i > 0 and o.startswith(LAYOUT_ONLY_115) and o not in ('entity/enderdragon/dragon_eyes',
                                                                  'entity/enderdragon/dragon_fireball'):
                marks[i] = '-'  # re-laid-out for 1.15's renderer: chests are rebuilt (texture_layouts.txt), the dragon is not
                continue
            try:
                if o in MODEL_OF:
                    why = model_misfit(o, old.image(o), jar.image(n))
                else:
                    why = misfit(o, without_sprites(o, old.image(o)), without_sprites(o, jar.image(n)), jar.mcmeta(n))
            except Exception as e:  # an unreadable image fits nothing
                why = str(e)
            marks[i] = '+' if why is None or (line, o) in ACCEPT else '-'
        jar.drop_images()
    out = ['# Every 1.12.2 texture by the names later lines gave it, newest first. Written by tools/textures/pack_names.py.',
           '# name|marks: one mark per line below; + the file fits 1.12.2, - it has the name but does not fit (or is never',
           '# taken from a modern pack: PACK_EXCLUDE), . absent. A 1.12.2 name no line uses is read from the pack as is.',
           'lines ' + ' '.join('%s:%d' % (line, pack_format(JARS[rel])) for line, rel in LINES)]
    for o in sorted(names):
        toks = ['%s|%s' % (n, ''.join(marks)) for n, marks in
                sorted(names[o].items(), key=lambda kv: -max(i for i, c in enumerate(kv[1]) if c != '.'))]
        out.append(o + ' ' + ' '.join(toks))
    return out


def sounds_json(index):
    with open(os.path.join(assets(), 'indexes', '%s.json' % index)) as f:
        h = json.load(f)['objects']['minecraft/sounds.json']['hash']
    with open(os.path.join(assets(), 'objects', h[:2], h), encoding='utf-8') as f:
        return json.load(f)


def files(event):
    out = []
    for s in event.get('sounds', []):
        out.append(s if isinstance(s, str) else s.get('name'))
    return tuple(sorted(set(out)))


def sounds():
    old = sounds_json('1.12')
    by_files = {}
    for name, ev in old.items():
        by_files.setdefault(files(ev), []).append(name)
    renames, unpaired = {}, set()
    for index in INDEXES:
        for name, ev in sounds_json(index).items():
            if name in old or name in renames:
                continue
            same = by_files.get(files(ev), [])
            if len(same) == 1 and files(ev):
                renames[name] = same[0]
            else:
                unpaired.add(name)
    out = ['# Sound events later versions renamed: today\'s name, 1.12.2\'s. Written by tools/textures/pack_names.py from',
           '# the sounds.json of each version, paired where both name exactly the same sound files.']
    out += ['%s %s' % kv for kv in sorted(renames.items())]
    return out


def save(name, lines):
    with open(os.path.join(OUT, name), 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(lines) + '\n')
    print('%s: %d lines' % (name, len(lines)))


def layouts():
    bad = pack_layouts.verify(JARS['1.14.4'], JARS['1.15.2'])
    if bad:
        raise SystemExit('pack_layouts does not rebuild 1.14.4: ' + ', '.join(bad))
    return pack_layouts.lines(pack_mobs.conversions(), pack_gui.conversions()) + ['mask %s 1.15' % m for m in MASKS]


if __name__ == '__main__':
    save('texture_layouts.txt', layouts())
    save('sound_names.txt', sounds())
    save('texture_names.txt', textures())
