"""Turns the user's jigsaw-shaped puzzle pieces (Blockbench exports) into the castle puzzles' resource pack files.

    python -I tools/jigsaw/pieces.py <jigsaw_puzzles folder>

The folder (e.g. Desktop/block/jigsaw_puzzles) holds one folder per picture: <name>.png, puzzle_back.png and the 16
piece models <name>_<row>_<column>.json (1_1 = top left). Writes, replacing its earlier output:

  src/main/resources/assets/dungeons/textures/item/jigsaw_pieces/<name>.png and back.png
  src/main/resources/assets/dungeons/models/item/jigsaw_pieces/<name>/<tile>.json   (tile 0 = top left, row by row)
  src/main/resources/assets/dungeons/items/jigsaw_pieces/<name>/<tile>.json
  src/main/resources/jigsaw_pieces.json                                            (the list of names)

The pieces' picture is on their south side; the tiles show theirs on the north side (like the Bridge's), so each
model is turned half round about its middle. Their display settings are dropped: item displays show them untransformed.
"""
import json
import os
import re
import shutil
import sys

SIZE = 4
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "src", "main", "resources")
PACK = os.path.join(ROOT, "assets", "dungeons")
FOLDERS = [os.path.join(PACK, p, "jigsaw_pieces") for p in ("textures/item", "models/item", "items")]
TURNED = {"north": "south", "south": "north", "east": "west", "west": "east", "up": "up", "down": "down"}


def turned(element, picture):
    f, t = element["from"], element["to"]
    out = {"from": [16 - t[0], f[1], 16 - t[2]], "to": [16 - f[0], t[1], 16 - f[2]], "faces": {}}
    for side, face in element["faces"].items():
        face = dict(face)
        face["texture"] = "#picture" if face["texture"] == "#0" else "#back"
        if side in ("up", "down"):
            face["rotation"] = (face.get("rotation", 0) + 180) % 360
        out["faces"][TURNED[side]] = face
    return out


def main(source):
    pictures = sorted(d for d in os.listdir(source) if os.path.isdir(os.path.join(source, d)))
    for folder in FOLDERS:
        shutil.rmtree(folder, ignore_errors=True)
        os.makedirs(folder)
    back = None
    names = []
    for name in pictures:
        folder = os.path.join(source, name)
        pieces = {}
        for file in os.listdir(folder):
            m = re.fullmatch(re.escape(name) + r"_(\d)_(\d)\.json", file)
            if m:
                pieces[(int(m.group(1)) - 1) * SIZE + int(m.group(2)) - 1] = os.path.join(folder, file)
        png = os.path.join(folder, name + ".png")
        if sorted(pieces) != list(range(SIZE * SIZE)) or not os.path.exists(png):
            print("skipped %s: needs %s.png and all %d pieces" % (name, name, SIZE * SIZE))
            continue
        if back is None and os.path.exists(os.path.join(folder, "puzzle_back.png")):
            back = os.path.join(folder, "puzzle_back.png")
        shutil.copyfile(png, os.path.join(FOLDERS[0], name + ".png"))
        os.makedirs(os.path.join(FOLDERS[1], name))
        os.makedirs(os.path.join(FOLDERS[2], name))
        for tile, path in sorted(pieces.items()):
            with open(path, encoding="utf-8") as fh:
                model = json.load(fh)
            out = {
                "textures": {"picture": "dungeons:item/jigsaw_pieces/" + name, "back": "dungeons:item/jigsaw_pieces/back",
                             "particle": "#picture"},
                "elements": [turned(e, name) for e in model["elements"]],
            }
            with open(os.path.join(FOLDERS[1], name, "%d.json" % tile), "w", encoding="utf-8", newline="\n") as fh:
                json.dump(out, fh, separators=(",", ":"))
            item = {"model": {"type": "minecraft:model", "model": "dungeons:item/jigsaw_pieces/%s/%d" % (name, tile)}}
            with open(os.path.join(FOLDERS[2], name, "%d.json" % tile), "w", encoding="utf-8", newline="\n") as fh:
                json.dump(item, fh, separators=(",", ":"))
        names.append(name)
    if back is None:
        sys.exit("no puzzle_back.png found")
    shutil.copyfile(back, os.path.join(FOLDERS[0], "back.png"))
    with open(os.path.join(ROOT, "jigsaw_pieces.json"), "w", encoding="utf-8", newline="\n") as fh:
        fh.write(json.dumps(names) + "\n")
    print("%d pictures: %s" % (len(names), ", ".join(names)))


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    main(sys.argv[1])
