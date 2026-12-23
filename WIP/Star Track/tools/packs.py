"""Packaged Indian products from cache/off.json (fetch_off.py), cleaned: used by build_foods.py.
People type these in from labels, so every product has to pass the checks below, or it is left out."""
import collections, html, json, re, unicodedata

G = {'protein': 'proteins', 'carb': 'carbohydrates', 'sugar': 'sugars', 'added': 'added-sugars', 'fibre': 'fiber', 'fat': 'fat', 'sat': 'saturated-fat', 'trans': 'trans-fat', 'mufa': 'monounsaturated-fat', 'pufa': 'polyunsaturated-fat'}
M = {'chol': 'cholesterol', 'sodium': 'sodium', 'potassium': 'potassium', 'calcium': 'calcium', 'iron': 'iron', 'magnesium': 'magnesium', 'zinc': 'zinc', 'vitc': 'vitamin-c'}
TAGS = [('P', r'palm'), ('M', r'maida|refined wheat flour|wheat flour \(maida'), ('G', r'\b6(2[0-9]|3[0-5])\b|glutamate|flavou?r enhancer'),
        ('C', r'\b1(02|10|22|24|27|29|32|33|43|55)\b|tartrazine|sunset yellow'), ('W', r'\b9(50|51|52|54|55|60|61|65|67|68)\b|sucralose|aspartame|acesulfame|steviol|stevia|maltitol|sweetener'),
        ('H', r'invert|glucose syrup|corn syrup|liquid glucose|dextrose|maltodextrin')]

# ── names ───────────────────────────────────────────────────────────────────────────
BRANDS = {'haldiram': "Haldiram's", 'haldirams': "Haldiram's", 'haldiram s': "Haldiram's", 'haldiram bhujiawala': "Haldiram's", 'lays': "Lay's", 'lay s': "Lay's", 'kelloggs': "Kellogg's", 'hersheys': "Hershey's", 'cadburry': 'Cadbury', 'cadburys': 'Cadbury', 'sunfest': 'Sunfeast',
          'mothers recipe': "Mother's Recipe", 'balaji wafers': 'Balaji', 'pepsico': '', 'pepsico india holdings': '', 'pepsico india': '', 'hindustan': '', 'itc': '', 'itc limited': '', 'hindustan unilever': '', 'hul': '', 'mondelez': '', 'none': '', 'unknown': '', 'na': '', 'n a': '', 'no brand': '', 'generic': '', 'local': '', 'unbranded': '', 'india': '', 'indian': '', 'id': 'iD', 'id fresh': 'iD Fresh', 'mtr': 'MTR', 'mdh': 'MDH', 'gcmmf': 'Amul', 'kwality walls': "Kwality Wall's"}
SIZE = r'(\d+([.,]\d+)?\s*[x*]\s*)?\d+([.,]\d+)?\s*(kgs?|grms?|gms?|grams?|gr|g|ml|ltrs?|litres?|liters?|l|rs|pcs?|pieces|n)\b\.?( pcs?\b)?'
CAPS = {'mtr', 'mdh', 'itc', 'bbq', 'ors', 'bcaa', 'eaa', 'uht', 'kfc', 'tv', 'mb', 'gnc', 'on', 'mct', 'a2', 'ccd', 'usa', 'hrx', 'xl', 'xxl', 'dha', '3d', 'cdm', 'iq', 'fssai'}
SMALL = {'and', 'of', 'with', 'in', 'the', 'no', 'to', 'for', 'n', 'ka', 'ki', 'ke', 'aur'}
def ascii(s): return unicodedata.normalize('NFKD', (s or '').replace('\u2019', "'").replace('\u2018', "'").replace('`', "'").replace('\u2013', '-').replace('\u2014', '-')).encode('ascii', 'ignore').decode()
def squash(s): return re.sub(r'\s+', ' ', re.sub(r'[\t\r\n|]+', ' ', s)).strip(' ,-.:;/*_#')
def words(s): return re.sub(r'[^a-z0-9]+', ' ', s.lower().replace("'s", 's')).strip()
COMPANY = r'(?i)\b(pvt\.?|private|ltd\.?|limited|llp|inc\.?|industries|enterprises|company|hindust?h?an unilever|unilever|zydus wellness( products)?|perfetti van melle|general mills|mondelez( india)?|the coca-cola company|parle agro|fdc|marico|cbd|mahashian di hatti|gcmmf)(?![a-z])\.?'
def brand_of(s):
    b = squash(re.sub(COMPANY, ' ', ascii(html.unescape(s or '')).split(',')[0])); k = words(b.replace("'", ' ').replace('  ', ' ')); k2 = words(b)
    for x in (k2, k):
        if x in BRANDS: return BRANDS[x]
    if len(b) < 2 or len(b) > 28 or not re.search('[A-Za-z]{2}', b): return ''
    return case(b) if b.isupper() and len(b) > 4 or b.islower() else b
def case(s):
    out = []
    for i, w in enumerate(s.split(' ')):
        l = w.lower(); bare = re.sub(r'[^a-z0-9]', '', l)
        out.append(l.upper() if bare in CAPS and bare != 'on' else l if i and bare in SMALL else re.sub(r'[a-z]', lambda m: m.group().upper(), l, count=1) if re.match(r'[^a-z0-9]*[a-z]', l) else l)
    return ' '.join(out)
def title_of(name, brand):
    n = squash(ascii(html.unescape(name)))
    n = squash(re.sub(r'[(\[]\s*(' + SIZE + r'|pack of \d+|new|india(n sweets)?|rs\.? ?\d+)\s*[)\]]', ' ', n, flags=re.I)); n = squash(re.sub(r'(?i)[\s,-]+(' + SIZE + r'|pack of \d+|pouch|packet|pauch)\s*$', '', n)); n = squash(re.sub(r'(?i)[\s,-]+' + SIZE + r'\s*$', '', n))
    n = squash(re.sub(r'(?i)(?<![\d.])\b\d+([.,]\d+)?\s?(g|gms?|grms?|kg|ml|ltr)\b(?! ?(of )?(protein|sugar|fibre|carb|fat))\.?( pcs?\b)?', ' ', n)) or n
    if n.isupper() and len(n) > 4 or n.islower(): n = case(n)
    else: n = ' '.join(case(w) if w.isupper() and len(re.sub('[^A-Z]', '', w)) > 3 and w.lower() not in CAPS else w for w in n.split(' '))   # Lays ONION
    n = squash(re.sub(r'(?i)\s+(pet|cbd|pch|tpk|jar|refill|sachet|zipper|mrp|new)$', '', n)); n = re.sub(r'(?i)\bpann+er\b', 'Paneer', n); n = re.sub(r"(?i)\blays\b", "Lay's", n)
    n = n[:1].upper() + n[1:]
    b = words(brand).split(); have = words(n)
    if b and (b[0] if len(b[0]) > 2 else ' '.join(b[:2])).rstrip('s') not in have.replace(' ', '') + ' ' + have: n = f'{brand} {n}'
    n = re.sub(r"(?i)\bhaldiram'?s?'?s?\b", "Haldiram's", n)
    return n if len(n) <= 64 else n[:64].rsplit(' ', 1)[0]

