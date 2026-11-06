"""
Apply a CubeCobra .dck export to forge-gui/res/cube/AIForge.dck.

    python forge-gui-android/tools/update_cube.py "C:/Users/billy/Downloads/AIForge (6).dck"
    python forge-gui-android/tools/update_cube.py --original-art "Manifold Key" ["Other Card" ...]

Takes from the export: which cards are in the cube, and their order (CubeCobra's
ELO order, worst first). Keeps from the repo: the set code of every card that is
already in the cube — those printings were hand-fixed for art, and the CubeCobra
export silently reverts them.

Newly added cards get their *original art* printing: the earliest-dated printing in a
core set or expansion, skipping Alpha/Beta/Unlimited (the cube uses Revised / 4th Edition
for those cards, same art). Cards only ever printed in promo / online / Un- / special sets
keep the export's printing. --original-art re-picks the printing of cards already in the
cube the same way (e.g. a card added before this rule existed).

Then reports adds/removes, printing changes, and any card name with no `Name:` match in
cardsfolder (a flavor name that needs a FLAVOR_NAMES entry in rerank.py, or an
unimplemented card).
"""
import os
import re
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
CUBE = os.path.join(ROOT, "forge-gui", "res", "cube", "AIForge.dck")
CARDS = os.path.join(ROOT, "forge-gui", "res", "cardsfolder")
EDITIONS = os.path.join(ROOT, "forge-gui", "res", "editions")

ORIGINAL_ART_TYPES = {"Core", "Expansion"}
SKIP_SETS = {"LEA", "LEB", "2ED"}  # same art as Revised; the cube uses Revised / 4th Edition


def read_lines(path):
    with open(path, encoding="utf-8-sig") as f:
        return [l.rstrip("\r\n") for l in f]


def card_name(line):
    return line.split(" ", 1)[1].split("|")[0]


def with_set(line, code):
    """'1 Name|OLD' or '1 Name' -> '1 Name|CODE'."""
    return line.split("|")[0] + "|" + code


def all_card_names():
    names = set()
    for dirpath, _, files in os.walk(CARDS):
        for fn in files:
            if fn.endswith(".txt"):
                with open(os.path.join(dirpath, fn), encoding="utf-8") as f:
                    names.update(l[5:].strip() for l in f if l.startswith("Name:"))
    return names


def original_printings():
    """card name -> (date, set code) of its earliest core/expansion printing (skipping SKIP_SETS)."""
    best = {}
    card_line = re.compile(r"^\S+ [A-Z] (.+?)(?: @.*)?$")
    for fn in os.listdir(EDITIONS):
        if not fn.endswith(".txt"):
            continue
        meta, cards, section = {}, [], None
        with open(os.path.join(EDITIONS, fn), encoding="utf-8") as f:
            for l in f:
                l = l.strip()
                if l.startswith("["):
                    section = l
                elif section == "[metadata]" and "=" in l:
                    k, v = l.split("=", 1)
                    meta[k] = v
                elif section == "[cards]":
                    m = card_line.match(l)
                    if m:
                        cards.append(m.group(1))
        code, date = meta.get("Code"), meta.get("Date", "9999")
        if meta.get("Type") not in ORIGINAL_ART_TYPES or code in SKIP_SETS:
            continue
        for name in cards:
            if name not in best or date < best[name][0]:
                best[name] = (date, code)
    return best


def main():
    args = sys.argv[1:]
    repo = read_lines(CUBE)
    originals = original_printings()
    reprinted = []

    if args and args[0] == "--original-art":
        targets = set(args[1:])
        out = []
        for line in repo:
            if line[:1].isdigit() and card_name(line) in targets:
                name = card_name(line)
                orig = originals.get(name)
                if orig and not line.endswith("|" + orig[1]):
                    reprinted.append(f"{name}: {line.split('|')[1] if '|' in line else '-'} -> {orig[1]}")
                    line = with_set(line, orig[1])
                targets.discard(name)
            out.append(line)
        with open(CUBE, "w", encoding="utf-8", newline="\n") as f:
            f.write("\n".join(out) + "\n")
        print("Printing changes: " + ("; ".join(reprinted) or "none"))
        if targets:
            print("Not in the cube: " + "; ".join(sorted(targets)))
        return

    export = read_lines(args[0])
    repo_by_name = {card_name(l): l for l in repo if l[:1].isdigit()}
    known = all_card_names()

    # CubeCobra sometimes exports a printing's stylized name ("MANIFOLD KEY" for the SLZ Manifold
    # Key): use Forge's spelling when only the capitalization differs
    canonical = {n.lower(): n for n in known}
    recased = []
    for i, line in enumerate(export):
        if line[:1].isdigit():
            name = card_name(line)
            fixed = canonical.get(name.lower())
            if name not in known and fixed:
                export[i] = line.replace(name, fixed, 1)
                recased.append(f"{name} -> {fixed}")

    out, added = [], []
    for line in export:
        if line[:1].isdigit():
            name = card_name(line)
            if name in repo_by_name:
                out.append(repo_by_name[name])
            else:
                orig = originals.get(name)
                if orig and not line.endswith("|" + orig[1]):
                    reprinted.append(f"{name}: {line.split('|')[1] if '|' in line else '-'} -> {orig[1]}")
                    line = with_set(line, orig[1])
                out.append(line)
                added.append(line)
        else:
            out.append(line)
    export_names = {card_name(l) for l in export if l[:1].isdigit()}
    removed = sorted(n for n in repo_by_name if n not in export_names)

    # UTF-8, no BOM, LF line endings (required by Forge's cube loader).
    with open(CUBE, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(out) + "\n")

    print(f"Wrote {sum(1 for l in out if l[:1].isdigit())} cards to {CUBE}")
    print(f"Added ({len(added)}):   " + "; ".join(added))
    print(f"Removed ({len(removed)}): " + "; ".join(removed))
    if reprinted:
        print("Original-art printing for new cards (export had another): " + "; ".join(reprinted))
    if recased:
        print("Fixed capitalization (also add to FLAVOR_NAMES in rerank.py, which reads the export): "
              + "; ".join(recased))
    missing = sorted(n for n in export_names if n not in known)
    if missing:
        print("No Name: match in cardsfolder (flavor name -> add to FLAVOR_NAMES in rerank.py, "
              "or card not implemented in Forge): " + "; ".join(missing))


if __name__ == "__main__":
    main()
