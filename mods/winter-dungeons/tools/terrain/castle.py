"""Krampus's castle in Snowy Valley's north basin, built block by block onto terraces cut into the back wall.

An original design. Its layout follows the user's reference of a castle growing out of the rock in tiers.
Bottom: a great fanged gate in the cliff at the basin floor, with a portcullis and two glowing eyes above it,
between two crenellated towers; a stair tunnel through the rock comes up in the courtyard. Courtyard
(terrace 1): a parapet with skulls on stakes along the cliff edge, a blind arcade against the next terrace, a
tall gate building with stairs inside, spired towers to the west and a square bastion to the east. Terrace 2:
a four-storey palace with dormers and chains hanging from its eaves, and a great round tower with
machicolations, a soul-fire brazier and a spired drum. Terrace 3, cut into the mountain: the keep, crowned
with spikes and two great curved horns, between two gabled halls.

It is Krampus's lair, so it is dark and menacing. The walls are deepslate and blackstone, cracked, with
weeping crying obsidian; ice only as the odd streak on the spires. Roofs are steep slate with spiked crests, spires
are black and thorned with streaks of ice, the windows glow blood red, and soul lanterns and soul fire burn
blue. Upside-down stairs make the corbels and arch corners, snow lies on the tops, and glass icicles hang
under the eaves. Hidden light blocks light the inside. Only packed and blue ice are used: plain ice melts.

build() returns {(x, y, z): (block state, force)}. force=False only fills air (foundations, icicles).
TERRACES is also what generate.py cuts into the terrain.
"""
import math

CX = 2
T1 = dict(x0=-34, x1=38, zf=-163, zb=-180, y=107)  # top block y; you walk at y + 1
T2 = dict(x0=-27, x1=33, zf=-180, zb=-197, y=114)
T3 = dict(x0=-19, x1=23, zf=-197, zb=-212, y=123)
TERRACES = [T1, T2, T3]
FLOOR_Y = 77  # basin floor (top block)

DBRICK, CRACKED, DTILES, PBB, COBDEEP, BLACKSTONE = (
    "minecraft:deepslate_bricks", "minecraft:cracked_deepslate_bricks", "minecraft:deepslate_tiles",
    "minecraft:polished_blackstone_bricks", "minecraft:cobbled_deepslate", "minecraft:blackstone")
CRYING = "minecraft:crying_obsidian"
TRIM = "minecraft:polished_deepslate"
FRAME = "minecraft:polished_blackstone"
CHISELED = "minecraft:chiseled_polished_blackstone"
SNOW = "minecraft:snow_block"
BRICK = "minecraft:deepslate_bricks"
PLANKS = "minecraft:dark_oak_planks"
PANE = "minecraft:red_stained_glass_pane"
DARK_PANE = "minecraft:black_stained_glass_pane"
PACKED = "minecraft:packed_ice"  # packed and blue ice never melt, even next to lanterns
BLUE = "minecraft:blue_ice"
ICICLE = "minecraft:white_stained_glass_pane[east=false,north=false,south=false,waterlogged=false,west=false]"
LIGHT = "minecraft:light[level=15,waterlogged=false]"
HANG = "minecraft:soul_lantern[hanging=true,waterlogged=false]"
STAND = "minecraft:soul_lantern[hanging=false,waterlogged=false]"
POST = "minecraft:polished_blackstone_wall[east=none,north=none,south=none,up=true,waterlogged=false,west=none]"
TIP = "minecraft:pointed_dripstone[thickness=tip,vertical_direction=up,waterlogged=false]"  # only on full blocks
NEEDLE = "minecraft:iron_bars[east=false,north=false,south=false,waterlogged=false,west=false]"
CHAIN = "minecraft:chain[axis=y,waterlogged=false]"
SKULL = "minecraft:skeleton_skull[powered=false,rotation=%d]"
WSKULL = "minecraft:wither_skeleton_skull[powered=false,rotation=%d]"
SOUL_SOIL, SOUL_FIRE = "minecraft:soul_soil", "minecraft:soul_fire"
MAGMA = "minecraft:magma_block"
BARS = "minecraft:iron_bars[east=true,north=false,south=false,waterlogged=false,west=true]"
AIR = "minecraft:air"
NOT_SOLID = {AIR, LIGHT, HANG, STAND, TIP, CHAIN, SOUL_FIRE}


