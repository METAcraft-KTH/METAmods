"""Snowy Valley: a flat-ish valley for a village, ringed by eroded mountains on three sides, a lake on the fourth (south).

    python tools/terrain/generate.py preview <out dir>   # map + perspective PNGs, no world written
    python tools/terrain/generate.py world <world dir>   # writes the four region files of a 26.3 world

Needs numpy. The area is 28 x 28 chunks, x -224..223, z -256..191; outside it the world is the snowy superflat the world was created
with (grass at y 64, a snow layer on top), and the terrain falls to that height at its edges. The layout is
drawn at 3.5 times the size (SHRINK) and scaled down; heights and the rock detail are in real blocks.
Chunks are written in the 1.21 format (DataVersion 3953) and Minecraft upgrades them when it loads them.
"""
import math
import os
import struct
import sys
import time
import zlib

import numpy as np

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "maze"))
import nbt  # noqa: E402
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import castle  # noqa: E402

N = 448
X0, Z0 = -224, -256
SHRINK = 3.5  # the layout fields below are written in units 3.5 times larger than blocks
SEED = 7121
LAKE = 68          # water surface y
PLAIN = 64         # top block y of the surrounding superflat
VILLAGE = (0, 0)  # middle of the building area
DATA_VERSION = 3953
MAX_TOP = 285


# ---------------------------------------------------------------- noise and helpers

class Perlin:
    def __init__(self, seed):
        rng = np.random.default_rng(seed)
        p = rng.permutation(256)
        self.p = np.concatenate([p, p]).astype(np.int64)
        ang = rng.random(256) * 2 * np.pi
        self.gx, self.gz = np.cos(ang), np.sin(ang)

    def __call__(self, x, z):
        xi = np.floor(x).astype(np.int64); zi = np.floor(z).astype(np.int64)
        xf = x - xi; zf = z - zi
        xi &= 255; zi &= 255
        p = self.p

        def g(ix, iz, dx, dz):
            h = p[p[ix] + iz]
            return self.gx[h] * dx + self.gz[h] * dz

        u = xf * xf * xf * (xf * (xf * 6 - 15) + 10)
        v = zf * zf * zf * (zf * (zf * 6 - 15) + 10)
        a = g(xi, zi, xf, zf) + u * (g(xi + 1, zi, xf - 1, zf) - g(xi, zi, xf, zf))
        b = g(xi, zi + 1, xf, zf - 1) + u * (g(xi + 1, zi + 1, xf - 1, zf - 1) - g(xi, zi + 1, xf, zf - 1))
        return (a + v * (b - a)) * 1.41


def fbm(noise, x, z, octaves=4, gain=0.5):
    total = np.zeros(np.broadcast(x, z).shape); amp = 1.0; norm = 0.0; f = 1.0
    for o in range(octaves):
        total += amp * noise(x * f + o * 37.1, z * f - o * 19.7)
        norm += amp; amp *= gain; f *= 2.0
    return total / norm


def ridged(noise, x, z, octaves=8, gain=0.5):
    total = np.zeros(np.broadcast(x, z).shape); amp = 1.0; norm = 0.0; f = 1.0; weight = 1.0
    for o in range(octaves):
        s = 1.0 - np.abs(noise(x * f + o * 31.7, z * f - o * 17.3))
        s = s * s * weight
        weight = np.clip(s * 2.0, 0, 1)
        total += s * amp
        norm += amp; amp *= gain; f *= 2.0
    return total / norm


