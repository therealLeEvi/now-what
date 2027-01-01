# -*- coding: utf-8 -*-
"""Regenerates methods.json from wiki-checked rates.

Convention (see README): xpPerHour is the rate at the BOTTOM of the bracket,
not the level-99 ceiling. Wilderness methods carry risk=PVP.
"""
import io, json, collections

from combat_kit import KITS, METHOD_KIT

W = "https://oldschool.runescape.wiki/w/"
OUT = []


def m(skill, lo, hi, name, xp, notes=None, url=None, tick=False, pvp=False, quests=None,
      attention=None, activity=None, xp_each=None, consumes=None, alongside=False,
      plants=None):
    d = collections.OrderedDict()
    d["skill"] = skill
    d["minLevel"] = lo
    d["maxLevel"] = hi
    d["name"] = name
    d["xpPerHour"] = xp
    if notes:
        d["notes"] = notes
    d["wikiUrl"] = url or (W + skill.capitalize() + "_training")
    if quests:
        d["quests"] = quests
    if activity:
        # An activities.json id. The method takes that activity's gear and
        # supplies at load time rather than repeating them here.
        d["activity"] = activity
    if xp_each or consumes:
        # The xp of ONE action and what that action uses up, so the panel can
        # turn a level range into a shopping list. Both or neither: a count
        # needs the divisor, and a divisor with nothing to count is dead weight.
        assert xp_each and consumes, (name, xp_each, consumes)
        d["xpPerAction"] = xp_each
        d["consumes"] = [collections.OrderedDict(
            [("item", item)] + ([("each", each)] if each != 1 else []))
            for item, each in consumes]
    if tick:
        d["intensity"] = "TICK_MANIPULATION"
    if pvp:
        d["risk"] = "PVP"
    if plants:
        # What grows in each kind of patch, lowest level first. The panel names
        # the best one for the player's level instead of listing them all.
        d["plants"] = [collections.OrderedDict(
            [("kind", kind), ("item", item), ("level", level)]
            + ([("pay", pay)] if pay else []) + ([("where", where)] if where else []))
            for kind, where, grown in plants for item, level, pay in grown]
    if alongside:
        # Done alongside the real training, not as it. Between methods that tie
        # on rate (those with none), this one is listed after the others.
        d["alongside"] = True
    if attention:
        # AFK / ORDINARY / DEMANDING. Omitted means "not judged yet", which the
        # panel renders as no label at all - see TrainingMethod.Attention. Tick
        # manipulation methods are left out on purpose: they already say so.
        assert attention in ("AFK", "ORDINARY", "DEMANDING"), attention
        assert not tick, "a tick-manipulation method already carries its own label"
        d["attention"] = attention
    OUT.append(d)


# ---------------------------------------------------------------- AGILITY
A = W + "Agility_training"
HS = W + "Hallowed_Sepulchre"
m("AGILITY", 1, 20, "Gnome Stronghold / Draynor rooftop", 9000, None, A)
m("AGILITY", 20, 47, "Brimhaven Agility Arena", 30000,
  "Tickets buy Agility xp in bulk; the rate climbs toward 50k by level 40", A)
m("AGILITY", 30, 99, "Agility Pyramid", 25000,
  "Slower, but the only course that pays you while you run it", A)
m("AGILITY", 47, 62, "Wilderness Agility Course", 50000,
  "Needs 52 Agility to enter; a summer pie boosts you in from 47. Player killers camp the "
  "obstacles, so bring nothing you mind losing.",
  A, pvp=True)
m("AGILITY", 52, 62, "Hallowed Sepulchre (floor 1)", 45000,
  "Requires Sins of the Father; the safe answer to the same bracket as the Wilderness course", HS)
m("AGILITY", 60, 70, "Seers' Village rooftop", 50000, "Marks of Grace toward the graceful outfit", A)
m("AGILITY", 62, 72, "Hallowed Sepulchre (floor 2)", 56000, None, HS)
m("AGILITY", 70, 80, "Pollnivneach rooftop", 47000, "Marks of Grace toward the graceful outfit", A)
m("AGILITY", 72, 77, "Hallowed Sepulchre (floor 3)", 69000, None, HS)
m("AGILITY", 77, 87, "Hallowed Sepulchre (floor 4)", 80000, None, HS)
m("AGILITY", 75, 99, "Prifddinas rooftop", 60000, "Requires Song of the Elves", A)
m("AGILITY", 80, 90, "Rellekka rooftop", 50000, "Marks of Grace toward the graceful outfit", A)
m("AGILITY", 87, 99, "Hallowed Sepulchre (floor 5)", 98000,
  "Fastest Agility in the game and entirely safe", HS)
m("AGILITY", 90, 99, "Ardougne rooftop", 66000,
  "Best rooftop rate; the elite Ardougne diary adds more marks of grace", A)

# ---------------------------------------------------------------- THIEVING
T = W + "Thieving_training"
BJ = W + "Blackjack"
m("THIEVING", 1, 36, "Pickpocketing men, farmers and master farmers", 20000,
  "Quests skip most of this bracket outright", T)
m("THIEVING", 36, 45, "Stealing from Aldarin villa chests", 60000,
  "Bring lockpicks and stamina potions", T)
m("THIEVING", 45, 65, "Blackjacking bandits (Pollnivneach)", 99000,
  "Very click-intensive; the rate more than doubles by level 65", BJ)
m("THIEVING", 49, 65, "Stealing artefacts (Port Piscarilius)", 150000,
  "Far calmer than blackjacking; Kourend favour is no longer needed", T)
m("THIEVING", 55, 60, "Pickpocketing Knights of Ardougne", 86000,
  "Safe and low-setup. Over 55-99: ~200 dodgy necklaces, ~16k hitpoints healed, ~7.6M coins.",
  T)
m("THIEVING", 60, 65, "Pickpocketing Knights of Ardougne", 98000,
  None, T)
m("THIEVING", 65, 70, "Pickpocketing Knights of Ardougne", 109000,
  None, T)
m("THIEVING", 70, 75, "Pickpocketing Knights of Ardougne", 124000,
  None, T)
m("THIEVING", 75, 80, "Pickpocketing Knights of Ardougne", 141000,
  None, T)
m("THIEVING", 80, 85, "Pickpocketing Knights of Ardougne", 159000,
  None, T)
m("THIEVING", 85, 90, "Pickpocketing Knights of Ardougne", 182000,
  None, T)
m("THIEVING", 90, 95, "Pickpocketing Knights of Ardougne", 209000,
  None, T)
m("THIEVING", 95, 99, "Pickpocketing Knights of Ardougne", 240000,
  None, T)
m("THIEVING", 65, 99, "Blackjacking menaphite thugs", 230000,
  "Fastest safe method outside the Wilderness, at high click intensity", BJ)
m("THIEVING", 82, 99, "Pickpocketing vyres (Darkmeyer)", 120000,
  "Requires Sins of the Father; good profit alongside the xp", T)
m("THIEVING", 84, 99, "Rogues' Castle chests", 300000,
  "The fastest Thieving there is. Player killers camp the castle, and you lose what you carry.",
  T, pvp=True)
m("THIEVING", 91, 99, "Pyramid Plunder", 270000,
  "Nearly as fast as Rogues' Castle with no PvP exposure at all", W + "Pyramid_Plunder")

# ---------------------------------------------------------------- FARMING
F = W + "Farming_training"
# Farming is paced by real-world growth timers, not by hours at the keyboard,
# so every entry leaves xpPerHour null: a tree run is worth ~2.4M xp per hour
# of *actual clicking*, and printing that as an hourly rate would have the
# planner claim 99 Farming in an afternoon.
m("FARMING", 1, 15, "Quests and allotment runs", None,
  "Quests cover much of it; allotments fill the rest until oak trees open at 15.",
  F)
# Levels and gardener payments from the wiki's Tree patch/Seeds, Fruit tree
# patch/Seeds and Farming training pages, read 28 Dec 2026.
TREES = [
    ("tree", None, [
        ("Oak sapling", 15, "1 basket of tomatoes"),
        ("Willow sapling", 30, "1 basket of apples"),
        ("Maple sapling", 45, "1 basket of oranges"),
        ("Yew sapling", 60, "10 cactus spines"),
        ("Magic sapling", 75, "25 coconuts")]),
    ("fruit tree", None, [
        ("Apple sapling", 27, "9 sweetcorn"),
        ("Banana sapling", 33, "4 baskets of apples"),
        ("Orange sapling", 39, "3 baskets of strawberries"),
        ("Curry sapling", 42, "5 baskets of bananas"),
        ("Pineapple sapling", 51, "10 watermelons"),
        ("Papaya sapling", 57, "10 pineapples"),
        ("Palm sapling", 68, "15 papaya fruit"),
        ("Dragonfruit sapling", 81, "15 coconuts")]),
    ("hardwood tree", "Fossil Island (Bone Voyage), Locus Oasis or Anglers' Retreat", [
        ("Teak sapling", 35, "15 limpwurt roots"),
        ("Mahogany sapling", 55, "25 yanillian hops"),
        ("Camphor sapling", 66, "10 white berries"),
        ("Ironwood sapling", 80, "10 curry leaves"),
        ("Rosewood sapling", 92, "8 dragonfruit")]),
    ("calquat", "Tai Bwo Wannai, Kastori or The Summer Shore", [
        ("Calquat sapling", 72, "8 poison ivy berries")]),
    ("crystal tree", "Prifddinas (Song of the Elves)", [("Crystal sapling", 74, None)]),
    ("celastrus", "Farming Guild", [("Celastrus sapling", 85, "8 potato cacti")]),
    ("redwood", "Farming Guild", [("Redwood sapling", 90, "6 dragonfruit")]),
]
# One tree run, not three: regular, fruit and hardwood trees all grow while
# you are away and are planted on the same trip, so splitting them made the
# plan read as if fruit trees were something else to do.
m("FARMING", 15, 99, "Tree runs (regular, fruit and hardwood trees)", None,
  "The best Farming xp there is, a few minutes of clicking per run. The highest tree you "
  "can plant gives the most xp; one tier lower is often much cheaper.",
  W + "Farming_runs", activity="skilling_tree_runs", plants=TREES)
m("FARMING", 9, 99, "Herb runs", None,
  "Far less xp than a tree run, but among the best passive income in the game.",
  W + "Farming_runs", activity="skilling_herb_runs", alongside=True)

# ---------------------------------------------------------------- MAGIC
MG = W + "Magic_training"
m("MAGIC", 1, 21, "Enchanting jewellery / spells on crabs", 32000, None, MG)
m("MAGIC", 21, 55, "Low Level Alchemy", 60000,
  "Stationary and cheap; the standard way through the 20s and 30s", MG,
  xp_each=31, consumes=[("Nature rune", 1)])
