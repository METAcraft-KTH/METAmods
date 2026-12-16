"""Cuts the village pieces out of the user's Litematica schematic into vanilla structure templates plus a catalogue.

    python -I tools/village/convert.py <maze+village+arena.litematic> src/main/resources/dungeons/village

Every piece stands on a pad of snow (its ground, schematic y 3) and is labelled by a sign just south of the pad, one
below the ground: line 1 its name, line 2 its variant (var1, var2, ...), line 3 its type (type:house, type:ambience,
type:light). A piece is everything joined to its pad, from one below the ground (foundations) up; the sign is left out.

Output: <id>.nbt for every piece and village.json (read by se.metacraft.winter_dungeons.mc.VillagePieces). In the template, y 1 is the
ground (the pad's top block); the mod turns pieces as needed.
"""
import json
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "maze"))
import convert as maze  # noqa: E402
import nbt  # noqa: E402

GROUND = 3  # schematic y of the pads' top
BOTTOM = GROUND - 1  # foundations
MARGIN = 3  # how far a piece may reach past its pad (eaves, lamps)
TYPES = ("house", "ambience", "light")
FACING = {"north": (0, 1), "south": (0, -1), "west": (1, 0), "east": (-1, 0)}  # sign facing -> towards its block
# Which side of a house its way in is on, as built (seen in the schematic, 2026-12-11): it faces a street.
FRONTS = {"medium_log": "south", "small_wood": "south", "steep_roof": "south", "timber_framed": "south"}


def text(tile):
    lines = []
    for side in ("front_text", "back_text"):
        if side in tile:
            for m in tile[side]["messages"].value[1]:
                v = m.value
                if isinstance(v, dict):  # mixed-list wrapper
                    v = next(iter(v.values())).value
                v = str(v).strip().strip('"')
                if v:
                    lines.append(v)
    return lines


def labels(s):
    found = []
    for (x, y, z), tile in s.tiles.items():
        if "sign" not in tile["id"].value or y != BOTTOM:
            continue
        lines = text(tile)
        if len(lines) < 3 or not lines[2].startswith("type:"):
            continue
        name, variant, kind = lines[0], lines[1], lines[2][len("type:"):]
        if kind not in TYPES:
            raise SystemExit("sign at %d %d %d: unknown type %r" % (x, y, z, kind))
        state = s.palette[s.index(x, y, z)]
        facing = state["Properties"]["facing"].value
        dx, dz = FACING[facing]
        found.append(dict(name=name, variant=variant, type=kind, sign=(x, y, z), seed=(x + dx, GROUND, z + dz)))
    return found


def pad(s, seed):
    """The pad's top layer: every block at ground height joined to the seed."""
    todo, seen = [seed], {seed}
    while todo:
        x, y, z = todo.pop()
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            n = (x + dx, y, z + dz)
            if n not in seen and not s.free(*n) and s.name(*n) != "minecraft:air":
                seen.add(n)
                todo.append(n)
    return seen


def piece(s, label, pads, signs):
    """Everything joined to the pad (any of 26 neighbours), near it, not another pad or a label sign."""
    own = pads[label["seed"]]
    xs = [p[0] for p in own]
    zs = [p[2] for p in own]
    lo_x, hi_x, lo_z, hi_z = min(xs) - MARGIN, max(xs) + MARGIN, min(zs) - MARGIN, max(zs) + MARGIN
    others = set().union(*[p for k, p in pads.items() if k != label["seed"]])
    todo = list(own)
    seen = set(own)
    while todo:
        x, y, z = todo.pop()
        for dx in (-1, 0, 1):
            for dy in (-1, 0, 1):
                for dz in (-1, 0, 1):
                    n = (x + dx, y + dy, z + dz)
                    if n in seen or n in signs or n in others or not (lo_x <= n[0] <= hi_x and lo_z <= n[2] <= hi_z):
                        continue
                    if n[1] < BOTTOM or n[1] >= s.size[1] or s.name(*n) in ("minecraft:air", "minecraft:cave_air"):
                        continue
                    if n[1] == GROUND and not (min(xs) <= n[0] <= max(xs) and min(zs) <= n[2] <= max(zs)):
                        continue  # the ground beside the pad belongs to nobody
                    seen.add(n)
                    todo.append(n)
    return seen


def main(src, out):
    s = maze.Schematic(src)
    found = labels(s)
    if not found:
        raise SystemExit("no labelled village pieces found")
    pads = {f["seed"]: pad(s, f["seed"]) for f in found}
    signs = {f["sign"] for f in found}
    os.makedirs(out, exist_ok=True)
    catalogue = {"ground": 1, "pieces": []}
    names = {}
    for f in found:
        names.setdefault(f["name"], []).append(f)
    for f in sorted(found, key=lambda f: (f["type"], f["name"], f["variant"])):
        blocks = piece(s, f, pads, signs)
        xs = [b[0] for b in blocks]; ys = [b[1] for b in blocks]; zs = [b[2] for b in blocks]
        x0, z0 = min(xs), min(zs)
        sx, sy, sz = max(xs) - x0 + 1, max(ys) - BOTTOM + 1, max(zs) - z0 + 1
        pid = f["name"] + ("_" + f["variant"].replace("var", "") if len(names[f["name"]]) > 1 else "")
        # Only the piece's own blocks: whatever else lies in its box (a neighbour's eaves) is left out.
        patches = {}
        keep = set(blocks)
        tag, count, entities = maze.template(s, x0, BOTTOM, z0, sx, sy, sz, patches)
        tag.value["blocks"] = nbt.list_(nbt.COMPOUND, [b for b in tag["blocks"].value[1]
                                                       if (x0 + b["pos"].value[1][0].value, BOTTOM + b["pos"].value[1][1].value,
                                                           z0 + b["pos"].value[1][2].value) in keep])
        nbt.write_gzip(os.path.join(out, pid + ".nbt"), tag)
        pad_cells = pads[f["seed"]]
        footprint = [min(p[0] for p in pad_cells) - x0, min(p[2] for p in pad_cells) - z0,
                     max(p[0] for p in pad_cells) - x0, max(p[2] for p in pad_cells) - z0]
        entry = {"id": pid, "name": f["name"], "type": f["type"], "size": [sx, sy, sz], "pad": footprint}
        if f["type"] == "house":
            if f["name"] not in FRONTS:
                raise SystemExit("%s: say in FRONTS which side its way in is on" % f["name"])
            entry["front"] = FRONTS[f["name"]]
        catalogue["pieces"].append(entry)
        print("%-20s %-8s %2d x %2d x %2d  %4d blocks %d entities  (schematic %d %d %d)"
              % (pid, f["type"], sx, sy, sz, len(tag["blocks"].value[1]), entities, x0, BOTTOM, z0))
    with open(os.path.join(out, "village.json"), "w") as fh:
        json.dump(catalogue, fh, indent=1)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
