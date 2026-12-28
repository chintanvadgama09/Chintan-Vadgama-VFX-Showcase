package cvapps.startrack.body

/** Loosening up, on the floor, standing and on a chair. in is for moves where the lungs fill on the way to the second pose. */
val YOGA_LOOSEN = """
y.arrive;mat bare in t:3.8,.6,4.4,.6;@seat c6 cu5 g-8/c-2 cu-4 sh2 g1;- lb ab
y.chair;chair:-14 bare in t:3.8,.6,4.4,.6;@chair c5 cu4 g-6/c-1 cu-3 sh2 g1;- lb ab
y.neck;bare t:2.6,2.6,2.2,.4,2.6,2.6,2.2,.4;f11,0,6/n4,0,33/n0/n4,0,-33;~ ne ut
y.shoulder;bare flow t:1.1;f11,0,6 a68,-6,0,146 g0/a132,40,20,146/a98,98,40,146/a34,120,10,146/a68,-6,0,146/a34,120,10,146/a98,98,40,146/a132,40,20,146;sd - mb ut rd ~ ch
y.side<sidebend;bare t:2.8,2.8,2.6,.5,2.8,2.8,2.6,.5;/
y.kati;bare t:2.2,1.2,2.2,.4,2.2,1.2,2.2,.4;f17,0,9 a86,84,0,8 o:dn g0/t44 y8 n0,30 hcr-14,11,7,70 or:bk hnl-4,0,-25,30 ol:bk//t-44 y-8 n0,-30 hcl-14,11,7,70 ol:bk hnr-4,0,-25,30 or:bk;ob - ab mb ~ lb ch
y.janu;bare lower t:2.2,.4,2,.5;f12,0,6 A84,0,0,4 o:dn g0/Y-22 p16;qu - gl fd ca
y.cat<catcow;bare in t:3,.8,3,.8;/
y.titli;mat bare flow t:.6;sit0 p9 c8 L108,60,122,148,10 hf2,6,8,20 o:dn g0/L97,60,136,148,10;- hf ~ ad
y.chtada;chair:-14 bare in t:2.8,1.6,2.8,.6;@chair/a170,84,60,6 o:in g14 c-3 cu-3;- fd ut lb ~ la ob
y.chcat;chair:-14 bare in t:2.8,.9,2.8,.9;@chair p-6 c34 cu14 n24 hk-2,9,-6,20/@chair p8 c-16 cu-8 g16;lb ab ~ mb
y.chside;chair:-14 bare t:2.6,2.4,2.4,.5,2.6,2.4,2.4,.5;@chair hh5,29,0,55 o:sup/b27/b0/b-27;~ ob la
y.chmarch<chairmarch;bare;/
"""

/** Sun and moon salutations: one pose for every breath, in the order of [cvapps.startrack.data.Yoga.FLOWS]. */
val YOGA_SUN = """
y.chsun;chair:-14 bare t:2.8,1.8;@chair hc3,-4,16,70 o:pray/a170,84,60,6 o:in g16 c-4/p56 c42 cu16 n18 f17,37,8 hf6,8,4,30 o:in/p4 c14 cu4 Ll127,2,0,132,10 hkl3,-4,7,40 hKr3,-4,7,40 o:bk n0/a170,84,60,6 o:in g16 c-4/p56 c42 cu16 n18 f17,37,8 hf6,8,4,30 o:in/p4 c14 cu4 Lr127,2,0,132,10 hkr3,-4,7,40 hKl3,-4,7,40 o:bk n0/;- qu ab fd ~ lb ha la
y.halfsun;bare t:2.8,1.8 pic:2;f8,0,4 hc3,-6,16,70 o:pray g0/a172,84,60,4 o:in c-8 cu-6 g26/p106 c40 cu18 Y-6 hw15,0,14,20 o:flat n8/p86 c-6 cu-4 Y-2 hf3,34,8,20 o:dn g-34/p106 c40 cu18 Y-6 hw15,0,14,20 o:flat n8/a172,84,60,4 o:in c-8 cu-6 g26/a7,25,0,12 o:n;- lb qu fd ~ ha la ca
y.surya<surya;bare pic:2;/
y.moon;bare cam:0,8 t:2.8,1.8 pic:2;f8,0,4 hh3,30,0,20 o:pray g2/b28 X-3 hh3,30,0,20/b-28 X3 hh3,30,0,20/fl8,0,44 fr92,0,44 Y-32 p4 a88,86,90,90 o:fw/fl8,0,44 fr92,0,44 a98,90,0,3 o:fw/fl8,0,84 fr92,0,-6 r48 b16 hfl-13,20,7,20 ol:n Ar178,90,0,2 or:fw n0,-50/fr92,0,84 fl8,0,-6 r-48 b-16 hfr-13,20,7,20 or:n Al178,90,0,2 ol:fw n0,50/fl8,0,44 fr92,0,44 Y-32 p4 a88,86,90,90 o:fw/hc3,-6,16,70 o:pray;qu - gl ob sd ad ~ ha la
"""

