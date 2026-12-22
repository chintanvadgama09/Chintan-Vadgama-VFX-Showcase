"""Fetches the most-scanned Indian products (barcode 890...) from Open Food Facts. Their limit is 10 searches a minute."""
import json, os, time, urllib.request, urllib.parse
here=os.path.dirname(os.path.abspath(__file__)); out=os.path.join(here,'cache','off.json')
F='code,product_name,product_name_en,brands,quantity,serving_size,serving_quantity,nutriments,categories_tags,ingredients_text,ingredients_text_en,nova_group,additives_tags,unique_scans_n,image_nutrition_url'
got={}
for page in range(1,26):
    q=urllib.parse.urlencode({'countries_tags_en':'india','states_tags':'en:nutrition-facts-completed','sort_by':'unique_scans_n','page_size':100,'page':page,'fields':F})
    for t in range(4):
        try:
            r=urllib.request.Request('https://world.openfoodfacts.org/api/v2/search?'+q,headers={'User-Agent':'StarTrack/1.0'})
            P=json.load(urllib.request.urlopen(r,timeout=60))['products']; break
        except Exception as e: print(page,t,e,flush=True); time.sleep(12); P=[]
    for p in P:
        if str(p.get('code','')).startswith('890'): got[p['code']]=p
    json.dump(list(got.values()),open(out,'w',encoding='utf-8'),ensure_ascii=False)
    print(page,len(P),len(got),flush=True); time.sleep(6.2)
