"""Builds app/src/main/assets/foods.tsv from four sources:
  INDB   1,014 Indian recipes (Indian Nutrient Databank, Vijayakumar et al. 2024)     cache/INDB.xlsx
  USDA   basic foods, public domain (FoodData Central, SR Legacy)                     cache/sr.zip + basics.txt
  OFF    packaged Indian products, ODbL (Open Food Facts)                             cache/off.json (fetch_off.py)
  EST    popular dishes the others miss, typical values                               street.txt
Every row: id, name, other names, category, unit, serving label, serving grams, flags, then one column per nutrient per 100 g/ml.
Flags: S recipe has no table salt counted, O frying oil corrected, D cooking water added back, E typical values, U ultra-processed, P palm oil, M maida, G flavour enhancer,
       C synthetic colour, W sweetener, H sugar syrups."""
import json, os, re, sys, zipfile
here = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, here)
from xlsx import rows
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
    dup = {'parantha/paratha': 'Paratha', 'biryani/biriyani': 'Biryani', 'pakora/pakoda': 'Pakora', 'omelette/omlet': 'Omelette', 'cheela/chilla': 'Cheela', 'chilla/cheela': 'Cheela', 'khichri/khichdi': 'Khichdi', 'khitchdi/khichri': 'Khichdi', 'khichdi/khichri': 'Khichdi', 'kheel': 'Kheel', 'khitchdi': 'Khichdi'}
    extra = [k for k in dup if k in name.lower()]
    for k in extra: name = re.sub(re.escape(k), dup[k], name, flags=re.I)
    alt = clean(re.sub(r'[()]+', ' ', alt) + ' ' + ' '.join(extra)).replace('/', ', ')
    name = name[:1].upper() + name[1:]
    kc = g('energy_kcal'); us = g('unit_serving_energy_kcal'); cat = category(full)
    if not kc and cat != 'Drinks': continue
    unit = clean(r.get(ix['servings_unit'])) or 'serving'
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
    d.setdefault('added', d.get('sugar') if name in ('Sugar', 'Honey', 'Jam', 'Condensed milk', 'Milk chocolate') else 0)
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
    if add('e%d' % est, name, alt, cat, 'ml' if cat == 'Drinks' else 'g', serv, float(grams), 'E', d): est += 1

# ── Open Food Facts ─────────────────────────────────────────────────────────────────
TAGS = [('P', r'palm'), ('M', r'maida|refined wheat flour|wheat flour \(maida'), ('G', r'\b6(2[0-9]|3[0-5])\b|glutamate|flavou?r enhancer'),
        ('C', r'\b1(02|10|22|24|27|29|32|33|43|55)\b|tartrazine|sunset yellow'), ('W', r'\b9(50|51|52|54|55|60|61|65|67|68)\b|sucralose|aspartame|acesulfame|steviol|stevia|maltitol|sweetener'),
        ('H', r'invert|glucose syrup|corn syrup|liquid glucose|dextrose|maltodextrin')]
CATS = [('Drinks', r'en:(beverages|juices|sodas|carbonated|soft-drinks|waters|teas|coffees|energy-drinks)'), ('Noodles & pasta', r'noodles|pasta|vermicelli'), ('Biscuits', r'biscuit|cookies|crackers|rusks|cakes|breads'), ('Chocolates', r'chocolate|candies|confection|sweets|ice-cream|desserts'),
        ('Dairy', r'milks|cheeses|yogurt|dairies|butters|curd|paneer|ghee'), ('Breakfast', r'breakfast|oats|muesli|flakes|granola|spreads|jams|honey'), ('Chips & namkeen', r'crisps|chips|namkeen|salty-snacks|appetizers|snacks|nuts'), ('Pickles & chutneys', r'sauces|condiments|pickles|ketchup|spices'), ('Fats & oils', r'oils|fats')]