/** Standing, and standing on one leg. */
val YOGA_STAND = """
y.tada;bare in;f7,0,3/f7,0,3,24 hh5,30,0,20 o:sup g4 sh6;ca - ut lb ~ la ob
y.utkata;bare;f6,0,3/Y-27 p30 c2 cu-4 a168,80,60,4 o:in g6;qu gl - lb fd ca
y.hasta;bare cam:55;f10,0,5/p108 c38 cu18 Y-5 n10 hw15,0,15,20 o:flat;~ ha lb ca gl
y.halfwheel;bare in;f11,0,5 hp8,7,-13,30 o:fw g0/p-10 c-26 cu-12 Y-1 g38;lb - gl ~ ab ch hf
y.trikona;both bare cam:0,8;fl52,0,84 fr52,0,-6 a89,90,0,3 o:dn g0/r50 b16 hfl-13,20,7,20 ol:n Ar178,90,0,2 or:fw n0,-52;ob.r qu.l - qu.r lb ~ ha.l ad.l
y.vira1;both bare;fl9,50,3 fr11,-48,42 Y-1 hpl20,5,1,80 hpr20,5,1,80 o:hip g0/Y-2 w.67 p8 c-14 cu-6 a172,84,60,4 o:in g14;qu.l gl.l - lb fd ~ hf.r ca.r
y.vira2;both bare cam:12,8;fl54,0,86 fr54,0,-4 g0/Y-32 w.66 a89,90,0,3 o:dn n0,76;qu.l gl.l sd - ad.l ob ~ ad.r
y.anjaney;mat both bare;lie p2 Lr4,180,0,86,62 fl10,46,3 hpl20,5,1,80 hpr20,5,1,80 o:hip g0/lie @f p-6 c-18 cu-8 Lr36,180,0,56,62 fl10,46,3 a170,84,60,4 o:in g22;- gl.l lb fd ~ hf.r qu.r
y.goddess;bare cam:0,8;f50,0,44/Y-34 p4 a88,86,90,90 o:fw g0;qu gl - ad sd rd ca
y.angle;both bare cam:0,8;fl54,0,86 fr54,0,-4 Y-28 w.66 a89,90,0,3 o:dn n0,76/r25 b14 w.63 hkl0,8,8,230 ol:dn ar186,84,0,3 or:n n0,-36;qu.l gl.l - ob ~ ob.r la.r ad.r
y.wide;bare cam:20,8;f52,0,-3 hpl20,5,1,80 hpr20,5,1,80 o:hip g0/p112 c16 cu8 n6 hw17,0,14,15 o:flat;- gl qu ~ ha ad lb
y.garland;bare towel;f18,0,28 hc3,-4,16,70 o:pray g0/Y-66 p30 c10 hc3,-2,17,88 g2;- lb ca ~ ad gl
y.parvata<downdog;bare;/
y.chdog;chair:52 bare cam:62;f10,0,5 p10 hw15,88,31,25 o:dn g0/f10,-66,5 Z18 p86 hw15,88,31,5 g-60;- fd ab ~ ha la mb
y.sitstand<sitstand;bare go;//
y.chwar;both chair:0,-90,14 bare;sit46 p0 fl8,36,3 fr12,-66,4,56 hkl0,9,-8,20 ol:dn hpr20,5,1,80 or:hip g0/a170,84,60,4 o:in c-6 cu-4 g14;gl.l qu.r - lb fd ~ hf.r
"""
val YOGA_STEADY = """
y.chtree;both chair:0,90,44 bare;f6,0,3 hwl30,84,5,20 ol:flat65 hpr19,5,1,85 or:hip g0/lr30,62,60,72,40;sg.l ca.l - gl.l qu.l ab sh ~ ad.r
y.ekapada;both wallx:48 bare;f6,0,3 hwl47,122,14,20 ol:side20 hpr19,5,1,85 or:hip g0/lr78,4,0,88,10;sg.l gl.l - hf.r ca.l ab sh
y.walltree;both wallx:48 bare;f6,0,3 hwl47,122,14,20 ol:side20 hpr19,5,1,85 or:hip g0/lr38,76,84,92,50;sg.l ca.l - gl.l ab sh ~ ad.r
y.tree;both bare;f6,0,3 hc3,-6,16,70 o:pray g0/lr52,78,88,130,44 hh3,30,0,30 g2;sg.l ca.l - gl.l ab qu.l sh ~ ad.r
y.eagle;both bare;f7,0,3 a86,84,0,8 o:dn g0/fl2,0,2 Y-17 p22 lr66,-30,-6,74,30 al72,-34,0,98 ar94,-34,0,98 o:in g2;qu.l gl.l - sg.l ad ~ mb rd
y.dancer;both bare cam:-60;fl5,0,2 lr2,180,0,148,40 hfr2,6,-6,20 or:in qr.7 al60,0,0,6 g0/fl5,0,2 p34 c-26 cu-10 Lr78,180,0,104,30 hfr0,4,-2,10 or:n al112,0,0,3 ol:dn g8;gl.r lb - sg.l ca.l ~ qu.r hf.r ch.r
y.vira3;both bare cam:70;fl5,0,2 fr5,-26,2,40 a172,84,60,4 o:in g4/fl5,0,2 p86 Lr90,180,0,2,10 g-24;gl.l ha.l lb - sg.l ca.l fd ut sh
y.halfmoon;both bare cam:0,8 block:38,29,8;fl2,0,86 fr78,0,-6 w.7 r62 b16 hwl38,29,8,20 ol:flat80 hpr19,5,1,85 or:hip n0,-10/fl2,0,86 r80 Lr96,90,0,2,-4 hwl38,29,8,10 Ar178,90,0,2 or:fw n0,-40;sg.l gl.r - ob ca.l sh ~ ha.l ad.l
y.sideplank<sideplank;bare;/
y.crow;bare cam:60;f15,0,30,38 Y-58 p42 c36 cu14 hw17,0,34,20 o:flat g-20/prop p100 c34 cu14 l142,24,14,142,30 =h20 Y-14 Z-6 g-34;tr fd ab - ch fa hf
"""

