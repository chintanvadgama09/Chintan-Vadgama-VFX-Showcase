package cvapps.startrack.body

/** Chest and shoulders. */
val GYM_CHEST = """
pushup;lower t:2,.3,1.4,.4;@plank/@f =h40 hov4;ch - fd tr ab
widepush<pushup;t:2.4,.3,1.6,.4;A28,90/=h70;ch - fd tr ab
diamond<pushup;;A20,-128,0,2 o:flat-28/=h40;tr ch - fd ab
kneepush;lower mat t:2,.3,1.4,.4;quad p60 l0,0,0,88,35 A0,0,0,2 o:flat g-62/@f =h40 hov4;ch - fd tr ab
slowpush<kneepush;t:3,.2,1.2,.4;;
inclpush;lower sofa:62,42 t:2,.3,1.4,.4;quad p45 l0,0,0,1,-28,50 A0,0,0,2 o:flat H42 g-40/@f =h40 p40 hov46;ch - fd tr ab
declpush;lower chair:-83,0,0,44 t:2,.3,1.4,.4;quad p92 l0,0,0,1,-28,58 A0,0,0,2 o:flat G44 g-60/@f =h40 hov-27 g-40;ch fd - tr ab
dand;lower t:1.8,.1,1.5,.5,2,.5;quad p132 c6 l98,0,0,2,-14,35 a176,0,0,2 o:flat n10/quad @f =h30 p92 c-6 l0,0,0,1,-30,58 g-20 Y1/quad @f =h20 fit p80 c-34 cu-8 l0,0,0,1,-30,58 g20;ch fd tr - ab lb ~ ab ha;Hips high|Swoop low|Chest up
dbbench;lower db bench:14,45 t:2,.3,1.5,.4;sit45 p-90 f24,40,14 a90,0,0,4 o:bar/a58,102,0,92;ch - fd tr
bbbench;lower bb bench:14,45 t:2.2,.3,1.5,.4;sit45 p-90 f24,40,14 hc32,9,*,45 o:bar/hc32,-6,4,55;ch - fd tr
closeb<bbbench;;hc20,9,*,20/hc20,-9,4,18;tr - ch fd
dbfloor;lower mat db t:1.9,.6,1.5,.4;lie p-90 f13,42,6 a90,0,0,4 o:bar/a52,*96,0,90;ch - fd tr
kbfloor;lower mat kbrl kbrr t:1.9,.6,1.5,.4;lie p-90 f13,42,6 a90,0,0,3 o:in/a42,*96,0,90;ch - fd tr
dbincl;lower db bench:4,45,30 t:2,.3,1.5,.4;sit45 p-60 f22,40,14 a104,0,0,4 o:bar/a62,100,0,100 o:bar;ch fd - tr
bbincl;lower bb bench:4,45,30 t:2.2,.3,1.5,.4;sit45 p-60 f22,40,14 hc32,18,*,45 o:bar/hc32,6,5,50;ch fd - tr
machpress;seat:6,48 back:-13,86,-4 lever:36,168,-22 t:1.4,.4,2,.3;sit48 p-4 f15,40,8 hs9,-14,6,55 o:bar/hs4,-13,*,55;ch - fd tr
cabpress;cab2:62,118,-78 t:1.4,.4,2,.3;p10 fl9,24,4 fr10,-26,8,34 hs8,-12,6,62 o:bar/hc5,2,*,50 o:bar;ch - fd tr ab
bandpress;bandb t:1.4,.4,2,.3;f10,0,8 hs8,-12,6,55 o:bar/hc12,2,*,50;ch - fd tr
chestdip;lower dips:27,112 t:2,.3,1.5,.4;prop p16 hw27,112,0,18 o:par l14,0,0,78,30 g-25/Y-25 p34 =h26 Z-3;ch tr - fd
dbfly;lower db:.8 bench:14,45 t:2.3,.3,1.8,.4;sit45 p-90 f24,40,14 a90,0,-90,14,90/a84,98,0,26,90;ch - fd
floorfly;lower mat db:.8 t:2.2,.6,1.7,.4;lie p-90 f13,42,6 a90,0,-90,14,90/a82,*98,0,24,90;ch - fd
cabfly;cab2:76,146,-26 t:1.6,.5,2.2,.3;p12 fl9,22,4 fr10,-24,8,34 a84,92,0,22,90/hc5,4,45,85 o:in;ch - fd
pecdeck;seat:6,48 back:-13,88,-2 lever:22,186,-16 t:1.6,.7,2.2,.3;sit48 p-2 f15,40,8 a86,96,0,22,90/hc6,3,46,88 o:up;ch - fd
bandfly;bandb t:1.6,.5,2.2,.3;f10,0,8 a84,92,0,18,90/hc5,4,45,85 o:in;ch - fd
pike;lower t:2,.3,1.6,.4;quad p142 l110,0,0,3,-14,40 a172,0,0,2 o:flat n12/quad @f =h34 p150 l110,0,0,3,-14,40 Y1 n6;fd sd tr - ch ab
planktap;both t:.7,.5,.7,.4;@plank L10,90,0,1,-28,58 A0,0,0,2 o:flat p66 l5,90,0,1,-28,58/@f =hr hsl-34,1,7,20 ol:bk r-2;ab ob - ch fd tr
wallhold;wall:17 t:9;lie p185 a176,0,0,2 o:flat n-14 l0,0,0,1,40;fd sd tr - ut ab
"""