# ── shelves ─────────────────────────────────────────────────────────────────────────
# What a product is comes before what it is made of: cashew cookies are biscuits. (shelf, name, not when). First match wins.
NOTDRY = r'biscuit|cookie|\bbars?\b|chips|cracker'
SHELF = [
    ('Supplements', r'\bwhey\b|\bisolate\b|\bcasein\b|mass gainer|weight gainer|\bgainer\b|\bbcaa|\beaa\b|creatine|glutamine|pre.?workout|(plant|pea|soy|vegan|hemp|super) ?protein( powder|$)|protein (powder|mix|blend)|collagen|electral|\bors(l)?\b|oral rehydration|multivitamin|protinex|ensure\b|pediasure|resource high protein|nutrition powder|isopure', NOTDRY + r'|oats|muesli|atta|bread|pancake|curd|yogh?urt|chilla|cheela|dosa|idli|pasta|noodle|granola|wafer|peanut butter|spread|ready to drink|\bshake\b|shakes'),
    ('Biscuits', r'\bbiscuits?\b|\bcookies?\b|\bdigestives?\b|nutri ?choice|\brusks?\b|\bbikie?s\b|milk ?bikies', r'ice ?cream|protein powder|\bwhey\b|\bcake\b|milk ?shake|\bshake\b|spread|\bbutter$|flour|cone\b|cheesecake|namkeen|\bbars?\b|\bbread\b|cereal|muesli|granola|premix|dough|cookies? (and|n|&|.n.) cre'),
    ('Snacks', r'\b(protein|energy|granola|muesli|nutrition|nutri|breakfast|fibre|fiber|snack|oats?|nut|nuts|fruit|cereal|millet|date|dates|makhana|seeds?|crunch|crunchy)\b.*\bbars?\b|\bbars? (of|with) |yoga ?bar(?!.*(muesli|oats|peanut butter|granola|butter|flakes|wrap|pasta))|max protein(?!.*(chips|cookie|biscuit|chocos|oats))|ritebite|\b\d+ ?g protein bar', r'ice ?cream|\bshake\b|cold coffee|seeds mix|chocolate bar$|kitchen'),
    ('Nuts & seeds', r'(peanut|almond|cashew|hazelnut|nut|pistachio) ?butter|^(?!.*(cookie|biscuit)).*\btahini\b', r'chikki|cookie|biscuit|\bbars?\b|\bcups?\b|ice ?cream|oats|muesli|granola|chocolate wafer|bites|chips|sandwich|buttermilk'),
    ('Drink mixes', r'horlicks|bournvita|bourn vita|(?<!gold )(?<!energy )\bboost\b|complan|\bmilo\b|ovaltine|malted|\bmalt\b|\btang\b|rasna|rooh ?afza|roohafza|squash|glucon|glucose (powder|d)\b|drinking chocolate|cocoa powder|unsweetened cocoa|hot chocolate|instant coffee|coffee powder|filter coffee|nescafe (classic|gold|sunrise)|\bbru\b|(tea|coffee|chai|badam|thandai|milk ?shake|lassi|jal ?jeera|lemonade|nimbu pani|lemon|sharbat|shake|drink|kadha|kashayam|electrolyte|energy|moringa|matcha) (pre ?mix|mix|powder)|instant (tea|chai|energy)|\bsattu\b|drink mix|(rose|khus|kokum|mango|lemon|fruit|litchi) syrup|sharba[th]+|sherbet|haldi doodh|golden milk|\bcrush$|\bfast ?& ?up|enerzal|\breload\b', r'biscuit|cookie|chocolate bar|cereal|bites|chocos|flakes|ice ?cream|\bspread\b|butternut|pumpkin|soup|cake|chips|namkeen|paratha|atta'),
    ('Pickles & chutneys', r'\b(mayonnaise|mayo|ketchup|catsup|sauce|sauces|dressing|chutney|chutny|chatni|chutneys|pickles?|achaa?r|aachar|acchar|dip|dips|thokku|thecha|podi|gun ?powder|vinegar|salsa|hummus|humus|tapenade|tastemaker|puree|chilli oil|chili oil|chilli crisp|(ginger|garlic|tamarind|tomato|curry|masala|chilli|chili|coriander|mint|onion|laksa|thai|tandoori|biryani) pastes?|pastes? (ginger|garlic)|pesto|veginn?aise|vegann?aise|marinade|ranch|aioli|sandwich spread|pizza topping|relish|mustard sauce|dijon|kasundi|(yellow|honey|english) mustard|schezwan)\b', r'chips|crisps|nachos|puffs|biscuit|cracker|bhujia|namkeen|instant|cup noodles|kurkure|\blays\b|bingo|noodles?|pasta(?! sauce| & pizza)|oil$|seeds?$|\bin tomato sauce|baked beans|soup|chocolate sauce|\bsev\b|peanuts?$|makhana|wafers|popcorn|fries|momos?|mixture|khakhra|fish in|tuna|murukku|papad|rice$|poha|oats|stick|\bmix$|crostini|bhel|cold.?pressed|\bin olive|paratha|soup'),
    ('Noodles & pasta', r'\bnoodles?\b|toppoki|tteok|oodles\b|\bramen\b|\bramyun\b|\bpasta\b|macaroni|spaghetti|spagetti|\bpenne\b|fusilli|vermicelli|\bsemiya|\bsevai\b|seviyan|sewai|\bhakka\b|\bmaggi\b|yippee|yippy|wai ?wai|top ramen|pazzta|cuppa|lasagn|\budon\b|\bsoba\b|\bbuldak\b|knorr (soupy|chinese)', r'kheer|payasam|chips|namkeen|\bmasala ?-? ?(a|ae|e) ?-? ?magic|magic masala|coconut milk|cubes?|sauce$|(pasta|pizza|spaghetti|cooking) sauce|pasta masala|\bsoup$|khakhra|cookie|biscuit|seasoning|\bmix$|spice'),
    ('Soups & salads', r'\bsoups?\b|\brasam\b(?! powder)|shorba|\bbroth\b|\bsalad\b|bouillon|stock cubes?|cup.a.soup', r'chips|namkeen|noodle|dressing|masala$'),
    ('Biscuits', r'biscuits?\b|biscoff|bisc\b|cookies?\b|cookeez|crackers?\b|cracker|\brusks?\b|\bkhari\b|\bmarie\b|parle.?g\b|good ?day|bourbon|hide ?(&|and|n)? ?seek|\boreo\b|krack ?jack|\bmonaco\b|nice time|\btiger\b|50.?50|fifty.?fifty|milk ?bikis|bikis|jim ?jam|little ?hearts|treat (jim|croissant|creme|cream|o|orange|choco|burst)|\bdigestives?\b|dark ?fantasy|mom.?s magic|nan ?khatai|naankhatai|(cream|creme|chocolate|choco|vanilla|strawberry|orange|hazelnut) wafers?|wafers? (biscuit|roll|stick|cream|rolls|sticks)|wafer roll|short ?bread|shortcake|butter bake|nutri ?choice|\bbounce\b|happy happy|tea ?toast|\btoast\b(?!ed| crunch)|\btoastea\b|unibic|pure magic|\bfab\b|magix|\bbiscotti\b|20.?20|kreams|\bjeera (butter|bite)|bake ?rusk|butter ?cookies|snack ?bite cookies|\bkhara (biscuit|puff)|soup sticks|bread ?sticks?|monginis|\bmcvities|\bmacarons?\b|\bpuff pastry biscuit', r'ice ?cream|chips$|potato|banana|\bcake\b|tiger (balm|nut|prawn)|milk ?shake|\bshake\b|peanut butter|\bspread\b|bourbon (chicory|coffee)|french toast|oats|flour|premix|cheesecake|namkeen|whisky|whiskey|chocolate (toast|mousse)|melba|cone'),
    ('Sweets', r'mango bite|kac+h+a mango|kopiko|ice ?creams?|icecream|\bkulfis?\b|cornetto|sundae|frozen dessert|gelato|sorbet|choco ?bar|chocobar|cassat|\bcones?\b|popsicle|ice lickz|candy bar ice|magnum|gulab ?ja?mun|jamun|r[ao]s+[ao]?g[uo]l+[ao]h?s?\b|ra[sj]bhog|rasmalai|soa?n ?papdi|sohan|patisa|\blad+o+s?\b|\blad+u+s?\b|ladd?oos?|\bb[au]rfi\b|burfee|halwa|halva|chikki|gajak|rewari|revdi|jalebi|jilebi|\bpeda\b|pedha|\bpenda\b|kat+li|mysore ?pak|mysurpa|\bpak\b|\bcakes?\b|cup ?cakes?|cheesecake|muffins?|brownies?|pastry|pastries|donuts?|doughnuts?|croissants?|\bpayasam\b|kheer|rabri|rabdi|basundi|mishti|sandesh|sondesh|kalakand|milk cake|balushahi|badusha|ghevar|kaju (roll|pista|anjeer)|anjeer (roll|barfi)|puran ?poli|holige|obbattu|jag+ery|\bgur\b|shakkar|\bhoney\b|\bjams?\b|marmalade|\bpreserve\b|\bjelly\b|jellies|murabba|gulkand|\bcand(y|ies)\b|toffees?|lollipops?|eclairs|gumm(y|ies)|marshmallows?|custard|pudding|mousse|tiramisu|\bagar\b|mithai|petha|modak|anarsa|gujiya|chocolate (syrup|sauce|spread)|hazelnut (cocoa )?spread|nutella|cocoa spread|maple syrup|date syrup|(golden|pancake|caramel|strawberry|corn) syrup|mint(s|os)\b|polo\b|mentos|chewing gum|bubble ?gum|\bgum\b|imli|mukhwas|condensed milk|milkmaid|mithai mate|^((\w|&)+ ){0,4}(sugar|mishri|misri|bura|khand)( powder| cubes?| crystals?)?$|sugar (cubes?|crystals)|(brown|cane|white|powdered|crystal|icing|castor|caster|coconut|raw|palm) sugar|snickers ice|waffles?\b|gach+ak|tilgul|til patt?i|\bsyrup\b', r'\boats\b|muesli|granola|cereal|flakes|masala|protein powder|milk ?shake|\bcake (rusk|premix)|rice cakes?|drink|juice|\bcorn cakes|fish cake|honey (mustard|chilli|roasted|almond)|makhana|peanuts|cashews?$|almonds?$|khakhra|shikanji|soda|sharbat|cola|\bcoke\b|pepsi|sprite|lemon tea|green tea|raisins?$|aloo|yogh?urt|dahi|curd|\bshake\b'),
    ('Breakfast', r'\boats?\b|oatmeal|\bmuesli\b|musli|corn ?flakes?|wheat flakes|bran flakes|\bflakes\b|chocos\b|choco ?fills|\bgranola\b|\bcereals?\b|froot loops|cheerios|special k|\bpoha\b|\bupma\b|\bidl[iy]s?\b|\bdosas?\b|uttapam|uthappam|\bbatter\b|porridge|\bdal(ia|iya)\b|cerelac|nestum|pan ?cakes?|\bappam\b|puttu|dhokla|khaman|\bpongal\b|cheela|chilla|adai\b|\baval\b|health mix|ragi (malt|java)', r'cookie|\bbars?\b|chips|chivda|chiwda|chilli flakes|chili flakes|red chil|\bmix(ture)? namkeen|namkeen|bhujia|drink|coconut flakes|podi|chutney|\brice$|makhana|tikki|\bchi(a|kki)\b|almond flakes|flakes salt|bhel'),
    ('Drinks', r'\bmilk ?shakes?\b|\bshakes?\b|cold coffee|iced (tea|coffee)|ice tea|frappe|cold brew|latte|cappuccino|flavou?red milk|badam milk|kesar milk|milk drink|\bkool\b|juices?\b|nectar|\bdrinks?\b|beverage|\bcola\b|\bcoke\b|coca.?cola|\bsodas?\b|lemonade|frooti|maaza|mazza|\bslice\b(?! bread)|sprite|\bfanta\b|\bpepsi\b|limca|thums ?up|thumbs ?up|mirinda|7 ?up|mountain dew|\bappy\b|\bfizz\b|paper boat(?!.*(chikki|peanut|bar|crush|aloo|jar|thandai mix|namkeen|raisin|almond|cashew|dates))|jal ?jeera|jaljira|nimb(u|oo)( pani|z)?|shikanji|smoodh|coconut water|tender coconut|\bwater\b|bisleri|kinley|aquafina|oxycool|tata copper|\bcampa\b|lahori|red ?bull|monster energy|\bsting\b|hell energy|energy drink|gatorade|kombucha|smoothie|aam (panna|ras|pana)|\bb ?natural\b|\breal (fruit|activ|mango|orange|mixed|guava|litchi|cranberry|pomegranate|apple)|tropicana|\bbovonto\b|goli soda|\bbeers?\b|\bwines?\b|whisky|kingfisher|soy ?a? ?milk|almond (milk|drink)|oat (milk|drink)|green tea|\bteas?\b|\bcoffee\b|\bchai\b|tonic|ginger ale|\bfizzy\b|sparkling', r'chocolate bar|\bbars?\b|dairy milk|silk|candy|namkeen|chips|tikki|popsicle|bread|masala$|water ?chestnut|in water|nuts?$|chocolate$|makhana|snack|granola|cake'),
    ('Chocolates', r'dairy ?milk|cadbury (silk|temptations|celebrations|bournville|gems|fuse|perk|5)|temptations|bournville', r'biscuit|cookie|spread|drink|shake'),
    ('Chocolates', r'chocolates?\b|\bchoco|\bchoc\b|cadbury|dairy ?milk|5 ?star|kit ?kat|\bmunch\b|\bperk\b|snickers|\bgalaxy\b|bournville|\bgems\b|milky ?bar|ferrero|rocher|hershey|\btwix\b|\bmars\b|\bbounty\b|toblerone|\blindt\b|kinder|\bfuse\b|\bm&?m.?s\b|truffles?|\bcocoa\b|\bcacao\b|bar ?one|schmitten|\bpralines?\b', r'syrup|spread|almonds?$|raisins?$|peanuts?|milk$|cheese|yogh?urt|dessert'),
    ('Chips & namkeen', r'\bchips?\b|\bcrisps?\b|namkeens?|namkin|b[hu]+jiy?a|\bsev\b|\bmixture\b|chi[vw]da|chivada|che[vw]d[ao]|moorukku?l?u?|\bgarlic mix|chewda|kurkure|\blay.?s\b|\bbingo\b|mad angles|tedhe medhe|nach?os?\b|tortilla (chips|rounds)|\bwafers?\b|doritos|uncle chip+s|cheetos|gath?iya|ganth?iya|chakk?a?li|chakri|murukk?u|muruku|chekkalu|jantikalu|boondi|bundi|papads?|pappad|appalam|fryums|puff ?corn|\bcrax\b|corn rings|too ?yumm|mathri|mat+hi|shakk?ar ?para|shankarpali|namak ?para|nimki|navrat[ta]?an|khat+a ?(meet+ha|mitha)|\bshev\b|kod[iu]?bale|nippattu|maddur|math?eri|kettle studio|bhel ?puri|cheezi|onion rings|cream (&|and|n) onion|pop ?rings|aloo lac+ha|farsan|farsan|papdi|\bbhel\b|\bstix\b|pringles|pellets|fried (moong|dal)|(moong|mung|chana|masala) (dal|daal) ?(namkeen|fried|masala)?$|all in one|cornitos|nut ?cracker|dal ?moth|dalmoth|kachri|far ?far|bhakarwadi|bakarwadi|\bpuffs?\b|\brings\b|jhal ?muri|chanachur|chatkeens|fulwadi|phulwadi|panchrat[ta]?an|kara ?boondi|ribbon pakoda|soya sticks|\bsticks?\b|khakhra chips|chatpata|chat ?pata|takatak|yumitos|natkhat|cheese balls?|cheeslings|cheezlings|tangles|shing|hing jeera peanuts', r'popcorn|pop ?corn|chocolate|curry|puff pastry|makhana|phool|oats|flour|\batta\b|besan|fish|paneer|chicken|mozzarella|cheese sticks?|cinnamon|frozen|\braw\b|boiled|organic (moong|chana)|unpolished|corn chips flour|vegetable'),
    ('Snacks', r'pop ?corn|act ?(ii|2)\b|\bsamosas?\b|kachoris?|nuggets?|french ?fries|\bfries\b|\btikki(s)?\b|cutlets?|\bpat+(y|ies)\b|\bmomos?\b|dim ?sum|pakoda|pakora|spring rolls?|\brolls?\b|\bburgers?\b|\bpizzas?\b|smileys|\bhash ?browns?\b|potato (bites|shots|wedges|pops)|cheese (shots|pops|poppers|fingers|sticks?)|\bvadas?\b|\bsandwich(es)?\b|\bwraps?\b|makhana|phool|fox ?nuts?|puffed|murmura|rice cakes?|quinoa puffs|snacks?\b|chaat|\bkhakhras?\b|\bthepla\b|jowar puffs|\bbites\b|bhutta|manchurian|dal ?wada|bhajiya|falafel|\bkhak+h?ra\b', r'flour|\batta\b|masala$|chutney|\bbread\b|sandwich (spread|bread)|\bcurry\b'),
    ('Main dishes', r'(paneer|chicken|mutton|egg|soya|veg|mushroom|dal|daal|kadhai|kadai|prawn|fish|butter|shahi|tikka|malai|matar|mutter|palak|chole|chana|channa|rajma|aloo|navratan|navrattan|handi|lab+adar|lababdar) .*(masala|makh?ani|curry|korma|kurma|gravy|tikka|jalfrezi|do pyaza|kofta|lab+adar|lababdar|handi|bhurji|sabzi|tadka|fry|raseela|bharta)\b|\bcurry\b|curries|makh?ani|\bbiryani\b|\bbiriyani\b|\bpulao\b|\bpulav\b|\bkhichdi\b|khichadi|\bchole\b|\bchhole\b|palak paneer|pav bhaji|\bsambh?ar\b|bharta|\bkofta\b|\bkorma\b|\bfried rice\b|(lemon|tamarind|curd|tomato|jeera|schezwan) rice|bisi ?bele|\bgravy\b|undhiyu|ready to eat|\bmeals?\b|\bthali\b|dal tadka|dal fry|rajma (masala|chawal|rice)|pindi|\bkadhi\b|sarson|\bsaag\b|avial|poriyal|\bmisal\b|\bdaal? chawal|kuzhambu|kulambu|biriyani', r'masala (powder|mix)|powder|flavou?r|spice|basmati|\bmix$|\bleaves\b|chips|paste'),
    ('Dairy', r'\bmilks?\b|toned|(?<!haldi )\bdoodh\b|\btaa?za\b|\bcurds?\b|\bdahi\b|yogh?urts?|yoghourt|\bpaneer\b|\bcheese\b|cheddar|mozzarella|parmesan|gouda|\bfeta\b|\blassi\b|chaas|ch+ach+|chaach|buttermilk|butter milk|\bkhoa\b|\bkhoya\b|\bmawa\b|shrikhand|whitener|amul masti|(fresh|whipping|dairy|cooking|low fat|sour) cream|\bkefir\b|\bskyr\b|\bquark\b|ricotta|nestle everyday|everyday (dairy|milk|whitener)|shrikand|amulya|\bamrakhand\b|probiotic|\bmoti\b|\bgoodlife\b', r'bean curd|temp(eh|ayy)|coconut|\bbread\b|pizza|seeds|spice|masala|paratha|\bmix\b|samosa|naan|kulcha|flavou?r(ed)? (chips|puffs)|\bpuffs\b|rings'),
    ('Eggs & meat', r'\beggs?\b|chicken|\bpork\b|\bbeef\b|\bbuffalo meat|\bfish\b|prawns?|shrimps?|mutton|sausages?|salami|\bham\b|bacon|\btuna\b|salmon|sardines?|mackerel|kebabs?|kababs?|seekh|\bmeat\b|pepperoni|anchov|surimi|\bcrab\b|squid|\bbasa\b', r'masala|powder|noodle|eggless|flavou?r|eggplant|seasoning|\bspice'),
    ('Grains', r'\bbreads?\b|\bpav\b|\bpao\b|\bbuns?\b|\bloaf\b|\bbagels?\b|\bpitas?\b|\bkulchas?\b|\bnaa?ns?\b|\bbhakri\b|\brotis?\b|chapath?i|chapatt?i|phulka|\bpar(a|o)th?t?has?\b|parathas?|parotta|porotta|\bpuris?\b|\bpooris?\b|tortillas?|\batta\b|\ba+ta+\b|\bflours?\b|\bmaida\b|\brice\b|basmati|rozana|\brava\b|\bsuji\b|\bsooji\b|semolina|millets?\b|quinoa|\bragi\b|\bjowar\b|\bbajra\b|amaranth|rajgira|\bbarley\b|\bjau\b|sabudana|sago|couscous|\bwheat\b|kodo|foxtail|\bsamak\b|vrat|buckwheat|kuttu|singhara|sour ?dough|corn ?starch|corn ?flour|arrowroot|focaccia|pizza base', r'bran oil|besan|gram flour|masala$|butter$|\bpapad'),
    ('Fats & oils', r'\boils?\b|\bghee\b|\bgee\b|vanaspati|margarine|\bbutter\b|buttery|\bdalda\b|table spread|nutralite|shortening|\blard\b', r'popcorn|scotch|\bbeans?\b|\bin (olive|sunflower|vegetable) oil|in oil|choco|spread$|\bbik'),
    ('Nuts & seeds', r'\balmonds?\b|\bbadam\b|cashews?|cashewnuts?|\bkaju\b|walnuts?|akhrot|pistachios?|\bpista\b|peanuts?|groundnuts?|moongfali|mungfali|\bseeds?\b|\bchia\b|\bflax\b|\balsi\b|\btil\b|sesame|\bnuts?\b|macadamia|hazelnuts?|pecans?|\bmix(ed)? (dry ?fruits?|nuts)|trail mix|dry ?fruits?|desiccated coconut|dessicated coconut|coconut (powder|flakes)|copra', r'cumin|mustard|fennel|coriander|jeera|poppy'),
    ('Fruit', r'\bdates?\b|khaj[ou]o?r|raisins?|kis+h?mis+h?|\bfigs?\b|anjeer|apricots?|prunes?|cranberr(y|ies)|blueberr(y|ies)|berries|(dried|dehydrated|freeze.?dried|frozen|fresh|organic|raw|ripe) (mango(es)?|fruits?|kiwi|pineapple|strawberr(y|ies)|apple|banana|amla|papaya)|\bmango(es)?\b|\bpulp\b|\bamla\b|\bavocados?\b|\bapples?\b|\bbananas?\b|strawberr(y|ies)|\bpineapple\b|pomegranate|\bjackfruit\b|\bkokum\b|coconut|aam papad|fruit leather', r'syrup|flavou?r|curd|yogh?urt|dahi'),
    ('Dal & beans', r'\bbesan\b|gram flour|\bsoya\b|soya ?chunks|\bsoy\b|nutrela|\bdals?\b|\bdaals?\b|\bdhal\b|\brajma\b|\bchana\b|\bchanna\b|\bchole\b|\bmoong\b|\bmung\b|\bmasoor\b|\btoor\b|\btuvar\b|\barhar\b|\burad\b|lentils?|chick ?peas?|\bbeans?\b|kidney beans?|\blobia\b|\btofu\b|bean curd|\btemp(eh|ayy)\b|\bpeas\b|\bmatki\b|sprouts|\bkabuli\b', r'coffee|cocoa beans|vanilla'),
    ('Vegetables', r'mushrooms?|sweet ?corn|\bspinach\b|\bpalak\b|vegetables?|\btomato(es)?\b|\bolives?\b|jalapenos?|gherkins?|\bpotato(es)?\b|\bcarrots?\b|\bbroccoli\b|kimchi|\bgarlic\b|\bonions?\b|\bginger\b|\bseaweed\b|\bcapsicum\b|\bmethi\b|\bmoringa\b|baby ?corn', r'powder|masala|flavou?r|seasoning'),
]
CATS = [('Drinks', r'en:(beverages|juices|sodas|carbonated|soft-drinks|waters|teas|coffees|energy-drinks)'), ('Noodles & pasta', r'noodles|pasta|vermicelli'), ('Biscuits', r'biscuit|cookies|crackers|rusks'), ('Grains', r'breads|flours|rices'), ('Chocolates', r'chocolate'), ('Sweets', r'candies|confection|sweets|ice-cream|desserts|cakes|honey|jams'),
        ('Dairy', r'milks|cheeses|yogurt|dairies|curd|paneer'), ('Breakfast', r'breakfast|oats|muesli|flakes|granola|cereals'), ('Chips & namkeen', r'crisps|chips|namkeen|salty-snacks|appetizers'), ('Nuts & seeds', r'nuts|seeds'), ('Pickles & chutneys', r'sauces|condiments|pickles|ketchup'), ('Fats & oils', r'oils|fats|butters|ghee'), ('Main dishes', r'meals|dishes'), ('Eggs & meat', r'meats|eggs|seafood|fishes'), ('Snacks', r'snacks')]