m("MAGIC", 43, 55, "Superheat Item", 95000,
  "Gives Smithing xp at the same time, but you pay for the ore", MG)
m("MAGIC", 55, 99, "High Level Alchemy (passive)", 78000,
  "Done alongside another activity rather than as a session of its own", MG,
  xp_each=65, consumes=[("Nature rune", 1)])
m("MAGIC", 55, 80, "Tele-alching at Camelot", 144000,
  "Alch between teleports; profitable and needs no combat", MG)
m("MAGIC", 70, 94, "Ice Bursting maniacal monkeys", 310000,
  "Requires Monkey Madness II; use Ice Barrage from 94", MG)
m("MAGIC", 94, 99, "Ice Bursting maniacal monkeys", 400000, None, MG)
# The guide dropped zombie pirates for these in December 2026, and gives a rate
# for the barrage only.
m("MAGIC", 94, 99, "Ice Barraging bandits (Wilderness)", 300000,
  "Needs Desert Treasure I for the spell. On the lava bridge at the Bandit Camp. It pays for "
  "itself, but other players can attack you.",
  MG, pvp=True)
# 256k was with an Ardougne teleport woven in as a third spell.
m("MAGIC", 80, 99, "Stun-alching", 184000,
  "High alchemy and Stun in turn on something that cannot reach you. The armour is there to "
  "make Stun miss, so you can keep casting it.", MG)
m("MAGIC", 86, 99, "Plank Make", 90000,
  "Near-AFK and profitable; requires Dream Mentor. An earth staff covers the earth runes.", MG,
  xp_each=90, consumes=[("Astral rune", 2), ("Nature rune", 1)])

# ---------------------------------------------------------------- SMITHING
S = W + "Smithing_training"
BF = W + "Blast_Furnace"
m("SMITHING", 1, 40, "Smithing bronze through steel at an anvil", 14000,
  "Rate climbs steeply as better bars unlock", S)
m("SMITHING", 15, 99, "Giants' Foundry", 98000,
  "Requires Sleeping Giants; low cost and low attention", W + "Giants%27_Foundry")
m("SMITHING", 15, 99, "Blast Furnace (iron through rune bars)", 75000,
  "Slower than gold but turns a profit instead of costing", BF)
m("SMITHING", 20, 99, "Dart tips and nails", 13000,
  "Near-zero attention; usually breaks even", S)
m("SMITHING", 35, 99, "Steel cannonballs", 14000,
  "The AFK option — slow, but you can run it while doing something else", S,
  xp_each=25.6, consumes=[("Steel bar", 1)])
m("SMITHING", 40, 99, "Blast Furnace (gold bars, goldsmith gauntlets)", 380000,
  "By far the fastest Smithing; needs goldsmith gauntlets, ice gloves and Family Crest", BF,
  xp_each=56.2, consumes=[("Gold ore", 1)])

# ---------------------------------------------------------------- RANGED
R = W + "Ranged_training"
m("RANGED", 1, 45, "Dwarf multicannon on ogres or similar", 40000,
  "Needs Dwarf Cannon, a cannon and a supply of cannonballs; the fastest option before "
  "chinning unlocks", R)
m("RANGED", 1, 99, "Gemstone crab", 30000,
  "Needs Children of the Sun. Fully idle; far slower than chinning but costs nothing and "
  "needs no attention", R)
m("RANGED", 45, 55, "Chinning maniacal monkeys (grey chinchompas)", 290000,
  "Requires Monkey Madness II chapter II; chins are consumed, so this is expensive", R)
m("RANGED", 55, 65, "Chinning maniacal monkeys (red chinchompas)", 430000,
  "Expensive — budget for the chins before you start", R)
m("RANGED", 65, 99, "Chinning maniacal monkeys (black chinchompas)", 690000,
  "The fastest Ranged xp there is, priced accordingly. Near 1M/hr at 99 with Rigour and void.", R)
# The bow takes 80 Ranged; this said 70 until 28 Dec 2026.
m("RANGED", 80, 99, "Nightmare Zone (venator bow)", 140000,
  "Largely AFK, and a fraction of the cost of chinning", W + "Nightmare_Zone")
m("RANGED", 80, 99, "Venator bow at maniacal monkeys", 140000,
  "Cheaper alternative to chins at the same spot", R)

# ---------------------------------------------------------------- MINING
MI = W + "Mining_training"
m("MINING", 1, 15, "Copper and tin ore", 15000, None, MI)
m("MINING", 15, 60, "Iron ore (power mining)", 45000,
  "Drop the ore rather than banking it; Varrock armour helps", MI)
m("MINING", 60, 99, "Iron ore (Mining Guild)", 70000,
  "The rocks in the members' part come back twice as fast, so drop the ore and keep swinging", MI)
# The guide only gives a ceiling for lead, so there is no rate to put here.
m("MINING", 60, 99, "Lead rocks (power mining)", None,
  "Needs 47 Sailing, for The Onyx Crest. Buy superior mining gloves in the Mining Guild first: "
  "with them three rocks never run out. Up to 90-100k an hour with the best mining gear.", MI)
m("MINING", 30, 99, "Motherlode Mine", 35000,
  "Low attention, and pays in nuggets and Prospector pieces. About 52k at 90 with every upgrade.",
  W + "Motherlode_Mine")
# The guide's tables, a row per bracket, without tick manipulation bar granite.
for lo, hi, xp in [(40, 50, 40000), (50, 60, 46000), (60, 70, 52000), (70, 80, 58000),
                   (80, 90, 66000), (90, 99, 70000)]:
    m("MINING", lo, hi, "Gem rocks (Shilo Village)", xp,
      "Requires the medium Karamja diary; the gems are worth real money" if lo == 40 else None, MI)
for lo, hi, xp in [(45, 55, 87000), (55, 65, 95000), (65, 75, 103000), (75, 85, 109000),
                   (85, 95, 114000), (95, 99, 119000)]:
    m("MINING", lo, hi, "3-tick granite power-mining", xp,
      "Requires precise drop-and-reclick timing every game tick; very click intensive"
      if lo == 45 else None, MI, tick=True)
for lo, hi, xp in [(60, 70, 27000), (70, 80, 34000), (80, 90, 39000), (90, 99, 44000)]:
    m("MINING", lo, hi, "Calcified rocks (Cam Torum)", xp, None, W + "Calcified_rocks")
m("MINING", 41, 60, "Calcified rocks (Cam Torum)", 23500,
  "Needs Perilous Moons started, to reach Cam Torum. Gives blessed bone shards for Prayer "
  "instead of ore.", W + "Calcified_rocks")
m("MINING", 60, 99, "Crashed stars", 24900,
  "Very low effort; stardust charges the celestial ring", MI)
m("MINING", 70, 80, "Volcanic Mine", 68000,
  "Group minigame requiring Bone Voyage; teams of three to five do best", W + "Volcanic_Mine")
m("MINING", 80, 90, "Volcanic Mine", 72000, None, W + "Volcanic_Mine")
m("MINING", 90, 99, "Volcanic Mine", 79000, None, W + "Volcanic_Mine")
m("MINING", 75, 99, "Blast Mine", 65000,
  "Profitable solo minigame; needs dynamite, a chisel and a tinderbox", W + "Blast_Mine")
m("MINING", 92, 99, "Amethyst", 22000, "Slow but profitable and nearly AFK", MI)

# ---------------------------------------------------------------- CRAFTING
C = W + "Crafting_training"
m("CRAFTING", 1, 20, "Leather crafting (gloves through chaps)", 60000, None, C)
# One row per gem rather than "sapphire through diamond": that name is a class
# of item, so there was nothing to count, and one rate for the lot was the
# sapphire rate all the way to 54. The wiki's table assumes 2,780 gems an hour.
m("CRAFTING", 20, 27, "Cutting sapphires", 139000,
  "A jeweller's chisel adds another ~10% to every gem", C,
  xp_each=50, consumes=[("Uncut sapphire", 1)])
m("CRAFTING", 27, 34, "Cutting emeralds", 188000, None, C,
  xp_each=67.5, consumes=[("Uncut emerald", 1)])
m("CRAFTING", 34, 43, "Cutting rubies", 236000, None, C,
  xp_each=85, consumes=[("Uncut ruby", 1)])
m("CRAFTING", 43, 54, "Cutting diamonds", 299000, None, C,
  xp_each=107.5, consumes=[("Uncut diamond", 1)])
m("CRAFTING", 54, 63, "Crafting battlestaves", 245000,
  "Fast and close to break-even if you alch the staves", C)
m("CRAFTING", 61, 99, "Superglass Make", 108000,
  "Requires Lunar Diplomacy; profitable and calmer than d'hide", C)
# Likewise one row per hide. The single row quoted the green rate to 99 and
# could not say how much leather to buy. The wiki assumes 1,685 bodies an hour.
m("CRAFTING", 63, 71, "Green dragonhide bodies", 313000,
  "Fastest normal-pace Crafting; a costume needle removes the thread juggling", C,
  xp_each=186, consumes=[("Green dragon leather", 3)])
m("CRAFTING", 71, 77, "Blue dragonhide bodies", 354000, None, C,
  xp_each=210, consumes=[("Blue dragon leather", 3)])
m("CRAFTING", 77, 84, "Red dragonhide bodies", 394000, None, C,
  xp_each=234, consumes=[("Red dragon leather", 3)])
m("CRAFTING", 84, 99, "Black dragonhide bodies", 435000, None, C,
  xp_each=258, consumes=[("Black dragon leather", 3)])

# ---------------------------------------------------------------- WOODCUTTING
WC = W + "Woodcutting_training"
CAM = W + "Camphor_tree"
IRON = W + "Ironwood_tree"
ROSE = W + "Rosewood_tree"
m("WOODCUTTING", 1, 15, "Regular trees", 13000, None, WC, attention="ORDINARY")
m("WOODCUTTING", 15, 35, "Oak trees", 40000, None, WC, attention="ORDINARY")
m("WOODCUTTING", 35, 65, "Teak trees (regular pace)", 55000,
  "Solid through the mid game; falls off past 65 without tick manipulation", WC,
  attention="ORDINARY")
m("WOODCUTTING", 35, 41, "1.5-tick teaks (Fossil Island)", 93000,
  "Tick-perfect chopping, and the fastest Woodcutting there is. Reaches ~235k by 99.", WC, tick=True)
m("WOODCUTTING", 41, 50, "1.5-tick teaks (Fossil Island)", 115000,
  None, WC, tick=True)
m("WOODCUTTING", 50, 61, "1.5-tick teaks (Fossil Island)", 126000,
  None, WC, tick=True)
