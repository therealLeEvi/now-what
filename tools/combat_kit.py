# -*- coding: utf-8 -*-
"""What to wear and bring for combat training. gen_methods.py writes this out.

A kit is a list of slots, and a slot is a list of pieces, best first. The
plugin shows the first piece in each slot that the player can use, so the order
here is the advice and the requirements are only facts. Every requirement was
read from the item's own wiki page on 28 Dec 2026, every ranking from the
training guides and strategy pages named above each kit.

Best means best for a player who has to be told: gear that costs tens of
millions (Torva, zenyte jewellery, Masori) is left out. Someone who owns that
does not need this list.
"""
import collections

SK = {"A": "ATTACK", "S": "STRENGTH", "D": "DEFENCE", "R": "RANGED", "M": "MAGIC",
      "P": "PRAYER", "H": "HITPOINTS", "AG": "AGILITY"}


def _req(kind, value, threshold=0):
    return collections.OrderedDict([("type", kind), ("value", value), ("threshold", threshold)])


def p(item, levels="", quest=None, diary=None, guild=False, combat=0, trains=None,
      two_handed=False, free=False):
    """One piece. levels is "A60 D60"; an item of "x + y" is worn as two.

    combat is not a requirement of the game: it is the combat level from which
    this is worth going to get, for things with no level of their own."""
    needs = []
    for part in levels.split():
        key = part.rstrip("0123456789")
        needs.append(_req("SKILL_LEVEL", SK[key], int(part[len(key):])))
    if quest:
        needs.append(_req("QUEST_COMPLETE", quest))
    if diary:
        needs.append(_req("DIARY_COMPLETE", diary))
    if guild:
        # Defenders come from the Warriors' Guild, which has a door policy.
        needs.append(_req("COMBINED_SKILL_LEVEL", "ATTACK,STRENGTH", 130))
    d = collections.OrderedDict([("items", item.split(" + "))])
    if needs:
        d["needs"] = needs
    if combat:
        d["fromCombat"] = combat
    if trains:
        d["trains"] = trains
    if two_handed:
        d["twoHanded"] = True
    if free:
        d["freeToPlay"] = True
    return d


def metal(piece, letter, top="Rune", top_level=40):
    """The free metals below a slot's good pieces."""
    tiers = [("Adamant", 30), ("Mithril", 20), ("Black", 10), ("Steel", 5), ("Iron", 1)]
    if top:
        tiers.insert(0, (top, top_level))
    return [p("%s %s" % (name, piece), "%s%d" % (letter, level), free=True) for name, level in tiers]


RFD = "Recipe for Disaster - Culinaromancer"

# Pay-to-play Melee training ("Items in order of effectiveness by slot"),
# Gemstone Crab/Strategies (lower level melee), Free-to-play Melee training.
MELEE = collections.OrderedDict([
    ("weapon", [
        p("Abyssal whip", "A70", trains=["ATTACK", "DEFENCE"]),
        # A whip cannot train Strength on its own.
        p("Saradomin sword", "A70", trains=["STRENGTH"], two_handed=True),
        p("Dragon scimitar", "A60", quest="Monkey Madness I")] + metal("scimitar", "A")),
    ("shield", [
        p("Dragon defender", "A60 D60", guild=True),
        p("Rune defender", "A40 D40", guild=True)] + metal("kiteshield", "D")),
    ("head", [
        p("Helm of Neitiznot", "D55", quest="The Fremennik Isles"),
        p("Berserker helm", "D45", quest="The Fremennik Trials")] + metal("full helm", "D")),
    ("neck", [p("Amulet of strength", free=True)]),
    ("cape", [
        p("Fire cape", combat=85),
        p("Ardougne cloak 1", diary="ARDOUGNE_EASY")]),
    ("body", [
        p("Fighter torso", "D40", combat=65),
        p("Rune platebody", "D40", quest="Dragon Slayer I", free=True),
        p("Rune chainbody", "D40", free=True)] + metal("platebody", "D", top=None)),
    ("legs", [p("Obsidian platelegs", "D60")] + metal("platelegs", "D")),
    ("hands", [p("Barrows gloves", quest=RFD), p("Combat bracelet", combat=50)]),
    ("feet", [
        p("Dragon boots", "D60"),
        p("Rune boots", "D40"),
        p("Climbing boots", quest="Death Plateau")]),
    ("ring", [p("Berserker ring", combat=85)]),
])