SPICY = r'spice|cinnamon|cannelle|pepper|merica|mustard ground|curry leaves|clove|cardamom|nutmeg|anise|masala|powder|turmeric|cumin|coriander|leaves'
ICE = r'havmor|\barun\b|baskin|cream ?bell|dinshaw|kwality|vadilal|naturals\b|\bnic\b|hangyo|top.?n.?town|walls\b|wall.s|giani|go zero|noto\b|minus ?30|london dairy|aamras'
def shelf(low, tags, d, skip=()):
    low = re.sub(r'yoga ?bars?\b', 'yogabar', low)
    if re.search(r'lactogen|\bnan ?(pro|excella|optipro)|similac|infant|aptamil|dexolac|nestogen', low): return 'Supplements'     # baby formula is not rated by grown-up rules
    if re.search(r'\b(everest|mdh|badshah|eastern|aachi|sakthi|suhana|catch|pushp|goldiee|rasoi magic|rasol magic|ciba|zoff|shan)\b', low) and re.search(r'mas+ala|mqsala|spice|\bmix\b|rasoi|rasol', low) and not re.search(r'noodle|chips|papad|oats|peanut|cashew|\btea$|dosa|idl[iy]|upma|health|vada|bajji|bonda|jamun|badam|payasam|kheer|drink|roasted|dhokla|cake', low) and d['fat'] < 26 or re.search(r'(tea|chai|milk|raita|biryani|pulao) masala$', low) and d['fat'] < 26: return 'Spices'
    if d['protein'] >= 60 and not re.search(r'soya|egg|gelatin|fish|prawn|gluten', low): return 'Supplements'
    # Powders that are mostly protein, whatever their flavour is called.
    if d['protein'] >= 42 and re.search(r'protein|protien|proten|\biso|plant|yeast|\bpea\b|nutrition', low) and not re.search(r'soya? ?(chunk|bean|granule)|chips|\bbars?\b|cookie|puffs|atta|besan|flour|paneer|jerky|bites|peanut|oats|muesli', low): return 'Supplements'
    for c, r, no in SHELF:
        if c not in skip and re.search(r, low) and not re.search(no, low):
            fat, mass, sugar = d['fat'], d['protein'] + d['carb'] + d['fat'], d['sugar'] or 0
            if fat >= 95: return 'Fats & oils'
            if c == 'Chips & namkeen' and fat < 8 and re.search(r'\b(dal|daal|dhal+)\b', low) and not re.search(r'papad|namkeen|chips|fryum|fried|masala|puff', low): return 'Dal & beans'
            if c == 'Drink mixes' and fat > 30: continue
            if c == 'Nuts & seeds' and sugar > 25 and not re.search(r'butter', low): return 'Chocolates' if re.search(r'choc|cocoa', low) else 'Sweets'
            if c == 'Fruit' and fat > 8 and d['carb'] > 45 and sugar > 15: return 'Biscuits' if d['kcal'] > 420 else 'Sweets'
            if c == 'Fruit' and re.search(r'coconut (milk|cream)|coco en poudre', low) and fat > 12: return 'Fats & oils'
            if c == 'Grains' and fat >= 20 and d['kcal'] > 440 and not re.search(r'paratha|puri|poori|bread|naan', low): return 'Chips & namkeen'
            if c == 'Snacks' and re.search(r'sandwich', low) and d['carb'] > 55 and d['kcal'] > 420: return 'Biscuits'  # a cream sandwich
            if c == 'Fats & oils' and d['carb'] > 15 or c == 'Fruit' and fat > 10 and not re.search(r'coconut|avocado', low) or c == 'Vegetables' and d['kcal'] > 180: continue
            if c == 'Dairy' and d['kcal'] > 400 and d['carb'] > 35 and not re.search(r'powder|whiten|everyday|cream|milkmaid', low): continue
            if c == 'Fruit' and re.search(ICE, low) and 3 < fat < 26 and d['carb'] > 12: return 'Sweets'
            if c == 'Dairy' and fat > 75: return 'Fats & oils'                                                          # ghee under a milk brand
            if c == 'Main dishes' and mass > 45 and re.search(r'masala|curry|powder', low) and fat < 26: return 'Spices'  # the spice mix for the dish
            if c == 'Dal & beans' and d['fat'] >= 12 and not re.search(r'tofu|soy', low): return 'Chips & namkeen'     # fried and salted
            if c == 'Main dishes' and d['protein'] + d['carb'] + d['fat'] > 62: continue                                # a dry mix or a snack with a dish's name
            return c
    if d['fat'] >= 85: return 'Fats & oils'
    if re.search(ICE, low) and 90 < d['kcal'] < 360 and 3 < d['fat'] < 26 and d['carb'] > 12: return 'Sweets'
    if d['kcal'] > 440 and d['fat'] > 18 and 25 < d['carb'] < 68 and d['sugar'] is not None and d['sugar'] < 12 and (d['sodium'] or 0) > 250: return 'Chips & namkeen'
    if d['kcal'] > 380 and (d['sugar'] or 0) > 45: return 'Sweets'
    return next(('Spices' if c == 'Pickles & chutneys' and re.search(SPICY, low) and d['fat'] < 26 else c for c, r in CATS if c not in skip and re.search(r, tags)), 'Packaged')

