"""Cuts the maze pieces out of the user's Litematica schematic into vanilla structure templates plus a catalogue.

    python -I tools/maze/convert.py <ss2.litematic> <output dir>

Output: <id>.nbt for every piece, the grid's frame, the globe and the after tree, and pieces.json (read by
se.metacraft.winter_dungeons.mc.maze.MazePieces). Everything is in the schematic's orientation; the mod rotates pieces itself.

Common height frame ("maze y"): 0 is one below the walking floor's block (floor block at y 1, feet at y 2).
Pieces: maze y = schematic y. Grid seams: maze y = schematic y - 1. Globe: maze y = schematic y - 5.
"""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import nbt  # noqa: E402

PITCH, CELL, HEIGHT = 10, 9, 13  # snow pieces have a roof at y 12
GRID_X, GRID_Z, GRID_CELLS = 115, 0, 16  # schematic position of the grid's north-west seam corner
SNOW_FROM = 8  # grid columns from here are snow

# id: (section, kind, schematic min x, min z, cells along x, cells along z)
PIECES = {
    "gingerbread_hall": ("gingerbread", "hall", 73, 164, 1, 1),
    "gingerbread_corner": ("gingerbread", "corner", 73, 153, 1, 1),
    "gingerbread_t": ("gingerbread", "t", 83, 143, 1, 1),
    "gingerbread_cross": ("gingerbread", "cross", 83, 153, 1, 1),
    "gingerbread_dead_end": ("gingerbread", "dead_end", 83, 164, 1, 1),
    "gingerbread_room": ("gingerbread", "room", 50, 120, 3, 3),
    "gingerbread_exit": ("gingerbread", "exit", 56, 208, 1, 1),
    "snow_hall": ("snow", "hall", 36, 178, 1, 1),
    "snow_hall_2": ("snow", "hall", 4, 178, 1, 1),
    "snow_corner": ("snow", "corner", 21, 178, 1, 1),
    "snow_t": ("snow", "t", 21, 191, 1, 1),
    "snow_cross": ("snow", "cross", 36, 191, 1, 1),
    "snow_dead_end": ("snow", "dead_end", 4, 191, 1, 1),
    "snow_room": ("snow", "room", 0, 146, 3, 3),
    "snow_exit": ("snow", "exit", 72, 214, 1, 1),
    "connection": ("both", "connection", 72, 179, 1, 2),
}
GLOBE = dict(x=101, y=0, z=178, sx=51, sy=49, sz=49, maze_y=-5)
# The tree that stands in the globe once all ornaments are hung: only its non-air blocks are placed, over the one there.
# globe_at counts from the globe template's lowest corner (schematic y 0), like its doors.
TREE_AFTER = dict(x=70, y=6, z=235, sx=13, sy=20, sz=13, globe_at=(120 - 101, 10 - 0, 196 - 178))

FREE = {"minecraft:air", "minecraft:cave_air", "minecraft:light"}
SIDES = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}


class Schematic:
    def __init__(self, path):
        root = nbt.read_gzip(path)
        self.data_version = root["MinecraftDataVersion"].value
        (name, region), = root["Regions"].value.items()
        size = region["Size"].plain(); position = region["Position"].plain()
        self.size = tuple(abs(size[k]) for k in "xyz")
        # Entities count from Position, blocks from the lowest corner (Position is 0 0 0 or a corner with a negative size).
        self.entity_offset = tuple(position[k] for k in "xyz")
        self.palette = region["BlockStatePalette"].value[1]
        self.names = [p["Name"].value for p in self.palette]
        self.bits = max(2, (len(self.palette) - 1).bit_length())
        self.longs = [v & 0xFFFFFFFFFFFFFFFF for v in region["BlockStates"].value]
        self.tiles = {(t["x"].value, t["y"].value, t["z"].value): t for t in region["TileEntities"].value[1]}
        self.entities = region["Entities"].value[1]

    def index(self, x, y, z):
        if not (0 <= x < self.size[0] and 0 <= y < self.size[1] and 0 <= z < self.size[2]):
            return 0
        i = (y * self.size[2] + z) * self.size[0] + x
        bit = i * self.bits
        li, off = divmod(bit, 64)
        v = self.longs[li] >> off
        if off + self.bits > 64:
            v |= self.longs[li + 1] << (64 - off)
        return v & ((1 << self.bits) - 1)

    def name(self, x, y, z):
        return self.names[self.index(x, y, z)]

    def free(self, x, y, z):
        n = self.name(x, y, z)
        return n in FREE or n.endswith(("_carpet", "torch", "_button", "pressure_plate")) or n == "minecraft:snow"


