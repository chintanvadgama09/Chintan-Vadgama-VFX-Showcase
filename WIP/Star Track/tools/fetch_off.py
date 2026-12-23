"""Collects every Indian product from Open Food Facts: sold in India, or with an Indian barcode (890...).
Reads their daily export as it streams in (1.5 GB, about 7 minutes) and keeps only the matching rows, so nothing big is stored.
They ask for this instead of the search API when you need thousands of products. Licence: ODbL.
Writes cache/off.json. With --peek it only prints the columns."""
import json, os, re, sys, time, urllib.request, zlib
here = os.path.dirname(os.path.abspath(__file__)); out = os.path.join(here, 'cache', 'off.json')
URL = 'https://static.openfoodfacts.org/data/en.openfoodfacts.org.products.csv.gz'
KEEP = ['code', 'product_name', 'brands', 'quantity', 'serving_size', 'serving_quantity', 'categories_tags', 'countries_tags', 'ingredients_text', 'nova_group', 'unique_scans_n', 'last_modified_t']


def chunks():
    """The compressed bytes. After a dropped connection it goes on from where it was."""
    at = 0; total = None; tries = 0
    while total is None or at < total:
        try:
            r = urllib.request.urlopen(urllib.request.Request(URL, headers={'User-Agent': 'StarTrack/1.2', 'Range': f'bytes={at}-'}), timeout=60)
            total = int(r.headers['Content-Range'].split('/')[1])
            while b := r.read(1 << 20): at += len(b); tries = 0; yield b, at, total
        except Exception as e:
            tries += 1; print('again after', repr(e)[:90], 'at', at, flush=True)
            if tries > 8: raise
            time.sleep(4 * tries)


def lines():
    z = zlib.decompressobj(31); rest = b''; said = time.time()
    for b, at, total in chunks():
        while b:
            part = (rest + z.decompress(b)).split(b'\n'); rest = part.pop(); yield from part
            b = z.unused_data
            if z.eof: z = zlib.decompressobj(31)
        if time.time() - said > 30: said = time.time(); print(f'{at / 1e6:.0f} of {total / 1e6:.0f} MB, {len(got)} products', flush=True)
    if rest: yield rest


got = {}; odd = seen = 0; head = None
for l in lines():
    if head is None:
        head = l.decode('utf-8').lstrip('\ufeff').rstrip('\r').split('\t'); ix = {k: i for i, k in enumerate(head)}
        nut = [(k[:-5], i) for k, i in ix.items() if k.endswith('_100g')]
        print(len(head), 'columns, missing:', [k for k in KEEP if k not in ix], flush=True)
        if '--peek' in sys.argv: print(head); break
        continue
    seen += 1
    if b'en:india' not in l and not re.match(rb'0?890\d{10}\t', l): continue
    p = l.decode('utf-8', 'replace').rstrip('\r').split('\t')
    if len(p) != len(head): odd += 1; continue
    d = {k: p[ix[k]] for k in KEEP if k in ix and p[ix[k]]}
    if 'en:india' not in d.get('countries_tags', '').split(',') and not re.match(r'0?890\d{10}$', d['code']): continue
    d['n'] = {k: p[i] for k, i in nut if p[i]}; got[d['code']] = d
if got:
    json.dump(list(got.values()), open(out + '.new', 'w', encoding='utf-8'), ensure_ascii=False); os.replace(out + '.new', out)
    print(f'read {seen} products, kept {len(got)}, rows that did not split {odd}, with energy {sum("energy-kcal" in d["n"] or "energy" in d["n"] for d in got.values())}, {os.path.getsize(out) // 1048576} MB')