def fang(n):
    """Hanging dripstone fang of length n, top first."""
    order = ["tip"] if n == 1 else ["frustum", "tip"] if n == 2 else ["base"] + ["middle"] * (n - 3) + ["frustum", "tip"]
    return ["minecraft:pointed_dripstone[thickness=%s,vertical_direction=down,waterlogged=false]" % t for t in order]


def stairs(kind, facing, top=False):
    return "minecraft:%s_stairs[facing=%s,half=%s,shape=straight,waterlogged=false]" % (kind, facing, "top" if top else "bottom")


def toward(dx, dz):
    """Facing that points from offset (dx, dz) back toward the centre."""
    if abs(dx) >= abs(dz):
        return "west" if dx > 0 else "east"
    return "north" if dz > 0 else "south"


def noise(x, y, z):
    n = (x * 73856093) ^ (y * 19349663) ^ (z * 83492791)
    n = (n ^ (n >> 13)) * 1274126177
    return ((n ^ (n >> 16)) & 0xFFFF) / 65535.0


def stone(x, y, z):
    """Dark, old, cracked stonework with the odd block of ice, and crying obsidian weeping here and there."""
    r = noise(x, y, z)
    return (DBRICK if r < 0.30 else CRACKED if r < 0.44 else DTILES if r < 0.57 else PBB if r < 0.73
            else COBDEEP if r < 0.85 else BLACKSTONE if r < 0.98 else CRYING)


def ice(x, y, z, k):
    """Spire stone: black slate with bands, streaks of ice and some snow."""
    r = noise(x, y, z)
    return SNOW if r < 0.08 else BLUE if r < 0.11 else TRIM if k % 4 == 0 else DTILES if r < 0.65 else BLACKSTONE