def template(s, x0, y0, z0, sx, sy, sz, patches=None):
    """A vanilla structure template of a box of the schematic; air is left out (the mod fills it in).

    patches: schematic position -> schematic position whose block is used there instead."""
    patches = patches or {}
    palette, index_of, blocks = [], {}, []
    for y in range(sy):
        for z in range(sz):
            for x in range(sx):
                i = s.index(*patches.get((x0 + x, y0 + y, z0 + z), (x0 + x, y0 + y, z0 + z)))
                if s.names[i] in ("minecraft:air", "minecraft:cave_air", "minecraft:void_air"):
                    continue
                if i not in index_of:
                    index_of[i] = len(palette)
                    # Litematica writes Name/Properties; this game's templates use id/properties.
                    entry = {"id": s.palette[i]["Name"]}
                    if "Properties" in s.palette[i]:
                        entry["properties"] = s.palette[i]["Properties"]
                    palette.append(nbt.Tag(nbt.COMPOUND, entry))
                block = {"pos": nbt.list_(nbt.INT, [nbt.int_(x), nbt.int_(y), nbt.int_(z)]), "state": nbt.int_(index_of[i])}
                tile = s.tiles.get((x0 + x, y0 + y, z0 + z))
                if tile is not None:
                    block["nbt"] = nbt.Tag(nbt.COMPOUND, {k: v for k, v in tile.value.items() if k not in ("x", "y", "z")})
                blocks.append(nbt.Tag(nbt.COMPOUND, block))
    entities = []
    for e in s.entities:
        at = [p.value + o for p, o in zip(e["Pos"].value[1], s.entity_offset)]
        local = [at[0] - x0, at[1] - y0, at[2] - z0]
        if all(0 <= local[i] < (sx, sy, sz)[i] for i in range(3)):
            data = nbt.Tag(nbt.COMPOUND, {k: v for k, v in e.value.items() if k not in ("UUID", "Pos")})
            entities.append(nbt.compound(
                pos=nbt.list_(nbt.DOUBLE, [nbt.double(v) for v in local]),
                blockPos=nbt.list_(nbt.INT, [nbt.int_(int(v // 1)) for v in local]),
                nbt=data))
    return nbt.compound(
        DataVersion=nbt.int_(s.data_version),
        size=nbt.list_(nbt.INT, [nbt.int_(sx), nbt.int_(sy), nbt.int_(sz)]),
        palette=nbt.list_(nbt.COMPOUND, palette),
        blocks=nbt.list_(nbt.COMPOUND, blocks),
        entities=nbt.list_(nbt.COMPOUND, entities)), len(blocks), len(entities)


def edge(x0, z0, i, j, side, ks, inward=0):
    """Positions along a cell's side, inward blocks in from the piece's edge."""
    bx, bz = x0 + i * PITCH, z0 + j * PITCH
    if side in ("north", "south"):
        z = bz + inward if side == "north" else bz + CELL - 1 - inward
        return [(bx + k, z) for k in ks]
    x = bx + inward if side == "west" else bx + CELL - 1 - inward
    return [(x, bz + k) for k in ks]


def openings(s, x0, z0, cx, cz, patches):
    """[cell x, cell z, side] of every way out of the piece: 3 blocks free at its edge, above floor (at the edge or one
    block in; then the edge gets that floor, so there is no hole between the piece and the seam)."""
    found = []
    for i in range(cx):
        for j in range(cz):
            for side, (dx, dz) in SIDES.items():
                ni, nj = i + dx, j + dz
                if 0 <= ni < cx and 0 <= nj < cz:
                    continue
                line = edge(x0, z0, i, j, side, (3, 4, 5))
                inner = edge(x0, z0, i, j, side, (3, 4, 5), 1)
                if not all(s.free(x, y, z) for x, z in line for y in (2, 3, 4)):
                    continue
                if all(not s.free(x, 1, z) for x, z in line):
                    found.append([i, j, side])
                elif all(not s.free(x, 1, z) for x, z in inner):
                    found.append([i, j, side])
                    for (x, z), (ix, iz) in zip(edge(x0, z0, i, j, side, range(2, 7)), edge(x0, z0, i, j, side, range(2, 7), 1)):
                        if s.free(x, 1, z) and not s.free(ix, 1, iz):
                            patches[(x, 1, z)] = (ix, 1, iz)
    return found


def passable(s, x, y, z):
    """Somebody can be in this block: free, or a door they open."""
    n = s.name(x, y, z)
    return s.free(x, y, z) or (n.endswith("_door") and not n.endswith("trapdoor")) or n.endswith(
        ("_sign", "_banner", "lantern", "_chain", "leaf_litter"))


def walkable(s, x0, z0, cx, cz, found, patches):
    """Every place (feet) one can walk to in the piece from its openings: 4 ways, a step up of 1, a drop of at most 3."""
    sx, sz = cx * PITCH - 1, cz * PITCH - 1

    def stands(x, y, z):
        if not (0 <= x < sx and 0 <= z < sz and 1 <= y < HEIGHT - 1):
            return False
        below = (x0 + x, y - 1, z0 + z)
        solid_below = below in patches or not passable(s, *below)
        return solid_below and passable(s, x0 + x, y, z0 + z) and passable(s, x0 + x, y + 1, z0 + z)

    todo = []
    for i, j, side in found:
        for (x, z) in edge(0, 0, i, j, side, (3, 4, 5), 1):
            if stands(x, 2, z):
                todo.append((x, 2, z))
    seen = set(todo)
    while todo:
        x, y, z = todo.pop()
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for dy in (0, 1, -1, -2, -3):
                nx, ny, nz = x + dx, y + dy, z + dz
                if dy == 1 and not passable(s, x0 + x, y + 2, z0 + z):
                    continue  # no room to step up
                if dy < 0 and not all(passable(s, x0 + nx, y + k, z0 + nz) for k in range(dy + 1, 2)):
                    continue
                if stands(nx, ny, nz):
                    if (nx, ny, nz) not in seen:
                        seen.add((nx, ny, nz))
                        todo.append((nx, ny, nz))
                    break
    return seen


def spots(s, x0, z0, cx, cz, found, patches):
    """Per cell, the place one can walk to that is nearest its middle (in the piece, preferably in the cell), and
    whether 3 x 3 x 3 blocks round it are free (for mobs)."""
    reachable = walkable(s, x0, z0, cx, cz, found, patches)
    if not reachable:
        raise SystemExit("nothing can be walked to in the piece at %d %d" % (x0, z0))
    result = []
    for i in range(cx):
        for j in range(cz):
            mx, mz = i * PITCH + 4, j * PITCH + 4

            def cost(p):
                x, y, z = p
                outside = not (i * PITCH <= x < i * PITCH + CELL and j * PITCH <= z < j * PITCH + CELL)
                # On the floor if at all possible: raised places may need jumps.
                return (outside, y != 2, (x - mx) ** 2 + (z - mz) ** 2)
            x, y, z = min(reachable, key=cost)
            wide = all(passable(s, x0 + x + a, y + b, z0 + z + c) for a in (-1, 0, 1) for b in (0, 1, 2) for c in (-1, 0, 1))
            result.append({"cell": [i, j], "at": [x, y, z], "wide": wide})
    return result


def door(s, x0, z0, side):
    """The exit's door: the solid blocks in the middle 3 of the closed side, above the floor."""
    if side == "north":
        cells = [(x0 + k, z0) for k in (3, 4, 5)]
    elif side == "south":
        cells = [(x0 + k, z0 + CELL - 1) for k in (3, 4, 5)]
    elif side == "west":
        cells = [(x0, z0 + k) for k in (3, 4, 5)]
    else:
        cells = [(x0 + CELL - 1, z0 + k) for k in (3, 4, 5)]
    ys = [y for y in range(2, HEIGHT) if all(not s.free(x, y, z) for x, z in cells)]
    block = s.name(cells[0][0], ys[0], cells[0][1])
    top = ys[0]
    while top + 1 in ys and all(s.name(x, top + 1, z) == block for x, z in cells):
        top += 1
    xs = [x - x0 for x, _ in cells]; zs = [z - z0 for _, z in cells]
    return [min(xs), ys[0], min(zs), max(xs), top, max(zs)]


EXPECTED = {"hall": 2, "corner": 2, "t": 3, "cross": 4, "dead_end": 1, "exit": 1}


def kind_of(found):
    sides = sorted(side for _, _, side in found)
    if len(sides) == 2:
        return "hall" if sides in (["north", "south"], ["east", "west"]) else "corner"
    return {1: "dead_end", 3: "t", 4: "cross"}.get(len(sides))


def main(src, out):
    s = Schematic(src)
    os.makedirs(out, exist_ok=True)
    catalogue = {"pitch": PITCH, "cell": CELL, "height": HEIGHT, "pieces": []}

    def save(name, *box, patches=None):
        tag, blocks, entities = template(s, *box, patches=patches)
        nbt.write_gzip(os.path.join(out, name + ".nbt"), tag)
        print("%-22s %3d x %2d x %3d  %6d blocks %3d entities" % (name, box[3], box[4], box[5], blocks, entities))

    # The frame: every seam between cells, including the outer ones.
    side = GRID_CELLS * PITCH + 1
    save("grid", GRID_X, 1, GRID_Z, side, HEIGHT, side)
    catalogue["grid"] = {"template": "grid", "cells": GRID_CELLS, "snowFrom": SNOW_FROM}

    for pid, (section, kind, x0, z0, cx, cz) in PIECES.items():
        sx, sz = cx * PITCH - 1, cz * PITCH - 1
        above = [(x, y, z) for x in range(sx) for z in range(sz) for y in range(HEIGHT, s.size[1])
                 if s.name(x0 + x, y, z0 + z) != "minecraft:air"]
        if above:
            raise SystemExit("%s has blocks above the maze's %d layers, e.g. at %s: raise HEIGHT" % (pid, HEIGHT, above[0]))
        patches = {}
        found = openings(s, x0, z0, cx, cz, patches)
        save(pid, x0, 0, z0, sx, HEIGHT, sz, patches=patches)
        if patches:
            print("   floor filled in at %d place(s) of its openings" % len(patches))
        piece = {"id": pid, "section": section, "kind": kind, "cells": [cx, cz], "openings": found,
                 "spots": spots(s, x0, z0, cx, cz, found, patches)}
        if kind in EXPECTED and kind != "exit" and kind_of(found) != kind:
            raise SystemExit("%s: expected %s but its openings %s make a %s" % (pid, kind, found, kind_of(found)))
        if kind == "exit":
            if len(found) != 1:
                raise SystemExit("%s: an exit needs one opening, has %s" % (pid, found))
            opposite = {"north": "south", "south": "north", "west": "east", "east": "west"}[found[0][2]]
            piece["door"] = {"side": opposite, "box": door(s, x0, z0, opposite)}
        if kind == "connection":
            sides = sorted(side for _, _, side in found)
            if sides != ["north", "south"]:
                raise SystemExit("connection: expected ways out north and south, has %s" % found)
        catalogue["pieces"].append(piece)

    g = GLOBE
    save("globe", g["x"], g["y"], g["z"], g["sx"], g["sy"], g["sz"])
    # Its two doors: in the middle of the west and east sides, feet at maze y 2.
    mid = g["sz"] // 2
    catalogue["globe"] = {"template": "globe", "size": [g["sx"], g["sy"], g["sz"]], "mazeY": g["maze_y"],
                          "doors": [{"side": "west", "at": [0, 2 - g["maze_y"], mid]},
                                    {"side": "east", "at": [g["sx"] - 1, 2 - g["maze_y"], mid]}],
                          "middle": [g["sx"] // 2, 7 - g["y"], mid]}
    for d in catalogue["globe"]["doors"]:
        x, y, z = d["at"]
        name = s.name(g["x"] + x, g["y"] + y, g["z"] + z)
        if "door" not in name:
            raise SystemExit("globe: expected a door at %s, found %s" % (d, name))
    t = TREE_AFTER
    save("tree_after", t["x"], t["y"], t["z"], t["sx"], t["sy"], t["sz"])
    catalogue["globe"]["tree"] = {"template": "tree_after", "at": list(t["globe_at"]), "size": [t["sx"], t["sy"], t["sz"]]}

    with open(os.path.join(out, "pieces.json"), "w") as f:
        json.dump(catalogue, f, indent=1)
    for p in catalogue["pieces"]:
        print("%-22s %-11s openings %s%s" % (p["id"], p["kind"], [(i, j, sd) for i, j, sd in p["openings"]],
                                           "  door %s" % p["door"] if "door" in p else ""))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
