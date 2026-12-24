"""Builds app/src/main/assets/foods.tsv from four sources:
  INDB   Indian recipes (Indian Nutrient Databank, Vijayakumar et al. 2024)     cache/INDB.xlsx
  USDA   basic foods, public domain (FoodData Central, SR Legacy)                     cache/sr.zip + basics.txt
  OFF    packaged Indian products, ODbL (Open Food Facts)                             cache/off.json (fetch_off.py), cleaned by packs.py
  EST    popular dishes the others miss, typical values                               street.txt
Every row: id, name, other names, category, unit, serving label, serving grams, flags, then one column per nutrient per 100 g/ml.
Flags: S recipe has no table salt counted, O frying oil corrected, D cooking water added back, E typical values, U ultra-processed, P palm oil, M maida, G flavour enhancer,
       C synthetic colour, W sweetener, H sugar syrups, B found by barcode only."""
import json, os, re, sys, zipfile
here = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, here)
from xlsx import rows
from packs import packs
C = os.path.join(here, 'cache'); OUT = os.path.join(here, '..', 'app', 'src', 'main', 'assets', 'foods.tsv')
N = ['kcal', 'protein', 'carb', 'sugar', 'added', 'fibre', 'fat', 'sat', 'trans', 'mufa', 'pufa', 'chol', 'sodium', 'potassium', 'calcium', 'iron', 'magnesium', 'zinc', 'vitc', 'vita', 'vitd', 'folate']
MG = set(N[11:])

def num(v):
    try: x = float(v)
    except (TypeError, ValueError): return None
    return x if x == x and x >= 0 else None
def fmt(v):
    if v is None: return ''
    s = f'{v:.0f}' if v >= 100 else f'{v:.1f}' if v >= 1 else f'{v:.2f}'
    return (s.rstrip('0').rstrip('.') if '.' in s else s) or '0'
def clean(s): return re.sub(r'\s+', ' ', re.sub(r'[\t\r\n]+', ' ', s or '')).strip(' ,-')

out = []; seen = set()
def add(id, name, alt, cat, unit, serv, grams, flags, d):
    key = name.lower()
    if key in seen: return False
    seen.add(key)
    out.append('\t'.join([id, name, alt, cat, unit, serv, fmt(grams), flags] + [fmt(d.get(n)) for n in N])); return True

# ── INDB ────────────────────────────────────────────────────────────────────────────
RULES = [  # first match wins
    ('Spices', r'garam masala|chat masala|chaat masala|kashmiri masala|pav bhaji masala|rasam powder|sambar powder|sambhar powder|spice blend|panch phoran'),
    ('Snacks', r'sandwich'), ('Main dishes', r'(cheese|potato|fish|spinach|masala|paneer) souffle|spinach.*souffle|shepherd|fish pie|cheese pie|vegetable and cheese|minced meat pie|macroni'),
    ('Soups & salads', r'salad with'),
    ('Sweets', r'halwa|kheer\b|(?<!pan)cake|khoa and|burfi|ladoo|jamun|rasgulla|rasmalai|kulfi|ice cream|pastry|pudding|custard|souffle(?! \()|mousse|\bpie\b|tart|cookie|biscuit|icing|jam\b|jelly|murabba|marmalade|preserves|chikki|brittle|phirni|shrikhand|rabri|malpua|mal pua|tukre|chum chum|dil bahar|rasbhari|rajbogh|murki|gunjia|latika|gateau|meringue|pavlova|sunday|alaska|butterscotch|frosting|eclair|cream puff|cream horn|cream bun|swan|flan|payasam|bath$|putharekulu|chhena|dessert|sorbet|whip|fool|charlotte|snowball|swiss roll|chocolate sauce|cherry sauce|candy|sweet rice|sweet poori|puranpoli|sweetened|coffee drops|melting moments|ginger bread|lemon curd|jam filling|stewed|fruit delight|honey banana|bavarian|couscous|jellied|frosty'),
    ('Main dishes', r'\b(in|with)\b[^()]*\b(sauce|baghar)\b|lasagne|spaghetti|fettuccine|chicken masala'),
    ('Drinks', r'\btea\b|coffee|\bchai\b|milkshake|\blassi\b|lemonade|punch|drink|cooler|cocoa|hot chocolate|egg nog|sharbat|canjee|jal jeera|gingo|mintade|squash|smoothie|thandai|saffron milk|kehwa|lem-o-gin|cumin infused'),
    ('Pickles & chutneys', r'chutney|pickle|achaar|ketchup|sauce|dressing|mayonnaise|\bdip\b|masala$|powder|garam masala|baghar|spice blend|puree'),
    ('Breakfast', r'idli|dosa|uttapam|upma|poha|cheela|chilla|appam|omelette|\begg\b(?!.*curry)|porridge|daliya|cornflakes|wheat flakes|rice flakes|pancake|toast|puttu|thepla'),
    ('Grains', r'chapati|roti|parantha|poori|naan|bhatura|rice$|boiled rice|pulao|biryani|bread roll|khakhra'),
    ('Snacks', r'sandwich|pakora|samosa|kachori|cutlet|vada|bonda|chaat|chat\b|dhokla|sev\b|papdi|murukku|mathri|namak para|burger|pizza|roll|patties|puff|fritter|chips|namkeen|bhel|tikki|muthia|murmura|kebab|cheese straw|cheese ball|handvo|cheese horn|premix|mixture|pattie'),
    ('Soups & salads', r'soup|salad|raita|stock|consomme|slaw|shoraba|aspic'),
]
def category(n):
    for c, r in RULES:
        if re.search(r, n, re.I): return c
    return 'Main dishes'
