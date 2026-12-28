# Generates activities.json and item-sources.json.
#
# Skill / quest-point / combat-level requirements come from the OSRS Wiki's
# consolidated "Quests/Skill requirements" table. Quest-to-quest prerequisite
# links are NOT tabulated anywhere fetchable, so those are hand-entered below
# and are the part most worth reviewing.
import collections
import io, json, os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from diary_data import DIARY_RAW, REGION_LABELS, DIARY_WIKI_PAGE, EXTRA_ACTIVITIES
from boss_data import BOSSES, BOSS_PREP, BOSS_QUESTS, BOSS_WIKI_PAGE, BOSS_SOURCES
from recommended_data import RECOMMENDED, WILDERNESS
from activity_text import DESCRIPTIONS
from boss_uniques import UNIQUES, NOTES as UNIQUE_NOTES
from reward_items import ENTRIES as REWARD_ENTRIES, MODIFY as REWARD_MODIFY, ITEM_KEY_ORDER
try:
    from quest_wiki_data import QUEST_WIKI, QUEST_INFO
except ImportError:  # first run, before tools/audit_quests.py has written it
    QUEST_WIKI = {}
    QUEST_INFO = {}

WIKI_SKILLS = """
The Dig Site | AGILITY:10, HERBLORE:10, THIEVING:25
The Lost Tribe | AGILITY:13, MINING:17, THIEVING:13
Tai Bwo Wannai Trio | AGILITY:15, FISHING:5
Troll Stronghold | AGILITY:15
The Depths of Despair | AGILITY:18
Mountain Daughter | AGILITY:20
Death to the Dorgeshuun | AGILITY:23, THIEVING:23
Ghosts Ahoy | AGILITY:25, COOKING:20
The Grand Tree | AGILITY:25
In Search of the Myreque | AGILITY:25, MAGIC:7, MINING:15
Watchtower | AGILITY:25, HERBLORE:14, MAGIC:14, MINING:40, THIEVING:15
Darkness of Hallowvale | AGILITY:26, CONSTRUCTION:5, CRAFTING:32, MAGIC:33, MINING:20, STRENGTH:40, THIEVING:22
Troll Romance | AGILITY:28
Cold War | AGILITY:30, CONSTRUCTION:34, CRAFTING:30, HUNTER:10, THIEVING:15
Shilo Village | AGILITY:32, CRAFTING:20
Horror from the Deep | AGILITY:35
One Small Favour | AGILITY:36, CRAFTING:25, HERBLORE:18, MINING:40, SMITHING:30
Land of the Goblins | AGILITY:38, FISHING:40, HERBLORE:48, THIEVING:45
Royal Trouble | AGILITY:40, SLAYER:40
Cabin Fever | AGILITY:42, RANGED:40, SMITHING:50
A Taste of Hope | AGILITY:45, ATTACK:40, HERBLORE:40, SLAYER:38, CRAFTING:48
The Path of Glouphrie | AGILITY:45, RANGED:47, SLAYER:56, STRENGTH:60
The Heart of Darkness | AGILITY:46, MINING:55, SLAYER:48, THIEVING:48
Recipe for Disaster - King Awowogei | AGILITY:48, COOKING:70, CRAFTING:48
Legends' Quest | AGILITY:50, CRAFTING:50, HERBLORE:45, MAGIC:56, MINING:52, PRAYER:42, SMITHING:50, STRENGTH:50, THIEVING:50, WOODCUTTING:50, QUEST:107
Sins of the Father | AGILITY:52, ATTACK:50, CRAFTING:56, FLETCHING:60, MAGIC:49, MINING:40, PRAYER:50, WOODCUTTING:62, SLAYER:50
A Kingdom Divided | AGILITY:54, CRAFTING:38, HERBLORE:50, MAGIC:35, MINING:42, THIEVING:52, WOODCUTTING:52
Monkey Madness II | AGILITY:55, CRAFTING:70, FIREMAKING:60, SLAYER:69, THIEVING:55, HUNTER:60
Regicide | AGILITY:56
Grim Tales | AGILITY:59, FARMING:45, HERBLORE:52, THIEVING:58, WOODCUTTING:71
Dragon Slayer II | AGILITY:60, CONSTRUCTION:50, CRAFTING:62, HITPOINTS:50, MAGIC:75, MINING:68, SMITHING:70, THIEVING:60, QUEST:200
The Curse of Arrav | AGILITY:61, MINING:64, RANGED:62, SLAYER:37, STRENGTH:58, THIEVING:62
Beneath Cursed Sands | AGILITY:62, CRAFTING:55, FIREMAKING:55
While Guthix Sleeps | AGILITY:66, FIREMAKING:66, HERBLORE:65, HUNTER:62, MAGIC:67, THIEVING:72, FARMING:65, QUEST:180
Making Friends with My Arm | AGILITY:68, CONSTRUCTION:35, FIREMAKING:66, MINING:72
Secrets of the North | AGILITY:69, HUNTER:56, THIEVING:64
Song of the Elves | AGILITY:70, CONSTRUCTION:70, HERBLORE:70, HUNTER:70, MINING:70, SMITHING:70, WOODCUTTING:70, FARMING:70
Another Slice of H.A.M. | ATTACK:15, PRAYER:25
Holy Grail | ATTACK:20
Dream Mentor | COMBAT:85
The Eyes of Glouphrie | CONSTRUCTION:5, MAGIC:46
Tower of Life | CONSTRUCTION:10
The Fremennik Isles | CONSTRUCTION:20
Getting Ahead | CONSTRUCTION:26, CRAFTING:30
The Great Brain Robbery | CONSTRUCTION:30, CRAFTING:16, PRAYER:50
Scrambled! | CONSTRUCTION:38, SMITHING:35
Desert Treasure II - The Fallen Empire | CONSTRUCTION:60, FIREMAKING:75, HERBLORE:62, MAGIC:75, RUNECRAFT:60, THIEVING:70
Recipe for Disaster - Another Cook's Quest | COOKING:10
Recipe for Disaster - Evil Dave | COOKING:25
Big Chompy Bird Hunting | COOKING:30, FLETCHING:5, RANGED:30
Recipe for Disaster - Lumbridge Guide | COOKING:40
Recipe for Disaster - Skrach Uglogwee | COOKING:41, FIREMAKING:20
Heroes' Quest | COOKING:53, FISHING:53, HERBLORE:25, MINING:50, QUEST:55
Swan Song | COOKING:62, CRAFTING:40, FISHING:62, FIREMAKING:42, MAGIC:66, SMITHING:45, QUEST:100
The Giant Dwarf | CRAFTING:12, FIREMAKING:16, MAGIC:33, THIEVING:14
A Ruff Situation | CRAFTING:15
Animal Magnetism | CRAFTING:19, RANGED:30, SLAYER:18, WOODCUTTING:35
Creature of Fenkenstrain | CRAFTING:20, THIEVING:25
Elemental Workshop I | CRAFTING:20, MINING:20, SMITHING:20
The Golem | CRAFTING:20, THIEVING:25
Shades of Mort'ton | CRAFTING:20, FIREMAKING:5, HERBLORE:15
Tears of Guthix | CRAFTING:20, FIREMAKING:49, MINING:20, QUEST:43
In Aid of the Myreque | CRAFTING:25, MAGIC:7, MINING:15, RUNECRAFT:30
Shadow of the Storm | CRAFTING:30
The Slug Menace | CRAFTING:30, RUNECRAFT:30, SLAYER:30, THIEVING:30
Lost City | CRAFTING:31, WOODCUTTING:36
Haunted Mine | CRAFTING:35
Enlightened Journey | CRAFTING:36, FARMING:30, FIREMAKING:20, QUEST:20
Family Crest | CRAFTING:40, MAGIC:59, MINING:40, SMITHING:40
Rum Deal | CRAFTING:42, FARMING:40, PRAYER:47, SLAYER:42, FISHING:50
The Hand in the Sand | CRAFTING:49, THIEVING:17
Enakhra's Lament | CRAFTING:50, FIREMAKING:45, MAGIC:39, PRAYER:43
Lunar Diplomacy | CRAFTING:61, DEFENCE:40, HERBLORE:5, MAGIC:65, MINING:60, WOODCUTTING:55, FIREMAKING:49
The Fremennik Exiles | CRAFTING:65, FISHING:60, RUNECRAFT:55, SMITHING:60, SLAYER:60
Rag and Bone Man II | DEFENCE:20, SLAYER:40
Between a Rock... | DEFENCE:30, MINING:40, SMITHING:50
King's Ransom | DEFENCE:65, MAGIC:45
Forgettable Tale... | FARMING:17, COOKING:22
The Garden of Death | FARMING:20
Garden of Tranquillity | FARMING:25
My Arm's Big Adventure | FARMING:29, WOODCUTTING:10
Fairytale II - Cure a Queen | FARMING:49, HERBLORE:57, THIEVING:40
Sea Slug | FIREMAKING:30
Olaf's Quest | FIREMAKING:40, WOODCUTTING:50
Desert Treasure I | FIREMAKING:50, MAGIC:50, SLAYER:10, THIEVING:53
Fishing Contest | FISHING:10
The Tourist Trap | FLETCHING:10, SMITHING:20
Devious Minds | FLETCHING:50, RUNECRAFT:50, SMITHING:65
Jungle Potion | HERBLORE:3
Zogre Flesh Eaters | HERBLORE:8, RANGED:30, SMITHING:4
Eadgar's Ruse | HERBLORE:31
The Ascent of Arceuus | HUNTER:12
Eagles' Peak | HUNTER:27
Defender of Varrock | HUNTER:52, SMITHING:55
Elemental Workshop II | MAGIC:20, SMITHING:30
Spirits of the Elid | MAGIC:33, MINING:37, RANGED:37, THIEVING:37
The Knight's Sword | MINING:10
Tale of the Righteous | MINING:10, STRENGTH:16
Scorpion Catcher | PRAYER:31
Black Knights' Fortress | QUEST:12
Below Ice Mountain | QUEST:16
Wanted! | QUEST:32
Dragon Slayer I | QUEST:32
Recipe for Disaster - Sir Amik Varze | QUEST:107
Recipe for Disaster - Culinaromancer | QUEST:175
Underground Pass | RANGED:25
Temple of Ikov | RANGED:40, THIEVING:42
Mourning's End Part I | RANGED:60, THIEVING:50
Temple of the Eye | RUNECRAFT:10
What Lies Below | RUNECRAFT:35
Sleeping Giants | SMITHING:15
Tribal Totem | THIEVING:21
The Feud | THIEVING:30
"""

# Quests with no skill/QP requirement of their own, but that matter as links
# in a chain (or as sensible early goals).
NO_REQ_QUESTS = [
    "Cook's Assistant", "Demon Slayer", "Romeo & Juliet", "Shield of Arrav",
    "Sheep Shearer", "The Restless Ghost", "Ernest the Chicken", "Vampyre Slayer",
    "Imp Catcher", "Prince Ali Rescue", "Doric's Quest", "Witch's Potion",
    "Goblin Diplomacy", "Pirate's Treasure", "Misthalin Mystery", "Rune Mysteries",
    "X Marks the Spot", "Druidic Ritual", "Witch's House", "Merlin's Crystal",
    "Tree Gnome Village", "Waterfall Quest", "Plague City", "Biohazard",
    "Priest in Peril", "Nature Spirit", "Gertrude's Cat", "Icthlarin's Little Helper",
    "A Tail of Two Cats", "Death Plateau", "The Fremennik Trials", "Fight Arena",
    "Monkey Madness I", "Roving Elves", "Sheep Herder", "Mourning's End Part II",
    "Bone Voyage", "Client of Kourend", "Alfred Grimhand's Barcrawl",
    "Recipe for Disaster", "Ernest the Chicken",
]

# Hand-entered. This is the part that needs a human review pass.
QUEST_PREREQS = {
    "Dragon Slayer II": ["Legends' Quest", "Dream Mentor", "A Tail of Two Cats",
                          "Animal Magnetism", "Ghosts Ahoy", "Bone Voyage", "Client of Kourend"],
    "Legends' Quest": ["Family Crest", "Heroes' Quest", "Shilo Village",
                        "Underground Pass", "Waterfall Quest"],
    "Heroes' Quest": ["Shield of Arrav", "Lost City", "Merlin's Crystal", "Dragon Slayer I"],
    "Monkey Madness I": ["The Grand Tree", "Tree Gnome Village"],
    "Monkey Madness II": ["Monkey Madness I", "Enlightened Journey",
                           "The Eyes of Glouphrie", "Troll Stronghold", "Watchtower"],
    "Underground Pass": ["Biohazard"],
    "Biohazard": ["Plague City"],
    "Regicide": ["Underground Pass"],
    "Roving Elves": ["Regicide", "Waterfall Quest"],
    "Mourning's End Part I": ["Roving Elves", "Big Chompy Bird Hunting", "Sheep Herder"],
    "Mourning's End Part II": ["Mourning's End Part I"],
    "Song of the Elves": ["Mourning's End Part II"],
    "Desert Treasure I": ["The Dig Site", "Temple of Ikov", "The Tourist Trap",
                           "Troll Stronghold", "Priest in Peril", "Waterfall Quest"],
    "Troll Stronghold": ["Death Plateau"],
    "Eadgar's Ruse": ["Druidic Ritual", "Troll Stronghold"],
    "Dream Mentor": ["Lunar Diplomacy", "Eadgar's Ruse"],
    "Lunar Diplomacy": ["The Fremennik Trials", "Lost City", "Rune Mysteries", "Shilo Village"],
    "Shilo Village": ["Jungle Potion"],
    "Jungle Potion": ["Druidic Ritual"],
    "The Dig Site": ["Druidic Ritual"],
    "Bone Voyage": ["The Dig Site"],
    "Animal Magnetism": ["The Restless Ghost", "Ernest the Chicken", "Priest in Peril"],
    "Ghosts Ahoy": ["Priest in Peril", "The Restless Ghost"],
    "Nature Spirit": ["Priest in Peril", "The Restless Ghost"],
    "A Tail of Two Cats": ["Icthlarin's Little Helper"],
    "Icthlarin's Little Helper": ["Gertrude's Cat"],
    "In Search of the Myreque": ["Nature Spirit"],
    "In Aid of the Myreque": ["In Search of the Myreque"],
    "Darkness of Hallowvale": ["In Aid of the Myreque"],
    "A Taste of Hope": ["Darkness of Hallowvale"],
    "Sins of the Father": ["A Taste of Hope"],
    "The Fremennik Isles": ["The Fremennik Trials"],
    "The Fremennik Exiles": ["The Fremennik Isles", "Lunar Diplomacy", "Mountain Daughter"],
    "Horror from the Deep": ["Alfred Grimhand's Barcrawl"],
    "Desert Treasure II - The Fallen Empire": ["Desert Treasure I", "Secrets of the North",
                                                "Below Ice Mountain", "Temple of the Eye",
                                                "Enakhra's Lament", "My Arm's Big Adventure",
                                                "The Garden of Death"],
    "Secrets of the North": ["Making Friends with My Arm"],
    "Making Friends with My Arm": ["My Arm's Big Adventure", "Swan Song"],
    "My Arm's Big Adventure": ["Eadgar's Ruse"],
    "Swan Song": ["One Small Favour", "Garden of Tranquillity"],
    "One Small Favour": ["Rune Mysteries", "Shilo Village"],
    "Garden of Tranquillity": ["Creature of Fenkenstrain"],
    "Creature of Fenkenstrain": ["Priest in Peril"],
    "King's Ransom": ["Holy Grail", "Merlin's Crystal", "Murder Mystery", "One Small Favour"],
    # Not a quest page on the wiki (it is an activity infobox, with no
    # requirements field for audit_quests.py to read), so this one stays by hand.
    "Knight Waves Training Grounds": ["King's Ransom"],
    "Holy Grail": ["Merlin's Crystal"],
    "The Path of Glouphrie": ["The Eyes of Glouphrie", "Waterfall Quest"],
    "The Eyes of Glouphrie": ["The Grand Tree"],
    "Grim Tales": ["Witch's House"],
    "The Great Brain Robbery": ["Creature of Fenkenstrain", "Cabin Fever"],
    "Cabin Fever": ["Pirate's Treasure", "Rum Deal"],
    "Rum Deal": ["Zogre Flesh Eaters", "Priest in Peril"],
    "Zogre Flesh Eaters": ["Big Chompy Bird Hunting", "Jungle Potion"],
    "Recipe for Disaster - King Awowogei": ["Monkey Madness I", "Recipe for Disaster"],
    "Recipe for Disaster - Sir Amik Varze": ["Recipe for Disaster", "Heroes' Quest"],
    "Recipe for Disaster - Culinaromancer": ["Recipe for Disaster - King Awowogei",
                                                            "Recipe for Disaster - Sir Amik Varze"],
    "While Guthix Sleeps": ["Defender of Varrock", "King's Ransom", "Dream Mentor",
                             "Temple of Ikov", "Tears of Guthix"],
    "Defender of Varrock": ["Family Crest", "Demon Slayer"],
    "The Curse of Arrav": ["Defender of Varrock"],
    "A Kingdom Divided": ["The Ascent of Arceuus", "The Depths of Despair",
                           "The Forsaken Tower", "Tale of the Righteous", "The Queen of Thieves"],
    "Beneath Cursed Sands": ["Contact!"],
    "Land of the Goblins": ["Another Slice of H.A.M."],
    "Another Slice of H.A.M.": ["Death to the Dorgeshuun", "The Dig Site"],
    "Death to the Dorgeshuun": ["The Lost Tribe"],
    "The Lost Tribe": ["Goblin Diplomacy", "Rune Mysteries"],
    # Both checked against their wiki infoboxes, November 2026.
    "The Heart of Darkness": ["Twilight's Promise"],
    "Perilous Moons": ["Twilight's Promise"],
    "Tears of Guthix": ["Temple of Ikov", "Waterfall Quest"],
    "Troll Romance": ["Troll Stronghold"],
    "Haunted Mine": ["Priest in Peril"],
    "Shades of Mort'ton": ["Priest in Peril"],
    "Enakhra's Lament": [],
    "Tai Bwo Wannai Trio": ["Jungle Potion"],
    "Fairytale II - Cure a Queen": ["Fairytale I - Growing Pains"],
    "Royal Trouble": ["Throne of Miscellania"],
    "Scorpion Catcher": ["Alfred Grimhand's Barcrawl"],
    "Olaf's Quest": ["The Fremennik Trials"],
    "Mountain Daughter": [],
    "The Slug Menace": ["Wanted!", "Sea Slug"],
    "Devious Minds": ["Wanted!", "Troll Stronghold", "Doric's Quest"],
    "Wanted!": ["Recruitment Drive", "The Lost Tribe", "Priest in Peril"],
    "Getting Ahead": ["Perilous Moons"],
    "The Forsaken Tower": ["Client of Kourend"],
    "The Queen of Thieves": ["Client of Kourend"],
    "The Depths of Despair": ["Client of Kourend"],
    "The Ascent of Arceuus": ["Client of Kourend"],
    "Tale of the Righteous": ["Client of Kourend"],
    "Temple of the Eye": ["Rune Mysteries"],
    "What Lies Below": ["Rune Mysteries"],
}

