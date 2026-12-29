#!/usr/bin/env python3
"""Zips each folder of docs/examples into docs/examples/zips, so the folders and the downloads never differ.

    python tools/examples.py          write the zips
    python tools/examples.py --check  only say which zips are out of date (exit code 1 when one is)

The same files always give the same zip.
"""
import io
import pathlib
import sys
import zipfile

ROOT = pathlib.Path(__file__).resolve().parent.parent / "docs" / "examples"
SKIP = {"build", ".gradle", "run", ".idea", "bin", "eclipse"}


def pack(folder):
    out = io.BytesIO()
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        for f in sorted(p for p in folder.rglob("*") if p.is_file()):
            rel = f.relative_to(folder)
            if SKIP & set(rel.parts):
                continue
            # the pack folders sit at the top, ready to be unzipped in the game folder; the guide is named after the example
            name = "README-" + folder.name + ".md" if rel.as_posix() == "README.md" and folder.name != "example-mod" else rel.as_posix()
            if folder.name == "example-mod":
                name = "example-mod/" + name
            info = zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            info.external_attr = (0o755 if f.name == "gradlew" else 0o644) << 16
            data = f.read_bytes()
            if b"\0" not in data and f.suffix != ".bat":
                data = data.replace(b"\r\n", b"\n")  # the same zip from Windows and Linux checkouts
            z.writestr(info, data)
    return out.getvalue()


def files(data):
    with zipfile.ZipFile(io.BytesIO(data)) as z:
        return {i.filename: z.read(i) for i in z.infolist()}


def main():
    check = "--check" in sys.argv
    zips = ROOT / "zips"
    zips.mkdir(exist_ok=True)
    old = {p.name for p in zips.glob("*.zip")}
    bad = []
    for folder in sorted(p for p in ROOT.iterdir() if p.is_dir() and p.name != "zips"):
        target = zips / (folder.name + ".zip")
        old.discard(target.name)
        data = pack(folder)
        if target.exists() and files(target.read_bytes()) == files(data):
            continue
        bad.append(target.name)
        if not check:
            target.write_bytes(data)
    for name in old:
        bad.append(name + " (no folder)")
        if not check:
            (zips / name).unlink()
    print(("out of date: " if check else "written: ") + (", ".join(bad) or "nothing"))
    return 1 if check and bad else 0


if __name__ == "__main__":
    sys.exit(main())