/** Sitting, and turning. */
val YOGA_SIT = """
y.danda;mat bare in;sit0 p-6 c16 cu12 L*88,4,3,3,8 hw24,0,1,20 o:flat n14 sh-4/p0 c-2 cu-4 L*88,4,3,1,-14 hw23,0,-2,10 g0 sh-7;lb qu - ab tr ~ ha
y.bhadra;mat bare in;sit0 p6 c10 L108,60,122,148,10 hf2,6,8,20 o:dn g-6/p6 c0 cu-3 L96,60,137,148,10 g2;- lb hf ~ ad
y.vajra;mat bare;lie p2 l0,0,0,88,78 a7,25,0,12 g0/lie @f p0 L84,7,0,160,80 hk0,9,-10,20 o:dn g0;- lb ab ~ sh qu fe
y.janushir;mat both bare cam:60;sit0 p0 ll*88,8,4,3,-8 Lr94,62,150,144,30 hkl1,8,-12,20 hkr-4,8,-5,20 o:dn g0/p32 c36 cu12 y10 hfl3,8,-3,30 hFr4,10,-11,30 n-4;~ ha.l lb ca.l - ob
y.paschim<seatfold;bare t:3.2,5,2.8,.9 cam:60;/
y.wideseat;mat:100 bare cam:20;sit0 p0 L*88,46,6,3,-6 hk-12,8,-16,20 o:dn g0/p34 c22 cu8 hw15,0,72,15 o:flat g-14;- lb ~ ad ha
y.cowface;mat both bare;sit0 p0 Ll91,-12,78,124,50 Lr106,-12,58,124,50 hk2,9,-2,20 o:dn g0/ c-2 hcl-2,8,-24,180 hcr-1,-7,-25,20 ol:fw or:bk;- mb ~ gl tr.l la.l ch.r sd.r
y.boat;mat bare cam:60;sit0 p-16 c6 f11,42,4 hk6,-3,-6,30 o:in g0/p-38 c4 L128,3,0,3,20 A96,2,0,3 g8;ab hf - qu lb ob
y.halfcamel;mat bare in cam:62;lie p2 l0,0,0,88,78 hp8,7,-13,30 o:fw g0/lie @f p-7 c-26 cu-12 L6,180,0,82,78 g38;lb gl - mb ~ ab ch hf qu
y.camel;mat bare in cam:62;lie p2 l0,0,0,98,0,62 hp8,7,-13,30 o:fw g0/lie @f p-7 c-26 cu-12 L6,180,0,93,0,62 g38/lie @f p-14 c-48 cu-26 L12,180,0,87,0,62 hf0,11,-2,10 o:n g66;lb gl mb - tr ~ ab ch hf qu
y.frog;mat:110 bare;lie p6 L84,40,28,158,80 hk0,9,-8,20 o:dn g0/hcl-9,2,-24,180 hcr-9,-3,-26,180 o:fw c-2;- lb mb ~ ad la tr
y.shashanka;mat bare;lie p0 L84,8,0,160,80 a172,84,60,6 o:in g10/lie @f p80 c32 cu12 L78,14,0,154,76 a*168,8,0,3 o:dn n4;~ la lb gl mb
y.chfold;chair:-14 bare cam:60;@chair/p56 c42 cu16 n18 f17,37,8 hf6,8,4,30 o:in;~ lb ha gl
y.chhip;both chair:-14 bare;sit46 p0 fr10,38,4 Ll106,36,124,122,0 hkl0,8,-6,20 hFr0,7,2,20 o:dn g0/p26 c8;- lb ~ gl.l
y.chtwist<seattwist;bare t:3.2,5,2.8,.9;/
y.vakra;mat both bare;sit0 p0 Lr*88,5,4,3,-8 fl3,38,4 hkl3,-8,8,40 hKr3,-8,8,40 o:bk g0/t46 c-2 n0,42 hKr-8,-6,5,60 or:bk hwl14,0,-19,10 ol:flat130;ob - lb ab ~ gl.l mb
y.matsyendra;mat both bare;sit0 p0 Lr92,10,98,119,40 fl-26,28,2 hkl3,-7,6,40 hKr1,-4,0,40 o:bk g0/t46 c-2 n0,42 hKr-8,-6,5,60 or:bk hwl14,0,-19,10 ol:flat130;ob - lb ab ~ gl.l mb
y.thread<thread;bare t:3,5,2.6,.8;/
"""

