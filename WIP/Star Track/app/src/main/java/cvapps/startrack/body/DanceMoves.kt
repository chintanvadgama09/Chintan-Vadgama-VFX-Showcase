package cvapps.startrack.body

/** The dance steps, see [Move] for how they are written. b: is how many beats a pose takes, and with both the other side comes in the same round. */
val DANCE_WARM = """
d.march;both b:.5;ll78,4,0,84,8 fr7,0,6 Y-1 al-26,10,0,62 ar40,6,0,82 q.6 g2/fl9,0,6 fr9,0,6 Y-4 al2,10,0,46 ar10,8,0,54;hf qu - ca ab gl
d.step;both;fl26,0,8 fr26,0,8 Y-7 a58,72,0,42 o:up g4/fl26,0,8 fr-11,0,8,28 w.86 Y-2 hc3,-5,25,40 o:pray30 g2;gl - qu ca sg
d.roll;flow;f12,0,8 a9,40,0,22 Y-2 sh11 pr7 g2/Y-6 sh9 pr-10/Y-2 sh-5 pr-9/Y-6 sh-4 pr7;tr - sd mb ~ ut
d.reach;both;f19,0,10 w.76 Y-2 r-6 b-8 al172,90,0,5 ol:fw hpr19,5,1,85 or:hip g4;ob la - gl sd
d.heel;both;fl12,34,8,-24 fr9,0,8 w.1 Y-4 a78,58,0,12 o:up g2/f9,0,8 Y-1 hc8,-10,16,60 o:in q.7;sh qu - fe gl sd
d.hips;flow;f17,0,10 Y-5 hp19,5,1,85 o:hip X8 r-9 b16 g0/Z-8 p20 c-14/X-8 r9 b-16/Z8 p-14 c12;ob lb - gl hf ab
"""

val DANCE_BOLLY = """
d.thumka;both;fl15,9,16,32 fr10,0,8 w.3 X4 r-13 b19 Y-3 al158,74,10,36,-50,-20 hpr19,5,1,85 or:hip q.2 g2,14/X-2 r3 b-4 Y-5//X-2 r3 b-4 Y-7 al84,76,30,96 ar58,70,30,92 o:n;ob gl - lb ca
d.bulb;both;f14,0,10 w.4 r-3 b-6 Y-3 al150,64,40,48,70 ar34,62,0,24 or:dn q.25 g4,16/al146,64,40,60,-50 ar42,62,0,50 or:dn Y-7 b-2//al92,62,40,92,-20 ar66,62,0,72 Y-7 b0;sd fa - gl qu
d.latka;both b:.5;f20,0,12 Y-10 X5 r-9 b17 t9 shl7 shr-4 prl7 prr-7 a52,66,0,86 o:dn q.35 g4;ob sd - gl qu lb
d.hero;both b:2;fl26,0,10 fr26,0,10 w.3 Y-14 p8 hcl-18,3,18,60 ol:dn ar86,92,0,6 or:dn t-14 g0,-24/fl26,0,10 fr-12,0,10,30 w.85 Y0 p-4 c-8 a150,78,0,8 o:fw g20 q.1;sd qu - gl ca ch
d.nazar;both b:2;f16,0,10 w.35 X-3 r4 b-4 hhl-3,2,16,100 ol:dn ar14,30,0,30 q.15 n4,-30/w.78 X3 r-10 b15 al92,76,0,10 ol:fw n0,36;sd - ob gl ne
d.dhak;;f13,0,9 Y-8 p4 c-16 cu-16 pr-9 hcl-4,1,7,64 hcr-5,-3,9,64 o:bk g10/p10 c12 cu18 pr9 Y-4 g-4;ch mb - ab lb
d.naagin;flow;f21,0,26 Y-4 X7 r7 b12 hh3,28,4,50 o:pray12 g2/Y-10 X-7 r-7 b-12/Y-18 p6 X7 r7 b12/Y-26 p10 X-7 r-7 b-12/Y-30 p12 X7 r7 b12/Y-24 p9 X-7 r-7 b-12/Y-15 p4 X7 r7 b12/Y-8 X-7 r-7 b-12;ob qu - gl sd ad
d.matka;both pot;f12,0,10 X6 r-10 b17 Y-4 hhl13,24,0,100 ol:in hpr19,5,1,85 or:hip g2/X-6 r10 b-17//X-6 r10 b-17 al96,80,50,96 ar76,74,40,100;ob gl - sd lb
d.taal;both;fl26,0,8 fr26,0,8 Y-7 a96,80,0,14 o:up g10 p-3 c-5/fl26,0,12 fr-39,-15,-4,36 w.7 Y-9 p2 c0 hcl8,2,24,40 hcr-4,2,24,40 o:pray30 g8,10;gl - qu ad sd
d.bahein;b:2;f16,0,10 Y-4 hcl-4,1,7,60 hcr-5,-3,9,60 o:bk g4/Y0 a94,82,0,8 o:up p-9 c-12 cu-10 g26/a94,82,0,8 o:up p-9 c-12 cu-10 g26 w.7 r4 b5/a94,82,0,8 o:up p-9 c-12 cu-10 g26 w.3 r-4 b-5;ch sd - lb ~ bi
d.hook;both flow b:.5;ll74,8,0,86,12 fr9,0,8 Y-2 hcl-9,0,21,90 hcr-9,-11,23,90 o:bk q.7 g2/fl12,0,8 fr12,0,8 Y-5 hcl-9,-6,30,90 hcr-9,-6,15,90/fl12,0,8 fr12,0,8 Y-8 hcl-9,-11,23,90 hcr-9,0,21,90/fl12,0,8 fr12,0,8 Y-4 hcl-9,-6,15,90 hcr-9,-6,30,90;hf ab - qu gl sd
d.dhoom;;f16,0,14 Y-30 p26 c4 hc9,2,20,60 o:in g4 ~i/f24,0,14,40,14 p0 c0 a142,78,0,20 o:fw Y0 g14 ~o/ ~i/f9,0,8,40,14 p0 c0 a164,76,0,14 o:in Y0 g16 ~o;qu gl ca - sd
"""

