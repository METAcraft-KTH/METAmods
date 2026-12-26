import sys, os, numpy as np
sys.path.insert(0, sys.argv[1]); sys.argv=sys.argv[:1]
import generate as g, castle
T=g.terrain(); S=g.surface(T); top=S['top']
blocks=castle.build()
out=os.environ['TEMP']+'/snowvalley-preview7/'
def col(s, y):
    if 'pane' in s: return (200,30,30) if 'red' in s else (20,20,25) if 'black' in s else (235,240,245)
    for k,v in [('crying',(70,20,110)),('magma',(230,90,20)),('soul',(90,220,230)),('skull',(225,225,210)),('red_stained',(200,30,30)),('black_stained',(20,20,25)),('cracked_deepslate',(60,60,64)),('deepslate',(72,72,78)),('blackstone',(45,40,48)),('dripstone',(130,110,95)),('iron_bars',(90,90,90)),('chain',(70,70,80)),('dark_oak',(60,40,25)),('blue_ice',(120,170,235)),('packed_ice',(165,200,240)),('snow',(245,247,252)),('calcite',(228,228,224)),('polished_diorite',(200,200,198)),('diorite',(210,210,208)),
                ('quartz',(238,234,228)),('stone_brick',(120,120,120)),('lantern',(255,200,90)),('end_rod',(255,255,255)),
                ('planks',(110,80,50)),('andesite',(130,130,130)),('stone',(125,125,125))]:
        if k in s: return v
    return (255,0,255)
def render(fname, xs, ys, zs, axis):
    W=len(xs); H=len(ys); img=np.zeros((H,W,3))
    for i,x in enumerate(xs):
        for j,y in enumerate(ys):
            c=(150,175,205)
            for k,z in enumerate(zs):
                X,Z=(x,z) if axis=='z' else (z,x)
                b=blocks.get((X,y,Z))
                if b and b[0] not in ('minecraft:air',) and not b[0].startswith('minecraft:light'):
                    c=col(b[0],y); sh=1-0.35*k/len(zs); c=tuple(v*sh for v in c); break
                if top[Z-g.Z0, X-g.X0] >= y and not (b and b[0]=='minecraft:air'):
                    cl=S['cls'][Z-g.Z0, X-g.X0]
                    base=(240,242,248) if y==top[Z-g.Z0,X-g.X0] and cl!=g.ROCK else (120,120,124)
                    sh=1-0.35*k/len(zs); c=tuple(v*sh for v in base); break
            img[H-1-j,i]=c
    img=np.repeat(np.repeat(img,4,0),4,1)
    g.write_png(out+fname, np.clip(img,0,255).astype(np.uint8))
render('front.png', range(-42,46), range(72,215), range(-140,-230,-1), 'z')
render('side.png', range(-140,-225,-1), range(72,205), range(-45,50), 'x')