m("WOODCUTTING", 61, 71, "1.5-tick teaks (Fossil Island)", 173000,
  None, WC, tick=True)
m("WOODCUTTING", 71, 80, "1.5-tick teaks (Fossil Island)", 194000,
  None, WC, tick=True)
m("WOODCUTTING", 80, 90, "1.5-tick teaks (Fossil Island)", 208000,
  None, WC, tick=True)
m("WOODCUTTING", 90, 99, "1.5-tick teaks (Fossil Island)", 222000,
  None, WC, tick=True)
m("WOODCUTTING", 45, 65, "Maple trees", 48000, "The Kandarin medium diary improves this", WC,
  attention="ORDINARY")
m("WOODCUTTING", 62, 90, "Blisterwood tree", 69000,
  "No banking at all — the logs are consumed as you chop", WC, attention="AFK")
m("WOODCUTTING", 65, 99, "Sulliuscep (Fossil Island)", 80000,
  "Needs Bone Voyage, and you walk a six-spot cycle across the Tar Swamp", WC,
  attention="ORDINARY")
m("WOODCUTTING", 66, 90, "Camphor trees (The Great Conch)", 70000,
  "Needs 45 Sailing and Troubled Tortugans started; a plain tree, no cycle to walk", CAM,
  attention="ORDINARY")
m("WOODCUTTING", 90, 99, "Camphor trees (The Great Conch)", 82000, None, CAM)
m("WOODCUTTING", 77, 99, "Bloodwood trees", 130000,
  "Fastest without tick manipulation, but a two-tick cycle across three trees to reach it; needs The Blood Moon Rises",
  WC, attention="DEMANDING")
m("WOODCUTTING", 77, 99, "Engorged bloodwood tree", 70000,
  "The calm way to tap bloodwood: one tree, far less input, roughly half the rate", WC,
  attention="AFK")
m("WOODCUTTING", 80, 99, "Ironwood trees (Sunbleak Island)", 66000,
  "Needs 72 Sailing; a steady rate for very little input - each tree lasts four minutes", IRON,
  attention="AFK")
m("WOODCUTTING", 88, 99, "Redwood trees", 55000,
  "Slower than bloodwood but completely AFK-friendly", WC, attention="AFK")
m("WOODCUTTING", 92, 99, "Rosewood trees (Drumstick Isle)", 85000,
  "Needs 79 Sailing; drop the logs, there is no bank on the isle", ROSE, attention="ORDINARY")

# ---------------------------------------------------------------- FISHING
FI = W + "Fishing_training"
BAF = W + "Barbarian_Fishing"
m("FISHING", 1, 20, "Net fishing (shrimp and anchovies)", 10000, None, FI)
m("FISHING", 20, 47, "Fly fishing (trout and salmon)", 25000,
  "Rate climbs toward 50k by the top of the bracket", FI)
m("FISHING", 47, 99, "Drift net fishing (Fossil Island)", 53000,
  "Trains Hunter at the same time; requires Bone Voyage", W + "Drift_net_fishing")
m("FISHING", 58, 99, "Barbarian Fishing", 37000,
  "Passive Agility and Strength xp alongside the Fishing", BAF)
m("FISHING", 58, 99, "Barbarian Fishing (3-tick)", 68000,
  "Tick-perfect swapping between fishing and a second action", BAF, tick=True)
m("FISHING", 71, 99, "2-tick harpooning (swordfish and tuna)", 78000,
  "Fastest Fishing in the game with a crystal harpoon", FI, tick=True)
m("FISHING", 78, 99, "Leechfin fishing", 109000,
  "Requires The Blood Moon Rises; fastest normal-pace Fishing but very click heavy", FI)
m("FISHING", 82, 99, "Minnows", 40000, "Profitable, and needs the full angler's outfit", FI)
m("FISHING", 85, 99, "Dark crabs", 40000,
  "Taken for the profit, not the xp. You can be killed for the catch.",
  FI, pvp=True)

# ---------------------------------------------------------------- MELEE
ML = W + "Pay-to-play_melee_training"
for sk in ("ATTACK", "STRENGTH", "DEFENCE"):
    m(sk, 1, 30, "Low-level monsters (chickens, cows, Al Kharid warriors)", 12000,
      "Quests skip most of this bracket", ML)
    m(sk, 20, 99, "Sand or ammonite crabs", 30000,
      "Fully AFK — the default when you want to do something else at the same time", ML)
    m(sk, 30, 99, "Gemstone crab (Tlati Rainforest)", 50000,
      "Needs Children of the Sun. Infinite health and low accuracy, so no food is needed", ML)
    m(sk, 40, 99, "Slayer tasks", 35000,
      "Slower per hour, but it trains Slayer at the same time and pays for itself in drops", W + "Slayer")
    m(sk, 55, 75, "Sulphur naguas (Neypotzli)", 75000,
      "Requires 48 Slayer; restores prayer and the drops are worth keeping", ML)
    m(sk, 60, 99, "Nightmare Zone", 60000,
      "The most AFK method in the game — minutes between clicks", W + "Nightmare_Zone")
    m(sk, 75, 99, "Maniacal monkeys (Ape Atoll)", 200000,
      "Requires Monkey Madness II; prayer potion drops sustain Piety", ML)

# ---------------------------------------------------------------- HITPOINTS
m("HITPOINTS", 1, 99, "Comes naturally from any combat training", None,
  "Not trained directly — gained automatically from Attack/Strength/Defence/Ranged/Magic combat xp",
  W + "Hitpoints")

# ---------------------------------------------------------------- PRAYER
P = W + "Prayer_training"
GA = W + "Gilded_altar"
m("PRAYER", 1, 30, "Burying bones / Ectofuntus", 25000,
  "Quests cover most of this bracket faster than burying does", P)
m("PRAYER", 30, 99, "Gilded altar with dragon bones", 643000,
  "Needs 75 Construction and your own or a friend's altar; the standard safe method", GA,
  xp_each=252, consumes=[("Dragon bones", 1)])
m("PRAYER", 30, 99, "Libation bowl with blessed bone shards", 670000,
  "Slightly cheaper than a gilded altar, at the cost of preparing the shards first", P,
  xp_each=5, consumes=[("Blessed bone shards", 1)])
m("PRAYER", 30, 99, "Chaos Temple altar", 500000,
  "Half the bone cost, from a 50% save chance. Bring one inventory at a time and expect to die.",
  W + "Chaos_Temple", pvp=True)
m("PRAYER", 70, 99, "Gilded altar with superior dragon bones", 1340000,
  "The fastest Prayer in the game and the most expensive by a wide margin", GA,
  xp_each=525, consumes=[("Superior dragon bones", 1)])

# ---------------------------------------------------------------- COOKING
CO = W + "Cooking_training"
m("COOKING", 1, 40, "Cooking shrimp, trout and salmon", 30000, None, CO)
m("COOKING", 30, 99, "Karambwan at the Hosidius kitchen", 141000,
  "Requires Tai Bwo Wannai Trio; the kitchen's burn reduction does the work", CO)
m("COOKING", 30, 99, "1-tick karambwan", 464000,
  "Tick-perfect cooking; the fastest Cooking in the game, near 1M/hr by level 99", CO, tick=True)
m("COOKING", 40, 68, "Cooking lobsters", 120000, "Cheap, and profitable at most prices", CO)
m("COOKING", 68, 99, "Jugs of wine", 490000,
  "Fastest normal-pace Cooking, and wine never burns", CO,
  xp_each=200, consumes=[("Grapes", 1), ("Jug of water", 1)])
m("COOKING", 84, 99, "Cooking anglerfish", 305000,
  "Fast and turns a profit rather than costing one", CO)

# ---------------------------------------------------------------- FLETCHING
FL = W + "Fletching_training"
m("FLETCHING", 1, 20, "Arrow shafts and shortbows", 10000, None, FL)
m("FLETCHING", 1, 99, "Darts", 21000,
  "Zero-time training — fletch while doing something else entirely", FL)
m("FLETCHING", 20, 40, "Oak and willow longbows", 18000, "Roughly break-even", FL)
m("FLETCHING", 40, 99, "Battlestaves (celastrus bark)", 110000,
  "Faster than bows through this range, and one bark makes one staff", FL,
  xp_each=80, consumes=[("Celastrus bark", 1)])
m("FLETCHING", 70, 85, "Yew longbows (u)", 75000,
  "Cheaper than battlestaves and can turn a profit strung", FL,
  xp_each=75, consumes=[("Yew logs", 1)])
m("FLETCHING", 92, 99, "Redwood shields", 168000, "A late-game alternative to bows", FL,
  xp_each=216, consumes=[("Redwood logs", 2)])

# ---------------------------------------------------------------- FIREMAKING
FM = W + "Firemaking_training"
m("FIREMAKING", 1, 30, "Burning regular and oak logs", 45000, None, FM)
m("FIREMAKING", 30, 50, "Burning willow and maple logs", 107000,
  "Burn in a line next to a bank", FM)
m("FIREMAKING", 50, 99, "Wintertodt", 161000,
  "Pays in supply crates and pyromancer pieces and gives passive Woodcutting xp; ~320k by level 99",
  W + "Wintertodt", activity="minigame_wintertodt")
m("FIREMAKING", 75, 99, "Burning magic logs", 451000,
  "Much faster than Wintertodt, but you are buying every log", FM,
  xp_each=303.8, consumes=[("Magic logs", 1)])
m("FIREMAKING", 90, 99, "Burning redwood logs", 519000,
  "Fastest Firemaking in the game, and the most expensive", FM,
  xp_each=350, consumes=[("Redwood logs", 1)])

# ---------------------------------------------------------------- HERBLORE
H = W + "Herblore_training"
m("HERBLORE", 1, 12, "Attack potions", 62500,
  "Druidic Ritual unlocks the skill at level 3 and quests cover much of the way to 19", H,
  xp_each=25, consumes=[("Guam potion (unf)", 1), ("Eye of newt", 1)])
m("HERBLORE", 12, 30, "Strength potions", 125000, None, H,
  xp_each=50, consumes=[("Tarromin potion (unf)", 1), ("Limpwurt root", 1)])
m("HERBLORE", 30, 38, "Defence potions", 187000, None, H,
  xp_each=75, consumes=[("Ranarr potion (unf)", 1), ("White berries", 1)])
m("HERBLORE", 38, 63, "Prayer potions", 218000, "Profitable as well as fast", H,
  xp_each=87.5, consumes=[("Ranarr potion (unf)", 1), ("Snape grass", 1)])
m("HERBLORE", 60, 99, "Mastering Mixology", 105000,
  "Requires Children of the Sun; slower, but it pays in reward points rather than costing gp",
  W + "Mastering_Mixology")
