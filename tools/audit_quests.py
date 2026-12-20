# Reads every quest's requirements from its OSRS Wiki infobox and writes
# tools/quest_wiki_data.py, which gen_data.py applies over its own quest table.
#
# Why this exists: QUEST_PREREQS in gen_data.py was entered by hand, and an
# audit in November 2026 found 40-odd quests whose prerequisites did not match
# the wiki (While Guthix Sleeps listed King's Ransom, The Heart of Darkness
# listed two quests it does not need). A plan walks that graph backwards, so a
# wrong link is a wrong plan. The wiki's infobox lists the direct
# prerequisites at the second level of its bullet list, which is what this reads.
#
# usage, from the repo root:
#   ./gradlew -q questnames > <names file>
#   python tools/audit_quests.py <cache dir> <names file>
# Pages are cached in <cache dir> so a re-run does not refetch them. The names
# file is every quest RuneLite can report as finished. Each one is read and
# becomes a quest in the database, so a new release needs nothing but a re-run
# with a fresh names file and an empty cache. A wiki prerequisite the plugin
# cannot track (Barbarian Training's parts, Ancient Cavern) is dropped.
import json
import os
import pprint
import re
import sys
import time
import urllib.parse
import urllib.request

CACHE = sys.argv[1]
TRACKED = set(open(sys.argv[2], encoding="utf-8").read().splitlines()) - {""}
os.makedirs(CACHE, exist_ok=True)
SKILLS = {"ATTACK", "DEFENCE", "STRENGTH", "HITPOINTS", "RANGED", "PRAYER", "MAGIC", "COOKING",
          "WOODCUTTING", "FLETCHING", "FISHING", "FIREMAKING", "CRAFTING", "SMITHING", "MINING",
          "HERBLORE", "AGILITY", "THIEVING", "SLAYER", "FARMING", "RUNECRAFT", "HUNTER",
          "CONSTRUCTION", "SAILING"}


# RuneLite's name for each part of Recipe for Disaster, and the wiki subpage it
# lives on. The two do not match ("King Awowogei" against "Freeing King
# Awowogei"), and the plugin can only see a quest as done by RuneLite's name.
RFD_PAGES = {
    "Recipe for Disaster - Another Cook's Quest": "Recipe for Disaster/Another Cook's Quest",
    "Recipe for Disaster - Mountain Dwarf": "Recipe for Disaster/Freeing the Mountain Dwarf",
    "Recipe for Disaster - Wartface & Bentnoze": "Recipe for Disaster/Freeing the Goblin generals",
    "Recipe for Disaster - Pirate Pete": "Recipe for Disaster/Freeing Pirate Pete",
    "Recipe for Disaster - Lumbridge Guide": "Recipe for Disaster/Freeing the Lumbridge Guide",
    "Recipe for Disaster - Evil Dave": "Recipe for Disaster/Freeing Evil Dave",
    "Recipe for Disaster - Skrach Uglogwee": "Recipe for Disaster/Freeing Skrach Uglogwee",
    "Recipe for Disaster - Sir Amik Varze": "Recipe for Disaster/Freeing Sir Amik Varze",
    "Recipe for Disaster - King Awowogei": "Recipe for Disaster/Freeing King Awowogei",
    "Recipe for Disaster - Culinaromancer": "Recipe for Disaster/Defeating the Culinaromancer",
}
RFD_NAMES = {page.lower(): name for name, page in RFD_PAGES.items()}


def page_title(quest):
    return RFD_PAGES.get(quest, quest)


def quest_name(link):
    link = link.strip().replace("_", " ")
    return RFD_NAMES.get(link.lower(), link)


def wikitext(title):
    path = os.path.join(CACHE, re.sub(r"[^A-Za-z0-9]+", "_", title) + ".json")
    if not os.path.exists(path):
        url = ("https://oldschool.runescape.wiki/api.php?action=parse&prop=wikitext&format=json"
               "&formatversion=2&redirects=1&page=" + urllib.parse.quote(title))
        req = urllib.request.Request(url, headers={"User-Agent": "now-what-plugin-research"})
        open(path, "wb").write(urllib.request.urlopen(req, timeout=30).read())
        time.sleep(0.3)
    return json.load(open(path, encoding="utf-8")).get("parse", {}).get("wikitext", "")


