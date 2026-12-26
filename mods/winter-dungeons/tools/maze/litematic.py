"""Minimal reader for Litematica .litematic files (gzipped NBT).

load(path) -> dict with 'meta' and 'regions': {name: Region}
Region.block(x, y, z) -> block state string, e.g. "minecraft:stone" or "minecraft:oak_stairs[facing=north,...]"
Coordinates are region-local, 0-based, with negative sizes normalised.
"""
import gzip
import struct
import sys


def _read_nbt(data):
    pos = 0

    def u(fmt, n):
        nonlocal pos
        v = struct.unpack_from(fmt, data, pos)
        pos += n
        return v[0]

    def string():
        nonlocal pos
        ln = u(">H", 2)
        s = data[pos:pos + ln].decode("utf-8", "replace")
        pos += ln
        return s

    def payload(t):
        nonlocal pos
        if t == 1: return u(">b", 1)
        if t == 2: return u(">h", 2)
        if t == 3: return u(">i", 4)
        if t == 4: return u(">q", 8)
        if t == 5: return u(">f", 4)
        if t == 6: return u(">d", 8)
        if t == 7:
            n = u(">i", 4); v = data[pos:pos + n]; pos += n; return v
        if t == 8: return string()
        if t == 9:
            et = u(">b", 1); n = u(">i", 4)
            return [payload(et) for _ in range(n)]
        if t == 10:
            d = {}
            while True:
                et = u(">b", 1)
                if et == 0: return d
                name = string()
                d[name] = payload(et)
        if t == 11:
            n = u(">i", 4); v = struct.unpack_from(">%di" % n, data, pos); pos += 4 * n; return list(v)
        if t == 12:
            n = u(">i", 4); v = struct.unpack_from(">%dq" % n, data, pos); pos += 8 * n; return list(v)
        raise ValueError("bad tag %d at %d" % (t, pos))

    t = u(">b", 1)
    string()
    return payload(t)


def _state(entry):
    name = entry["Name"]
    props = entry.get("Properties")
    if props:
        name += "[" + ",".join("%s=%s" % kv for kv in sorted(props.items())) + "]"
    return name


class Region:
    def __init__(self, name, tag):
        self.name = name
        s = tag["Size"]; p = tag["Position"]
        sx, sy, sz = s["x"], s["y"], s["z"]
        # Litematica: negative size means the region extends towards negative coords from Position.
        self.origin = (
            p["x"] + (sx + 1 if sx < 0 else 0),
            p["y"] + (sy + 1 if sy < 0 else 0),
            p["z"] + (sz + 1 if sz < 0 else 0),
        )
        self.size = (abs(sx), abs(sy), abs(sz))
        self.palette = [_state(e) for e in tag["BlockStatePalette"]]
        self.bits = max(2, (len(self.palette) - 1).bit_length())
        self.longs = [v & 0xFFFFFFFFFFFFFFFF for v in tag["BlockStates"]]
        self.tile_entities = tag.get("TileEntities", [])
        self.entities = tag.get("Entities", [])

    def index(self, x, y, z):
        w, h, l = self.size
        i = (y * l + z) * w + x
        bit = i * self.bits
        li, off = divmod(bit, 64)
        mask = (1 << self.bits) - 1
        v = self.longs[li] >> off
        if off + self.bits > 64:
            v |= self.longs[li + 1] << (64 - off)
        return v & mask

    def block(self, x, y, z):
        return self.palette[self.index(x, y, z)]


def load(path):
    with open(path, "rb") as f:
        raw = gzip.decompress(f.read())
    root = _read_nbt(raw)
    regions = {n: Region(n, t) for n, t in root["Regions"].items()}
    return {"meta": root.get("Metadata", {}), "version": root.get("MinecraftDataVersion"), "regions": regions}


if __name__ == "__main__":
    d = load(sys.argv[1])
    print("data version", d["version"], "meta", {k: v for k, v in d["meta"].items() if k != "PreviewImageData"})
    for r in d["regions"].values():
        print("region", r.name, "origin", r.origin, "size", r.size, "palette", len(r.palette),
              "tiles", len(r.tile_entities), "entities", len(r.entities))