/** Shoulders and back. */
val GYM_BACK = """
dbpress;db t:1.5,.4,2.2,.3;f12,0,8 a72,78,92,118 o:bar g4/a171,88,90,6;fd sd - tr ut
arnold;db t:1.1,0,1.1,.4,1.2,0,1.1,.3;f12,0,8 hs-6,-6,20,8 o:und g4 ~o/a76,82,92,112 o:bar ~i/a171,88,90,6 o:bar ~o/a76,82,92,112 o:bar ~i;fd sd - tr ut
bbpress;bb t:1.5,.4,2.2,.3;f13,0,8 hc27,16,9,25 o:bar g10/hc27,*,-3,70 g0;fd sd - tr ut ab
machshoulder;seat:6,48 back:-13,88,-3 lever:34,112,-44 t:1.5,.4,2.2,.3;sit48 p-3 f15,40,8 hs11,8,6,55 o:bar/hs3,*,2,70;fd sd - tr ut
bandshoulder;bandf t:1.5,.4,2.2,.3;f12,0,8 hs9,6,11,30 o:bar/a171,88,90,6;fd sd - tr ut
kbpress;both kbrl t:1.5,.4,2.2,.3;f12,0,8 hsl1,-5,13,10 ol:in hpr19,5,0,88 or:hip/hsl0,*,0,70 ol:fw b-2;fd.l sd.l - tr.l ut.l ob.r
armcircle;flow t:.55;f11,0,7 a97,90,0,2/a88,79,0,2/a79,90,0,2/a88,101,0,2;sd fd - ut mb
dblat;db:.75 t:1.6,.4,2.2,.3;f11,0,7 p4 a9,30,0,14/a87,82,0,13;sd - ut fd
cablat;both cab:-64,10,4,0 t:1.6,.4,2.2,.3;f13,0,8 p3 hpl4,-7,15,20 ol:ti hpr19,5,0,88 or:hip/al85,82,0,12;sd.l - ut.l
bandlat;bandf t:1.6,.4,2.2,.3;f12,0,7 p4 a10,40,0,14/a85,82,0,13;sd - ut fd
yraise;mat t:1.4,1,1.8,.4;lie p90 l2,0,0,2,62 a150,*88,0,3 o:tu n-8/a150,114 c-9 n-12;mb rd - ut lb
dbrear;db:.75 t:1.5,.5,2.2,.3;f12,0,8 p70 Y-9 g-35 A2,40,0,12/A84,96,0,16;rd mb - ut
revdeck;seat:-2,48 back:17,95,0,46,1 lever:20,186,12 t:1.5,.5,2.2,.3 cam:145;sit48 p2 f20,26,20 a88,14,-80,6 o:tu/a88,100,0,10 o:tu;rd mb - ut
facepull;cab:0,152,96 ends t:1.4,.7,2,.3 cam:120;fl10,12,4 fr10,-14,8,20 hs-15,12,*,40 o:up p-3/hs9,13,10,92 o:tb p-6;rd mb - ut bi
bandpull;bandh t:1.5,.6,2,.3;f11,0,7 a86,12,-80,4/a88,94,0,6;rd mb - ut
bagrow;bag t:1.3,.5,2,.3;f11,0,7 p68 Y-9 g-35 hu-15,*-1,2,10 o:bar/hn7,11,12,14;mb la - bi rd lb
bbrow;bb t:1.3,.5,2,.3;f12,0,8 p66 Y-14 g-35 hu8,*-1,2,15 o:bar/hn29,8,4,28;mb la - bi rd lb
superman;mat t:1.6,2,1.8,.5 cam:60;lie p90 l2,0,0,2,62 a164,*90,0,4 o:dn n-6/a164,118 c-24 cu-10 n-14 l13,180,0,2,62;lb gl - mb ha rd
dbrow;both dbl chair:56,180 t:1.3,.5,2,.3;fl13,-20,8 fr12,10,8 p66 Y-9 g-35 hwr9,46,49,20 or:flat hul0,*-1,0,5 ol:up/hpl19,16,-2,5;la.l mb.l - bi.l rd.l
kbrow<dbrow;nodbl kbl;/;
dbchest;db bench:-35,50,40,84,1 t:1.3,.6,2,.3;f24,-52,12,24 p50 X0 Z33 Y-12 hu3,*-1,0,10 o:up g-10/hu12,-26,-14,20;mb la - bi rd
cabrow;cab:0,44,128 bar:10 seat:-4,36,60 box:90,32,4,48 t:1.4,.6,2,.3;sit36 p12 c10 l72,8,4,24,-14 hs-15,-14,*,10 o:up/p-6 c0 hn6,4,9,8;mb la - bi rd
machrow;seat:-2,48 back:19,96,0,44,1 lever:30,176,64 t:1.4,.6,2,.3 cam:140;sit48 p2 f20,26,20 hs1,-10,*,20 o:up/hs9,-17,4,20;mb la - bi rd
bandrow;mat strap t:1.4,.6,2,.3;sit0 p4 c6 l*84,6,4,6,-12 hs-12,-18,*,10 o:up/p-4 c0 hn12,4,8,14;mb la - bi rd
invrow;dips:20,131,72 t:1.4,.5,2,.4;lie p-61 l2,0,0,2,-6 n8 a90,0,60,3 o:tb/lie @f p-46 l0,0,0,2,-4 =h30 n2;mb la - bi rd ab gl
snowangel;mat t:1.5,0,1.5,.3,1.5,0,1.5,.3;lie p90 c-7 n-12 l2,0,0,2,62 a166,112,0,4 o:dn ~o/a90,105,0,6 ~i/a16,150,0,8 ~o/a90,105,0,6 ~i;mb rd - ut lb la
pullup;pbar:226 t:1.7,.4,2.4,.5;hang hw32,226,0,60 o:bar l6,180,0,34,24 g16/=h70 Y45 Z-13 p-10 c-6 g14;la mb - bi rd fa
chinup;pbar:226 t:1.7,.4,2.4,.5;hang hw18,226,0,10 o:und l6,180,0,34,24 g16/=h16 Y45 Z-15 p-10 c-6 g14;la bi - mb rd fa
negpull;pbar:226 lower t:5,.4,1.4,.8;hang hw32,226,0,70 o:bar l6,180,0,34,24 Y45 Z-13 p-10 c-6 g14/=h60 Y0 Z0 p0 c0 g16;la mb - bi rd fa
pulldown;cab:0,214,20,2,62 bar:52 seat:4,48 roll:2 t:1.5,.5,2.2,.3 cam:140;sit48 p-6 f15,34,8 hs15,*,3,60 o:bar g18/hc36,15,7,22 p-17 c-4 g14;la mb - bi rd
bandpulldown;mat band:0,198,46 door:50 t:1.5,.5,2.2,.3;lie p4 l2,0,0,88,55 hs-4,*,24,40 o:up g12/a16,70,30,122 p0;la mb - bi rd
dbpullover;mat dbh lower t:2.2,.4,1.8,.3;lie p-90 f13,42,6 hc5,10,*,55 o:cup/a163,8,-55,18;la ch - tr
strpull;cab:0,206,66 bar:24 t:1.5,.5,2.2,.3;f11,0,7 p20 Y-3 hs-4,26,*,30 o:bar/hp17,-6,14,20;la - tr rd ab
"""

