// A first idea of what something was for, from its name alone. What you choose yourself always wins over this.
// Same lists as the Android app (pay/Guess.kt).
import { app } from "./ctx.js";
import { catList } from "./data.js";

const BRANDS = String.raw`
  food: Swiggy, Zomato, Domino's=domino, McDonald's=mcdonald, KFC=\bkfc\b, Burger King, Pizza Hut=pizza ?hut, Starbucks, Chaayos=chaayos, Chai Point=chai ?point, Haldiram's=haldiram, EatClub=eat ?club, EatSure=eat ?sure, Faasos, Subway=\bsubway\b, Barbeque Nation=barbeque, Baskin Robbins=baskin, Third Wave Coffee=third ?wave, Blue Tokai=blue ?tokai, Magicpin
  groceries: Swiggy Instamart=instamart, Blinkit=blinkit|grofers, Zepto=\bzepto, BigBasket=big ?basket|innovative retail, DMart=\bd-?mart\b|avenue supermart|avenue e-?com, JioMart=jio ?mart, Reliance Fresh=reliance (?:fresh|smart|retail), Country Delight, Milkbasket, Amul, Mother Dairy, Licious, More Supermarket=more (?:super|retail), Nature's Basket=natures? basket, Star Bazaar=star ?bazaa?r, Spencer's=spencers?
  transport: Uber=\buber, Ola=\bola\b|ani technologies, Rapido=rapido|roppen, IRCTC=irctc|indian railway, Namma Yatri=namma ?yatri, BluSmart=blu ?smart, Delhi Metro=dmrc|delhi metro, Metro=metro (?:rail|card)|\bgmrc\b|\bbmrcl\b, FASTag=fastag|\bnetc\b, Chalo=\bchalo\b, GSRTC=gsrtc, MSRTC=msrtc, Yulu=\byulu\b, Park+=park ?\+|parkplus
  fuel: HP Petrol=hindustan petroleum|hpcl|\bhp pay, Indian Oil=indian ?oil|\biocl?\b, Bharat Petroleum=bharat petrol|bpcl, Shell=\bshell\b, Nayara=nayara, Jio-bp=jio ?-?bp
  shopping: Amazon Pay=amazon ?pay, Amazon=amazon|amzn, Flipkart, Myntra, Ajio=\bajio\b, Meesho, Nykaa=nykaa|fsn e-?comm, Croma=\bcroma\b|infiniti retail, Reliance Digital=reliance digital, Decathlon, IKEA=\bikea\b, Zara=\bzara\b, H&M=\bh ?& ?m\b, Westside, Zudio, Max Fashion=max fashion, Pantaloons, Lenskart, Snapdeal, Tata CLiQ=tata ?cliq, Shoppers Stop, Lifestyle=lifestyle inter, Trends=reliance trends, Titan, Miniso, FirstCry=first ?cry
  bills: Airtel, Jio=\bjio\b(?!mart)|reliance jio, Vi=vodafone|\bvi postpaid|\bvi prepaid, BSNL=\bbsnl\b, ACT Fibernet=\bact fiber|atria conv, Tata Power=tata power, Torrent Power=torrent power, Adani Electricity=adani elec, Adani Gas=adani (?:total )?gas, Gujarat Gas=gujarat gas, BESCOM=bescom, MSEDCL=msedcl|mahavitaran, Tata Play=tata (?:play|sky), Dish TV=dish ?tv, Indane=indane|indian gas, LIC=\blic\b|life insurance corp, Hathway, DGVCL=[dmpu]gvcl
  subs: Netflix, Spotify, YouTube=youtube, JioHotstar=hotstar, Prime Video=prime ?video, SonyLIV=sony ?liv, ZEE5=zee ?5, Apple=apple (?:media|services|india|com)|itunes, Google Play=google ?play, Google One=google ?one, Google=google (?:india|cloud|services|digital), iCloud=icloud, Audible, Kuku FM=kuku ?fm, Adobe=\badobe\b, Microsoft, OpenAI=openai|chatgpt, Claude=anthropic, Canva=\bcanva\b, Notion=\bnotion\b, LinkedIn
  health: Apollo Pharmacy=apollo, PharmEasy=pharm ?easy, Tata 1mg=1 ?mg, MedPlus=med ?plus, Netmeds, Practo, Dr Lal PathLabs=lal ?path, Thyrocare, Wellness Forever=wellness forever, Medanta, Fortis=\bfortis\b, Star Health
  fun: BookMyShow=book ?my ?show|bigtree, PVR INOX=\bpvr\b|\binox\b, Cinépolis=cinepolis, Steam=steam ?(?:games|purchase)|valve, PlayStation, Dream11=dream ?11, District=\bdistrict\b, Smaaash, Wonderla
  travel: MakeMyTrip=make ?my ?trip|\bmmt\b, Goibibo=goibibo|\bibibo\b, OYO=\boyo\b|oravel, IndiGo=\bindigo\b|interglobe, Air India=air ?india, Akasa Air=\bakasa\b, SpiceJet, redBus=red ?bus, Yatra=yatra ?online, Cleartrip, Airbnb, Booking.com=booking ?\.? ?com, ixigo, EaseMyTrip=ease ?my ?trip, AbhiBus=abhi ?bus, Agoda, Zoomcar
  education: Udemy, Coursera, Unacademy, BYJU'S=\bbyju, Physics Wallah=physics ?wallah, upGrad=\bupgrad\b, Crossword=crossword
  care: Urban Company=urban ?company|urban ?clap, Cult.fit=\bcult|curefit, Looks Salon=looks salon, Lakmé Salon=lakme, Naturals, Gold's Gym=golds? gym, Anytime Fitness
  home: NoBroker=no ?broker, MyGate=my ?gate, Livspace, Pepperfry, Home Centre=home ?cent(?:re|er), Asian Paints, Wakefit
  gifts: FNP=ferns|\bfnp\b, IGP=\bigp\b, Archies, Tanishq
`.split("\n").filter((l) => l.includes(":")).flatMap((line) => {
  const i = line.indexOf(":"), cat = line.slice(0, i).trim();
  return line.slice(i + 1).split(", ").map((e) => e.trim()).filter(Boolean).map((e) => {
    const k = e.indexOf("="), name = k < 0 ? e : e.slice(0, k);
    return [new RegExp(k < 0 ? "\\b" + name.toLowerCase().replace(/[.*+?^${}()|[\]\\]/g, "\\$&") : e.slice(k + 1), "i"), cat];
  });
});
// the order matters where words overlap: "medical store" is a pharmacy before it is a store
const WORDS = [
  ["health", /medic|pharma|chemist|clinic|hospital|\bdr\b|doctor|dental|dentist|patholog|diagnost|\blabs?\b|physio|optic|\bdawa/i],
  ["fuel", /petrol|diesel|\bfuel|filling stat|\bcng\b|gas stat|\bpump\b/i],
  ["food", /\bchai\b|\btea\b|coffee|\bcafe|caf[eé]|restaurant|\bresto|dhaba|bakery|\bbakers?\b|sweet|mithai|farsan|juice|pizza|burger|biryani|\bfoods?\b|kitchen|canteen|\bmess\b|snack|ice ?cream|\bdosa|idli|\bpan ?shop|\bpaan|\bbhel|vada ?pav|\brolls?\b|\bmomo|tiffin|caterer|lunch|dinner|breakfast|\bbar\b|\bpub\b/i],
  ["groceries", /grocer|kirana|provision|super ?market|\bmart\b|dairy|\bmilk|vegetable|\bsabzi|\bfruits?\b|general store|departmental|\bration|\beggs?\b|\bmeat|\bfish|chicken|\bbread\b/i],
  ["transport", /\btaxi|\bcabs?\b|\bauto\b|rickshaw|\bbus\b|\bmetro\b|railway|\btrain\b|parking|\btoll\b|travels\b/i],
  ["care", /salon|saloon|parlou?r|\bspa\b|barber|hair ?cut|\bgym\b|fitness|beauty|\byoga/i],
  ["bills", /electric|\bpower\b|water bill|broadband|recharge|postpaid|prepaid|insurance|\bgas\b|\bdth\b|municipal|\btax\b|wifi|\bbill\b/i],
  ["home", /\brent\b|society|maintenance|furniture|hardware|plumb|laundry|dry ?clean|\bmaid\b|apartment|housing/i],
  ["education", /school|college|universit|tuition|academy|institute|classes|coaching|stationer|\bbooks?\b|\bexam/i],
  ["travel", /\bhotels?\b|resort|guest ?house|\bhostel|tours?\b|airline|flight|\blodge/i],
  ["fun", /cinema|movie|theat(?:re|er)|gaming|\bgames?\b|\bclub\b|turf|\bpark\b|concert/i],
  ["shopping", /fashion|garment|textile|cloth|foot ?wear|\bshoes?\b|jewel|mobile|electronic|\bmall\b|boutique|\bstores?\b|\bshop\b|\btraders?\b|cosmetic/i],
  ["gifts", /\bgifts?\b|flower|florist|donation|temple|mandir|trust\b|foundation/i],
  ["subs", /subscription|\bott\b|autopay/i],
];