WIKI = "https://oldschool.runescape.wiki/w/"
SKILL_NAMES = {"ATTACK","DEFENCE","STRENGTH","HITPOINTS","RANGED","PRAYER","MAGIC","COOKING",
               "WOODCUTTING","FLETCHING","FISHING","FIREMAKING","CRAFTING","SMITHING","MINING",
               "HERBLORE","AGILITY","THIEVING","SLAYER","FARMING","RUNECRAFT","HUNTER",
               "CONSTRUCTION","SAILING"}

def slug(name):
    return re.sub(r'[^a-z0-9]+', '_', name.lower()).strip('_')

def wiki_url(name):
    return WIKI + name.replace(' ', '_')

# ---- merge wiki skill data per quest ----
quests = {}
BOSS_QUEST_LINES = "\n".join(name + " | " + skills for name, (skills, _) in BOSS_QUESTS.items())
for line in (WIKI_SKILLS.strip() + "\n" + BOSS_QUEST_LINES).split('\n'):
    if '|' not in line:
        continue
    name, reqs = [p.strip() for p in line.split('|', 1)]
    entry = quests.setdefault(name, {'skills': {}, 'qp': 0, 'combat': 0})
    if reqs.lower() == 'none':
        continue
    for part in reqs.split(','):
        part = part.strip()
        if ':' not in part:
            continue
        k, v = part.rsplit(':', 1)
        k, v = k.strip().upper(), int(v)
        if k == 'HUNTING':
            k = 'HUNTER'
        if k == 'QUEST':
            entry['qp'] = max(entry['qp'], v)
        elif k == 'COMBAT':
            entry['combat'] = max(entry['combat'], v)
        elif k in SKILL_NAMES:
            entry['skills'][k] = max(entry['skills'].get(k, 0), v)
        else:
            print("WARN unknown skill token:", k, file=sys.stderr)

for q in NO_REQ_QUESTS:
    quests.setdefault(q, {'skills': {}, 'qp': 0, 'combat': 0})
for name, (_, prereqs) in BOSS_QUESTS.items():
    if prereqs:
        QUEST_PREREQS.setdefault(name, prereqs)
# any quest named as a prerequisite must exist as an activity, or the resolver
# reports it as an unresolved reference
for target, prereqs in QUEST_PREREQS.items():
    quests.setdefault(target, {'skills': {}, 'qp': 0, 'combat': 0})
    for pr in prereqs:
        quests.setdefault(pr, {'skills': {}, 'qp': 0, 'combat': 0})

# ---- diary requirement cleaning ----
# The wiki marks some entries "(started)" or "Partial completion of". A quest
# that only has to be started becomes a QUEST_STARTED requirement. "Partial"
# is further in than started, and the plugin can only tell begun from done, so
# since 2026-12-11 those are QUEST_STARTED too, with a hint saying how far
# (PART_WAY below). They asked for the whole quest before.
NOT_A_QUEST = {
    "none", "all quests", "defeat the penance queen",
    "completion of barbarian assault", "knight waves training grounds",
}

def only_started(raw):
    n = raw.strip().strip('"')
    return bool(re.search(r"\(started\)\s*$", n, re.I) or re.match(r"started\s+", n, re.I))


def only_partial(raw):
    return bool(re.search(r"\(partial\)\s*$", raw.strip().strip('"'), re.I))


# How far "partial" is, from the task on the diary's wiki page that asks for it.
# The game only says begun or finished, so these are QUEST_STARTED requirements
# with the rest in words. They used to ask for the whole quest, which kept a
# tier off the list for someone with the mind helmet already made.
PART_WAY = {
    ("ARDOUGNE", "Watchtower"): "far enough to get into the Skavid caves, for the cave "
                                "nightshade task",
    ("KANDARIN", "Elemental Workshop II"): "the mind helmet task is done on the way through "
                                           "the quest",
    ("WESTERN", "One Small Favour"): "far enough to open the Feldip Hills gnome glider",
    ("WESTERN", "Monkey Madness I"): "far enough to walk Ape Atoll with a greegree",
}


def clean_quest(raw):
    n = raw.strip().strip('"')
    n = re.sub(r"\s*\((started|partial|fully completed|completion required|"
               r"Awowogei subquest)\)\s*$", "", n, flags=re.I)
    n = re.sub(r"^(started|completion of|partial completion of)\s+", "", n, flags=re.I)
    return n.strip()

DIARY = {}
DIARY_STARTED = set()
DIARY_PART_WAY = set()
for region, tiers in DIARY_RAW.items():
    DIARY[region] = {}
    for tier, (skills_raw, quests_raw) in tiers.items():
        skills = {}
        for part in skills_raw.split(","):
            part = part.strip()
            if ":" not in part:
                continue
            k, v = part.rsplit(":", 1)
            k = k.strip().upper().replace("DEFENSE", "DEFENCE")
            v = v.strip()
            if not v.isdigit():
                continue          # the wiki table has literal "none" cells
            if k in SKILL_NAMES:
                skills[k] = max(skills.get(k, 0), int(v))
            else:
                print("WARN diary skill token:", region, tier, k, file=sys.stderr)
        qs = []
        for q in quests_raw.split(";"):
            name = clean_quest(q)
            if not name or name.lower() in NOT_A_QUEST:
                continue
            qs.append(name)
            if only_started(q) or only_partial(q):
                DIARY_STARTED.add((region, tier, name))
            if only_partial(q):
                assert (region, name) in PART_WAY, (region, tier, name)
                DIARY_PART_WAY.add((region, tier, name))
        DIARY[region][tier] = (skills, qs)

for region in DIARY:
    for tier in DIARY[region]:
        for q in DIARY[region][tier][1]:
            quests.setdefault(q, {"skills": {}, "qp": 0, "combat": 0})
for extra in EXTRA_ACTIVITIES:
    quests.setdefault(extra, {"skills": {}, "qp": 0, "combat": 0})

# The wiki's own infobox has the last word on a quest's skills, quest points
# and direct prerequisites (see tools/audit_quests.py for why). The hand-made
# tables above still supply anything the wiki page does not state, such as a
# combat level, and every quest the infobox has nothing for.
QUEST_STARTED_PREREQS = set()
for name, wiki in QUEST_WIKI.items():
    entry = quests.setdefault(name, {"skills": {}, "qp": 0, "combat": 0})
    if wiki["skills"]:
        entry["skills"] = dict(wiki["skills"])
    if wiki["qp"]:
        entry["qp"] = wiki["qp"]
    if wiki["prereqs"]:
        QUEST_PREREQS[name] = list(wiki["prereqs"])
        # Where the wiki says a prerequisite only has to be started.
        for pr in wiki.get("started", []):
            QUEST_STARTED_PREREQS.add((name, pr))
        for pr in wiki["prereqs"]:
            quests.setdefault(pr, {"skills": {}, "qp": 0, "combat": 0})

# Every quest the audit read is a goal, whether or not anything else in the
# database names it. The audit reads every quest RuneLite can report as
# finished, so a new release arrives here by re-running it.
for name in QUEST_INFO:
    quests.setdefault(name, {"skills": {}, "qp": 0, "combat": 0})

# What a quest card says. Every quest's description used to be the one word
# "Quest", so a rolled quest was a name and nothing else, and nothing kept a
# level 3 account away from one with a level 83 dragon in it. The wiki's
# infobox has all of it (see tools/audit_quests.py): where it starts, how hard
# and how long, whether a free player can do it, the combat level it
# recommends and the hardest fight.
DIFFICULTY = {"Novice": 1, "Intermediate": 2, "Experienced": 3, "Master": 4, "Grandmaster": 5}


def quest_text(name):
    about = QUEST_INFO.get(name, {})
    difficulty = about.get("difficulty")
    length = about.get("length")
    if difficulty in DIFFICULTY:
        kind = difficulty + (" miniquest" if about.get("miniquest") else " quest")
    elif difficulty in ("1", "2"):
        kind = "Miniquest"
    elif name.startswith("Recipe for Disaster - "):
        kind = "Part of Recipe for Disaster"
    else:
        kind = "Quest"
    first = kind + (", " + length.lower() if length else "") + "."
    if about.get("members") is False:
        first += " Free to play."
    lines = [first]
    if about.get("start"):
        lines.append("Start: " + about["start"])
    fight = about.get("fight")
    # A level 3 monkey is not a fight worth warning anyone about.
    if fight and int(fight[fight.rindex("level ") + 6:-1]) >= 20:
        lines.append("Hardest fight: " + fight + ".")
    return "\n".join(lines)


activities = []
for name in sorted(quests):
    data = quests[name]
    reqs = []
    for skill in sorted(data['skills']):
        reqs.append({"type": "SKILL_LEVEL", "value": skill, "threshold": data['skills'][skill]})
    if data['qp']:
        reqs.append({"type": "QUEST_POINTS", "value": "QUEST_POINTS", "threshold": data['qp']})
    if data['combat']:
        reqs.append({"type": "COMBAT_LEVEL", "value": "COMBAT_LEVEL", "threshold": data['combat']})
    for pr in QUEST_PREREQS.get(name, []):
        reqs.append({"type": "QUEST_STARTED" if (name, pr) in QUEST_STARTED_PREREQS
                     else "QUEST_COMPLETE", "value": pr})
    entry = {
        "id": "quest_" + slug(name),
        "name": name,
        "category": "QUEST",
        "description": quest_text(name),
        "reasonTemplate": "You meet the requirements for this quest",
        # The audit says when the quest is not on the page of its own name
        # (a part of Recipe for Disaster, a miniquest named after a raid).
        "wikiUrl": wiki_url(QUEST_INFO.get(name, {}).get("page", name)),
        "priority": 5,
        "requirements": reqs,
    }
    about = QUEST_INFO.get(name, {})
    if about.get("difficulty") in DIFFICULTY:
        entry["difficulty"] = DIFFICULTY[about["difficulty"]]
    if about.get("members") is False:
        entry["freeToPlay"] = True
    # Recommended, never required: it holds the quest back from the
    # suggestions and shows in a plan as a recommended step, the same way a
    # boss's recommended stats do. A combat level the game itself checks is
    # already a requirement above and is not said twice.
    if about.get("combat", 0) > data['combat']:
        entry["recommended"] = [{"type": "COMBAT_LEVEL", "value": "COMBAT_LEVEL",
                                 "threshold": about["combat"]}]
    activities.append(entry)

# ---- PVM ----
# Slayer levels and quest unlocks are hard gates and accurate. Gear/stat advice
# that is a recommendation rather than a gate lives in the description.
# Getting into the God Wars Dungeon at all: past Dad in Troll Stronghold (the
# whole quest stands in for the part), then 60 Strength to move the boulder or
# 60 Agility for the crack in the wall.
GWD_ENTRANCE = ("ANY_OF", [("SKILL_LEVEL", "STRENGTH", 60), ("SKILL_LEVEL", "AGILITY", 60)], 0)

PVM = [
    ("pvm_zulrah", "Zulrah", [("QUEST_COMPLETE", "Regicide", 0)],
     "Solo boss. Recommended 75+ Ranged/Magic with a blowpipe or trident and good switches."),
    ("pvm_vorkath", "Vorkath", [("QUEST_COMPLETE", "Dragon Slayer II", 0)],
     "Solo dragon boss. Recommended 80+ Ranged, dragonfire protection and an antifire."),
    ("pvm_abyssal_sire", "Abyssal Sire", [("SKILL_LEVEL", "SLAYER", 85),
                                           ("QUEST_COMPLETE", "Enter the Abyss", 0)],
     "Slayer boss. Requires 85 Slayer to damage."),
    ("pvm_kraken", "Kraken", [("SKILL_LEVEL", "SLAYER", 87)],
     "Slayer boss, Magic only. Trident recommended."),
    ("pvm_cerberus", "Cerberus", [("SKILL_LEVEL", "SLAYER", 91)],
     "Slayer boss. Requires 91 Slayer; prayer switching heavy."),
    ("pvm_thermonuclear_smoke_devil", "Thermonuclear smoke devil", [("SKILL_LEVEL", "SLAYER", 93)],
     "Slayer boss. Requires 93 Slayer."),
    ("pvm_alchemical_hydra", "Alchemical Hydra", [("SKILL_LEVEL", "SLAYER", 95)],
     "Slayer boss. Requires 95 Slayer."),
    ("pvm_grotesque_guardians", "Grotesque Guardians", [("SKILL_LEVEL", "SLAYER", 75),
                                                         ("QUEST_COMPLETE", "Priest in Peril", 0)],
     "Slayer boss on a gargoyle task. Requires 75 Slayer and a brittle key."),
    ("pvm_barrows", "Barrows", [("QUEST_COMPLETE", "Priest in Peril", 0)],
     "Low-requirement money maker and a good first 'real' PVM routine."),
    # One entry per boss rather than one for the dungeon: the four rooms have
    # different entry requirements, different killcount, and completely
    # different gear, so a single "God Wars Dungeon bosses" row could not say
    # anything specific enough to act on.
    ("pvm_general_graardor", "General Graardor", [("SKILL_LEVEL", "STRENGTH", 70), ("QUEST_COMPLETE", "Troll Stronghold", 0), GWD_ENTRANCE],
     "Bandos boss. 70 Strength and a hammer to enter the room, 40 Bandos killcount."),
    ("pvm_kreearra", "Kree'arra", [("SKILL_LEVEL", "RANGED", 70), ("QUEST_COMPLETE", "Troll Stronghold", 0), GWD_ENTRANCE],
     "Armadyl boss. 70 Ranged and a mithril grapple to enter, 40 Armadyl killcount. Ranged only."),
    ("pvm_commander_zilyana", "Commander Zilyana", [("SKILL_LEVEL", "AGILITY", 70), ("QUEST_COMPLETE", "Troll Stronghold", 0), GWD_ENTRANCE],
     "Saradomin boss. 70 Agility (not boostable) to enter, 40 Saradomin killcount."),
    ("pvm_kril_tsutsaroth", "K'ril Tsutsaroth", [("SKILL_LEVEL", "HITPOINTS", 70), ("QUEST_COMPLETE", "Troll Stronghold", 0), GWD_ENTRANCE],
     "Zamorak boss. 70 Hitpoints to cross the river, 40 Zamorak killcount."),
    ("pvm_zalcano", "Zalcano", [("QUEST_COMPLETE", "Song of the Elves", 0),
                                 ("SKILL_LEVEL", "MINING", 70),
                                 ("SKILL_LEVEL", "SMITHING", 70)],
     "Group skilling boss in Prifddinas."),
    ("pvm_hespori", "Hespori", [("SKILL_LEVEL", "FARMING", 65)],
     "Farming boss, one kill per seed planted."),
    ("pvm_chambers_of_xeric", "Chambers of Xeric", [],
     "Raid. No hard gate, but 75+ combat stats and 78 Herblore for overloads is the practical floor."),
    ("pvm_theatre_of_blood", "Theatre of Blood", [],
     "Raid. No hard gate; high combat stats and strong gear expected."),
    ("pvm_tombs_of_amascut", "Tombs of Amascut", [("QUEST_COMPLETE", "Beneath Cursed Sands", 0)],
     "Raid with scalable difficulty, so it is approachable earlier than the other two."),
]