# INDB counts the whole pan of frying oil as eaten (poori: 78 g fat per 100 g). These are realistic fat levels, in g per 100 g.
OILOK = r'baghar|mayonnaise|dressing|tartare|icing|ladoo|cookie|biscuit|pickle|chutney|masala$|pastry|horn|coffee drops|chikki|brittle'
OIL = [(30, r'namak para|mathri|papdi|^sev\b|murukku|chips \(|muthia'), (20, r'poori|bhatura|kachori|samosa|latika|gunjia|mal ?pua'), (16, r'gulab jamun'), (16, r'chilli paneer'),
       (17, r'pakora|vada|cutlet|bonda|spring roll|tikki|kebab|aigrette|scotch egg|fritter|orly|fish finger|fried fish|gobi 65|cheese ball(?!s in)|crispy|mutton chop'), (13, r'burger|cheese toast|sesame toast'),
       (10, r'kofta|curry|dum aloo|manchurian|sabzi|kathal|korma|chaman|tomato fish|sweet and sour|yakhni|fried|cheela|chilla|uttapam|appam|bhel|balls in|omelette'), (8, r'pulao|bread roll|corn chaat|creamed|kadhi|khakhra chaat'), (6, r'raita|soup')]
RED = r'\b(mutton|lamb|goat|beef|pork|keema|kheema|gosht|roghan|rogan|boti|nihari)\b'
WATER = [(45, r'dosa|cheela|chilla|uttapam'), (35, r'porridge|daliya|dalia|upma'), (40, r'\brice\b(?!.*flakes)|khichdi|pulao'), (25, r'\bdal\b|sajina|curry')]
R = rows(os.path.join(C, 'INDB.xlsx')); ix = {v: k for k, v in R[0].items()}; indb = oil = broken = fixed = wet = 0
for r in R[1:]:
    g = lambda k: num(r.get(ix[k]))
    full = clean(r[ix['food_name']]); m = re.match(r'^(.*?)\s*(\(.*\))?$', full)
    name = m.group(1) or full; alt = (m.group(2) or '')
    if re.fullmatch(r'\((toasted|salted|grilled|baked|steamed|stirred|dry|wet|thin|medium|thick|instant|dhokla|vegetarian|savory pancake|with [^()]*|curry)\).*', alt, re.I):
        q = re.match(r'(\([^()]*\))\s*(.*)', alt); name += ' ' + q.group(1); alt = q.group(2)
    dup = {'parantha/paratha': 'Paratha', 'biryani/biriyani': 'Biryani', 'pakora/pakoda': 'Pakora', 'omelette/omlet': 'Omelette', 'cheela/chilla': 'Cheela', 'chilla/cheela': 'Cheela', 'khichri/khichdi': 'Khichdi', 'khitchdi/khichri': 'Khichdi', 'khichdi/khichri': 'Khichdi', 'kheel': 'Kheel', 'paaner': 'Paneer', 'khitchdi': 'Khichdi'}
    extra = [k for k in dup if k in name.lower()]
    for k in extra: name = re.sub(re.escape(k), dup[k], name, flags=re.I)
    alt = clean(re.sub(r'[()]+', ' ', alt) + ' ' + ' '.join(extra)).replace('/', ', ')
    name = name[:1].upper() + name[1:]
    if name == 'Paneer, apple and pineapple salad': name = 'Salad with paneer, apple and pineapple'
    kc = g('energy_kcal'); us = g('unit_serving_energy_kcal'); cat = category(full)
    if not kc and cat != 'Drinks': continue
    if r[ix['food_code']] == 'OSR102': continue  # khakhra as soft as a fresh roti, 178 kcal; street.txt has the crisp one, under the same id
    unit = {'malqura': 'malpua'}.get(clean(r.get(ix['servings_unit'])), clean(r.get(ix['servings_unit']))) or 'serving'
    grams = us / kc * 100 if kc and us else 100
    if unit in ('', 'ml', 'gm') or not 3 <= grams <= 900: unit, grams = ('glass', 200) if cat == 'Drinks' else ('serving', 100)
    f = lambda k: None if g(k) is None else g(k) / 1000
    d = dict(kcal=kc, protein=g('protein_g'), carb=g('carb_g'), sugar=g('freesugar_g'), fibre=g('fibre_g'), fat=g('fat_g'), sat=f('sfa_mg'), mufa=f('mufa_mg'), pufa=f('pufa_mg'), chol=g('cholesterol_mg'), sodium=g('sodium_mg'), potassium=g('potassium_mg'), calcium=g('calcium_mg'), iron=g('iron_mg'), magnesium=g('magnesium_mg'), zinc=g('zinc_mg'), vitc=g('vitc_mg'), vita=g('vita_ug'), vitd=(g('vitd2_ug') or 0) + (g('vitd3_ug') or 0), folate=g('folate_ug'))
    # Some recipes were worked out from an ingredient with wrong numbers (mostly stock, in soups): their energy does not fit their protein, carbs
    # and fat, and they hold up to 14 g of sodium per 100 g, which nothing edible does. They are left out; street.txt has typical values for the common ones.
    at = 4 * (d['protein'] or 0) + 4 * (d['carb'] or 0) + 9 * (d['fat'] or 0) + 2 * (d['fibre'] or 0)
    if cat != 'Spices' and kc and abs(at - kc) > max(20, .2 * kc) or cat not in ('Spices', 'Pickles & chutneys') and (d['sodium'] or 0) > 1400: broken += 1; continue
    # Where the fatty acids of a meat were not known, its saturated fat came out far too low (a mutton kebab with 0.1 g).
    # The missing fat is split the way that kind of fat usually is.
    fa = sum(d[k] or 0 for k in ('sat', 'mufa', 'pufa'))
    if (d['fat'] or 0) > 3 and fa < .55 * d['fat']:
        gone = .92 * d['fat'] - fa; low = full.lower()
        share = (.45, .45, .1) if re.search(RED, low) else (.3, .45, .25) if re.search(r'chicken|egg|fish|prawn', low) else tuple((d[k] or 0) / fa for k in ('sat', 'mufa', 'pufa')) if fa > .5 else (.3, .4, .3)
        for k, x in zip(('sat', 'mufa', 'pufa'), share): d[k] = (d[k] or 0) + gone * x
        fixed += 1
    s = d['sugar'] or 0
    d['added'] = round(s * .85, 2) if cat in ('Sweets', 'Drinks') and s > 1.5 else 0
    salty = cat not in ('Sweets', 'Drinks', 'Pickles & chutneys', 'Spices') and s < 10 and (d['sodium'] or 0) < 170 and not re.search(r'boiled rice|boiled egg|chapati|cornflakes|wheat flakes|rice flakes|murmura|puffed|oatmeal|meetha|sweet|fruit|banana', full, re.I)
    fl = 'S' if salty else ''
    t = next((t for t, rx in OIL if re.search(rx, full, re.I)), None)
    if t and d['fat'] > t * 1.35 and not re.search(OILOK, full, re.I):
        x = (d['fat'] - t) / (1 - t / 100); k = 100 / (100 - x); fs = t / d['fat']   # x = grams of oil that stayed in the pan
        d = {n: None if v is None else v * k for n, v in d.items()}; d['kcal'] = (kc - 8.84 * x) * k
        for n in ('sat', 'mufa', 'pufa'): d[n] = None if d[n] is None else d[n] / k * fs
        d['fat'] = t; grams = max(8, grams * (100 - x) / 100); fl += 'O'; oil += 1
    # A few cooked dishes came out on dry weight: a plain dosa with 88 g of protein, carbs, fat and fibre in 100 g, and 381 kcal.
    # The water of a typical cooked dish is added back (grams of those four left in 100 g), and the serving grows to match.
    mass = sum(d[k] or 0 for k in ('protein', 'carb', 'fat', 'fibre'))
    t = next((t for t, rx in WATER if re.search(rx, full, re.I)), None) if cat in ('Main dishes', 'Breakfast', 'Grains') and mass > 70 else None
    if t:
        k = t / mass; d = {n: None if v is None else v * k for n, v in d.items()}; grams = min(900, grams / k); fl += 'D'; wet += 1
    if add(r[ix['food_code']], name, alt, cat, 'g', unit, round(grams), fl, d): indb += 1

