# Lists what changed in the game since the last check that may matter to the
# bundled data. It only reads the wiki and prints; it never edits the data.
#
# usage, from the repo root:
#   python tools/check_updates.py            what is new since the last check
#   python tools/check_updates.py 2026-11-01 what is new since that date
#   python tools/check_updates.py --done     remember today as the last check
#
# Three lists, most useful first:
#   1. quests and bosses the wiki has and the database does not
#   2. game updates, each with the things in our data that its text names
#   3. training guides edited since, because the xp rates come from those
# An edit is not always a change that matters. This says where to look.
import datetime
import glob
import json
import os
import re
import sys
import urllib.parse
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
STAMP = os.path.join(HERE, "last_update_check.txt")
DATA = os.path.join(HERE, "..", "src", "main", "resources", "com", "nowwhat")
API = "https://oldschool.runescape.wiki/api.php?"
WIKI = "https://oldschool.runescape.wiki/w/"


def ask(follow=True, **params):
    """One query as a list of answers, following the wiki's continue marker.

    follow=False stops at the first: asked for one old version of a page, the
    marker otherwise leads through the page's whole history."""
    params.update(action="query", format="json", formatversion="2")
    answers, more = [], {}
    while True:
        url = API + urllib.parse.urlencode(dict(params, **more))
        req = urllib.request.Request(url, headers={"User-Agent": "osrs-data-check/1.0"})
        reply = json.load(urllib.request.urlopen(req, timeout=30))
        if "query" not in reply:
            raise SystemExit("the wiki did not answer as expected: %s" % str(reply)[:300])
        answers.append(reply["query"])
        more = reply.get("continue")
        if not more or not follow:
            return answers


def members(category, **extra):
    return [m for q in ask(list="categorymembers", cmtitle="Category:" + category,
                           cmlimit="500", **extra) for m in q["categorymembers"]]


def pages(titles, **extra):
    titles, found = sorted(titles), []
    for i in range(0, len(titles), 50):
        for q in ask(titles="|".join(titles[i:i + 50]), **extra):
            found += q.get("pages", [])
    return found


def cited(name):
    text = open(os.path.join(DATA, name), encoding="utf-8").read()
    links = re.findall(r'oldschool\.runescape\.wiki/w/([^"#?\s\\]+)', text)
    return {urllib.parse.unquote(link).replace("_", " ") for link in links}


def plain(name):
    return re.sub(r"[^a-z0-9]", "", name.lower())


def main():
    today = datetime.date.today().isoformat()
    if "--done" in sys.argv:
        open(STAMP, "w", encoding="utf-8", newline="\n").write(today + "\n")
        print("remembered %s as the last check" % today)
        return
    since = sys.argv[1] if len(sys.argv) > 1 else open(STAMP, encoding="utf-8").read().strip()
    datetime.date.fromisoformat(since)
    ours = set()
    for path in glob.glob(os.path.join(DATA, "*.json")):
        ours |= cited(os.path.basename(path))
    everything = plain(open(os.path.join(DATA, "activities.json"), encoding="utf-8").read())
    print("Changes since %s\n" % since)

    print("NOT IN THE PLUGIN YET")
    missing = {}
    for category in ("Quests", "Miniquests", "Bosses"):
        for m in members(category, cmnamespace="0", cmprop="title|timestamp",
                         cmsort="timestamp", cmdir="desc", cmend=since + "T00:00:00Z"):
            if "/" not in m["title"] and plain(m["title"]) not in everything:
                missing[m["title"]] = category
    tags = {}
    for p in pages(missing, prop="categories", cllimit="500"):
        tags.setdefault(p["title"], set()).update(
            c["title"].replace("Category:", "") for c in p.get("categories", []))
    # A boss met only inside a quest is part of the quest, not a goal of its own.
    skip = {"Discontinued content", "Quest monsters"}
    later = sorted(t for t in missing if "Future content" in tags.get(t, ()))
    out = [t for t in missing if t not in later and not tags.get(t, set()) & skip]
    for title in out:
        print("  %s: %s  %s" % (missing[title], title,
                                WIKI + urllib.parse.quote(title.replace(" ", "_"))))
    if not out:
        print("  nothing")
    if later:
        print("  not released yet: " + ", ".join(later))

    print("\nGAME UPDATES")
    updates = members("Game updates", cmprop="title|timestamp", cmsort="timestamp",
                      cmdir="desc", cmend=since + "T00:00:00Z")
    # The posts are copies of the news page and link nothing, so go by the words.
    # One common word ("Prayer") would match every post; those are left out.
    names = sorted(n for n in ours if len(n) > 7 and "/" not in n and " training" not in n)
    text = {}
    for p in pages([u["title"] for u in updates], prop="revisions", rvprop="content", rvslots="main"):
        if p.get("revisions"):
            text[p["title"]] = p["revisions"][0]["slots"]["main"]["content"]
    for u in updates:
        print("  %s  %s" % (u["timestamp"][:10], u["title"].replace("Update:", "")))
        print("              " + WIKI + urllib.parse.quote(u["title"].replace(" ", "_")))
        touched = [n for n in names if re.search(r"\b%s\b" % re.escape(n), text.get(u["title"], ""))]
        if touched:
            print("              names from our data: " + ", ".join(touched))
    if not updates:
        print("  none")

    print("\nTRAINING GUIDES EDITED")
    edited = []
    for p in pages(cited("methods.json"), prop="revisions", rvprop="ids|timestamp|size", redirects="1"):
        now = (p.get("revisions") or [None])[0]
        if now is None:
            print("  %s: no such page any more" % p["title"])
            continue
        if now["timestamp"][:10] < since:
            continue
        before = ask(follow=False, titles=p["title"], prop="revisions", rvprop="ids|size", rvlimit="1",
                     rvstart=since + "T00:00:00Z", rvdir="older")[0]["pages"][0].get("revisions")
        change = now["size"] - before[0]["size"] if before else now["size"]
        edited.append((change, p["title"], "%s?diff=%d&oldid=%d" % (
            WIKI, now["revid"], before[0]["revid"]) if before else "new page"))
    # Biggest first. A small one can still be a corrected xp rate, so all are listed.
    for change, title, link in sorted(edited, key=lambda e: -abs(e[0])):
        print("  %-34s %+6d characters  %s" % (title, change, link))
    if not edited:
        print("  none")
    print("\nWhen these are dealt with: python tools/check_updates.py --done")


if __name__ == "__main__":
    main()