/** Arms, thighs, glutes and calves. */
val GYM_LEGS = """
bagcurl;bag t:1.4,.4,2,.3;f11,0,7 hp6,2,19,6 o:und/hc6,4,16,6;bi - fa fd
dbcurl;db t:1.5,.4,2.2,.3;f11,0,7 a6,40,0,8,10/a13,10,0,134,85;bi - fa
hammer;db t:1.5,.4,2.2,.3;f11,0,7 a6,40,0,8,0/a13,10,0,132,0;bi fa
inclcurl;db bench:4,45,55 t:1.5,.4,2.2,.3;sit45 p-35 f22,40,14 A4,60,0,8,10/A10,20,0,130,85;bi - fa
bbcurl;bb t:1.5,.4,2.2,.3;f12,0,8 hp25,-2,19,6 o:und/hc25,8,17,4;bi - fa
cabcurl;cab:0,8,56 bar:24 t:1.5,.4,2.4,.3;f12,0,8 hp19,-2,20,6 o:und/hc19,8,17,4;bi - fa
bandcurl;bandf t:1.5,.6,2.2,.3;f12,0,7 a8,30,0,8,20/a13,10,0,134,85;bi - fa
chairdip;chair:-20 lower t:2,.3,1.5,.4;prop p-6 hw19,46,0,12 o:flat f11,56,6 Z9/Y-24 =h12 Z9 p-2;tr - ch fd
dbext;dbh lower t:2,.3,1.6,.4;f12,0,8 hs-16,*,-3,20 o:cup/hh5,2,-19,12 o:sup;tr - fd ab
kick;db t:1.3,.6,2,.3;f11,0,7 p68 Y-9 g-35 a14,172,0,88/a17,176,0,5;tr - rd lb
skull;lower bb:58,13 bench:14,45 t:2,.3,1.6,.4;sit45 p-90 f24,40,14 a93,-6,0,4 o:bar/a99,-4,0,106;tr - fa
skull.D;lower db bench:14,45 t:2,.3,1.6,.4;sit45 p-90 f24,40,14 a93,-3,0,4/a99,-2,0,106;tr - fa
pushdown;cab:0,206,46 bar:20 t:1.4,.6,2,.3;f11,0,7 p7 a10,4,0,112 o:bar/a5,4,0,5;tr - fa
bandpush;band:0,198,40 door:44 t:1.4,.6,2,.3;f11,0,7 p7 a10,4,0,112 o:up/a5,8,0,5;tr - fa
bardip;lower dips:25,112 t:2,.3,1.5,.4;prop p2 hw25,112,0,8 o:par l4,0,0,74,30/Y-25 p7 =h8;tr ch - fd
squat;lower t:2,.3,1.5,.5;f18,0,20 p3 a9,20,0,14/Y-46 p32 c3 g-6 A84,6,0,10 pr5;qu gl - ha ad lb
sitstand;chair:-10 t:.8,.1,1.4,.5,2,.5;sit46 p2 f15,34,10 hs-33,-8,10,20 o:bk g0/p40 c10 g-10/up f15,34,10;qu gl - ha lb
baithak;t:1.2,.15,1.2,.25 lower;f13,0,12 A82,10,-80,34/f13,0,12,44 Y-66 p16 A-24,16,0,8 g-4;qu gl ca - ha
jumpsquat;t:.32,0,.24,0,.24,0,.42,.7;f17,0,16 Y-42 p34 c3 g-6 A-48,6,0,12/f17,0,16,34 Y0 p3 c0 A24,20,0,14 g2 ~i/f17,0,16,40,20 Y0 p2 c0 A58,20,0,20 g4 ~o/f17,0,16,34 Y-2 p5 c0 A36,20,0,14 g0 ~i;qu gl - ca ha
pistol;both chair:-4 lower t:2.4,.3,1.8,.5;fl7,34,5 up p8 lr40,0,0,4,-10 A72,8,0,6/sit46 p30 c6 lr78,2,0,4,-10 A84,6,0,6 g-8;qu.l gl.l - ha.l hf.r ab
dbsquat;db lower t:2,.3,1.5,.5;f17,0,18 A3,90,0,5/Y-44 p30 c2 g-8 A2,90,0,5;qu gl - ha ad fa
goblet;kbg lower t:2,.3,1.6,.5;f18,0,22 hc6,9,14,12 o:in/Y-52 p20 c3 g-4;qu gl - ha ad ab
goblet.D;dbg lower t:2,.3,1.6,.5;f18,0,22 hc6,7,13,12 o:in/Y-52 p20 c3 g-4;qu gl - ha ad ab
frontsquat;bb lower t:2,.3,1.6,.5;f18,0,20 hc23,14,9,-72 o:und/Y-48 p18 g0;qu gl - ha ab lb
bbsquat;bb lower t:2.2,.3,1.6,.5;f18,0,20 hc35,14,-25,20 o:bar/Y-46 p34 g-10;qu gl - ha ad lb
bandsquat;bandf lower t:2,.3,1.6,.5;f18,0,20 hs2,2,9,10 o:bk/Y-48 p24 g-6;qu gl - ha ad
legpress;lower seat:2,34 back:-32,60,-46,62 plate t:2,.3,1.5,.4;sit34 p-46 g0 l92,5,6,12,16 hp24,-6,4,10 o:par/l128,9,8,84,-14;qu gl - ha ad
goodm;lower t:2,.3,1.5,.5;f13,0,8 hh10,0,-8,95 o:hd/p66 Y-8 g-30;ha gl lb
sldl;both lower t:2.2,.4,1.8,.5 cam:70;fl5,0,3 lr10,180,0,24,10 a8,30,0,10/p78 Y-4 Lr82,180,0,6,0 A2,0,0,6 g-32;ha.l gl.l lb - sg.l ca.l
rdl;db lower t:2.2,.3,1.6,.5;f12,0,7 hp18,-8,18,10 o:bar/p66 Y-8 g-34 hu-4,*-1,1,10;ha gl - lb fa
bbrdl;bb lower t:2.2,.3,1.6,.5;f12,0,7 hp25,-8,18,10 o:bar/p66 Y-8 g-34 hu4,*-1,1,10;ha gl - lb fa
deadlift;bb:74,22 t:1.8,.5,2.2,.4 pic:1;f12,0,9 p60 Y-34 g-30 hw26,22.5,9,8 o:bar/p0 Y0 g0 hp26,-8,18,8;gl ha lb - qu ut fa
kbdeadlift;kbd t:1.6,.5,2,.4 pic:1;f17,0,16 p56 Y-38 g-30 hw6,26,6,8 o:bar/p0 Y0 g0 hp6,-6,18,8;gl ha lb - qu ut fa
swing;kb t:.8,.08,.85,.08;f18,0,14 p66 Y-14 g-30 hp5,-10,5,8 o:bar/p-2 Y0 g2 hs-15,-8,*,10;gl ha - lb fd qu
bandhinge;bandn lower t:2,.3,1.5,.5;f13,0,8 hs-4,2,9,15 o:bk q.85/p66 Y-8 g-30;ha gl lb
pullthrough;cab:0,12,-86 ends t:1.6,.5,2.2,.3 pic:1;f18,0,12 p64 Y-12 g-30 hp5,-10,5,10 o:in/p0 Y0 g0 hp5,-8,18,10;gl ha - lb
backext;roman:46 lower t:2,.3,1.7,.6;lie p45 l0,0,0,3,0 hs-33,-8,10,20 o:bk g-20/lie @f p118 L45,180,0,3,0 g-70;lb gl ha
splitsquat;both lower t:2,.3,1.6,.4;fl9,28,4 fr9,-40,2,46 p2 Y-1 hpl20,5,1,80 hpr20,5,1,80 o:hip/Y-34 p6;qu.l gl.l - ha.l ad.l ca.r
revlunge;both lower t:1.5,.3,1.4,.4;f9,0,4 hpl20,5,1,80 hpr20,5,1,80 o:hip/fr9,-70,2,48 Y-34 p8 w.6;qu.l gl.l - ha.l ad.l
stepup;both box:36,36,42,60 t:1.5,.5,1.8,.4 pic:1 cam:60;fl10,32,5,0,36 fr10,-6,5,12 p20 w.7 Y-1 a14,340,0,40/fr10,32,5,0,36 p2 Y0 w.5 a8,20,0,14;qu.l gl.l - ha.l ca.l
sidelunge;both lower t:1.7,.3,1.5,.4;f10,0,8 a8,25,0,14/fl60,2,14 fr10,0,8 w1 Y-1 p38 g-16 hc5,-4,14,30 o:in;qu.l gl.l ad - ha.l ~ ad.r
walklunge;both lower t:1.4,.3,1.4,.3;f9,0,4 hpl20,5,1,80 hpr20,5,1,80 o:hip/fl9,64,4 fr9,0,2,48 Y-33 p6 w.55;qu.l gl.l - ha.l ad.l
dblunge<revlunge;db;a4,90,0,6 o:tf/A3,90,0,6
kblunge<revlunge;kbg;hc6,9,14,12 o:in/;qu.l gl.l - ha.l ad.l ab
bblunge<revlunge;bb;hc35,14,-25,20 o:bar/;qu.l gl.l - ha.l ad.l lb
bulgarian;both db lower chair:-62 t:2,.3,1.6,.4;fl9,18,4 fr8,-60,0,160,52 w.86 p8 Y-2 A3,90,0,6 o:tf/Y-34 p14;qu.l gl.l - ha.l ad.l ~ hf.r
dbstep<stepup;db;A3,90,0,6 o:tf/A3,90,0,6
"""