def over(base, **better):
    """base with these pieces put ahead of its own, slot by slot."""
    kit = collections.OrderedDict((slot, list(rows)) for slot, rows in base.items())
    for slot, rows in better.items():
        kit[slot] = list(rows) + kit.get(slot, [])
    return kit


# A set only works whole, so every piece asks for what the whole set needs.
MOON = "A70 S75 D50"
OBSIDIAN = "A60 D60"
BLOOD_MOON = dict(
    weapon=[p("Dual macuahuitl", MOON, two_handed=True)],
    head=[p("Blood Moon helm", MOON)],
    body=[p("Blood Moon chestplate", MOON)],
    legs=[p("Blood Moon tassets", MOON)])

# Sulphur Nagua in Pay-to-play Melee training: double hits against flat armour.
NAGUA = over(over(MELEE, weapon=[
    p("Glacial temotli or sulphur blades", "A55", two_handed=True)]), **BLOOD_MOON)

# Nightmare Zone/Strategies, "Melee (Absorption + AFK)", and Gemstone Crab/Strategies,
# which names the same two sets as the strongest there.
MELEE_SETS = over(over(
    MELEE,
    weapon=[p("Toktz-xil-ak", OBSIDIAN)],
    head=[p("Obsidian helmet", OBSIDIAN)],
    neck=[p("Berserker necklace", OBSIDIAN)],
    body=[p("Obsidian platebody", OBSIDIAN)],
    legs=[p("Obsidian platelegs", OBSIDIAN)]), **dict(
        BLOOD_MOON, neck=[p("Amulet of strength", MOON)]))

# Maniacal monkey/Strategies, "Melee with Hallowfell/Obligator".
MONKEY_MELEE = over(MELEE, weapon=[p("Hallowfell", "A75", two_handed=True)])
MONKEY_MELEE["special attack"] = [
    p("Crystal halberd", "A70 S35 AG50", diary="WESTERN_HARD"),
    p("Dragon halberd", "A60 S30", quest="Regicide")]

# Pay-to-play Melee training: on a task nothing beats these in the head slot.
SLAYER = over(MELEE, head=[p("Slayer helmet or black mask", "S20 D10", combat=40)])

HIDE = [("Black", 70), ("Red", 60), ("Blue", 50)]
# Pay-to-play Ranged training, Gemstone Crab/Strategies, Free-to-play Ranged training.
RANGED = collections.OrderedDict([
    ("weapon", [
        p("Adamant darts", "R70"),
        p("Rune crossbow + Ruby bolts (e)", "R61"),
        p("Adamant crossbow + Ruby bolts (e)", "R46"),
        p("Adamant darts", "R30"),
        p("Maple shortbow + Adamant arrows", "R30", two_handed=True, free=True),
        p("Willow shortbow + Mithril arrows", "R20", two_handed=True, free=True),
        p("Oak shortbow + Steel arrows", "R5", two_handed=True, free=True),
        p("Shortbow + Iron arrows", two_handed=True, free=True)]),
    ("head", [
        p("Archer helm", "D45", quest="The Fremennik Trials"),
        p("Coif", "R20", free=True),
        p("Leather cowl", free=True)]),
    ("neck", [p("Amulet of glory"), p("Amulet of power", free=True)]),
    ("cape", [
        p("Ava's assembler", "R70", quest="Dragon Slayer II"),
        p("Ava's accumulator", "R50", quest="Animal Magnetism"),
        p("Ava's attractor", "R30", quest="Animal Magnetism")]),
    ("body", [p("%s d'hide body" % c, "R%d D40" % n) for c, n in HIDE] + [
        p("Green d'hide body", "R40 D40", quest="Dragon Slayer I", free=True),
        p("Studded body", "R20 D20", free=True),
        p("Leather body", free=True)]),
    ("legs", [p("%s d'hide chaps" % c, "R%d" % n) for c, n in HIDE] + [
        p("Green d'hide chaps", "R40", free=True),
        p("Studded chaps", "R20", free=True),
        p("Leather chaps", free=True)]),
    ("hands", [p("Barrows gloves", quest=RFD)] + [
        p("%s d'hide vambraces" % c, "R%d" % n) for c, n in HIDE] + [
        p("Green d'hide vambraces", "R40", free=True),
        p("Leather vambraces", free=True)]),
    ("feet", [p("Snakeskin boots", "R30 D30"), p("Leather boots", free=True)]),
])

