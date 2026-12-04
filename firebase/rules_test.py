"""Checks firestore.rules (and the unused storage.rules) against the local Firebase emulators.

Start the emulators first (from this folder, Java 21 on PATH):
    firebase emulators:start --project demo-lhgo --only auth,firestore,storage
then run:  python rules_test.py

Everything here talks to 127.0.0.1 only; the accounts are throwaway emulator
accounts. Data is wiped at the start of each run.
"""
import base64
import json
import sys
import time

import requests

HOST = "127.0.0.1"
PROJECT = "demo-lhgo"
BUCKET = f"{PROJECT}.appspot.com"
AUTH = f"http://{HOST}:9099/identitytoolkit.googleapis.com/v1"
DB = f"projects/{PROJECT}/databases/(default)"
DOCS = f"http://{HOST}:8080/v1/{DB}/documents"
STORAGE = f"http://{HOST}:9199/v0/b/{BUCKET}/o"
KEY = "demo-key"
PASSWORD = "emulator-only-1"  # throwaway, emulator only

failures = []


def check(name, ok):
    print(("PASS " if ok else "FAIL ") + name)
    if not ok:
        failures.append(name)


def reset():
    requests.delete(f"http://{HOST}:8080/emulator/v1/{DB}/documents")
    requests.delete(f"http://{HOST}:9099/emulator/v1/projects/{PROJECT}/accounts")


def anon():
    r = requests.post(f"{AUTH}/accounts:signUp?key={KEY}", json={"returnSecureToken": True}).json()
    return r["localId"], r["idToken"]


def account(email):
    r = requests.post(f"{AUTH}/accounts:signUp?key={KEY}",
                      json={"email": email, "password": PASSWORD, "returnSecureToken": True}).json()
    return r["localId"], r["idToken"]


def s(v): return {"stringValue": v}
def i(v): return {"integerValue": str(v)}
def b(v): return {"booleanValue": v}
def arr(vs): return {"arrayValue": {"values": vs}}
def m(fields): return {"mapValue": {"fields": fields}}


def commit(tok, writes):
    h = {"Authorization": f"Bearer {tok}"} if tok else {}
    return requests.post(f"{DOCS}:commit?key={KEY}", headers=h, json={"writes": writes})


def story_fields(uid, **over):
    f = {
        "uid": s(uid), "author": s("Léa"), "authorPhoto": s(""), "description": s("Coucher de soleil"),
        "place": s("Plage du Havre"), "isCurated": b(True), "likes": arr([]),
        "photos": arr([m({"url": s("u"), "thumb": s("t"), "w": i(1080), "h": i(1350)})]),
    }
    f.update(over)
    return f


def create_story(tok, doc_id, fields, server_time=True):
    w = {"update": {"name": f"{DB}/documents/stories/{doc_id}", "fields": fields},
         "currentDocument": {"exists": False}}
    if server_time:
        w["updateTransforms"] = [{"fieldPath": "timestamp", "setToServerValue": "REQUEST_TIME"}]
    return commit(tok, [w])


def like(tok, uid, doc_id, on=True):
    op = "appendMissingElements" if on else "removeAllFromArray"
    return commit(tok, [{"transform": {"document": f"{DB}/documents/stories/{doc_id}",
                                       "fieldTransforms": [{"fieldPath": "likes", op: {"values": [s(uid)]}}]},
                         "currentDocument": {"exists": True}}])


def report(tok, uid, doc_id, unpublish=False):
    """Adds the reporter's id to `reporters`, as the app does; the third report also unpublishes."""
    add_me = {"fieldPath": "reporters", "appendMissingElements": {"values": [s(uid)]}}
    if unpublish:
        w = {"update": {"name": f"{DB}/documents/stories/{doc_id}", "fields": {"isCurated": b(False)}},
             "updateMask": {"fieldPaths": ["isCurated"]}, "updateTransforms": [add_me]}
    else:
        w = {"transform": {"document": f"{DB}/documents/stories/{doc_id}", "fieldTransforms": [add_me]}}
    w["currentDocument"] = {"exists": True}
    return commit(tok, [w])


