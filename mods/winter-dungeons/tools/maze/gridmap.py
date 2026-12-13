import sys
sys.path.insert(0, sys.argv[2]); import litematic
r = next(iter(litematic.load(sys.argv[1])["regions"].values()))
W,H,L = r.size
def kind(x,z):
    """Kind of seam whose floor is at (x,2,z): D dark, S snow, other letter, or '.'"""
    if not (0<=x<W and 0<=z<L): return '.'
    b = r.block(x,2,z)
    if 'spruce_planks' in b: return 'D'
    if 'snow_block' in b: return 'S'
    if b.endswith('air'): return '.'
    return '?'
# x seams (vertical lines) at x = 5 + 10i ; z seams at z = 10j. cells x 6+10i..14+10i, z 1+10j..9+10j
X0 = 115 % 10
cols = range(-1, (W-X0)//10+1); rows = range(0, L//10+1)
for j in rows:
    line1 = ""; line2 = ""
    for i in cols:
        cx = X0 + 10*i + 5   # cell centre x
        line1 += " " + kind(cx, 10*j) + " "     # seam on north side of cell (i,j)
        line2 += kind(X0+10*i, 10*j+5) + "o "   # seam on west side, then cell
    print(line1); print(line2)
