import sys, collections
sys.path.insert(0, sys.argv[2])
import litematic
d = litematic.load(sys.argv[1]); r = next(iter(d["regions"].values()))
W,H,L = r.size
air = {i for i,p in enumerate(r.palette) if p.split("[")[0] in ("minecraft:air","minecraft:cave_air","minecraft:void_air","minecraft:structure_void")}
cols = {}  # (x,z) -> list of y
for x in range(W):
    for z in range(L):
        for y in range(H):
            if r.index(x,y,z) not in air:
                cols.setdefault((x,z),[]).append(y)
seen=set(); comps=[]
for k in cols:
    if k in seen: continue
    q=[k]; seen.add(k); cells=[]
    while q:
        c=q.pop(); cells.append(c)
        x,z=c
        for dx,dz in ((1,0),(-1,0),(0,1),(0,-1)):
            n=(x+dx,z+dz)
            if n in cols and n not in seen: seen.add(n); q.append(n)
    comps.append(cells)
comps.sort(key=lambda c:(min(z for _,z in c),min(x for x,_ in c)))
for i,c in enumerate(comps):
    xs=[x for x,_ in c]; zs=[z for _,z in c]; ys=[y for k in c for y in cols[k]]
    cnt=collections.Counter()
    for (x,z) in c:
        for y in cols[(x,z)]: cnt[r.palette[r.index(x,y,z)].split("[")[0].replace("minecraft:","")]+=1
    print(f"#{i} x{min(xs)}-{max(xs)} ({max(xs)-min(xs)+1}) z{min(zs)}-{max(zs)} ({max(zs)-min(zs)+1}) y{min(ys)}-{max(ys)} cols={len(c)} top: {', '.join(f'{b} {n}' for b,n in cnt.most_common(4))}")