val DANCE_BHANGRA = """
d.dhamaal;both;ll72,36,40,84,14 fr9,0,10,12 Y-2 a138,84,70,44,40 q.2 sh6 g8/fl13,0,10 fr13,0,10 Y-9 a132,84,70,62,-40 sh-3 g4;sd hf qu - ca gl tr
d.phuman;;f14,0,12 X4 Y-4 a146,82,40,30,60 sh8 g8 q.15/X0 Y-9 a140,82,40,46,-60 sh-3/X-4/X0 Y-9 a140,82,40,46,-60 sh-3;sd tr fa - qu ca
d.chaal;both;ll40,38,20,10,30 fr9,0,12 Y-5 al96,78,0,8 ol:up ar112,82,80,92 g6 r-4/fl13,0,10 fr13,0,10 Y-12 hc12,-4,20,60 o:in q.6 sh5 r0;hf qu - gl ca sd
d.jhummar;both b:2;fl22,0,12 fr22,0,12,24 w.85 b9 r4 al150,74,20,14 ol:up ar58,76,0,14 or:up g12,12/f22,0,12 w.5 Y-9 b0 r0 a76,72,0,30 o:up g2;sd ob - gl ca
d.chaffa;both;f32,0,24 w.72 Y-15 p44 r9 c12 hkl-4,10,18,30 hKr8,10,18,30 o:pray70 g-10/w.5 Y-5 p0 r0 c-6 a98,80,0,10 o:up g12;qu gl ad - sd lb
d.mirza;both;ll76,34,25,86,12 fr9,0,8 al94,84,0,4 ol:tu hcr-1,2,10,96 or:dn q.85 t-12 n0,36/f13,0,10 Y-9 hcl12,-4,26,50 hcr6,-4,18,50 o:in t0 n0,0;sd hf - rd bi qu
d.faslan;both b:2;f26,0,14 w.74 Y-4 t22 b-6 al142,60,0,18 ar138,-42,0,30 o:fw g10,16/w.5 Y-22 p58 c24 t0 b0 a40,-8,0,14 o:bk n10;lb ob - gl ha sd
d.morni;both;f12,0,10 Y-12 p14 c-10 cu-8 hpl4,10,-17,80 hpr4,10,-17,80 o:bk g12/ll72,14,0,92,26 fr9,0,8 Y-1 p0 c-6 cu0 a104,74,0,22 o:up g16;lb mb - hf gl sd
d.luddi;both;ll36,30,12,10,34 fr9,0,10 Y-5 hhl11,0,3,110 ol:hd hpr-4,8,-17,60 or:bk t-16 b-6 g4/fl13,0,10 fr13,0,10 Y-12 al74,82,60,100 ar36,70,0,92 o:n t0 b0;ob gl - qu sd ca
d.dhamaalj;both;ll74,36,40,84,20 fr9,0,10,38,10 Y0 a140,84,70,40,40 q.2 sh6 g10 ~o/fl13,0,10 fr13,0,10 Y-15 p6 a132,84,70,62,-40 sh-3 g2 ~i;qu sd ca - hf gl tr
d.punjab;both;f12,0,10,8 Y-26 p26 a28,30,0,76 q.7 g0/ll84,26,20,92,24 fr12,0,10,40,16 Y0 p0 a152,82,0,14 q.2 g14 ~o/f30,0,24 Y-20 p4 hp19,5,1,85 o:hip g6 ~i/f30,0,24 Y-8 p-4 c-10 hp19,5,1,85 o:hip g16;qu gl ca - sd hf
"""

