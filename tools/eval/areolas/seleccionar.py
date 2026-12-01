import sys, pathlib
from PIL import Image
P=pathlib.Path(sys.argv[1]); D=pathlib.Path(sys.argv[2])
keep=["m01_1","m02_1","m08_1","m10_1","m10_3","m11_1","m11_3","m12_1","m12_3","m13_1","m13_3","m15_1","m15_2","m15_3","m16_1","m16_2","m16_3","m17_1","m19_1","m22_1"]
halves=["m03_1","m05_1","m06_1","m14_1"]
def pad34(im):
    w,h=im.size
    if w/h>0.75:
        nh=int(round(w/0.75)); o=Image.new("RGB",(w,nh),(128,128,128)); o.paste(im,(0,(nh-h)//2)); return o
    return im
n=0
for k in keep:
    pad34(Image.open(P/(k+".jpg")).convert("RGB")).save(D/(k+".jpg"),quality=95); n+=1
for k in halves:
    im=Image.open(P/(k+".jpg")).convert("RGB"); w,h=im.size
    for s,(a,b) in zip("ab",[(0,w//2),(w//2,w)]):
        pad34(im.crop((a,0,b,h))).save(D/(k+s+".jpg"),quality=95); n+=1
print(n)