/** Lying on the front. */
val YOGA_PRONE = """
y.makara;mat bare in t:3.8,.6,4.8,.6;lie p90 l13,90,60,2,66 hh7,-6,13,95 o:dn n0 c-5 cu-6/c-8 cu-9;- lb ~ ab
y.sphinx;mat bare in;lie p90 l3,0,0,2,62 hw20,0,42,50 o:flat n4/lie p90 c-36 cu-6 A*14,0,0,84 o:dn g4;lb - gl mb ~ ab ch
y.cobra<cobra;bare in t:3,4.6,2.6,.9;/
y.locust;mat bare in cam:60;lie p90 l2,0,0,2,64 a*8,20,0,3 o:dn n-2/l15,180,0,2,64 c-22 cu-10 n-14 a13,168,0,3;lb gl - ha mb rd tr
y.plank;bare;@table/quad @h p66 l0,0,0,1,-28,58 A0,0,0,2 o:flat g-62;ab fd - ch tr qu ob gl
y.lowplank;bare lower t:2.4,3.4,2,1;@plank/@f =h12 hov15 g-50;tr ch - ab fd
y.puppy;mat bare;@table/lie @f p138 c-34 cu-14 L0,0,0,88,78 a*168,8,0,3 o:dn g-60;~ mb la ch fd - lb
y.bow;mat bare in cam:60;lie p90 l3,180,0,118,40 a*8,20,0,3 o:dn n-2/lie p90 c-42 cu-18 l36,180,0,101,40 hf1,5,-3,10 o:n g22;lb gl ha - mb ~ ab ch qu hf
y.balasana<childpose;bare;/
"""

