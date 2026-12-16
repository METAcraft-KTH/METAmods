"""Copies the user's ornament models (Blockbench Java item models) into the mod's resource pack:

  assets/dungeons/items/ornament/<name>.json          item definition (what the ITEM_MODEL component names)
  assets/dungeons/models/item/ornament/<name>.json    the model, its textures pointed at the pack
  assets/dungeons/textures/item/ornament/<name>.png   the texture

Usage (from the project folder):
  python -I tools/ornaments/convert.py "<path to>/winter_wonderland/ornaments"

The folder holds one sub-folder per colour (ornament_red/ornament_red.json + .png). Run it again whenever the user
changes the models; never edit the generated files. The colours found are listed in
src/main/resources/dungeons/ornaments.json, which the mod picks from.
"""
import json
import shutil
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "src/main/resources"
PACK = RES / "assets/dungeons"
GROUND = {"translation": [0, 3, 0], "scale": [1.0, 1.0, 1.0]}


def write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, separators=(",", ":")), encoding="utf-8", newline="\n")


def main(folder):
    source = Path(folder)
    for generated in (PACK / "items/ornament", PACK / "models/item/ornament", PACK / "textures/item/ornament"):
        if generated.exists():
            shutil.rmtree(generated)
    names = []
    for model_path in sorted(source.glob("ornament_*/ornament_*.json")):
        name = model_path.stem
        texture_path = model_path.with_suffix(".png")
        if not texture_path.exists():
            sys.exit(f"{texture_path} is missing")
        model = json.loads(model_path.read_text(encoding="utf-8"))
        for key in ("format_version", "credit"):
            model.pop(key, None)
        # Lying in the maze they were too small (user, 2026-12-12): about three times the Blockbench size.
        model.setdefault("display", {})["ground"] = GROUND
        # Blockbench names the texture by file name only; the pack has it under dungeons:item/ornament/.
        model["textures"] = {key: "dungeons:item/ornament/" + Path(value).name for key, value in model["textures"].items()}
        for key, value in model["textures"].items():
            if Path(value).name != name:
                sys.exit(f"{model_path}: texture {key} is {value}, expected {name}")
        write(PACK / f"models/item/ornament/{name}.json", model)
        (PACK / "textures/item/ornament").mkdir(parents=True, exist_ok=True)
        shutil.copyfile(texture_path, PACK / f"textures/item/ornament/{name}.png")
        write(PACK / f"items/ornament/{name}.json",
              {"model": {"type": "minecraft:model", "model": f"dungeons:item/ornament/{name}"}})
        names.append(name)
        print(f"{name}: {len(model['elements'])} cubes")
    if not names:
        sys.exit(f"no ornament_*/ornament_*.json in {source}")
    write(RES / "dungeons/ornaments.json", {"models": [f"ornament/{n}" for n in names]})
    print(f"{len(names)} ornaments")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    main(sys.argv[1])