/** Where a note like this went before, or where it most likely belongs. */
export function guessCat(note) {
  const q = note.trim().toLowerCase();
  if (q.length < 3) return null;
  const mine = app.state.own.filter((x) => x.type === "expense" && x.note);
  const before = mine.find((x) => x.note.toLowerCase() === q) || (q.length > 3 && mine.find((x) => x.note.toLowerCase().startsWith(q)));
  if (before && catList(app.state.settings, "expense").some((c) => c.id === before.category)) return before.category;
  return BRANDS.find(([r]) => r.test(note))?.[1] || WORDS.find(([, r]) => r.test(note))?.[0] || null;
}
/** "chai 20" is an amount and a note in one go. Only when there is exactly one number and some words. */
export function splitNote(note) {
  const m = [...note.matchAll(/(?:^|\s)(?:₹|rs\.?)?\s?(\d{1,7}(?:\.\d{1,2})?)(?:\s?(?:₹|rs\.?|\/-))?(?=\s|$)/gi)];
  if (m.length !== 1) return null;
  const rest = (note.slice(0, m[0].index) + note.slice(m[0].index + m[0][0].length)).trim().replace(/\s+/g, " "), v = +m[0][1];
  return v > 0 && (rest.match(/\p{L}/gu) || []).length >= 2 && !/\d/.test(rest) ? [rest, v] : null;
}
