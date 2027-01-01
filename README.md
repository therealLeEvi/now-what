# Now What

A RuneLite sidebar plugin that answers the two questions a bank screen tends to
produce: **"what should I do tonight?"** and **"how do I actually get that?"**

It reads your live skills, quests, achievement diaries, Combat Achievements,
combat level, Slayer task and what you own, and plans backwards from a goal to the things you
have to do first, including what to wear and what to bring when you get there.

## What it does

**Something to do.** The panel opens on one answer, "Do this next": the next step
of your plan, or something you can start right now. "Almost" lists the things you
are a short step from: one requirement away, and within a few levels. Each one says what is missing ("Needs 91 Slayer,
you have 87"). A fight is only suggested once you have the stats the wiki
recommends for it, so a new account is not pointed at the Inferno; a few levels
short, it shows as "Recommended 90 Ranged, you have 87". If you would rather not
choose, it will roll one for you, optionally within a category, or roll
"something low-effort": a nearly-AFK way to train that fits your levels.

**Where you left off.** The plan you had open last, and the methods you picked
in it, are kept per account. The panel opens with it on top, with the next step
named, so "what was I doing?" is one click. If you have a Slayer task it is
there too, with the bosses it can be spent on: a gargoyle task lists the
Grotesque Guardians, a hellhound task lists Cerberus.

**Your active path.** "Make this my active path" on any plan puts the plan away
and leaves one small box: what to do now and what is left, counted down as you
play. For a skill that is the xp and how many potions, bones or logs are left,
for a Slayer task the kills, for anything else the steps. Click the box for the
whole plan again. It is kept per account until you stop it, whatever else you
look at in between.

**What to do there.** Picking something you can already do does not stop at
"you meet the requirements": it says where it is, how to get there and what you
actually do, then what to bring. A birdhouse or tree run comes with its route
and which patches you have unlocked.

**Plan a path to anything.** Search for a goal in one box, or browse by kind:

- **an activity**: a boss, a raid, a diary tier, a minigame
- **a quest**: type to search for it. The plan is everything that stands
  between you and starting, and says where the quest starts, how long the wiki
  calls it and the hardest thing you have to fight
- **a skill level**: type "99 attack", or pick the skill. It is broken into the methods that get you there
- **an item**: the drop, the raid, or the Grand Exchange. Type to search it:
  "drag cl" finds Dragon claws, "seers ring" finds Seers' ring with or without
  the apostrophe
- **base stats**: "every skill at 80". It finds the skills that fall short and
  plans them cheapest first, so the list visibly shrinks
- **a total level**: "2000 total". It takes the cheapest next level each time,
  which is the cheapest set of that many levels there is, and tells you which
  skills it chose

The plan walks the requirement graph backwards. Asking for Zulrah finds Regicide,
and Regicide's own unmet quest requirements under that, and the skill levels
under those, until everything left is something you can start today. Circular
and dangling requirements are reported rather than silently dropped.

**What to bring.** A plan does not stop at naming the place. Each step ends in
the gear and supplies for it, rendered as item icons rather than a list of
names, and a goal that is only a *reason* to go somewhere inherits that
somewhere's kit. Planning "Pet snakeling" gives you Zulrah's setup; planning an
Ancestral robe top gives you the Chambers of Xeric's; planning 99 Firemaking
gives you Wintertodt's warm clothing. Combat training names the best gear you
can wear at the level a step starts from, and what the next upgrade takes.

**And which of it is already yours.** A loadout opens on *What you own*: the
best item you have for each slot, out of everything the setups list, from your
bank, inventory and worn gear. Slots you already have covered are edged in
green, hovering a slot marks which of its options are yours, and the arrows
step on to the best-in-slot and budget kits as before. A charged, degraded or
ornamented copy counts as the item. The bank is only known once you have opened
it, and the panel says so until then.

**And how much of it to buy.** Where a method's xp comes in countable actions,
the card does the division: 99 Prayer from 43 at a gilded altar is not just
"9 hours", it is **23,423 superior dragon bones**. That is the arithmetic people
leave the client to do in a wiki tab. Herblore, Construction, Crafting,
Smithing, Firemaking, Magic and wine-making carry the same lists, and each ends
in what the lot costs at current Grand Exchange prices.

**It knows what kind of account you have.** Nothing to set: it reads it from
the game. An ironman is never told to buy something on the Grand Exchange, and
shopping lists are not priced. A free-to-play account is only offered free
quests, bosses and training methods.

**A method you cannot use yet is not the default.** A training method behind a
quest says which quest, and gives way to one you can use today.

**It defers to plugins that do a job better.** Where Quest Helper is the right
tool for a quest step, the panel says so, and tells you whether you have it
installed and switched on.

## Settings

| Setting | Default | Effect |
|---|---|---|
| Show quest suggestions | on | Include quests in the suggestion lists |
| Show diary suggestions | on | Include achievement diary tiers |
| Show PvM suggestions | on | Include bosses and PvM |
| Show collection log suggestions | on | Include collection log slots |
| Prefer tick-manipulation methods | off | Plan with tick-manipulation training methods where they exist, falling back to normal ones. Exclusive, not additive, and overridable per lookup in the panel. |
| Show Wilderness suggestions | on | Include bosses, monsters and training methods in the Wilderness, where other players can attack you |

Methods also carry what an xp/hr figure cannot say: `Wilderness - PvP risk`,
`Tick manipulation`, and `Constant input` or `Nearly AFK` where a method is
one or the other. Every method in every skill has been judged for this. Bloodwood trees are the fastest Woodcutting that is not tick
manipulation *and* a two-tick cycle across three trees; ironwood is one tree
every four minutes at half the rate. The panel says which is which instead of
ranking them by xp and leaving you to find out.

## Installing

Once it is on the RuneLite plugin hub: **Configuration** (the wrench) →
**Plugin Hub** → search for *Now What* → **Install**.

To build and run it from source you need JDK 11 or later:

```
./gradlew run      # launches a RuneLite client with the plugin side-loaded
./gradlew build    # compiles and runs the tests
```

## Feedback and bug reports

Found wrong data, a gear setup that looks off, or have an idea? Open an issue at
<https://github.com/therealLeEvi/now-what/issues>. The **Report a problem** link
at the bottom of the plugin's sidebar goes to the same page.

It helps to say which goal or activity you had open and what you expected to
see instead. A screenshot of the sidebar is welcome.

## The data

The plugin ships its own content database rather than calling anything at
runtime: **443 activities**, including every quest RuneLite tracks and every
boss on the wiki's boss list, **265 training methods across 24 skills** and
**562 item sources**. Everything ships inside the plugin, nothing is downloaded,
and it makes no network requests of its own. Prices come from the client's own
price list, and kill counts from what RuneLite's Chat Commands plugin has
already saved for your account; a fight it has no count for is simply not
given one.

That data is taken from the [Old School RuneScape Wiki](https://oldschool.runescape.wiki/),
which publishes under CC BY-NC-SA 3.0. Every record carries the `wikiUrl` of the
page it came from, so any claim the panel makes can be traced to its source.
See [NOTICE.md](NOTICE.md) for the attribution and licensing in full, since the
code and the data do not carry the same licence.

Old School RuneScape is a trademark of Jagex Ltd. This is a third-party tool,
not made by or affiliated with Jagex.

## Development

The JSON under `src/main/resources/com/nowwhat/` is generated, not hand-edited.
`tools/` holds the generators and explains how to regenerate it; `ContentDatabaseTest`
is what catches a dangling quest reference or a bad skill name afterwards.

Four diagnostic harnesses render the panel without a game client, which is how
most of it was checked:

```
./gradlew paneltext --args="skill:THIEVING:99 THIEVING=76"   # what the panel renders, as text
./gradlew panelshot --args="240 out.png skill:ATTACK:99"     # ... and as a PNG
./gradlew plandiag                                           # a plan, without the Swing layer
./gradlew iconcoverage                                       # which gear lines resolve to item icons
```

Java sources are deliberately pure ASCII, with `\uXXXX` escapes for the few
typographic characters the panel renders. The plugin hub's `standard` build
replaces `build.gradle`, and with it the UTF-8 compiler setting, so an em dash
checked in as a raw byte could reach a player's sidebar as mojibake. The
`asciiCheck` task, which `./gradlew build` runs, is what enforces that.

`DEVLOG.md` is the long-form record of how this was built and which approaches
failed, written for whoever maintains it next, including a future me.

## Licence

[BSD 2-Clause](LICENSE) for the code. The bundled wiki data is CC BY-NC-SA 3.0;
see [NOTICE.md](NOTICE.md).