# The shop's own category tags file yoghurt under desserts, bread under biscuits and peanut butter under dairy, so a clear name wins: (shelf, name, not when).
SHELF = [('Supplements', r'oral rehydration|\bors\b|electral|whey|protein powder|mass gainer', r'^$'),
         ('Pickles & chutneys', r'\b(mayonnaise|mayo|ketchup|sauce|dressing|chutney|pickle|achaar|achar|dip)\b', r'chips|crisps|nachos|puffs|biscuit|cracker|bhujia|namkeen|instant|cup noodles|kurkure|lays|bingo'),
         ('Drinks', r'\b(shake|kool|cold coffee|iced tea|flavou?red milk|badam milk|milk drink)\b', r'powder|mix\b|premix'),
         ('Nuts & seeds', r'(peanut|almond|cashew) butter', r'chikki|cookie|biscuit|\bbars?\b|\bcups?\b'),
         ('Nuts & seeds', r'\b(almonds?|cashews?|kaju|walnuts?|akhrot|pistachios?|pista|peanuts?|groundnuts?|seeds|chia|flax|makhana|foxnuts?)\b',
          r'chocolate|choco|cookie|biscuit|good ?day|\bmilk\b|drink|shake|chikki|\bbar\b|ice ?cream|cake|\boil\b|namkeen|bhujia|chips|mix\b|mixture|chakna|stix|flavou?r|shrikhand|kulfi|\blassi\b|yogh?urt|muesli|granola|oats|cereal|flakes'),
         ('Fruit', r'\b(dates|khajur|raisins?|kishmish|figs|anjeer|apricots?|prunes)\b', r'chocolate|choco|cookie|biscuit|\bbar\b|cake|pickle|chutney|muesli|oats|syrup|mix\b'),
         ('Fats & oils', r'\b(oil|ghee|gee|vanaspati|margarine|butter|buttery)\b', r'peanut|cookie|biscuit|naan|chicken|\bmilk\b|scotch|popcorn|chips|masala|paneer|bread|rusk|cracker'),
         ('Dairy', r'\b(milk|curd|dahi|yogh?urt|paneer|cheese|\blassi\b|chaas|chhach|chach|chaach|buttermilk|khoa|khoya|shrikhand|whitener|mozzarella|amul masti|fresh cream)\b',
          r'chocolate|choco|cookie|biscuit|bikis|cake|ice ?cream|chips|puffs|balls|cheeslings|crackers|straws|pizza|sandwich|bread|rusk|shake|kool|coffee|wafer|candy|toffee|\bbar\b|dessert|noodle|pasta|macaroni|popcorn|flavou?r\b|doritos?|nachos|spicy|ramen|dairy milk|silk|5 ?star|kit ?kat|perk|munch'),
         ('Sweets', r'ice ?cream|kulfi|frozen dessert|rasgulla|gulab jamun|soan papdi|ladoo|laddu|barfi|burfi|halwa|chikki|jalebi|\bpeda\b|katli', r'^$'),
         ('Snacks', r'\b(protein|energy|granola|muesli|nutrition|breakfast|fibre|fiber|snack)\b.*\bbars?\b|yoga ?bar|max protein|ritebite', r'muesli(?! bar)|oats|peanut butter'),
         ('Breakfast', r'chocos|corn ?flakes|muesli|granola|\boats\b|cereal', r'\bbars?\b|biscuit|cookie'),
         ('Grains', r'\b(bread|pav|atta|flour|rice|poha|rava|suji|sooji|semolina|dalia|daliya|millets?|quinoa)\b', r'cake|chips|crisps|cracker|biscuit|rusk|noodle|puff|flakes|murmura|bran oil|besan|gram flour|muesli|granola|oats|kurkure|corn|snack'),
         ('Dal & beans', r'\b(besan|gram flour|soya chunks|soya|dal|daal|rajma|chana|chole|moong|masoor|toor|urad|lentils?)\b', r'namkeen|chips|fried|bhujia|mix\b|masala|makhani|ready|instant|curry|halwa|ladoo|\bsev\b|crisp|milk|sauce|oil')]
def shelf(low, tags, d):
    for c, r, no in SHELF:
        if re.search(r, low) and not re.search(no, low) and (c != 'Dal & beans' or d['fat'] < 10): return c
    return next((c for c, r in CATS if re.search(r, tags)), 'Packaged')
