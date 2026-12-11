"""Builds Backport Core's built-in enchantment pack from today's client or server jar.

- src/main/resources/backportcore_data/enchantment/<name>.json: today's vanilla enchantment files, unchanged, and
  index.txt listing them. They describe what the code already does (1.12.2's enchantments and the backports'), so a
  data pack's copy of a file changes only the values it changes (enchantment/ModernEnchantments).
- src/main/resources/data/minecraft/tags/enchantment/**: today's enchantment tags. An enchantment 1.12.2 lacks is an
  optional entry: a backport adds it, or the tag goes without.
- src/main/resources/data/minecraft/tags/item/enchantable/{crossbow,trident,mace,lunge}.json: the item tags of the
  backports' weapons, which tools/tags/make_vanilla_tags.py leaves out (1.12.2 has none of those items).

Usage (python -I; Windows paths):

    python -I tools/enchantments/make_builtin_enchantments.py <26.x client or server jar> .
"""
import json
import os
import sys
import zipfile

# 1.12.2's enchantments by today's name (sweeping_edge was "sweeping").
LEGACY = {
    'protection', 'fire_protection', 'feather_falling', 'blast_protection', 'projectile_protection', 'respiration',
    'aqua_affinity', 'thorns', 'depth_strider', 'frost_walker', 'binding_curse', 'sharpness', 'smite',
    'bane_of_arthropods', 'knockback', 'fire_aspect', 'looting', 'sweeping_edge', 'efficiency', 'silk_touch',
    'unbreaking', 'fortune', 'power', 'punch', 'flame', 'infinity', 'luck_of_the_sea', 'lure', 'mending',
    'vanishing_curse',
}

# Item tags of items 1.12.2 lacks: every entry optional (a backport's item, by today's name).
ITEM_TAGS = ['crossbow', 'trident', 'mace', 'lunge']


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(obj, f, indent=2, sort_keys=False)
        f.write('\n')


def optional(entry):
    name = entry if isinstance(entry, str) else entry.get('id')
    if name.startswith('#'):
        return entry
    path = name.split(':', 1)[1] if ':' in name else name
    if name.startswith('minecraft:') and path in LEGACY:
        return entry
    return {'id': name, 'required': False}


def main(jar, repo):
    res = os.path.join(repo, 'src', 'main', 'resources')
    out_defs = os.path.join(res, 'backportcore_data', 'enchantment')
    names = []
    with zipfile.ZipFile(jar) as z:
        for n in sorted(z.namelist()):
            if n.startswith('data/minecraft/enchantment/') and n.endswith('.json'):
                name = n[len('data/minecraft/enchantment/'):-5]
                write(os.path.join(out_defs, name + '.json'), json.loads(z.read(n)))
                names.append(name)
            elif n.startswith('data/minecraft/tags/enchantment/') and n.endswith('.json'):
                tag = json.loads(z.read(n))
                tag['values'] = [optional(v) for v in tag.get('values', [])]
                write(os.path.join(res, n.replace('/', os.sep)), tag)
            elif n.startswith('data/minecraft/tags/item/enchantable/') and n.endswith('.json'):
                name = n[len('data/minecraft/tags/item/enchantable/'):-5]
                if name in ITEM_TAGS:
                    tag = json.loads(z.read(n))
                    tag['values'] = [{'id': v, 'required': False} if isinstance(v, str) else v for v in tag['values']]
                    write(os.path.join(res, n.replace('/', os.sep)), tag)
    with open(os.path.join(out_defs, 'index.txt'), 'w', encoding='utf-8', newline='\n') as f:
        f.write('# Built-in enchantment pack: today\'s vanilla files (tools/enchantments/make_builtin_enchantments.py)\n')
        for name in names:
            f.write('minecraft:' + name + '\n')
    print('%d enchantments' % len(names))


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
