"""Attacks firestore.rules on a local Firestore emulator, as four different people. Nothing here touches the real Firebase project.

    java -jar cloud-firestore-emulator.jar --host 127.0.0.1 --port 8181 --rules firestore.rules
    python tools/test_rules.py 8181
"""
import base64, json, sys, time, urllib.error, urllib.request

PORT = sys.argv[1] if len(sys.argv) > 1 else "8181"
ROOT = "projects/cv-expense-ef7de/databases/(default)/documents"
URL = f"http://127.0.0.1:{PORT}/v1/{ROOT}"
bad = 0


def token(uid):
    enc = lambda o: base64.urlsafe_b64encode(json.dumps(o).encode()).rstrip(b"=").decode()
    now = int(time.time())
    return enc({"alg": "none", "typ": "JWT"}) + "." + enc({"iss": "https://securetoken.google.com/cv-expense-ef7de", "aud": "cv-expense-ef7de", "sub": uid, "user_id": uid, "iat": now, "exp": now + 3600, "auth_time": now, "firebase": {"sign_in_provider": "google.com", "identities": {}}}) + "."


def call(who, url, body=None, method=None):
    r = urllib.request.Request(url, json.dumps(body).encode() if body is not None else None, {"Content-Type": "application/json", **({"Authorization": "Bearer " + token(who)} if who else {})}, method=method)
    try:
        with urllib.request.urlopen(r, timeout=20) as x:
            return x.status, json.loads(x.read() or b"{}")
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode()[:300]


def val(v):
    if isinstance(v, bool): return {"booleanValue": v}
    if isinstance(v, int): return {"integerValue": str(v)}
    if isinstance(v, float): return {"doubleValue": v}
    if isinstance(v, list): return {"arrayValue": {"values": [val(x) for x in v]}}
    if isinstance(v, dict): return {"mapValue": {"fields": {k: val(x) for k, x in v.items()}}}
    return {"stringValue": v}


def put(path, data, stamp=None, exists=None):
    """One write of a batch. [stamp] names a field that the server fills with its own time."""
    w = {"update": {"name": f"{ROOT}/{path}", "fields": {k: val(v) for k, v in data.items()}}}
    if stamp: w["updateTransforms"] = [{"fieldPath": stamp, "setToServerValue": "REQUEST_TIME"}]
    if exists is not None: w["currentDocument"] = {"exists": exists}
    return w


def change(path, data, stamp=None):
    """Changes only the fields named, like update() in the app."""
    return {**put(path, data, stamp, exists=True), "updateMask": {"fieldPaths": list(data)}}


def commit(who, *writes): return call(who, f"{URL}:commit", {"writes": list(writes)})[0]
def rm(path): return {"delete": f"{ROOT}/{path}"}
def get(who, path): return call(who, f"{URL}/{path}")[0]
def listing(who, path, name): return call(who, f"{URL}/{path}:runQuery" if path else f"{URL}:runQuery", {"structuredQuery": {"from": [{"collectionId": name}]}})[0]


def where(who, path, name, field, op, value): return call(who, f"{URL}/{path}:runQuery" if path else f"{URL}:runQuery", {"structuredQuery": {"from": [{"collectionId": name}], "where": {"fieldFilter": {"field": {"fieldPath": field}, "op": op, "value": value}}}})[0]


def check(what, got, ok):
    global bad
    good = (got in (200, 404)) if ok else got == 403
    if not good: bad += 1
    print(("ok   " if good else "WRONG") + f" {'may ' if ok else 'must not '}{what}" + ("" if good else f"   -> {got}"))


CARD = {"name": "Asha", "hue": 2, "rank": 1, "streak": 3, "days": 9, "monday": 20443, "week": [1, 2, 3, 0, 0, 0, 0], "last": 20445, "meals": [], "mealsDay": 20445}
HI = {"name": "Asha", "hue": 2}

# clean start, as the emulator's own administrator
urllib.request.urlopen(urllib.request.Request(f"http://127.0.0.1:{PORT}/emulator/v1/{ROOT}", method="DELETE"), timeout=20).read()

