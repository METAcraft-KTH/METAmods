import sys
sys.path.insert(0, sys.argv[2])
import litematic
r = next(iter(litematic.load(sys.argv[1])["regions"].values()))
AIR={"minecraft:air","minecraft:cave_air","minecraft:snow","minecraft:light"}
def solid(x,y,z):
    b=r.block(x,y,z).split("[")[0]
    return b not in AIR and not b.endswith(("_carpet","torch","lantern","button","_sign","pressure_plate","rail","_banner"))
for spec in sys.argv[3:]:
    name,x0,x1,z0,z1,y = spec.split(":"); x0,x1,z0,z1,y=map(int,(x0,x1,z0,z1,y))
    print(f"== {name} (x{x0}-{x1}, z{z0}-{z1}, y={y}); rows=z, cols=x")
    for z in range(z0,z1+1):
        row=""
        for x in range(x0,x1+1):
            b=r.block(x,y,z).split("[")[0]
            row += "G" if b=="minecraft:end_gateway" else ("#" if solid(x,y,z) else ".")
        print(row)