m("HERBLORE", 63, 69, "Super restores", 356000, None, H,
  xp_each=142.5, consumes=[("Snapdragon potion (unf)", 1), ("Red spiders' eggs", 1)])
m("HERBLORE", 69, 99, "Antifire potions", 393000, None, H,
  xp_each=157.5, consumes=[("Lantadyme potion (unf)", 1), ("Dragon scale dust", 1)])
m("HERBLORE", 77, 99, "Stamina / extended antifire with tick manipulation", 535000,
  "Tick-perfect mixing; the fastest Herblore short of the very top potions", H, tick=True)
m("HERBLORE", 81, 99, "Saradomin brews", 450000, None, H,
  xp_each=180, consumes=[("Toadflax potion (unf)", 1), ("Crushed nest", 1)])
# 130 xp at 2,500 an hour: slower than plain antifires, so a choice and not the way to 99.
m("HERBLORE", 92, 99, "Super antifire potions", 325000, None, H,
  xp_each=130, consumes=[("Antifire potion(4)", 1), ("Crushed superior dragon bones", 1)])
# 20,155 gp of ingredients a potion against a brew's 5,810 on 2027-01-01.
m("HERBLORE", 98, 99, "Extended super antifire potions", 440000,
  "Needs far more money up front than brews, for no more xp an hour", H,
  xp_each=160, consumes=[("Super antifire potion(4)", 1), ("Lava scale shard", 4)])

# ---------------------------------------------------------------- SLAYER
m("SLAYER", 1, 99, "Tasks from your assigned Slayer master", None,
  "Not an hourly grind. Better masters (Nieve, Duradel) unlock better tasks and more points.",
  W + "Slayer")

# ---------------------------------------------------------------- RUNECRAFT
RC = W + "Runecraft_training"
m("RUNECRAFT", 1, 32, "Quests", None,
  "These cover 1-32 between them. What Lies Below adds 8,000 more at 35.",
  RC, quests=["Client of Kourend", "The Ascent of Arceuus", "Enter the Abyss",
              "Temple of the Eye", "The Eyes of Glouphrie", "The Slug Menace"])
m("RUNECRAFT", 1, 23, "Talisman tiaras", 36000,
  "The grind, if you would rather not quest — expensive and click-intensive", RC)
m("RUNECRAFT", 23, 25, "Lava runes", 43200,
  "No pouches yet — a binding necklace guarantees the combination", RC)
m("RUNECRAFT", 25, 50, "Lava runes", 51400,
  "With small and medium pouches", RC)
m("RUNECRAFT", 50, 75, "Lava runes", 62900,
  "With small, medium and large pouches", RC)
m("RUNECRAFT", 75, 85, "Lava runes", 77600,
  "With the giant pouch; a colossal pouch is worth about 2k/hr more here", RC)
m("RUNECRAFT", 85, 99, "Lava runes", 100800,
  "With a colossal pouch from Guardians of the Rift — the pouch matters more than the level", RC)
# Both of these climb with level, and one flat figure quoted from the bottom
# made them look half as good as they are to anyone past 75: 30k for Guardians
# at 88 Runecraft, where the wiki's table says 65k. Bracketed from the tables in
# the Runecraft training guide, read 2026-11-29. The guide's 85+ Guardians rate
# assumes a small coordinated team, which the note says.
GOTR = W + "Guardians_of_the_Rift"
m("RUNECRAFT", 27, 50, "Guardians of the Rift", 25000,
  "Needs Temple of the Eye. Passive Mining and Crafting xp, plus the Raiments of the Eye and "
  "the colossal pouch. The 85+ rate assumes a small coordinated team.",
  GOTR, activity="minigame_guardians_of_the_rift")
m("RUNECRAFT", 50, 75, "Guardians of the Rift", 40000, None, GOTR,
  activity="minigame_guardians_of_the_rift")
m("RUNECRAFT", 75, 85, "Guardians of the Rift", 50000, None, GOTR,
  activity="minigame_guardians_of_the_rift")
m("RUNECRAFT", 85, 99, "Guardians of the Rift", 65000, None, GOTR,
  activity="minigame_guardians_of_the_rift")
ZMI = W + "Ourania_Altar"
m("RUNECRAFT", 44, 50, "Ourania (ZMI) altar", 32000,
  "No quest requirements, profitable, and no combat risk; the rate climbs with each pouch",
  ZMI)
m("RUNECRAFT", 50, 70, "Ourania (ZMI) altar", 42000, None, ZMI)
m("RUNECRAFT", 70, 75, "Ourania (ZMI) altar", 45000, None, ZMI)
m("RUNECRAFT", 75, 85, "Ourania (ZMI) altar", 57000, None, ZMI)
m("RUNECRAFT", 85, 99, "Ourania (ZMI) altar", 72000, None, ZMI)
m("RUNECRAFT", 77, 99, "Blood runes (Arceuus)", 36000,
  "Best gp/hr in the skill, with passive Mining and Crafting xp", RC)
m("RUNECRAFT", 82, 99, "Double astral runes", 42000,
  "Requires Lunar Diplomacy; strong profit alongside the xp", RC)

# ---------------------------------------------------------------- HUNTER
HU = W + "Hunter_training"
CH = W + "Chinchompa_hunting"
RU = W + "Rumour"
m("HUNTER", 1, 15, "Bird snaring (crimson swifts / Feldip weasels)", 13000, None, HU)
m("HUNTER", 9, 44, "Bird house runs (Fossil Island)", 25000,
  "Needs Bone Voyage. Passive: a few minutes every 50. Run it alongside other training; "
  "scales with birdhouse tier.",
  W + "Bird_house_trapping")
m("HUNTER", 15, 21, "Butterfly netting (ruby harvests)", 20000, None, HU)
m("HUNTER", 21, 39, "Box trapping (red crabs)", 31000, "Two traps until level 40", HU)
m("HUNTER", 39, 43, "Box trapping (embertailed jerboas)", 50000, "Three traps from level 40", HU)
m("HUNTER", 43, 49, "Falconry (spotted kebbits)", 60000, None, HU)
m("HUNTER", 49, 73, "Deadfall trapping (razor-backed kebbits)", 130000,
  "Fastest safe method for most of the mid game and far faster than box trapping", HU)
m("HUNTER", 63, 99, "Carnivorous (red) chinchompas", 120000,
  "The safe alternative to black chins. Needs Eagles' Peak; faster once five traps unlock at 80.", CH)
m("HUNTER", 72, 91, "Hunter rumours — Expert tier (Hunters' Guild)", 160000,
  "Safe, varied, and pays in hunter loot sacks. Novice and Adept open at 46 and 57 but are slower.", RU)
m("HUNTER", 73, 99, "Black chinchompas", 145000,
  "You lose everything you carry on death. Rates climb past 200k once five traps unlock at 80.",
  CH, pvp=True)
m("HUNTER", 77, 99, "Box trapping (rainbow crabs)", 155000, "Five traps from level 80", HU)
m("HUNTER", 80, 99, "Herbiboar (Fossil Island)", 137000,
  "Also yields herbs; no traps or supplies needed", W + "Herbiboar")
m("HUNTER", 80, 99, "Carnivorous chinchompas with tick manipulation", 200000,
  "Tick-perfect trap resetting; roughly the same rate as black chinchompas without the Wilderness", CH, tick=True)
m("HUNTER", 91, 99, "Hunter rumours — Master tier (Hunters' Guild)", 195000,
  "Requires At First Light; the fastest safe method in the skill", RU)

# ---------------------------------------------------------------- CONSTRUCTION
CN = W + "Construction_training"
m("CONSTRUCTION", 1, 33, "Planks, crude chairs and oak repair benches", 120000, None, CN)
m("CONSTRUCTION", 33, 52, "Oak larders", 480000,
  "A butler from level 40 does the banking for you", CN,
  xp_each=480, consumes=[("Oak plank", 8)])
m("CONSTRUCTION", 52, 77, "Mahogany tables", 900000,
  "Needs a demon butler; among the most expensive training in the game", CN,
  xp_each=840, consumes=[("Mahogany plank", 6)])
m("CONSTRUCTION", 74, 99, "Oak dungeon doors", 550000,
  "The budget option — meaningfully cheaper than mahogany for a modest rate loss", CN,
  xp_each=600, consumes=[("Oak plank", 10)])
m("CONSTRUCTION", 77, 99, "Gnome benches (superior garden)", 1100000,
  "Fastest xp/hr of any skill in the game; needs a demon butler", CN)
# The cheaper, calmer route the guide lists for the whole skill, missing here
# until a review in November 2026. Rates are the bottom of the wiki's range for
# each contract tier without a plank sack (Construction training, "Levels 1-99:
# Mahogany Homes", read 2026-11-29).
MH = W + "Mahogany_Homes"
m("CONSTRUCTION", 1, 20, "Mahogany Homes (beginner contracts)", 35000,
  "Repair furniture in NPC houses for contracts. Far cheaper per xp than building in your "
  "own house, and you only need planks, steel bars, a hammer and a saw.", MH)
m("CONSTRUCTION", 20, 50, "Mahogany Homes (novice contracts)", 80000,
  "Oak planks; start from Amy in Falador", MH)
m("CONSTRUCTION", 50, 70, "Mahogany Homes (adept contracts)", 130000, "Teak planks", MH)
m("CONSTRUCTION", 70, 99, "Mahogany Homes (expert contracts)", 185000,
  "Mahogany planks; a plank sack lifts this to about 240k", MH)

# ---------------------------------------------------------------- SAILING
# From the wiki's Sailing training guide, read 2026-11-15. The guide marks
# itself as partly out of date and several of its rates as provisional, so
# these lean low: a trial is entered at its Swordfish rank, a courier route at
# the bottom of its estimate, and a shipwreck at the worst hook the table gives.
SA = W + "Sailing_training"
BT = W + "Barracuda_Trials"
CT = W + "Courier_tasks"
SS = W + "Shipwreck_salvaging"
m("SAILING", 1, 4, "Pandemonium (quest)", None,
  "Sailing cannot be trained before it: the quest teaches the skill and gives you a raft", SA,
  quests=["Pandemonium"])
m("SAILING", 4, 30, "Sea charting, with courier tasks on the way", 10000,
  "Chart every sea you can reach and carry cargo between the ports as you go. Prying Times "
  "at 12 and Current Affairs at 22 unlock more charting tasks. Always trim your sails.",
  W + "Sea_charting")
m("SAILING", 30, 45, "Sea charting and courier tasks", 10000,
  "The calmer way to 45. Crab Quest at 40 gives 10,000 xp, and charting alone carries you "
  "to about level 50.", W + "Sea_charting")