print("-- the diary")
check("write your own day", commit("asha", put("startrack/asha/d/d20443", {"w": 61.5}, "t")), True)
check("read your own day", get("asha", "startrack/asha/d/d20443"), True)
check("list your own days", listing("asha", "startrack/asha", "d"), True)
check("ask for your own changes since a time", where("asha", "startrack/asha", "d", "t", "GREATER_THAN", {"timestampValue": "2026-01-01T00:00:00Z"}), True)
check("ask for somebody's changes", where("bela", "startrack/asha", "d", "t", "GREATER_THAN", {"timestampValue": "2026-01-01T00:00:00Z"}), False)
check("read somebody's day", get("bela", "startrack/asha/d/d20443"), False)
check("read a day without signing in", get(None, "startrack/asha/d/d20443"), False)
check("list somebody's days", listing("bela", "startrack/asha", "d"), False)
check("write into somebody's diary", commit("bela", put("startrack/asha/d/d20443", {"w": 90.0}, "t")), False)
check("delete somebody's day", commit("bela", rm("startrack/asha/d/d20443")), False)
check("fake the time of a change", commit("asha", put("startrack/asha/d/d1", {"t": "2030"})), False)

print("-- the locked copy of the Cycle section")
KEY = {"referenceValue": f"{ROOT}/startrack/asha/d/cyc"}
check("write the head of your own copy", commit("asha", put("startrack/asha/d/cyc", {"s": "c2FsdA==", "v": "seal"}, "t")), True)
check("write your own locked days", commit("asha", put("startrack/asha/d/cycQm9v", {"m": {"a1": "locked", "b2": "locked"}}, "t")), True)
check("list your own copy", where("asha", "startrack/asha", "d", "__name__", "GREATER_THAN_OR_EQUAL", KEY), True)
check("list somebody's copy", where("bela", "startrack/asha", "d", "__name__", "GREATER_THAN_OR_EQUAL", KEY), False)
check("read the head of somebody's copy", get("bela", "startrack/asha/d/cyc"), False)
check("read somebody's locked days", get("bela", "startrack/asha/d/cycQm9v"), False)
check("read a copy without signing in", get(None, "startrack/asha/d/cyc"), False)
check("mark somebody's copy as deleted", commit("bela", put("startrack/asha/d/cyc", {"x": True}, "t")), False)
check("delete somebody's copy", commit("bela", rm("startrack/asha/d/cyc")), False)
check("delete your own locked days", commit("asha", rm("startrack/asha/d/cycQm9v")), True)

print("-- codes")
check("reserve a code", commit("asha", put("startrack_codes/K7MQ2XPD", {"uid": "asha"})), True)
check("look a code up", get("bela", "startrack_codes/K7MQ2XPD"), True)
check("look a code up without signing in", get(None, "startrack_codes/K7MQ2XPD"), False)
check("list every code", listing("bela", "", "startrack_codes"), False)
check("find your own code", where("asha", "", "startrack_codes", "uid", "EQUAL", val("asha")), True)
check("find somebody's code by who they are", where("bela", "", "startrack_codes", "uid", "EQUAL", val("asha")), False)
check("take over a code", commit("bela", put("startrack_codes/K7MQ2XPD", {"uid": "bela"})), False)
check("make a code for somebody else", commit("bela", put("startrack_codes/AAAA2222", {"uid": "asha"})), False)
check("make a code that is not a code", commit("bela", put("startrack_codes/hello", {"uid": "bela"})), False)
check("delete somebody's code", commit("bela", rm("startrack_codes/K7MQ2XPD")), False)

print("-- cards")
check("write your own card", commit("asha", put("startrack_cards/asha", CARD)), True)
check("write your own card", commit("bela", put("startrack_cards/bela", {**CARD, "name": "Bela"})), True)
check("put your weight on the card", commit("asha", put("startrack_cards/asha", {**CARD, "weight": 60})), False)
check("write somebody's card", commit("bela", put("startrack_cards/asha", CARD)), False)
check("read a stranger's card", get("bela", "startrack_cards/asha"), False)
check("list all cards", listing("bela", "", "startrack_cards"), False)