# ---- What to wear and what to bring, per boss ----
# Kept separate from the PVM table above because it is a different kind of fact
# with a different source: requirements come from the quest/slayer tables, this
# comes from each boss's /Strategies page. Budget kits are listed first and on
# purpose - someone who has only just met the requirements is not holding a
# twisted bow, and a panel that names only best-in-slot is no use to them.
PVM_PREP = {
    "pvm_zulrah": {
        "setups": [
            ("Ranged (budget)", ["Void ranger helm", "amulet of fury", "Ava's accumulator",
                                 "black d'hide body and chaps", "magic shortbow (i)",
                                 "amethyst arrows", "void knight gloves", "Aranea boots",
                                 "ring of recoil"]),
            ("Magic (budget)", ["Mystic hat", "amulet of glory", "god cape",
                                "mystic robe top and bottom", "trident of the seas",
                                "book of darkness", "barrows gloves", "wizard boots",
                                "ring of recoil"]),
            ("Ranged (best in slot)", ["Masori mask, body and chaps (f)",
                                       "twisted bow or toxic blowpipe", "Zaryte vambraces",
                                       "Dizana's quiver", "necklace of rupture",
                                       "ring of suffering (ri)", "seeking dragon arrows"]),
            ("Magic (best in slot)", ["Ancestral hat, top and bottom",
                                      "Tumeken's shadow or sanguinesti staff",
                                      "occult necklace", "imbued god cape", "tome of fire",
                                      "confliction gauntlets", "magus ring"]),
        ],
        "supplies": ["Extended anti-venom+ (4) - not optional here",
                     "4+ cooked karambwan for combo eating",
                     "Sharks or dark crabs to fill the rest",
                     "1-3 super restores or prayer potions",
                     "Ranging or magic potion to match your setup",
                     "Zul-andra teleport scroll to get back",
                     "Ring of dueling to bank at Ferox"],
        "helper": "Zulrah Helper",
        "helper_id": "zulrah-helper",
    },
    "pvm_vorkath": {
        "setups": [
            ("Ranged (budget)", ["Slayer helmet or Void ranger helm", "salve amulet (ei)",
                                 "Ava's accumulator", "black d'hide body and chaps",
                                 "rune crossbow", "ruby bolts (e) and diamond bolts (e)",
                                 "dragonfire ward or anti-dragon shield", "barrows gloves",
                                 "blessed boots", "archers ring (i)"]),
            ("Ranged (best in slot)", ["Masori mask, body and chaps (f)",
                                       "dragon hunter crossbow",
                                       "ruby and diamond dragon bolts (e)", "salve amulet (ei)",
                                       "Dizana's quiver", "Zaryte vambraces", "dragonfire ward",
                                       "venator ring"]),
            ("Melee (best in slot)", ["Torva full helm, platebody and platelegs",
                                      "dragon hunter lance", "avernic defender",
                                      "salve amulet (ei)", "infernal cape", "ferocious gloves",
                                      "ultor ring"]),
        ],
        "supplies": ["Extended super antifire, or super antifire plus Protect from Magic",
                     "Extended anti-venom+ - skip it only with a serpentine helm",
                     "3-4 super restores or prayer potions",
                     "Manta rays, dark crabs or anglerfish",
                     "Rune pouch: dust, chaos and law runes for Crumble Undead",
                     "Teleport to Rellekka"],
    },
    "pvm_alchemical_hydra": {
        "setups": [
            ("Ranged (budget)", ["Slayer helmet (i)", "amulet of fury", "Ava's assembler",
                                 "black d'hide body and chaps", "toxic blowpipe",
                                 "book of law", "barrows gloves", "blessed boots",
                                 "archers ring (i)"]),
            ("Ranged (best in slot)", ["Slayer helmet (i)", "Masori body and chaps (f)",
                                       "twisted bow", "twisted buckler",
                                       "seeking dragon arrows", "Zaryte vambraces",
                                       "Dizana's quiver", "necklace of anguish", "lightbearer"]),
            ("Melee (best in slot)", ["Slayer helmet (i)", "Torva platebody and platelegs",
                                      "scythe of vitur or dragon hunter lance",
                                      "avernic defender", "amulet of rancour",
                                      "infernal cape", "ferocious gloves", "ultor ring"]),
        ],
        "supplies": ["4-20 prayer potions or super restores - prayer bonus matters more than accuracy here",
                     "4-10 cooked moonlight antelope, or food plus antidote++",
                     "Divine ranging or divine combat potion",
                     "Zaryte crossbow with ruby bolts (e) for specs, if you have one",
                     "House tablet or ring of dueling to bank",
                     "Bonecrusher necklace and bracelet of slaughter are optional quality of life"],
    },
    "pvm_general_graardor": {
        "setups": [
            ("Melee (budget)", ["Helm of neitiznot", "amulet of fury", "fire cape",
                                "Bandos chestplate and tassets", "abyssal whip or dragon scimitar",
                                "dragon defender", "barrows gloves", "dragon boots",
                                "berserker ring (i)"]),
            ("Melee (best in slot)", ["Torva full helm, platebody and platelegs",
                                      "scythe of vitur or ghrazi rapier", "avernic defender",
                                      "amulet of rancour", "infernal cape", "ferocious gloves",
                                      "ultor ring"]),
        ],
        "supplies": ["A hammer, elder maul or Imcando hammer - needed to enter the room",
                     "Any Bandos item to stop the bodyguards attacking you on the way in",
                     "Getting into the dungeon needs 60 Strength or 60 Agility and Troll Stronghold started, plus a rope the first time",
                     "40 killcount for this faction (15 with Grandmaster combat achievements)",
                     "Prayer potions or super restores",
                     "Saradomin brews or high-healing food",
                     "A special attack weapon",
                     "Games necklace or house tablet to get out"],
    },
    "pvm_kreearra": {
        "setups": [
            ("Ranged (budget)", ["Void ranger helm or Armadyl helmet", "amulet of fury",
                                 "Ava's assembler", "black d'hide or Armadyl body and chaps",
                                 "rune crossbow", "ruby bolts (e) and diamond bolts (e)",
                                 "odium ward", "barrows gloves", "Armadyl d'hide boots",
                                 "ring of the gods (i)"]),
            ("Ranged (best in slot)", ["Masori mask, body and chaps (f)",
                                       "twisted bow or Zaryte crossbow", "Zaryte vambraces",
                                       "Dizana's quiver", "necklace of anguish",
                                       "venator ring", "seeking dragon arrows"]),
        ],
        "supplies": ["A crossbow with a mithril grapple - needed to enter the room",
                     "Any Armadyl item to stop the bodyguards attacking you on the way in",
                     "Getting into the dungeon needs 60 Strength or 60 Agility and Troll Stronghold started, plus a rope the first time",
                     "40 killcount for this faction (15 with Grandmaster combat achievements)",
                     "Prayer potions or super restores",
                     "Saradomin brews or high-healing food",
                     "A special attack weapon",
                     "Games necklace or house tablet to get out"],
    },
    "pvm_commander_zilyana": {
        "setups": [
            ("Melee (budget)", ["Helm of neitiznot", "amulet of fury", "fire cape",
                                "Bandos chestplate and tassets", "abyssal whip",
                                "dragon defender", "barrows gloves", "dragon boots",
                                "berserker ring (i)"]),
            ("Melee (best in slot)", ["Torva full helm, platebody and platelegs",
                                      "scythe of vitur", "avernic defender",
                                      "amulet of rancour", "infernal cape",
                                      "ferocious gloves", "ultor ring"]),
        ],
        "supplies": ["Two ropes the first time you go, for the shortcut",
                     "Any Saradomin item to stop the bodyguards attacking you on the way in",
                     "Getting into the dungeon needs 60 Strength or 60 Agility and Troll Stronghold started, plus a rope the first time",
                     "40 killcount for this faction (15 with Grandmaster combat achievements)",
                     "Prayer potions or super restores",
                     "Saradomin brews or high-healing food",
                     "A special attack weapon",
                     "Games necklace or house tablet to get out"],
    },
    "pvm_kril_tsutsaroth": {
        "setups": [
            ("Melee (budget)", ["Helm of neitiznot", "amulet of fury", "fire cape",
                                "Bandos chestplate and tassets", "abyssal whip",
                                "dragon defender", "barrows gloves", "dragon boots",
                                "berserker ring (i)"]),
            ("Melee (best in slot)", ["Torva full helm, platebody and platelegs",
                                      "scythe of vitur", "avernic defender",
                                      "amulet of rancour", "infernal cape",
                                      "ferocious gloves", "ultor ring"]),
        ],
        "supplies": ["Any Zamorak item to stop the bodyguards attacking you on the way in",
                     "Protect from Melee, and watch for K'ril's magic attack",
                     "Getting into the dungeon needs 60 Strength or 60 Agility and Troll Stronghold started, plus a rope the first time",
                     "40 killcount for this faction (15 with Grandmaster combat achievements)",
                     "Prayer potions or super restores",
                     "Saradomin brews or high-healing food",
                     "A special attack weapon",
                     "Games necklace or house tablet to get out"],
    },
    "pvm_tombs_of_amascut": {
        "setups": [
            ("Melee (best to worst)", ["Head: Torva full helm, Neitiznot faceguard, serpentine helm",
                                       "Body: Torva, Bandos, fighter torso",
                                       "Legs: Torva, Bandos",
                                       "Weapon: Osmumten's fang, keris partisan of breaching, ghrazi rapier",
                                       "Shield: avernic then dragon defender",
                                       "Neck: rancour, torture, blood fury",
                                       "Cape: infernal then fire cape",
                                       "Hands: ferocious then barrows gloves",
                                       "Boots: primordial then dragon boots",
                                       "Ring: ultor then berserker (i)"]),
            ("Ranged (best to worst)", ["Head/body/legs: Masori (f), Masori, crystal",
                                        "Weapon: twisted bow, Zaryte crossbow, bow of faerdhinen",
                                        "Shield: twisted buckler, dragonfire ward, odium ward",
                                        "Ammo: seeking dragon arrows or ruby dragon bolts (e)",
                                        "Neck: rupture then anguish",
                                        "Cape: Dizana's quiver, Ava's assembler, Ava's accumulator",
                                        "Hands: Zaryte vambraces then barrows gloves",
                                        "Ring: venator ring",
                                        "Lightbearer"]),
            ("Magic (best to worst)", ["Head/body/legs: ancestral then virtus",
                                       "Weapon: Tumeken's shadow, eye of Ayak, sanguinesti staff, trident of the swamp",
                                       "Shield: Elidinis' ward (f), arcane spirit shield",
                                       "Neck: occult necklace",
                                       "Cape: imbued god cape",
                                       "Hands: confliction gauntlets then tormented bracelet",
                                       "Ring: magus ring",
                                       "Lightbearer",
                                       "Ring: seers ring (i)"]),
        ],
        "supplies": ["Saradomin brews and super restores",
                     "Combat potion matching your style",
                     "Smelling salts - take Power or Chaos early for them",
                     "Blessed crystal scarabs, silk dressings and tears of Elidinis from the chests",
                     "Stamina potions",
                     "Everything in each row runs best to worst - anything on the row is doable"],
    },
    "pvm_theatre_of_blood": {
        "setups": [
            ("Melee (best to worst)", ["Head: Torva or oathplate helm, Neitiznot faceguard, Blood Moon helm",
                                       "Body: Torva or oathplate, Bandos, fighter torso",
                                       "Legs: Torva or oathplate, Bandos, obsidian platelegs",
                                       "Cape: infernal then fire cape",
                                       "Hands: ferocious then barrows gloves",
                                       "Weapon: scythe of vitur, soulreaper axe or blade of saeldor, abyssal tentacle",
                                       "Shield: avernic then dragon defender",
                                       "Neck: rancour, torture, blood fury",
                                       "Boots: primordial then dragon boots",
                                       "Ring: ultor, bellator, berserker (i)"]),
            ("Ranged (best to worst)", ["Void ranger helm with elite void top and robe",
                                        "Hands: void knight gloves",
                                        "Weapon: twisted bow plus toxic blowpipe",
                                        "Ammo: seeking dragon arrows then dragon arrows",
                                        "Neck: rupture then anguish",
                                        "Cape: Dizana's quiver then Ava's assembler"]),
            ("Magic (best to worst)", ["Head/body/legs: ancestral or virtus",
                                       "Void mage helm with elite void top and robe",
                                       "Cape: infernal cape then imbued god cape",
                                       "Weapon: eye of Ayak, kodai wand, nightmare staff",
                                       "Shield: Elidinis' ward (f)",
                                       "Neck: occult necklace",
                                       "Hands: confliction gauntlets then tormented bracelet"]),
        ],
        "supplies": ["Prayer potions, super restores and Saradomin brews",
                     "Sharks or anglerfish",
                     "Stamina potions",
                     "Rune pouch for barrage and thralls",
                     "Special weapons: dragon claws, elder maul, Bandos godsword or crystal halberd",
                     "Everything in each row runs best to worst - anything on the row is doable"],
    },
    "pvm_chambers_of_xeric": {
        "setups": [
            ("Melee (best to worst)", ["Head: Torva or oathplate helm, Neitiznot faceguard, Inquisitor's great helm",
                                       "Weapon: scythe of vitur, dragon hunter lance or soulreaper axe, ghrazi rapier or blade of saeldor",
                                       "Body: Torva or oathplate, Inquisitor's hauberk, Bandos",
                                       "Legs: Torva or oathplate, Inquisitor's plateskirt, Bandos",
                                       "Shield: avernic then dragon defender",
                                       "Neck: rancour, torture, blood fury or fury",
                                       "Cape: infernal then fire cape",
                                       "Lightbearer",
                                       "Ring: ultor then berserker (i)",
                                       "Hands: ferocious then barrows gloves",
                                       "Boots: primordial then Aranea boots"]),
            ("Ranged (best to worst)", ["Head/body/legs: Masori (f), Masori, Armadyl",
                                        "Weapon: twisted bow plus toxic blowpipe, then dragon hunter crossbow or Zaryte crossbow",
                                        "Ammo: seeking dragon arrows or ruby dragon bolts (e)",
                                        "Neck: rupture then anguish",
                                        "Cape: Dizana's quiver, Ava's assembler, Ava's accumulator",
                                        "Ring: venator ring",
                                        "Hands: Zaryte vambraces then barrows gloves",
                                        "Boots: pegasian boots"]),
            ("Magic (best to worst)", ["Head/body/legs: ancestral then virtus",
                                       "Weapon: Tumeken's shadow, eye of Ayak, dragon hunter wand",
                                       "Shield: Elidinis' ward (f), tome of earth or fire",
                                       "Neck: occult then fury",
                                       "Cape: imbued god cape",
                                       "Ring: magus ring",
                                       "Hands: confliction gauntlets then tormented bracelet"]),
        ],
        "supplies": ["Prepot a stamina before you go in",
                     "Saradomin brews, super restores and sanfew serums",
                     "Potions matching the style you are bringing",
                     "The raid builds most of its own supplies from the rooms you get",
                     "Gear beyond this depends on which rooms your raid rolls - check the wiki page per room"],
    },
    "pvm_abyssal_sire": {
        "setups": [
            ("Melee (budget)", ["Black mask (i)", "amulet of glory", "fire cape",
                                "fighter torso", "Bandos tassets", "abyssal whip or ghrazi rapier",
                                "dragon defender", "barrows gloves", "dragon boots",
                                "berserker ring (i)"]),
            ("Melee (best in slot)", ["Slayer helmet (i)", "Torva platebody and platelegs",
                                      "emberlight", "avernic defender", "amulet of rancour",
                                      "infernal cape", "ferocious gloves", "lightbearer"]),
        ],
        "supplies": ["Scorching bow, or any ranged weapon, for the respiratory systems",
                     "A staff to autocast Ancient Magicks for the spawn phase",
                     "Super combat potion",
                     "Several super restores",
                     "Anglerfish or similar high-healing food",
                     "Special attack weapon",
                     "House teleport tablet for quick banking",
                     "Bracelet of slaughter to extend the task"],
    },
    "pvm_kraken": {
        "setups": [
            ("Magic (budget)", ["Black mask (i)", "amulet of glory", "god cape",
                                "Ahrim's robetop and robeskirt", "trident of the swamp",
                                "mage's book", "barrows gloves", "infinity boots",
                                "ring of suffering (i)"]),
            ("Magic (best in slot)", ["Slayer helmet (i)", "Ancestral robe top and bottom",
                                      "Tumeken's shadow or eye of Ayak", "Elidinis' ward (f)",
                                      "occult necklace", "imbued god cape",
                                      "confliction gauntlets", "magus ring"]),
        ],
        "supplies": ["Fishing explosives to disturb the whirlpools - bring plenty",
                     "8-10 prayer potions (4)",
                     "10+ cooked karambwan or better food",
                     "Magic boost: saturated heart or ancient brew",
                     "Rune pouch with your spell runes",
                     "A teleport out"],
    },
    "pvm_grotesque_guardians": {
        "setups": [
            ("Melee (budget)", ["Slayer helmet (i)", "amulet of fury", "fire cape",
                                "fighter torso", "Bandos tassets", "abyssal tentacle",
                                "dragon defender", "barrows gloves", "dragon boots",
                                "berserker ring (i)"]),
            ("Melee (best in slot)", ["Slayer helmet (i)", "Torva platebody and platelegs",
                                      "scythe of vitur", "avernic defender",
                                      "amulet of rancour", "infernal cape",
                                      "ferocious gloves", "ultor ring"]),
        ],
        "supplies": ["Rock hammer or granite hammer - you cannot finish them without it",
                     "Brittle key (one-off, unlocks the roof permanently)",
                     "An active gargoyle Slayer task",
                     "Super restores rather than prayer potions",
                     "4+ anglerfish",
                     "Divine super combat potion",
                     "Slayer ring to teleport back"],
    },
    "pvm_barrows": {
        "setups": [
            ("Magic (budget)", ["Helm of neitiznot", "amulet of air", "god cape",
                                "mystic robe top and bottom", "staff of air",
                                "rune kiteshield", "combat bracelet", "climbing boots",
                                "ring of dueling"]),
            ("Magic (stronger)", ["Ancestral hat, top and bottom", "trident of the swamp",
                                  "occult necklace", "imbued god cape", "Elidinis' ward (f)",
                                  "tormented bracelet", "eternal boots", "magus ring"]),
        ],
        "supplies": ["Spade - you cannot enter the crypts without it",
                     "4-5 prayer potions",
                     "Sharks or similar food",
                     "Runes for air spells or Iban blast",
                     "Barrows teleport tablet and a house tablet",
                     "Combat or ranging potion if you are meleeing the brothers"],
    },
    "pvm_thermonuclear_smoke_devil": {
        "setups": [
            ("Magic (budget)", ["Facemask or slayer helmet", "amulet of glory", "god cape",
                                "Ahrim's robetop and robeskirt", "trident of the swamp",
                                "mage's book", "barrows gloves", "infinity boots",
                                "seers ring (i)"]),
            ("Melee (budget)", ["Facemask or slayer helmet", "amulet of fury", "fire cape",
                                "Bandos chestplate and tassets", "abyssal tentacle",
                                "dragon defender", "barrows gloves", "dragon boots",
                                "berserker ring (i)"]),
            ("Magic (best in slot)", ["Slayer helmet (i)", "Virtus robe top and bottom",
                                      "Tumeken's shadow", "Elidinis' ward (f)",
                                      "occult necklace", "imbued god cape",
                                      "confliction gauntlets", "magus ring"]),
        ],
        "supplies": ["A facemask, gas mask or slayer helmet must be worn or the smoke damages you",
                     "5+ super restores",
                     "Dark crabs or similar food",
                     "Saturated heart or other boost",
                     "Special attack weapon",
                     "Rune pouch and a house teleport tablet"],
    },
    "pvm_zalcano": {
        "setups": [
            ("Skilling kit", ["Best pickaxe you can wield - crystal, dragon or infernal",
                              "Varrock armour (tier 4 mines extra tephra)",
                              "or full graceful for the run energy",
                              "prospector helmet", "dragonbone necklace for prayer bonus",
                              "mining cape (t) or max cape", "regen bracelet",
                              "devout or graceful boots"]),
        ],
        "supplies": ["1-3 stamina potions depending on your Agility",
                     "8 doses of Saradomin brew, or ordinary food if you are paying attention",
                     "Teleport crystal to leave",
                     "Keep inventory slots free for tephra and loot"],
    },
    "pvm_hespori": {
        "setups": [
            ("Melee", ["Helm of Neitiznot", "amulet of glory", "fire cape or obsidian cape",
                       "fighter torso or rune platebody", "dragon platelegs or rune platelegs",
                       "abyssal whip or dragon scimitar", "dragon defender or rune kiteshield",
                       "barrows gloves or combat bracelet", "dragon boots or rune boots",
                       "berserker ring",
                       "a special attack weapon such as a dragon dagger",
                       "60+ melee stats is the practical floor"]),
            ("Magic", ["Mystic hat", "amulet of glory", "mystic robe top", "mystic robe bottom",
                       "smoke battlestaff or staff of fire", "tome of fire", "mystic gloves",
                       "mystic boots", "seers ring",
                       "Fire spells - Hespori takes 100% extra damage from them",
                       "59 Magic for Fire Blast", "40 Prayer for Protect from Magic"]),
        ],
        "supplies": ["Hespori seed - no seed, no fight",
                     "Rake, seed dibber and spade",
                     "A ranged weapon such as darts or a blowpipe to clear the flowers fast",
                     "High-healing food",
                     "Antipoison",
                     "Prayer potion if the fight runs long"],
    },
    "pvm_cerberus": {
        "setups": [
            ("Melee (budget)", ["Slayer helmet (i)", "amulet of fury", "fire cape",
                                "Bandos chestplate and tassets or Torag's platebody and platelegs",
                                "abyssal whip or Saradomin sword", "dragon defender",
                                "barrows gloves", "dragon boots", "berserker ring (i)",
                                "spectral spirit shield if you own one"]),
            ("Melee (best in slot)", ["Slayer helmet (i)", "Inquisitor's hauberk and plateskirt",
                                      "scythe of vitur",
                                      "avernic defender or spectral spirit shield",
                                      "amulet of rancour", "infernal cape", "ferocious gloves",
                                      "ultor ring"]),
            ("Ranged (best in slot)", ["Slayer helmet (i)", "Masori body and chaps (f)",
                                       "twisted bow", "seeking dragon arrows", "necklace of rupture",
                                       "Dizana's quiver",
                                       "Zaryte vambraces", "lightbearer"]),
        ],
        "supplies": ["6-9 prayer potions or super restores - the souls drain prayer fast",
                     "1-2 divine super combat potions",
                     "12-14 dark crabs or sharks",
                     "A spec weapon: elder maul, dragon claws or Zaryte crossbow",
                     "Rune pouch for thralls if you have Arceuus unlocked",
                     "House teleport tablet"],
    },
}

