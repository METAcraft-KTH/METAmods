"""Minimal reader for a world's region files (1.18+ chunks), keeping NBT types so block entities can be written back.

    World(region_dir).block(x, y, z) -> (state name, {property: value})
    World(region_dir).block_entity(x, y, z) -> typed compound Tag or None
"""
import os
import struct
import sys
import zlib

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "maze"))
import nbt  # noqa: E402

AIR = ("minecraft:air", {})


def _state(entry):
    """A palette entry: a plain string, a mixed-list wrapper or a compound with Name/Properties (or id/properties)."""
    if entry.type == nbt.STRING:
        name, props = entry.value, {}
    else:
        v = entry.value
        if "" in v:
            return _state(v[""])
        name = (v.get("Name") or v.get("id")).value
        p = v.get("Properties") or v.get("properties")
        props = {k: t.value for k, t in p.value.items()} if p else {}
    if "[" in name:  # "minecraft:x[a=b,c=d]"
        base, rest = name.split("[", 1)
        props = dict(kv.split("=", 1) for kv in rest.rstrip("]").split(",") if kv)
        name = base
    return name, props


class World:
    def __init__(self, region_dir):
        self.dir = region_dir
        self.files = {}
        self.chunks = {}

    def _file(self, rx, rz):
        if (rx, rz) not in self.files:
            path = os.path.join(self.dir, "r.%d.%d.mca" % (rx, rz))
            self.files[rx, rz] = open(path, "rb").read() if os.path.exists(path) and os.path.getsize(path) else None
        return self.files[rx, rz]

    def chunk(self, cx, cz):
        if (cx, cz) in self.chunks:
            return self.chunks[cx, cz]
        data = self._file(cx >> 5, cz >> 5)
        chunk = None
        if data:
            i = 4 * ((cx & 31) + (cz & 31) * 32)
            offset = int.from_bytes(data[i:i + 3], "big")
            if offset:
                o = offset * 4096
                length = struct.unpack(">I", data[o:o + 4])[0]
                root = nbt.read(zlib.decompress(data[o + 5:o + 4 + length]))
                sections = {}
                for s in root.get("sections", nbt.list_(nbt.COMPOUND, [])).value[1]:
                    states = s.get("block_states")
                    if states is None:
                        continue
                    palette = [_state(e) for e in states["palette"].value[1]]
                    longs = [v & 0xFFFFFFFFFFFFFFFF for v in states["data"].value] if "data" in states else []
                    sections[s["Y"].value] = (palette, longs)
                entities = {}
                for e in root.get("block_entities", nbt.list_(nbt.COMPOUND, [])).value[1]:
                    entities[e["x"].value, e["y"].value, e["z"].value] = e
                chunk = (sections, entities)
        self.chunks[cx, cz] = chunk
        return chunk

    def block(self, x, y, z):
        chunk = self.chunk(x >> 4, z >> 4)
        if not chunk or (y >> 4) not in chunk[0]:
            return AIR
        palette, longs = chunk[0][y >> 4]
        if len(palette) == 1:
            return palette[0]
        bits = max(4, (len(palette) - 1).bit_length())
        per = 64 // bits
        i = ((y & 15) * 16 + (z & 15)) * 16 + (x & 15)
        return palette[(longs[i // per] >> ((i % per) * bits)) & ((1 << bits) - 1)]

    def block_entity(self, x, y, z):
        chunk = self.chunk(x >> 4, z >> 4)
        return chunk[1].get((x, y, z)) if chunk else None