/** Lying on the back, and upside down. */
val YOGA_SUPINE = """
y.setu<bridge;bare in t:3,4.6,2.8,.9 cam:60;/
y.cycle;mat bare flow t:.85;lie p-90 A*88,14,0,2 o:dn g86 ll112,0,0,112,10 lr58,0,0,16,20/ll88,0,0,52,16 lr80,0,0,84,10/ll58,0,0,16,20 lr112,0,0,112,10/ll80,0,0,84,10 lr88,0,0,52,16;ab hf - qu ob
y.oneleg;mat both bare in;lie p-90 l*2,4,2,2,20 A*88,14,0,2 o:dn g86/ll64,0,0,2,0;qu.l hf.l - ab ~ ha.l
y.legs;mat bare in;lie p-90 l*2,3,2,2,20 A*88,14,0,2 o:dn g86/l42,2,0,3,14;ab hf - qu
y.halfplough;mat bare in;lie p-90 l*2,3,2,2,20 A*88,14,0,2 o:dn g86/l88,2,0,3,4;ab hf - qu ~ ha
y.wind;mat bare go t:3.2,2.2,1.6,.4,2.4,.4,1.6,.8 cam:60;lie p-90 f12,38,6 A*88,12,0,2 o:dn g86/lie @s p-98 l136,8,0,146,10 hk-1,6,8,60 o:bk n-2/^ r7/^ r-7;- ab ~ lb gl
y.onewind;mat both bare;lie p-90 l*2,4,2,2,20 A*88,12,0,2 o:dn g86/ll136,6,0,146,10 hkl2,6,8,60 hKr2,6,8,60 o:bk n-2;- bi ~ gl.l lb hf.r
y.legstretch;mat both strap:0 bare;lie p-90 ll100,0,0,84,0 lr*2,4,2,2,20 hcl7,-4,24,30 hcr7,-4,24,30 o:up g86/ll90,0,0,4,-8 hcl8,2,36,30 hcr8,2,36,30;- hf.l bi ~ ha.l ca.l
y.figure4;mat both bare;lie p-90 fr11,38,4 ll64,44,134,122,0 A*88,14,0,2 o:dn g86/lr104,0,0,96,0 ll100,44,134,118,0 hkr7,-17,9,30 hKl7,-17,9,30 o:in q.35;~ gl.l - ab bi
y.happybaby;mat bare;lie p-90 f12,38,6 A*88,12,0,2 o:dn g86/lie @s p-98 l148,32,72,64,0 hf5,-13,1,60 o:in q.7 n-2;- bi ~ ad gl lb
y.lyingtwist;mat:120 both bare cam:70,35;lie p-90 f9,38,4 A*88,84,0,4 o:up g86/lie @s s64 t-54 l84,0,0,92,10 n0,-50;~ ob lb gl.r ch.r
y.lyingbutterfly;mat:110 bare;lie p-90 f12,38,6 A*88,24,0,4 o:up g86/l60,*86,88,130,20;~ ad - ab
y.viparita;mat bare wall:14;lie p-90 l150,7,0,150,0 A*88,62,0,5 o:up g86/l88,2,0,2,0;~ ha ca - ab
y.sarvanga;mat bare;lie p-90 l*2,3,2,2,20 A*88,14,0,2 o:dn g86/lie @s p-104 l128,0,0,4,10/lie @s p-172 c12 cu12 n58 l2,0,0,2,20 hp13,16,-13,20 o:n;lb ab gl - tr ca ~ ne ut
y.hala;mat bare cam:60;lie p-90 l*2,3,2,2,20 A*88,14,0,2 o:dn g86/lie @s p-104 l128,0,0,4,10/lie @s p-164 c22 cu18 n54 l122,0,0,3,-10,45 hp13,16,-13,20 o:n;ab lb - hf ~ mb lb ha ne
y.matsya;mat bare in cam:60;lie p-90 l*2,2,2,2,24 hp8,-3,-11,30 o:dn g86/p-50 c-30 cu-30 n-56 L87,2,2,2,24;lb mb - tr ~ ch ab ne
"""