SPICE = r'masala|seasoning|peri peri|chill?i powder|spice'; NOT_SPICE = r'noodle|oats|penne|pazzta|chips|crisp|stix|munch|kurkure|curlz|balls|sev|murmura|flavour'
# A dry food cannot be mostly water. These hold the numbers for one serving, or for one date, on the per-100 g line.
DRY = r'chip|crisp|wafer|namkeen|bhujia|\bsev\b|mixture|\bmix\b|chivda|chiwda|biscuit|cookie|cracker|rusk|chocolate|choco|candy|toffee|dates|khajur|almond|cashew|raisin|peanut|\bnuts\b|makhana|\bbar\b|oats|muesli|flakes|granola|powder|atta|flour|besan|sugar|jaggery|noodle|soya chunks|seeds'
WET = r'sauce|dressing|ketchup|ice ?cream|shake|drink|smoodh|kool|\blassi\b|juice|spread|\bmilk\b(?! chocolate)'
SAUCY = r'ketchup|sauce|syrup|\boil\b|vinegar|dressing|honey|ghee|mayo|dip\b|paste|pickle|chutney'
DRINK = r'juice|drink|beverage|\bcola\b|\bcoke\b|\bsoda\b|lemonade|frooti|maaza|mazza|\bslice\b|sprite|fanta|pepsi|limca|thums|mirinda|appy|paper boat|jaljeera|nimbu|shikanji|iced tea|cold coffee|smoodh|\blassi\b|chaas|chhach|chaach|chaasa|buttermilk|\bmilk\b|kool|shake|coconut water|\bwater\b'
NOT_DRINK = r'powder|\bmix\b|premix|syrup|concentrate|squash|whitener|condensed|milkmaid|chocolate|biscuit|bread|rusk|cake|toffee|candy|cookie'
SALTY = r'soup|masala|seasoning|noodle|sauce|ketchup|pickle|achar|chips|crisps|namkeen|bhujia|papad|cheese|sev\b|mixture'
G = {'protein': 'proteins', 'carb': 'carbohydrates', 'sugar': 'sugars', 'added': 'added-sugars', 'fibre': 'fiber', 'fat': 'fat', 'sat': 'saturated-fat', 'trans': 'trans-fat', 'mufa': 'monounsaturated-fat', 'pufa': 'polyunsaturated-fat'}
M = {'chol': 'cholesterol', 'sodium': 'sodium', 'potassium': 'potassium', 'calcium': 'calcium', 'iron': 'iron', 'magnesium': 'magnesium', 'zinc': 'zinc', 'vitc': 'vitamin-c'}
off = bad = serving = slips = 0; tests = []
for p in sorted(json.load(open(os.path.join(C, 'off.json'), encoding='utf-8')), key=lambda p: -(p.get('unique_scans_n') or 0)):
    nu = p.get('nutriments') or {}; q = lambda k: num(nu.get(k + '_100g'))
    name = clean(p.get('product_name_en') or p.get('product_name')); brand = clean((p.get('brands') or '').split(',')[0])
    d = {k: q(v) for k, v in G.items()}; d['kcal'] = q('energy-kcal') if q('energy-kcal') is not None else (q('energy-kj') / 4.184 if q('energy-kj') else None)
    for k, v in M.items(): x = q(v); d[k] = None if x is None else x * 1000
    if len(name) < 3 or not re.search(r'[A-Za-z]{3}', name) or None in (d['kcal'], d['protein'], d['carb'], d['fat']): bad += 1; continue
    at = 4 * d['protein'] + 4 * d['carb'] + 9 * d['fat']
    if d['kcal'] > 905 or d['protein'] + d['carb'] + d['fat'] > 101.5 or abs(at - d['kcal']) > max(14, .16 * d['kcal']): bad += 1; continue
    if (d['sat'] or 0) > d['fat'] + .3 or (d['sugar'] or 0) > d['carb'] + .5: bad += 1; continue
    low = name.lower(); tags = ' '.join(p.get('categories_tags') or []); ing = (p.get('ingredients_text_en') or p.get('ingredients_text') or '').lower()
    qty = (p.get('quantity') or '').lower(); ss = (p.get('serving_size') or '').lower(); liquid = bool(re.search(r'\d\s*(ml|l|ltr|litre)\b', qty)) and not re.search(SAUCY, low)
    drinkish = re.search(DRINK, low) and not re.search(NOT_DRINK, low)
    spice = d['fat'] < 20 and re.search(SPICE, low) and not re.search(NOT_SPICE, low) and ((d['sodium'] or 0) > 4000 or re.search(r'condiments|spices', tags))
    if (spice and d['kcal'] < 100 or not spice and re.search(DRY, low) and not re.search(WET, low) and not drinkish and not liquid
            and d['protein'] + d['carb'] + d['fat'] < 55): bad += 1; serving += 1; continue
    if (d['sodium'] or 0) > 9000 and not spice: d['sodium'] = None
    if d['sodium'] is not None and 0 < d['sodium'] < 20 and at > 60 and re.search(SALTY, low): d['sodium'] = d['sodium'] * 1000 if d['sodium'] <= 9 else None; slips += 1
    elif d['sodium'] is not None and 0 < d['sodium'] < 2 and at > 60: d['sodium'] = None   # grams typed as milligrams
    for k, top in (('trans', 8), ('chol', 400), ('iron', 60), ('calcium', 2500), ('potassium', 5000)):
        if (d[k] or 0) > top: d[k] = None
    if d['added'] is not None and d['sugar'] is not None and d['added'] > d['sugar'] + .5: d['added'] = d['sugar']
    # Glucose powders give their dextrose as carbohydrate and 0 g of sugar.
    if (re.search(r'gluco|dextrose', low) or re.match(r'\W*(dextrose|glucose)', ing)) and d['carb'] > 80 and (d['sugar'] or 0) < d['carb'] * .5: d['sugar'] = d['added'] = d['carb']; slips += 1
    cat = 'Spices' if spice else shelf(f'{low} {brand.lower()}', tags, d)
    # Dried fruit says nothing of added sugar when it has none; its sugar is its own unless the pack says otherwise.
    if cat == 'Fruit' and d['added'] is None and not re.search(r'sweeten|candied|coated|glazed|syrup|sugar|honey', f'{low} {ing}'): d['added'] = 0
    ml = (cat == 'Drinks' and 'powder' not in tags or liquid or bool(drinkish)) and d['kcal'] < 140
    if ml and cat not in ('Drinks', 'Dairy'): cat = 'Drinks'
    if ml and (d['sodium'] or 0) > 1000: d['sodium'] = None   # 3 g of sodium in 100 ml of flavoured milk is a typing slip
    if cat == 'Drinks' and not ml and d['kcal'] > 200: cat = 'Drink mixes'
    m = re.search(r'([\d.]+)\s*(g|gm|gms|gram|grams|ml)\b', ss); grams = float(m.group(1)) if m and m.group(1).count('.') < 2 and m.group(1) != '.' else num(p.get('serving_quantity'))
    if not grams or not 2 <= grams <= 500:
        m = re.search(r'([\d.]+)\s*(g|gm|gms|ml)\b', qty); t = float(m.group(1)) if m and m.group(1).count('.') < 2 and m.group(1) != '.' else 0
        grams = t if 5 <= t <= 100 else 200 if ml else 30
    title = name if name.isupper() is False else name.title()
    title = title[:1].upper() + title[1:]
    if brand and brand.lower().split()[0] not in title.lower(): title = f'{brand[:1].upper() + brand[1:]} {title}'
    fl = ''.join(k for k, r in TAGS if ing and re.search(r, ing)); fl += 'U' if p.get('nova_group') == 4 else ''
    if add('p' + p['code'], title[:70], brand, cat, 'ml' if ml else 'g', 'serving', grams, fl, d):
        off += 1
        if p.get('image_nutrition_url') and d['sodium'] and d['sat'] is not None: tests.append(dict(code=p['code'], name=title, url=p['image_nutrition_url'], v={k: d[k] for k in N if d[k] is not None}))
os.makedirs(os.path.dirname(OUT), exist_ok=True)
with open(OUT, 'w', encoding='utf-8', newline='\n') as f: f.write('\n'.join(out) + '\n')
json.dump(tests, open(os.path.join(C, 'label_tests.json'), 'w', encoding='utf-8'), indent=1)
print(f'INDB {indb} (broken left out {broken}, fat split fixed {fixed}, frying oil fixed {oil}, cooking water added {wet})  USDA {usda}  typical {est}')
print(f'packaged {off} (dropped {bad}, of them per serving {serving}; slips fixed {slips})  total {len(out)}  {os.path.getsize(OUT)//1024} KB  label photos {len(tests)}')
print('not found in USDA:', miss)