def strategy_url(pid, name):
    """The page the gear came from. The original bosses all have a /Strategies
    page; the newer entries say which page they used, and a monster with no
    strategy page of its own points at its money making guide instead."""
    sources = BOSS_SOURCES.get(pid)
    if sources is None:
        return wiki_url(name) + "/Strategies"
    for marker in ("/Strategies", "Money_making_guide"):
        for url in sources:
            if marker in url and "api.php" not in url:
                return url
    return wiki_url(BOSS_WIKI_PAGE.get(pid, name))


PVM += BOSSES
PVM_PREP.update(BOSS_PREP)

def requirement(t, v, thr):
    if t == "ANY_OF":
        return {"type": "ANY_OF", "anyOf": [requirement(*option) for option in v]}
    r = {"type": t, "value": v}
    if thr:
        r["threshold"] = thr
    return r


for pid, name, reqs, desc in PVM:
    out = [requirement(t, v, thr) for t, v, thr in reqs]
    entry = {
        "id": pid, "name": name, "category": "PVM", "description": desc,
        "reasonTemplate": "Your stats support this now",
        "wikiUrl": wiki_url(BOSS_WIKI_PAGE.get(pid, name)), "priority": 6, "requirements": out,
    }
    prep = PVM_PREP.get(pid)
    if prep:
        entry["setups"] = [{"name": n, "items": items} for n, items in prep["setups"]]
        entry["supplies"] = prep["supplies"]
        entry["strategyUrl"] = strategy_url(pid, name)
        if prep.get("helper"):
            entry["helperPlugin"] = prep["helper"]
            if prep.get("helper_id"):
                entry["helperPluginId"] = prep["helper_id"]
    activities.append(entry)

# ---- Minigames / unlocks ----
MISC = [
    ("minigame_barbarian_assault", "Barbarian Assault", "MINIGAME", [],
     "Team minigame; the source of Void knight equipment."),
    ("minigame_pest_control", "Pest Control", "MINIGAME", [("COMBAT_LEVEL", "COMBAT_LEVEL", 40)],
     "Void knight equipment and cheap combat experience."),
    ("minigame_wintertodt", "Wintertodt", "MINIGAME", [("SKILL_LEVEL", "FIREMAKING", 50)],
     "Safe Firemaking training with useful supply drops."),
    ("minigame_tempoross", "Tempoross", "MINIGAME", [("SKILL_LEVEL", "FISHING", 35)],
     "Safe Fishing training, source of the fish barrel and tackle box."),
    # The wiki: competitive "requires players to have a minimum total level of
    # 750 and 30 Quest points, or a minimum total level of 1,500 if they have
    # less than 30 Quest points". (750 and 30) or 1,500 is the same as 750, and
    # either 30 or 1,500, which is what the two requirements below say. Casual
    # games need nothing, and pay nothing, so the gate is on the rewards.
    ("minigame_last_man_standing", "Last Man Standing", "MINIGAME",
     [("TOTAL_LEVEL", "TOTAL_LEVEL", 750),
      ("ANY_OF", [("QUEST_POINTS", "QUEST_POINTS", 30), ("TOTAL_LEVEL", "TOTAL_LEVEL", 1500)], 0)],
     "Safe PvP in the Ferox Enclave: nothing is lost on death, and you bring nothing in, "
     "since the game hands out the gear. Points come from competitive games only, up to 9 "
     "a game by placement and kills, and placement points need at least one kill. "
     "Competitive is on members' worlds and needs 750 total level and 30 Quest points, or "
     "1,500 total level. Casual games need nothing and pay nothing. "
     "75 points buys a rune pouch note."),
    # The description carries the wiki's own units rather than a points-per-hour
    # figure it does not publish: 1 point per 3 fruits, 35 for a full sack, and
    # 19 minutes per 100 fruits. From those a player can work out what 250
    # points costs them, which is the question a reward-shop price raises.
    ("minigame_tithe_farm", "Tithe Farm", "MINIGAME", [("SKILL_LEVEL", "FARMING", 34)],
     "Farming minigame paid in points: 1 point per 3 fruits deposited, and 35 for "
     "a full 100-fruit sack. Roughly 19 minutes per 100 fruits. No favour needed."),
    ("minigame_guardians_of_the_rift", "Guardians of the Rift", "MINIGAME",
     [("SKILL_LEVEL", "RUNECRAFT", 27), ("QUEST_COMPLETE", "Temple of the Eye", 0)],
     "Runecraft training and the main source of Runecraft pets and outfits."),
    ("minigame_fight_caves", "Fight Caves", "MINIGAME", [],
     "Solo wave minigame for the fire cape; 70+ Ranged and a good prayer book expected."),
    ("unlock_warriors_guild", "Warriors' Guild entry", "SKILLING",
     [("ANY_OF", None, 0)], "Dragon defender unlock."),
    # Both from the wiki's Farming runs and Bird house trapping pages, November 2026.
    ("skilling_herb_runs", "Start Farming herb runs", "SKILLING", [("SKILL_LEVEL", "FARMING", 9)],
     (
        "Plant a herb seed in every herb patch you have, then come back about 80 minutes "
        "later to harvest and plant again. A run takes five to ten minutes.\n"
        "At each patch:\n"
        "* Rake the weeds\n"
        "* Add compost\n"
        "* Plant the seed with a seed dibber\n"
        "* Note the herbs at the Tool Leprechaun\n"
        "Patches:\n"
        "* Falador\n"
        "* Port Phasmatys (Priest in Peril)\n"
        "* Ardougne\n"
        "* Catherby\n"
        "* Hosidius\n"
        "* Farming Guild (65 Farming)\n"
        "* Varlamore (Children of the Sun)\n"
        "* Troll Stronghold (My Arm's Big Adventure)\n"
        "* Weiss (Making Friends with My Arm)\n"
        "* Harmony Island (elite Morytania Diary)\n"
        "Log out at a patch and the next run starts with you standing at it.")),
    ("skilling_tree_runs", "Start tree runs", "SKILLING", [("SKILL_LEVEL", "FARMING", 15)],
     (
        "One trip for every tree patch you have: regular trees, fruit trees and, once you can "
        "reach a patch for them, hardwood trees.\n"
        "At each patch:\n"
        "* Check the grown tree's health for the xp\n"
        "* Pay the gardener to clear it\n"
        "* Plant the next sapling\n"
        "* Pay the gardener to protect it\n"
        "Regular trees, about 1,400 coins in clearing fees:\n"
        "* Lumbridge, Varrock, Falador and Taverley\n"
        "* Gnome Stronghold\n"
        "* Farming Guild (65 Farming)\n"
        "* Auburn Valley (Children of the Sun)\n"
        "Fruit trees, about a day to grow, so once a day:\n"
        "* Gnome Stronghold and Tree Gnome Village\n"
        "* Catherby and Brimhaven\n"
        "* Lletya (Mourning's End Part I)\n"
        "* Farming Guild (85 Farming)\n"
        "* Kastori\n"
        "Hardwood trees, three to four days to grow:\n"
        "* Fossil Island, three patches (Bone Voyage)\n"
        "* Locus Oasis (The Ribbiting Tale of a Lily Pad Labour Dispute)\n"
        "* Anglers' Retreat (51 Sailing)\n"
        "Levels:\n"
        "* Trees: oak 15, willow 30, maple 45, yew 60, magic 75\n"
        "* Fruit trees: apple 27, banana 33, orange 39, curry 42, pineapple 51, papaya 57, "
        "palm 68, dragonfruit 81\n"
        "* Hardwood: teak 35, mahogany 55, camphor 66, ironwood 80, rosewood 92\n"
        "* Calquat 72, crystal 74, celastrus 85, redwood 90")),
    ("skilling_birdhouse_runs", "Start birdhouse runs", "SKILLING",
     [("QUEST_COMPLETE", "Bone Voyage", 0), ("SKILL_LEVEL", "HUNTER", 5),
      ("SKILL_LEVEL", "CRAFTING", 5)],
     (
        "Four bird house spots on Fossil Island fill with birds about 50 minutes after you "
        "set them.\n"
        "Setting one:\n"
        "* Build a bird house from logs and a clockwork, with a hammer and chisel\n"
        "* Place it on the spot\n"
        "* Fill it with 10 seeds. Any hop, herb, flower, bush or allotment seed gives the "
        "same loot\n"
        "Emptying a full house gives the clockwork back, so four clockworks last forever.\n"
        "Route:\n"
        "* Digsite pendant to Fossil Island\n"
        "* Magic mushtree to Verdant Valley, the north house then the south one\n"
        "* Mushtree to Mushroom Meadow for the third\n"
        "* Run south to the Tar Swamp for the fourth\n"
        "Which bird house (Hunter, then Crafting):\n"
        "* Regular 5 and 5\n"
        "* Oak 14 and 15\n"
        "* Willow 24 and 25\n"
        "* Teak 34 and 35\n"
        "* Maple 44 and 45\n"
        "* Mahogany 49 and 50\n"
        "* Yew 59 and 60\n"
        "* Magic 74 and 75\n"
        "* Redwood 89 and 90")),
    ("skilling_graceful_set", "Buy a Graceful outfit", "SKILLING", [],
     "Marks of grace from rooftop courses; weight reduction that pays off everywhere."),
    ("skilling_rooftop_agility", "Rooftop courses, for marks of grace", "SKILLING", [],
     "Marks of grace appear on rooftop courses, at most one every 3 minutes. From level 40, "
     "Canifis gives the most, about 12 to 18 an hour, until Ardougne at 90. A course 20 or "
     "more levels below you drops 80% fewer marks, Canifis excepted. Marks vanish after 10 "
     "minutes on the ground. A full Graceful outfit is 260 marks."),
    ("skilling_slayer", "Slayer tasks, for Slayer points", "SKILLING", [],
     "Points start on your fifth task, and never come from Turael, Aya or Spria. Per task: "
     "Vannaka 8, Chaeldar 10, Nieve 12, Duradel 15, Konar 18. Every 10th task pays 5x and "
     "every 50th 15x. Vannaka needs combat 40, Chaeldar 70, Konar 75, Nieve 85, Duradel 100 "
     "and Slayer 50."),
]

# Activities whose wiki page is not named after the activity.
MISC_WIKI = {
    "skilling_graceful_set": "Graceful_outfit",
    "skilling_rooftop_agility": "Mark_of_grace",
    "skilling_slayer": "Slayer_reward_point",
    "skilling_herb_runs": "Farming_runs",
    "skilling_birdhouse_runs": "Bird_house_trapping",
    "skilling_tree_runs": "Farming_runs",
}

# Which activity mints the currency a shop item is bought with.
#
# A price with no route to it is the complaint this answers: "Tithe Farm reward
# shop, 250 points" named the shop and stopped, leaving the player to find out
# elsewhere what Tithe Farm is, how points accrue and how long 250 takes. The
# named activity is planned as a step ahead of the purchase, and its kit also
# serves as the item's "what to bring" - see ItemSource.getPreparationFrom.
ITEM_CURRENCY = {
    'SEED_BOX': 'minigame_tithe_farm',
    'BOTTOMLESS_COMPOST_BUCKET': 'minigame_tithe_farm',
    'FISH_BARREL': 'minigame_tempoross',
    'TACKLE_BOX': 'minigame_tempoross',
    'GRACEFUL_HOOD': 'skilling_rooftop_agility',
    'HERB_SACK': 'minigame_tithe_farm',
    'RUNE_POUCH': 'minigame_last_man_standing',
}

# What to wear and bring to a minigame, and where its strategy page is.
# Same shape and same purpose as PVM_PREP above; these were living only in the
# generated file for a while, which meant regenerating deleted them.
MISC_PREP = {'minigame_last_man_standing': {'supplies': [
                  'Nothing - items cannot be brought in',
                  'Ring of dueling or the Minigame teleport, to reach Ferox Enclave without the Wilderness']},
 'skilling_slayer': {'supplies': ['Enchanted gem, from any Slayer master, to check your task anywhere']},
 'skilling_herb_runs': {'setups': [['Equipment',
                                    ["Farmer's strawhat, jacket, boro trousers and boots, or graceful",
                                     'magic secateurs']]],
                        'supplies': ['One herb seed per patch',
                                     'rake, spade and seed dibber',
                                     'compost, supercompost or ultracompost (or a bottomless compost bucket)',
                                     "Explorer's ring for Falador",
                                     'ectophial for Port Phasmatys',
                                     'Ardougne cloak for Ardougne',
                                     'Catherby teleport tablet',
                                     "Xeric's talisman for Hosidius",
                                     'skills necklace for the Farming Guild',
                                     'quetzal whistle for Varlamore',
                                     'stony basalt and icy basalt for Troll Stronghold and Weiss',
                                     'Harmony island teleport tablet'],
                        'strategyUrl': 'https://oldschool.runescape.wiki/w/Farming_runs#Herb_run'},
 'skilling_tree_runs': {'setups': [['Equipment',
                                    ["Farmer's strawhat, jacket, boro trousers and boots, or graceful"]]],
                        'supplies': ['One sapling per patch: tree, fruit tree and hardwood saplings',
                                     'Payment for each gardener, to protect the tree',
                                     'Coins for clearing the patches',
                                     'rake and spade',
                                     'ring of wealth for Falador Park',
                                     'slayer ring for the Gnome Stronghold',
                                     'skills necklace for the Farming Guild',
                                     'teleport crystal for Lletya',
                                     'Pendant of Ates for Auburn Valley and Kastori',
                                     'Digsite pendant for Fossil Island',
                                     'Lumbridge, Varrock and Camelot teleports'],
                        'strategyUrl': 'https://oldschool.runescape.wiki/w/Farming_runs#Tree,_fruit_tree,_calquat_tree,_and_celastrus_tree_run'},
 'skilling_birdhouse_runs': {'setups': [['Equipment',
                                         ['strung rabbit foot, for more ring and egg nests']]],
                             'supplies': ['40 seeds, 10 per bird house',
                                          'clockwork (bring one extra to build the next house on the way)',
                                          'hammer and chisel',
                                          '4 logs of your best tier',
                                          'Digsite pendant',
                                          'Hunter potion, to reach the next tier early'],
                             'strategyUrl': 'https://oldschool.runescape.wiki/w/Bird_house_trapping#Recommended_setup'},
 'minigame_barbarian_assault': {'setups': [['Any role',
                                            ['Weapon: any, the roles barely use one',
                                             'Penance gloves, once you have earned them']]],
                                'supplies': ['A few sharks',
                                             'The horn is handed to you in the lobby'],
                                'strategyUrl': 'https://oldschool.runescape.wiki/w/Barbarian_Assault/Strategies'},
 'minigame_pest_control': {'setups': [['Your best combat gear',
                                       ['Weapon: your best melee weapon (a dragon scimitar or '
                                        'abyssal whip is plenty)',
                                        'Armour: the best you own (you keep everything if you die)',
                                        'Ranged or Magic gear works too',
                                        'A special attack weapon for the portals (a dragon dagger '
                                        'will do)']]],
                           'supplies': ['Nothing: your health is restored between games'],
                           'strategyUrl': 'https://oldschool.runescape.wiki/w/Pest_Control/Strategies'},
 'minigame_wintertodt': {'setups': [['Any four warm items, for example',
                                     ['Bruma torch',
                                      'Warm gloves',
                                      'Fire cape or clue hunter garb',
                                      'Santa hat or woolly hat']]],
                         'supplies': ['Knife',
                                      'Tinderbox',
                                      'Hammer, for repairing the braziers',
                                      'Rejuvenation potions are made from the herbs that drop '
                                      'in'],
                         'strategyUrl': 'https://oldschool.runescape.wiki/w/Wintertodt'},
 'minigame_tempoross': {'setups': [['Nothing worth wearing',
                                    ["Angler's outfit, for the Fishing bonus"]]],
                        'supplies': ['Harpoon or dragon harpoon',
                                     'Rope and a hammer are provided at the docks',
                                     'A knife, if you want to cook as you go'],
                        'strategyUrl': 'https://oldschool.runescape.wiki/w/Tempoross'},
 'minigame_tithe_farm': {'setups': [["Farmer's outfit, for the xp bonus",
                                    ["Farmer's strawhat",
                                     "Farmer's jacket",
                                     "Farmer's boro trousers",
                                     "Farmer's boots"]]],
                         'supplies': ['Spade',
                                      'Seed dibber',
                                      'Watering can, six to eight of them, which is what '
                                      'the wiki recommends',
                                      'Seeds are taken from the table inside, one tier at a '
                                      'time',
                                      "Gricoller's can, once you can afford one, ends the "
                                      'refilling'],
                         'strategyUrl': 'https://oldschool.runescape.wiki/w/Tithe_Farm'},
 'minigame_guardians_of_the_rift': {'setups': [['Runecraft kit',
                                                ['Full graceful',
                                                 'Raiments of the eye, once you have the '
                                                 'set']]],
                                    'supplies': ['Pickaxe',
                                                 'Chisel, for the guardian stones',
                                                 'Stamina potion',
                                                 'Catalytic talisman or elemental talisman'],
                                    'strategyUrl': 'https://oldschool.runescape.wiki/w/Guardians_of_the_Rift/Strategies'},
 'minigame_fight_caves': {'setups': [['Ranged (the standard way)',
                                      ['Void ranger helm, void knight top and void knight '
                                       "robe, or black d'hide",
                                       "Ava's assembler or Ava's accumulator",
                                       'Necklace of anguish or amulet of fury',
                                       'Toxic blowpipe, or rune crossbow with diamond bolts '
                                       '(e)',
                                       'Barrows gloves',
                                       'Pegasian boots or snakeskin boots']]],
                          'supplies': ['Saradomin brew (4)',
                                       'Super restore (4)',
                                       'Cooked karambwan for combo eating',
                                       'Ranging potion',
                                       'Prayer potions, if you are not using super restores'],
                          'strategyUrl': 'https://oldschool.runescape.wiki/w/Fight_Caves/Strategies'},
 'unlock_warriors_guild': {'setups': [['Your best melee gear',
                                       ['Weapon: your best melee weapon (the animated armour '
                                        'can only be fought with melee)',
                                        'Armour: the best you own (the set you animate stays in '
                                        'your inventory)']]],
                           'supplies': ['Rune full helm, platebody and platelegs to animate',
                                        'Sharks or monkfish',
                                        'Games necklace'],
                           'strategyUrl': 'https://oldschool.runescape.wiki/w/Warriors%27_Guild'}}

