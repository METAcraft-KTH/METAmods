"""Cuts the Boss arena out of the user's Snowy Valley map into a vanilla structure template plus a catalogue.

    python -I tools/arena/convert.py "<Snowy Valley>/dimensions/minecraft/overworld/region" src/main/resources/dungeons/arena

The arena stands in the map south of the lake, with its floor design (the user, 2026-12-11: "the right state of the
arena"). Its entrance porch is on the south side; the corridor behind it is closed towards the ring by barriers, which
stay: players wait there until all have come, and are brought in after a cut scene. The porch's floor gets one more
row under its arch, so it meets the maze's doorway, and that row gets the side walls it lacks.

Output: arena.nbt and arena.json (read by se.metacraft.winter_dungeons.core.boss.ArenaDesign).
"""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "maze"))
import anvil  # noqa: E402
import nbt  # noqa: E402

# Where the arena is in the map: x, y, z of the template's lowest corner, and its size.
ORIGIN = (-123, 69, 325)
SIZE = (79, 29, 84)
# In template coordinates (feet where it is a place to stand):
PORCH = dict(side="south", at=(39, 9, 83))  # the porch's outer end, where one comes in from the maze
PORCH_FLOOR = dict(x=(38, 40), y=8, z=83, block="minecraft:spruce_planks")  # the row added under the arch
# The porch's outer row has no sides: the logs one row in go on into it, so nobody steps off beside the opened door.
PORCH_SIDES = dict(x=(37, 41), y=(8, 13), z=83)
MIDDLE = (40, 2, 42)  # the floor's middle: where the Boss stands
WAITING = dict(min=(37, 9, 73), max=(41, 15, 83))  # porch and corridor: everybody gathers here
LANDING = dict(at=(40, 2, 58), facing="north")  # where the party is put down in the ring, looking at the Boss
DROP = ("x", "y", "z", "id", "keepPacked")  # block entity keys a template doesn't keep


def main(region, out):
    world = anvil.World(region)
    palette, index, blocks = [], {}, []

    def state_index(name, props):
        key = (name, tuple(sorted(props.items())))
        if key not in index:
            index[key] = len(palette)
            entry = {"id": nbt.string(name)}
            if props:
                entry["properties"] = nbt.compound(**{k: nbt.string(v) for k, v in props.items()})
            palette.append(nbt.Tag(nbt.COMPOUND, entry))
        return index[key]

    for y in range(SIZE[1]):
        for z in range(SIZE[2]):
            for x in range(SIZE[0]):
                wx, wy, wz = ORIGIN[0] + x, ORIGIN[1] + y, ORIGIN[2] + z
                name, props = world.block(wx, wy, wz)
                if z == PORCH_SIDES["z"] and x in PORCH_SIDES["x"] and PORCH_SIDES["y"][0] <= y <= PORCH_SIDES["y"][1]:
                    name, props = world.block(wx, wy, wz - 1)
                if name in ("minecraft:air", "minecraft:cave_air", "minecraft:void_air"):
                    if y == PORCH_FLOOR["y"] and z == PORCH_FLOOR["z"] and PORCH_FLOOR["x"][0] <= x <= PORCH_FLOOR["x"][1]:
                        name, props = PORCH_FLOOR["block"], {}
                    else:
                        continue
                block = {"pos": nbt.list_(nbt.INT, [nbt.int_(x), nbt.int_(y), nbt.int_(z)]),
                         "state": nbt.int_(state_index(name, props))}
                entity = world.block_entity(wx, wy, wz)
                if entity is not None:
                    data = {k: v for k, v in entity.value.items() if k not in DROP}
                    data["id"] = entity["id"]
                    block["nbt"] = nbt.Tag(nbt.COMPOUND, data)
                blocks.append(nbt.Tag(nbt.COMPOUND, block))
    data_version = 5023
    tag = nbt.compound(DataVersion=nbt.int_(data_version),
                       size=nbt.list_(nbt.INT, [nbt.int_(v) for v in SIZE]),
                       palette=nbt.list_(nbt.COMPOUND, palette),
                       blocks=nbt.list_(nbt.COMPOUND, blocks),
                       entities=nbt.list_(nbt.COMPOUND, []))
    os.makedirs(out, exist_ok=True)
    nbt.write_gzip(os.path.join(out, "arena.nbt"), tag)
    catalogue = {
        "template": "arena",
        "size": list(SIZE),
        "porch": {"side": PORCH["side"], "at": list(PORCH["at"])},
        "middle": list(MIDDLE),
        "waiting": {"min": list(WAITING["min"]), "max": list(WAITING["max"])},
        "landing": {"at": list(LANDING["at"]), "facing": LANDING["facing"]},
    }
    with open(os.path.join(out, "arena.json"), "w") as fh:
        json.dump(catalogue, fh, indent=1)
    print("arena %d x %d x %d from the map at %s: %d blocks, %d with data"
          % (SIZE + (ORIGIN, len(blocks), sum(1 for b in blocks if "nbt" in b))))
    for what, at in (("porch", PORCH["at"]), ("middle", MIDDLE), ("landing", LANDING["at"])):
        x, y, z = at
        feet = world.block(ORIGIN[0] + x, ORIGIN[1] + y, ORIGIN[2] + z)[0]
        below = world.block(ORIGIN[0] + x, ORIGIN[1] + y - 1, ORIGIN[2] + z)[0]
        print("  %-8s feet %-28s on %s" % (what, feet, below))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
