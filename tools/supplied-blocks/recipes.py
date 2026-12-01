#!/usr/bin/env python3
"""
recipes.py - writes the vanilla recipes of Backport Core's supplied blocks (supply/SuppliedRecipes) from today's jar.

    python -I tools/supplied-blocks/recipes.py <client.jar> [out file]

Keeps every crafting (shaped, shapeless) and smelting recipe of the jar whose result is a row of the supplied-block
table (src/main/resources/assets/backportcore/supplied/blocks.txt), and every item tag those recipes name, expanded.
Core resolves each ingredient at runtime (a supplied copy, its owner's block, 1.12.2's item, a family mod's item of
the same name, a tag's ore name) and adds a recipe only when all of them resolve.

Output (default src/main/resources/assets/backportcore/supplied/recipes.txt), tab-separated, today's ids without
"minecraft:"; an ingredient is an item, a #tag, or alternatives joined by ",":
  shaped     <recipe> <result> <count> <group> <row>|<row>|...  <char>=<ingredient> ...
  shapeless  <recipe> <result> <count> <group> <ingredient> ...
  smelting   <recipe> <result> <count> <xp> <ingredient>
  tag        <tag> <item>[,<item>...]
A group of "-" is none; a pattern space is "_".
"""
import json
import os
import sys
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
SUPPLIED = os.path.join(ROOT, 'src', 'main', 'resources', 'assets', 'backportcore', 'supplied')
RECIPE = 'data/minecraft/recipe/'
TAG = 'data/minecraft/tags/item/'


def short(name):
    return name[len('minecraft:'):] if name.startswith('minecraft:') else name


def rows():
    out = set()
    with open(os.path.join(SUPPLIED, 'blocks.txt'), encoding='utf-8') as f:
        for line in f:
            if line.strip() and not line.startswith('#'):
                out.add(line.split('\t', 1)[0])
    return out


def main(jar_path, out_path):
    z = zipfile.ZipFile(jar_path)
    names = set(z.namelist())
    supplied = rows()
    tags_used = set()

    def tag_items(tag, seen=None):
        seen = seen if seen is not None else set()
        if tag in seen or TAG + tag + '.json' not in names:
            return []
        seen.add(tag)
        items = []
        for v in json.loads(z.read(TAG + tag + '.json'))['values']:
            v = v['id'] if isinstance(v, dict) else v
            if v.startswith('#'):
                items += tag_items(short(v[1:]), seen)
            elif v.startswith('minecraft:'):
                items.append(short(v))
        return items

    def ingredient(v):
        if isinstance(v, list):
            return ','.join(ingredient(x) for x in v)
        if isinstance(v, dict):  # pre-1.21.2 form
            v = '#' + v['tag'] if 'tag' in v else v['item']
        if v.startswith('#'):
            tags_used.add(short(v[1:]))
            return '#' + short(v[1:])
        return short(v)

    lines = []
    kinds = {}
    for n in sorted(names):
        if not n.startswith(RECIPE) or not n.endswith('.json'):
            continue
        r = json.loads(z.read(n).decode('utf-8-sig'))
        kind = r.get('type', '')
        result = r.get('result')
        if not isinstance(result, dict):
            continue
        rid = short(result.get('id', result.get('item', '')))
        if rid not in supplied:
            continue
        count = str(result.get('count', 1))
        name = n[len(RECIPE):-len('.json')]
        group = r.get('group') or '-'
        if kind in ('minecraft:crafting_shaped', 'minecraft:crafting_shapeless', 'minecraft:smelting'):
            kinds[kind] = kinds.get(kind, 0) + 1
        if kind == 'minecraft:crafting_shaped':
            pattern = '|'.join(p.replace(' ', '_') for p in r['pattern'])
            keys = ['%s=%s' % (k, ingredient(v)) for k, v in sorted(r['key'].items())]
            lines.append('\t'.join(['shaped', name, rid, count, group, pattern] + keys))
        elif kind == 'minecraft:crafting_shapeless':
            lines.append('\t'.join(['shapeless', name, rid, count, group] + [ingredient(i) for i in r['ingredients']]))
        elif kind == 'minecraft:smelting':
            lines.append('\t'.join(['smelting', name, rid, count, str(r.get('experience', 0)), ingredient(r['ingredient'])]))
    for tag in sorted(tags_used):
        lines.append('\t'.join(['tag', tag, ','.join(sorted(set(tag_items(tag))))]))

    with open(out_path, 'w', encoding='utf-8', newline='\n') as f:
        f.write('# Vanilla recipes of Backport Core\'s supplied blocks, from client.jar by tools/supplied-blocks/recipes.py. Do not edit.\n')
        f.write('# shaped recipe result count group pattern key... | shapeless recipe result count group ingredient... |'
                ' smelting recipe result count xp ingredient | tag name items\n')
        for line in lines:
            f.write(line + '\n')
    made = {short(l.split('\t')[2]) for l in lines if not l.startswith('tag')}
    print('%d recipes (%s), %d tags; %d of %d rows have one' % (
        len(lines) - len(tags_used), ', '.join('%s %d' % (short(k), v) for k, v in sorted(kinds.items())),
        len(tags_used), len(made), len(supplied)))


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else os.path.join(SUPPLIED, 'recipes.txt'))
