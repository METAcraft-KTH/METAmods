"""Draws the marks at 50% and 25% on Krampus' boss bar, where his phases begin (the resource pack's notched_6).

Usage (from the project folder): python -I tools/krampus/bossbar.py
"""
import struct
import zlib
from pathlib import Path

OUT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/minecraft/textures/gui/sprites/boss_bar"
WIDTH, HEIGHT = 182, 5
MARKS = (0.5, 0.25)
DARK, LIGHT, CLEAR = (20, 10, 14, 255), (255, 255, 255, 255), (0, 0, 0, 0)


def chunk(kind, body):
    return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body))


row = [CLEAR] * WIDTH
for mark in MARKS:
    x = round(WIDTH * mark)
    row[x - 2], row[x - 1], row[x], row[x + 1] = DARK, LIGHT, LIGHT, DARK
data = (b"\0" + b"".join(bytes(p) for p in row)) * HEIGHT
png = (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", WIDTH, HEIGHT, 8, 6, 0, 0, 0))
       + chunk(b"IDAT", zlib.compress(data, 9)) + chunk(b"IEND", b""))
OUT.mkdir(parents=True, exist_ok=True)
for name in ("notched_6_background.png", "notched_6_progress.png"):
    (OUT / name).write_bytes(png)