for mid, name, cat, reqs, desc in MISC:
    out = []
    for t, v, thr in reqs:
        if t == "ANY_OF" and v:
            # Options written out in the row itself, as for Last Man Standing.
            out.append(requirement(t, v, thr))
            continue
        if t == "ANY_OF":
            out.append({"type": "ANY_OF", "anyOf": [
                {"type": "SKILL_LEVEL", "value": "ATTACK", "threshold": 99},
                {"type": "SKILL_LEVEL", "value": "STRENGTH", "threshold": 99},
                {"type": "COMBINED_SKILL_LEVEL", "value": "ATTACK,STRENGTH", "threshold": 130},
            ]})
            continue
        r = {"type": t, "value": v}
        if thr:
            r["threshold"] = thr
        out.append(r)
    entry = {
        "id": mid, "name": name, "category": cat, "description": desc,
        "reasonTemplate": "Available to you now",
        "wikiUrl": WIKI + MISC_WIKI[mid] if mid in MISC_WIKI else wiki_url(name),
        "priority": 4, "requirements": out,
    }
    prep = MISC_PREP.get(mid)
    if prep:
        if prep.get("setups"):
            entry["setups"] = [{"name": n, "items": its} for n, its in prep["setups"]]
        entry["supplies"] = prep["supplies"]
        if prep.get("strategyUrl"):
            entry["strategyUrl"] = prep["strategyUrl"]
    activities.append(entry)

# ---- Achievement Diaries ----
TIER_ORDER = ["EASY", "MEDIUM", "HARD", "ELITE"]
for region in sorted(DIARY):
    label = REGION_LABELS[region]
    page = DIARY_WIKI_PAGE.get(region, label.replace(" ", "_") + "_Diary")
    for tier in TIER_ORDER:
        skills, qs = DIARY[region][tier]
        reqs = [{"type": "SKILL_LEVEL", "value": k, "threshold": skills[k]} for k in sorted(skills)]
        reqs += [{"type": "QUEST_STARTED" if (region, tier, q) in DIARY_STARTED
                  else "QUEST_COMPLETE", "value": q} for q in qs]
        for req in reqs:
            if (region, tier, req["value"]) in DIARY_PART_WAY:
                req["hint"] = ("Has to be part-way done, not finished: "
                               + PART_WAY[(region, req["value"])] + ".")
        activities.append({
            # id must match what DiaryTracker writes into PlayerState
            "id": region + "_" + tier,
            "name": label + " " + tier.capitalize() + " Diary",
            "category": "DIARY",
            "description": "Achievement Diary tier",
            "reasonTemplate": "You meet the requirements for this diary tier",
            "wikiUrl": WIKI + page,
            "priority": 5,
            "requirements": reqs,
        })

# ---- Combat Achievements ----
# NOTE: nothing populates completed CA tiers in PlayerState yet, so these can
# be planned toward but never report as already done.
CA_TIERS = [
    ("EASY", 40, "Entry-level tasks; mostly low-level bosses and basic mechanics."),
    ("MEDIUM", 70, "Requires comfortable mid-level bossing."),
    ("HARD", 90, "Expects solid gear and prayer switching."),
    ("ELITE", 100, "High-end bossing, including raids."),
    ("MASTER", 110, "Endgame content with tight mechanical requirements."),
    ("GRANDMASTER", 120, "The hardest tasks in the game."),
]
for n, (tier, combat, desc) in enumerate(CA_TIERS):
    reqs = [{"type": "COMBAT_LEVEL", "value": "COMBAT_LEVEL", "threshold": combat}]
    if n:
        # A tier's rewards unlock only once the one before it is claimed.
        reqs.append({"type": "COMBAT_ACHIEVEMENT_TIER", "value": "CA_" + CA_TIERS[n - 1][0]})
    activities.append({
        # id matches what CombatAchievementTracker writes into PlayerState
        "id": "CA_" + tier,
        "name": "Combat Achievements: " + tier.capitalize() + " tier",
        "category": "COMBAT_ACHIEVEMENT",
        "description": desc,
        "reasonTemplate": "Your combat level suits this tier, and the one before it is done",
        "wikiUrl": WIKI + "Combat_Achievements/" + tier.capitalize(),
        "priority": 5,
        "requirements": reqs,
    })

# ---- Collection log goals ----
# Each carries the log's own item (logItems, first) and the forms of it that
# prove the slot when owned, and the name the game prints for it (logName):
# that is how the plugin knows a slot is filled. See data/CollectionLog.java.
from collection_data import PETS, MILESTONES, FIRST_FIVE
COLLECTION = [
    ("collectionlog_vorkath_head", "Vorkath's head", "Vorkath",
     [("QUEST_COMPLETE", "Dragon Slayer II", 0)]),
    ("collectionlog_zulrah_pet", "Pet snakeling (Zulrah)", "Zulrah",
     [("QUEST_COMPLETE", "Regicide", 0)]),
    ("collectionlog_abyssal_whip", "Abyssal whip", "Abyssal demons",
     [("SKILL_LEVEL", "SLAYER", 85)]),
    ("collectionlog_fire_cape", "Fire cape", "the Fight Caves",
     [("SKILL_LEVEL", "RANGED", 70)]),
    ("collectionlog_dragon_defender", "Dragon defender", "the Warriors' Guild",
     [("COMBINED_SKILL_LEVEL", "ATTACK,STRENGTH", 130)]),
]
# A collection log slot that is really a boss takes that boss's kit, so there
# is one copy of the answer. Resolved by Activity.preparationFrom at load.
COLLECTION_PREP = {'collectionlog_vorkath_head': 'pvm_vorkath',
 'collectionlog_zulrah_pet': 'pvm_zulrah',
 'collectionlog_fire_cape': 'minigame_fight_caves',
 'collectionlog_dragon_defender': 'unlock_warriors_guild'}

for cid, name, source, reqs in COLLECTION:
    out = []
    for t, v, thr in reqs:
        r = {"type": t, "value": v}
        if thr:
            r["threshold"] = thr
        out.append(r)
    entry = collections.OrderedDict()
    entry["id"] = cid
    entry["name"] = name
    entry["category"] = "COLLECTION_LOG"
    entry["description"] = "Collection log slot from " + source
    entry["reasonTemplate"] = "You can access this drop source now"
    entry["wikiUrl"] = wiki_url(name)
    if cid in COLLECTION_PREP:
        entry["preparationFrom"] = COLLECTION_PREP[cid]
        entry["logFrom"] = next(a["name"] for a in activities if a["id"] == COLLECTION_PREP[cid])
    entry["logItems"], entry["logName"] = FIRST_FIVE[cid]
    entry["priority"] = 3
    entry["requirements"] = out
    activities.append(entry)

# Every boss pet and the certain unlocks, from tools/collection_data.py. What
# each asks of the player is what its source asks, copied over further down
# once the sources have their recommended stats.
LOG_SOURCE = collections.OrderedDict()
# Sources that read better with "the" in front, and the two whose activity
# name is longer than the boss's.
LOG_THE = {"Fight Caves", "Dagannoth Kings", "Royal Titans", "Grotesque Guardians", "Chambers of Xeric",
           "Theatre of Blood", "Tombs of Amascut", "Fortis Colosseum", "Corporeal Beast", "Kalphite Queen",
           "Giant Mole", "King Black Dragon", "Chaos Elemental", "Alchemical Hydra",
           "Thermonuclear smoke devil", "Phantom Muspah", "Doom of Mokhaiotl", "Maggot King", "Mad Angel",
           "Shellbane gryphon", "Abyssal Sire", "Kraken"}
LOG_SHORT = {"pvm_araxxor": "Araxxor"}
_by_id = {a["id"]: a for a in activities}


def log_goal(cid, name, source_id, ids, log_name, description, page):
    entry = collections.OrderedDict()
    entry["id"] = cid
    entry["name"] = name
    entry["category"] = "COLLECTION_LOG"
    entry["description"] = description
    entry["reasonTemplate"] = "You can access this drop source now"
    entry["wikiUrl"] = wiki_url(page)
    entry["preparationFrom"] = source_id
    entry["logFrom"] = _by_id[source_id]["name"]
    entry["logItems"] = list(ids)
    entry["logName"] = log_name
    entry["priority"] = 3
    entry["requirements"] = []
    LOG_SOURCE[cid] = source_id
    activities.append(entry)


def from_the(source_id):
    name = LOG_SHORT.get(source_id, _by_id[source_id]["name"])
    if name.startswith("The "):
        return "the " + name[4:]
    return "the " + name if name in LOG_THE else name


for item, ids, source_id, rate, page in PETS:
    assert source_id in _by_id, source_id
    if item == "Pet Snakeling":
        # One of the first five: it keeps its name, which accounts have saved.
        zulrah = next(a for a in activities if a["id"] == "collectionlog_zulrah_pet")
        zulrah["description"] = "The pet from Zulrah, a collection log slot. " + rate
        zulrah["wikiUrl"] = wiki_url(page)
        continue
    boss = LOG_SHORT.get(source_id, _by_id[source_id]["name"])
    log_goal("collectionlog_pet_" + slug(item), item + " (" + boss + ")", source_id, ids, item,
             "The pet from " + from_the(source_id) + ", a collection log slot. " + rate, page)

for cid, name, source, source_id, ids, log_name, how in MILESTONES:
    assert source_id in _by_id, source_id
    log_goal(cid, name, source_id, ids, log_name, "Collection log slot from " + source + ". " + how, name)

# What the wiki recommends before going, and where other players can attack
# you. Both only decide what gets suggested; see Activity.getRecommended.
def soft(req):
    if req[0] == "ANY_OF":
        return {"type": "ANY_OF", "anyOf": [soft(option) for option in req[1]]}
    return {"type": req[0], "value": req[1], "threshold": req[2]}


known_ids = {a["id"] for a in activities}
# What a free player can do besides the free quests, which the wiki's infobox
# already marks. Everything else in the data is members only.
FREE_TO_PLAY = {"pvm_obor", "pvm_bryophyta", "minigame_last_man_standing"}
assert FREE_TO_PLAY <= known_ids, sorted(FREE_TO_PLAY - known_ids)
known_fights = {a["id"] for a in activities if a["category"] == "PVM"}
assert set(RECOMMENDED) <= known_ids, sorted(set(RECOMMENDED) - known_ids)
assert set(WILDERNESS) <= known_ids, sorted(set(WILDERNESS) - known_ids)
assert set(DESCRIPTIONS) <= known_ids, sorted(set(DESCRIPTIONS) - known_ids)
for a in activities:
    if a["id"] in DESCRIPTIONS:
        a["description"] = DESCRIPTIONS[a["id"]]
    if RECOMMENDED.get(a["id"]):
        a["recommended"] = [soft(r) for r in RECOMMENDED[a["id"]]]
    if a["id"] in WILDERNESS:
        a["wilderness"] = True
    if a["id"] in FREE_TO_PLAY:
        a["freeToPlay"] = True

# A pet or an unlock asks what its source asks: the same requirements, the same
# recommended stats, the same Wilderness and free-to-play marks.
_by_id = {a["id"]: a for a in activities}
for cid, source_id in LOG_SOURCE.items():
    goal, source = _by_id[cid], _by_id[source_id]
    goal["requirements"] = list(source.get("requirements", []))
    for key in ("recommended", "wilderness", "freeToPlay"):
        if key in source:
            goal[key] = source[key]

# Avernic treads (max) are the best boots for all three combat styles almost
# everywhere, and most top-end kits were written before they existed: 19 "best
# in slot" kits named no boots at all, and the raids' "best to worst" lists
# still opened with primordial or pegasian boots. Put them in once here rather
# than in sixty hand-written lists. Left alone: a kit that already names them,
# the Wilderness (where nobody risks them), and a kit whose boots are the
# fight's own answer - insulated boots, aranea boots, a Shayzien set.
TREADS = "Avernic treads (max)"
TREADS_PARTS = ("primordial", "pegasian", "eternal")
BOOTS_WORDS = ("boots", "treads", "sandals", "shoes", "greaves")
for a in activities:
    if a["id"] in WILDERNESS:
        continue
    for setup in a.get("setups", []):
        name = setup["name"].lower()
        # A switch is only what gets swapped in mid-fight, and nobody swaps boots.
        if ("best in slot" not in name and "best to worst" not in name) or "switch" in name:
            continue
        items = setup["items"]
        if any("avernic treads" in line.lower() for line in items):
            continue
        boots = [i for i, line in enumerate(items)
                 if any(word in line.lower() for word in BOOTS_WORDS)]
        if not boots:
            items.append(TREADS)
            continue
        line = items[boots[0]]
        prefix, _, rest = line.partition(":") if line.lower().startswith("boots:") else ("", "", line)
        if rest.strip().lower().startswith(TREADS_PARTS):
            items[boots[0]] = (prefix + ": " if prefix else "") + TREADS + ", " + rest.strip()

io.open('src/main/resources/com/nowwhat/activities.json', 'w', encoding='utf-8', newline='\n').write(
    json.dumps(activities, indent=2, ensure_ascii=False) + "\n")