def smoothstep(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


def box_blur(a, r, passes=1):
    for _ in range(passes):
        for ax in (0, 1):
            pad = [(r + 1, r) if i == ax else (0, 0) for i in range(2)]
            c = np.cumsum(np.pad(a, pad, mode="edge"), axis=ax)
            a = (c[2 * r + 1:] - c[:-2 * r - 1]) if ax == 0 else (c[:, 2 * r + 1:] - c[:, :-2 * r - 1])
            a = a / (2 * r + 1)
    return a


def resample(a, n_out):
    n_in = a.shape[0]
    t = np.clip((np.arange(n_out) + 0.5) * n_in / n_out - 0.5, 0, n_in - 1.0001)
    i = t.astype(int); f = t - i
    rows = a[i] * (1 - f)[:, None] + a[i + 1] * f[:, None]
    return rows[:, i] * (1 - f)[None, :] + rows[:, i + 1] * f[None, :]


def shifted(a, dz, dx, fill):
    out = np.full_like(a, fill)
    n = a.shape[0]
    out[max(dz, 0):n + min(dz, 0), max(dx, 0):n + min(dx, 0)] = a[max(-dz, 0):n + min(-dz, 0), max(-dx, 0):n + min(-dx, 0)]
    return out


def grid(n, step):
    off = (np.arange(n) + 0.5) * step - 0.5
    return np.meshgrid(X0 + off, Z0 + off)  # X[z, x], Z[z, x]


# ---------------------------------------------------------------- erosion

NEIGHBOURS = [(dz, dx, math.hypot(dz, dx)) for dz in (-1, 0, 1) for dx in (-1, 0, 1) if dz or dx]


def evolve(h, uplift, fixed, iters, cell, slope_limit):
    """Stream-power landscape evolution (implicit, after Braun & Willett 2013) with a hillslope angle limit.

    Rock is pushed up by `uplift` each step and rivers cut it down in proportion to sqrt(drainage area) times
    slope, so ridges and branching valleys form like they do in real ranges. `fixed` cells are base level."""
    n = h.shape[0]; size = n * n
    h = h.astype(float).copy()
    idx = np.arange(size).reshape(n, n)
    k_dt, area_exp = 0.06, 0.5
    free = ~fixed
    for it in range(iters):
        h[free] += uplift[free]
        best = np.zeros((n, n)); rcv = idx.copy(); rd = np.ones((n, n))
        for dz, dx, dist in NEIGHBOURS:
            hn = shifted(h, -dz, -dx, np.inf)
            s = (h - hn) / (dist * cell)
            better = s > best
            best = np.where(better, s, best); rcv = np.where(better, idx + dz * n + dx, rcv); rd = np.where(better, dist * cell, rd)
        flat = h.ravel(); r = rcv.ravel()
        order = np.argsort(flat, kind="stable")
        area = np.full(size, cell * cell)
        o_desc = order[::-1].tolist(); rl = r.tolist(); al = area.tolist()
        for i in o_desc:
            j = rl[i]
            if j != i:
                al[j] += al[i]
        F = (k_dt * np.array(al) ** area_exp / rd.ravel())
        F[fixed.ravel()] = 0.0
        F = F.tolist(); hl = flat.tolist()
        for i in order.tolist():
            f = F[i]
            if f:
                hl[i] = (hl[i] + f * hl[rl[i]]) / (1.0 + f)
        h = np.array(hl).reshape(n, n)
        # hillslopes: nothing steeper than the angle of repose of broken rock
        for _ in range(2):
            for dz, dx, dist in NEIGHBOURS:
                hn = shifted(h, -dz, -dx, np.inf)
                h = np.where(free, np.minimum(h, hn + slope_limit * cell * dist), h)
    return h


# ---------------------------------------------------------------- shape of the place

SHIFT = 22  # the main valley and lake sit this far south, to leave room for the north pass and basin
PASS = ((2, -40), (2, -98), 27)   # valley through the north range: centre line ends, half width
NORTH = ((2, -127), 29, 23)        # the smaller basin beyond it: centre, half sizes x and z
# the castle stands on terraces (castle.TERRACES) cut into the basin's back wall, the lowest at y 107
# outside stair path flights (x from, x to, z, y from, y to) and landings; none now: the way up is the
# castle's gate tunnel through the rock
FLIGHTS = []
LANDINGS = []
FALLS = [(-36, -31), (35, 39)]  # x ranges of the frozen waterfalls on the cliff under the castle


def smin(a, b, k):
    hmix = np.clip(0.5 + 0.5 * (b - a) / k, 0, 1)
    return b * (1 - hmix) + a * hmix - k * hmix * (1 - hmix)


def basin(X, Z, P):
    """Valley, pass, north basin and lake shapes. Distances in blocks, negative inside. The main valley and lake
    were laid out in units SHRINK times larger (hence the divisions)."""
    wx = 65 * fbm(P[0], X * SHRINK / 300, Z * SHRINK / 300, 4) / SHRINK
    wz = 65 * fbm(P[1], X * SHRINK / 300, Z * SHRINK / 300, 4) / SHRINK
    Xw, Zw = X + wx, Z + wz
    Zm = Zw - SHIFT
    dv = (np.sqrt((Xw / (200 / SHRINK)) ** 2 + ((Zm + 80 / SHRINK) / (165 / SHRINK)) ** 2) - 1) * 50
    dl = (np.sqrt(((Xw - 10 / SHRINK) / (265 / SHRINK)) ** 2 + ((Zm - 228 / SHRINK) / (122 / SHRINK)) ** 2) - 1) * 35
    (ax, az), (bx, bz), r = PASS
    t = np.clip((Zw - az) / (bz - az), 0, 1)
    dp = np.hypot(Xw - ax, Zw - (az + (bz - az) * t)) - r * (1 - 0.12 * np.sin(np.pi * t))  # a little narrower midway
    (nx, nz), rx, rz = NORTH
    dn = (np.sqrt(((Xw - nx) / rx) ** 2 + ((Zw - nz) / rz) ** 2) - 1) * min(rx, rz)
    db = smin(smin(smin(dl, dv, 17), dp, 6), dn, 6)
    return db, dl, smoothstep(0, 26, edge_dist(X, Z))


def edge_dist(X, Z):
    return np.minimum(np.minimum(X - X0, X0 + N - 1 - X), np.minimum(Z - Z0, Z0 + N - 1 - Z))


def fields(X, Z, P):
    db, dl, e = basin(X, Z, P)
    m = smoothstep(0, 30, db) ** 1.1
    inner = LAKE + 1.5 + np.clip(np.maximum(dl, 0) * 0.12, 0, 7) + 1.0 * fbm(P[6], X / 45, Z / 45, 3)
    floor = PLAIN + 0.5 + (inner - PLAIN - 0.5) * e
    massif = np.clip(0.55 + 0.9 * fbm(P[2], X / 75, Z / 75, 3) + 0.5 * (ridged(P[5], X / 85, Z / 85, 3) - 0.4), 0.25, 1.6)
    south = 1 - 0.7 * smoothstep(90 + SHIFT, 125 + SHIFT, Z)
    uplift = m * south * massif * smoothstep(-10, 50, edge_dist(X, Z))
    return db, dl, e, m, floor, uplift, inner


def mountains(P):
    """Height at 2 blocks per cell: noise to seed the drainage, then a few hundred thousand years of rain.

    Only the valley floor is base level and the ground rises gently away from it, so every river runs to the
    valley and cuts side valleys deep into the range. Afterwards the peaks are sharpened and the outer edge is
    let down to the plain."""
    n, cell = N // 2, 2
    Xc, Zc = grid(n, cell)
    db, dl, e, m, floor, uplift, inner = fields(Xc, Zc, P)
    seed = inner + m * (0.5 * np.maximum(db, 0) + 15 * ridged(P[3], Xc / 40, Zc / 40, 5))
    fixed = m < 0.02
    h = evolve(seed, uplift * 4.0, fixed, 110, cell, 1.9)
    rise = np.maximum(h - inner, 0)
    top = np.percentile(rise, 99.8)
    scale = np.clip(128 / top, 0.5, 2.5)
    print("mountain relief %.0f, scaled by %.2f" % (top, scale))
    rise = rise * scale
    # the ridges round the north pass and basin are too narrow for rivers to leave them tall: raise them
    north = smoothstep(-45, -80, Zc)
    rise += north * smoothstep(0, 22, db) * 62 * (0.5 + 0.6 * ridged(P[4], Xc / 28, Zc / 28, 4))
    peak = 128.0
    rise = peak * (np.clip(rise, 0, None) / peak) ** 1.3  # pointed summits over broader feet
    h = inner + rise
    h = np.where(h > 215, 215 + (h - 215) * 0.65, h)
    return PLAIN + 0.5 + (h - PLAIN - 0.5) * e


CREEK = [(205, -345), (190, -290), (168, -225), (150, -160), (160, -95), (178, -30), (172, 30), (158, 85), (150, 140)]
CREEK = [(x / SHRINK, z / SHRINK + 22) for x, z in CREEK]


def creek_path(P):
    pts = []
    for (ax, az), (bx, bz) in zip(CREEK, CREEK[1:]):
        steps = int(math.hypot(bx - ax, bz - az) * 2)
        for s in range(steps):
            t = s / steps
            pts.append((ax + (bx - ax) * t, az + (bz - az) * t))
    pts = np.array(pts)
    d = np.diff(pts, axis=0, prepend=pts[:1]); d[0] = d[1]
    nrm = np.stack([-d[:, 1], d[:, 0]], 1) / np.linalg.norm(d, axis=1)[:, None]
    along = np.arange(len(pts)) * 0.5
    pts += nrm * (3 * fbm(P[7], along / 20, np.zeros_like(along) + 3.3, 2))[:, None]
    return pts


def terrain():
    P = [Perlin(SEED + i) for i in range(24)]
    t0 = time.time()
    hc = mountains(P)
    print("mountains %.1fs, range %.1f..%.1f" % (time.time() - t0, hc.min(), hc.max()))

    X, Z = grid(N, 1)
    db, dl, e, m, floor, uplift, inner = fields(X, Z, P)
    h = resample(hc, N)
    # rocky detail on the mountains, soft bumps in the valley
    # crags: sharp ridged detail, strongest high up
    wx = X + 10 * fbm(P[19], X / 40, Z / 40, 2); wz = Z + 10 * fbm(P[20], X / 40, Z / 40, 2)
    hi = np.clip((h - 90) / 90, 0, 1)
    h += e * (m * ((5 + 9 * hi) * (ridged(P[21], wx / 38, wz / 38, 4) - 0.42) + 1.5 * fbm(P[8], X / 12, Z / 12, 3)
                   + (2 + 4 * hi) * (ridged(P[9], wx / 15, wz / 15, 3) - 0.4))
              + (1 - m) * 0.6 * fbm(P[10], X / 18, Z / 18, 3))
    # the castle terraces, cut into the back wall of the north basin and built out where it is lower
    core = np.zeros((N, N), bool)
    dmin = np.full((N, N), 1e9); rise = np.full((N, N), 1e9)
    for t in castle.TERRACES:
        hx, hz = (t["x1"] - t["x0"]) / 2, (t["zf"] - t["zb"]) / 2
        mx, mz = (t["x0"] + t["x1"]) / 2, (t["zf"] + t["zb"]) / 2
        ex = np.maximum(np.abs(X - mx) - hx, 0); ez = np.maximum(np.abs(Z - mz) - hz, 0)
        d = np.hypot(ex, ez)
        inside = d < 0.5
        h = np.where(inside, t["y"] + 0.5, h)
        core |= inside
        dmin = np.minimum(dmin, d)
        rise = np.minimum(rise, t["y"] + 3 + d * 1.7)
    t1 = castle.TERRACES[0]
    crag = 9 * (ridged(P[4], X / 14, Z / 14, 3) - 0.4)
    # beside and behind them the mountain carries on up
    w = smoothstep(60, 30, dmin) * smoothstep(t1["zf"] + 12, t1["zf"] - 6, Z)
    h = np.where(~core, np.maximum(h, (rise + crag) * w + h * (1 - w)), h)
    # in front of the lowest one the cliff falls steeply to the basin floor
    sx, hx1 = (t1["x0"] + t1["x1"]) / 2, (t1["x1"] - t1["x0"]) / 2
    along = np.clip(1 - np.abs((X - sx) / (hx1 * 1.15)) ** 4, 0, 1)
    front = (Z > t1["zf"]) & ~core & (along > 0)
    drop = t1["y"] - (Z - t1["zf"]) * 5.0 + 3 * fbm(P[22], X / 5, Z / 5, 2)
    h = np.where(front, np.maximum(h, np.minimum(drop, t1["y"]) * along ** 0.3 + h * (1 - along ** 0.3)), h)
    falls = np.zeros((N, N), bool)
    for xa, xb in FALLS:
        falls |= (X >= xa) & (X <= xb) & (Z > t1["zf"]) & (Z < t1["zf"] + 16) & front
    # the stair path, cut into (and built out from) the cliff face
    path = np.zeros((N, N), bool)
    stairs = []
    for x0, x1, z, ya, yb in FLIGHTS:
        step = 1 if x1 > x0 else -1
        xs = list(range(x0, x1 + step, step))
        ys = [ya + round((yb - ya) * k / (len(xs) - 1)) for k in range(len(xs))]
        for k, (x, y) in enumerate(zip(xs, ys)):
            for dz in (-1, 0, 1):
                h[z + dz - Z0, x - X0] = y + 0.5
                path[z + dz - Z0, x - X0] = True
                if k + 1 < len(ys) and ys[k + 1] > y:
                    stairs.append((x, y + 1, z + dz, "east" if step > 0 else "west"))
    for x0, x1, z0, z1, y in LANDINGS:
        h[z0 - Z0:z1 + 1 - Z0, x0 - X0:x1 + 1 - X0] = y + 0.5
        path[z0 - Z0:z1 + 1 - Z0, x0 - X0:x1 + 1 - X0] = True
    # calmer ground where the village goes
    vd = np.hypot(X - VILLAGE[0], Z - VILLAGE[1])
    f = (1 - smoothstep(22, 48, vd)) * 0.65
    h = h * (1 - f) + box_blur(h, 5, 3) * f

    # lake bed and shores
    depth = np.clip(-dl * 0.45, 0, 13) + 1.2 + 1.2 * fbm(P[11], X / 20, Z / 20, 3)
    h = np.where(dl < 0, np.minimum(h, LAKE - depth), h)
    shore_slope = 0.25 + 2.0 * m
    h = np.where(dl >= 0, np.minimum(h, LAKE + 0.6 + dl * shore_slope), h)
    # nothing outside the lake's own bowl may dip under its surface, or the water would find a way out
    h = np.where((dl >= 1) & (edge_dist(X, Z) >= 8), np.maximum(h, LAKE + 1.2), h)

    # frozen creek from the eastern mountains down to the lake
    pts = creek_path(P)
    dist = np.full((N, N), np.inf); near = np.full((N, N), -1)
    for k, (px, pz) in enumerate(pts):
        ci, cj = int(px - X0), int(pz - Z0)
        sl = (slice(max(cj - 10, 0), min(cj + 11, N)), slice(max(ci - 10, 0), min(ci + 11, N)))
        d = np.hypot(X[sl] - px, Z[sl] - pz)
        better = d < dist[sl]
        dist[sl] = np.where(better, d, dist[sl]); near[sl] = np.where(better, k, near[sl])
    pi = np.clip((pts[:, 0] - X0).astype(int), 0, N - 1); pj = np.clip((pts[:, 1] - Z0).astype(int), 0, N - 1)
    along = np.convolve(np.pad(h[pj, pi], 6, mode="edge"), np.ones(13) / 13, mode="valid")
    pfloor = np.maximum(np.minimum.accumulate(along), LAKE)
    steep = np.abs(np.gradient(pfloor)) * 2 > 0.3  # per block along the path
    width = 0.9 + 0.9 * np.linspace(0, 1, len(pts))
    has = near >= 0
    kk = np.where(has, near, 0)
    pf = np.floor(pfloor[kk]); wd = width[kk]
    channel = has & (dist <= wd) & (dl >= -2)
    bank = has & (dist > wd) & (dist <= wd + 8)
    h = np.where(bank, np.minimum(h, pf + 0.5 + (dist - wd) * 0.9), h)
    h = np.where(channel, np.minimum(h, pf - 2 + 0.5), h)
    creek_steep = steep[kk] & channel
    return dict(h=h, X=X, Z=Z, db=db, dl=dl, e=e, m=m, creek=channel, creek_steep=creek_steep, P=P, vd=vd,
                path=path, stairs=stairs, shelf=core, falls=falls & ~path)


# ---------------------------------------------------------------- blocks

BLOCKS = ["minecraft:air"]
ID = {"minecraft:air": 0}


def bid(name):
    if name not in ID:
        ID[name] = len(BLOCKS); BLOCKS.append(name)
    return ID[name]


AIR = 0
STONE, DEEPSLATE, BEDROCK = bid("minecraft:stone"), bid("minecraft:deepslate"), bid("minecraft:bedrock")
WATER, ICE, PACKED, BLUE = bid("minecraft:water[level=0]"), bid("minecraft:ice"), bid("minecraft:packed_ice"), bid("minecraft:blue_ice")
GRASS, DIRT, PODZOL, COARSE = bid("minecraft:grass_block[snowy=true]"), bid("minecraft:dirt"), bid("minecraft:podzol[snowy=true]"), bid("minecraft:coarse_dirt")
GRAVEL, SAND, CLAY = bid("minecraft:gravel"), bid("minecraft:sand"), bid("minecraft:clay")
SNOWB, POWDER = bid("minecraft:snow_block"), bid("minecraft:powder_snow")
ANDESITE, TUFF, CALCITE, COBBLE, MOSSY = (bid("minecraft:andesite"), bid("minecraft:tuff"), bid("minecraft:calcite"),
                                          bid("minecraft:cobblestone"), bid("minecraft:mossy_cobblestone"))
SNOW = [0] + [bid("minecraft:snow[layers=%d]" % n) for n in range(1, 9)]
LOG = bid("minecraft:spruce_log[axis=y]")
LEAVES = [0] + [bid("minecraft:spruce_leaves[distance=%d,persistent=false,waterlogged=false]" % d) for d in range(1, 7)]
CDEEP = bid("minecraft:cobbled_deepslate")
STRATA = np.array([STONE, STONE, ANDESITE, TUFF, STONE, DEEPSLATE, STONE, ANDESITE, STONE, TUFF, TUFF, STONE,
                   ANDESITE, DEEPSLATE, STONE, STONE, ANDESITE, CDEEP, STONE, TUFF, STONE, ANDESITE], np.uint16)
ORES = [  # stone ore, deepslate ore, blobs per chunk, y min, y max, blob size
    ("coal", 18, 0, 200, 9), ("iron", 10, -40, 130, 6), ("copper", 7, 0, 100, 8), ("gold", 3, -60, 32, 6),
    ("redstone", 4, -60, 12, 6), ("lapis", 2, -60, 60, 5), ("diamond", 2, -60, -16, 4), ("emerald", 3, 100, 250, 1)]
ORE_IDS = [(bid("minecraft:%s_ore" % o[0]), bid("minecraft:deepslate_%s_ore" % o[0])) + o[1:] for o in ORES]

ROCK, SCREE, SNOWF, GLACIER, SOIL, SHORE, LAKEBED, CREEKBED = range(1, 9)


def surface(T):
    h, X, Z, P, m = T["h"], T["X"], T["Z"], T["P"], T["m"]
    rng = np.random.default_rng(SEED + 99)
    top = np.clip(np.floor(h), -60, MAX_TOP).astype(np.int64)
    frac = h - np.floor(h)

    # the lake: everything below its surface that is joined to the middle of it
    low = top < LAKE
    lake = np.zeros((N, N), bool)
    lake[66 + SHIFT - Z0, 3 - X0] = True
    while True:
        grown = lake | shifted(lake, 1, 0, False) | shifted(lake, -1, 0, False) | shifted(lake, 0, 1, False) | shifted(lake, 0, -1, False)
        grown &= low
        if (grown == lake).all():
            break
        lake = grown
    assert not (lake[0].any() or lake[-1].any() or lake[:, 0].any() or lake[:, -1].any()), "lake leaks out of the area"
    shore_d = np.zeros((N, N))
    ring = lake.copy()
    for d in range(1, 40):
        ring = ring & shifted(ring, 1, 0, True) & shifted(ring, -1, 0, True) & shifted(ring, 0, 1, True) & shifted(ring, 0, -1, True)
        shore_d += ring

    gz, gx = np.gradient(box_blur(h, 1))
    slope = np.hypot(gx, gz)
    gz, gx = np.gradient(box_blur(h, 2, 2))
    broad = np.hypot(gx, gz)
    hollow = box_blur(h, 4, 2) - h
    treeline = 118 + 7 * fbm(P[12], X / 60, Z / 60, 3)
    patch = fbm(P[13], X / 10, Z / 10, 3)
    r = rng.random((N, N))

    creek = T["creek"] & ~lake
    cls = np.full((N, N), SOIL, np.uint8)
    rock_thr = 1.2 + 0.3 * fbm(P[14], X / 20, Z / 20, 2) - 0.25 * smoothstep(110, 170, top)
    high = top > treeline + 5 + 4 * patch
    cls[high] = SNOWF
    cls[high & (top > 160) & (hollow > 1.2) & (slope < 0.8)] = GLACIER
    cls[~high & (broad > 0.85 + 0.15 * patch)] = SCREE
    gully = (hollow > 0.8 + 0.6 * patch) & (broad < 1.7)  # snow collects in the gullies
    cls[((broad > rock_thr) | (slope > 2.2)) & ~gully] = ROCK
    cls[(top <= LAKE + 1) & (T["dl"] < 14)] = SHORE
    cls[T["path"] | T["shelf"]] = SOIL
    cls[T["falls"]] = GLACIER
    cls[creek] = CREEKBED
    cls[lake] = LAKEBED

    topb = np.full((N, N), GRASS, np.uint16); subb = np.full((N, N), DIRT, np.uint16)
    subd = np.full((N, N), 3, np.int64) + (r < 0.4)
    snow = np.zeros((N, N), np.int64)

    forest = fbm(P[15], X / 60, Z / 60, 3)
    s = cls == SOIL
    topb[s] = SNOWB; subb[s] = DIRT
    s2 = s & (patch > 0.55)
    topb[s2] = SNOWB; subb[s2] = SNOWB; subd[s2] = 2  # drifts

    s = cls == SCREE
    pick = np.array([GRAVEL, ANDESITE, STONE, COBBLE, TUFF, STONE], np.uint16)
    topb[s] = np.where(r[s] < 0.5, SNOWB, pick[(r[s] * 12 % 6).astype(int)]); subb[s] = GRAVEL; subd[s] = 1 + (r[s] > 0.5)

    s = cls == ROCK
    topb[s] = STONE; subd[s] = 0

    s = cls == SNOWF
    topb[s] = SNOWB; subb[s] = SNOWB; subd[s] = np.where(slope[s] < 0.6, 3, 1)

    s = cls == GLACIER
    topb[s] = np.where(r[s] < 0.15, BLUE, PACKED); subb[s] = PACKED; subd[s] = 4
    topb[s & (patch > 0.2)] = SNOWB

    s = T["falls"]  # frozen waterfalls: ice all the way through the cliff face
    topb[s] = np.where(r[s] < 0.3, BLUE, np.where(r[s] < 0.6, ICE, PACKED)); subb[s] = PACKED; subd[s] = 8

    s = cls == SHORE
    topb[s] = np.where(patch[s] > 0, GRAVEL, SAND); subb[s] = np.where(patch[s] > 0.3, GRAVEL, SAND); subd[s] = 2
    topb[s & (top > LAKE) & (r < 0.6)] = SNOWB

    s = cls == LAKEBED
    deep = shore_d > 6
    topb[s] = np.where(deep[s], np.where(patch[s] > 0.2, CLAY, GRAVEL), np.where(patch[s] > 0.1, GRAVEL, SAND))
    subb[s] = np.where(patch[s] > 0.2, CLAY, GRAVEL); subd[s] = 3

    s = cls == CREEKBED
    topb[s] = GRAVEL; subb[s] = GRAVEL; subd[s] = 1

    water = np.full((N, N), -999, np.int64); ice = np.full((N, N), -999, np.int64)
    water[lake] = LAKE
    rim = lake & (shore_d < 2 + 6 * (fbm(P[16], X / 25, Z / 25, 3) + 0.5))
    ice[rim] = LAKE
    # creek: water one block over its bed, ice on top; solid ice where it is steep or water could run out
    cw = np.where(creek, top + 1, -999)
    ci = np.where(creek, top + 2, -999)
    frozen = T["creek_steep"] & creek
    for dz, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        ntop = shifted(top, dz, dx, 10 ** 6); ncreek = shifted(creek, dz, dx, False); nci = shifted(ci, dz, dx, 10 ** 6)
        lower = np.where(ncreek, nci < cw, ntop < cw)
        frozen |= creek & lower
    water[creek] = cw[creek]
    ice[creek] = ci[creek]
    frozen_col = creek & frozen

    biome = np.full((N, N), 0, np.uint8)  # index into BIOMES
    biome[top > treeline - 12] = 1
    biome[top > treeline + 8] = 2
    biome[(top > 165) & (slope < 1.2)] = 3
    biome[(top > 165) & (slope >= 1.2)] = 4
    biome[lake] = 5
    return dict(top=top, cls=cls, topb=topb, subb=subb, subd=subd, snow=snow, water=water, ice=ice,
                frozen=frozen_col, lake=lake, slope=broad, treeline=treeline, biome=biome, forest=forest,
                ledge=(cls == ROCK) & (slope < 1.5) & (r < 0.6),
                strata=(10 * fbm(P[18], X / 16, Z / 16, 3) + 0.35 * X + 0.15 * Z).astype(np.int64) + 1000)


BIOMES = ["minecraft:snowy_taiga", "minecraft:grove", "minecraft:snowy_slopes", "minecraft:frozen_peaks",
          "minecraft:jagged_peaks", "minecraft:frozen_river"]


# ---------------------------------------------------------------- trees and boulders

def spruce(rng, height, max_r, crown, mega=False):
    trunk = [(0, 0), (1, 0), (0, 1), (1, 1)] if mega else [(0, 0)]
    trunk_h = height - (2 if mega else 1)
    logs = {(tx, y, tz) for y in range(trunk_h) for tx, tz in trunk}
    c = 0.5 if mega else 0.0
    bottom = max(2, int(height * (1 - crown)))
    layers = height - bottom
    leaves = set()
    for y in range(bottom, height + 1):
        k = height - y
        if k == 0:
            rr = 0.3 if not mega else 0.75
        elif k == 1:
            rr = 1.0
        else:
            rr = max_r * (k / layers) ** 0.85 + rng.uniform(-0.35, 0.35)
            if k % 2 == 1 and k < layers - 1:
                rr -= 0.9
            rr = max(rr, 1.0)
        R = int(rr) + 2
        for dx in range(-R, R + 2):
            for dz in range(-R, R + 2):
                if (dx - c) ** 2 + (dz - c) ** 2 <= rr * rr + 0.35 and (dx, y, dz) not in logs:
                    leaves.add((dx, y, dz))
    leaves.add((0, height + 1, 0)) if not mega else None
    out = [(x, y, z, LOG, 0) for x, y, z in logs] + [(tx, -1, tz, DIRT, 1) for tx, tz in trunk]
    la = np.array(sorted(logs))
    for x, y, z in leaves:
        d = int(np.abs(la - (x, y, z)).sum(1).min())
        if d <= 6:
            out.append((x, y, z, LEAVES[d], 0))
    return np.array(out, np.int64)


def boulder(rng):
    r = rng.uniform(1.2, 2.6)
    out = []
    R = int(r) + 1
    pick = [STONE, STONE, COBBLE, MOSSY, ANDESITE]
    for x in range(-R, R + 1):
        for y in range(-R, R + 1):
            for z in range(-R, R + 1):
                if (x * x) / (r * r) + (y * y) / (r * r * 0.55) + (z * z) / (r * r) <= 1 + rng.uniform(-0.15, 0.15):
                    out.append((x, y, z, pick[rng.integers(len(pick))], 1))
    return np.array(out, np.int64)


def features(T, S):
    rng = np.random.default_rng(SEED + 7)
    top, slope, cls = S["top"], S["slope"], S["cls"]
    normal = [spruce(rng, int(rng.integers(9, 15)), rng.uniform(2.4, 3.3), rng.uniform(0.72, 0.85)) for _ in range(30)]
    tall = [spruce(rng, int(rng.integers(15, 22)), rng.uniform(2.2, 2.9), rng.uniform(0.5, 0.62)) for _ in range(20)]
    small = [spruce(rng, int(rng.integers(5, 9)), rng.uniform(1.6, 2.2), 0.85) for _ in range(15)]
    mega = [spruce(rng, int(rng.integers(22, 30)), rng.uniform(4.0, 5.0), rng.uniform(0.62, 0.72), True) for _ in range(10)]
    rocks = [boulder(rng) for _ in range(20)]

    cell = 4
    gi = np.arange(0, N, cell)
    ci, cj = np.meshgrid(gi, gi)
    ci = (ci + rng.integers(0, cell, ci.shape)).ravel(); cj = (cj + rng.integers(0, cell, cj.shape)).ravel()
    t = top[cj, ci]; tl = S["treeline"][cj, ci]
    dens = 0.1 + 0.6 * smoothstep(-0.15, 0.25, S["forest"][cj, ci])
    dens *= 1 - smoothstep(tl - 20, tl + 2, t)
    dens *= 1 - smoothstep(0.8, 1.15, slope[cj, ci])
    dens *= 0.06 + 0.94 * smoothstep(24, 52, T["vd"][cj, ci])
    dens *= (cls[cj, ci] == SOIL)
    dens *= T["e"][cj, ci] > 0.6
    (nx, nz), rx, rz = NORTH
    dens *= np.hypot((ci + X0 - nx) / rx, (cj + Z0 - nz) / rz) > 1.6  # no trees in the north basin
    dens *= ~(T["path"] | T["shelf"])[cj, ci]
    take = rng.random(dens.shape) < dens
    parts = []
    for x, z, y, line in zip(ci[take], cj[take], t[take], tl[take]):
        u = rng.random()
        if y > line - 10:
            tpl = small[rng.integers(len(small))]
        elif y < 85 and u < 0.04:
            tpl = mega[rng.integers(len(mega))]
        elif u < 0.35:
            tpl = tall[rng.integers(len(tall))]
        else:
            tpl = normal[rng.integers(len(normal))]
        parts.append(tpl + np.array([x + X0, y + 1, z + Z0, 0, 0]))
    ntrees = len(parts)
    # boulders scattered over the low ground, none in the middle of the village area
    bi = rng.integers(0, N, 1500); bj = rng.integers(0, N, 1500)
    ok = (cls[bj, bi] == SOIL) & (T["vd"][bj, bi] > 26) & ~(T["path"] | T["shelf"])[bj, bi] & (rng.random(1500) < 0.05) & (top[bj, bi] < 110)
    for x, z in zip(bi[ok], bj[ok]):
        parts.append(rocks[rng.integers(len(rocks))] + np.array([x + X0, top[z, x], z + Z0, 0, 0]))
    print("trees %d, boulders %d" % (ntrees, len(parts) - ntrees))
    blocks = castle.build()
    parts.append(np.array([[x, y, z, bid(state), int(force)] for (x, y, z), (state, force) in blocks.items()], np.int64))
    for x, y, z, facing in T["stairs"]:
        parts.append(np.array([[x, y, z, bid("minecraft:quartz_stairs[facing=%s,half=bottom,shape=straight,waterlogged=false]" % facing), 1]], np.int64))
    print("castle blocks %d, stair blocks %d" % (len(blocks), len(T["stairs"])))
    # clusters of ice crystals growing out of the rock and snow around the castle
    spikes = 0
    cand_x = rng.integers(-62, 66, 1500); cand_z = rng.integers(-228, -148, 1500)
    for x, z in zip(cand_x, cand_z):
        i, j = x - X0, z - Z0
        if T["shelf"][j, i] or T["path"][j, i] or top[j, i] < 82 or cls[j, i] in (LAKEBED, CREEKBED) or spikes >= 12:
            continue
        if rng.random() > 0.35:
            continue
        spikes += 1
        for _ in range(int(rng.integers(1, 4))):  # a few crystals per cluster
            ox, oz = int(rng.integers(-2, 3)), int(rng.integers(-2, 3))
            hs, rb = int(rng.integers(4, 10)), rng.uniform(0.7, 1.5)
            lx, lz = rng.uniform(-0.25, 0.25), rng.uniform(-0.25, 0.25)
            base = top[min(max(j + oz, 0), N - 1), min(max(i + ox, 0), N - 1)] - 1
            pts = []
            for k in range(hs):
                rr = rb * (1 - k / hs) ** 1.3
                R = int(rr) + 1
                for dx in range(-R, R + 1):
                    for dz in range(-R, R + 1):
                        if dx * dx + dz * dz <= rr * rr + 0.3:
                            state = BLUE if rng.random() < 0.55 else PACKED
                            pts.append([x + ox + dx + round(lx * k), base + k, z + oz + dz + round(lz * k), state, 0])
            if pts:
                parts.append(np.array(pts, np.int64))
    print("ice crystal clusters %d" % spikes)
    allb = np.concatenate(parts)
    allb = allb[(allb[:, 1] > -64) & (allb[:, 1] < 320)]
    allb = allb[(allb[:, 0] >= X0) & (allb[:, 0] < X0 + N) & (allb[:, 2] >= Z0) & (allb[:, 2] < Z0 + N)]
    key = ((allb[:, 0] >> 4) + 64) * 1000 + ((allb[:, 2] >> 4) + 64)
    order = np.argsort(key, kind="stable")
    allb, key = allb[order], key[order]
    uk, starts = np.unique(key, return_index=True)
    ends = np.append(starts[1:], len(key))
    return {int(k): allb[a:b] for k, a, b in zip(uk, starts, ends)}


# ---------------------------------------------------------------- chunks and regions

YS = np.arange(-64, 320)[:, None, None]
IS_LEAF = np.zeros(4096, bool)
IS_SKULL = np.zeros(4096, bool)
SOFT = np.zeros(4096, bool)


def build_chunk(cx, cz, S, feats, rng):
    i0, j0 = cx * 16 - X0, cz * 16 - Z0
    sl = (slice(j0, j0 + 16), slice(i0, i0 + 16))
    top = S["top"][sl][None]
    depth = top - YS
    b = np.zeros((384, 16, 16), np.uint16)
    b[depth >= 0] = STONE
    dl = rng.integers(0, 8, (16, 16))
    b[(depth >= 0) & (YS < dl[None])] = DEEPSLATE
    b[0] = BEDROCK
    for k, p in enumerate((0.8, 0.6, 0.4, 0.2)):
        b[1 + k][rng.random((16, 16)) < p] = BEDROCK
    for ore, dore, count, ymin, ymax, size in ORE_IDS:
        c = np.stack([rng.integers(0, 16, count), rng.integers(ymin + 64, ymax + 64, count), rng.integers(0, 16, count)], 1)
        walk = np.cumsum(rng.integers(-1, 2, (count, size, 3)), 1); walk[:, 0] = 0
        p = (c[:, None, :] + walk).reshape(-1, 3)
        p = p[(p[:, 0] >= 0) & (p[:, 0] < 16) & (p[:, 2] >= 0) & (p[:, 2] < 16) & (p[:, 1] >= 0) & (p[:, 1] < 384)]
        cur = b[p[:, 1], p[:, 2], p[:, 0]]
        b[p[:, 1], p[:, 2], p[:, 0]] = np.where(cur == STONE, ore, np.where(cur == DEEPSLATE, dore, cur))
    cls = S["cls"][sl][None]
    b = np.where(depth == 0, S["topb"][sl][None], b)
    b = np.where((depth >= 1) & (depth <= S["subd"][sl][None]), S["subb"][sl][None], b)
    strata = (depth >= 0) & (depth <= 18) & (YS > 55) & (cls == ROCK)
    layered = STRATA[((YS + S["strata"][sl][None]) // 4) % len(STRATA)]
    mix = rng.random(b.shape)  # broken-up beds rather than clean stripes
    layered = np.where(mix < 0.3, STONE, np.where(mix < 0.4, ANDESITE, layered))
    b = np.where(strata, layered, b)
    water, ice = S["water"][sl][None], S["ice"][sl][None]
    b = np.where((YS > top) & (YS <= water), np.where(S["frozen"][sl][None], ICE, WATER), b)
    b = np.where((YS == ice) & (YS > top), ICE, b)
    b = np.where((depth == 0) & S["ledge"][sl][None], SNOWB, b).astype(np.uint16)

    f = feats.get((cx + 64) * 1000 + (cz + 64))
    if f is not None:
        lx, ly, lz = f[:, 0] - cx * 16, f[:, 1] + 64, f[:, 2] - cz * 16
        cur = b[ly, lz, lx]
        ok = SOFT[cur] | (f[:, 4] == 1) & (cur != WATER) & (cur != ICE)
        b[ly[ok], lz[ok], lx[ok]] = f[ok, 3]
    # snow lying on the upper side of every leaf tier
    leaf = IS_LEAF[b]
    open_above = np.zeros_like(leaf); open_above[:-1] = b[1:] == AIR
    cap = leaf & open_above & (rng.random(b.shape) < 0.55)
    b[cap] = SNOWB
    return b


def pack(idx, bits):
    per = 64 // bits
    n_longs = -(-len(idx) // per)
    a = np.zeros(n_longs * per, np.uint64); a[:len(idx)] = idx
    a = a.reshape(n_longs, per)
    out = np.zeros(n_longs, np.uint64)
    for k in range(per):
        out |= a[:, k] << np.uint64(k * bits)
    return out.view(np.int64).tolist()


STATE_TAGS = {}


def state_tag(i):
    if i not in STATE_TAGS:
        name = BLOCKS[i]
        if "[" in name:
            base, props = name[:-1].split("[")
            pr = {k: nbt.string(v) for k, v in (kv.split("=") for kv in props.split(","))}
            STATE_TAGS[i] = nbt.compound(Name=nbt.string(base), Properties=nbt.Tag(nbt.COMPOUND, pr))
        else:
            STATE_TAGS[i] = nbt.compound(Name=nbt.string(name))
    return STATE_TAGS[i]


def block_entities(cx, cz, b):
    """Skulls need a block entity or they don't show."""
    out = []
    for y, z, x in np.argwhere(IS_SKULL[b]):
        out.append(nbt.compound(id=nbt.string("minecraft:skull"), x=nbt.int_(int(cx * 16 + x)), y=nbt.int_(int(y) - 64),
                                z=nbt.int_(int(cz * 16 + z)), keepPacked=nbt.Tag(nbt.BYTE, 0)))
    return out


def chunk_nbt(cx, cz, b, biome_cols):
    sections = []
    bpal = sorted(set(biome_cols.ravel().tolist()))
    bidx = np.searchsorted(bpal, biome_cols.ravel())  # 16 columns, z*4+x
    for s in range(24):
        sec = b[s * 16:(s + 1) * 16].ravel()
        pal, inv = np.unique(sec, return_inverse=True)
        bs = {"palette": nbt.list_(nbt.COMPOUND, [state_tag(int(p)) for p in pal])}
        if len(pal) > 1:
            bs["data"] = nbt.Tag(nbt.LONG_ARRAY, pack(inv, max(4, int(len(pal) - 1).bit_length())))
        bm = {"palette": nbt.list_(nbt.STRING, [nbt.string(BIOMES[p]) for p in bpal])}
        if len(bpal) > 1:
            bm["data"] = nbt.Tag(nbt.LONG_ARRAY, pack(np.tile(bidx, 4), int(len(bpal) - 1).bit_length()))
        sections.append(nbt.compound(Y=nbt.Tag(nbt.BYTE, s - 4), block_states=nbt.Tag(nbt.COMPOUND, bs),
                                     biomes=nbt.Tag(nbt.COMPOUND, bm)))
    root = nbt.compound(
        DataVersion=nbt.int_(DATA_VERSION), xPos=nbt.int_(cx), zPos=nbt.int_(cz), yPos=nbt.int_(-4),
        Status=nbt.string("minecraft:full"), LastUpdate=nbt.Tag(nbt.LONG, 0), InhabitedTime=nbt.Tag(nbt.LONG, 0),
        sections=nbt.list_(nbt.COMPOUND, sections), block_entities=nbt.list_(nbt.COMPOUND, block_entities(cx, cz, b)),
        isLightOn=nbt.Tag(nbt.BYTE, 0), block_ticks=nbt.list_(nbt.COMPOUND, []), fluid_ticks=nbt.list_(nbt.COMPOUND, []),
        PostProcessing=nbt.list_(nbt.LIST, [nbt.list_(nbt.SHORT, []) for _ in range(24)]),
        structures=nbt.compound(References=nbt.compound(), starts=nbt.compound()))
    return nbt.write(root)


def write_world(world, S, feats):
    region_dir = os.path.join(world, "dimensions", "minecraft", "overworld", "region")
    assert os.path.isdir(region_dir), region_dir
    for sub in ("entities", "poi"):
        d = os.path.join(world, "dimensions", "minecraft", "overworld", sub)
        for rx in (-1, 0):
            for rz in (-1, 0):
                p = os.path.join(d, "r.%d.%d.mca" % (rx, rz))
                if os.path.exists(p):
                    os.remove(p)
    for name in BLOCKS:
        if "spruce_leaves" in name:
            IS_LEAF[ID[name]] = True
    SOFT[[AIR] + SNOW[1:]] = True
    for name in BLOCKS:
        if "_skull[" in name:
            IS_SKULL[ID[name]] = True
    t0 = time.time()
    now = int(time.time())
    for rx in (-1, 0):
        for rz in (-1, 0):
            loc = bytearray(4096); stamps = bytearray(4096); body = bytearray()
            for lz in range(32):
                for lx in range(32):
                    cx, cz = rx * 32 + lx, rz * 32 + lz
                    if not (X0 // 16 <= cx < (X0 + N) // 16 and Z0 // 16 <= cz < (Z0 + N) // 16):
                        continue
                    rng = np.random.default_rng((SEED, cx + 100, cz + 100))
                    b = build_chunk(cx, cz, S, feats, rng)
                    bi = S["biome"][cz * 16 - Z0 + 2:cz * 16 - Z0 + 16:4, cx * 16 - X0 + 2:cx * 16 - X0 + 16:4]
                    data = zlib.compress(chunk_nbt(cx, cz, b, bi), 6)
                    blob = struct.pack(">IB", len(data) + 1, 2) + data
                    blob += b"\0" * (-len(blob) % 4096)
                    sector = 2 + len(body) // 4096
                    i = 4 * (lx + lz * 32)
                    loc[i:i + 4] = struct.pack(">I", (sector << 8) | (len(blob) // 4096))
                    stamps[i:i + 4] = struct.pack(">I", now)
                    body += blob
            with open(os.path.join(region_dir, "r.%d.%d.mca" % (rx, rz)), "wb") as fh:
                fh.write(loc + stamps + body)
            print("region %d %d written (%.0fs)" % (rx, rz, time.time() - t0))


# ---------------------------------------------------------------- previews

def write_png(path, rgb):
    h, w, _ = rgb.shape
    raw = b"".join(b"\0" + rgb[y].tobytes() for y in range(h))

    def chunk(t, d):
        return struct.pack(">I", len(d)) + t + d + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0))
                + chunk(b"IDAT", zlib.compress(raw, 6)) + chunk(b"IEND", b""))


def colours(S, feats):
    col = np.zeros((N, N, 3))
    c = {SOIL: (236, 240, 246), SCREE: (190, 192, 198), ROCK: (118, 118, 122), SNOWF: (246, 248, 252),
         GLACIER: (170, 205, 235), SHORE: (225, 225, 220), LAKEBED: (40, 70, 120), CREEKBED: (150, 190, 225)}
    for k, v in c.items():
        col[S["cls"] == k] = v
    rock = S["cls"] == ROCK
    band = STRATA[((S["top"] + S["strata"]) // 4) % len(STRATA)]
    col[rock & ((band == DEEPSLATE) | (band == CDEEP))] = (78, 78, 84)
    col[rock & (band == TUFF)] = (108, 109, 102)
    col[rock & (band == ANDESITE)] = (128, 128, 128)
    col[S["ledge"]] = (240, 242, 248)
    col[(S["cls"] == SCREE) & (S["topb"] != SNOWB)] = (140, 140, 145)
    col[(S["cls"] == SCREE) & (S["topb"] == SNOWB)] = (240, 242, 248)
    col[S["lake"] & (S["ice"] == LAKE)] = (175, 205, 230)
    hgt = np.maximum(S["top"].astype(float), np.where(S["water"] > -999, S["water"], -999))
    tree = np.zeros((N, N), bool)
    for f in feats.values():
        lv = IS_LEAF[f[:, 3]] | (f[:, 3] == LOG)
        x, z, y = f[lv, 0] - X0, f[lv, 2] - Z0, f[lv, 1]
        tree[z, x] = True
        np.maximum.at(hgt, (z, x), y.astype(float))
    col[tree] = (38, 66, 50)
    for f in feats.values():
        built = (f[:, 4] == 1) & (f[:, 3] != AIR) & (f[:, 1] > S["top"][f[:, 2] - Z0, f[:, 0] - X0])
        x, z, y = f[built, 0] - X0, f[built, 2] - Z0, f[built, 1]
        col[z, x] = (150, 195, 235)
        np.maximum.at(hgt, (z, x), y.astype(float))
    col[tree & (np.random.default_rng(1).random((N, N)) < 0.55)] = (225, 232, 238)  # snow on the tiers
    # light from the north-west
    gz, gx = np.gradient(hgt)
    shade = np.clip(1.0 + (-gx * 0.6 - gz * 0.6) * 0.35, 0.45, 1.25)
    return col * shade[..., None], hgt


def topdown(path, col):
    write_png(path, np.clip(col, 0, 255).astype(np.uint8))


def view(path, col, hgt, cam, yaw_deg, cam_up=20, pitch=0.0, fov_deg=75, w=960, h=540, far=1400):
    cx, cz = cam
    ci, cj = int(cx - X0), int(cz - Z0)
    ch = hgt[cj, ci] + cam_up
    yaw = math.radians(yaw_deg); fov = math.radians(fov_deg)
    focal = (w / 2) / math.tan(fov / 2)
    horizon = h / 2 + pitch * focal
    a = yaw + np.linspace(-fov / 2, fov / 2, w)
    corr = np.cos(a - yaw)
    sky_top, sky_bot = np.array([120, 150, 190.0]), np.array([205, 215, 228.0])
    rows = np.arange(h)[:, None]
    img = sky_top + (sky_bot - sky_top) * np.clip(rows / horizon, 0, 1)[..., None] if horizon > 0 else np.tile(sky_bot, (h, 1))
    img = np.broadcast_to(img, (h, 1, 3)).repeat(w, 1).copy()
    ybuf = np.full(w, h, np.int64)
    d = 1.0
    fog = np.array([205, 215, 228.0])
    while d < far:
        px = cx + np.cos(a) * d; pz = cz + np.sin(a) * d
        ii = np.clip((px - X0).astype(int), 0, N - 1); jj = np.clip((pz - Z0).astype(int), 0, N - 1)
        inside = (px >= X0) & (px < X0 + N) & (pz >= Z0) & (pz < Z0 + N)
        hh = np.where(inside, hgt[jj, ii], PLAIN)
        cc = np.where(inside[:, None], col[jj, ii], (236, 240, 246))
        k = min(1.0, (d / far) ** 1.4 * 0.9)
        cc = cc * (1 - k) + fog * k
        sy = (horizon - (hh - ch) / (d * corr) * focal).astype(np.int64)
        sy = np.clip(sy, 0, h)
        draw = sy < ybuf
        if draw.any():
            m = (rows >= sy[None, :]) & (rows < ybuf[None, :]) & draw[None, :]
            img[m] = np.broadcast_to(cc[None, :, :], (h, w, 3))[m]
            ybuf = np.where(draw, sy, ybuf)
        d += 0.5 + d * 0.006
    write_png(path, np.clip(img, 0, 255).astype(np.uint8))


def main():
    mode, out = sys.argv[1], sys.argv[2]
    T = terrain()
    S = surface(T)
    feats = features(T, S)
    for name in BLOCKS:
        if "spruce_leaves" in name:
            IS_LEAF[ID[name]] = True
    top = S["top"]
    print("heights: valley %d, highest %d, lake columns %d" % (top[VILLAGE[1] - Z0, VILLAGE[0] - X0], top.max(), S["lake"].sum()))
    if mode == "preview":
        os.makedirs(out, exist_ok=True)
        col, hgt = colours(S, feats)
        topdown(os.path.join(out, "map.png"), col)
        view(os.path.join(out, "north.png"), col, hgt, (0, 15), -90, far=500)
        view(os.path.join(out, "south.png"), col, hgt, (0, -20), 90, cam_up=20, far=500)
        view(os.path.join(out, "aerial.png"), col, hgt, (0, 150), -90, cam_up=80, pitch=-0.3, far=500)
        view(os.path.join(out, "east.png"), col, hgt, (-40, -20), 0, cam_up=12, far=500)
        view(os.path.join(out, "close.png"), col, hgt, (-30, -40), -60, cam_up=25, far=500)
        view(os.path.join(out, "pass.png"), col, hgt, (0, -30), -90, cam_up=30, far=500)
        view(os.path.join(out, "northbasin.png"), col, hgt, (2, -95), -90, cam_up=20, pitch=0.25, far=500)
        view(os.path.join(out, "castle.png"), col, hgt, (-45, -115), -62, cam_up=45, pitch=0.05, far=500)
    else:
        write_world(out, S, feats)
        print("spawn: %d %d %d" % (VILLAGE[0], top[VILLAGE[1] - Z0, VILLAGE[0] - X0] + 1, VILLAGE[1]))


if __name__ == "__main__":
    main()