SPICE = r'masala|seasoning|peri ?peri|spices?\b|\b(chill?i|chilly|mirchi?|haldi|turmeric|jeera|cumin|coriander|dhaniya|dhania|garam|pepper|hing|asafoetida|saunf|fennel|ajwain|amchur|dry mango|ginger|garlic|onion|cinnamon|cardamom|elaichi|clove|methi|fenugreek|mustard|paprika|kitchen king|sambar|sambhar|rasam|curry) (powder|seeds?|leaves|dal|whole)\b|oregano|chill?i flakes|\bhing\b|asafoetida|mustard \(?(seeds?|rai|big|small)|\brai\b|kas[ou]+ri methi|black pepper|pepper (whole|corns?)|(^| )(jeera|haldi|dhania|ajwain|saunf|elaichi)$|\bsalt$|table salt|rock salt|pink salt|black salt|iodi[sz]ed salt|magic'
NOT_SPICE = r'noodle|oats|penne|pazzta|pasta|macaroni|chips|crisp|stix|munch|kurkure|curlz|balls|\bsev\b|murmura|flavou?r|papad|peanut|cashew|kaju|almond|badam|makhana|mathri|boondi|puri|khakhra|banana|corn|namkeen|mixture|bhujia|biscuit|cookie|cracker|chakli|murukku|popcorn|sticks?|rings|wafer|soup|tea\b|chai|milk|drink|chaas|buttermilk|nuts?\b|chana|dal\b|moong|puffs?|chivda|lays|bingo|rusk|toast|bread|butter|cheese|paneer|chocolate|pickle|chutney|sauce|ketchup|mayo|paste|upma|poha|rice|idli|dosa|vada|khichdi|crax|yumm|rolls?|bites|triangles|tortilla|nachos|soya|oil$|angles|patt?ies|paratha|snack|fries|dip|ramen|foodles|thins|peas|sweet|matar|katori|straws|protein'
NOTFOOD = r'shampoo|\bsoap\b|tooth ?paste|face ?wash|body ?wash|dog food|cat food|pedigree|whiskas|drools|incense|agarbatti|deodorant|detergent|moisturi[sz]|sunscreen|hair oil|lip balm|\btablets?\b|capsules?|\bsyrup ip\b|cough'
FOREIGN = r'\b(au|aux|et|avec|sans|mit|und|ohne|con|sin|senza|della|poudre|sucre|lait|fromage|pain|biscuits aux|saveur|wasser|eau|leche|agua|avena|galletas|naturel|creme de|jus|miel|riz|pate|huile|beurre|boules|haricots|cinq|poulet|chocolat|noires?|raisin blanc|flocon|korniszony|schokolade|chokoladebar|schwarzer|diepvries|tavuk|sugo|brebis|rahmjoghurt?|joghurt|barritas|frutos|rojos|secos|arroz|roso|kury|intero|cocco|gelifies|bonbons|bombones|dragees|syltede|cacahuete|arachide|feuilles|biscoito|extrafino|bolacha|queso|milder|dunkle)\b'
# A dry food cannot be mostly water. These hold the numbers for one serving, or for one piece, on the per-100 g line.
DRYSHELF = {'Biscuits': 330, 'Chips & namkeen': 290, 'Chocolates': 330, 'Nuts & seeds': 280, 'Fats & oils': 260, 'Supplements': 200, 'Drink mixes': 170}
DRY = r'\batta\b|\bflour\b|\bmaida\b|\brava\b|\bsuji\b|\bsooji\b|\bbesan\b|basmati|\boats\b|muesli|\bflakes\b|granola|chocos|soya ?chunks|\bpoha\b|jaggery|\bsugar\b|vermicelli|\bdates\b|raisins|khajoor|toffee|candy|chikki|soan papdi|protein bar|energy bar|quinoa|millet|\bdal\b|\brajma\b|\brice\b|makhana|popcorn|khakhra|\bbars?\b|premix|honey|\bjam\b|cereal|barfi|laddu|ladoo|\bkatli\b|\bpeda\b|spread|pasta|macaroni'
WET = r'cooked|ready|instant (rice|poha)|boiled|\btofu\b|fried rice|lemon rice|curd rice|jeera rice|biryani|pulao|overnight|drink|shake|juice|\bmilk\b|syrup|batter|fresh|dal (makhani|tadka|fry)|makhani|curry|masala|porridge|khichdi|idli|upma|\bcanned\b|ice ?cream|ice ?lolly|popsicle|ice candy|kulfi|pudding|kheer|cut|dip|\bbread\b|roti|chapati|paratha|jelly|sugar ?free|diet|low|lite|light|zero|no (added )?sugar|unsweetened|less|sandwich|salad|smoothie|yogh?urt|dessert|cake|soup'
SAUCY = r'ketchup|sauce|syrup|\boil\b|vinegar|dressing|honey|ghee|mayo|dip\b|paste|pickle|chutney|ice ?cream|\bcone\b|kulfi|dessert|curd|dahi|yogh?urt|\bcup\b'
POWDER = r'powder|\bmix\b|pre ?mix|squash|concentrate|whitener|condensed|milkmaid|dried|sachet|granules|instant|tea bags?|leaves|beans?$|horlicks|bournvita|boost\b|complan|glucon|tang\b|syrup|crush|paneer|cheese|khoa|khoya|mawa'
DRINK = r'\bmilk\b|toned|taaza|juice|\bdrink\b|\bcola\b|\bsoda\b|water|\blassi\b|chaas|ch+ach|chaach|buttermilk|butter milk|shake|beer|wine|cold coffee|iced tea|frooti|maaza|sprite|fanta|pepsi|limca|thums|coca|energy|nectar|smoodh|\bkool\b'
SALTY = r'soup|masala|seasoning|noodle|sauce|ketchup|pickle|achar|chips|crisps|namkeen|bhujia|papad|cheese|sev\b|mixture'
SODIUM = {'Biscuits': 1600, 'Chips & namkeen': 3000, 'Chocolates': 700, 'Dairy': 2200, 'Sweets': 1100, 'Grains': 1500, 'Breakfast': 2200, 'Snacks': 2500, 'Fruit': 1500, 'Nuts & seeds': 1800, 'Drink mixes': 3500, 'Main dishes': 1800, 'Fats & oils': 1500, 'Eggs & meat': 2500, 'Dal & beans': 2000, 'Vegetables': 3000, 'Packaged': 4000, 'Noodles & pasta': 4000, 'Soups & salads': 9000}
SERVE = {'Biscuits': 25, 'Chips & namkeen': 30, 'Chocolates': 25, 'Dairy': 100, 'Sweets': 40, 'Grains': 50, 'Breakfast': 40, 'Snacks': 40, 'Fruit': 30, 'Nuts & seeds': 30, 'Drink mixes': 20, 'Main dishes': 150, 'Fats & oils': 10, 'Eggs & meat': 100, 'Dal & beans': 30, 'Vegetables': 80, 'Pickles & chutneys': 15, 'Noodles & pasta': 70, 'Soups & salads': 15, 'Supplements': 33, 'Spices': 5}