# Each trial twice: at the Swordfish rate while its ranks are being learned,
# then at the Marlin rate. One low figure for the whole bracket put a courier
# route ahead of the trials for a few levels at a time, and the plan hopped
# between the two - where the guide says plainly that trials are fastest.
m("SAILING", 30, 45, "Barracuda Trials: The Tempor Tantrum", 19000,
  "The fastest repeatable xp from 30. About 19k an hour at Swordfish rank; work up to "
  "Shark and Marlin.", BT, attention="DEMANDING")
m("SAILING", 45, 55, "Barracuda Trials: The Tempor Tantrum", 24000,
  "At Marlin rank, about 24k an hour", BT, attention="DEMANDING")
m("SAILING", 55, 62, "Barracuda Trials: The Jubbly Jive", 65000,
  "About 65k an hour at Swordfish rank; work up to Shark and Marlin", BT,
  attention="DEMANDING")
m("SAILING", 62, 72, "Barracuda Trials: The Jubbly Jive", 89000,
  "At Marlin rank, about 89k an hour", BT, attention="DEMANDING")
m("SAILING", 72, 76, "Barracuda Trials: The Gwenith Glide", 114000,
  "About 114k an hour at Swordfish rank; work up to Shark and Marlin", BT,
  attention="DEMANDING")
m("SAILING", 76, 99, "Barracuda Trials: The Gwenith Glide", 184000,
  "At Marlin rank, about 184k an hour; a crystal extractor and a rosewood hull push it "
  "past 200k", BT, attention="DEMANDING")
m("SAILING", 45, 62, "Courier tasks: Summer Shore route", 20000,
  "Needs Troubled Tortugans. About nine deliveries an hour of 2,000-2,500 xp each; bring "
  "20,000 coins to recover your boat.", CT, attention="ORDINARY")
m("SAILING", 62, 76, "Courier tasks: Rellekka route", 66000,
  "Rises to about 99k an hour once Etceteria opens at 65, depending on the tasks on offer",
  CT, attention="ORDINARY")
m("SAILING", 70, 99, "Courier tasks: Prifddinas route", 71000,
  "Needs Song of the Elves. Aldarin, Port Tyras and Deepfin Point to Prifddinas.",
  CT, attention="ORDINARY")
m("SAILING", 76, 99, "Courier tasks: Lunar Isle route", 130000,
  "Round trips to Lunar Isle, up to 160k an hour; five tasks at once from level 84",
  CT, attention="ORDINARY")
m("SAILING", 15, 35, "Shipwreck salvaging (small and fisherman's wrecks)", 2000,
  "Slow this early, but nearly hands-off. Fisherman's wrecks from 26 roughly double it.",
  SS, attention="AFK")
m("SAILING", 35, 53, "Shipwreck salvaging (barracuda wrecks)", 9500,
  "Much faster from 42 with a salvaging station; a second hook adds about a third",
  SS, attention="AFK")
m("SAILING", 53, 64, "Shipwreck salvaging (large wrecks)", 18000,
  "With one mithril hook; about 25k an hour with two", SS, attention="AFK")
m("SAILING", 64, 73, "Shipwreck salvaging (pirate wrecks)", 35000,
  "Two hooks and a crewmate on one of them", SS, attention="AFK")
m("SAILING", 73, 80, "Shipwreck salvaging (mercenary wrecks)", 55000,
  "Two adamant hooks; 65-70k an hour with rune", SS, attention="AFK")
m("SAILING", 80, 99, "Shipwreck salvaging (Fremennik and merchant wrecks)", 65000,
  "Two rune hooks; merchant wrecks from 87 reach 80-95k an hour with dragon hooks",
  SS, attention="AFK")

# ---------------------------------------------------------------- attention
# How much of the player's attention each method costs, for every skill that
# was not judged where it is written above (Woodcutting and Sailing were).
#
# A table rather than an argument on each row because the point is that it is
# COMPLETE: a skill with some methods labelled and some not reads as though the
# unlabelled ones were ordinary, which nobody decided. So every method that is
# not tick manipulation has to appear here or carry its own judgement, and the
# asserts below fail the run when one does not.
#
# AFK means minutes between inputs or none to speak of; DEMANDING means
# near-constant input to reach the stated rate; ORDINARY is everything else and
# prints no label. A method that is merely repetitive is ORDINARY.
AFK, ORD, DEM = "AFK", "ORDINARY", "DEMANDING"
ATTENTION = {
    "AGILITY": {
        "Gnome Stronghold / Draynor rooftop": ORD, "Brimhaven Agility Arena": ORD,
        "Agility Pyramid": ORD, "Wilderness Agility Course": ORD,
        "Hallowed Sepulchre (floor 1)": DEM, "Hallowed Sepulchre (floor 2)": DEM,
        "Hallowed Sepulchre (floor 3)": DEM, "Hallowed Sepulchre (floor 4)": DEM, "Hallowed Sepulchre (floor 5)": DEM,
        "Seers' Village rooftop": ORD, "Pollnivneach rooftop": ORD, "Prifddinas rooftop": ORD,
        "Rellekka rooftop": ORD, "Ardougne rooftop": ORD,
    },
    "THIEVING": {
        "Pickpocketing men, farmers and master farmers": ORD,
        "Stealing from Aldarin villa chests": ORD,
        "Blackjacking bandits (Pollnivneach)": DEM,
        "Stealing artefacts (Port Piscarilius)": ORD,
        "Pickpocketing Knights of Ardougne": ORD,
        "Blackjacking menaphite thugs": DEM,
        "Pickpocketing vyres (Darkmeyer)": ORD, "Rogues' Castle chests": ORD,
        "Pyramid Plunder": DEM,
    },
    "FARMING": {
        "Quests and allotment runs": ORD,
        "Tree runs (regular, fruit and hardwood trees)": ORD, "Herb runs": ORD,
    },
    "MAGIC": {
        "Enchanting jewellery / spells on crabs": ORD, "Low Level Alchemy": ORD,
        "Superheat Item": ORD, "High Level Alchemy (passive)": ORD,
        "Tele-alching at Camelot": ORD, "Ice Bursting maniacal monkeys": DEM,
        "Ice Barraging bandits (Wilderness)": DEM, "Stun-alching": DEM, "Plank Make": AFK,
    },
    "SMITHING": {
        "Smithing bronze through steel at an anvil": ORD, "Giants' Foundry": ORD,
        "Blast Furnace (iron through rune bars)": ORD, "Dart tips and nails": AFK,
        "Steel cannonballs": AFK, "Blast Furnace (gold bars, goldsmith gauntlets)": DEM,
    },
    "RANGED": {
        "Dwarf multicannon on ogres or similar": ORD, "Gemstone crab": AFK,
        "Chinning maniacal monkeys (grey chinchompas)": DEM,
        "Chinning maniacal monkeys (red chinchompas)": DEM,
        "Chinning maniacal monkeys (black chinchompas)": DEM,
        "Nightmare Zone (venator bow)": AFK, "Venator bow at maniacal monkeys": ORD,
    },
    "MINING": {
        "Copper and tin ore": ORD, "Iron ore (power mining)": ORD, "Motherlode Mine": AFK,
        "Iron ore (Mining Guild)": DEM, "Lead rocks (power mining)": DEM,
        "Gem rocks (Shilo Village)": ORD, "Calcified rocks (Cam Torum)": AFK,
        "Crashed stars": AFK, "Volcanic Mine": DEM, "Blast Mine": ORD, "Amethyst": AFK,
    },
    "CRAFTING": {
        "Leather crafting (gloves through chaps)": ORD, "Cutting sapphires": ORD,
        "Cutting emeralds": ORD, "Cutting rubies": ORD, "Cutting diamonds": ORD,
        "Crafting battlestaves": ORD, "Superglass Make": ORD,
        "Green dragonhide bodies": ORD, "Blue dragonhide bodies": ORD,
        "Red dragonhide bodies": ORD, "Black dragonhide bodies": ORD,
    },
    "FISHING": {
        "Net fishing (shrimp and anchovies)": ORD, "Fly fishing (trout and salmon)": ORD,
        "Drift net fishing (Fossil Island)": ORD, "Barbarian Fishing": ORD,
        "Leechfin fishing": DEM, "Minnows": ORD, "Dark crabs": AFK,
    },
    "ATTACK": {
        "Low-level monsters (chickens, cows, Al Kharid warriors)": ORD,
        "Sand or ammonite crabs": AFK, "Gemstone crab (Tlati Rainforest)": AFK,
        "Slayer tasks": ORD, "Sulphur naguas (Neypotzli)": ORD, "Nightmare Zone": AFK,
        "Maniacal monkeys (Ape Atoll)": ORD,
    },
    "HITPOINTS": {"Comes naturally from any combat training": ORD},
    "PRAYER": {
        "Burying bones / Ectofuntus": ORD, "Gilded altar with dragon bones": ORD,
        "Libation bowl with blessed bone shards": ORD, "Chaos Temple altar": ORD,
        "Gilded altar with superior dragon bones": ORD,
    },
    "COOKING": {
        "Cooking shrimp, trout and salmon": ORD, "Karambwan at the Hosidius kitchen": ORD,
        "Cooking lobsters": ORD, "Jugs of wine": ORD, "Cooking anglerfish": ORD,
    },
    "FLETCHING": {
        "Arrow shafts and shortbows": ORD, "Darts": ORD, "Oak and willow longbows": ORD,
        "Battlestaves (celastrus bark)": ORD, "Yew longbows (u)": ORD, "Redwood shields": ORD,
    },
    "FIREMAKING": {
        "Burning regular and oak logs": ORD, "Burning willow and maple logs": ORD,
        "Wintertodt": ORD, "Burning magic logs": ORD, "Burning redwood logs": ORD,
    },
    "HERBLORE": {
        "Attack potions": ORD, "Strength potions": ORD, "Defence potions": ORD, "Prayer potions": ORD,
        "Mastering Mixology": ORD, "Super restores": ORD, "Antifire potions": ORD,
        "Saradomin brews": ORD, "Super antifire potions": ORD,
        "Extended super antifire potions": ORD,
    },
    "SLAYER": {"Tasks from your assigned Slayer master": ORD},
    "RUNECRAFT": {
        "Quests": ORD, "Talisman tiaras": DEM, "Lava runes": DEM,
        "Guardians of the Rift": ORD, "Ourania (ZMI) altar": ORD,
        "Blood runes (Arceuus)": AFK, "Double astral runes": ORD,
    },
    "HUNTER": {
        "Bird snaring (crimson swifts / Feldip weasels)": ORD,
        "Bird house runs (Fossil Island)": AFK, "Butterfly netting (ruby harvests)": ORD,
        "Box trapping (red crabs)": ORD, "Box trapping (embertailed jerboas)": ORD,
        "Falconry (spotted kebbits)": ORD, "Deadfall trapping (razor-backed kebbits)": ORD,
        "Carnivorous (red) chinchompas": ORD,
        "Hunter rumours — Expert tier (Hunters' Guild)": ORD, "Black chinchompas": ORD,
        "Box trapping (rainbow crabs)": ORD, "Herbiboar (Fossil Island)": ORD,
        "Hunter rumours — Master tier (Hunters' Guild)": ORD,
    },
    "CONSTRUCTION": {
        "Planks, crude chairs and oak repair benches": ORD, "Oak larders": DEM,
        "Mahogany tables": DEM, "Oak dungeon doors": DEM,
        "Gnome benches (superior garden)": DEM,
        "Mahogany Homes (beginner contracts)": ORD, "Mahogany Homes (novice contracts)": ORD,
        "Mahogany Homes (adept contracts)": ORD, "Mahogany Homes (expert contracts)": ORD,
    },
    "SAILING": {
        "Pandemonium (quest)": ORD, "Sea charting, with courier tasks on the way": ORD,
        "Sea charting and courier tasks": ORD,
    },
}
ATTENTION["STRENGTH"] = ATTENTION["DEFENCE"] = ATTENTION["ATTACK"]

