#!/usr/bin/env python3
"""Makes Core's list of other mods' blocks that hold liquids.

    python -I tools/liquidblocks/build.py <a clone of Fluidlogged-API-Configs>

Source: https://github.com/jbredwards/Fluidlogged-API-Configs, released into the public domain (The Unlicense). Each
folder in its internal/ is a mod id with a whitelist.jsonc, a blacklist.jsonc or both; every entry becomes a rule of
waterlog/builtin/LiquidRules (docs/WATERLOGGING.md). What Core works out from the block itself is left out: "boxes",
"useDeprecatedSideCheck" and "allowMissing".
"""
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
OUT = ROOT / "src/main/resources/assets/backportcore/compat/liquid_blocks.json"
LEFT_OUT = {"boxes", "useDeprecatedSideCheck", "allowMissing"}
FLUID_TAGS = {"builtin:material_lava": "minecraft:lava", "builtin:material_water": "minecraft:water"}


def read(path):
    """A JSON file with // comments on their own lines and trailing commas."""
    text = re.sub(r"^\s*//.*$", "", path.read_text(encoding="utf-8-sig"), flags=re.M)
    data = json.loads(re.sub(r",(\s*[\]}])", r"\1", text))
    return data if isinstance(data, list) else [data]


def many(value):
    return value if isinstance(value, list) else [value]


def rule(entry, allow, where):
    out = {}
    for key, value in entry.items():
        if key == "blockId":
            out["blocks"] = many(value)
        elif key == "classId":
            out["classes"] = many(value)
        elif key == "states":
            out["states"] = {name: [str(v).lower() for v in many(values)] for name, values in value.items()}
        elif key == "canFluidFlow":
            out["open_sides"] = value
        elif key == "fluidTags":
            out["liquids"] = [FLUID_TAGS[tag] for tag in many(value)]
        elif key not in LEFT_OUT:
            sys.exit(f"{where}: unknown key {key}")
    if not allow:
        out["allow"] = False
    return out


def main():
    source = pathlib.Path(sys.argv[1]) / "internal"
    mods = {}
    for folder in sorted(p for p in source.iterdir() if p.is_dir()):
        rules = []
        for name, allow in (("whitelist.jsonc", True), ("blacklist.jsonc", False)):
            if (folder / name).is_file():
                rules += [rule(e, allow, f"{folder.name}/{name}") for e in read(folder / name)]
        mods[folder.name] = rules
    lines = [f"  {json.dumps(mod)}: [\n" + ",\n".join("    " + json.dumps(r) for r in rules) + "\n  ]" for mod, rules in mods.items()]
    OUT.write_text("{\n" + ",\n".join(lines) + "\n}\n", encoding="utf-8", newline="\n")
    print(f"{len(mods)} mods, {sum(map(len, mods.values()))} rules")


if __name__ == "__main__":
    main()