def note(tok, fields):
    """Files a note for the moderators in `reports`, as the app does."""
    h = {"Authorization": f"Bearer {tok}"} if tok else {}
    return requests.post(f"{DOCS}/reports?key={KEY}", headers=h, json={"fields": fields})


def published_ids():
    q = {"structuredQuery": {"from": [{"collectionId": "stories"}],
                             "where": {"fieldFilter": {"field": {"fieldPath": "isCurated"}, "op": "EQUAL",
                                                       "value": b(True)}}}}
    r = requests.post(f"{DOCS}:runQuery?key={KEY}", json=q)
    return {x["document"]["name"].rsplit("/", 1)[1] for x in r.json() if "document" in x} if r.ok else None


def put_photo(tok, doc_id, uid, data, extra=None):
    """Saves a photo document the way the app does (POST with a chosen id)."""
    value = data if isinstance(data, dict) else {"bytesValue": base64.b64encode(data).decode()}
    fields = {"uid": s(uid), "data": value}
    fields.update(extra or {})
    h = {"Authorization": f"Bearer {tok}"} if tok else {}
    return requests.post(f"{DOCS}/photos?documentId={doc_id}&key={KEY}", headers=h, json={"fields": fields})


def upload(tok, name, data=b"\xff\xd8\xff\xe0jpeg", ctype="image/jpeg"):
    return requests.post(f"{STORAGE}?uploadType=media&name={requests.utils.quote(name, safe='')}",
                         headers={"Authorization": f"Firebase {tok}", "Content-Type": ctype}, data=data)