# ── USDA ────────────────────────────────────────────────────────────────────────────
z = zipfile.ZipFile(os.path.join(C, 'sr.zip')); sr = json.load(z.open(z.namelist()[0])); sr = sr.get('SRLegacyFoods') or next(iter(sr.values()))
CODE = {'208': 'kcal', '203': 'protein', '205': 'carb', '269': 'sugar', '539': 'added', '291': 'fibre', '204': 'fat', '606': 'sat', '605': 'trans', '645': 'mufa', '646': 'pufa', '601': 'chol', '307': 'sodium', '306': 'potassium', '301': 'calcium', '303': 'iron', '304': 'magnesium', '309': 'zinc', '401': 'vitc', '320': 'vita', '328': 'vitd', '417': 'folate'}
usda = 0; miss = []
for l in open(os.path.join(here, 'basics.txt'), encoding='utf-8'):
    if l.startswith('#') or not l.strip(): continue
    name, alt, cat, serv, grams, want = l.rstrip('\n').split('|')
    hit = [f for f in sr if f['description'].lower().startswith(want.lower())]
    if not hit: miss.append((name, want)); continue
    f = min(hit, key=lambda f: len(f['description'])); d = {}
    for n in f['foodNutrients']:
        k = CODE.get(n['nutrient']['number'])
        if k and n.get('amount') is not None: d[k] = n['amount']
    d.setdefault('added', d.get('sugar') if name in ('Sugar', 'Honey', 'Jam', 'Condensed milk', 'Milk chocolate', 'Brown sugar', 'Maple syrup') else 0)
    if 'dark chocolate' in name.lower(): d['added'] = d.get('sugar')
    if name == 'Sweet lime': d.update(kcal=43, sugar=6.5, carb=9.3, fibre=.5)
    unit = 'ml' if cat == 'Drinks' or name.startswith(('Milk, ', 'Buffalo milk', 'Buttermilk')) and 'powder' not in name.lower() else 'g'
    if add('u%d' % f['ndbNumber'], name, alt, cat, unit, serv, float(grams), '', d): usda += 1