# ---------------------------------------------------------------- free to play
# What a free player can train on. The table above is the members' game: past
# level 30 or 40 nearly every row in a free skill was members only, so a free
# account's plan had nothing to offer. These are the wiki's free-to-play
# training guides, read 2026-11-29; a rate is the guide's own figure for the
# bottom of the range, and None where the guide gives none (the melee guide
# gives no hourly figures at all, and the Ranged one only from moss giants up).
F2P = "Free-to-play_"
_members_rows = len(OUT)
for sk in ("ATTACK", "STRENGTH", "DEFENCE"):
    FM_ = W + F2P + "melee_training"
    m(sk, 20, 40, "Barbarians or giant frogs", None,
      "Barbarian Village, or the giant frogs in Lumbridge Swamp. Wear your best armour.",
      FM_, attention="ORDINARY")
    m(sk, 40, 60, "Flesh Crawlers (Stronghold of Security)", None,
      "Second level of the Stronghold of Security, under Barbarian Village. They attack on "
      "sight whatever your level, so it is close to hands-off; bring food.", FM_, attention="AFK")
    m(sk, 60, 99, "Giant spiders (Stronghold of Security)", None,
      "Third level of the Stronghold of Security. Bring food.", FM_, attention="ORDINARY")
FR_ = W + F2P + "Ranged_training"
m("RANGED", 1, 20, "Chickens, cows and goblins", None,
  "Lowe's Archery Emporium in Varrock sells a shortbow and bronze arrows. The cows east of "
  "Lumbridge can be shot from behind the fence, where they cannot reach you. Use the Rapid "
  "style.", FR_, attention="ORDINARY")
m("RANGED", 20, 57, "Barbarians, then giant frogs", None,
  "Barbarian Village to 26, from a safe spot by its western exit, then the giant frogs in "
  "Lumbridge Swamp south of the castle.", FR_, attention="ORDINARY")
m("RANGED", 57, 99, "Moss giants (Varrock Sewers)", 35000,
  "From a safe spot; bring a slashing weapon or a knife for the web on the way. The wiki "
  "records 35-37k an hour at level 72.", FR_, attention="ORDINARY")
m("PRAYER", 30, 99, "Burying big bones", 43500,
  "Buy them on the Grand Exchange and bury them at a bank. Giant frogs and hill giants drop "
  "them if you would rather collect your own.", W + F2P + "Prayer_training",
  attention="ORDINARY", xp_each=15, consumes=[("Big bones", 1)])
# The guide's table of willow rates without tick manipulation: 20-28k at 30
# (adamant axe), 28-35k at 40 (rune axe), 34-45k at 60 and 45-56k at 80. The
# bottom of each, as everywhere in this block.
FW_ = W + F2P + "Woodcutting_training"
m("WOODCUTTING", 30, 40, "Willow trees", 20000,
  "South-west of Draynor Village bank, or at Port Sarim. The standard free-to-play tree all "
  "the way up; drop the logs.", FW_, attention="AFK")
m("WOODCUTTING", 40, 60, "Willow trees", 28000, None, FW_, attention="AFK")
m("WOODCUTTING", 60, 80, "Willow trees", 34000, None, FW_, attention="AFK")
m("WOODCUTTING", 80, 99, "Willow trees", 45000, None, FW_, attention="AFK")
m("FISHING", 47, 99, "Fly fishing (trout and salmon)", 30000, None, FI)
m("MINING", 45, 99, "Iron ore at Al Kharid Mine", 50000,
  "Stand between the three iron rocks and drop the ore. The scorpions there attack players "
  "at low combat levels.", W + F2P + "Mining_training", attention="ORDINARY")
FS_ = W + F2P + "Smithing_training"
m("SMITHING", 33, 48, "Platebodies at the Varrock anvil", 100000,
  "Buy bars and smith platebodies at the anvil south of Varrock west bank: iron from 33, "
  "steel from 48, mithril from 68 and adamant from 88. Costs money at every tier.",
  FS_, attention="ORDINARY")
m("SMITHING", 48, 68, "Platebodies at the Varrock anvil", 150000, None, FS_)
m("SMITHING", 68, 88, "Platebodies at the Varrock anvil", 200000, None, FS_)
m("SMITHING", 88, 99, "Platebodies at the Varrock anvil", 250000, None, FS_)
m("CRAFTING", 54, 99, "Cutting diamonds", 290000, None, C,
  xp_each=107.5, consumes=[("Uncut diamond", 1)])
FF_ = W + F2P + "Firemaking_training"
m("FIREMAKING", 50, 60, "Burning maple logs", 200000,
  "The wiki's figure for 1,485 logs an hour, which takes a clean line every time; expect "
  "less.", FF_, attention="ORDINARY", xp_each=135, consumes=[("Maple logs", 1)])
m("FIREMAKING", 60, 99, "Burning yew logs", 300000,
  "The wiki's figure for 1,485 logs an hour, which takes a clean line every time; expect "
  "less.", FF_, attention="ORDINARY", xp_each=202.5, consumes=[("Yew logs", 1)])
# 20,000 is the guide's figure for the fastest way to do it alone: a skull
# sceptre teleport to Barbarian Village, a Falador teleport to the bank and
# energy potions. It gives no figure for running both ways, so the time shown
# is the best case, and the note says so.
m("RUNECRAFT", 23, 99, "Body runes", 20000,
  "Carry essence from Edgeville bank to the Body Altar near Barbarian Village. Slow: the "
  "wiki's 20k an hour takes a skull sceptre teleport to Barbarian Village, a Falador "
  "teleport back to the bank and energy potions. Running both ways is slower than that.",
  W + F2P + "Runecraft_training", attention="ORDINARY")

# Shown to a free account only. To a member they are a slower or dearer way to
# do what the rows above already cover, and some of them quote a faster rate
# than the method a member is better sent to (burning yew logs against
# Wintertodt), so they would have taken over the members' plans.
for x in OUT[_members_rows:]:
    x["freeOnly"] = True

FREE = {
    "ATTACK": ["Low-level monsters (chickens, cows, Al Kharid warriors)", "Barbarians or giant frogs",
               "Flesh Crawlers (Stronghold of Security)", "Giant spiders (Stronghold of Security)"],
    "HITPOINTS": ["Comes naturally from any combat training"],
    "RANGED": ["Chickens, cows and goblins", "Barbarians, then giant frogs",
               "Moss giants (Varrock Sewers)"],
    "MAGIC": ["Enchanting jewellery / spells on crabs", "Low Level Alchemy", "Superheat Item",
              "High Level Alchemy (passive)"],
    "PRAYER": ["Burying bones / Ectofuntus", "Burying big bones"],
    "WOODCUTTING": ["Regular trees", "Oak trees", "Willow trees"],
    "FISHING": ["Net fishing (shrimp and anchovies)", "Fly fishing (trout and salmon)"],
    "MINING": ["Copper and tin ore", "Iron ore (power mining)", "Iron ore at Al Kharid Mine"],
    "SMITHING": ["Smithing bronze through steel at an anvil", "Platebodies at the Varrock anvil"],
    "COOKING": ["Cooking shrimp, trout and salmon", "Cooking lobsters", "Jugs of wine"],
    "FIREMAKING": ["Burning regular and oak logs", "Burning willow and maple logs",
                   "Burning maple logs", "Burning yew logs"],
    "CRAFTING": ["Leather crafting (gloves through chaps)", "Cutting sapphires", "Cutting emeralds",
                 "Cutting rubies", "Cutting diamonds"],
    "RUNECRAFT": ["Talisman tiaras", "Body runes"],
}
FREE["STRENGTH"] = FREE["DEFENCE"] = FREE["ATTACK"]
for skill, names in FREE.items():
    for name in names:
        rows = [x for x in OUT if x["skill"] == skill and x["name"] == name]
        assert rows, "free-to-play table names no method: %s / %s" % (skill, name)
        for x in rows:
            x["freeToPlay"] = True