def main():
    reset()
    a_uid, a_tok = anon()
    b_uid, b_tok = account("lea@lhgo.test")
    c_uid, c_tok = account("tom@lhgo.test")

    # Profiles
    prof = {"fields": {"name": s("Léa"), "bio": s("Havraise"), "photo": s(""), "createdAt": i(1)}}
    check("account creates own profile",
          requests.patch(f"{DOCS}/users/{b_uid}", headers={"Authorization": f"Bearer {b_tok}"}, json=prof).ok)
    check("anonymous cannot create a profile",
          not requests.patch(f"{DOCS}/users/{a_uid}", headers={"Authorization": f"Bearer {a_tok}"}, json=prof).ok)
    check("cannot write someone else's profile",
          not requests.patch(f"{DOCS}/users/{b_uid}", headers={"Authorization": f"Bearer {c_tok}"}, json=prof).ok)
    check("profiles are public", requests.get(f"{DOCS}/users/{b_uid}").ok)
    rude = {"fields": {"name": s("Connard"), "bio": s(""), "photo": s(""), "createdAt": i(1)}}
    check("a refused word can't be a name",
          not requests.patch(f"{DOCS}/users/{c_uid}", headers={"Authorization": f"Bearer {c_tok}"}, json=rude).ok)
    rude["fields"].update(name=s("Tom"), bio=s("j'adore le PORNO"))
    check("...nor be in a bio",
          not requests.patch(f"{DOCS}/users/{c_uid}", headers={"Authorization": f"Bearer {c_tok}"}, json=rude).ok)
    ok_bio = {"fields": {"name": s("Tom"), "bio": s("Randonnée pédestre, vue unique"), "photo": s(""), "createdAt": i(1)}}
    check("words that only contain one are fine",
          requests.patch(f"{DOCS}/users/{c_uid}", headers={"Authorization": f"Bearer {c_tok}"}, json=ok_bio).ok)

    # Posting
    check("account posts with server time", create_story(b_tok, "p1", story_fields(b_uid)).ok)
    check("anonymous cannot post", not create_story(a_tok, "p2", story_fields(a_uid)).ok)
    check("cannot post as someone else", not create_story(c_tok, "p3", story_fields(b_uid)).ok)
    check("cannot pre-fill likes", not create_story(b_tok, "p4", story_fields(b_uid, likes=arr([s(c_uid)]))).ok)
    check("cannot pick own timestamp",
          not create_story(b_tok, "p5", story_fields(b_uid, timestamp=i(9999999999999)), server_time=False).ok)
    check("cannot post more than 6 photos",
          not create_story(b_tok, "p6", story_fields(b_uid, photos=arr([m({"url": s("u")})] * 7))).ok)
    check("cannot post hidden-field tricks",
          not create_story(b_tok, "p7", story_fields(b_uid, isCurated=b(True), extra=s("x"))).ok)
    check("text-only post needs 10+ chars",
          not create_story(b_tok, "p8", story_fields(b_uid, photos=arr([]), description=s("court"))).ok)
    check("text-only post with real text is fine",
          create_story(b_tok, "p9", story_fields(b_uid, photos=arr([]), description=s("Une belle journée au Havre !"))).ok)
    check("a caption with a refused word is refused",
          not create_story(b_tok, "p10", story_fields(b_uid, description=s("Quelle bande de\nconnards"))).ok)
    check("...so is a place", not create_story(b_tok, "p11", story_fields(b_uid, place=s("Sale arabe"))).ok)

    # Likes
    check("anonymous can like", like(a_tok, a_uid, "p1").ok)
    check("account can like", like(c_tok, c_uid, "p1").ok)
    check("liking twice is refused", not like(c_tok, c_uid, "p1").ok)
    check("cannot unlike for someone else", not like(c_tok, a_uid, "p1", on=False).ok)
    check("cannot add someone else's like", not like(c_tok, "intruder", "p1").ok)
    check("can unlike own like", like(c_tok, c_uid, "p1", on=False).ok)
    forged = commit(c_tok, [{"update": {"name": f"{DB}/documents/stories/p1",
                                        "fields": {"description": s("piraté")}},
                             "updateMask": {"fieldPaths": ["description"]}}])
    check("cannot edit someone's caption", not forged.ok)

    # Reading
    q = {"structuredQuery": {"from": [{"collectionId": "stories"}],
                             "where": {"fieldFilter": {"field": {"fieldPath": "isCurated"}, "op": "EQUAL",
                                                       "value": b(True)}},
                             "orderBy": [{"field": {"fieldPath": "timestamp"}, "direction": "DESCENDING"}]}}
    r = requests.post(f"{DOCS}:runQuery?key={KEY}", json=q)
    rows = [x for x in r.json() if "document" in x] if r.ok else []
    check("anyone reads the published feed", r.ok and len(rows) == 2)
    check("feed shows the one like left",
          any(len(x["document"]["fields"].get("likes", {}).get("arrayValue", {}).get("values", [])) == 1 for x in rows))
    r = requests.post(f"{DOCS}:runQuery?key={KEY}", json={"structuredQuery": {"from": [{"collectionId": "stories"}]}})
    check("unfiltered reads are refused", not r.ok)
    # Account deletion looks up the posts a member liked, to take the likes back.
    like(c_tok, c_uid, "p1")
    liked_by = {"fieldFilter": {"field": {"fieldPath": "likes"}, "op": "ARRAY_CONTAINS", "value": s(c_uid)}}
    published = {"fieldFilter": {"field": {"fieldPath": "isCurated"}, "op": "EQUAL", "value": b(True)}}
    r = requests.post(f"{DOCS}:runQuery?key={KEY}", headers={"Authorization": f"Bearer {c_tok}"},
                      json={"structuredQuery": {"from": [{"collectionId": "stories"}],
                                                "where": {"compositeFilter": {"op": "AND", "filters": [published, liked_by]}}}})
    check("can find the posts I liked", r.ok and sum("document" in x for x in r.json()) == 1)
    r = requests.post(f"{DOCS}:runQuery?key={KEY}", headers={"Authorization": f"Bearer {c_tok}"},
                      json={"structuredQuery": {"from": [{"collectionId": "stories"}], "where": liked_by}})
    check("...but only among published posts", not r.ok)
    check("and take my like back", like(c_tok, c_uid, "p1", on=False).ok)

    # Reports: each reader counts once; the third one takes the post down.
    d_uid, d_tok = anon()
    e_uid, e_tok = account("eve@lhgo.test")
    check("account posts another", create_story(b_tok, "r1", story_fields(b_uid)).ok)
    check("anonymous reader can report", report(a_tok, a_uid, "r1").ok)
    check("reporting twice is refused", not report(a_tok, a_uid, "r1").ok)
    check("cannot report for someone else", not report(c_tok, d_uid, "r1").ok)
    check("cannot report my own post", not report(b_tok, b_uid, "r1").ok)
    check("the second report cannot unpublish", not report(c_tok, c_uid, "r1", unpublish=True).ok)
    check("...but counts on its own", report(c_tok, c_uid, "r1").ok)
    check("the third report unpublishes", report(d_tok, d_uid, "r1", unpublish=True).ok)
    check("an unpublished post leaves the feed", "r1" not in (published_ids() or {"r1"}))
    r = requests.get(f"{DOCS}/stories/r1", headers={"Authorization": f"Bearer {b_tok}"})
    check("its author still sees it", r.ok)
    check("others no longer can", not requests.get(f"{DOCS}/stories/r1", headers={"Authorization": f"Bearer {e_tok}"}).ok)
    put_back = commit(e_tok, [{"update": {"name": f"{DB}/documents/stories/r1", "fields": {"isCurated": b(True)}},
                               "updateMask": {"fieldPaths": ["isCurated"]}}])
    check("nobody can put it back from the app", not put_back.ok)
    check("a report cannot change anything else",
          not commit(e_tok, [{"update": {"name": f"{DB}/documents/stories/p9",
                                         "fields": {"description": s("piraté")}},
                              "updateMask": {"fieldPaths": ["description"]},
                              "updateTransforms": [{"fieldPath": "reporters",
                                                    "appendMissingElements": {"values": [s(e_uid)]}}]}]).ok)
    check("likes still work next to reports", like(e_tok, e_uid, "p9").ok)

    # Notes for the moderators, about a post or a member's profile.
    when = i(1764800000000)
    check("a note about a post is filed", note(a_tok, {"storyId": s("r1"), "reason": s("user_report"), "timestamp": when}).ok)
    check("a note about a profile is filed", note(a_tok, {"userId": s(b_uid), "reason": s("user_report"), "timestamp": when}).ok)
    check("a note must name a post or a profile", not note(a_tok, {"reason": s("user_report"), "timestamp": when}).ok)
    check("a note has nothing else", not note(a_tok, {"userId": s(b_uid), "reason": s("x"), "timestamp": when, "email": s("x@y.z")}).ok)
    check("signed-out people cannot file notes", not note(None, {"storyId": s("r1"), "reason": s("x"), "timestamp": when}).ok)
    r = requests.post(f"{DOCS}:runQuery?key={KEY}", headers={"Authorization": f"Bearer {e_tok}"},
                      json={"structuredQuery": {"from": [{"collectionId": "reports"}]}})
    check("nobody reads the notes from the app", not r.ok)

    # Photos kept in Firestore
    jpeg = b"\xff\xd8\xff\xe0" + b"x" * 2000
    check("account saves a photo", put_photo(b_tok, "p1-0", b_uid, jpeg).ok)
    check("anonymous cannot save a photo", not put_photo(a_tok, "a-0", a_uid, jpeg).ok)
    check("cannot save a photo as someone else", not put_photo(c_tok, "c-0", b_uid, jpeg).ok)
    check("photo ids cannot be taken over", not put_photo(b_tok, "p1-0", b_uid, jpeg).ok)
    check("photos must be bytes",
          not put_photo(b_tok, "p1-s", b_uid, {"stringValue": "not bytes"}).ok)
    check("photos have no extra fields",
          not put_photo(b_tok, "p1-x", b_uid, jpeg, extra={"name": s("x")}).ok)
    check("a 880 KB photo fits", put_photo(b_tok, "p1-big", b_uid, b"\xff" * 880_000).ok)
    check("a 950 KB photo is refused", not put_photo(b_tok, "p1-huge", b_uid, b"\xff" * 950_000).ok)
    r = requests.get(f"{DOCS}/photos/p1-0?mask.fieldPaths=data&key={KEY}")
    check("anyone can see a photo",
          r.ok and base64.b64decode(r.json()["fields"]["data"]["bytesValue"]) == jpeg)
    check("nobody can change a photo",
          not requests.patch(f"{DOCS}/photos/p1-0", headers={"Authorization": f"Bearer {b_tok}"},
                             json={"fields": {"uid": s(b_uid), "data": {"bytesValue": "AAAA"}}}).ok)
    mine = lambda uid: {"structuredQuery": {
        "from": [{"collectionId": "photos"}], "select": {"fields": [{"fieldPath": "uid"}]},
        "where": {"fieldFilter": {"field": {"fieldPath": "uid"}, "op": "EQUAL", "value": s(uid)}}}}
    r = requests.post(f"{DOCS}:runQuery?key={KEY}", headers={"Authorization": f"Bearer {b_tok}"}, json=mine(b_uid))
    check("I can list my own photos (names only)",
          r.ok and sum("document" in x for x in r.json()) == 2
          and all("data" not in x["document"].get("fields", {}) for x in r.json() if "document" in x))
    r = requests.post(f"{DOCS}:runQuery?key={KEY}", headers={"Authorization": f"Bearer {c_tok}"}, json=mine(b_uid))
    check("...but not someone else's", not r.ok)
    r = requests.post(f"{DOCS}:runQuery?key={KEY}", json={"structuredQuery": {"from": [{"collectionId": "photos"}]}})
    check("nobody can list all photos", not r.ok)
    check("others cannot delete my photo",
          not requests.delete(f"{DOCS}/photos/p1-0", headers={"Authorization": f"Bearer {c_tok}"}).ok)
    check("I can delete my photo",
          requests.delete(f"{DOCS}/photos/p1-0", headers={"Authorization": f"Bearer {b_tok}"}).ok)
    check("deleting a photo that is already gone is fine",
          requests.delete(f"{DOCS}/photos/p1-0", headers={"Authorization": f"Bearer {b_tok}"}).ok)
    r = commit(b_tok, [{"delete": f"{DB}/documents/photos/p1-big"}])
    check("I can delete my photos in a batch", r.ok)

    # Storage (only used once the project is on the Blaze plan)
    check("account uploads into own folder", upload(b_tok, f"stories/{b_uid}/p1/0.jpg").ok)
    check("anonymous cannot upload", not upload(a_tok, f"stories/{a_uid}/x/0.jpg").ok)
    check("cannot upload into someone else's folder", not upload(c_tok, f"stories/{b_uid}/p1/1.jpg").ok)
    check("only JPEG", not upload(b_tok, f"stories/{b_uid}/p1/2.png", ctype="image/png").ok)
    check("avatar upload", upload(b_tok, f"avatars/{b_uid}/1.jpg").ok)
    name = requests.utils.quote(f"stories/{b_uid}/p1/0.jpg", safe='')
    check("others cannot delete my photo",
          not requests.delete(f"{STORAGE}/{name}", headers={"Authorization": f"Firebase {c_tok}"}).ok)
    check("photos are public", requests.get(f"{STORAGE}/{name}?alt=media").ok)
    check("I can delete my photo", requests.delete(f"{STORAGE}/{name}", headers={"Authorization": f"Firebase {b_tok}"}).ok)

    # Deleting
    check("others cannot delete my post",
          not requests.delete(f"{DOCS}/stories/p1", headers={"Authorization": f"Bearer {c_tok}"}).ok)
    check("I can delete my post",
          requests.delete(f"{DOCS}/stories/p1", headers={"Authorization": f"Bearer {b_tok}"}).ok)

    # Anonymous -> account keeps the same id
    r = requests.post(f"{AUTH}/accounts:update?key={KEY}",
                      json={"idToken": a_tok, "email": "anon@lhgo.test", "password": PASSWORD, "returnSecureToken": True}).json()
    check("linking keeps the anonymous id", r.get("localId") == a_uid and "idToken" in r)

    print(f"\n{len(failures)} failure(s)")
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