/** Glutes, back of the thighs, calves and the machines for legs. */
val GYM_GLUTES = """
bridge;mat t:1.4,1,1.8,.4 cam:60;lie p-90 f12,38,6 A*88,12,0,2 o:dn g88/lie @s p-117;gl ha - lb ab
slbridge;mat both t:1.4,.8,1.8,.4 cam:60;lie p-90 fl8,38,4 Lr134,0,0,3,10 A*88,14,0,2 o:dn g88/lie @s p-117 Lr117,0,0,3,10;gl.l ha.l - lb ab
donkey;mat both t:1.2,.6,1.5,.3;@table/@h Ll96,180,0,92,4;gl.l - ha.l lb ab
dbbridge;mat dbx t:1.4,1,1.8,.4 cam:60;lie p-90 f12,38,6 hp19,2,15,35 o:bar g88/lie @s p-117;gl ha - lb
hipthrust;bb:62,17 pad:-50,41,36 lower t:2,.3,1.6,1;free p-88 Y49 f14,42,8 hp28,3,14,25 o:bar g40/free @s p-52;gl ha - qu lb
bandwalk;bandk t:.8,.25,.8,.25,.8,.25,.8,.25;f11,0,6 Y-16 p22 c2 g-6 hc5,-6,14,25 o:in/fl32,0,6 w.5/fl32,0,6 fr-10,0,6 w.5/fl32,0,6 fr11,0,6 w.5;gl sg - qu ad
cabkick;both cab:0,10,64,3 t:1.3,.6,2,.3;fr7,0,5 Ll10,0,0,14,0 p14 hw9,122,62,25 o:up/Ll40,180,0,6,0 p20;gl.l - ha.l lb
walkout;mat t:.8,.15,.8,.6,.8,.15,.8,.5 cam:60;lie p-117 f12,34,4,-14 A*88,12,0,2 o:dn g88/lie @s fl12,56,4,-18 p-111/lie @s f12,56,4,-18 p-107/lie @s fr12,56,4,-18 p-111;ha gl - lb ab
slidecurl;mat towel slide t:2,.3,1.7,.6 cam:60;lie p-117 f12,34,4,-14 A*88,12,0,2 o:dn g88/lie @s f12,64,4,-22 p-104;ha gl - ca lb
bandlegcurl;mat both bandl:14,16,-176,0 t:1.4,.5,2,.3 cam:60;lie p90 l3,0,0,4,50 hh8,-6,12,95 o:dn n4/ll3,0,0,98,20;ha.l - ca.l gl.l
legcurl;bench:44,58,0,84 roll:1 t:1.4,.5,2.6,.3 cam:60;lie Y58 p90 l3,0,0,8,8 hw19,46,70,10 o:bar n-6/l3,0,0,100,8;ha - ca
wallsit;wall:-14 t:1.8,8,1.6,.5 lower;up f14,42,6 Z-34 p0 hs-2,*-1,2,8/sit40 Z0 f14,42,6 p0 hk1,9,-14,20 o:dn;qu - gl ha
legext;seat:4,60 back:-13,102,-5 roll:0 t:1.5,.7,2.2,.3;sit60 p-5 l86,4,0,94,2 hp21,-5,-3,20 o:par/l86,4,0,5,8;qu
calf;t:1.2,.8,1.8,.4;f10,0,5 g2/f10,0,5,48;ca - fe
slcalf;both wall:44 t:1.2,.8,1.8,.4;fl4,0,3 lr12,180,0,62,20 hw17,126,42,25 o:wall/fl4,0,3,46;ca.l - fe.l sh
dbcalf;db t:1.2,.8,1.8,.4;f10,0,5 A3,90,0,5 o:tf/f10,0,5,48;ca - fe fa
bbcalf;bb t:1.2,.8,1.8,.4;f10,0,5 hc35,14,-25,20 o:bar/f10,0,5,48;ca - fe
machcalf;pads box:12,8,30,52 t:1.2,.8,1.8,.4;f10,0,5,0,8 hs-4,3,20,35 o:bar/f10,0,5,46,8;ca - fe
"""