# ---- items ----
# Every gameItemId below was read out of RuneLite's own ItemID class, not typed
# from memory. Drop estimates are rough wiki averages.
ITEMS = [
    ("TWISTED_BOW", "Twisted bow", 20997, "MONSTER_DROP", "Chambers of Xeric", 500,
     {"type": "SKILL_LEVEL", "value": "RANGED", "threshold": 75,
      "hint": "Raid-entry benchmark; CoX also wants 70s-80s melee stats and 78 Herblore for overloads."}),
    ("SCYTHE_OF_VITUR", "Scythe of vitur", 22325, "MONSTER_DROP", "Theatre of Blood", 300,
     {"type": "SKILL_LEVEL", "value": "ATTACK", "threshold": 80, "hint": "ToB expects high combat stats and strong gear."}),
    ("DRAGON_CLAWS", "Dragon claws", 13652, "MONSTER_DROP", "Chambers of Xeric", 150, None),
    ("KODAI_WAND", "Kodai wand", 21006, "MONSTER_DROP", "Chambers of Xeric", 300, None),
    ("ELDER_MAUL", "Elder maul", 21003, "MONSTER_DROP", "Chambers of Xeric", 300, None),
    ("ANCESTRAL_ROBE_TOP", "Ancestral robe top", 21021, "MONSTER_DROP", "Chambers of Xeric", 350, None),
    ("AVERNIC_DEFENDER", "Avernic defender hilt", 22322, "MONSTER_DROP", "Theatre of Blood", 60, None),
    ("TOXIC_BLOWPIPE", "Toxic blowpipe", 12926, "MONSTER_DROP", "Zulrah", 90,
     {"type": "QUEST_COMPLETE", "value": "Regicide"}),
    ("DRAGON_WARHAMMER", "Dragon warhammer", 13576, "MONSTER_DROP", "Lizardman shamans", 400, None),
    ("ARMADYL_CROSSBOW", "Armadyl crossbow", 11785, "MONSTER_DROP", "Commander Zilyana", 500, None),
    ("BANDOS_CHESTPLATE", "Bandos chestplate", 11832, "MONSTER_DROP", "General Graardor", 380, None),
    ("BANDOS_TASSETS", "Bandos tassets", 11834, "MONSTER_DROP", "General Graardor", 380, None),
    ("ARMADYL_GODSWORD", "Armadyl godsword hilt", 11802, "MONSTER_DROP", "Kree'arra", 500, None),
    ("SARADOMIN_GODSWORD", "Saradomin godsword hilt", 11806, "MONSTER_DROP", "Commander Zilyana", 500, None),
    ("PRIMORDIAL_BOOTS", "Primordial boots", 13239, "MONSTER_DROP", "Cerberus", 256,
     {"type": "SKILL_LEVEL", "value": "SLAYER", "threshold": 91}),
    ("DRAGON_HUNTER_LANCE", "Dragon hunter lance", 22978, "MONSTER_DROP", "Alchemical Hydra", 1000,
     {"type": "SKILL_LEVEL", "value": "SLAYER", "threshold": 95}),
    ("OCCULT_NECKLACE", "Occult necklace", 12002, "MONSTER_DROP", "Smoke devils", 350,
     {"type": "SKILL_LEVEL", "value": "SLAYER", "threshold": 93}),
    ("TRIDENT_OF_THE_SEAS", "Trident of the seas", 11907, "MONSTER_DROP", "Cave kraken", 512,
     {"type": "SKILL_LEVEL", "value": "SLAYER", "threshold": 87}),
    ("AMULET_OF_TORTURE", "Amulet of torture", 19553, "CRAFT", "String a zenyte and enchant it", None,
     {"type": "SKILL_LEVEL", "value": "CRAFTING", "threshold": 98}),
    ("ABYSSAL_WHIP", "Abyssal whip", 4151, "MONSTER_DROP", "Abyssal demons", 512,
     {"type": "SKILL_LEVEL", "value": "SLAYER", "threshold": 85}),
    ("DRAGON_BOOTS", "Dragon boots", 11840, "MONSTER_DROP", "Spiritual mages", 120,
     {"type": "SKILL_LEVEL", "value": "SLAYER", "threshold": 1}),
    ("FIRE_CAPE", "Fire cape", 6570, "MONSTER_DROP", "the Fight Caves", 1,
     {"type": "SKILL_LEVEL", "value": "RANGED", "threshold": 70}),
    ("DRAGON_DEFENDER", "Dragon defender", 12954, "MONSTER_DROP", "Cyclopes in the Warriors' Guild", 1, None),
    ("BARROWS_GLOVES", "Barrows gloves", 7462, "QUEST_REWARD", "Recipe for Disaster", None, None),
    ("DRAGON_SCIMITAR", "Dragon scimitar", 4587, "GE_BUY", "Cheap early melee upgrade", None,
     {"type": "QUEST_COMPLETE", "value": "Monkey Madness I"}),
    ("AMULET_OF_FURY", "Amulet of fury", 6585, "GE_BUY", "Standard all-round amulet", None, None),
    ("DRAGON_PICKAXE", "Dragon pickaxe", 11920, "MONSTER_DROP", "Venenatis, Callisto or Vet'ion", 400, None),
    ("BERSERKER_RING", "Berserker ring", 6737, "MONSTER_DROP", "Dagannoth Rex", 128, None),
    ("SEERS_RING", "Seers ring", 6731, "MONSTER_DROP", "Dagannoth Prime", 128, None),
    ("ARCHERS_RING", "Archers ring", 6733, "MONSTER_DROP", "Dagannoth Supreme", 128, None),
    ("GRACEFUL_HOOD", "Graceful hood", 11850, "SHOP",
     "Grace's shop in the Rogues' Den, Burthorpe, 35 marks of grace", None, None),
    ("RUNE_PLATEBODY", "Rune platebody", 1127, "GE_BUY", "Budget melee body", None, None),
    ("CADAVA_BERRIES", "Cadava berries", 753, "GE_BUY", None, None, None),
    ("JANGERBERRIES", "Jangerberries", 247, "GE_BUY", None, None, None),

    # ---- Second wave. Every id below was read with `./gradlew itemid`, which
    # prints RuneLite's own ItemID constants, rather than recalled - two ids
    # typed from memory in the first pass were wrong, and a wrong id shows the
    # player a picture of something else entirely.
    ("DRAGON_HUNTER_CROSSBOW", "Dragon hunter crossbow", 21012, "MONSTER_DROP", "Chambers of Xeric", 150, None),
    ("TWISTED_BUCKLER", "Twisted buckler", 21000, "MONSTER_DROP", "Chambers of Xeric", 250, None),
    ("DINHS_BULWARK", "Dinh's bulwark", 21015, "MONSTER_DROP", "Chambers of Xeric", 150, None),
    ("ANCESTRAL_ROBE_BOTTOM", "Ancestral robe bottom", 21024, "MONSTER_DROP", "Chambers of Xeric", 350, None),
    ("ANCESTRAL_HAT", "Ancestral hat", 21018, "MONSTER_DROP", "Chambers of Xeric", 350, None),
    ("DEXTEROUS_PRAYER_SCROLL", "Dexterous prayer scroll", 21034, "MONSTER_DROP", "Chambers of Xeric", 75, None),
    ("ARCANE_PRAYER_SCROLL", "Arcane prayer scroll", 21079, "MONSTER_DROP", "Chambers of Xeric", 75, None),
    ("GHRAZI_RAPIER", "Ghrazi rapier", 22324, "MONSTER_DROP", "Theatre of Blood", 120, None),
    ("SANGUINESTI_STAFF", "Sanguinesti staff", 22323, "MONSTER_DROP", "Theatre of Blood", 120, None),
    ("JUSTICIAR_FACEGUARD", "Justiciar faceguard", 22326, "MONSTER_DROP", "Theatre of Blood", 150, None),
    ("JUSTICIAR_CHESTGUARD", "Justiciar chestguard", 22327, "MONSTER_DROP", "Theatre of Blood", 150, None),
    ("JUSTICIAR_LEGGUARDS", "Justiciar legguards", 22328, "MONSTER_DROP", "Theatre of Blood", 150, None),
    ("OSMUMTENS_FANG", "Osmumten's fang", 26219, "MONSTER_DROP", "Tombs of Amascut", 60, None),
    ("LIGHTBEARER", "Lightbearer", 25975, "MONSTER_DROP", "Tombs of Amascut", 40, None),
    ("ELIDINIS_WARD", "Elidinis' ward", 25985, "MONSTER_DROP", "Tombs of Amascut", 150, None),
    ("MASORI_MASK", "Masori mask", 27226, "MONSTER_DROP", "Tombs of Amascut", 150, None),
    ("MASORI_BODY", "Masori body", 27229, "MONSTER_DROP", "Tombs of Amascut", 150, None),
    ("MASORI_CHAPS", "Masori chaps", 27232, "MONSTER_DROP", "Tombs of Amascut", 150, None),
    ("TUMEKENS_SHADOW", "Tumeken's shadow", 27275, "MONSTER_DROP", "Tombs of Amascut", 350, None),
    ("ARMADYL_HELMET", "Armadyl helmet", 11826, "MONSTER_DROP", "Kree'arra", 381, None),
    ("ARMADYL_CHESTPLATE", "Armadyl chestplate", 11828, "MONSTER_DROP", "Kree'arra", 381, None),
    ("ARMADYL_CHAINSKIRT", "Armadyl chainskirt", 11830, "MONSTER_DROP", "Kree'arra", 381, None),
    ("BANDOS_BOOTS", "Bandos boots", 11836, "MONSTER_DROP", "General Graardor", 381, None),
    ("BANDOS_GODSWORD", "Bandos godsword hilt", 11812, "MONSTER_DROP", "General Graardor", 508, None),
    ("SARADOMIN_SWORD", "Saradomin sword", 11838, "MONSTER_DROP", "Commander Zilyana", 381, None),
    ("ZAMORAKIAN_SPEAR", "Zamorakian spear", 11824, "MONSTER_DROP", "K'ril Tsutsaroth", 381, None),
    ("STAFF_OF_THE_DEAD", "Staff of the dead", 11791, "MONSTER_DROP", "K'ril Tsutsaroth", 508, None),
    ("ZAMORAK_GODSWORD", "Zamorak godsword hilt", 11816, "MONSTER_DROP", "K'ril Tsutsaroth", 508, None),
    ("TANZANITE_FANG", "Tanzanite fang", 12922, "MONSTER_DROP", "Zulrah", 90, {'type': 'QUEST_COMPLETE', 'value': 'Regicide'}),
    ("MAGIC_FANG", "Magic fang", 12932, "MONSTER_DROP", "Zulrah", 90, {'type': 'QUEST_COMPLETE', 'value': 'Regicide'}),
    ("SERPENTINE_VISAGE", "Serpentine visage", 12927, "MONSTER_DROP", "Zulrah", 90, {'type': 'QUEST_COMPLETE', 'value': 'Regicide'}),
    ("DRACONIC_VISAGE", "Draconic visage", 11286, "MONSTER_DROP", "Vorkath", 5000, {'type': 'QUEST_COMPLETE', 'value': 'Dragon Slayer II'}),
    ("DRAGONBONE_NECKLACE", "Dragonbone necklace", 22111, "MONSTER_DROP", "Vorkath", 1000, {'type': 'QUEST_COMPLETE', 'value': 'Dragon Slayer II'}),
    ("PRIMORDIAL_CRYSTAL", "Primordial crystal", 13231, "MONSTER_DROP", "Cerberus", 512, {'type': 'SKILL_LEVEL', 'value': 'SLAYER', 'threshold': 91}),
    ("PEGASIAN_CRYSTAL", "Pegasian crystal", 13229, "MONSTER_DROP", "Cerberus", 512, {'type': 'SKILL_LEVEL', 'value': 'SLAYER', 'threshold': 91}),
    ("ETERNAL_CRYSTAL", "Eternal crystal", 13227, "MONSTER_DROP", "Cerberus", 512, {'type': 'SKILL_LEVEL', 'value': 'SLAYER', 'threshold': 91}),
    ("ABYSSAL_DAGGER", "Abyssal dagger", 13265, "MONSTER_DROP", "the Abyssal Sire", 128, {'type': 'SKILL_LEVEL', 'value': 'SLAYER', 'threshold': 85}),
    ("HYDRAS_CLAW", "Hydra's claw", 22966, "MONSTER_DROP", "Alchemical Hydra", 1000, {'type': 'SKILL_LEVEL', 'value': 'SLAYER', 'threshold': 95}),
    ("HYDRA_LEATHER", "Hydra leather", 22983, "MONSTER_DROP", "Alchemical Hydra", 515, {'type': 'SKILL_LEVEL', 'value': 'SLAYER', 'threshold': 95}),
    ("KRAKEN_TENTACLE", "Kraken tentacle", 12004, "MONSTER_DROP", "the Kraken", 200, {'type': 'SKILL_LEVEL', 'value': 'SLAYER', 'threshold': 87}),
    ("BLACK_TOURMALINE_CORE", "Black tourmaline core", 21730, "MONSTER_DROP", "the Grotesque Guardians", 1000, {'type': 'SKILL_LEVEL', 'value': 'SLAYER', 'threshold': 75}),
    ("DHAROKS_GREATAXE", "Dharok's greataxe", 4718, "MONSTER_DROP", "Barrows chests", None, {'type': 'QUEST_COMPLETE', 'value': 'Priest in Peril'}),
    ("AHRIMS_STAFF", "Ahrim's staff", 4710, "MONSTER_DROP", "Barrows chests", None, {'type': 'QUEST_COMPLETE', 'value': 'Priest in Peril'}),
    ("KARILS_CROSSBOW", "Karil's crossbow", 4734, "MONSTER_DROP", "Barrows chests", None, {'type': 'QUEST_COMPLETE', 'value': 'Priest in Peril'}),
    ("GUTHANS_WARSPEAR", "Guthan's warspear", 4726, "MONSTER_DROP", "Barrows chests", None, {'type': 'QUEST_COMPLETE', 'value': 'Priest in Peril'}),
    ("VERACS_FLAIL", "Verac's flail", 4755, "MONSTER_DROP", "Barrows chests", None, {'type': 'QUEST_COMPLETE', 'value': 'Priest in Peril'}),
    ("TORAGS_HAMMERS", "Torag's hammers", 4747, "MONSTER_DROP", "Barrows chests", None, {'type': 'QUEST_COMPLETE', 'value': 'Priest in Peril'}),
    ("BLACK_MASK", "Black mask", 8921, "MONSTER_DROP", "Cave horrors on Mos Le'Harmless", 512, {'type': 'SKILL_LEVEL', 'value': 'SLAYER', 'threshold': 58}),
    ("DARK_BOW", "Dark bow", 11235, "MONSTER_DROP", "Dark beasts", 512, {'type': 'SKILL_LEVEL', 'value': 'SLAYER', 'threshold': 90}),
    ("GRANITE_MAUL", "Granite maul", 4153, "MONSTER_DROP", "Gargoyles", 750, {'type': 'SKILL_LEVEL', 'value': 'SLAYER', 'threshold': 75}),
    ("IMBUED_HEART", "Imbued heart", 20724, "MONSTER_DROP", "Any superior slayer monster", None, {'type': 'SKILL_LEVEL', 'value': 'SLAYER', 'threshold': 1}),
    ("DRAGON_AXE", "Dragon axe", 6739, "MONSTER_DROP", "Dagannoth Kings, or a Wintertodt supply crate", 128, {'type': 'SKILL_LEVEL', 'value': 'WOODCUTTING', 'threshold': 61}),
    ("DRAGON_HARPOON", "Dragon harpoon", 21028, "MONSTER_DROP", "Wyrms", None, {'type': 'SKILL_LEVEL', 'value': 'FISHING', 'threshold': 61}),
    ("HERB_SACK", "Herb sack", 13226, "SHOP",
     "Tithe Farm reward shop, 250 points (or 750 Slayer points from any Slayer master)", None,
     {"type": "SKILL_LEVEL", "value": "HERBLORE", "threshold": 58}),
    ("SEED_BOX", "Seed box", 13639, "SHOP", "Tithe Farm reward shop, 250 points", None, {'type': 'SKILL_LEVEL', 'value': 'FARMING', 'threshold': 34}),
    ("BOTTOMLESS_COMPOST_BUCKET", "Bottomless compost bucket", 22994, "SHOP", "Tithe Farm reward shop, 250 points", None, {'type': 'SKILL_LEVEL', 'value': 'FARMING', 'threshold': 34}),
    ("FISH_BARREL", "Fish barrel", 25582, "SHOP", "Tempoross reward pool", None, {'type': 'SKILL_LEVEL', 'value': 'FISHING', 'threshold': 35}),
    ("TACKLE_BOX", "Tackle box", 25580, "SHOP", "Tempoross reward pool", None, {'type': 'SKILL_LEVEL', 'value': 'FISHING', 'threshold': 35}),
    ("RUNE_POUCH", "Rune pouch", 12791, "SHOP",
     "Last Man Standing reward shop, 75 points for a rune pouch note, swapped for the pouch at "
     "any bank. The note also trades on the Grand Exchange. Slayer masters sell one for 750 "
     "points, and Mage Training Arena for far more effort.", None, None),
    ("AVAS_ASSEMBLER", "Ava's assembler", 22109, "QUEST_REWARD", "Dragon Slayer II", None, {'type': 'QUEST_COMPLETE', 'value': 'Dragon Slayer II'}),
    ("ARDOUGNE_CLOAK_4", "Ardougne cloak 4", 13124, "QUEST_REWARD", "Ardougne Elite Diary", None, None),
    ("INFERNAL_CAPE", "Infernal cape", 21295, "MONSTER_DROP", "the Inferno", 1, {'type': 'SKILL_LEVEL', 'value': 'RANGED', 'threshold': 85}),
    ("AMULET_OF_GLORY", "Amulet of glory", 1704, "GE_BUY", "Teleports and a solid all-round amulet", None, None),
    ("BERSERKER_NECKLACE", "Berserker necklace", 11128, "GE_BUY", "Obsidian melee, from the TzHaar", None, None),
    ("RUNE_CROSSBOW", "Rune crossbow", 9185, "GE_BUY", "The standard mid-game ranged weapon", None, None),
]