val DANCE_GARBA = """
d.betaali;both;fl26,0,10 fr26,0,10 Y-5 a98,80,0,12 o:up g10/fl26,0,20 fr-38,14,0 w.6 Y-12 p26 c14 t18 hpl14,4,34,30 hpr-10,4,34,30 o:pray60 g-10;ob gl - qu ad sd
d.trantaali;both;fl28,4,16 fr20,0,8,20 w.8 Y-16 p36 r6 c12 hpl9,3,29,30 hpr-5,3,29,30 o:pray70 g-8/fl28,4,16 fr-8,0,8,20 w.85 Y-6 p8 r0 c0 hcl6,-4,26,40 hcr-2,-4,26,40 o:pray30 g2/fl28,4,16 fr-8,0,8,20 w.85 Y-1 p0 r0 c-4 hh3,29,3,50 o:pray g18/fl24,0,10 fr24,0,10 w.5 Y-7 p0 r0 c-4 a98,80,0,12 o:up g8;ob lb sd - gl qu
d.dodhiyu;both;fl26,0,12 fr18,0,8,24 w.8 b7 r3 al140,74,0,14 ol:up ar56,74,0,20 or:up g10/f14,0,8 w.5 Y-7 b0 r0 hc3,-5,25,40 o:pray30 g2/fr26,0,12 fl18,0,8,24 w.2 b-7 r-3 ar140,74,0,14 or:up al56,74,0,20 ol:up/ll48,6,0,80,24 fr12,0,-16 b0 r0 y24 T18 hc3,-3,25,40 o:pray30;ob gl - hf ca sd
d.hinch;both;ll38,-28,0,14,30 fr9,0,10 Y-3 a94,80,0,12 o:up t-14 g8/f10,0,8 Y-9 hc3,-5,25,40 o:pray30 t0 g2;ad hf - gl qu sd
d.popat;both;ll44,20,10,72,26 fr10,0,8 Y-3 a74,84,84,118 o:fw b-6 g6/fl15,0,8 fr10,0,8 Y-8 hc3,-3,25,40 o:pray30 b0;hf sd - gl ca
d.garba;both;fl24,0,14 fr-36,16,4 w.6 Y-6 t18 al136,70,0,16 ar98,-32,0,30 o:up g12,14/fl24,0,10 fr24,0,10 w.5 Y-9 t0 a52,70,0,22 o:up g0;gl ad - ob qu sd
d.fudardi;;f15,0,12 Y-4 a92,84,0,10 o:dn g2/fl10,-3,14 fr-13,13,-10 Y-6 T45 a80,76,0,46 o:dn/f14,0,10 T90 hcl-12,4,18,70 hcr-12,-3,22,70 o:bk/fl10,-3,14 fr-13,13,-10 Y-6 T135 a80,76,0,46 o:dn/f15,0,12 T180/fl10,-3,14 fr-13,13,-10 Y-6 T225 a80,76,0,46 o:dn/f14,0,10 T270 hcl-12,4,18,70 hcr-12,-3,22,70 o:bk/fl10,-3,14 fr-13,13,-10 Y-6 T315 a80,76,0,46 o:dn;ob ad - gl ca sd
d.dandiya;both stk;f24,0,12 w.7 Y-5 t14 hcl27,4,20,30 hcr-9,4,22,30 o:st35 g4,14/w.3 t-14 hcr27,4,20,30 hcl-9,4,22,30 g4,-14/w.5 t0 Y-20 p36 c8 hp13,-1,32,20 o:st128 g-14/w.5 t0 Y0 hh19,15,13,30 o:st64 g16;sd fa - ob gl qu
d.raas;both stk;f24,0,12 w.76 Y-5 t24 al40,74,0,40 ol:tf ar86,-34,0,22 or:tf g4,16/w.5 Y-19 t0 p34 c8 hp13,0,32,20 o:st128 g-12;ob sd - gl qu
d.raaslow;stk b:2;f22,0,22 Y-32 p34 c8 hp13,2,33,20 o:st128 g-6/Y0 p-2 hh19,15,13,30 o:st64 g16;qu gl - sd ob
"""