# Void raises the max hit, which is all that counts against monkeys that have
# no defence to speak of. A grind at Pest Control, so not before combat 80.
VOID = "A42 S42 D42 H42 R42 M42 P22"
VOID_RANGED = dict(
    head=[p("Void ranger helm", VOID, combat=80)],
    body=[p("Void knight top", VOID, combat=80)],
    legs=[p("Void knight robe", VOID, combat=80)],
    hands=[p("Void knight gloves", VOID, combat=80)])
# Maniacal monkey/Strategies, "Ranged".
CHINNING = over(RANGED, **VOID_RANGED)
CHINNING["weapon"] = [
    p("Black chinchompa", "R65"), p("Red chinchompa", "R55"), p("Chinchompa", "R45")]
VENATOR = over(RANGED, **VOID_RANGED)
VENATOR["weapon"] = [p("Venator bow + Amethyst arrows", "R80", two_handed=True)]

# Gemstone Crab/Strategies, low and mid level magic.
MAGIC = collections.OrderedDict([
    ("weapon", [
        p("Smoke battlestaff", "A30 M30"),
        p("Staff of fire", free=True)]),
    ("head", [p("Xerician hat", "D10 M20"), p("Blue wizard hat", free=True)]),
    ("neck", [p("Amulet of magic", free=True)]),
    ("body", [p("Xerician top", "D10 M20"), p("Blue wizard robe", free=True)]),
    ("legs", [p("Xerician robe", "D10 M20"), p("Zamorak monk bottom", free=True)]),
    ("feet", [p("Wizard boots", "M20")]),
])


def robes(slot_names):
    ahrim, dagon, mystic = slot_names
    return [p(ahrim, "D70 M70"), p(dagon, "D40 M70"), p(mystic, "D20 M40")]


# Maniacal monkey/Strategies, "Magic - Ice Burst": magic damage first.
BURST = collections.OrderedDict([
    ("weapon", [
        p("Blue Moon spear", "A70 M75", two_handed=True),
        p("Ancient staff", "A50 M50", quest="Desert Treasure I")]),
    ("shield", [p("Mage's book", "M60")]),
    ("head", robes(["Ahrim's hood", "Dagon'hai hat", "Mystic hat"])),
    ("neck", [p("Occult necklace", "M70")]),
    ("cape", [
        p("Imbued Saradomin cape", "M75", quest="Mage Arena II"),
        p("Saradomin cape", "M60", quest="Mage Arena I")]),
    ("body", robes(["Ahrim's robetop", "Dagon'hai robe top", "Mystic robe top"])),
    ("legs", robes(["Ahrim's robeskirt", "Dagon'hai robe bottom", "Mystic robe bottom"])),
    ("hands", [p("Barrows gloves", quest=RFD)]),
    ("feet", [p("Infinity boots", "D25 M50"), p("Mystic boots", "D20 M40")]),
])
# Pay-to-play Magic training, "Bandits (Wilderness)": cheap enough to lose.
BANDITS = collections.OrderedDict([
    ("weapon", [p("Accursed sceptre", "M70")]),
    ("head", [p("Zamorak mitre", "M40 P40")]),
    ("neck", [p("Occult necklace", "M70")]),
    ("cape", [p("Ardougne cloak 1", diary="ARDOUGNE_EASY")]),
    ("body", [p("Black d'hide body", "R70 D40")]),
    ("legs", [p("Black d'hide chaps", "R70")]),
])
# Splashing/Guide: any metal will do, it only has to spoil the magic bonus.
SPLASH = collections.OrderedDict([
    ("weapon", [p("Mud battlestaff", "A30 M30"), p("Staff of air")]),
    ("shield", metal("kiteshield", "D", top=None)),
    ("head", metal("full helm", "D", top=None)),
    ("body", metal("platebody", "D", top=None)),
    ("legs", metal("platelegs", "D", top=None)),
    ("feet", [p("Snakeskin boots", "R30 D30")]),
])
FIRE_STAFF = collections.OrderedDict([("weapon", [p("Staff of fire", free=True)])])