# A drop takes the kit of the thing that drops it: asking for a twisted bow is
# asking for the Chambers of Xeric, so that is the setup to show.
ITEM_PREP = {
    'DRAGON_HUNTER_CROSSBOW': 'pvm_chambers_of_xeric',
    'TWISTED_BUCKLER': 'pvm_chambers_of_xeric',
    'DINHS_BULWARK': 'pvm_chambers_of_xeric',
    'ANCESTRAL_ROBE_BOTTOM': 'pvm_chambers_of_xeric',
    'ANCESTRAL_HAT': 'pvm_chambers_of_xeric',
    'DEXTEROUS_PRAYER_SCROLL': 'pvm_chambers_of_xeric',
    'ARCANE_PRAYER_SCROLL': 'pvm_chambers_of_xeric',
    'GHRAZI_RAPIER': 'pvm_theatre_of_blood',
    'SANGUINESTI_STAFF': 'pvm_theatre_of_blood',
    'JUSTICIAR_FACEGUARD': 'pvm_theatre_of_blood',
    'JUSTICIAR_CHESTGUARD': 'pvm_theatre_of_blood',
    'JUSTICIAR_LEGGUARDS': 'pvm_theatre_of_blood',
    'OSMUMTENS_FANG': 'pvm_tombs_of_amascut',
    'LIGHTBEARER': 'pvm_tombs_of_amascut',
    'ELIDINIS_WARD': 'pvm_tombs_of_amascut',
    'MASORI_MASK': 'pvm_tombs_of_amascut',
    'MASORI_BODY': 'pvm_tombs_of_amascut',
    'MASORI_CHAPS': 'pvm_tombs_of_amascut',
    'TUMEKENS_SHADOW': 'pvm_tombs_of_amascut',
    'ARMADYL_HELMET': 'pvm_kreearra',
    'ARMADYL_CHESTPLATE': 'pvm_kreearra',
    'ARMADYL_CHAINSKIRT': 'pvm_kreearra',
    'BANDOS_BOOTS': 'pvm_general_graardor',
    'BANDOS_GODSWORD': 'pvm_general_graardor',
    'SARADOMIN_SWORD': 'pvm_commander_zilyana',
    'ZAMORAKIAN_SPEAR': 'pvm_kril_tsutsaroth',
    'STAFF_OF_THE_DEAD': 'pvm_kril_tsutsaroth',
    'ZAMORAK_GODSWORD': 'pvm_kril_tsutsaroth',
    'TANZANITE_FANG': 'pvm_zulrah',
    'MAGIC_FANG': 'pvm_zulrah',
    'SERPENTINE_VISAGE': 'pvm_zulrah',
    'DRACONIC_VISAGE': 'pvm_vorkath',
    'DRAGONBONE_NECKLACE': 'pvm_vorkath',
    'PRIMORDIAL_CRYSTAL': 'pvm_cerberus',
    'PEGASIAN_CRYSTAL': 'pvm_cerberus',
    'ETERNAL_CRYSTAL': 'pvm_cerberus',
    'ABYSSAL_DAGGER': 'pvm_abyssal_sire',
    'HYDRAS_CLAW': 'pvm_alchemical_hydra',
    'HYDRA_LEATHER': 'pvm_alchemical_hydra',
    'KRAKEN_TENTACLE': 'pvm_kraken',
    'BLACK_TOURMALINE_CORE': 'pvm_grotesque_guardians',
    'DHAROKS_GREATAXE': 'pvm_barrows',
    'AHRIMS_STAFF': 'pvm_barrows',
    'KARILS_CROSSBOW': 'pvm_barrows',
    'GUTHANS_WARSPEAR': 'pvm_barrows',
    'VERACS_FLAIL': 'pvm_barrows',
    'TORAGS_HAMMERS': 'pvm_barrows',
    'TWISTED_BOW': 'pvm_chambers_of_xeric',
 'SCYTHE_OF_VITUR': 'pvm_theatre_of_blood',
 'DRAGON_CLAWS': 'pvm_chambers_of_xeric',
 'KODAI_WAND': 'pvm_chambers_of_xeric',
 'ELDER_MAUL': 'pvm_chambers_of_xeric',
 'ANCESTRAL_ROBE_TOP': 'pvm_chambers_of_xeric',
 'AVERNIC_DEFENDER': 'pvm_theatre_of_blood',
 'TOXIC_BLOWPIPE': 'pvm_zulrah',
 'ARMADYL_CROSSBOW': 'pvm_commander_zilyana',
 'BANDOS_CHESTPLATE': 'pvm_general_graardor',
 'BANDOS_TASSETS': 'pvm_general_graardor',
 'ARMADYL_GODSWORD': 'pvm_kreearra',
 'SARADOMIN_GODSWORD': 'pvm_commander_zilyana',
 'PRIMORDIAL_BOOTS': 'pvm_cerberus',
 'DRAGON_HUNTER_LANCE': 'pvm_alchemical_hydra',
 'OCCULT_NECKLACE': 'pvm_thermonuclear_smoke_devil',
 'TRIDENT_OF_THE_SEAS': 'pvm_kraken',
 'FIRE_CAPE': 'minigame_fight_caves',
 'DRAGON_DEFENDER': 'unlock_warriors_guild'}

items = []
for iid, display, game_id, stype, detail, kc, req in ITEMS:
    entry = collections.OrderedDict()
    entry["id"] = iid
    if iid in ITEM_PREP:
        entry["preparationFrom"] = ITEM_PREP[iid]
    if iid in ITEM_CURRENCY:
        assert stype == "SHOP", iid + " has a currency but is not a SHOP"
        assert iid not in ITEM_PREP, iid + " need not say preparationFrom too"
        entry["currencyFrom"] = ITEM_CURRENCY[iid]
    entry["displayName"] = display
    entry["gameItemId"] = game_id
    entry["type"] = stype
    if detail:
        entry["detail"] = detail
    if kc:
        entry["estimatedKc"] = kc
    if req:
        entry["skillRequirement"] = req
    entry["wikiUrl"] = wiki_url(display)
    items.append(entry)

items.append({
    "id": "ZAMORAK_BREW", "displayName": "Zamorak brew (4)", "gameItemId": 2450, "type": "CRAFT",
    "detail": "Mix at a Herblore workbench",
    "skillRequirement": {"type": "SKILL_LEVEL", "value": "HERBLORE", "threshold": 78},
    "ingredients": [{"itemId": "CADAVA_BERRIES", "quantity": 1},
                    {"itemId": "JANGERBERRIES", "quantity": 1}],
    "wikiUrl": WIKI + "Zamorak_brew",
})


# Items made out of other items in this file. The ingredient ids are checked
# by ContentDatabaseTest, so a chain that no longer resolves fails the build
# rather than quietly becoming a dead end in the panel.
CRAFTED = [
    ("PEGASIAN_BOOTS", "Pegasian boots", 13237, "A pegasian crystal on a pair of ranger boots", {'type': 'SKILL_LEVEL', 'value': 'RUNECRAFT', 'threshold': 60}, [('PEGASIAN_CRYSTAL', 1)]),
    ("ETERNAL_BOOTS", "Eternal boots", 13235, "An eternal crystal on a pair of infinity boots", {'type': 'SKILL_LEVEL', 'value': 'RUNECRAFT', 'threshold': 60}, [('ETERNAL_CRYSTAL', 1)]),
    ("TOXIC_STAFF_OF_THE_DEAD", "Toxic staff of the dead", 12904, "A magic fang on a staff of the dead", None, [('MAGIC_FANG', 1), ('STAFF_OF_THE_DEAD', 1)]),
    ("SLAYER_HELMET", "Slayer helmet", 11864, "A black mask plus the four Slayer-shop pieces", {'type': 'SKILL_LEVEL', 'value': 'CRAFTING', 'threshold': 55}, [('BLACK_MASK', 1)]),
    ("ABYSSAL_BLUDGEON", "Abyssal bludgeon", 13263, "The three bludgeon pieces from the Abyssal Sire, combined", {'type': 'SKILL_LEVEL', 'value': 'SLAYER', 'threshold': 85}, []),
    ("NECKLACE_OF_ANGUISH", "Necklace of anguish", 19547, "String a zenyte and enchant it", {'type': 'SKILL_LEVEL', 'value': 'CRAFTING', 'threshold': 98}, []),
    ("TORMENTED_BRACELET", "Tormented bracelet", 19544, "Make a zenyte bracelet and enchant it", {'type': 'SKILL_LEVEL', 'value': 'CRAFTING', 'threshold': 98}, []),
    ("RING_OF_SUFFERING", "Ring of suffering", 19550, "Make a zenyte ring and enchant it", {'type': 'SKILL_LEVEL', 'value': 'CRAFTING', 'threshold': 98}, []),
    ("BRIMSTONE_RING", "Brimstone ring", 22975, "Hydra's eye, fang and heart, combined", {'type': 'SKILL_LEVEL', 'value': 'SLAYER', 'threshold': 95}, []),
    ("TRIDENT_OF_THE_SWAMP", "Trident of the swamp", 12899, "A magic fang on a trident of the seas", None, [('MAGIC_FANG', 1), ('TRIDENT_OF_THE_SEAS', 1)]),
]

for iid, display, game_id, detail, req, ingredients in CRAFTED:
    entry = collections.OrderedDict()
    entry["id"] = iid
    entry["displayName"] = display
    entry["gameItemId"] = game_id
    entry["type"] = "CRAFT"
    entry["detail"] = detail
    if req:
        entry["skillRequirement"] = req
    if ingredients:
        entry["ingredients"] = [{"itemId": i, "quantity": q}
                                for i, q in ingredients]
    entry["wikiUrl"] = wiki_url(display)
    items.append(entry)

# The six Barrows armour sets. 728 chests is the wiki's average for one full
# set of a given brother when all six are killed every trip.
BARROWS_SETS = [("AHRIMS", "Ahrim's", 12881), ("DHAROKS", "Dharok's", 12877),
                ("GUTHANS", "Guthan's", 12873), ("KARILS", "Karil's", 12883),
                ("TORAGS", "Torag's", 12879), ("VERACS", "Verac's", 12875)]
for key, brother, game_id in BARROWS_SETS:
    display = brother + " armour set"
    items.append(collections.OrderedDict([
        ("id", key + "_ARMOUR_SET"), ("preparationFrom", "pvm_barrows"),
        ("displayName", display), ("gameItemId", game_id), ("type", "MONSTER_DROP"),
        ("detail", "the Barrows chest, killing all six brothers every trip"),
        ("estimatedKc", 728), ("attemptUnit", "chests"),
        ("skillRequirement", {"type": "QUEST_COMPLETE", "value": "Priest in Peril"}),
        ("wikiUrl", wiki_url(display)),
    ]))

# The newer fights' uniques, so any of them can be picked as an item goal and
# planned back to the fight that drops it.
for iid, display, game_id, stype, detail, kc, req, prep, unit in UNIQUES:
    assert prep in known_fights, iid + " points at unknown fight " + prep
    entry = collections.OrderedDict()
    entry["id"] = iid
    entry["preparationFrom"] = prep
    entry["displayName"] = display
    entry["gameItemId"] = game_id
    entry["type"] = stype
    entry["detail"] = detail
    entry["estimatedKc"] = kc
    if unit and unit != "kills":
        entry["attemptUnit"] = unit
    if req:
        entry["skillRequirement"] = req
    entry["wikiUrl"] = wiki_url(display.replace(" (damaged)", ""))
    items.append(entry)

# Raid uniques, worked out from the reward chests' own pages rather than
# estimated. The hand-entered figures in ITEMS above matched no team size or
# points total: a twisted bow read as 500 raids where a 30,000-point raid gives
# about 1 in 868. Read 2026-11-29 from
#   https://oldschool.runescape.wiki/w/Ancient_chest     (Chambers of Xeric)
#   https://oldschool.runescape.wiki/w/Monumental_chest  (Theatre of Blood)
#   https://oldschool.runescape.wiki/w/Nex
# A number is only honest with its basis beside it, so each carries a note.
#
# Chambers of Xeric: 1% unique chance per 8,676 points, then the item by its
# weight out of 60 (the August 2026 weights). 30,000 points is the usual figure
# for a solo raid.
COX_POINTS = 30000
COX_WEIGHTS = {"TWISTED_BOW": 2, "KODAI_WAND": 2, "ELDER_MAUL": 2, "DRAGON_CLAWS": 3,
               "DINHS_BULWARK": 3, "ANCESTRAL_HAT": 4, "ANCESTRAL_ROBE_TOP": 4,
               "ANCESTRAL_ROBE_BOTTOM": 4, "DRAGON_HUNTER_CROSSBOW": 4, "TWISTED_BUCKLER": 4,
               "DEXTEROUS_PRAYER_SCROLL": 14, "ARCANE_PRAYER_SCROLL": 14}
COX_NOTE = ("Assumes 30,000 points a raid, a typical solo. The chance rises with the points "
            "you score, and in a team the drop goes to one player")
# Theatre of Blood: a deathless team has a 1 in 9.1 chance of one unique between
# them, then the item by its weight out of 19.
TOB_WEIGHTS = {"SCYTHE_OF_VITUR": 1, "GHRAZI_RAPIER": 2, "SANGUINESTI_STAFF": 2,
               "JUSTICIAR_FACEGUARD": 2, "JUSTICIAR_CHESTGUARD": 2, "JUSTICIAR_LEGGUARDS": 2,
               "AVERNIC_DEFENDER": 8}
TOB_NOTE = ("For the whole team in a raid with no deaths. One player receives it, so in a "
            "team of four expect about four times as many")
NEX_NOTE = ("For the whole team each kill. One player receives it, weighted by damage "
            "dealt, so your own wait is longer in a bigger team")
_by_item = {e["id"]: e for e in items}
for iid, weight in COX_WEIGHTS.items():
    entry = _by_item[iid]
    assert entry["detail"] == "Chambers of Xeric", iid
    entry["estimatedKc"] = int(round(1 / (COX_POINTS / 8676.0 / 100 * weight / 60.0)))
    entry["attemptUnit"] = "raids"
    entry["note"] = COX_NOTE
for iid, weight in TOB_WEIGHTS.items():
    entry = _by_item[iid]
    assert entry["detail"] == "Theatre of Blood", iid
    entry["estimatedKc"] = int(round(9.1 * 19 / weight))
    entry["attemptUnit"] = "raids"
    entry["note"] = TOB_NOTE
for entry in items:
    if entry.get("preparationFrom") == "pvm_nex" and entry["type"] == "MONSTER_DROP":
        entry["note"] = NEX_NOTE

# Earned rewards (skilling and minigame shops, diaries, quests) and the finished
# items made out of boss and Slayer components, with the corrections to entries
# above that came with them. reward_items.py holds the facts and their wiki
# sources; this only merges and checks them.
by_id = collections.OrderedDict((e["id"], e) for e in items)
for iid, changes in REWARD_MODIFY.items():
    assert iid in by_id, "MODIFY names no such item: " + iid
    old = by_id[iid]
    merged = collections.OrderedDict()
    for key in ITEM_KEY_ORDER:
        value = changes[key] if key in changes else old.get(key)
        if value is not None:
            merged[key] = value
    assert set(old) | set(changes) <= set(ITEM_KEY_ORDER), iid
    by_id[iid] = merged
for entry in REWARD_ENTRIES:
    assert entry["id"] not in by_id, "duplicate item id " + entry["id"]
    assert set(entry) <= set(ITEM_KEY_ORDER), entry["id"]
    by_id[entry["id"]] = collections.OrderedDict(
        (k, entry[k]) for k in ITEM_KEY_ORDER if k in entry)
items = list(by_id.values())

# A bought item said where to buy it and nothing else: "Grand Exchange - strings
# an amulet" leaves the player who would rather make a ball of wool, or who
# cannot afford the thing, exactly where they started. Each line below is the
# other way to get the item, from its own wiki page (or the page of the shop,
# bush or altar it names). The form "Grand Exchange; ..." is the one the plan
# already reads for an ironman, who gets the second half as their step.
GE_HOW = {
    "BALL_OF_WOOL": "or shear a sheep (the field north of Lumbridge) and spin the wool on a "
                    "spinning wheel",
    "DRAGON_SCIMITAR": "or buy one from Daga on Ape Atoll for 100,000 coins. "
                       "Needs Monkey Madness I to wield",
    "AMULET_OF_FURY": "or cast Lvl-6 Enchant (87 Magic) on an onyx amulet, which takes "
                      "90 Crafting to make",
    "RUNE_PLATEBODY": "or buy one from Oziach in Edgeville after Dragon Slayer I, or smith one "
                      "from 5 runite bars at 99 Smithing",
    "CADAVA_BERRIES": "or pick them from the cadava bushes south-east of Varrock, next to the mine",
    "JANGERBERRIES": "or grow them in a bush patch from jangerberry seeds at 48 Farming",
    "AMULET_OF_GLORY": "or cast Lvl-5 Enchant (68 Magic) on a dragonstone amulet, which takes "
                       "80 Crafting to make",
    "BERSERKER_NECKLACE": "or cast Lvl-6 Enchant (87 Magic) on an onyx necklace",
    "RUNE_CROSSBOW": "or fletch one at 69 Fletching from a yew stock, runite limbs and a crossbow "
                     "string. The crazy archaeologist also drops it",
    "BLOOD_RUNE": "or craft them at the Blood Altar with 77 Runecraft, after Sins of the Father",
    "WARRIOR_RING": "also dropped by Dagannoth Rex",
    "ANTI_DRAGON_SHIELD": "or free from Duke Horacio in Lumbridge Castle once Dragon Slayer I "
                          "is started",
    "IRON_BAR": "or smelt iron ore at a furnace with 15 Smithing. Half the ore is lost unless "
                "you wear a ring of forging",
    "BATTLESTAFF": "or buy them from Zaff in Varrock (after What Lies Below), Baba Yaga on "
                   "Lunar Isle or the Wizards' Guild magic store",
    "SUNFIRE_SPLINTERS": "also from the Fortis Colosseum, sunlight antelope and the Hueycoatl",
    "THREAD": "or a crafting shop, such as Dommik's Crafting Store in Al Kharid. "
              "It cannot be made",
    "ONYX": "or cut an uncut onyx at 67 Crafting. TzHaar-Hur-Lek in Mor Ul Rek sells one for "
            "300,000 Tokkul, and Zulrah and Skotizo drop it",
    "GOLD_BAR": "or smelt gold ore at a furnace with 40 Smithing",
    "COSMIC_RUNE": "or craft them at the Cosmic Altar in Zanaris with 27 Runecraft, after "
                   "Lost City",
    "DRAGON_SQ_SHIELD": "or join a shield left half (a very rare drop) and a shield right half "
                        "(750,000 coins in the Legends' Guild) at an anvil with 60 Smithing",
    "CROSSBOW_STRING": "or spin sinew or tree roots on a spinning wheel",
    "RUBY_NECKLACE": "or make one at a furnace from a gold bar and a ruby with a necklace mould, "
                     "at 40 Crafting",
    "WILLOW_LOGS": "or chop willow trees at 30 Woodcutting",
    "YEW_LOGS": "or chop yew trees at 60 Woodcutting",
    "REDWOOD_LOGS": "or chop redwoods in the Woodcutting Guild at 90 Woodcutting",
    "RANGER_BOOTS": "otherwise only from medium Treasure Trails",
    "HOLY_SANDALS": "otherwise only from medium Treasure Trails",
    "MONKEY_TAIL": "also dropped by demonic gorillas",
}
for iid, how in GE_HOW.items():
    assert by_id[iid]["type"] == "GE_BUY", iid
    by_id[iid]["detail"] = "Grand Exchange; " + how
