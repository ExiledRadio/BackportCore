"""Writes assets/backportcore/worldgen/former.txt: what 26.4's world generation data no longer has, or has as something
else, as the last version that had it had it, for packs made for that version.

  python -I tools/datapacks/former.py <folder of <version>.zip, misode/mcmeta's data-json tags> <out file>

A line is as in vanilla.txt: a name, a space, its value without the quotes no one needs, ~ for minecraft:. A name 26.4
still has is followed by @ and the highest data pack format that meant this by it.
"""
import io
import json
import re
import sys
import zipfile

# The last version of each data pack format that matters, and its format.
VERSIONS = [("1.16.5", 6), ("1.17.1", 7), ("1.18.2", 9), ("1.19.2", 10), ("1.19.4", 12), ("1.20.1", 15), ("1.20.6", 41),
            ("1.21.1", 48), ("1.21.4", 61), ("1.21.5", 71), ("1.21.8", 81), ("1.21.10", 88), ("1.21.11", 94), ("26.1.2", 101),
            ("26.2", 107), ("26.3", 121), ("26.4", 129)]
FOLDERS = {"worldgen/configured_feature": "worldgen/feature", "worldgen/configured_carver": "worldgen/carver", "tags/blocks": "tags/block"}
WANTED = ["worldgen/feature", "worldgen/placed_feature", "worldgen/carver", "tags/worldgen/biome", "tags/worldgen/structure", "tags/block"]
PATH = re.compile(r"[^/]+/data/minecraft/((?:tags/)?worldgen/[a-z_]+|tags/blocks?)/(.+)\.json$")


def load(folder, version):
    out = {}
    with zipfile.ZipFile("%s/%s.zip" % (folder, version)) as z:
        for name in z.namelist():
            m = PATH.match(name)
            if m:
                out[FOLDERS.get(m[1], m[1]), m[2]] = json.loads(z.read(name))
    return out


def text(s):
    if s.startswith("minecraft:") and not re.search(r'[,:\]}"\\\n]', s[10:]):
        return "~" + s[10:]
    if s.startswith("#minecraft:") and not re.search(r'[,:\]}"\\\n]', s[11:]):
        return "#~" + s[11:]
    if s and s not in ("true", "false", "null") and not re.match(r'[-0-9{\["~]|#~', s) and not re.search(r'[,:\]}"\\\n]', s):
        return s
    return json.dumps(s)


def write(v):
    if isinstance(v, dict):
        return "{%s}" % ",".join("%s:%s" % (text(k), write(x)) for k, x in v.items())
    if isinstance(v, list):
        return "[%s]" % ",".join(write(x) for x in v)
    return text(v) if isinstance(v, str) else json.dumps(v)


def main():
    data = [(v, f, load(sys.argv[1], v)) for v, f in VERSIONS]
    today = data[-1][2]
    out = {k: {} for k in WANTED}
    for i, (version, number, files) in enumerate(data[:-1]):
        after = data[i + 1][2]
        for (folder, name), value in files.items():
            if folder not in out:
                continue
            then = after.get((folder, name))
            if then is None and (folder, name) not in today:
                out[folder][name] = value
            elif folder == "worldgen/feature" and then is not None and then["type"] != value["type"]:
                out[folder]["%s@%d" % (name, number)] = value
    with io.open(sys.argv[2], "w", encoding="utf-8", newline="\n") as f:
        for folder in WANTED:
            f.write("= %s\n" % folder)
            for name in sorted(out[folder]):
                f.write("%s %s\n" % (name, write(out[folder][name])))
    print({k: len(v) for k, v in out.items()})


main()