# ---------------------------------------------------------------- how to start
# The first method of a skill named what to train on and stopped: "Copper and
# tin ore", with no word on where the rocks are or where a pickaxe comes from.
# That is all a player needs to be told once they have played for a month and
# exactly what a new one does not know. Each line below is from the wiki page
# for the shop, tutor, mine or guide it names, read 2026-11-29.
START = {
    ("AGILITY", "Gnome Stronghold / Draynor rooftop"):
        "The Gnome Stronghold course is south of the Grand Tree, north-west of East Ardougne, "
        "and has no requirements: walk in and start. The Draynor rooftop course also opens at "
        "level 1, by the rough wall north of Draynor's bank.",
    ("THIEVING", "Pickpocketing men, farmers and master farmers"):
        "Pickpocket the men and women around Lumbridge Castle to level 5, about 49 successes, "
        "then steal from the bakery stall in East Ardougne market. Quests skip most of this "
        "bracket outright.",
    ("MAGIC", "Enchanting jewellery / spells on crabs"):
        "Witch's Potion and Imp Catcher take you from 1 to 10 between them. Otherwise cast "
        "your strongest strike spell on the cows around Lumbridge, or on sand crabs.",
    ("SMITHING", "Smithing bronze through steel at an anvil"):
        "The Knight's Sword takes you from 1 to 29 on its own. Otherwise smelt bars at a "
        "furnace and hammer them at an anvil. Lumbridge has both north of the castle, but "
        "that anvil only makes bronze; the one south of Varrock west bank makes everything. "
        "Bring a hammer, sold at the Lumbridge General Store. The rate climbs steeply as "
        "better bars unlock.",
    ("MINING", "Copper and tin ore"):
        "The East Lumbridge Swamp mine is built for new players: follow the path south from "
        "the Lumbridge graveyard. The mining tutor there gives a bronze pickaxe free, and "
        "Bob's Brilliant Axes in Lumbridge sells one. Doric's Quest takes you from 1 to 10.",
    ("CRAFTING", "Leather crafting (gloves through chaps)"):
        "Needle and thread come from Dommik's Crafting Store in Al Kharid. Make leather "
        "gloves, then boots, cowls, vambraces, bodies and chaps as each unlocks.",
    ("WOODCUTTING", "Regular trees"):
        "Any ordinary tree will do: west of Lumbridge Castle or outside Draynor Manor. Bob's "
        "Brilliant Axes in Lumbridge sells a bronze axe, and the woodcutting tutor in "
        "Lumbridge gives one free.",
    ("FISHING", "Net fishing (shrimp and anchovies)"):
        "Net shrimps on the east shore of Lumbridge Swamp. The fishing tutor there gives a "
        "small fishing net free, and Gerrant's Fishy Business in Port Sarim sells one for 5 "
        "coins.",
    ("ATTACK", "Low-level monsters (chickens, cows, Al Kharid warriors)"):
        "Start on the chickens and cows north-east of Lumbridge, across the River Lum; "
        "chickens need no food at all. Quests skip most of this bracket.",
    ("PRAYER", "Burying bones / Ectofuntus"):
        "Bury every bone you pick up; the chicken coop and cow field north-east of Lumbridge "
        "are where most players start. The Restless Ghost takes you from 1 to 9, and quests "
        "cover most of this bracket faster than burying does.",
    ("COOKING", "Cooking shrimp, trout and salmon"):
        "Cook's Assistant gets you to level 4 and opens the range in Lumbridge Castle's "
        "kitchen, which burns less. Cook raw beef from the cow field or the shrimps you net; "
        "an axe and a tinderbox make a fire anywhere.",
    ("FLETCHING", "Arrow shafts and shortbows"):
        "Use a knife on ordinary logs to cut arrow shafts until level 5, then shortbows. The "
        "Lumbridge General Store sells a knife, and one lies behind Bob's Brilliant Axes.",
    ("FIREMAKING", "Burning regular and oak logs"):
        "Use a tinderbox on logs. The Lumbridge General Store sells a tinderbox and the "
        "woodcutting tutor in Lumbridge gives one free; cut the logs yourself or buy them.",
    ("SLAYER", "Tasks from your assigned Slayer master"):
        "Start with Turael in Burthorpe, in the house just south of the general store: he has "
        "no requirements and gives the easiest tasks. Not an hourly grind. Better masters "
        "(Nieve, Duradel) unlock better tasks and more points.",
    ("HUNTER", "Bird snaring (crimson swifts / Feldip weasels)"):
        "The Natural History Quiz in the basement of Varrock Museum (speak to Orlando Smith) "
        "gives 1,000 xp, enough for level 9 before you catch anything. Bird snares are sold "
        "at Aleck's Hunter Emporium in Yanille.",
    ("CONSTRUCTION", "Mahogany Homes (beginner contracts)"):
        "You need a house first: an estate agent sells one for 1,000 coins (there is one in "
        "Varrock and one in Falador), or do Daddy's Home, which gives the house and level 8. "
        "Then speak to Amy in Falador, just south of the park. You repair furniture in other "
        "people's houses, far cheaper per xp than building in your own; bring planks, a "
        "hammer, a saw and sometimes a steel bar.",
    ("CONSTRUCTION", "Planks, crude chairs and oak repair benches"):
        "You need a house first: 1,000 coins at an estate agent (Varrock, Falador), or the "
        "Daddy's Home quest, which also gives level 8.",
}
_low = "Low-level monsters (chickens, cows, Al Kharid warriors)"
START[("STRENGTH", _low)] = START[("DEFENCE", _low)] = START[("ATTACK", _low)]
for (skill, name), text in START.items():
    rows = [x for x in OUT if x["skill"] == skill and x["name"] == name]
    assert rows, "start text names no method: %s / %s" % (skill, name)
    lowest = min(rows, key=lambda x: x["minLevel"])
    lowest["notes"] = text

# ---------------------------------------------------------------- what a method needs
# A quest or level a method cannot be used without, as data. These were
# sentences in the notes ("Requires Sins of the Father"), which the planner
# cannot read: the fastest method headed its range whether or not the player
# could use it. Q is a quest that must be finished, S one that only has to be
# started (Perilous Moons for Cam Torum). A point part-way through a quest
# (Monkey Madness II's second chapter for chinning) is neither, and stays in
# its note.
def Q(quest):
    return collections.OrderedDict([("type", "QUEST_COMPLETE"), ("value", quest)])


def S(quest):
    return collections.OrderedDict([("type", "QUEST_STARTED"), ("value", quest)])


def L(skill, level):
    return collections.OrderedDict([("type", "SKILL_LEVEL"), ("value", skill), ("threshold", level)])


# method name, or the start of one -> what it needs, and its note with that taken out
NEEDS = [
    ("Hallowed Sepulchre", [Q("Sins of the Father")],
     {"Requires Sins of the Father; the safe answer to the same bracket as the Wilderness course":
      "The safe answer to the same bracket as the Wilderness course"}),
    ("Prifddinas rooftop", [Q("Song of the Elves")], {"Requires Song of the Elves": None}),
    ("Pickpocketing vyres", [Q("Sins of the Father")],
     {"Requires Sins of the Father; good profit alongside the xp": "Good profit alongside the xp"}),
    ("Ice Bursting maniacal monkeys", [Q("Monkey Madness II"), Q("Desert Treasure I")],
     {"Requires Monkey Madness II; use Ice Barrage from 94":
      "Use Ice Barrage from 94"}),
    ("Ice Barraging bandits (Wilderness)", [Q("Desert Treasure I")],
     {"Needs Desert Treasure I for the spell. On the lava bridge at the Bandit Camp. It pays for "
      "itself, but other players can attack you.":
      "On the lava bridge at the Bandit Camp. It pays for itself, but other players can attack "
      "you."}),
    ("Plank Make", [Q("Dream Mentor")],
     {"Near-AFK and profitable; requires Dream Mentor. An earth staff covers the earth runes.":
      "Near-AFK and profitable. An earth staff covers the earth runes."}),
    ("Giants' Foundry", [Q("Sleeping Giants")],
     {"Requires Sleeping Giants; low cost and low attention": "Low cost and low attention"}),
    ("Blast Furnace (gold bars", [Q("Family Crest")],
     {"By far the fastest Smithing; needs goldsmith gauntlets, ice gloves and Family Crest":
      "By far the fastest Smithing; wear the goldsmith gauntlets the quest gives, and ice gloves"}),
    ("Dwarf multicannon", [Q("Dwarf Cannon")],
     {"Needs Dwarf Cannon, a cannon and a supply of cannonballs; the fastest option before "
      "chinning unlocks":
      "Takes a cannon and a supply of cannonballs; the fastest option before chinning unlocks"}),
    ("Gemstone crab", [Q("Children of the Sun")],
     {"Needs Children of the Sun. Fully idle; far slower than chinning but costs nothing and "
      "needs no attention":
      "Fully idle; far slower than chinning but costs nothing and takes no attention",
      "Needs Children of the Sun. Infinite health and low accuracy, so no food is needed":
      "Infinite health and low accuracy, so no food is needed"}),
    ("Maniacal monkeys (Ape Atoll)", [Q("Monkey Madness II")],
     {"Requires Monkey Madness II; prayer potion drops sustain Piety":
      "Prayer potion drops sustain Piety"}),
    ("Superglass Make", [Q("Lunar Diplomacy")],
     {"Requires Lunar Diplomacy; profitable and calmer than d'hide":
      "Profitable and calmer than d'hide"}),
    ("Sulliuscep", [Q("Bone Voyage")],
     {"Needs Bone Voyage, and you walk a six-spot cycle across the Tar Swamp":
      "You walk a six-spot cycle across the Tar Swamp"}),
    ("Lead rocks", [L("SAILING", 47)],
     {"Needs 47 Sailing, for The Onyx Crest. Buy superior mining gloves in the Mining Guild first: "
      "with them three rocks never run out. Up to 90-100k an hour with the best mining gear.":
      "On The Onyx Crest. Buy superior mining gloves in the Mining Guild first: with them three "
      "rocks never run out. Up to 90-100k an hour with the best mining gear."}),
    ("Camphor trees", [L("SAILING", 45), S("Troubled Tortugans")],
     {"Needs 45 Sailing and Troubled Tortugans started; a plain tree, no cycle to walk":
      "A plain tree, no cycle to walk"}),
    ("Calcified rocks", [S("Perilous Moons")],
     {"Needs Perilous Moons started, to reach Cam Torum. Gives blessed bone shards for Prayer "
      "instead of ore.":
      "In Cam Torum. Gives blessed bone shards for Prayer instead of ore."}),
    ("Bloodwood trees", [Q("The Blood Moon Rises")],
     {"Fastest without tick manipulation, but a two-tick cycle across three trees to reach it; "
      "needs The Blood Moon Rises":
      "Fastest without tick manipulation, but a two-tick cycle across three trees to reach it"}),
    ("Ironwood trees", [L("SAILING", 72)],
     {"Needs 72 Sailing; a steady rate for very little input - each tree lasts four minutes":
      "A steady rate for very little input - each tree lasts four minutes"}),
    ("Rosewood trees", [L("SAILING", 79)],
     {"Needs 79 Sailing; drop the logs, there is no bank on the isle":
      "Drop the logs, there is no bank on the isle"}),
    ("Drift net fishing", [Q("Bone Voyage")],
     {"Trains Hunter at the same time; requires Bone Voyage": "Trains Hunter at the same time"}),
    ("Leechfin fishing", [Q("The Blood Moon Rises")],
     {"Requires The Blood Moon Rises; fastest normal-pace Fishing but very click heavy":
      "Fastest normal-pace Fishing but very click heavy"}),
    ("Sulphur naguas", [L("SLAYER", 48), S("Perilous Moons")],
     {"Requires 48 Slayer; restores prayer and the drops are worth keeping":
      "Restores prayer and the drops are worth keeping"}),
    ("Karambwan at the Hosidius kitchen", [Q("Tai Bwo Wannai Trio")],
     {"Requires Tai Bwo Wannai Trio; the kitchen's burn reduction does the work":
      "The kitchen's burn reduction does the work"}),
    ("1-tick karambwan", [Q("Tai Bwo Wannai Trio")], {}),
    ("Mastering Mixology", [Q("Children of the Sun")],
     {"Requires Children of the Sun; slower, but it pays in reward points rather than costing gp":
      "Slower, but it pays in reward points rather than costing gp"}),
    ("Guardians of the Rift", [Q("Temple of the Eye")],
     {"Needs Temple of the Eye. Passive Mining and Crafting xp, plus the Raiments of the Eye and "
      "the colossal pouch. The 85+ rate assumes a small coordinated team.":
      "Passive Mining and Crafting xp, plus the Raiments of the Eye and the colossal pouch. "
      "The 85+ rate assumes a small coordinated team."}),
    ("Super antifire potions", [Q("Dragon Slayer II")], {}),
    ("Extended super antifire potions", [Q("Dragon Slayer II")], {}),
    ("Double astral runes", [Q("Lunar Diplomacy")],
     {"Requires Lunar Diplomacy; strong profit alongside the xp": "Strong profit alongside the xp"}),
    ("Bird house runs", [Q("Bone Voyage")],
     {"Needs Bone Voyage. Passive: a few minutes every 50. Run it alongside other training; "
      "scales with birdhouse tier.":
      "Passive: a few minutes every 50. Run it alongside other training; scales with birdhouse "
      "tier."}),
    ("Carnivorous (red) chinchompas", [Q("Eagles' Peak")],
     {"The safe alternative to black chins. Needs Eagles' Peak; faster once five traps unlock at 80.":
      "The safe alternative to black chins; faster once five traps unlock at 80."}),
    ("Courier tasks: Summer Shore route", [Q("Troubled Tortugans")],
     {"Needs Troubled Tortugans. About nine deliveries an hour of 2,000-2,500 xp each; bring "
      "20,000 coins to recover your boat.":
      "About nine deliveries an hour of 2,000-2,500 xp each; bring 20,000 coins to recover "
      "your boat."}),
    ("Courier tasks: Prifddinas route", [Q("Song of the Elves")],
     {"Needs Song of the Elves. Aldarin, Port Tyras and Deepfin Point to Prifddinas.":
      "Aldarin, Port Tyras and Deepfin Point to Prifddinas."}),
]
for prefix, needed, notes in NEEDS:
    rows = [x for x in OUT if x["name"].startswith(prefix)]
    assert rows, "requirement table names no method: " + prefix
    fixed = set()
    for x in rows:
        x["requirements"] = needed
        old = x.get("notes")
        if old in notes:
            fixed.add(old)
            if notes[old]:
                x["notes"] = notes[old]
            else:
                del x["notes"]
        elif old:
            for req in needed:
                if req["type"] in ("QUEST_COMPLETE", "QUEST_STARTED"):
                    assert req["value"] not in old, "note still names its quest: %s / %s" % (
                        x["name"], old)
    assert fixed == set(notes), "note not found for %s: %s" % (prefix, set(notes) - fixed)