# What a thing is for is not where to get it: "strings an amulet" under a plan
# for a ball of wool read as an instruction. No second source confirmed here.
by_id["SOUL_RUNE"]["detail"] = "Grand Exchange"


# What an ironman does instead of buying, as a source the plan can follow. The
# sentence above was all they got: "Eblis also sells one" under an ancient
# staff, with no word of Desert Treasure I, while a crafted item next to it had
# its quests, levels and parts planned in full. Seen in a live client on
# 2026-12-11. Every fact here is from the item's wiki page or the page of the
# shop or monster it names; drop rates are from the monster's own drop table.


def _sk(skill, level, hint=None):
    req = {"type": "SKILL_LEVEL", "value": skill, "threshold": level}
    if hint:
        req["hint"] = hint
    return req


def _quest(name, kind="QUEST_COMPLETE"):
    return {"type": kind, "value": name}


def _alt(kind, detail, req=None, also=None, **more):
    entry = {"type": kind, "detail": detail}
    if req:
        entry["skillRequirement"] = req
    if also:
        entry["alsoNeeds"] = also
    entry.update(more)
    return entry


def _pages(god):
    return _alt("GATHER", "The set only exists as a Grand Exchange bundle. Collect the four "
                          + god + " pages from Treasure Trails instead")


IRONMAN = {
    "DRAGON_SCIMITAR": _alt("SHOP", "Daga's Scimitar Smithy on Ape Atoll, 100,000 coins. "
                                    "Hold a greegree: the shops there only serve monkeys",
                            _quest("Monkey Madness I")),
    "RUNE_PLATEBODY": _alt("SHOP", "Oziach's Armour in Edgeville", _quest("Dragon Slayer I")),
    "ANCIENT_STAFF": _alt("SHOP", "Eblis, 80,000 coins. He sells it only once, so do not alch "
                                  "or drop it", _quest("Desert Treasure I")),
    "BATTLESTAFF": _alt("SHOP", "Zaff's Superior Staffs in Varrock, Baba Yaga on Lunar Isle or "
                                "the Wizards' Guild magic store"),
    "THREAD": _alt("SHOP", "A crafting shop, such as Dommik's Crafting Store in Al Kharid"),
    "FIRE_RUNE": _alt("SHOP", "Any rune shop, such as Aubury's Rune Shop in Varrock"),
    "DRAGON_METAL_SHARD": _alt("SHOP", "Myths' Guild Armoury, 1,800,000 coins",
                               _quest("Dragon Slayer II")),
    "ANTI_DRAGON_SHIELD": _alt("GATHER", "Free from Duke Horacio in Lumbridge Castle",
                               _quest("Dragon Slayer I", "QUEST_STARTED")),
    "WARRIOR_RING": _alt("MONSTER_DROP", "Dagannoth Rex", estimatedKc=128,
                         preparationFrom="pvm_dagannoth_kings"),
    "SPIRIT_SHIELD": _alt("MONSTER_DROP", "the Corporeal Beast", estimatedKc=64,
                          preparationFrom="pvm_corporeal_beast"),
    "MONKEY_TAIL": _alt("MONSTER_DROP", "Demonic gorillas", _quest("Monkey Madness II"),
                        estimatedKc=1500, preparationFrom="pvm_demonic_gorillas"),
    "ONYX": _alt("CRAFT", "Cut an uncut onyx with a chisel", _sk("CRAFTING", 67),
                 ingredients=[{"itemId": "UNCUT_ONYX", "quantity": 1}]),
    "UNCUT_ONYX": _alt("SHOP", "TzHaar-Hur-Lek's Ore and Gem Store in Mor Ul Rek, 300,000 "
                               "Tokkul, or 260,000 wearing Karamja gloves. Selling chaos runes "
                               "to the TzHaar rune shop is the usual way to raise it. Zulrah "
                               "and Skotizo also drop one, about 1 in 500 and 1 in 1,000"),
    "AMULET_OF_FURY": _alt("CRAFT", "Smelt an onyx and a gold bar in an amulet mould, string it, "
                                    "then cast Lvl-6 Enchant on it",
                           _sk("CRAFTING", 90, "to make the onyx amulet"),
                           [_sk("MAGIC", 87, "Lvl-6 Enchant: 20 earth, 20 fire and 1 cosmic rune")],
                           ingredients=[{"itemId": "ONYX", "quantity": 1},
                                        {"itemId": "GOLD_BAR", "quantity": 1},
                                        {"itemId": "BALL_OF_WOOL", "quantity": 1},
                                        {"itemId": "COSMIC_RUNE", "quantity": 1}]),
    "BERSERKER_NECKLACE": _alt("CRAFT", "Smelt an onyx and a gold bar in a necklace mould, then "
                                        "cast Lvl-6 Enchant on it",
                               _sk("CRAFTING", 82, "to make the onyx necklace"),
                               [_sk("MAGIC", 87,
                                    "Lvl-6 Enchant: 20 earth, 20 fire and 1 cosmic rune")],
                               ingredients=[{"itemId": "ONYX", "quantity": 1},
                                            {"itemId": "GOLD_BAR", "quantity": 1},
                                            {"itemId": "COSMIC_RUNE", "quantity": 1}]),
    "AMULET_OF_GLORY": _alt("CRAFT", "Smelt a dragonstone and a gold bar in an amulet mould, "
                                     "string it, then cast Lvl-5 Enchant on it",
                            _sk("CRAFTING", 80, "to make the dragonstone amulet"),
                            [_sk("MAGIC", 68,
                                 "Lvl-5 Enchant: 15 water, 15 earth and 1 cosmic rune")],
                            ingredients=[{"itemId": "DRAGONSTONE", "quantity": 1}, {"itemId": "GOLD_BAR", "quantity": 1}, {"itemId": "BALL_OF_WOOL", "quantity": 1}, {"itemId": "COSMIC_RUNE", "quantity": 1}]),
    "DRAGONSTONE": _alt("GATHER", "Cut an uncut dragonstone with a chisel. The crystal chest "
                                  "in Taverley gives an uncut one for each crystal key",
                        _sk("CRAFTING", 55)),
    "CADAVA_BERRIES": _alt("GATHER", "Pick them from the cadava bushes south-east of Varrock, "
                                     "next to the mine"),
    "JANGERBERRIES": _alt("GATHER", "Grow them in a bush patch from jangerberry seeds",
                          _sk("FARMING", 48)),
    # Two at a time at 5 in 128. The other way is 91 Smithing for the limbs.
    "RUNE_CROSSBOW": _alt("MONSTER_DROP", "the Crazy archaeologist", estimatedKc=26,
                          preparationFrom="pvm_crazy_archaeologist",
                          note="He drops two at a time, in the Wilderness. Kree'arra drops it "
                               "too, or fletch one at 69 Fletching from a yew stock, runite "
                               "limbs (91 Smithing) and a crossbow string."),
    "GODSWORD_BLADE": _alt("CRAFT", "Join godsword shards 1, 2 and 3 at an anvil with a hammer",
                           _sk("SMITHING", 80),
                           ingredients=[{"itemId": "GODSWORD_SHARD_1", "quantity": 1}, {"itemId": "GODSWORD_SHARD_2", "quantity": 1}, {"itemId": "GODSWORD_SHARD_3", "quantity": 1}]),
    "NIHIL_SHARD": _alt("GATHER", "Nex drops 80 to 95 at a time, about once in ten kills. The "
                                  "Zarosian monsters in her Ancient Prison drop a few each"),
    "BANDOSIAN_COMPONENTS": _alt("GATHER", "Break a Bandos chestplate (3 components) or Bandos "
                                           "tassets (2) at the Ancient Forge in Nex's Ancient "
                                           "Prison"),
    "CHROMIUM_INGOT": _alt("GATHER", "Dropped by the four Desert Treasure II bosses, from "
                                     "about 1 in 171 kills of the Whisperer to 1 in 363 of "
                                     "Vardorvis, or made by the Blast Furnace foreman from 40 "
                                     "noted adamantite ore, 40 noted runite ore and 170,000 "
                                     "coins (85 Smithing)"),
    # A shop, not the altar: sending someone through 77 Runecraft and a
    # grandmaster-length quest chain for the 20 runes an enchantment takes is
    # no plan. Both shops stock 250 of each.
    "BLOOD_RUNE": _alt("SHOP", "Magic Guild Store in the Wizards' Guild, Yanille; Baba Yaga on "
                               "Lunar Isle stocks them too. To make your own: the Blood Altar "
                               "at 77 Runecraft, after Sins of the Father",
                       _sk("MAGIC", 66, "to enter the Wizards' Guild")),
    "SOUL_RUNE": _alt("SHOP", "Magic Guild Store in the Wizards' Guild, Yanille; Baba Yaga on "
                              "Lunar Isle stocks them too. To make your own: the Soul Altar in "
                              "Arceuus at 90 Runecraft",
                      _sk("MAGIC", 66, "to enter the Wizards' Guild")),
    "COSMIC_RUNE": _alt("GATHER", "Craft them at the Cosmic Altar in Zanaris",
                        _sk("RUNECRAFT", 27), [_quest("Lost City")]),
    "MAGIC_LONGBOW_U": _alt("CRAFT", "Cut magic logs with a knife", _sk("FLETCHING", 85),
                            ingredients=[{"itemId": "MAGIC_LOGS", "quantity": 1}]),
    "MAGIC_STOCK": _alt("CRAFT", "Cut one from magic logs with a knife", _sk("FLETCHING", 78),
                        ingredients=[{"itemId": "MAGIC_LOGS", "quantity": 1}]),
    "MAGIC_LOGS": _alt("GATHER", "Chop magic trees", _sk("WOODCUTTING", 75)),
    "IRON_BAR": _alt("GATHER", "Smelt iron ore at a furnace. Half the ore is lost unless you "
                               "wear a ring of forging", _sk("SMITHING", 15)),
    "GOLD_BAR": _alt("GATHER", "Smelt gold ore at a furnace", _sk("SMITHING", 40)),
    "BALL_OF_WOOL": _alt("GATHER", "Shear a sheep (the field north of Lumbridge) and spin the "
                                   "wool on a spinning wheel"),
    "CROSSBOW_STRING": _alt("GATHER", "Spin sinew or tree roots on a spinning wheel"),
    "SUNFIRE_SPLINTERS": _alt("GATHER", "From the Fortis Colosseum, sunlight antelope and the "
                                        "Hueycoatl"),
    "DEMON_TEAR": _alt("GATHER", "Mainly dropped by the Doom of Mokhaiotl"),
    "RANGER_BOOTS": _alt("GATHER", "Only from medium Treasure Trails"),
    "HOLY_SANDALS": _alt("GATHER", "Only from medium Treasure Trails"),
    "TORSTOL_POTION_UNF": _alt("CRAFT", "Put a torstol in a vial of water",
                               _sk("HERBLORE", 78), ingredients=[{"itemId": "TORSTOL", "quantity": 1}]),
    "TORSTOL": _alt("GATHER", "Grow torstol seeds in a herb patch at 85 Farming and clean the "
                              "herbs at 75 Herblore. Nature implings, Zulrah and the Kalphite "
                              "Queen also give them"),
    "ELEMENTAL_SHIELD": _alt("GATHER", "Smith one from elemental metal at the workbench in the "
                                       "Elemental Workshop",
                             _quest("Elemental Workshop I"), [_sk("SMITHING", 20)]),
    "DRAGON_SQ_SHIELD": _alt("CRAFT", "Join the two halves at an anvil with a hammer",
                             _sk("SMITHING", 60), [_quest("Legends' Quest")],
                             ingredients=[{"itemId": "SHIELD_LEFT_HALF", "quantity": 1}, {"itemId": "SHIELD_RIGHT_HALF", "quantity": 1}]),
    "SHIELD_LEFT_HALF": _alt("MONSTER_DROP", "Skotizo", estimatedKc=100,
                             preparationFrom="pvm_skotizo",
                             note="Also 1 in 256 from the Elven Crystal Chest, and a very rare "
                                  "drop from many monsters."),
    "RUBY_NECKLACE": _alt("CRAFT", "Make one at a furnace from a gold bar and a ruby with a "
                                   "necklace mould", _sk("CRAFTING", 40),
                          ingredients=[{"itemId": "GOLD_BAR", "quantity": 1}, {"itemId": "RUBY", "quantity": 1}]),
    "RUBY": _alt("GATHER", "Cut an uncut ruby with a chisel. Uncut ones come from the gem "
                           "rocks in Shilo Village (40 Mining, after the quest), from mining "
                           "ore and from many drops", _sk("CRAFTING", 34)),
    "TOME_OF_WATER": _alt("MONSTER_DROP", "the Tempoross reward pool", estimatedKc=1600,
                          attemptUnit="reward permits",
                          preparationFrom="minigame_tempoross",
                          also=[_sk("FISHING", 35, "to fight Tempoross")]),
    "TOME_OF_FIRE": _alt("MONSTER_DROP", "the Wintertodt reward cart", estimatedKc=1000,
                         attemptUnit="reward cart rolls",
                         preparationFrom="minigame_wintertodt",
                         also=[_sk("FIREMAKING", 50, "to fight the Wintertodt")],
                         note="500 points earn 2 rolls, 1,000 earn 3."),
    "WILLOW_LOGS": _alt("GATHER", "Chop willow trees", _sk("WOODCUTTING", 30)),
    "YEW_LOGS": _alt("GATHER", "Chop yew trees", _sk("WOODCUTTING", 60)),
    "REDWOOD_LOGS": _alt("GATHER", "Chop redwoods in the Woodcutting Guild",
                         _sk("WOODCUTTING", 90)),
    "ENHANCED_QUETZAL_WHISTLE_BLUEPRINT": _alt(
        "GATHER", "From hunters' loot sacks. A torn copy is guaranteed after 100 rumours "
                  "without one"),
    "PERFECTED_QUETZAL_WHISTLE_BLUEPRINT": _alt(
        "GATHER", "From hunters' loot sacks. A torn copy is guaranteed after 250 rumours "
                  "without one"),
    "HOLY_BOOK_PAGE_SET": _pages("Saradomin"),
    "UNHOLY_BOOK_PAGE_SET": _pages("Zamorak"),
    "BOOK_OF_BALANCE_PAGE_SET": _pages("Guthix"),
    "BOOK_OF_LAW_PAGE_SET": _pages("Armadyl"),
    "BOOK_OF_WAR_PAGE_SET": _pages("Bandos"),
    "BOOK_OF_DARKNESS_PAGE_SET": _pages("Ancient"),
}
# The Mage Training Arena rewards already say how in their own detail.
for entry in items:
    detail = entry.get("detail") or ""
    if entry["type"] == "GE_BUY" and detail.startswith("Grand Exchange, or "):
        how = detail[len("Grand Exchange, or "):]
        IRONMAN[entry["id"]] = _alt("GATHER", how[0].upper() + how[1:])
for iid, alt in IRONMAN.items():
    assert by_id[iid]["type"] == "GE_BUY", iid
    by_id[iid]["ironman"] = alt
missing = [e["id"] for e in items if e["type"] == "GE_BUY" and "ironman" not in e]
assert not missing, "bought items with no ironman source: " + ", ".join(missing)

quest_names = {a["name"] for a in activities if a["category"] == "QUEST"}
diary_ids = {a["id"] for a in activities if a["category"] == "DIARY"}
VALID_SKILLS = {"ATTACK", "STRENGTH", "DEFENCE", "RANGED", "PRAYER", "MAGIC", "RUNECRAFT",
                "CONSTRUCTION", "HITPOINTS", "AGILITY", "HERBLORE", "THIEVING", "CRAFTING",
                "FLETCHING", "SLAYER", "HUNTER", "MINING", "SMITHING", "FISHING", "COOKING",
                "FIREMAKING", "WOODCUTTING", "FARMING", "SAILING"}


def check_requirement(iid, req):
    kind = req["type"]
    if kind == "ANY_OF":
        for child in req["anyOf"]:
            assert child["type"] != "ANY_OF", iid
            check_requirement(iid, child)
    elif kind == "SKILL_LEVEL":
        assert req["value"] in VALID_SKILLS and 1 <= req["threshold"] <= 99, iid
    elif kind == "COMBINED_SKILL_LEVEL":
        assert set(req["value"].split(",")) <= VALID_SKILLS, iid
    elif kind == "QUEST_COMPLETE":
        assert req["value"] in quest_names, iid + " names unknown quest " + req["value"]
    elif kind == "DIARY_COMPLETE":
        assert req["value"] in diary_ids, iid + " names unknown diary " + req["value"]
    elif kind == "QUEST_STARTED":
        assert req["value"] in quest_names, iid + " names unknown quest " + req["value"]
    else:
        assert kind in ("QUEST_POINTS", "COMBAT_LEVEL"), iid + " " + kind


for entry in items + [dict(e["ironman"], id=e["id"] + " (ironman)")
                      for e in items if "ironman" in e]:
    iid = entry["id"]
    assert entry["type"] in ("GE_BUY", "SHOP", "MONSTER_DROP", "CRAFT", "QUEST_REWARD",
                             "GATHER"), iid
    for also in entry.get("alsoNeeds", []):
        check_requirement(iid, also)
    for key in ("preparationFrom", "currencyFrom"):
        if key in entry:
            assert entry[key] in known_ids, iid + " " + key + " " + entry[key]
    if "currencyFrom" in entry:
        assert entry["type"] == "SHOP", iid
    for ingredient in entry.get("ingredients", []):
        assert ingredient["itemId"] in by_id, iid + " needs unknown " + ingredient["itemId"]
    if entry["type"] == "CRAFT":
        assert entry.get("ingredients"), iid + " is a craft with nothing to make it from"
    if "skillRequirement" in entry:
        check_requirement(iid, entry["skillRequirement"])

io.open('src/main/resources/com/nowwhat/item-sources.json', 'w', encoding='utf-8', newline='\n').write(
    json.dumps(items, indent=2, ensure_ascii=False) + "\n")

print("activities:", len(activities), " items:", len(items))