# ── typical values ──────────────────────────────────────────────────────────────────
est = 0; K = ['kcal', 'protein', 'carb', 'sugar', 'added', 'fibre', 'fat', 'sat', 'trans', 'chol', 'sodium']
for l in open(os.path.join(here, 'street.txt'), encoding='utf-8'):
    if l.startswith('#') or not l.strip(): continue
    name, alt, cat, serv, grams, v = l.rstrip('\n').split('|'); v = [float(x) for x in v.split()]
    assert len(v) == 11, name; d = dict(zip(K, v))
    at = 4 * d['protein'] + 4 * d['carb'] + 9 * d['fat']
    assert abs(at - d['kcal']) < max(18, .13 * d['kcal']), (name, at, d['kcal'])
    if add({'Khakhra': 'OSR102'}.get(name, 'e%d' % est), name, alt, cat, 'ml' if cat == 'Drinks' else 'g', serv, float(grams), 'E', d): est += 1

# ── Open Food Facts ─────────────────────────────────────────────────────────────────
# Shown in search: one entry a product. Flag B: found by its barcode only (its name is taken by another product, or says too little).
# "=barcode <tab> barcode" lines: the same product under another barcode.
show, hide, also, why = packs(os.path.join(C, 'off.json')); shown = 0
def pack(x, flags):
    d = x['d']
    row = ['p' + x['code'], x['name'], '' if x['brand'].lower() in x['name'].lower() else x['brand'], x['cat'], 'ml' if x['ml'] else 'g', 'serving', fmt(x['grams']), x['flags'] + flags]
    out.append('\t'.join(row + [fmt(d.get(n)) for n in N]))
for x in show:
    if x['name'].lower() in seen: hide.append(x)
    else: seen.add(x['name'].lower()); pack(x, ''); shown += 1
for x in sorted(hide, key=lambda x: x['code']): pack(x, 'B')
out += [f'={a}\t{b}' for a, b in sorted(also.items())]
os.makedirs(os.path.dirname(OUT), exist_ok=True)
with open(OUT, 'w', encoding='utf-8', newline='\n') as f: f.write('\n'.join(out) + '\n')
print(f'INDB {indb} (broken left out {broken}, fat split fixed {fixed}, frying oil fixed {oil}, cooking water added {wet})  USDA {usda}  typical {est}')
print(f'packaged {shown}, by barcode only {len(hide)}, same product under another barcode {len(also)}  foods in search {len(seen)}  {os.path.getsize(OUT)//1024} KB')
print('left out:', dict(why.most_common()))
print('not found in USDA:', miss)
