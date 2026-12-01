import sys, pathlib, numpy as np
from PIL import Image
src=pathlib.Path(sys.argv[1]); dst=pathlib.Path(sys.argv[2]); dst.mkdir(exist_ok=True)
def runs(flag, minlen):
    out=[]; i=0; n=len(flag)
    while i<n:
        if flag[i]:
            j=i
            while j<n and flag[j]: j+=1
            out.append((i,j)); i=j
        else: i+=1
    return [r for r in out if r[1]-r[0]>=minlen]
def segs(a, axis):
    # líneas (filas o columnas) casi uniformes: separadores
    g=a.mean(axis=2)
    s=g.std(axis=axis)
    flag=s<7
    n=g.shape[1-axis]
    seps=runs(flag, max(2,int(0.005*n)))
    cuts=[0]+[ (a0+b0)//2 for a0,b0 in seps if a0>0.08*n and b0<0.92*n]+[n]
    parts=[(cuts[k],cuts[k+1]) for k in range(len(cuts)-1) if cuts[k+1]-cuts[k]>0.2*n]
    return parts
for f in sorted(src.glob("m*.*")):
    im=Image.open(f).convert("RGB"); a=np.asarray(im).astype(float)
    k=0
    for x0,x1 in segs(a,0):
        sub=a[:,x0:x1]
        for y0,y1 in segs(sub,1):
            p=im.crop((x0,y0,x1,y1))
            # quita bordes uniformes
            q=np.asarray(p).astype(float).mean(axis=2)
            cols=np.where(q.std(axis=0)>=7)[0]; rows=np.where(q.std(axis=1)>=7)[0]
            if len(cols)<10 or len(rows)<10: continue
            p=p.crop((cols[0],rows[0],cols[-1]+1,rows[-1]+1))
            if p.size[0]<150 or p.size[1]<150: continue
            k+=1; p.save(dst/f"{f.stem}_{k}.jpg",quality=95)
    print(f.name,k)