def requirements(text):
    m = re.search(r"\|\s*requirements\s*=(.*?)\n\|\s*[a-z]+\s*=", text, re.S)
    if not m:
        return None
    skills, qp, quests, started = {}, 0, [], set()
    theirs = False
    for line in m.group(1).split("\n"):
        stripped = line.strip()
        depth = len(stripped) - len(stripped.lstrip("*"))
        body = stripped.lstrip("*").strip()
        # "130 combined, OR 99 Attack, OR 99 Strength" is an alternative, not
        # three requirements; the model has ANY_OF for that, this does not try.
        alternative = re.search(r"\bOR\b", body) is not None
        if depth == 1 and not alternative:
            for sk, lvl in re.findall(r"\{\{SCP\|([A-Za-z]+)\|(\d+)", body):
                sk = sk.upper()
                if sk == "QUEST":
                    qp = max(qp, int(lvl))
                elif sk in SKILLS:
                    skills[sk] = max(skills.get(sk, 0), int(lvl))
        # Depth 0 is a requirement written as a sentence with no bullet, as on
        # Family Pest ("Completion of [[Family Crest]]") and The Enchanted Key
        # ("Finished [[Making History]]").
        if depth <= 1:
            # "Completion of [[While Guthix Sleeps]], which requires the
            # following quests:" - what is nested under it is that quest's
            # business, not this one's.
            theirs = re.search(r"\]\],? which requires", body) is not None
        elif theirs:
            continue
        if depth <= 1 and re.match(r"(completion of|completed|finished|started)\b", body, re.I):
            for q in re.findall(r"\[\[([^\]|#]+)", body):
                quests.append(quest_name(q))
                # "Started Desert Treasure I and The Restless Ghost": the quest
                # only has to be under way. The plugin can tell that apart
                # from finished; "Partial completion of" it cannot place.
                if re.match(r"started\b", body, re.I):
                    started.add(quest_name(q))
        if depth == 1 and re.fullmatch(r"\[\[[^\]|#]+(\|[^\]]*)?\]\]", body):
            # A requirement that is nothing but a link, as on His Faithful
            # Servants ("*[[Priest in Peril]]"). Anything that is not a quest
            # the plugin tracks is dropped in main(), so an item link is harmless.
            quests.append(quest_name(re.match(r"\[\[([^\]|#]+)", body).group(1)))
        if depth == 2:
            link = re.match(r"(?:\{\{[^}]*\}\}\s*)?(?:Started\s+|Partial completion of\s+)?\[\[([^\]|#]+)",
                            body, re.I)
            if link:
                quests.append(quest_name(link.group(1)))
                if re.match(r"(?:\{\{[^}]*\}\}\s*)?Started\s", body, re.I):
                    started.add(quest_name(link.group(1)))
    return skills, qp, quests, started


def field(text, name):
    m = re.search(r"\n\|\s*" + name + r"\s*=(.*?)(?=\n\|\s*[A-Za-z]+\s*=|\n\}\})", text, re.S)
    return m.group(1).strip() if m else None


def plain(s):
    """Wiki markup down to the words a player would read."""
    s = re.sub(r"<ref[^>]*>.*?</ref>|<ref[^>]*/>", "", s, flags=re.S)
    s = re.sub(r"<[^>]+>", " ", s)
    s = re.sub(r"\{\{SCP\|[A-Za-z]+\|(\d+\+?)[^}]*\}\}", r"\1", s)
    s = re.sub(r"\{\{FloorNumber\|[^}]*\}\}", "ground floor", s)
    s = re.sub(r"\{\{[^{}]*\}\}", "", s)
    s = re.sub(r"\[\[[^\]|]*\|([^\]]*)\]\]", r"\1", s)
    s = re.sub(r"\[\[([^\]]*)\]\]", r"\1", s)
    s = s.replace("\'\'\'", "").replace("\'\'", "")
    s = re.sub(r"\s+", " ", s).strip()
    return s.replace(" .", ".").replace(" ,", ",")


def hardest_fight(kills):
    """The strongest enemy the quest makes you kill, as "Elvarg (level 83)", or None.

    A line the wiki marks as optional or avoidable is not a fight the quest
    makes you have, so it is passed over."""
    best = None
    for line in (kills or "").split("\n"):
        words = plain(line.lstrip("*").strip())
        if re.search(r"optional|can be avoided|if you lack|if you need", words, re.I):
            continue
        m = re.match(r"(?:Kill\s+|Defeat\s+)?(?:\d+(?:-\d+)?\s+|Multiple\s+|Several\s+|Two\s+|Three\s+|The\s+|An?\s+)?"
                     r"([A-Za-z][A-Za-z\'. -]*?)\s*\((?:[Ll]evels?\s*)(\d+)", words)
        if not m:
            continue
        level = int(m.group(2))
        if best is None or level > best[1]:
            best = (m.group(1).strip(), level)
    return None if best is None else "%s (level %d)" % best