print("-- becoming friends")
check("let yourself in without being asked", commit("bela", put("startrack_cards/asha/friends/bela", {}, "at")), False)
check("cheer a stranger", commit("bela", put("startrack_cards/asha/cheers/bela", {"name": "Bela", "kind": 0}, "at")), False)
check("ask in somebody else's name", commit("chan", put("startrack_cards/asha/asks/bela", HI, "at")), False)
check("ask yourself", commit("asha", put("startrack_cards/asha/asks/asha", HI, "at")), False)
check("send a huge name", commit("bela", put("startrack_cards/asha/asks/bela", {"name": "x" * 500, "hue": 1}, "at")), False)
check("ask somebody", commit("bela", put("startrack_cards/asha/asks/bela", {"name": "Bela", "hue": 1}, "at")), True)
check("ask twice", commit("bela", put("startrack_cards/asha/asks/bela", {"name": "Bela", "hue": 1}, "at")), False)
check("read somebody's requests", listing("chan", "startrack_cards/asha", "asks"), False)
check("see whether the request was answered", get("bela", "startrack_cards/asha/asks/bela"), False)
check("accept for them", commit("bela", put("startrack_cards/asha/friends/bela", {}, "at"), put("startrack_cards/bela/friends/asha", {}, "at")), False)
check("accept a request", commit("asha", put("startrack_cards/asha/friends/bela", {}, "at"), put("startrack_cards/bela/friends/asha", {}, "at"), rm("startrack_cards/asha/asks/bela")), True)
check("read a friend's card", get("bela", "startrack_cards/asha"), True)
check("read a friend's card, the other way", get("asha", "startrack_cards/bela"), True)
check("read a friend of a friend", get("chan", "startrack_cards/asha"), False)
check("read a friend's diary", get("bela", "startrack/asha/d/d20443"), False)
check("read a friend's copy of the Cycle section", get("bela", "startrack/asha/d/cyc"), False)
check("read a friend's friends list", listing("bela", "startrack_cards/asha", "friends"), False)
check("bring a third person into somebody's list", commit("bela", put("startrack_cards/asha/friends/chan", {}, "at")), False)
check("list your own friends", listing("asha", "startrack_cards/asha", "friends"), True)
check("list your own requests", listing("asha", "startrack_cards/asha", "asks"), True)
check("cheer a friend", commit("bela", put("startrack_cards/asha/cheers/bela", {"name": "Bela", "kind": 1}, "at")), True)
check("cheer in somebody else's name", commit("bela", put("startrack_cards/asha/cheers/chan", {"name": "Chan", "kind": 1}, "at")), False)
check("send your own words as a cheer", commit("bela", put("startrack_cards/asha/cheers/bela", {"name": "Bela", "kind": "rude"}, "at")), False)
check("read your own cheers", listing("asha", "startrack_cards/asha", "cheers"), True)
check("clear a cheer you got", commit("asha", rm("startrack_cards/asha/cheers/bela")), True)
check("read somebody's cheers", listing("bela", "startrack_cards/asha", "cheers"), False)

print("-- refusing and leaving")
check("ask somebody", commit("chan", put("startrack_cards/asha/asks/chan", {"name": "Chan", "hue": 1}, "at")), True)
check("refuse a request", commit("asha", {**put("startrack_cards/asha/asks/chan", {"no": True}, exists=True), "updateMask": {"fieldPaths": ["no"]}}), True)
check("ask again after a refusal", commit("chan", put("startrack_cards/asha/asks/chan", {"name": "Chan", "hue": 1}, "at")), False)
check("delete the refusal", commit("chan", rm("startrack_cards/asha/asks/chan")), False)
check("let yourself in after a refusal", commit("chan", put("startrack_cards/asha/friends/chan", {}, "at")), False)
check("remove a friend on both sides", commit("asha", rm("startrack_cards/asha/friends/bela"), rm("startrack_cards/bela/friends/asha")), True)
check("read the card after being removed", get("bela", "startrack_cards/asha"), False)
check("cheer after being removed", commit("bela", put("startrack_cards/asha/cheers/bela", {"name": "Bela", "kind": 1}, "at")), False)
check("come back alone after being removed", commit("bela", put("startrack_cards/asha/friends/bela", {}, "at")), False)

