package cvapps.startrack.data

/**
 * What every exercise asks of every joint: eight digits for knee, hip, ankle, lower back, neck, shoulder, elbow and wrist.
 * 0 is nothing, 1 a small or gentle move, 2 the weight of the body or a medium load, 3 heavy, deep, twisting or with an impact. [Fit] compares it with what a joint that hurts may still do.
 *
 * Every exercise needs its digits. One that has none counts as 3 for every joint: forgetting it keeps it away from people with an injury instead of hurting them, and LoadTest fails until it is here.
 */
internal object Load {
    private val all: Map<String, String> by lazy { val m = HashMap<String, String>(); for ((pre, text) in listOf("" to GYM, "y." to YOGA, "d." to DANCE)) text.split(' ', '\n').filter { it.isNotBlank() }.map { it.trim() }.chunked(2).forEach { (id, d) -> require(d.length == 8 && m.put(pre + id, d) == null) { id } }; m }
    val ids get() = all.keys
    fun of(id: String) = all[id] ?: if (id.startsWith("+")) "00000000" else "33333333"

    // knee hip ankle back neck shoulder elbow wrist
    private const val GYM = """
pushup 00111223 kneepush 20011212 inclpush 00110212 widepush 00111323 declpush 00121323 dand 01122323 dbbench 00010221 dbfloor 00000121 dbincl 00010221 bbbench 00011222 bbincl 00011222 machpress 00000221 cabpress 00010211 bandpress 00000111 kbfloor 00000122 chestdip 00011332 wallpush 00000111
slowpush 20011222 dbfly 00010211 floorfly 00000211 cabfly 00010211 pecdeck 00000210 bandfly 00000211 palmpress 00000112
pike 01112323 planktap 01111213 wallhold 00123323 dbpress 00022221 arnold 00022321 bbpress 00033322 machshoulder 00011221 bandshoulder 00011211 kbpress 00022222 bottleraise 00011211
armcircle 00001100 dblat 00011211 cablat 00011211 bandlat 00001211 yraise 00012200 dbrear 01021211 facepull 00001211 bandpull 00000111 revdeck 00000110 standw 00000100
bagrow 11022121 superman 01022100 dbrow 01011121 dbchest 00001121 bbrow 12032222 cabrow 11011121 machrow 00000111 bandrow 00010111 kbrow 01011121 invrow 00011221
snowangel 00012200 pullup 00012332 chinup 00012232 negpull 10112332 pulldown 00011221 bandpulldown 00000211 dbpullover 00011212 strpull 00010111 wallslide 00001200
bagcurl 00010121 dbcurl 00010121 hammer 00010121 inclcurl 00001221 bbcurl 00011132 cabcurl 00010121 bandcurl 00000111
chairdip 00001323 diamond 00111333 dbext 00022232 kick 01011121 skull 00000232 closeb 00011222 pushdown 00010121 bandpush 00000111 bardip 00001332 closewall 00000111
squat 22210000 sitstand 22110000 baithak 33320100 jumpsquat 33332000 pistol 33320000 dbsquat 22221111 goblet 22221111 bbsquat 33233211 frontsquat 33233213 legpress 33230000 bandsquat 22211111
goodm 12021100 sldl 23220000 rdl 12021111 bbrdl 23131121 deadlift 23132222 kbdeadlift 22121111 swing 23132222 bandhinge 12021100 pullthrough 12020111 backext 12021000
splitsquat 22210000 revlunge 22210000 stepup 22210000 sidelunge 33210000 walklunge 33210000 dblunge 33221111 bulgarian 33321111 dbstep 33221111 kblunge 33221111 bblunge 33333211
bridge 11011000 slbridge 22111000 donkey 21011102 dbbridge 12011000 hipthrust 23121000 bandwalk 12100000 cabkick 22210000 sidelegs 11100000 backkick 11110000 sidelift 01000000 clam 01000000 squeeze 00000000
walkout 21111000 slidecurl 22111000 bandlegcurl 21100000 legcurl 21110000 standcurl 11100000 pronelift 01010000
wallsit 32100000 legext 31100000 seatext 10000000 slr 11010000 quadset 10000000
calf 10200000 slcalf 21300000 dbcalf 10211111 bbcalf 21322211 machcalf 31310000 seatcalf 00100000 toeraise 00100000
plank 01111110 crunch 00022000 deadbug 01010100 legraise 02021000 climber 22222213 hollow 02032100 hangraise 02021222 wheelroll 21031332 cabcrunch 21032111 wallplank 00000100 kneelift 01010000
sideplank 12111210 birddog 21011102 twist 01031000 bicycle 01022000 dbtwist 02031111 farmer 22222222 pallof 00010111 standside 11111000
march 11100000 jacks 33321200 shadowbox 11111221 highknees 33321000 skater 33321000 burpee 33332323 rope 33321112 treadwalk 22210000 treadrun 33321000 bikeride 11110001 bikehard 22111001 crosstrain 21110111 chairmarch 01000000 seatbox 00001211
onelegstand 11200000 tandem 11100000
catcow 21011102 childpose 22211100 hipflexor 22110000 seatfold 12020000 doorchest 00000200 cobra 01022112 downdog 11111212 thread 21012202 worldstretch 23222202 surya 22222212 calfstretch 00100000 neckstretch 00002000 seattwist 01021000 sidebend 00011200
"""
    private const val YOGA = """
arrive 11000000 chair 00000000 neck 00002000 shoulder 00001100 side 00011200 kati 11021000 janu 21110000 cat 21011102 titli 22010000 chtada 00001200 chcat 00011000 chside 00011200 chmarch 01000000
chsun 01011100 halfsun 11021100 surya 22222212 moon 22121100
tada 00101200 utkata 22211200 hasta 11021000 halfwheel 01022000 trikona 12121100 vira1 22211200 vira2 22201100 anjaney 22111100 goddess 22101100 angle 22212200 wide 12021000 garland 33310000 parvata 11111212 chdog 11010100 sitstand 22110000 chwar 22110100
chtree 11200000 ekapada 11200000 walltree 12200000 tree 12201100 eagle 33211200 dancer 33232200 vira3 23221100 halfmoon 23221102 sideplank 12111212 crow 23122323
danda 01010000 bhadra 22010000 vajra 32200000 janushir 22021000 paschim 12021000 wideseat 13031000 cowface 33011310 boat 02021000 halfcamel 21022000 camel 21133200 frog 32201210 shashanka 22211100 chfold 01021000 chhip 22010000
chtwist 01011000 vakra 11021000 matsyendra 22021000 thread 21012202
makara 00011100 sphinx 00011110 cobra 01022112 locust 01022000 plank 01111213 lowplank 00111333 puppy 21012201 bow 21032200 balasana 22211100
setu 11012100 cycle 12021000 oneleg 01010000 legs 02021000 halfplough 02020000 wind 11010000 onewind 11010000 legstretch 01010000 figure4 22010000 happybaby 22010000 lyingtwist 11011100 lyingbutterfly 22000000
viparita 01010000 sarvanga 00033211 hala 02033211 matsya 00023110
b.belly 00000000 b.long 00000000 b.ujjayi 00000000 b.sheetali 00000000 b.box 00000000 b.nadi 00000100 b.bhramari 00000100 b.kapal 00012000 b.bhastrika 00012200
dhyana 00000000 nidra 00000000 shava 00000000 parsva 00000000 chrest 00000000
"""
    private const val DANCE = """
march 11100000 step 11100000 roll 10001100 reach 11010200 heel 11100000 hips 11010000
thumka 12010100 bulb 10000110 latka 12120100 hero 11100100 nazar 11010100 dhak 10021100 naagin 22110200 matka 12010100 taal 11100100 bahein 10010100 hook 22210100 dhoom 33331100
dhamaal 11111200 phuman 10001201 chaal 12210100 jhummar 11000100 chaffa 22210100 mirza 11100100 faslan 11021100 morni 11100100 luddi 11110100 dhamaalj 33331200 punjab 33331100
betaali 11110100 trantaali 11110100 dodhiyu 22210100 hinch 12210100 popat 11100100 garba 11110100 fudardi 22210100 dandiya 11110111 raas 11110111 raaslow 22210111
merengue 11110000 salsa 11110000 cumbia 11110100 reggae 22210100 chacha 11110000 mambo 11110000 grape 11110000 vstep 11110100 box 11110000 knee 12110200 kick 22210110 squat 22210100 twist 32220100 jack 11110100 jumpjack 33321200
sway 11100000 breath 00000100 side 00010100 chest 00010100 shake 11100000
"""
}
