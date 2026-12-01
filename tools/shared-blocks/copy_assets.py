"""Copies the shared blocks' assets into Backport Core (docs/SHARED_BLOCKS.md).

The blocks are Village & Pillage's (stripped logs and wood, the five woods' trapdoors, buttons and pressure plates,
blue ice) and Update Aquatic's (sea pickle), so their blockstates, models and textures come from those repositories,
renamed into backportcore. Block models and textures go under a shared/ folder, so they never collide with the
supplied copies' (supply/, under modern/). Blockstates and item models take the block's own name, replacing the
supplied copies' files of the same name (the real block has the same states).

    python -I tools/shared-blocks/copy_assets.py <Village & Pillage checkout> <Update Aquatic checkout>

Run once, for Core 1.5.1, from checkouts of Village & Pillage 2.8.0 and Update Aquatic 1.3.0 (both then dropped
the files, and V&P its tools/woodset generator, which is in its history). Core's copies are the source now.
"""
import os
import re
import shutil
import sys

WOODS = ["oak", "spruce", "birch", "jungle", "acacia", "dark_oak"]
NAMES = (["stripped_%s_log" % w for w in WOODS] + ["stripped_%s_wood" % w for w in WOODS]
         + ["%s_%s" % (w, k) for k in ("trapdoor", "button", "pressure_plate") for w in WOODS if w != "oak"]
         + ["blue_ice"])
CORE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "src", "main", "resources", "assets", "backportcore")


def copy_mod(repo, modid, names):
    src = os.path.join(repo, "src", "main", "resources", "assets", modid)
    ref = re.compile('"%s:([^"]+)"' % modid)
    models, textures = set(), set()

    def rewrite_model_text(text, kind):
        def sub(m):
            path = m.group(1)
            if kind == "blockstate":
                models.add("block/" + path)
                return '"backportcore:shared/%s"' % path
            if path.startswith("block/"):
                models.add(path)
                return '"backportcore:block/shared/%s"' % path[len("block/"):]
            if path.startswith("blocks/"):
                textures.add(path)
                return '"backportcore:blocks/shared/%s"' % path[len("blocks/"):]
            if path.startswith("items/"):
                textures.add(path)
                return '"backportcore:items/shared/%s"' % path[len("items/"):]
            # A bare name in a model is a block model, as in a blockstate.
            models.add("block/" + path)
            return '"backportcore:block/shared/%s"' % path
        return ref.sub(sub, text)

    def write(path, text):
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            f.write(text)

    for name in names:
        with open(os.path.join(src, "blockstates", name + ".json"), encoding="utf-8") as f:
            write(os.path.join(CORE, "blockstates", name + ".json"), rewrite_model_text(f.read(), "blockstate"))
        with open(os.path.join(src, "models", "item", name + ".json"), encoding="utf-8") as f:
            write(os.path.join(CORE, "models", "item", name + ".json"), rewrite_model_text(f.read(), "model"))
    done = set()
    while models - done:
        model = sorted(models - done)[0]
        done.add(model)
        with open(os.path.join(src, "models", model + ".json"), encoding="utf-8") as f:
            text = rewrite_model_text(f.read(), "model")
        write(os.path.join(CORE, "models", "block", "shared", model[len("block/"):] + ".json"), text)
    for tex in sorted(textures):
        folder, rest = tex.split("/", 1)
        for ext in (".png", ".png.mcmeta"):
            s = os.path.join(src, "textures", folder, rest + ext)
            if os.path.isfile(s):
                d = os.path.join(CORE, "textures", folder, "shared", rest + ext)
                os.makedirs(os.path.dirname(d), exist_ok=True)
                shutil.copyfile(s, d)
    print("%s: %d blockstates, %d block models, %d textures" % (modid, len(names), len(done), len(textures)))


def main():
    copy_mod(sys.argv[1], "villagerbackport", NAMES)
    copy_mod(sys.argv[2], "updateaquaticbackport", ["sea_pickle"])


if __name__ == "__main__":
    main()