print("-- competitions")
check("put your level on the card", commit("asha", put("startrack_cards/asha", {**CARD, "level": 4})), True)
# asha and dev become friends, so asha can ask dev. Bela is no longer her friend, chan never was.
commit("dev", put("startrack_cards/asha/asks/dev", {"name": "Dev", "hue": 3}, "at"))
check("accept a request", commit("asha", put("startrack_cards/asha/friends/dev", {}, "at"), put("startrack_cards/dev/friends/asha", {}, "at"), rm("startrack_cards/asha/asks/dev")), True)
C = "startrack_comps/c1"
COMP = {"owner": "asha", "name": "Step week", "start": 20444, "end": 20450, "mode": 1, "metrics": ["0|70000||"], "people": ["asha", "dev"], "names": {"asha": "Asha", "dev": "Dev"}}
ME = {"name": "Asha", "hue": 2, "v": [0.0], "goal": [], "hit": [], "today": [0.0], "day": 20444}
check("start a competition with a friend", commit("asha", put(C, COMP, "at"), put(f"{C}/p/asha", ME, "at")), True)
check("start one with a stranger", commit("asha", put("startrack_comps/c2", {**COMP, "people": ["asha", "chan"]}, "at")), False)
check("start one with a friend and a stranger", commit("asha", put("startrack_comps/c2", {**COMP, "people": ["asha", "dev", "chan"]}, "at")), False)
check("start one with someone who removed you", commit("asha", put("startrack_comps/c2", {**COMP, "people": ["asha", "bela"]}, "at")), False)
check("start one in somebody else's name", commit("chan", put("startrack_comps/c2", {**COMP, "owner": "asha"}, "at")), False)
check("start one with nobody", commit("asha", put("startrack_comps/c2", {**COMP, "people": ["asha"]}, "at")), False)
check("put the same friend in twice", commit("asha", put("startrack_comps/c2", {**COMP, "people": ["asha", "dev", "dev"]}, "at")), False)
check("start one that lasts for years", commit("asha", put("startrack_comps/c2", {**COMP, "end": 21444}, "at")), False)
check("start one with ten things to count", commit("asha", put("startrack_comps/c2", {**COMP, "metrics": ["0|1||"] * 10}, "at")), False)
check("hide something else in it", commit("asha", put("startrack_comps/c2", {**COMP, "weight": 60}, "at")), False)
check("see a competition you are in", get("dev", C), True)
check("find the competitions you are in", where("dev", "", "startrack_comps", "people", "ARRAY_CONTAINS", val("dev")), True)
check("see a competition you are not in", get("chan", C), False)
check("list every competition", listing("chan", "", "startrack_comps"), False)
check("find somebody else's competitions", where("chan", "", "startrack_comps", "people", "ARRAY_CONTAINS", val("asha")), False)
check("join", commit("dev", put(f"{C}/p/dev", {**ME, "name": "Dev"}, "at")), True)
check("see everyone's totals", listing("dev", C, "p"), True)
check("see the totals when you are not in it", listing("chan", C, "p"), False)
check("write somebody else's totals", commit("dev", put(f"{C}/p/asha", ME, "at")), False)
check("join one you were not asked to", commit("chan", put(f"{C}/p/chan", ME, "at")), False)
check("put more than totals in", commit("dev", put(f"{C}/p/dev", {**ME, "diary": "all of it"}, "at")), False)
check("let yourself in", commit("chan", change(C, {"people": ["asha", "dev", "chan"]}, "at")), False)
check("bring a friend in after it started", commit("dev", change(C, {"people": ["asha", "dev", "chan"]}, "at")), False)
check("change it when it is not yours", commit("dev", change(C, {"end": 20460}, "at")), False)
check("throw someone else out", commit("dev", change(C, {"people": ["dev"]}, "at")), False)
check("make it a week longer", commit("asha", change(C, {"end": 20457}, "at")), True)
check("change what counts after it started", commit("asha", change(C, {"metrics": ["0|1||"]}, "at")), False)
check("bring a stranger in after it started", commit("asha", change(C, {"people": ["asha", "dev", "chan"]}, "at")), False)
check("leave, taking your totals", commit("dev", rm(f"{C}/p/dev"), change(C, {"people": ["asha"]}, "at")), True)
check("see it after leaving", get("dev", C), False)
check("write totals after leaving", commit("dev", put(f"{C}/p/dev", {**ME, "name": "Dev"}, "at")), False)
check("start another", commit("asha", put("startrack_comps/c3", COMP, "at"), put("startrack_comps/c3/p/asha", ME, "at")), True)
commit("dev", put("startrack_comps/c3/p/dev", {**ME, "name": "Dev"}, "at"))
check("delete one that is not yours", commit("dev", rm("startrack_comps/c3")), False)
check("delete it for everyone", commit("asha", rm("startrack_comps/c3/p/asha"), rm("startrack_comps/c3/p/dev"), rm("startrack_comps/c3")), True)

print("-- CVExpense still works as before")
TXN = {"type": "expense", "amount": 120, "date": "2026-12-21", "category": "food"}
check("write your own expense", commit("asha", put("users/asha/transactions/a", TXN)), True)
check("write a broken expense", commit("asha", put("users/asha/transactions/b", {**TXN, "amount": -5})), False)
check("read somebody's expenses", get("bela", "users/asha/transactions/a"), False)
check("read something no rule mentions", get("asha", "other/thing"), False)

print(f"\n{'ALL GOOD' if not bad else str(bad) + ' WRONG'}")
sys.exit(1 if bad else 0)