/** Belly, sides and balance. */
val GYM_CORE = """
plank;mat t:1.4,8,1.4,.8;quad p80 L54,180,0,36,62 A0,0,0,90 o:in q.88 g-55/quad @h p80 l0,0,0,1,-28,58;ab ob - fd gl lb qu
crunch;mat t:1.4,.5,1.9,.4;lie p-90 f12,38,6 hh10,0,-7,88 o:hd g86/c34 cu20 n-6;ab - ob
deadbug;mat both t:1.8,.4,1.6,.3;lie p-90 l92,0,0,90,0 a90,0,0,2 g88/al*172,10,0,3 lr22,0,0,4,10;ab - hf ob
legraise;mat lower t:2.4,.3,1.8,.4;lie p-90 l88,0,0,5,15 hp9,-5,-11,30 o:dn g84/l24,0,0,3,15;ab hf - qu
climber;flow t:.52;quad p66 ll100,0,0,122,10 lr0,0,0,1,-28,58 A0,0,0,2 o:flat g-58/@h ll0,0,0,1,-28,58 lr100,0,0,122,10;ab hf - fd ch qu ob
hollow;mat t:1.4,6,1.4,.6;lie p-90 l3,0,0,2,30 a*172,10,0,3 g86/c22 cu14 l17,0,0,2,30 a168,2,0,3 n14;ab hf - ob qu
hangraise;pbar:226 t:1.5,.4,2,.4;hang hw26,226,0,60 o:bar l4,0,0,8,24 g4/l100,0,0,104,10 p-12 c18 Y4;ab hf - la fa ob
wheelroll;mat wheel lower t:2.4,.3,2,.4;quad H10 p72 c10 g-50 L6,0,0,96,60 hw5,10,42,12 o:bar/quad H10 @f p80 c4 L42,180,0,48,60 a158,-14,0,3 o:bar;ab - la fd ob tr
cabcrunch;mat cab:0,204,36,2,22 ends t:1.6,.5,2,.3 cam:115;lie p14 L4,0,0,94,60 hh10,4,12,20 o:in g-10/p34 c46 cu18 n22;ab - ob
sideplank;mat both t:1.4,8,1.4,.7;quad fitr r80 b-45 ll2,90,0,3,0 lr11,-90,0,3,0 Al0,0,0,90 ol:in ql.88 hpr19,6,0,88 or:hip/quad fitr r72 b0 ll2,90,0,2,0 lr11,-90,0,2,0;ob.l ab - gl.l sd.l
birddog;mat both t:1.4,2,1.4,.3;@table/@h Al92,6,0,3 ol:in ql.05 Lr90,180,0,3,0 g-40;lb gl.r ab - ha.r fd.l
twist;mat t:1.2,.3,1.2,.3;sit0 p-34 c18 f9,46,6,-8 hc4,-8,22,35 o:in t34 n0,12/t-34 n0,-12;ob ab - hf
dbtwist<twist;dbx:.9;hc11,-8,20,30 o:bar/
dbtwist.K<twist;kbg;hc6,-2,17,20 o:in/
bicycle;mat t:1,.3,1,.3;lie p-90 c34 cu14 t-26 hh10,0,-7,88 o:hd l24,0,0,6,20 lr112,0,0,112,0/t26 l24,0,0,6,20 ll112,0,0,112,0 lr24,0,0,6,20;ob ab - hf
pallof;both cab:-74,122,6 bar:8 t:1.4,1,1.8,.4;f15,0,8 Y-5 p4 hc5,-6,10,30 o:up/hc5,-4,*,20;ob ab - fd sd
pallof.R;both band:-74,122,6 wallx:-78 t:1.4,1,1.8,.4;f15,0,8 Y-5 p4 hc5,-6,10,30 o:up/hc5,-4,*,20;ob ab - fd sd
"""

