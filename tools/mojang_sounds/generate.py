"""Writes src/main/resources/backportcore/mojang_sounds.txt: every sound file the family ships that is one of Mojang's
own files, byte for byte, with the Minecraft version whose asset index lists it.

Core reads that list at runtime and downloads those files from Mojang's servers (sound.client.MojangAssets).

    python -I tools/mojang_sounds/generate.py <work dir> <family jar or assets folder> ...

A folder argument is a resources folder (src/main/resources); a jar is read as it is. Indexes are fetched from
piston-meta.mojang.com into the work dir. VERSIONS is Core's pin: the first is the version the family's look
targets; the others are older releases whose recordings the backports ship (Mojang re-encoded them later).
"""
import hashlib
import json
import os
import sys
import urllib.request
import zipfile

VERSIONS = ["26.4", "1.21.11", "1.21.1"]
MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
OUT = os.path.join(os.path.dirname(__file__), "..", "..", "src", "main", "resources", "backportcore", "mojang_sounds.txt")


def fetch(url, path):
    if not os.path.exists(path):
        with urllib.request.urlopen(url) as r, open(path, "wb") as f:
            f.write(r.read())
    with open(path, "rb") as f:
        return json.load(f)


def files(src):
    """(namespace, path under sounds/, bytes) for every .ogg under assets/<ns>/sounds/."""
    if os.path.isdir(src):
        root = os.path.join(src, "assets")
        for ns in os.listdir(root):
            base = os.path.join(root, ns, "sounds")
            for d, _, names in os.walk(base):
                for n in names:
                    if n.endswith(".ogg"):
                        p = os.path.join(d, n)
                        with open(p, "rb") as f:
                            yield ns, os.path.relpath(p, base).replace(os.sep, "/"), f.read()
    else:
        with zipfile.ZipFile(src) as z:
            for i in z.infolist():
                parts = i.filename.split("/")
                if len(parts) > 3 and parts[0] == "assets" and parts[2] == "sounds" and i.filename.endswith(".ogg"):
                    yield parts[1], "/".join(parts[3:]), z.read(i)


def main():
    work = sys.argv[1]
    os.makedirs(work, exist_ok=True)
    manifest = fetch(MANIFEST, os.path.join(work, "manifest.json"))
    urls = {v["id"]: v["url"] for v in manifest["versions"]}
    owner = {}
    for v in VERSIONS:
        meta = fetch(urls[v], os.path.join(work, v + ".json"))
        index = fetch(meta["assetIndex"]["url"], os.path.join(work, "index-" + meta["assetIndex"]["id"] + ".json"))
        for name, o in index["objects"].items():
            if name.endswith(".ogg"):
                owner.setdefault(o["hash"], v)
    rows = {}
    skipped = {}
    for src in sys.argv[2:]:
        for ns, path, data in files(src):
            h = hashlib.sha1(data).hexdigest()
            if h in owner:
                rows[ns + "/" + path] = (owner[h], h, len(data))
            else:
                skipped[ns] = skipped.get(ns, 0) + 1
    with open(OUT, "w", newline="\n") as f:
        f.write("# Mojang's own sound files the backport family plays: version, SHA-1, size, namespace/path under sounds/.\n")
        f.write("# Written by tools/mojang_sounds/generate.py; pinned versions: " + " ".join(VERSIONS) + "\n")
        for key in sorted(rows):
            v, h, size = rows[key]
            f.write("%s %s %d %s\n" % (v, h, size, key))
    total = sum(r[2] for r in rows.values())
    print("%d files, %.1f MB; not Mojang's (kept in the jars): %s" % (len(rows), total / 1e6, skipped or "none"))


if __name__ == "__main__":
    main()