class Castle:
    def __init__(self):
        self.b = {}

    def put(self, x, y, z, s, force=True):
        if force or (x, y, z) not in self.b:
            self.b[(x, y, z)] = (s, force)

    def wall(self, x, y, z):
        self.put(x, y, z, stone(x, y, z))

    def foundation(self, cells, y_top, depth=45):
        for x, z in cells:
            for y in range(y_top - depth, y_top + 1):
                self.put(x, y, z, stone(x, y, z) if noise(z, y, x) > 0.25 else "minecraft:stone", force=False)

    # ------------------------------------------------------------ roofs

    def cone(self, cx, cz, r0, y0, height, finial=True):
        R = int(r0) + 2
        for k in range(height):
            r = r0 * (1 - k / height)
            for dx in range(-R, R + 1):
                for dz in range(-R, R + 1):
                    d = math.hypot(dx, dz)
                    if d <= r + 0.3:
                        x, y, z = cx + dx, y0 + k, cz + dz
                        self.put(x, y, z, ice(x, y, z, k))
            if k % 4 == 2 and r > 1.2:  # thorns
                for a in range(0, 360, 90):
                    t = math.radians(a + 45 * (k // 4 % 2))
                    self.put(cx + int(round(math.cos(t) * (r + 1))), y0 + k, cz + int(round(math.sin(t) * (r + 1))), POST)
        if finial:
            for i in range(2):
                self.put(cx, y0 + height + i, cz, POST)
            for i in range(2, 5):
                self.put(cx, y0 + height + i, cz, NEEDLE)

    def pyramid(self, x0, x1, z0, z1, y0, slope=1):
        """Hipped roof over a rectangle, stairs on every face. Returns the y above its top."""
        k = 0
        while x0 + k <= x1 - k and z0 + k <= z1 - k:
            for i in range(slope):
                y = y0 + k * slope + i
                for x in range(x0 + k, x1 - k + 1):
                    for z in range(z0 + k, z1 - k + 1):
                        self.put(x, y, z, ice(x, y, z, k))
            k += 1
        return y0 + k * slope

    def gable(self, x0, x1, z0, z1, y0, ridge_x):
        """Gabled roof with one block of overhang; ridge along x if ridge_x, else along z."""
        a0, a1 = (z0, z1) if ridge_x else (x0, x1)   # across the ridge
        b0, b1 = (x0, x1) if ridge_x else (z0, z1)   # along the ridge
        k = 0
        while a0 - 1 + k <= a1 + 1 - k:
            y = y0 + k
            lo, hi = a0 - 1 + k, a1 + 1 - k
            for bb in range(b0 - 1, b1 + 2):
                for aa in range(lo, hi + 1):
                    x, z = (bb, aa) if ridge_x else (aa, bb)
                    if lo == hi:  # ridge capped with ice
                        self.put(x, y, z, SNOW if noise(x, y, z) < 0.3 else DTILES)
                        if (x + z) % 3 == 0:  # a crest of spikes along the ridge
                            self.put(x, y + 1, z, TIP)
                    elif aa in (lo, hi):  # the two slopes, each rising toward the ridge
                        f = ("south" if aa == lo else "north") if ridge_x else ("east" if aa == lo else "west")
                        self.put(x, y, z, SNOW if noise(x, y, z) < 0.15 else stairs("deepslate_tile", f))
                    elif bb in (b0, b1):
                        self.wall(x, y, z)  # gable ends
                    elif b0 < bb < b1:
                        self.put(x, y, z, AIR)
            k += 1
        return y0 + k - 1

    def horn(self, bx, by, bz, side):
        """A great curved horn: up and outward, the tip curling forward, ringed, with a dark tip."""
        n = 120
        for i in range(n + 1):
            t = i / n
            x = bx + side * (11 * t + 4 * t * t)
            y = by + 31 * math.sin(t * math.pi * 0.55)
            z = bz - 2 * t + 9 * t ** 3
            r = 3.4 * (1 - t) ** 0.9 + 0.45
            R = int(r) + 1
            for dx in range(-R, R + 1):
                for dy in range(-R, R + 1):
                    for dz in range(-R, R + 1):
                        if dx * dx + dy * dy + dz * dz <= r * r:
                            p = (int(round(x)) + dx, int(round(y)) + dy, int(round(z)) + dz)
                            s = (BLACKSTONE if noise(*p) < 0.7 else SNOW) if t > 0.9 else (TRIM if int(t * 26) % 2 else DTILES if noise(*p) < 0.6 else BLACKSTONE)
                            self.put(*p, s)

    def pinnacle(self, x, z, y, h=4):
        for k in range(h):
            self.put(x, y + k, z, TRIM)
        self.put(x, y + h, z, TIP)

    # ------------------------------------------------------------ openings

    def window(self, x, z, y, tall=3):
        pane = PANE if noise(x, y, z) < 0.7 else DARK_PANE  # most windows glow red
        for k in range(tall):
            self.put(x, y + k, z, pane)
        self.put(x, y + tall, z, FRAME)
        self.put(x, y - 1, z, TRIM)

    def arch(self, cx, z, y0, width, height, depth, rings=1, fangs=True):
        """Round-headed opening in a wall running along x, face at z, cut `depth` blocks toward -z."""
        R = width / 2
        spring = height - R
        for u in range(-int(R) - rings - 1, int(R) + rings + 2):
            for v in range(0, height + rings + 2):
                d = math.hypot(u, max(0.0, v - spring))
                inside = abs(u) <= R - 0.5 and (v < spring or d <= R - 0.2)
                ring = not inside and d <= R + rings + 0.3 and (v >= spring or abs(u) <= R + rings)
                for t in range(depth):
                    if inside:
                        self.put(cx + u, y0 + v, z - t, AIR)
                    elif ring and t == 0:
                        self.put(cx + u, y0 + v, z, CHISELED if u == 0 else TRIM if d > R + rings - 0.7 else FRAME)
        if fangs:  # dripstone teeth hanging from the arch
            for u in range(-int(R - 0.5), int(R - 0.5) + 1):
                v = max(v for v in range(height + 1) if abs(u) <= R - 0.5 and (v < spring or math.hypot(u, max(0.0, v - spring)) <= R - 0.2))
                n = 1 + int(noise(cx + u, y0, z) * (3 if abs(u) < R - 1.5 else 2))
                for i, st in enumerate(fang(n)):
                    self.put(cx + u, y0 + v - i, z, st)

    def door(self, x, z, y0, axis, width=3, height=5):
        """Round-headed door through a wall at (x, z); axis 'x' if the wall runs along x."""
        half = width // 2
        for u in range(-half - 1, half + 2):
            for v in range(height + 1):
                xx, zz = (x + u, z) if axis == "x" else (x, z + u)
                inside = abs(u) <= half and (v < height - 1 or (v == height - 1 and abs(u) < half))
                if inside:
                    self.put(xx, y0 + v, zz, AIR)
                elif abs(u) <= half + 1:
                    self.put(xx, y0 + v, zz, CHISELED if v == height and u == 0 else FRAME)

    # ------------------------------------------------------------ buildings

    def round_tower(self, cx, cz, r, y0, top, roof="cone", door=None, base=None):
        base = y0 if base is None else base
        R = int(r) + 3
        cells = [(cx + dx, cz + dz) for dx in range(-R, R + 1) for dz in range(-R, R + 1) if math.hypot(dx, dz) <= r + 0.6]
        self.foundation(cells, base - 1)
        for dx in range(-R, R + 1):
            for dz in range(-R, R + 1):
                d = math.hypot(dx, dz)
                x, z = cx + dx, cz + dz
                if d <= r + 0.5:
                    for y in range(base, top + 1):
                        if d > r - 0.5:
                            band = (y - y0) % 8 == 0 or y == top
                            self.put(x, y, z, TRIM if band else stone(x, y, z))
                        else:
                            fl = (y - y0) % 8 == 0 and y0 < y < top - 1
                            self.put(x, y, z, PLANKS if fl else AIR)
                    self.put(x, base - 1, z, PLANKS if d <= r - 0.5 else TRIM)
        for y in range(y0 + 4, top - 1, 8):
            self.put(cx, y, cz, LIGHT)
        n = max(4, int(round(r * 1.6)))
        for y in range(base + 2, top - 3, 8):
            for k in range(n):
                a = 2 * math.pi * (k + (0.5 if (y // 8) % 2 else 0)) / n
                x, z = cx + int(round(math.cos(a) * r)), cz + int(round(math.sin(a) * r))
                for yy in range(y, y + 3):
                    self.put(x, yy, z, PANE)
                self.put(x, y + 3, z, FRAME)
        if door:
            ddx, ddz = door
            for w in (-1, 0, 1):
                for yy in range(y0, y0 + (4 if w else 5)):
                    x = cx + ddx * int(round(r)) + (w if ddz else 0)
                    z = cz + ddz * int(round(r)) + (w if ddx else 0)
                    self.put(x, yy, z, AIR)
                    self.put(x - ddx, yy, z - ddz, AIR)
        if roof == "cone":
            for dx in range(-R, R + 1):
                for dz in range(-R, R + 1):
                    if r + 0.5 < math.hypot(dx, dz) <= r + 1.5:  # corbelled eave
                        self.put(cx + dx, top, cz + dz, stairs("polished_deepslate", toward(dx, dz), top=True))
            self.cone(cx, cz, r + 1.3, top + 1, int(r * 4 + 7))
        else:
            self.battlements(cx, cz, r, top, R)
        return top

    def battlements(self, cx, cz, r, top, R):
        """Machicolations (upside-down stair corbels), parapet and merlons round a tower top."""
        n = int(r * 4 + 8)
        for dx in range(-R, R + 1):
            for dz in range(-R, R + 1):
                d = math.hypot(dx, dz)
                x, z = cx + dx, cz + dz
                if r + 0.5 < d <= r + 1.5:
                    self.put(x, top - 1, z, stairs("polished_deepslate", toward(dx, dz), top=True))
                    self.put(x, top, z, TRIM)
                    self.put(x, top + 1, z, stone(x, top + 1, z))
                    if int(math.floor((math.atan2(dz, dx) + math.pi) / (2 * math.pi) * n)) % 2 == 0:
                        self.put(x, top + 2, z, SNOW if noise(x, top, z) < 0.45 else stone(x, top + 2, z))
                elif d <= r + 0.5:
                    self.put(x, top, z, TRIM if d > r - 0.5 else PLANKS)
                    if d <= r - 0.5:
                        self.put(x, top + 1, z, AIR); self.put(x, top + 2, z, AIR)
        self.put(cx + int(r) - 1, top + 1, cz, STAND)
        if r >= 3:  # a brazier of blue soul fire
            self.put(cx, top, cz, SOUL_SOIL); self.put(cx, top + 1, cz, SOUL_FIRE)
        for a in (45, 135, 225, 315):
            t = math.radians(a)
            x, z = cx + int(round(math.cos(t) * (r + 1))), cz + int(round(math.sin(t) * (r + 1)))
            self.put(x, top + 2, z, POST); self.put(x, top + 3, z, SKULL % int(noise(x, top, z) * 16))

    def building(self, x0, x1, z0, z1, y0, H, roof="gable_x", storey=6, pinnacles=True, dormers=0):
        """Walls x0..x1 by z0..z1 (z0 north), floors every storey, windows on all sides, roof on top."""
        self.foundation([(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)], y0 - 1)
        top = y0 + H - 1
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                wall = x in (x0, x1) or z in (z0, z1)
                corner = x in (x0, x1) and z in (z0, z1)
                self.put(x, y0 - 1, z, TRIM if wall else PLANKS)
                for y in range(y0, top + 1):
                    if wall:
                        band = (y - y0) % storey == 0 or y == top
                        quoin = corner and (y // 2) % 2
                        self.put(x, y, z, FRAME if quoin else TRIM if band or corner else stone(x, y, z))
                    else:
                        fl = (y - y0) % storey == 0 and y0 < y < top
                        self.put(x, y, z, PLANKS if fl else AIR)
        for y in range(y0 + 3, top, storey):
            self.put((x0 + x1) // 2, y, (z0 + z1) // 2, LIGHT)
        for y in range(y0 + 2, top - 2, storey):
            for x in range(x0 + 2, x1 - 1, 3):
                self.window(x, z0, y); self.window(x, z1, y)
            for z in range(z0 + 2, z1 - 1, 3):
                self.window(x0, z, y); self.window(x1, z, y)
        for x in range(x0 - 1, x1 + 2):  # cornice
            for z in range(z0 - 1, z1 + 2):
                if x in (x0 - 1, x1 + 1) or z in (z0 - 1, z1 + 1):
                    dx = -1 if x == x0 - 1 else 1 if x == x1 + 1 else 0
                    dz = -1 if z == z0 - 1 else 1 if z == z1 + 1 else 0
                    self.put(x, top, z, stairs("polished_deepslate", toward(dx, dz), top=True))
        if roof == "gable_x":
            self.gable(x0, x1, z0, z1, top + 1, True)
        elif roof == "gable_z":
            self.gable(x0, x1, z0, z1, top + 1, False)
        elif roof == "hip":
            self.pyramid(x0 - 1, x1 + 1, z0 - 1, z1 + 1, top + 1)
        else:  # flat, with battlements
            for x in range(x0, x1 + 1):
                for z in range(z0, z1 + 1):
                    if x in (x0, x1) or z in (z0, z1):
                        self.put(x, top + 1, z, stone(x, top + 1, z))
                        if (x + z) % 2 == 0:
                            self.put(x, top + 2, z, SNOW if noise(x, top, z) < 0.4 else stone(x, top + 2, z))
        if pinnacles:
            for x, z in ((x0, z0), (x0, z1), (x1, z0), (x1, z1)):
                self.pinnacle(x, z, top + 1, 5)
        for i in range(dormers):  # small gables standing on the south wall
            dx = x0 + (i + 1) * (x1 - x0) // (dormers + 1)
            for u in range(-2, 3):
                for v in range(0, 4 - abs(u)):
                    self.wall(dx + u, top + 1 + v, z1)
                self.put(dx + u, top + 4 - abs(u), z1, stairs("deepslate_tile", "east" if u < 0 else "west") if u else SNOW)
            self.put(dx, top + 1, z1, PANE); self.put(dx, top + 2, z1, PANE)
        return top

    def arcade(self, x0, x1, z, y0, H, depth=3):
        """Wall along x with a row of round-arched niches on its south face (z) and battlements on top."""
        self.foundation([(x, z - t) for x in range(x0, x1 + 1) for t in range(depth)], y0 - 1)
        for x in range(x0, x1 + 1):
            for t in range(depth):
                for y in range(y0, y0 + H):
                    self.put(x, y, z - t, TRIM if y == y0 + H - 1 else stone(x, y, z - t))
            self.put(x, y0 + H, z, stone(x, y0 + H, z))
            if (x - x0) % 2 == 0:
                self.put(x, y0 + H + 1, z, SNOW if noise(x, y0, z) < 0.4 else stone(x, y0 + H + 1, z))
        for x in range(x0 + 1, x1 - 2, 4):
            ax = x + 1
            for y in range(y0, y0 + H - 2):
                self.put(x - 1, y, z + 1, CHISELED if y == y0 + H - 3 else "minecraft:polished_basalt[axis=y]")  # pilasters
            for v in range(H - 4):
                for u in (-1, 0, 1):
                    if v == H - 5 and u:
                        s = stairs("polished_blackstone", "west" if u < 0 else "east", top=True)
                    else:
                        s = AIR
                    self.put(ax + u, y0 + v, z, s); self.put(ax + u, y0 + v, z - 1, s)
            self.put(ax, y0 + H - 4, z, CHISELED)
            self.put(ax, y0 + H - 6, z - 1, HANG)
        self.put(x1, y0 + H + 1, z, STAND)

    def parapet(self, x0, x1, z, y0):
        for x in range(x0, x1 + 1):
            self.put(x, y0, z, TRIM)
            if x % 2 == 0:
                self.put(x, y0 + 1, z, SNOW if noise(x, y0, z) < 0.5 else stone(x, y0 + 1, z))
            if x % 8 == 0:
                self.put(x, y0 + 1, z, TRIM); self.put(x, y0 + 2, z, STAND)
            elif x % 8 == 4:  # skulls on stakes, looking out over the basin
                self.put(x, y0 + 1, z, POST); self.put(x, y0 + 2, z, POST)
                self.put(x, y0 + 3, z, (WSKULL if noise(x, 0, z) < 0.4 else SKULL) % 0)

    def rock(self, cx, cz, y0, r):
        for dx in range(-r - 1, r + 2):
            for dz in range(-r - 1, r + 2):
                for dy in range(0, r + 1):
                    if (dx * dx + dz * dz) / (r * r) + (dy * dy) / (r * r * 0.6) <= 0.85 + 0.3 * noise(dx, dy, dz):
                        exposed = (dx * dx + dz * dz) / (r * r) + ((dy + 1) ** 2) / (r * r * 0.6) > 0.85
                        self.put(cx + dx, y0 + dy, cz + dz,
                                 SNOW if exposed else "minecraft:stone" if noise(dz, dy, dx) < 0.6 else "minecraft:andesite")

    # ------------------------------------------------------------ finishing

    def finish(self):
        b = self.b

        def solid(p):
            v = b.get(p)
            return v is not None and v[0] not in NOT_SOLID

        for (x, y, z), (s, f) in list(b.items()):
            if s in (PANE, DARK_PANE):
                conn = [str(solid(p)).lower() for p in ((x + 1, y, z), (x, y, z - 1), (x, y, z + 1), (x - 1, y, z))]
                b[(x, y, z)] = (s + "[east=%s,north=%s,south=%s,waterlogged=false,west=%s]" % tuple(conn), f)
        for (x, y, z), (s, f) in list(b.items()):
            eave = f and y > FLOOR_Y + 8 and ("half=top" in s or (s == SNOW and y > 125))
            if eave and (x, y - 1, z) not in b and (x, y - 2, z) not in b and noise(x, z, y) < 0.3:
                for k in range(1, 2 + int(noise(z, x, y) * 3)):
                    if (x, y - k, z) in b:
                        break
                    b[(x, y - k, z)] = (ICICLE, False)
        return b


def build():
    c = Castle()
    y1, y2, y3 = T1["y"] + 1, T2["y"] + 1, T3["y"] + 1
    g = FLOOR_Y + 1

    # ---- the great gate at the foot of the cliff, its towers, and the stair tunnel up through the rock
    fz = -156
    for x in range(CX - 11, CX + 12):
        for t in range(3):
            for y in range(g, g + 20):
                c.put(x, y, fz - t, TRIM if y in (g, g + 19) else stone(x, y, fz - t))
        if x % 2 == 0:
            c.put(x, g + 20, fz, SNOW if noise(x, 0, fz) < 0.5 else stone(x, g + 20, fz))
        c.put(x, g + 18, fz + 1, stairs("polished_deepslate", "north", top=True))
    c.arch(CX, fz, g, 7, 11, 3, rings=2)
    for x in range(CX - 3, CX + 4):  # half-lowered portcullis
        for y in range(g + 6, g + 11):
            if c.b.get((x, y, fz - 1), (None,))[0] == AIR:
                c.put(x, y, fz - 1, BARS)
    for sx in (-1, 1):  # two glowing eyes over the gate, and a scowl
        for x in (CX + sx * 3, CX + sx * 4):
            for y in (g + 14, g + 15):
                c.put(x, y, fz, MAGMA)
        c.put(CX + sx * 5, g + 16, fz + 1, stairs("polished_blackstone", "north", top=True))
        c.put(CX + sx * 4, g + 16, fz + 1, stairs("polished_blackstone", "north", top=True))
        c.put(CX + sx * 3, g + 17, fz + 1, stairs("polished_blackstone", "north", top=True))
        c.put(CX + sx * 2, g + 17, fz + 1, stairs("polished_blackstone", "north", top=True))
    c.put(CX, g + 9, fz - 2, HANG)
    for sx in (-1, 1):
        c.round_tower(CX + sx * 14, fz - 2, 3.5, g, y1 + 4, roof="battlements")
    tx = list(range(CX - 2, CX + 3))
    for k in range(13):  # flight north from the gate
        z, y = fz - 3 - k, g + k
        for x in tx:
            c.put(x, y, z, stairs("deepslate_brick", "north"))
            for yy in range(y - 3, y):
                c.put(x, yy, z, BRICK)
            for yy in range(y + 1, y + 6):
                c.put(x, yy, z, AIR)
            c.put(x, y + 6, z, BRICK)
        for x in (tx[0] - 1, tx[-1] + 1):
            for yy in range(y - 1, y + 7):
                c.put(x, yy, z, BRICK)
        if k % 4 == 2:
            c.put(CX, y + 5, z, HANG)
    ly = g + 12  # landing, then a flight west that comes up through the courtyard floor
    lz = list(range(fz - 20, fz - 15))
    for x in range(CX - 8, CX + 3):
        for z in lz:
            c.put(x, ly, z, BRICK)
            for yy in range(ly + 1, ly + 7):
                c.put(x, yy, z, AIR)
            c.put(x, ly + 7, z, BRICK)
        for z in (lz[0] - 1, lz[-1] + 1):
            for yy in range(ly, ly + 8):
                if not (x in tx and z == lz[-1] + 1 and yy < ly + 7):
                    c.put(x, yy, z, BRICK)
    c.put(CX - 3, ly + 6, lz[2], HANG)
    for k in range(y1 - ly - 1):
        x, y = CX - 9 - k, ly + 1 + k
        for z in lz:
            c.put(x, y, z, stairs("deepslate_brick", "west"))
            for yy in range(y - 3, y):
                c.put(x, yy, z, BRICK)
            for yy in range(y + 1, y + 6):
                c.put(x, yy, z, AIR)
            if y + 6 < y1 - 1:
                c.put(x, y + 6, z, BRICK)
        for z in (lz[0] - 1, lz[-1] + 1):
            for yy in range(y - 1, min(y + 7, y1)):
                c.put(x, yy, z, BRICK)
            if y + 6 >= y1 - 1:  # the opening in the courtyard gets a low wall with lanterns
                c.put(x, y1, z, TRIM)
                if k % 3 == 0:
                    c.put(x, y1 + 1, z, STAND)
        if k % 4 == 1:
            c.put(x, y + 5, lz[2], HANG)

    # ---- courtyard (terrace 1)
    c.parapet(T1["x0"] + 1, T1["x1"] - 1, T1["zf"] - 1, y1)
    c.rock(CX + 12, -171, y1 - 1, 3)
    c.arcade(CX - 14, CX + 22, T2["zf"] + 1, y1, 14)  # blind arcade against terrace 2
    # gate building with a tall arch and stairs inside up to terrace 2
    gx0, gx1, gz0, gz1 = T1["x0"] + 8, T1["x0"] + 20, T2["zf"] - 11, T2["zf"]
    c.building(gx0, gx1, gz0, gz1, y1, 30, roof="gable_z", storey=10)
    gcx = (gx0 + gx1) // 2
    for x in range(gx0 + 1, gx1):  # upper floor at terrace 2 level behind the stairs
        for z in range(gz0 + 1, gz1 - (y2 - y1)):
            for yy in range(y1, y2 - 1):
                c.put(x, yy, z, FRAME)
            c.put(x, y2 - 1, z, PLANKS)
    c.arch(gcx, gz1, y1, 5, 10, 1, rings=1)
    for k in range(y2 - y1):
        for x in range(gcx - 2, gcx + 3):
            c.put(x, y1 + k, gz1 - 1 - k, stairs("deepslate_brick", "north"))
            for yy in range(y1 - 1, y1 + k):
                c.put(x, yy, gz1 - 1 - k, FRAME)
    c.put(gcx, y1 + 8, gz1 - 1, HANG)
    c.door(gx1, gz0 + 2, y2, "z")  # out onto terrace 2, toward the palace
    c.round_tower(T1["x0"] + 4, -175, 3.5, y1, y1 + 26, door=(1, 0))  # west towers with cone roofs
    c.round_tower(T1["x0"] + 5, -167, 2.6, y1, y1 + 15, door=(1, 0))
    bx0, bx1 = T1["x1"] - 9, T1["x1"] - 2  # east bastion with a turret
    c.building(bx0, bx1, -177, -168, y1, 20, roof="flat", storey=7, pinnacles=False)
    c.door(bx0, -172, y1, "z")
    c.round_tower(bx1, -168, 2.2, y1 + 20, y1 + 27, base=y1 + 20)
    c.round_tower(bx1 - 1, -164, 2.4, y1, y1 + 12, roof="battlements", door=(-1, 0))

    # ---- terrace 2: palace and the great round tower
    px0, px1, pz0, pz1 = CX - 13, CX + 16, T2["zb"] + 3, T2["zf"] - 5
    c.building(px0, px1, pz0, pz1, y2, 26, roof="gable_x", storey=6, dormers=3)
    c.door(px0, gz0 + 2, y2, "z")
    c.door((px0 + px1) // 2, pz1, y2, "x", width=3, height=6)
    for x in range(px0 + 3, px1 - 1, 6):  # chains with soul lanterns hanging from the eaves
        for y in range(y2 + 18, y2 + 25):
            c.put(x, y, pz1 + 1, CHAIN)
        c.put(x, y2 + 17, pz1 + 1, HANG)
    rtx, rtz, rtop = CX + 25, (T2["zf"] + T2["zb"]) // 2 - 1, y2 + 45
    c.round_tower(rtx, rtz, 5, y2, rtop, roof="battlements", door=(-1, 0))
    c.round_tower(rtx, rtz, 3, rtop + 1, rtop + 8, base=rtop + 1)  # lantern drum and cone
    c.round_tower(T2["x0"] + 3, T2["zb"] + 2, 3, y2, y2 + 30, door=(1, 0))

    # ---- terrace 3, cut into the mountain: the keep and its two halls
    kx0, kx1, kz0, kz1 = CX - 6, CX + 6, T3["zb"] + 3, T3["zf"] - 2
    ktop = c.building(kx0, kx1, kz0, kz1, y3, 50, roof="flat", storey=8, pinnacles=False)
    for x, z in ((kx0, kz0), (kx0, kz1), (kx1, kz0), (kx1, kz1)):
        c.round_tower(x, z, 1.8, y3, ktop + 8)
    kzm = (kz0 + kz1) // 2
    for sx, bx in ((-1, kx0 + 3), (1, kx1 - 3)):  # Krampus's horns
        c.horn(bx, ktop + 1, kzm, sx)
    c.cone(CX, kzm, 2.2, ktop + 1, 12)
    for x in range(kx0, kx1 + 1):  # a crown of spikes round the keep top
        for z in (kz0, kz1):
            if x % 2 == 0:
                c.put(x, ktop + 3, z, POST); c.put(x, ktop + 4, z, NEEDLE)
    c.door(CX, kz1, y3, "x", height=6)
    c.building(T3["x0"] + 2, kx0 - 2, kz0 + 2, kz1 - 3, y3, 26, roof="gable_z", storey=7)
    c.building(kx1 + 2, T3["x1"] - 2, kz0 + 1, kz1 - 3, y3, 22, roof="gable_z", storey=7)
    c.door(T3["x0"] + 6, kz1 - 3, y3, "x")
    c.door(T3["x1"] - 6, kz1 - 3, y3, "x")
    for k in range(y3 - y2):  # steps from terrace 2 up to terrace 3, east of the palace
        z = T3["zf"] + 6 - k
        for x in range(px1 + 1, px1 + 4):
            c.put(x, y2 + k, z, stairs("deepslate_brick", "north"))
            for yy in range(y2 - 1, y2 + k):
                c.put(x, yy, z, FRAME)
            for yy in range(y2 + k + 1, y2 + k + 5):
                c.put(x, yy, z, AIR)
    return c.finish()