/** Heart and lungs, and walking with weights. */
val GYM_CARDIO = """
farmer;db:1.2 flow slide t:.42;fl8,25,4,-14 fr8,-25,4,36 A3,90,0,4 o:tf g0 Y-3/fl8,2,4 fr8,-14,4,30,8 Y-3/fl8,-25,4,36 fr8,25,4,-14/fl8,-14,4,30,8 fr8,2,4 Y-3;fa ut ab - gl ca qu ob
farmer.K<farmer;nodb kb2
tandem;wallx:-46 flow slide t:.62;fl1,14,2,-10 fr1,-14,2,26 al12,70,0,16 hwr41,122,20,10 or:side15 g0/fl1,1,2 fr3,-10,2,18,6/fl1,-14,2,26 fr1,14,2,-10/fl3,-10,2,18,6 fr1,1,2;ca gl.l gl.r - ab fe sh
march;flow t:.66;ll86,0,0,86,4 fr8,0,5 al-24,10,0,70 ar34,8,0,84 g0/fl8,0,5 lr86,0,0,86,4 al34,8,0,84 ar-24,10,0,70;hf qu - ca ab gl
highknees;flow t:.4;ll92,0,0,96,4 fr8,0,5,26 al-30,10,0,84 ar46,8,0,98 p4 g0/fl8,0,5,26 lr92,0,0,96,4 al46,8,0,98 ar-30,10,0,84;hf qu ca - ab gl
jacks;t:.48,.05,.48,.05;f6,0,6,10 a10,60,0,16 Y-2/f34,0,16,10 a160,86,60,22 Y-3;ca sd - gl qu sg ad
shadowbox;t:.3,.08,.38,.3,.3,.08,.38,.34;fl13,18,10 fr14,-15,30,18 Y-9 p10 y-24 hh7,-12,17,18 o:in q1 g0/hsl-6,3,*,30 ol:dn y-34/hh7,-12,17,18/hsr-8,3,*,30 or:dn y2 fr14,-15,14,34;fd tr ob - ch ca ab
skater;t:.55,.3,.55,.3;fl34,4,8 lr34,236,0,62,10 Y-17 p32 al-24,10,0,40 ar60,-24,0,40 g-10/fr34,4,8 ll34,236,0,62,10 Y-17 p32 ar-24,10,0,40 al60,-24,0,40;gl qu sg - ha ca
burpee;t:.9,.15,.55,.25,.55,.15,.8,.1,.4,.5 pic:3 cam:50;f15,0,10 g0/f15,0,10,30 Y-54 p46 c34 cu12 g-24 hw18,0,50,20 o:flat/quad @h p66 l0,0,0,1,-28,58 A0,0,0,2 o:flat g-60/up f15,0,10,30 Y-54 p46 c34 cu12 g-24 =h20/f13,0,8,40 a172,80,60,6 p0 Y0 g14;qu ch fd - gl ab tr ca;Stand tall|Hands down|Feet back|Feet in|Reach up
rope;jump:1,.5 flow t:.27;f6,0,5,8 Y-3 a16,60,40,62 o:bar g0/f6,0,5,22,7 Y-2 a17,62,40,60;ca - fa sd qu sh
treadwalk;tread:15,3,60 flow slide t:.33 cam:68;fl7,27,4,-14,15 fr7,-27,4,34,15 al-20,6,0,20 ar26,8,0,30 g0 p4/fl7,2,4,0,15 fr7,-14,4,30,24 al4,10,0,18 ar8,8,0,24/fl7,-27,4,34,15 fr7,27,4,-14,15 al26,8,0,30 ar-20,6,0,20/fl7,-14,4,30,24 fr7,2,4,0,15 al8,8,0,24 ar4,10,0,18;gl ca qu - ha hf sh
treadrun;tread:15,1,92 flow slide t:.18 cam:68;fl6,20,3,-6,15 lr-40,0,0,92,20 al-30,10,0,92 ar40,8,0,96 p9 g0 Y-5/fl6,-6,3,12,15 lr8,0,0,104,10 al-18,10,0,90 ar16,4,0,94 Y-6/ll-22,0,0,14,30 lr52,0,0,84,4 al20,6,0,94 ar-24,10,0,90 free Y113 X0 Z2/lr0,0,0,10 fr6,20,3,-6,15 ll-40,0,0,92,20 ar-30,10,0,92 al40,8,0,96 Y-5/fr6,-6,3,12,15 ll8,0,0,104,10 ar-18,10,0,90 al16,4,0,94 Y-6/lr-22,0,0,14,30 ll52,0,0,84,4 ar20,6,0,94 al-24,10,0,90 free Y113 X0 Z2;qu ca ha gl - hf sh
bikeride;bike flow slide t:.32 cam:60;free Y97 Z-17 p30 c12 g-4 hw19,112,44,20 o:bar fl9,16,3,10,20 fr9,16,3,2,54/fl9,-1,3,18,37 fr9,33,3,4,37/fl9,16,3,2,54 fr9,16,3,10,20/fl9,33,3,4,37 fr9,-1,3,18,37;qu gl - ha ca hf
bikehard<bikeride;t:.22 cam:60;p38 c16
crosstrain;cross flow slide t:.42 cam:58;free Y111 Z-2 p6 g0 fl12,26,2,0,24 fr12,-22,2,18,24 hwl20,124,24,10 hwr20,124,48,10 o:up/free Y110 fl12,4,2,2,17 fr12,0,2,8,36 hwl20,125,36,10 hwr20,125,36,10/free Y111 fl12,-22,2,18,24 fr12,26,2,0,24 hwl20,124,48,10 hwr20,124,24,10/free Y110 fl12,0,2,8,36 fr12,4,2,2,17 hwl20,125,36,10 hwr20,125,36,10;qu gl - ha la ch ca
"""