KITS = collections.OrderedDict([
    ("melee", MELEE), ("nagua", NAGUA), ("melee_sets", MELEE_SETS),
    ("monkey_melee", MONKEY_MELEE), ("slayer", SLAYER), ("ranged", RANGED),
    ("chinning", CHINNING), ("venator", VENATOR), ("magic", MAGIC), ("burst", BURST),
    ("bandits", BANDITS), ("splash", SPLASH), ("fire_staff", FIRE_STAFF)])

BOOST = "Super strength and super attack potions"
DREAM = ["Overload and absorption potions, bought with the points you earn there",
         "Prayer potions, for the first games"]
MONKEYS = ["Prayer potions", "Bullseye lantern, because the cave is dark"]
# These two are listed for a player partway through the quest as well.
CHINS = ["Ranging potions"] + MONKEYS + [
    "Karamjan monkey greegree, until Monkey Madness II is finished"]

# method name -> its kit, and what goes in the bag
METHOD_KIT = {
    "Low-level monsters (chickens, cows, Al Kharid warriors)": ("melee", []),
    "Barbarians or giant frogs": ("melee", ["Strength potion"]),
    "Flesh Crawlers (Stronghold of Security)": ("melee", ["Strength potion", "Swordfish"]),
    "Giant spiders (Stronghold of Security)": ("melee", ["Strength potion", "Swordfish"]),
    "Sand or ammonite crabs": ("melee", [BOOST]),
    "Gemstone crab (Tlati Rainforest)": ("melee_sets", ["Super strength potion"]),
    "Slayer tasks": ("slayer", ["Enchanted gem, to check your task", BOOST, "Prayer potions"]),
    "Tasks from your assigned Slayer master": (
        "slayer", ["Enchanted gem, to check your task", BOOST, "Prayer potions"]),
    "Sulphur naguas (Neypotzli)": ("nagua", []),
    "Nightmare Zone": ("melee_sets", DREAM + ["Dwarven rock cake or locator orb"]),
    "Maniacal monkeys (Ape Atoll)": ("monkey_melee", [BOOST] + MONKEYS),
    "Chickens, cows and goblins": ("ranged", []),
    "Barbarians, then giant frogs": ("ranged", []),
    "Moss giants (Varrock Sewers)": ("ranged", []),
    "Dwarf multicannon on ogres or similar": (
        "ranged", ["Cannon base, stand, barrels and furnace", "Steel cannonballs",
                   "Ranging potions"]),
    "Gemstone crab": ("ranged", ["Ranging potions"]),
    "Chinning maniacal monkeys (grey chinchompas)": ("chinning", CHINS),
    "Chinning maniacal monkeys (red chinchompas)": ("chinning", CHINS),
    "Chinning maniacal monkeys (black chinchompas)": ("chinning", CHINS),
    "Nightmare Zone (venator bow)": ("venator", ["Super ranging potion"] + DREAM),
    "Venator bow at maniacal monkeys": ("venator", CHINS),
    "Enchanting jewellery / spells on crabs": ("magic", ["Mind rune", "Air rune"]),
    "Low Level Alchemy": ("fire_staff", []),
    "Superheat Item": ("fire_staff", []),
    "High Level Alchemy (passive)": ("fire_staff", []),
    "Tele-alching at Camelot": ("fire_staff", ["Law rune", "Air rune", "Nature rune"]),
    "Ice Bursting maniacal monkeys": (
        "burst", ["Water rune", "Death rune", "Chaos rune"] + MONKEYS),
    "Ice Barraging bandits (Wilderness)": (
        "bandits", ["Blighted ancient ice sack", "Looting bag", "Burning amulet"]),
    "Stun-alching": ("splash", ["Soul rune", "Fire rune", "Nature rune"]),
}