# Herblore cannot be trained at all before Druidic Ritual.
for x in OUT:
    if x["skill"] == "HERBLORE":
        x["requirements"] = [Q("Druidic Ritual")] + list(x.get("requirements", []))

# ---------------------------------------------------------------- gathering it yourself
# What a method uses up, for an account that cannot buy it. The shopping list
# told an ironman "you gather or make these yourself" and left it there. Each
# line is from the item's own wiki page.
def hide(colour):
    return "Take %s dragonhide to a tanner, or cast Tan Leather on it" % colour


GEM = ("Mine the gem rocks in Shilo Village (40 Mining, after Shilo Village); also found while "
       "mining ores and as a monster drop")
GATHER = {
    "Antifire potion(4)": "A lantadyme potion (unf) and dragon scale dust, at 69 Herblore, "
                          "decanted to four doses",
    "Crushed nest": "Use a pestle and mortar on an empty bird nest; nests come from "
                    "Woodcutting, bird houses and the Giant Mole",
    "Crushed superior dragon bones": "Use a pestle and mortar on superior dragon bones, from "
                                     "Vorkath or frost dragons",
    "Eye of newt": "Buy eye of newt packs at a herblore shop",
    "Guam potion (unf)": "A guam leaf in a vial of water, at 3 Herblore",
    "Lava scale shard": "Use a pestle and mortar on lava scales, from lava dragons or brutal "
                        "black dragons",
    "Super antifire potion(4)": "An antifire potion(4) and crushed superior dragon bones, at "
                                "92 Herblore",
    "Limpwurt root": "Grow them at 26 Farming; hill giants and hobgoblins drop them",
    "Tarromin potion (unf)": "A tarromin in a vial of water, at 12 Herblore",
    "Toadflax potion (unf)": "A toadflax in a vial of water, at 34 Herblore",
    "Astral rune": "Craft them at the Astral Altar on Lunar Isle with 40 Runecraft, after "
                   "Lunar Diplomacy",
    "Big bones": "Dropped by giants, ogres, trolls and cyclopes",
    "Black dragon leather": hide("black"),
    "Blue dragon leather": hide("blue"),
    "Green dragon leather": hide("green"),
    "Red dragon leather": hide("red"),
    "Celastrus bark": "Grow a celastrus tree in the Farming Guild at 85 Farming",
    "Dragon bones": "Dropped by most adult dragons",
    "Dragon scale dust": "Grind blue dragon scales, which lie on the ground by the blue "
                         "dragons in Taverley Dungeon",
    "Gold ore": "Mine gold rocks at 40 Mining",
    "Grapes": "Grow them at the Hosidius Vinery at 36 Farming; several bosses drop them noted",
    "Jug of water": "Fill jugs at a fountain or sink, or cast Humidify",
    "Lantadyme potion (unf)": "A lantadyme in a vial of water, at 69 Herblore",
    "Magic logs": "Chop magic trees at 75 Woodcutting",
    "Mahogany plank": "Take mahogany logs to a sawmill, 1,500 coins a plank",
    "Maple logs": "Chop maple trees at 45 Woodcutting",
    "Nature rune": "Craft them at the Nature Altar with 44 Runecraft, or buy them from a "
                   "magic shop",
    "Oak plank": "Take oak logs to a sawmill",
    "Ranarr potion (unf)": "A ranarr weed in a vial of water, at 30 Herblore",
    "Red spiders' eggs": "Pick them up in the Varrock Sewers, Forthos Dungeon or the "
                         "Edgeville Dungeon",
    "Redwood logs": "Chop redwoods in the Woodcutting Guild at 90 Woodcutting",
    "Snapdragon potion (unf)": "A snapdragon in a vial of water, at 63 Herblore",
    "Snape grass": "Grow it from snape grass seeds at 61 Farming",
    "Steel bar": "Smelt 1 iron ore and 2 coal at a furnace, at 30 Smithing",
    "Superior dragon bones": "Dropped by Vorkath every kill, and sometimes by frost dragons",
    "Uncut diamond": GEM,
    "Uncut emerald": GEM,
    "Uncut ruby": GEM,
    "Uncut sapphire": GEM,
    "White berries": "Grow them in a bush patch at 59 Farming",
    "Yew logs": "Chop yew trees at 60 Woodcutting",
}
# Made at the altar from bones the player already has; the plan says so itself.
NOT_GATHERED = {"Blessed bone shards"}
_gathered = set()
for x in OUT:
    for used in x.get("consumes", []):
        if used["item"] in NOT_GATHERED:
            continue
        assert used["item"] in GATHER, "no way to gather " + used["item"]
        used["gather"] = GATHER[used["item"]]
        _gathered.add(used["item"])
assert _gathered == set(GATHER), set(GATHER) - _gathered

_used = set()
_judged = set((x["skill"], x["name"]) for x in OUT if x.get("attention"))
for x in OUT:
    key = (x["skill"], x["name"])
    if x.get("intensity") or key in _judged:
        # Tick manipulation says so itself; a method judged on one bracket
        # shares it with the rest when the database loads.
        continue
    verdict = ATTENTION.get(x["skill"], {}).get(x["name"])
    assert verdict, "no attention judgement for %s / %s" % key
    x["attention"] = verdict
    _used.add(key)
for skill, names in ATTENTION.items():
    for name in names:
        assert (skill, name) in _used, "attention table names no method: %s / %s" % (skill, name)

# ---------------------------------------------------------------- what to wear
# See combat_kit.py. The kit is named on every bracket, because which pieces
# are shown depends on the player and not on the bracket.
_kitted = set()
for x in OUT:
    if x["name"] in METHOD_KIT:
        kit, supplies = METHOD_KIT[x["name"]]
        x["kit"] = kit
        if supplies:
            x["supplies"] = supplies
        _kitted.add(x["name"])
assert _kitted == set(METHOD_KIT), set(METHOD_KIT) - _kitted
_bare = [x["name"] for x in OUT if x["skill"] in ("ATTACK", "STRENGTH", "DEFENCE", "RANGED", "SLAYER")
         and "kit" not in x]
assert not _bare, "combat methods with nothing to wear: %s" % _bare
io.open('src/main/resources/com/nowwhat/kits.json', 'w', encoding='utf-8', newline='\n').write(
    json.dumps(collections.OrderedDict(
        (name, [collections.OrderedDict([("slot", slot), ("pieces", rows)])
                for slot, rows in kit.items()]) for name, kit in KITS.items()),
        indent=1, ensure_ascii=False) + "\n")

# ---------------------------------------------------------------- emit
ORDER = ['AGILITY', 'THIEVING', 'FARMING', 'MAGIC', 'SMITHING', 'RANGED', 'MINING', 'CRAFTING',
         'WOODCUTTING', 'FISHING', 'ATTACK', 'STRENGTH', 'DEFENCE', 'HITPOINTS', 'PRAYER',
         'COOKING', 'FLETCHING', 'FIREMAKING', 'HERBLORE', 'SLAYER', 'RUNECRAFT', 'HUNTER',
         'CONSTRUCTION', 'SAILING']
assert sorted(set(x["skill"] for x in OUT)) == sorted(ORDER)
OUT.sort(key=lambda x: (ORDER.index(x["skill"]), x["minLevel"], x["maxLevel"]))

body = ",\n".join("  " + json.dumps(e, indent=2, ensure_ascii=False).replace("\n", "\n  ")
                  for e in OUT)
io.open('src/main/resources/com/nowwhat/methods.json', 'w', encoding='utf-8', newline='\n').write(
    "[\n" + body + "\n]\n")
print("wrote %d methods | %d wilderness | %d tick-manip" % (
    len(OUT),
    sum(1 for x in OUT if x.get("risk") == "PVP"),
    sum(1 for x in OUT if x.get("intensity"))))