/** Stretches, and exercises for people who take it easy: at a wall, on a chair or on the floor. */
val GYM_EASY = """
catcow;mat t:2.4,.8,2.4,.8;@table c36 cu12 n26/quad @h c-24 cu-10 g14;ab lb - ob ~ mb;Round your back, breathe out|Let it sink, breathe in
childpose;mat t:2.2,7,2,.8;@table/lie @s p84 c30 cu10 L74,16,0,150,60 a*170,8,0,3 o:dn n4;~ la lb gl ad
hipflexor;mat both t:1.8,5,1.6,.6;lie p2 Ll4,180,0,86,55 fr10,46,4 hkr0,8,-7,20 or:dn hpl18,6,0,85 ol:hip/lie @f p-2 Ll34,180,0,56,55 fr10,46,4;~ hf.l qu.l
seatfold;mat t:2.4,6,2.2,.8 cam:60;sit0 p-2 l*88,5,4,3,-8 hk4,8,-1,15 o:dn/sit0 p34 c40 cu10 l*88,5,4,3,-10 hf3,3,-2,30 o:dn n-6;~ ha lb ca
doorchest;frame:9,47 t:1.8,6,1.6,.8;fl9,22,4 fr10,-16,8,22 hw49,152,3,88 o:wall Z-4/=h88 Z12 p5;~ ch fd bi
cobra;mat t:2.2,5,2,.8;lie p90 l3,0,0,2,60 hw22,0,28,5 o:flat n4/lie p90 c-46 cu-12 =h5 g14;lb - gl tr mb ~ ab
downdog;t:2.2,6,2,.8;@table A8,0,0,2/quad @h p142 l100,0,0,3,*0 a172,0,0,2 o:flat n4;fd tr - ut mb ~ ha ca la
thread;mat both t:2,5,1.8,.6;@table/lie @f p122 t-46 L0,0,0,88,85 Al*92,-86,0,5 ol:sup hwr12,0,80,40 n30,-34 s-6;~ mb.l rd.l ut.l - ob
surya;t:2.7,1.7;f8,0,4 hc3,-6,16,70 o:pray g0/a170,84,60,5 o:in p-3 c-14 cu-10 g32/p108 c40 cu18 Y-6 hw21,0,14,20 o:flat n8/fl8,0,4 fr9,-128,2,66 Y-20 Z36 p55 c12 cu0 hw21,0,14,20 o:flat g16/quad @h p66 l0,0,0,1,-28,58 A0,0,0,2 o:flat g-62/quad @f sl Z15 hov1 p112 c-50 cu-30 L55,180,0,41,0,62 =h30 n-50/lie sl Z-20 p90 l3,0,0,2,62 c-42 cu-12 =h10 g14/quad @h p142 l98,0,0,3,*0 a172,0,0,2 o:flat n4/fr8,0,4 fl9,-128,2,66 Y-20 Z36 p55 c12 cu0 hw21,0,14,20 o:flat g16/p108 c40 cu18 Y-6 hw21,0,14,20 o:flat n8/a170,84,60,5 o:in p-3 c-14 cu-10 g32/a7,25,0,12 o:n;ch fd qu - tr ab lb gl ~ ha hf ca;Prayer|Raised arms|Hand to foot|Lunge|Plank|Eight points|Cobra|Mountain|Lunge|Hand to foot|Raised arms|Stand tall
worldstretch;both t:2.2,5,2,.7;fl12,52,4 fr10,-52,2,62 Y-28 p58 c22 w.62 hwr8,1,38,0 or:flat hwl30,1,36,20 ol:flat g-40/=hr t50 p54 Al176,90,0,3 ol:fw g40,-10;hf.r ob - gl.l qu.l ~ ha.l mb ch.l
wallpush;lower wall:62 t:2,.3,1.5,.4;f10,0,4 Z17 p13 hw22,134,59,45 o:wall g2/f10,0,4,10 Z27 p22 =h45;ch - fd tr
closewall;lower wall:62 t:2,.3,1.5,.4;f10,0,4 Z17 p13 hw13,132,59,12 o:wall14 g2/f10,0,4,10 Z27 p22 =h38;tr - ch fd
palmpress;t:1.2,6,1.2,.8;f11,0,7 hc4,-6,20,45 o:pray g0/hc3,0,15,75 o:pray;ch - fd bi tr
wallslide;wall:-13 t:2,.5,2,.5;f11,12,6 Z-10 a66,94,90,112 o:fw g2/a158,92,90,20;mb sd - ut rd fd
standw;t:1.4,2,1.6,.4;f11,0,7 a52,74,72,118 o:fw g2/a40,116,80,128 sh-6;mb rd - la ut
bottleraise;bot t:1.5,.6,2.2,.3;f11,0,7 a6,20,0,8 o:tf/a88,8,0,5 o:up;fd - ch ut
seatext;both chair:-6 t:1.4,2,1.7,.3;sit46 p0 f10,38,5 hp21,-2,-4,20 o:dn g0/Ll84,4,0,4,-6;qu.l - hf.l fe.l
standcurl;both chair:43 t:1.4,.8,1.8,.3;f8,0,4 p6 hw12,87,16,25 o:dn g0/ll1,180,0,108,0;ha.l - ca.l gl.l
sidelegs;both chair:43 t:1.4,.8,1.8,.3;f8,0,4 p6 hw12,87,16,25 o:dn g0/Ll32,90,0,2,-4;sg.l - gl.l ob.r
backkick;both wall:54 t:1.4,1,1.8,.3;f8,0,4 p6 hw17,126,51,30 o:wall g0/Ll30,180,0,3,0 p10;gl.l - ha.l lb
wallplank;wall:56 t:1.4,8,1.4,.8;f10,16,4 Z4 p2 A78,4,0,98 o:in q.88 g0/f10,0,4,14 Z19 p16 A74,4,0,106;ab - ob fd gl
kneelift;both chair:-18 t:1.3,.6,1.7,.3;sit46 p2 f10,36,4 hp22,-1,-5,40 o:dn g0/Ll118,4,0,98,0;hf.l ab - qu.l
standside;both t:1.3,.5,1.6,.3;f10,0,6 hhl11,1,-6,88 ol:hd hpr19,5,1,85 or:hip/ll88,58,34,104,10 b26;ob.l - ab hf.l sg.r
chairmarch;chair:-12 flow t:.6;sit46 p4 Ll112,4,0,92,0 fr10,36,4 al-28,8,0,84 ar46,8,0,92 g0/fl10,36,4 Lr112,4,0,92,0 al46,8,0,92 ar-28,8,0,84;hf - ab qu fd
onelegstand;both chair:0,90,43 t:1.4,6,1.4,.6;f8,0,4 hwl29,83,5,30 ol:flat65 hpr19,5,1,85 or:hip g0/lr44,4,0,78,6;sg.l fe.l - gl.l ca.l ab sh
calfstretch;both wall:60 t:1.8,6,1.6,.6;fl8,-14,0 fr8,14,2 p9 hw18,126,57,30 o:wall g0/fl8,-46,0 fr8,14,2 p16 Z11;~ ca.l - ab
neckstretch;t:2,2.6,1.8,.3,2,2.6,1.8,.3;f11,0,7 n0/n0,0,34/n0/n0,0,-34;~ ne ut
seattwist;both chair:-14 t:2.2,6,2,.8;sit46 p0 f12,36,5 hk0,9,-10,20 o:dn g0/t44 n0,34 hkr-24,9,-6,20 or:dn hwl20,72,-30,40 ol:bk;~ ob lb gl
sidebend;t:2.2,2.6,2,.4,2.2,2.6,2,.4;f12,0,6 hh5,29,0,55 o:sup g0/hh5,29,0,55 b32 X-4/hh5,29,0,55/hh5,29,0,55 b-32 X4;~ ob la
sidelift;mat both t:1.4,.8,1.8,.3;lie r-88 l3,0,0,3,0 ar*172,90,0,20 hsl4,-22,26,20 ol:dn n0,0,-14/ll36,90,0,2,0;sg.l - gl.l ob.l
clam;mat both t:1.4,.8,1.8,.3;lie r-88 l48,0,0,92,0 ar*172,90,0,20 hsl4,-22,26,20 ol:dn n0,0,-14/ll52,46,50,92,0;sg.l gl.l
squeeze;mat t:1,5,1,2;lie p-90 f12,40,6 A*88,12,0,2 o:dn g88/lie p-94;gl - ab
pronelift;mat both t:1.4,1.4,1.8,.4;lie p90 l3,0,0,2,60 hh7,-5,13,95 o:dn n0/ll15,180,0,2,50;gl.l - ha.l lb
slr;mat both t:1.6,.8,2,.4;lie p-90 ll*2,8,0,2,-10 fr12,40,6 A*88,12,0,2 o:dn g88/ll40,4,0,2,-12;qu.l hf.l - ab
quadset;mat both cush:12,6,39,22,10,16 t:1,5,1,1.6;sit0 p-16 ll84,8,4,14,-4 lr*88,8,4,3,-4 hw23,0,-28,10 o:flat180/ll*88,8,4,2,-10;qu.l
seatcalf;chair:-14 t:1.2,.8,1.7,.4;sit46 p0 f12,37,5 hk0,9,-10,20 o:dn g0/f12,37,5,42;ca - fe
toeraise;wall:-24 t:1.2,1,1.6,.4;f11,0,5 Z-14 p-6 hp20,-4,-11,20 o:wallb180 g0/f11,0,5,-24;sh - fe
seatbox;chair:-18 t:.3,.08,.38,.3,.3,.08,.38,.34;sit46 p6 f14,38,8 hh7,-12,17,18 o:in q1 g0/hsl-6,3,*,30 ol:dn t-16/hh7,-12,17,18/hsr-6,3,*,30 or:dn t16;fd tr - ob ab ch
"""