/** Breathing, and resting. The figure breathes with whoever follows it. */
val YOGA_BREATH = """
y.b.belly;mat bare in t:4,.4,5,.4;@seat hnl-1,1,3,40 ol:bk hcr-2,-2,5,50 or:bk c4/c-1;ab - ob
y.b.long;mat bare in t:4,.4,7,.4;@seat hk-5,9,1,20 o:sup q.5 c5/c-2 sh1;ab ob - lb
y.b.kapal;mat bare t:.35,.05,.55,.05;@seat c0/c5;ab ob
y.b.bhastrika;mat bare in t:.8,.05,.8,.05;@seat hs5,0,14,10 o:fw q1 c4/a166,84,60,10 o:fw q.05 c-3;ab - ob fd sd
y.b.nadi;mat bare in t:4,.4,5,.4;@seat hkl-5,9,1,20 ol:sup hhr0,-7,13,40 or:in q.6 c4/c-1;- ab ob
y.b.ujjayi;mat bare in t:4.5,.4,5,.4;@seat hk-5,9,1,20 o:sup q.5 c5/c-2 sh1;ne - ab ob
y.b.sheetali;mat bare in t:4.4,.4,5,.4;@seat hk-5,9,1,20 o:sup q.5 c5 n4/c-2 sh1 n-2;- ab ob
y.b.box;mat bare in t:4,2,4,2;@seat hk-5,9,1,20 o:sup q.5 c5/c-2 sh1;ab - ob lb
y.b.bhramari;mat bare in t:4,.4,7,.4;@seat hh8,0,1,80 o:hd c5/c-1;- ab ob
y.dhyana;mat bare in t:4,.6,6,.6;@seat hnl-1,-8,12,30 hnr-1,-6,13,30 o:sup c4/c-1;- lb
y.nidra;mat bare in t:4,.6,6,.6;lie p-90 l*2,12,24,3,34 A*88,30,0,6 o:up g88/c-2;
y.shava<y.nidra;;/
y.parsva;mat cush:-68,6,6,24,11,38 cush2 bare in t:4,.6,6,.6;lie r-88 lr48,0,0,92,0 ll52,-3,-2,90,8 ar*172,90,0,5 hwl-34,5,34,60 ol:dn n0,0,-14/c-2;
y.chrest;chair:-14 bare in t:4,.6,6,.6;sit46 p-10 c6 f14,40,8 hnl-1,-8,12,30 hnr-1,-6,13,30 o:sup n4/c2;
"""