val DANCE_LATIN = """
d.merengue;both flow b:.5;fl8,0,8 fr8,0,8,30 w.86 r-9 b16 Y-4 hcl-9,0,21,90 hcr-9,-10,23,90 o:bk q.7 g2/fr8,0,8 w.5 r0 b0 Y-5 hcl-9,-5,29,90 hcr-9,-5,15,90;ob gl - ca hf
d.salsa;both;fl9,-26,14,30 fr9,0,8 w.4 Y-6 y8 al22,16,0,96 ar36,16,0,88 q.5 g2/f9,0,8 w.8 Y-2 y0 r-8 b13 al36,16,0,88 ar22,16,0,96;ob gl - qu ca
d.cumbia;both;fl13,-26,34,8 fr9,4,0 w.5 Y-5 y20 t24 al88,104,0,14 ol:up ar30,16,0,92 q.3 g2/f10,0,8 y0 t0 Y-7 hc8,-8,20,50 o:in;ob gl - mb sd ~ ch
d.reggae;both;f30,0,24 w.62 Y-24 p14 t-20 prl12 prr-6 shl6 al42,30,0,100 ar30,56,0,108 q.8 g4/w.5 Y-15 t0 prl0 prr0 shl0 a36,42,0,104;qu gl - ob sd ad
d.chacha;both b:.5;fl-7,20,12 fr9,0,8,26 w.72 Y-5 y-18 al36,10,0,84 ar20,30,0,96 q.5 g2/^/^ fl-7,20,12,26 fr9,0,8 w.24/fl9,0,8 fr9,0,8 w.4 y0 al26,20,0,90 ar26,20,0,90/fl10,0,8 fr9,0,8,24 w.8 y0 r-6 b11 al20,20,0,92 ar34,20,0,86/fl10,0,8,24 fr9,0,8 w.2 y0 r6 b-11 al34,20,0,86 ar20,20,0,92/fl10,0,8 fr9,0,8,24 w.8 y0 r-6 b11 al20,20,0,92 ar34,20,0,86/fl9,0,8 fr9,0,8 w.5 y0 Y-3 al26,20,0,90 ar26,20,0,90;ob ca - gl qu
d.mambo;both;fl9,28,8 fr9,0,8,28 w.74 Y-6 al20,20,0,92 ar44,14,0,80 q.5 g2/fl9,28,8,24 fr9,0,8 w.2 Y-5 al40,14,0,82 ar20,20,0,92/f9,0,8 w.5 Y-3 a28,18,0,88/f9,0,8 w.78 Y-3 r-8 b14 a30,30,0,92;ob qu - gl ca
d.grape;both;fl-6,0,8 fr38,0,8 Y-7 a84,82,0,10 o:dn g2/fl-6,0,8 fr-9,-15,8,30 w.55 Y-5 hc12,-6,20,60 o:in q.6/fl38,0,8 fr-9,-15,8,30 w.5 Y-7 a84,82,0,10 o:dn/fl38,0,8 fr-23,0,8,28 w.86 Y-2 hc3,-5,25,40 o:pray30;gl ad - qu ca sd
d.vstep;;fl30,22,16 fr9,0,8 w.72 Y-6 al146,74,20,14 ol:fw hpr19,5,1,85 or:hip g6/fl30,22,16 fr30,22,16 w.5 Y-8 a146,74,20,14 o:fw g10/fl9,0,8 fr30,22,16 w.3 Y-6 hpl19,5,1,85 ol:hip ar146,74,20,14 or:fw/f9,0,8 w.5 Y-4 hp19,5,1,85 o:hip;gl sd - qu ca
d.box;;fl-9,20,6 fr12,0,8,24 w.76 Y-6 y-8 a34,-14,0,40 o:dn q.3 g2/fl-9,20,6,20 fr14,-16,10 w.18 y0 hs2,-4,46,20 o:wall/fl20,-14,10 fr14,-16,10 w.62 y0 a80,80,0,14 o:dn/f10,0,8 w.5 y0 Y-3 hc3,-5,25,40 o:pray30;gl ad - qu ca
d.knee;both;fl14,-30,4,46 fr9,6,6 w.2 p6 Y-4 a164,60,0,10 o:fw q.5 g12/ll98,6,0,104,20 fr9,6,6 p4 c18 cu8 hpl17,8,16,40 hpr17,8,16,40 o:in q.9 g0;ab hf la - gl qu
d.kick;both;ll46,4,0,6,50 fr9,0,8 Y-4 p-4 hsr-8,-2,*,20 or:dn al24,20,0,112 t14 q.95 g4/f10,0,8 Y-8 p0 hc10,-10,16,40 o:in t0;hf qu - ch fd ab
d.squat;b:2;f28,0,24 Y-36 p32 hc5,-4,16,40 o:in g4/Y0 p0 a174,80,0,4 o:in g22;qu gl - ad ca fd la
d.twist;both;fl7,2,32,14 fr20,2,-32,14 Y-14 p8 y16 t-34 al50,-30,0,58 ar54,58,0,58 q.6 g2;ob qu - ca gl
d.jack;both;fl36,0,10,12 fr9,0,8 w.12 Y-5 al168,82,60,12 ol:fw ar10,50,0,16 g4/f9,0,8 w.5 Y-2 a12,60,0,16;gl sd - qu sg
d.jumpjack;;f34,0,16,10 a158,86,60,20 Y-6 g4/f8,0,8,10 a12,60,0,16 Y-4;ca sd - gl qu sg ad
"""

val DANCE_COOL = """
d.sway;both flow b:2;f20,0,10 w.84 b8 r4 al78,74,0,14 ar64,-34,0,40 o:dn g2,10;- ob gl sd
d.breath;flow b:8;f12,0,8 Y-2 a9,70,0,8 o:fw c4 g-4/Y0 a174,86,0,4 o:in c-8 cu-4 g18;- ab sd ~ la ch
d.side;both b:4;f18,0,9 w.6 X-4 b26 r5 ar166,82,0,10 or:in hpl19,5,1,85 ol:hip g0/w.5 X0 b0 r0 hpr19,5,1,85 or:hip;- gl ~ ob.r la.r
d.chest;b:4;f13,0,8 a88,86,0,8 o:fw c-11 cu-9 pr-9 g14/hcl-16,11,12,60 hcr-16,4,17,60 o:bk c12 cu16 pr11 n16;- mb ~ ch ut rd
d.shake;both b:.5;f14,0,10 w.62 Y-6 r-3 b6 al32,60,0,20,30 ar14,50,0,46,-30 q.3 shl4 g2;- sd ca fa
"""