def num(v):
    try: x = float(v)
    except (TypeError, ValueError): return None
    return x if x == x and x >= 0 else None
def fits(at, kc): return abs(at - kc) <= max(14, .16 * kc)

def read(p, why):
    """One product, checked. None when its numbers cannot be right."""
    q = lambda k: num(p['n'].get(k)); raw = p.get('product_name') or ''
    d = {k: q(v) for k, v in G.items()}; kc = q('energy-kcal'); kj = q('energy-kj') or q('energy')
    if None in (d['protein'], d['carb'], d['fat']): why['numbers missing'] += 1; return None
    if len(raw.strip()) < 3 or not re.search(r'[A-Za-z]{3}', ascii(raw)): why['no readable name'] += 1; return None
    for k, v in M.items(): x = q(v); d[k] = None if x is None else x * 1000
    at = 4 * d['protein'] + 4 * d['carb'] + 9 * d['fat']; mass = d['protein'] + d['carb'] + d['fat']; fi = d['fibre'] or 0
    alcohol = (q('alcohol') or 0) * 5.5
    if mass > 101.5: why['more than 100 g in 100 g'] += 1; return None
    # Energy has to follow from protein, carbs and fat. Some labels leave fibre out of the carbs, some count it at half; kJ typed as kcal can be undone.
    ok = lambda e: e is not None and any(fits(a, e) for a in (at + alcohol, at + 2 * fi, at - 2 * fi, at - 4 * fi))
    if not ok(kc): kc = kc / 4.184 if kc and ok(kc / 4.184) else kj / 4.184 if kj and ok(kj / 4.184) and (kc or 0) < 1 else at if kc is None and kj is None and at > 0 else None
    if kc is None or kc > 905: why['energy does not fit'] += 1; return None
    if kc < 1 and mass < .3 and not re.search(r'water|soda|cola|zero|diet|tea|coffee|coke|drink|sugar ?free|salt|bisleri|kinley|aquafina|oxycool|copper|\bpani\b|\bjal\b|evocus|thums|pepsi|sprite|red bull|monster', raw.lower()): why['all zero'] += 1; return None
    d['kcal'] = kc
    if (d['sat'] or 0) > d['fat'] + .3 or (d['sugar'] or 0) > d['carb'] + .5: why['part bigger than the whole'] += 1; return None

    brand = brand_of(p.get('brands')); name = title_of(raw, brand); low = name.lower(); tags = p.get('categories_tags') or ''; ing = (p.get('ingredients_text') or '').lower(); home = p['code'].lstrip('0').startswith('890')
    if re.search(NOTFOOD, low): why['not food'] += 1; return None
    if not home and (re.search(FOREIGN, low) or len(p.get('countries_tags', '').split(',')) > 25): why['not an Indian label'] += 1; return None
    if len(words(name).replace(' ', '')) < 3: why['no readable name'] += 1; return None
    # Thums Up and Frooti are products; "Britannia" alone could be anything, so only its barcode finds it.
    vague = words(name) == words(brand) and shelf(low, '', d) == 'Packaged'

    # ── slips of the pen ──
    if (d['sodium'] or 0) > 40000: d['sodium'] = None                              # milligrams typed as grams, and more
    if d['sodium'] is not None and 0 < d['sodium'] < 20 and at > 60 and re.search(SALTY, low): d['sodium'] = d['sodium'] * 1000 if d['sodium'] <= 9 else None
    elif d['sodium'] is not None and 0 < d['sodium'] < 2 and at > 60: d['sodium'] = None
    for k, top in (('trans', 8), ('chol', 400), ('iron', 60), ('calcium', 2500), ('potassium', 5000), ('magnesium', 900), ('zinc', 60), ('vitc', 2000)):
        if (d[k] or 0) > top: d[k] = None
    if d['trans'] is not None and d['trans'] > d['fat'] + .1: d['trans'] = None
    if (d['fibre'] or 0) > d['carb'] + 35 or (d['fibre'] or 0) > 60 and not re.search(r'husk|isabgol|psyllium|fibre|fiber|seeds?|chia|konjac', low): d['fibre'] = None
    if d['added'] is not None and d['sugar'] is not None and d['added'] > d['sugar'] + .5: d['added'] = d['sugar']
    if (d['mufa'] or 0) + (d['pufa'] or 0) + (d['sat'] or 0) > d['fat'] * 1.1 + .5: d['mufa'] = d['pufa'] = None
    # Glucose powders give their dextrose as carbohydrate and 0 g of sugar.
    if (re.search(r'glucon|glucose|dextrose', low) or re.match(r'\W*(dextrose|glucose)', ing)) and d['carb'] > 80 and (d['sugar'] or 0) < d['carb'] * .5: d['sugar'] = d['added'] = d['carb']

    spice = d['fat'] < 26 and re.search(SPICE, low) and not re.search(NOT_SPICE, low) and mass > 30 and ((d['sodium'] or 0) > 2500 or (d['fibre'] or 0) >= 12 or re.search(r'condiments|spices|salts', tags) or re.search(r'powder|seeds?\b|whole|spice|season|\bmix\b|flakes|salt$|masala$', low))
    cat = 'Spices' if spice or re.search(r'\bsalt$|(table|rock|pink|black|iodi[sz]ed|sea|himalayan) salt$', low) and mass < 5 else shelf(low, tags, d)
    if cat == 'Packaged' and re.search(r'powder|masala|season|spice', low) and mass < 25: why['one serving as 100 g'] += 1; return None
    if cat == 'Main dishes' and kc > 330: why['a dish that cannot hold so much energy'] += 1; return None
    if cat == 'Spices' and mass > 5 and kc < 100: why['one serving as 100 g'] += 1; return None

    qty = (p.get('quantity') or '').lower(); ss = (p.get('serving_size') or '').lower(); wet = re.search(SAUCY, low); powder = re.search(POWDER, low)
    liquid = bool(re.search(r'\d\s*(ml|l|ltr|litre|liter)s?\b', qty + ' ' + ss + ' ' + raw.lower())) and not wet
    ml = kc < 140 and not powder and (cat == 'Drinks' or liquid and cat in ('Dairy', 'Drink mixes', 'Packaged', 'Nuts & seeds', 'Fruit', 'Chocolates') or cat == 'Dairy' and bool(re.search(DRINK, low)) and not wet)
    if ml and cat in ('Packaged', 'Nuts & seeds', 'Fruit', 'Drink mixes', 'Chocolates'): cat = 'Drinks'
    if cat == 'Drinks' and not ml:
        if liquid and not powder and kc < 330: why['one serving as 100 g'] += 1; return None
        cat = 'Drink mixes' if d['fat'] < 22 and (powder or re.search(r'\btea\b|coffee|chai|shake|\bcrush\b|cocoa|drink', low)) else shelf(low, tags, d, ('Drinks',))
    if cat == 'Drink mixes' and 140 <= kc < 250 and not powder and not re.search(r'tea|coffee|chai|sharbat|crush', low): why['one serving as 100 g'] += 1; return None
    if cat == 'Drink mixes' and kc < 140 and not re.search(r'tea|coffee|chai|squash|syrup|electro|fast ?& ?up|enerzal|bru\b|nescafe|cocoa', low): why['one serving as 100 g'] += 1; return None
    low_ok = re.search(WET, low) or ml
    if cat in DRYSHELF and kc < DRYSHELF[cat] and not (cat == 'Drink mixes' or cat == 'Fats & oils' and re.search(r'lite|light|low|spread', low) or cat == 'Nuts & seeds' and re.search(r'milk|coconut|fresh', low) or cat == 'Chips & namkeen' and re.search(r'bhel|frozen', low) or cat == 'Supplements'): why['one serving as 100 g'] += 1; return None
    if not low_ok and re.search(DRY, low) and kc < 250 and mass < 62: why['one serving as 100 g'] += 1; return None
    if cat == 'Supplements' and mass < 45 and not ml and not re.search(r'bcaa|eaa|creatine|electro|\bors|water|collagen|pre.?workout|glutamine', low): why['one serving as 100 g'] += 1; return None
    if cat == 'Noodles & pasta' and mass < 55 and not re.search(r'fresh|udon|cooked|ready|hakka|cup', low): why['one serving as 100 g'] += 1; return None
    if cat == 'Sweets' and mass < 15 and not re.search(r'sugar ?free|zero|jelly|diet|gum|no sugar|low', low): why['one serving as 100 g'] += 1; return None
    if cat == 'Dairy' and re.search(r'\bcheese\b|paneer', low) and kc < 130 and not re.search(r'low|lite|light|cottage|skim|protein|yogh?urt|cream cheese', low): why['one serving as 100 g'] += 1; return None
    if cat == 'Fats & oils' and re.search(r'\boil\b|ghee', low) and kc < 700: why['one serving as 100 g'] += 1; return None
    if cat == 'Dairy' and re.search(r'butter$', low) and d['fat'] > 60: cat = 'Fats & oils'

    # ── values a shelf rules out: not known is better than wrong, the rating then uses a typical amount and says so ──
    if (d['sodium'] or 0) > SODIUM.get(cat, 1e9): d['sodium'] = None
    # A 0 is often just an empty box on the form: chips are salted, and no fat is free of saturated fat.
    salted = cat in ('Chips & namkeen', 'Pickles & chutneys', 'Main dishes', 'Soups & salads', 'Biscuits') or cat == 'Noodles & pasta' and re.search(r'maggi|instant|masala|ramen|yippee|cup|ching|wai|korean', low)
    if d['sodium'] == 0 and salted and not re.search(r'unsalted|no (added )?salt|salt ?free|without salt|vinegar|sweet|mustard oil', low): d['sodium'] = None
    if d['sat'] is not None and (d['sat'] == 0 and d['fat'] > 6 or cat == 'Fats & oils' and d['sat'] < 30 and re.search(r'ghee|coconut|\bbutter\b', low) and d['fat'] > 70 and not re.search(r'lite|light|spread', low)): d['sat'] = None
    if cat in ('Grains', 'Dal & beans', 'Eggs & meat', 'Vegetables') and (d['sugar'] or 0) > 40: d['sugar'] = d['added'] = None
    if ml and (d['sodium'] or 0) > 1000: d['sodium'] = None                        # 3 g of sodium in 100 ml of flavoured milk is a typing slip
    if (d['sodium'] or 0) > 16000 and cat != 'Spices' and cat != 'Soups & salads': d['sodium'] = None
    free = re.search(r'sugar ?free|no (added )?sugar|zero|diet|unsweet|stevia|0% ?(added )?sugar|without sugar|sugarless|no refined', low + ' ' + ing[:200]) or 'W' in ''.join(k for k, r in TAGS if ing and re.search(r, ing))
    if d['sugar'] is not None and not free and (cat in ('Chocolates', 'Sweets') and d['sugar'] < 3 and d['carb'] > 40 or cat == 'Drinks' and d['sugar'] < .3 and d['carb'] > 6 or cat == 'Drink mixes' and d['sugar'] == 0 and d['carb'] > 60): d['sugar'] = d['added'] = None
    if re.search(r'\bhoney\b|jaggery|\bgur\b|\bsugar\b', low) and cat == 'Sweets' and d['carb'] > 70 and (d['sugar'] is None or d['sugar'] < 40) and not free: d['sugar'] = d['added'] = d['carb']
    if cat == 'Fruit' and d['added'] is None and not re.search(r'sweeten|candied|coated|glazed|syrup|sugar|honey', f'{low} {ing}'): d['added'] = 0   # dried fruit's sugar is its own unless the pack says otherwise

    m = re.search(r'([\d.]+)\s*(g|gm|gms|gram|grams|ml)\b', ss); grams = num(m.group(1)) if m and m.group(1).count('.') < 2 and m.group(1) != '.' else num(p.get('serving_quantity'))
    if not grams or not 2 <= grams <= 500 or ml and grams < 60:
        m = re.search(r'([\d.]+)\s*(g|gm|gms|ml)\b', qty); t = num(m.group(1)) if m and m.group(1).count('.') < 2 and m.group(1) != '.' else 0
        grams = t if ml and 100 <= t <= 350 or not ml and 8 <= t <= 60 and cat not in ('Pickles & chutneys', 'Fats & oils', 'Spices') else 200 if ml else SERVE.get(cat, 30)
    fl = ''.join(k for k, r in TAGS if ing and re.search(r, ing)); fl += 'U' if (p.get('nova_group') or '')[:1] == '4' else ''
    return dict(code=p['code'], name=name, vague=vague, brand=brand, cat=cat, ml=ml, grams=grams, flags=fl, d=d, scans=num(p.get('unique_scans_n')) or 0, home=home, known=sum(v is not None for v in d.values()), when=num(p.get('last_modified_t')) or 0)

