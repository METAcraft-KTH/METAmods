"""Turns Blockbench models (krampus.bbmodel, its minions and their props) into what the mod needs:

  - resource pack: one item model per bone + the texture (src/main/resources/assets/...)
  - server: the skeleton and the baked animations (src/main/resources/rigs/<name>.json)

Usage (from the project folder):
  python -I tools/krampus/convert.py "<path to>/krampus.bbmodel" [more .bbmodel files ...]

Only needs the standard library. Run it again whenever the model or its animations change.
"""
import base64
import json
import shutil
import struct
import sys
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "src/main/resources"
PACK = RES / "assets/dungeons"
SKIP_BONES = {"hitbox"}
AXES = "xyz"


def number(value):
    value = round(float(value), 4)
    return int(value) if value == int(value) else value


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, separators=(",", ":")), encoding="utf-8", newline="\n")


def blank_png(width, height):
    def chunk(kind, body):
        return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))
    rows = (b"\0" + b"\0\0\0\0" * width) * height
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b""))


def element(cube, centre, size):
    shift = [8 - c for c in centre]
    inflate = float(cube.get("inflate", 0))
    out = {
        "from": [number(v + s - inflate) for v, s in zip(cube["from"], shift)],
        "to": [number(v + s + inflate) for v, s in zip(cube["to"], shift)],
    }
    rotation = cube.get("rotation") or [0, 0, 0]
    turned = [i for i in range(3) if rotation[i]]
    if len(turned) > 1:
        sys.exit(f"{cube['name']}: only one rotation axis per cube is possible in an item model")
    if turned:
        out["rotation"] = {"angle": number(rotation[turned[0]]), "axis": AXES[turned[0]],
                           "origin": [number(v + s) for v, s in zip(cube["origin"], shift)]}
    if min(out["from"]) < -16 or max(out["to"]) > 32:
        sys.exit(f"{cube['name']}: outside the -16..32 range of an item model")
    out["faces"] = {}
    for side, face in cube["faces"].items():
        if face.get("texture") is None:
            continue
        uv = [face["uv"][0] * 16 / size[0], face["uv"][1] * 16 / size[1],
              face["uv"][2] * 16 / size[0], face["uv"][3] * 16 / size[1]]
        out["faces"][side] = {"uv": [round(v, 5) for v in uv], "texture": "#0", "tintindex": 0}
        if face.get("rotation"):
            out["faces"][side]["rotation"] = face["rotation"]
    return out


def convert(source):
    rig = Path(source).stem
    data = json.loads(Path(source).read_text(encoding="utf-8"))
    size = (data["resolution"]["width"], data["resolution"]["height"])
    groups = {g["uuid"]: g for g in data["groups"]}
    cubes = {e["uuid"]: e for e in data["elements"]}

    for folder in (f"models/item/{rig}", f"items/{rig}"):
        shutil.rmtree(PACK / folder, ignore_errors=True)

    bones = []

    def walk(node, parent):
        group = groups.get(node["uuid"], node)
        name = group["name"]
        if name in SKIP_BONES:
            return
        bone = {"name": name, "parent": parent, "origin": [number(v) for v in group["origin"]],
                "rotation": [number(v) for v in (group.get("rotation") or [0, 0, 0])]}
        own = [cubes[c] for c in node["children"] if isinstance(c, str) and c in cubes]
        own = [c for c in own if c.get("export", True)]
        if own:
            low = [min(c["from"][i] for c in own) for i in range(3)]
            high = [max(c["to"][i] for c in own) for i in range(3)]
            centre = [(a + b) / 2 for a, b in zip(low, high)]
            bone["centre"] = [number(v) for v in centre]
            write(PACK / f"models/item/{rig}/{name}.json",
                  {"textures": {"0": f"dungeons:item/{rig}", "particle": f"dungeons:item/{rig}"},
                   "elements": [element(c, bone["centre"], size) for c in own]})
            write(PACK / f"items/{rig}/{name}.json",
                  {"model": {"type": "minecraft:model", "model": f"dungeons:item/{rig}/{name}",
                             "tints": [{"type": "minecraft:custom_model_data", "index": 0, "default": 0xFFFFFF}]}})
        bones.append(bone)
        for child in node["children"]:
            if not isinstance(child, str):
                walk(child, name)

    for top in data["outliner"]:
        if not isinstance(top, str):
            walk(top, None)
    known = {b["name"] for b in bones}

    animations = {}
    for animation in data["animations"]:
        tracks = {}
        for animator in animation["animators"].values():
            if animator.get("name") not in known:
                continue
            channels = {}
            for key in sorted(animator.get("keyframes", []), key=lambda k: k["time"]):
                if key["interpolation"] not in ("linear", "step"):
                    sys.exit(f"{animation['name']}: only linear and step keyframes are supported")
                point = key["data_points"][0]
                row = [number(key["time"])] + [number(point[a]) for a in AXES]
                if key["interpolation"] == "step":
                    row.append(1)  # holds its value until the next keyframe
                channels.setdefault(key["channel"], []).append(row)
            if channels:
                tracks[animator["name"]] = channels
        animations[animation["name"]] = {"length": number(animation["length"]), "loop": animation["loop"],
                                         "tracks": tracks}

    write(RES / f"rigs/{rig}.json", {"bones": bones, "animations": animations})
    texture = base64.b64decode(data["textures"][0]["source"].split(",", 1)[1])
    target = PACK / f"textures/item/{rig}.png"
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_bytes(texture)
    print(f"{rig}: {len(bones)} bones, {sum('centre' in b for b in bones)} models, {len(animations)} animations")


def main(sources):
    for source in sources:
        convert(source)
    # The Boss's and his minions' hitbox is an illusioner to vanilla clients (a mob that never spawns naturally); make it invisible.
    hidden = RES / "assets/minecraft/textures/entity/illager/illusioner.png"
    hidden.parent.mkdir(parents=True, exist_ok=True)
    hidden.write_bytes(blank_png(64, 64))


if __name__ == "__main__":
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    main(sys.argv[1:])
