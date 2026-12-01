import re, sys, time, json, html, pathlib, urllib.request, urllib.error, urllib.parse
UA={"User-Agent":"PhotoMedEval/1.0 (offline evaluation script)"}
out=pathlib.Path(sys.argv[1]); names=[l.strip() for l in open(sys.argv[2]) if l.strip()]
def get(u, binary=False):
    for i in range(4):
        try:
            b=urllib.request.urlopen(urllib.request.Request(u, headers=UA), timeout=60).read()
            return b if binary else b.decode("utf-8","replace")
        except urllib.error.HTTPError as e:
            if e.code!=429 or i==3: print("ERR",e.code,u[:100]); return None
            time.sleep(12)
meta={}
mf=out/"sources.json"
if mf.exists(): meta=json.load(open(mf))
for k,n in enumerate(names):
    if any(v["file"]==n for v in meta.values()): continue
    h=get("https://commons.wikimedia.org/wiki/"+urllib.parse.quote(n))
    if not h: continue
    m=re.search(r'<meta property="og:image" content="([^"]+)"',h)
    lic=re.search(r'class="licensetpl(?:_|&#95;)short"[^>]*>([^<]+)<',h)
    if not m: print("sin imagen",n); continue
    img=get(html.unescape(m.group(1)),True)
    if not img: continue
    key="m%02d"%(len(meta)+1)
    ext=".png" if img[:4]==b"\x89PNG" else ".jpg"
    (out/(key+ext)).write_bytes(img)
    meta[key]={"file":n,"img":key+ext,"page":"https://commons.wikimedia.org/wiki/"+n,"license":lic.group(1).strip() if lic else "?"}
    print(key,meta[key]["license"],n)
    json.dump(meta,open(mf,"w"),ensure_ascii=False,indent=1)
    time.sleep(1.5)
