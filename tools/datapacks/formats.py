#!/usr/bin/env python3
"""Data pack format table from Mojang's jars.

Reads every client or server jar under a folder (default the one in MC_JARS, two folders deep), takes the
version and data pack format from its version.json, and lists the data folders each version's
data/minecraft/ holds (registries and file types). Prints the table Core's datapack.PackFormats keeps by hand,
with the folders each format adds and drops, so a new Minecraft release means: rerun, compare, add the row and
the adapters for what changed.

    python tools/datapacks/formats.py                 # markdown table to stdout
    python tools/datapacks/formats.py --java          # rows for PackFormats.java
    python tools/datapacks/formats.py --json out.json # everything, for other tools
    python tools/datapacks/formats.py --root <folder>  # another folder of jars

Only reads the jars; writes nothing unless --json is given.
"""

import argparse
import json
import os
import re
import sys
import zipfile

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import minecraft_files  # noqa: E402

JAR_NAMES = ("client.jar", "server.jar")


def find_jars(root):
    """Yield client/server jars at most two folders below root (one per version folder, client first)."""
    for top in sorted(os.listdir(root)):
        folder = os.path.join(root, top)
        if not os.path.isdir(folder):
            continue
        for name in JAR_NAMES:
            path = os.path.join(folder, name)
            if os.path.isfile(path):
                yield path
                break


def data_format(pack_version):
    """version.json's pack_version: an int (old), {data, resource}, or {data_major, data_minor, ...}."""
    if isinstance(pack_version, int):
        return (pack_version, 0)
    if "data_major" in pack_version:
        return (pack_version["data_major"], pack_version.get("data_minor", 0))
    if "data" in pack_version:
        return (pack_version["data"], 0)
    return None


FOLDER_DEPTH = {"worldgen": 2, "tags": 2}


def data_folders(zf):
    """The type folders under data/minecraft/ (worldgen/x and tags/x two deep), sorted."""
    out = set()
    for name in zf.namelist():
        if not name.startswith("data/minecraft/") or name.endswith("/"):
            continue
        parts = name[len("data/minecraft/"):].split("/")
        if len(parts) < 2:
            continue
        depth = FOLDER_DEPTH.get(parts[0], 1)
        if len(parts) > depth:
            out.add("/".join(parts[:depth]))
        else:
            out.add(parts[0])
    return sorted(out)


def read_jar(path):
    try:
        with zipfile.ZipFile(path) as zf:
            try:
                info = json.loads(zf.read("version.json"))
            except KeyError:
                return None
            fmt = data_format(info.get("pack_version", {}))
            if fmt is None:
                return None
            return {
                "version": info.get("id") or info.get("name"),
                "format": fmt,
                "stable": info.get("stable", True),
                "jar": path.replace("\\", "/"),
                "folders": data_folders(zf),
            }
    except (zipfile.BadZipFile, OSError, ValueError) as e:
        print("skipped %s: %s" % (path, e), file=sys.stderr)
        return None


def version_key(v):
    """Sort key for 1.20.1, 1.21.11, 26.3, 26.4-pre-1 (pre-releases before their release)."""
    m = re.match(r"^(\d+(?:\.\d+)*)(?:-(pre|rc)-?(\d+))?", v)
    if not m:
        return ((9999,), 0, 0)
    nums = tuple(int(x) for x in m.group(1).split("."))
    stage = {"pre": 0, "rc": 1}.get(m.group(2), 2)
    return (nums, stage, int(m.group(3) or 0))


def fmt_text(f):
    return str(f[0]) if f[1] == 0 and f[0] < 82 else "%d.%d" % f


def build(root):
    rows = [r for r in (read_jar(p) for p in find_jars(root)) if r]
    rows.sort(key=lambda r: version_key(r["version"]))
    # One entry per format: first and last version seen, folders of the newest jar of that format.
    formats = []
    for r in rows:
        if formats and formats[-1]["format"] == r["format"]:
            formats[-1]["last"] = r["version"]
            formats[-1]["folders"] = r["folders"] or formats[-1]["folders"]
            formats[-1]["jars"].append(r["jar"])
        else:
            formats.append({"format": r["format"], "first": r["version"], "last": r["version"],
                            "stable": r["stable"], "folders": r["folders"], "jars": [r["jar"]]})
    prev = []
    for f in formats:
        if not f["folders"]:
            # A jar without data/ (stripped or repackaged): nothing to compare.
            f["added"] = f["removed"] = []
            f["note"] = "jar has no data/minecraft"
            continue
        f["added"] = sorted(set(f["folders"]) - set(prev))
        f["removed"] = sorted(set(prev) - set(f["folders"]))
        prev = f["folders"]
    return formats


def short(names, limit=12):
    if len(names) <= limit:
        return ", ".join(names)
    return ", ".join(names[:limit]) + ", ... (%d more)" % (len(names) - limit)


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    ap.add_argument("--root", help="folder of jars, in place of MC_JARS")
    ap.add_argument("--java", action="store_true", help="print rows for PackFormats.java")
    ap.add_argument("--json", metavar="FILE", help="write everything as JSON")
    args = ap.parse_args()
    formats = build(args.root or minecraft_files.jars())
    if args.json:
        with open(args.json, "w", encoding="utf-8", newline="\n") as out:
            json.dump(formats, out, indent=2)
    if args.java:
        for f in formats:
            print('            row(%d, %d, "%s"),' % (f["format"][0], f["format"][1], f["first"]))
        return
    print("| Format | Versions | Folders added | Folders dropped |")
    print("|---|---|---|---|")
    for f in formats:
        versions = f["first"] if f["first"] == f["last"] else f["first"] + " - " + f["last"]
        added = f.get("note") or short(f["added"])
        print("| %s | %s | %s | %s |" % (fmt_text(f["format"]), versions, added, short(f["removed"])))


if __name__ == "__main__":
    main()
