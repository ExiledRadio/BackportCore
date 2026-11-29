"""Writes docs/looks/view/<version>-<screen>.md: one page per Look Versions screenshot, with links that cycle
through that version's five screens and step to the same screen of the previous or next version.

Run from the repository root: python tools/looks/make_viewer.py
Add a version or screen here and in docs/LOOK_VERSIONS.md's gallery table.
"""
import os

VERSIONS = "1.12.2 1.13 1.14 1.15 1.16 1.18 1.19 1.19.4 1.20 1.20.5 1.21.2 1.21.11 26.4".split()
SCREENS = [("title", "Title"), ("options", "Options"), ("video", "Video Settings"), ("pause", "Pause"), ("f3", "F3")]

out = os.path.join("docs", "looks", "view")
os.makedirs(out, exist_ok=True)


def page(v, k):
    return f"{v}-{k}.md"


for vi, v in enumerate(VERSIONS):
    for si, (k, name) in enumerate(SCREENS):
        prev_k, prev_n = SCREENS[si - 1]
        next_k, next_n = SCREENS[(si + 1) % len(SCREENS)]
        tabs = " · ".join(f"**{n}**" if kk == k else f"[{n}]({page(v, kk)})" for kk, n in SCREENS)
        older = f"[◀ {VERSIONS[vi - 1]}]({page(VERSIONS[vi - 1], k)})" if vi > 0 else "◀"
        newer = f"[{VERSIONS[vi + 1]} ▶]({page(VERSIONS[vi + 1], k)})" if vi < len(VERSIONS) - 1 else "▶"
        # GitHub drops <select> and scripts; <details> is the dropdown it keeps. Each entry is the same screen.
        picks = " · ".join(f"**{o}**" if o == v else f'<a href="{page(o, k)}">{o}</a>' for o in VERSIONS)
        lines = [
            f"# {v} look: {name} ({si + 1}/{len(SCREENS)})",
            "",
            f"<details><summary><b>Look: {v}</b> ▾ (switch version, same screen)</summary>",
            "",
            picks,
            "",
            "</details>",
            "",
            f"[◀ {prev_n}]({page(v, prev_k)}) | [{next_n} ▶]({page(v, next_k)}) | [Back to the gallery](../../LOOK_VERSIONS.md#gallery)",
            "",
            f'<a href="{page(v, next_k)}"><img src="../{v}-{k}.png" alt="{v} {name}" width="100%"></a>',
            "",
            "Click the picture for the next screen.",
            "",
            f"{tabs}",
            "",
            f"Same screen, other looks: {older} | {newer}",
            "",
        ]
        with open(os.path.join(out, page(v, k)), "w", encoding="utf-8", newline="\r\n") as f:
            f.write("\n".join(lines))
print(len(VERSIONS) * len(SCREENS), "pages")