def info(text):
    """What a quest card can say: where it starts, how hard and how long the
    wiki calls it, whether a free player can do it, the combat level the wiki
    recommends and the hardest fight."""
    out = {}
    start = field(text, "start")
    if start:
        start = plain(start.split("\n")[0])
        if start:
            out["start"] = start if start.endswith((".", "!", "?")) else start + "."
    for key in ("difficulty", "length"):
        value = plain(field(text, key) or "")
        if value and value != "None":
            out[key] = value
    members = field(text, "members")
    if members is not None:
        out["members"] = members.strip().lower() != "no"
    recommended = field(text, "recommended") or ""
    for line in recommended.split("\n"):
        stripped = line.strip()
        # Only the top of the list: a nested bullet is usually about another
        # quest ("to start Mourning's End Part I directly after this...").
        if stripped.startswith("**"):
            continue
        m = re.search(r"\{\{SCP\|Combat\|(\d+)", stripped)
        if m:
            out["combat"] = int(m.group(1))
            break
    fight = hardest_fight(field(text, "kills"))
    if fight:
        out["fight"] = fight
    return out


def main():
    acts = json.load(open("src/main/resources/com/nowwhat/activities.json", encoding="utf-8"))
    # Every quest the plugin already has, and every quest RuneLite can report
    # as finished. The second half is what picks up a new release: until
    # 2026-12-20 only the first was read, and 35 quests RuneLite tracks (Clock
    # Tower, Monk's Friend, Mage Arena II, the Sailing quests) were no goal at all.
    names = sorted({a["name"] for a in acts if a["category"] == "QUEST"} | TRACKED)
    known = set(names)
    out = {}
    about = {}
    for name in names:
        title = page_title(name)
        text = wikitext(title)
        # A miniquest that shares its name with what it unlocks has the plain
        # title taken: "The Fractured Archive" is the raid, "Vale Totems" the
        # minigame, and the quest is on "... (miniquest)".
        for suffix in (" (miniquest)", " (quest)"):
            if "{{Quest details" in text:
                break
            other = wikitext(page_title(name) + suffix)
            if "{{Quest details" in other:
                text, title = other, page_title(name) + suffix
        described = info(text)
        if described and title != name:
            described["page"] = title
        # Only a quest has the numbered infobox; a miniquest has the details
        # box alone.
        if described and "{{Infobox Quest" not in text:
            described["miniquest"] = True
        if described:
            about[name] = described
        got = requirements(text)
        if got is None:
            continue
        skills, qp, quests, started = got
        # Only quests the plugin can track: the wiki also links miniquests and
        # training (Barbarian Training) that have no completion state here.
        prereqs = [q for q in dict.fromkeys(quests) if q in known and q != name]
        if skills or qp or prereqs:
            out[name] = {"skills": skills, "qp": qp, "prereqs": prereqs}
            if started & set(prereqs):
                out[name]["started"] = sorted(started & set(prereqs))
    body = ("# Generated by tools/audit_quests.py from each quest's OSRS Wiki infobox.\n"
            "# Do not edit by hand; re-run the audit instead.\n\n"
            "QUEST_WIKI = " + pprint.pformat(out, width=100, sort_dicts=True) + "\n\n"
            "# Where each quest starts, the wiki's difficulty and length, whether it is\n"
            "# members only, the combat level the wiki recommends and the hardest fight.\n"
            "QUEST_INFO = " + pprint.pformat(about, width=100, sort_dicts=True) + "\n")
    # The wiki writes ranges and asides with dashes that are not ASCII.
    for odd, ascii_form in (("–", "-"), ("—", "-"), ("’", "'"), (" ", " ")):
        body = body.replace(odd, ascii_form)
    body.encode("ascii")
    open("tools/quest_wiki_data.py", "w", encoding="ascii", newline="\n").write(body)
    print(len(names), "quests read,", len(out), "with wiki requirements,", len(about), "described")


main()
