import json, os, sys, urllib.request
from concurrent.futures import ThreadPoolExecutor
c=sys.argv[1]; out=os.path.join(c,'labels'); os.makedirs(out,exist_ok=True)
d=json.load(open(os.path.join(c,'off.json'),encoding='utf-8'))
def ok(p):
    n=p.get('nutriments') or {}; return all(n.get(k+'_100g') is not None for k in('energy-kcal','proteins','carbohydrates','sugars','fat','saturated-fat','sodium'))
want=[p for p in d if ok(p)][:70:3]
def get(u):
    return urllib.request.urlopen(urllib.request.Request(u,headers={'User-Agent':'StarTrack/1.0'}),timeout=20).read()
def one(p):
    try:
        j=json.loads(get(f"https://world.openfoodfacts.org/api/v2/product/{p['code']}?fields=image_nutrition_url,image_ingredients_url"))['product']
        u=j.get('image_nutrition_url')
        if not u: return p['code'],'no photo'
        b=get(u.replace('.400.jpg','.full.jpg')); open(os.path.join(out,p['code']+'.jpg'),'wb').write(b)
        n=p['nutriments']; return p['code'],p.get('product_name'),len(b)//1024,{k:n[k+'_100g'] for k in('energy-kcal','proteins','carbohydrates','sugars','fat','saturated-fat','sodium')}
    except Exception as e: return p['code'],repr(e)[:80]
with ThreadPoolExecutor(3) as ex: r=list(ex.map(one,want))
json.dump(r,open(os.path.join(out,'truth.json'),'w',encoding='utf-8'),ensure_ascii=False,indent=1)
for x in r: print(x)
