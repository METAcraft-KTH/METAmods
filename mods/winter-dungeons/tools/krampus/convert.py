"""Turns the artist's Blockbench models (krampus.bbmodel, its minions and their props) into the ones the mod ships:
src/main/resources/model/dungeons/<name>.bbmodel, loaded and played by Blockbench Import Library (BIL), which also puts
their textures and models in the resource pack.

Usage (from the project folder):
  python -I tools/krampus/convert.py "<path to>/krampus.bbmodel" [more .bbmodel files ...]

Only needs the standard library. Run it again whenever a model or its animations change. What it fits to BIL:
  - BIL turns around the x and y axes of rotations and the x axis of positions in keyframes: written the other way round;
  - a "step" keyframe holds its value until the next one; BIL looks for "step" on that next one;
  - bones in SKIP_BONES are left out, and so is everything BIL doesn't read.
"""
import json
import sys
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "src/main/resources"
MODELS = RES / "model/dungeons"
SKIP_BONES = {"hitbox"}
AXES = "xyz"
FLIPPED = {"rotation": (-1, -1, 1), "position": (-1, 1, 1), "scale": (1, 1, 1)}
# Bones that are a prop of their own too: (model, bone) -> name of the prop.
PROPS = {("gingerbread_arbalist", "bolt"): "gingerbread_bolt"}


def number(value):
    value = round(float(value), 4)
    return int(value) if value == int(value) else value


def write_model(name, size, bones, animations, texture):
    """bones: name, parent (before its children), origin, rotation, cubes. animations: name -> length, loop and
    tracks[bone][channel] = rows of [time, x, y, z] (+ [1] if the value holds until the next row).
    texture: a data URL."""
    def identify(what):
        return str(uuid.uuid5(uuid.NAMESPACE_URL, f"dungeons:{name}/{what}"))  # the same on every run

    nodes, outliner, elements = {}, [], []
    for bone in bones:
        node = {"name": bone["name"], "uuid": identify(bone["name"]), "origin": bone["origin"],
                "rotation": bone["rotation"], "export": True, "children": []}
        for i, cube in enumerate(bone["cubes"]):
            cube = {"name": bone["name"], "type": "cube", "uuid": identify(f"{bone['name']}/{i}"), **cube}
            elements.append(cube)
            node["children"].append(cube["uuid"])
        nodes[bone["name"]] = node
        (nodes[bone["parent"]]["children"] if bone["parent"] else outliner).append(node)

    played = []
    for animation, data in animations.items():
        animators = {}
        for bone, channels in data["tracks"].items():
            keyframes = []
            for channel, rows in channels.items():
                held = False
                for row in rows:
                    point = {a: number(v * f) for a, v, f in zip(AXES, row[1:4], FLIPPED[channel])}
                    keyframes.append({"channel": channel, "data_points": [point], "time": row[0],
                                      "interpolation": "step" if held else "linear"})
                    held = len(row) > 4
            animators[nodes[bone]["uuid"]] = {"name": bone, "type": "bone", "keyframes": keyframes}
        played.append({"uuid": identify(f"animation/{animation}"), "name": animation, "loop": data["loop"],
                       "length": data["length"], "snapping": 20, "animators": animators})

    model = {"meta": {"format_version": "4.10", "model_format": "free", "box_uv": False}, "name": name,
             "resolution": {"width": size[0], "height": size[1]}, "elements": elements, "outliner": outliner,
             "textures": [{"name": f"{name}.png", "id": "0", "uuid": identify("texture"), "source": texture}],
             "animations": played}
    MODELS.mkdir(parents=True, exist_ok=True)
    (MODELS / f"{name}.bbmodel").write_text(json.dumps(model, separators=(",", ":")) + "\n", encoding="utf-8", newline="\n")
    print(f"{name}: {len(bones)} bones, {len(elements)} cubes, {len(animations)} animations")


def write_prop(name, size, bone, texture):
    """One bone as a model of its own, around the middle of its cubes."""
    low = [min(c["from"][i] for c in bone["cubes"]) for i in range(3)]
    high = [max(c["to"][i] for c in bone["cubes"]) for i in range(3)]
    middle = [(a + b) / 2 for a, b in zip(low, high)]
    cubes = [{**c, **{k: [number(v - m) for v, m in zip(c[k], middle)] for k in ("from", "to", "origin")}}
             for c in bone["cubes"]]
    still = {"origin": [0, 0, 0], "rotation": [0, 0, 0]}
    write_model(name, size, [{"name": "root", "parent": None, "cubes": [], **still},
                             {"name": bone["name"], "parent": "root", "cubes": cubes, **still}],
                {"fly": {"length": 1, "loop": "loop", "tracks": {}}}, texture)


def write_all(name, size, bones, animations, texture):
    write_model(name, size, bones, animations, texture)
    for bone in bones:
        if (name, bone["name"]) in PROPS:
            write_prop(PROPS[name, bone["name"]], size, bone, texture)


def cube_of(element):
    cube = {"from": [number(v) for v in element["from"]], "to": [number(v) for v in element["to"]],
            "origin": [number(v) for v in element.get("origin") or [0, 0, 0]],
            "rotation": [number(v) for v in element.get("rotation") or [0, 0, 0]]}
    if element.get("inflate"):
        cube["inflate"] = number(element["inflate"])
    cube["faces"] = {side: {"uv": face["uv"], "texture": 0, **({"rotation": face["rotation"]} if face.get("rotation") else {})}
                     for side, face in element["faces"].items() if face.get("texture") is not None}
    return cube


def convert(source):
    data = json.loads(Path(source).read_text(encoding="utf-8"))
    groups = {g["uuid"]: g for g in data.get("groups", [])}
    cubes = {e["uuid"]: e for e in data["elements"]}
    bones = []

    def walk(node, parent):
        group = groups.get(node["uuid"], node)
        name = group["name"]
        if name in SKIP_BONES:
            return
        own = [cubes[c] for c in node["children"] if isinstance(c, str) and c in cubes]
        bones.append({"name": name, "parent": parent, "origin": [number(v) for v in group["origin"]],
                      "rotation": [number(v) for v in group.get("rotation") or [0, 0, 0]],
                      "cubes": [cube_of(c) for c in own if c.get("export", True)]})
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
                    row.append(1)
                channels.setdefault(key["channel"], []).append(row)
            if channels:
                tracks[animator["name"]] = channels
        animations[animation["name"]] = {"length": number(animation["length"]), "loop": animation["loop"],
                                         "tracks": tracks}
    write_all(Path(source).stem, (data["resolution"]["width"], data["resolution"]["height"]), bones, animations,
              data["textures"][0]["source"])


def main(sources):
    for source in sources:
        convert(source)


if __name__ == "__main__":
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    main(sys.argv[1:])
