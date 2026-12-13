"""Copies the user's edits from a world's Snowy Valley dimension into the bundled map, block by block, and packs it.

    python -I tools/valley/patch_map.py <original map dir> <edited world dimension dir> <out map.zip> x1 y1 z1 x2 y2 z2 [...]

Both dirs hold region/ (and entities/, poi/). Only blocks inside the given boxes are copied, and only where they differ;
snow layers and ice that formed from water by themselves are left out (they come from the weather, not the user).
Changed chunks are relit by the game when they load. Writes a new map.zip from the original dir with the patched
region files.
"""
import io
import os
import struct
import sys
import zipfile
import zlib

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "arena"))
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "maze"))
import anvil  # noqa: E402
import nbt  # noqa: E402

WEATHER = {"minecraft:snow"}


def key(state):
    name, props = state
    return name + ("[" + ",".join("%s=%s" % kv for kv in sorted(props.items())) + "]" if props else "")


def edits(original, edited, boxes):
    a, b = anvil.World(original), anvil.World(edited)
    found = {}
    for x1, y1, z1, x2, y2, z2 in boxes:
        for x in range(min(x1, x2), max(x1, x2) + 1):
            for z in range(min(z1, z2), max(z1, z2) + 1):
                for y in range(min(y1, y2), max(y1, y2) + 1):
                    old, new = a.block(x, y, z), b.block(x, y, z)
                    if key(old) == key(new) or new[0] in WEATHER:
                        continue
                    if old[0] == "minecraft:water" and new[0] == "minecraft:ice":
                        continue
                    found[x, y, z] = new
    return found


def read_region(path):
    data = open(path, "rb").read() if os.path.exists(path) else b""
    chunks = {}
    for i in range(1024):
        if len(data) < 4096:
            break
        offset = int.from_bytes(data[4 * i:4 * i + 3], "big")
        if offset:
            o = offset * 4096
            length = struct.unpack(">I", data[o:o + 4])[0]
            chunks[i] = (data[o + 4], data[o + 5:o + 4 + length])
    stamps = data[4096:8192] if len(data) >= 8192 else bytes(4096)
    return chunks, stamps


def write_region(path, chunks, stamps):
    header = bytearray(4096)
    body = bytearray()
    sector = 2
    for i in sorted(chunks):
        compression, payload = chunks[i]
        blob = struct.pack(">I", len(payload) + 1) + bytes([compression]) + payload
        blob += bytes(-len(blob) % 4096)
        sectors = len(blob) // 4096
        header[4 * i:4 * i + 3] = sector.to_bytes(3, "big")
        header[4 * i + 3] = sectors
        body += blob
        sector += sectors
    with open(path, "wb") as fh:
        fh.write(bytes(header) + stamps + bytes(body))


def decode_section(states):
    palette = [anvil._state(e) for e in states["palette"].value[1]]
    if len(palette) == 1:
        return [palette[0]] * 4096
    longs = [v & 0xFFFFFFFFFFFFFFFF for v in states["data"].value]
    bits = max(4, (len(palette) - 1).bit_length())
    per = 64 // bits
    mask = (1 << bits) - 1
    return [palette[(longs[i // per] >> ((i % per) * bits)) & mask] for i in range(4096)]


def encode_section(blocks):
    palette, index = [], {}
    ids = []
    for state in blocks:
        k = key(state)
        if k not in index:
            index[k] = len(palette)
            palette.append(state)
        ids.append(index[k])
    entries = []
    for name, props in palette:
        # This game's chunks write block states as id/properties (Name/Properties is read as air).
        entry = {"id": nbt.string(name)}
        if props:
            entry["properties"] = nbt.compound(**{p: nbt.string(v) for p, v in props.items()})
        entries.append(nbt.Tag(nbt.COMPOUND, entry))
    states = {"palette": nbt.list_(nbt.COMPOUND, entries)}
    if len(palette) > 1:
        bits = max(4, (len(palette) - 1).bit_length())
        per = 64 // bits
        longs = [0] * ((4096 + per - 1) // per)
        for i, v in enumerate(ids):
            longs[i // per] |= v << ((i % per) * bits)
        states["data"] = nbt.Tag(nbt.LONG_ARRAY, [v - (1 << 64) if v >= 1 << 63 else v for v in longs])
    return nbt.Tag(nbt.COMPOUND, states)


def patch(original, found):
    by_region = {}
    for (x, y, z), state in found.items():
        cx, cz = x >> 4, z >> 4
        by_region.setdefault((cx >> 5, cz >> 5), {}).setdefault((cx, cz), {})[(x, y, z)] = state
    patched = {}
    for (rx, rz), by_chunk in by_region.items():
        name = "r.%d.%d.mca" % (rx, rz)
        chunks, stamps = read_region(os.path.join(original, "region", name))
        for (cx, cz), blocks in by_chunk.items():
            i = (cx & 31) + (cz & 31) * 32
            compression, payload = chunks[i]
            root = nbt.read(zlib.decompress(payload))
            sections = {s["Y"].value: s for s in root["sections"].value[1]}
            for (x, y, z), state in blocks.items():
                section = sections[y >> 4]
                decoded = decode_section(section["block_states"])
                decoded[((y & 15) * 16 + (z & 15)) * 16 + (x & 15)] = state
                section.value["block_states"] = encode_section(decoded)
            root.value["isLightOn"] = nbt.Tag(nbt.BYTE, 0)
            chunks[i] = (2, zlib.compress(nbt.write(root)))
        out = io.BytesIO()
        tmp = os.path.join(os.environ.get("TEMP", "."), name + ".patched")
        write_region(tmp, chunks, stamps)
        patched["region/" + name] = open(tmp, "rb").read()
        os.remove(tmp)
    return patched


def main(original, edited, out, boxes):
    found = edits(os.path.join(original, "region"), os.path.join(edited, "region"), boxes)
    print("%d block(s) to copy" % len(found))
    patched = patch(original, found)
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for folder in ("region", "entities", "poi"):
            d = os.path.join(original, folder)
            if not os.path.isdir(d):
                continue
            for f in sorted(os.listdir(d)):
                p = os.path.join(d, f)
                if f.endswith(".mca") and os.path.getsize(p) > 0:
                    arc = folder + "/" + f
                    if arc in patched:
                        z.writestr(arc, patched[arc])
                    else:
                        z.write(p, arc)
    print("wrote %s (%d region file(s) patched)" % (out, len(patched)))


if __name__ == "__main__":
    nums = list(map(int, sys.argv[4:]))
    main(sys.argv[1], sys.argv[2], sys.argv[3], [tuple(nums[i:i + 6]) for i in range(0, len(nums), 6)])