MAIN = (('kcal', 12), ('protein', 1.5), ('carb', 4), ('fat', 2))
def alike(a, b, k=1): return all(abs(a['d'][n] - b['d'][n]) <= k * max(lo, .1 * a['d'][n]) for n, lo in MAIN)
def same(a, b):
    """Close enough that one entry can stand for both packs."""
    return alike(a, b) and all(a['d'][n] is None or b['d'][n] is None or abs(a['d'][n] - b['d'][n]) <= max(lo, .3 * a['d'][n]) for n, lo in (('sugar', 4), ('sat', 2), ('sodium', 90)))
def key(x): return ' '.join(sorted({w[:-1] if len(w) > 4 and w.endswith('s') else w for w in words(x['name']).split()} - {'the', 'and', 'with', 'of', 'original', 'new', 'flavour', 'flavor', 'flavoured', 'india', 'pack', 'premium', 'indian'})) + ('|ml' if x['ml'] else '')

def packs(path):
    """-> (products to show, products found by barcode only, {barcode: product it is the same as}, counts of what was left out)"""
    why = collections.Counter(); groups = collections.defaultdict(list)
    for p in json.load(open(path, encoding='utf-8')):
        x = read(p, why)
        if x: groups[key(x)].append(x)
    show = []; hide = []; also = {}; shelves = collections.defaultdict(set); made = collections.Counter(words(x['brand']) for xs in groups.values() for x in xs)
    for xs in groups.values():
        for x in xs: shelves[words(x['brand'])].add(x['cat'])
    for xs in groups.values():
        # Packs with one name vote: an entry far from what most of them say is one serving, or another mistake.
        if len(xs) >= 3:
            mid = sorted(x['d']['kcal'] for x in xs)[len(xs) // 2]; keep = [x for x in xs if abs(x['d']['kcal'] - mid) <= max(25, .3 * mid)]
            if len(keep) * 2 > len(xs): why['far from its own name-sakes'] += len(xs) - len(keep); xs = keep
        xs.sort(key=lambda x: (-sum(alike(x, y) for y in xs), -x['scans'], -x['known'], -x['when'], x['code'])); a = xs[0]; w = words(a['name']).split(); plain = not a['brand'] and (len(w) == 1 and made[w[0]] < 4 or len(w) < 3 and len(xs) == 1 and a['scans'] < 4)
        vague = a['vague'] or words(a['name']) == words(a['brand']) and len(shelves[words(a['brand'])]) > 3
        (hide if plain or vague or a['home'] and re.search(FOREIGN, a['name'].lower()) or not a['home'] and a['cat'] == 'Packaged' else show).append(a); own = [a]
        a['scans'] = sum(x['scans'] for x in xs); a['packs'] = len(xs)
        for x in xs[1:]:
            t = next((y for y in own if same(y, x)), None)
            if t: also[x['code']] = t['code']
            else: hide.append(x); own.append(x)
    show.sort(key=lambda x: (not x['home'], -x['scans'] - 3 * x['packs'], -x['known'], x['code']))
    return show, hide, also, why
