"""Typed NBT: every value is a Tag(type, value), so data can be written back unchanged.

Compound values are dicts name -> Tag, lists are (element_type, [Tag...]).
"""
import gzip
import struct

END, BYTE, SHORT, INT, LONG, FLOAT, DOUBLE, BYTE_ARRAY, STRING, LIST, COMPOUND, INT_ARRAY, LONG_ARRAY = range(13)


class Tag:
    __slots__ = ("type", "value")

    def __init__(self, type, value):
        self.type = type
        self.value = value

    def __getitem__(self, key):
        return self.value[key]

    def get(self, key, default=None):
        return self.value.get(key, default)

    def __contains__(self, key):
        return key in self.value

    def __repr__(self):
        return "Tag(%d, %r)" % (self.type, self.value)

    def plain(self):
        """Python value without types."""
        if self.type == COMPOUND:
            return {k: v.plain() for k, v in self.value.items()}
        if self.type == LIST:
            return [v.plain() for v in self.value[1]]
        return self.value


def compound(**items):
    return Tag(COMPOUND, dict(items))


def string(s):
    return Tag(STRING, s)


def int_(v):
    return Tag(INT, v)


def double(v):
    return Tag(DOUBLE, v)


def list_(element_type, items):
    return Tag(LIST, (element_type, list(items)))


def read(data):
    pos = 0

    def u(fmt, n):
        nonlocal pos
        v = struct.unpack_from(fmt, data, pos)[0]
        pos += n
        return v

    def text():
        nonlocal pos
        n = u(">H", 2)
        s = data[pos:pos + n].decode("utf-8", "replace")
        pos += n
        return s

    def payload(t):
        nonlocal pos
        if t == BYTE: return Tag(t, u(">b", 1))
        if t == SHORT: return Tag(t, u(">h", 2))
        if t == INT: return Tag(t, u(">i", 4))
        if t == LONG: return Tag(t, u(">q", 8))
        if t == FLOAT: return Tag(t, u(">f", 4))
        if t == DOUBLE: return Tag(t, u(">d", 8))
        if t == BYTE_ARRAY:
            n = u(">i", 4); v = bytes(data[pos:pos + n]); pos += n; return Tag(t, v)
        if t == STRING: return Tag(t, text())
        if t == LIST:
            et = u(">b", 1); n = u(">i", 4)
            return Tag(t, (et, [payload(et) for _ in range(n)]))
        if t == COMPOUND:
            d = {}
            while True:
                et = u(">b", 1)
                if et == END: return Tag(t, d)
                name = text()
                d[name] = payload(et)
        if t == INT_ARRAY:
            n = u(">i", 4); v = list(struct.unpack_from(">%di" % n, data, pos)); pos += 4 * n; return Tag(t, v)
        if t == LONG_ARRAY:
            n = u(">i", 4); v = list(struct.unpack_from(">%dq" % n, data, pos)); pos += 8 * n; return Tag(t, v)
        raise ValueError("bad tag %d at %d" % (t, pos))

    t = u(">b", 1)
    text()
    return payload(t)


def write(tag):
    out = bytearray()

    def text(s):
        b = s.encode("utf-8")
        out.extend(struct.pack(">H", len(b)))
        out.extend(b)

    def payload(t):
        k, v = t.type, t.value
        if k == BYTE: out.extend(struct.pack(">b", v))
        elif k == SHORT: out.extend(struct.pack(">h", v))
        elif k == INT: out.extend(struct.pack(">i", v))
        elif k == LONG: out.extend(struct.pack(">q", v))
        elif k == FLOAT: out.extend(struct.pack(">f", v))
        elif k == DOUBLE: out.extend(struct.pack(">d", v))
        elif k == BYTE_ARRAY: out.extend(struct.pack(">i", len(v))); out.extend(v)
        elif k == STRING: text(v)
        elif k == LIST:
            et, items = v
            out.extend(struct.pack(">bi", et if items else (et or END), len(items)))
            for i in items: payload(i)
        elif k == COMPOUND:
            for name, child in v.items():
                out.extend(struct.pack(">b", child.type)); text(name); payload(child)
            out.extend(b"\x00")
        elif k == INT_ARRAY: out.extend(struct.pack(">i%di" % len(v), len(v), *v))
        elif k == LONG_ARRAY: out.extend(struct.pack(">i%dq" % len(v), len(v), *v))
        else: raise ValueError(k)

    out.extend(struct.pack(">b", tag.type)); text(""); payload(tag)
    return bytes(out)


def read_gzip(path):
    with open(path, "rb") as f:
        return read(gzip.decompress(f.read()))


def write_gzip(path, tag):
    with open(path, "wb") as f:
        f.write(gzip.compress(write(tag), mtime=0))
