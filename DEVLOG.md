# Next Step - development log

**For what the plugin is and how to install it, read [README.md](README.md).**
This file is the long-form record of how it was built: the decisions, the
reasoning behind them, and the approaches that failed. It is written for
whoever maintains this next, which is mostly a future version of the person who
wrote it. It is kept in rough chronological order, so the earliest sections
describe a much smaller program than the one in the repository now.

---

Suggests what to do next in OSRS based on live skills, quest completion,
achievement diaries, combat level, and (partially) collection log / boss KC.
Also answers "what do I need to do before I can do X" (e.g. Zulrah needs
Regicide, which needs Roving Elves, plus 70 Ranged/Magic) by walking the
requirement graph backwards.

## The prerequisite resolver

`engine/PrerequisiteResolver.java` is the new piece. The trick that makes it
work with no extra data structures: a quest is just an `Activity` with
category `QUEST`, and its own `requirements` list can include other quests
(`QUEST_COMPLETE`). So "what unlocks Zulrah" recurses through
`activities.json` the same way for every level of the chain — resolve
Zulrah's unmet requirements, and if one of them is a quest, resolve *that
quest's* unmet requirements too, and so on, until everything left is a bare
skill level / KC / combat level with nothing further to chain to.

Two things worth knowing:
- If a requirement points at a quest/diary tier that has no matching
  `Activity` entry in `activities.json`, the resolver reports it as an
  **unresolved reference** rather than silently ignoring it (see the
  `Regicide` → `Roving Elves` example in the sample data — Roving Elves
  isn't in the demo database on purpose, to show what that looks like).
  This means the tool's usefulness is directly proportional to how complete
  `activities.json` is — it can't tell you about a prerequisite it doesn't
  know exists.
- Circular requirements are detected and stopped rather than causing a
  stack overflow — this should never happen with correct game data, so if
  you see it in practice it means an error in `activities.json`, not a bug
  worth chasing in the resolver itself.

The panel now has a dropdown + "Check requirements" button that lists every
activity in the database and shows the ordered chain (including diary-tier
chains, e.g. Ardougne Medium requires Ardougne Easy first) when you look
one up.

## Status: architecture + working skeleton, not yet feature-complete

This is a real starting point, not a finished plugin. Here's exactly what's
solid and what still needs work before this is submittable to the Plugin Hub.

### Solid / ready to use
- **Skills & combat level** — `client.getRealSkillLevel(Skill)` and
  `LocalPlayer.getCombatLevel()`, both reliable, live, no caveats.
- **Quest completion** — `Quest.getState(client) == QuestState.FINISHED`,
  reliable and live.
- **Suggestion engine** (`engine/SuggestionEngine.java`) — pure Java, no
  RuneLite dependency, unit-testable as-is. This is the part most worth
  spending design time on (ranking heuristics, "almost there" logic, etc.)
  since it's independent of how the data gets in.
- **Activity schema** (`model/Activity.java`, `model/Requirement.java`,
  `activities.json`) — extensible ruleset format. Adding new content is
  editing JSON, not Java.

### Needs real work before shipping
1. **Diary varbit IDs** (`data/DiaryTracker.java`) — the bit-packing logic
   (easy=1, medium=2, hard=4, elite=8 per region varbit) is confirmed
   correct, including the known upstream bug where diary-caped accounts
   read -1 instead of 15. But the actual varbit ID per region is still a
   placeholder (`-1`) in every entry. You need to fill these in using
   RuneLite's Developer Tools → Varbit inspector while toggling diary tasks,
   or by cross-referencing an existing open-source diary-tracking plugin's
   varbit table (e.g. search the plugin hub for "Diary Requirements" or
   similar and check their source for the constants — don't guess).
2. **Boss kill counts** — there's no single clean client-side source. Two
   viable approaches:
   - Parse the "Your Zulrah kill count is: X" style chat message RuneLite
     already receives (fragile if Jagex changes wording, but zero network
     calls).
   - Query the OSRS Hiscores API (`https://secure.runescape.com/m=hiscore_oldschool/index_lite.json?player=NAME`)
     as a fallback — this requires a network call, which is fine for Plugin
     Hub review as long as it's clearly optional/toggleable (see
     `useHiscoresFallback` in the config) and only ever sends the player's
     own name.
3. **Collection log data** — only reliable once the player has opened their
   log at least once in-game (client-side cache limitation shared by the
   existing "Collection Log" plugin). The cleanest path is *not* to
   reimplement this from scratch: read it out of the existing Collection Log
   plugin's persisted `ConfigManager` group if it's installed, rather than
   re-deriving it from raw widget data yourself.
4. **Quest points total** — `Quest` enum doesn't directly expose reward QP
   in a simple summable way in all RuneLite versions; needs verification
   against the current API before the `QUEST_POINTS` requirement type is
   trustworthy.
5. **Content maintenance** — `activities.json` currently has 7 example
   entries covering each category, purely to prove the schema. Building out
   full requirement coverage (all diary tiers, all quest chains, popular
   bosses, collection log categories) is a data-entry project, arguably
   bigger than the code itself. Consider seeding this from the Wiki's
   structured quest/diary requirement tables rather than typing it by hand.

## Before you build this for real

A very similar plugin — "Goal Planner" — is currently an **open, unmerged**
Plugin Hub PR (search `runelite/plugin-hub` PR #11552). It covers overlapping
ground (goals across skills/quests/diaries/CAs/KC/collection log with
auto-seeded prerequisites). Worth reading its source for prior art on the
exact same varbit/data problems above before you re-solve them, and worth
checking whether it gets merged — if so, differentiate by leaning into
*proactive* personalized suggestions and ranking (this plugin's actual value
prop) rather than duplicating goal-tracking.

## Plugin Hub review notes
- **No network calls at all.** This originally read "no network calls by
  default; the Hiscores fallback is opt-in" — but the fallback was never
  implemented, and the setting that advertised it defaulted to *on*. The
  setting has since been deleted (see "The settings that did nothing"), so the
  claim to make in the PR description is the simpler and now true one: the
  plugin ships its content database and queries nothing.
- Don't use `client.menuAction` or automate any in-game actions — this is a
  read-only advisory panel, which keeps it clearly on the right side of
  Jagex's third-party client rules.

## Building
Requires the RuneLite plugin development environment (JDK 11, Gradle). See
RuneLite's own "Plugin Development" wiki page for project setup —
`build.gradle` here assumes you're building as an external Plugin Hub
plugin, not editing the RuneLite client source directly.

## Field report: what an actual installed competitor gets wrong

Having Goal Planner (AKAddons/runelite-goal-planner) installed and in hand
surfaced two things worth designing around:

1. **Item-goal selection has a live bug** (as of testing this) — selecting
   an item to track as a goal doesn't register. This is exactly the class
   of bug the RuneLite item-search widget is known for across multiple
   plugins built on `ItemManager`/`ItemContainer` search. Worth filing on
   their tracker rather than assuming it's user error, and worth writing
   your own item-search integration defensively (test it against items
   with punctuation/apostrophes in the name, which is a classic trigger).

2. **The real gap, and the one worth building around**: Goal Planner (and
   QuestPath) will tell you *what* you're missing — "47 Agility" — but not
   *how to actually get there*. Neither project claims to solve this for
   general skill training. This is now baked into the schema: `Requirement`
   has an optional `hint` field (see `activities.json`) carrying a short,
   concrete training-method suggestion, rendered under each unmet
   requirement in the panel's lookup result. This is the single most
   differentiated thing this plugin can do that the two more mature
   competitors don't.

   Scaling this past a handful of hand-written hints eventually wants its
   own small per-skill "best method at this level range" table (method
   name, rough XP/hr, GP cost tier) rather than a hint string per
   individual requirement — worth a dedicated `TrainingMethod` data file
   once the requirement database itself is more complete, so a method
   isn't re-typed every time the same level range shows up as a
   requirement for a different activity.

## Path planning — "set a goal, get a route there"

The panel now has three ways to set a goal, each producing an ordered,
actionable `Path` instead of a static requirement list:

- **Activity goal** — any quest/diary/pvm/etc already in `activities.json`.
  Internally still uses `PrerequisiteResolver`, but every unmet `SKILL_LEVEL`
  requirement along the chain now gets expanded into real training steps
  instead of stopping at "Agility level 47".
- **Skill goal** — pick a skill + target level. `SkillPathPlanner` walks
  `methods.json` and emits one step per method segment, switching methods
  at the level where a better one becomes available (e.g. Al Kharid course
  20–30, then Ardougne rooftop 30–52, then Seers' 52–60...) rather than
  naming a single method for the whole range.
- **Item goal** — type an item id (matching `item-sources.json`) + quantity.
  Recursively resolves `CRAFT` recipes into their ingredients (each
  ingredient is itself resolved the same way, with cycle detection) until
  everything bottoms out in a `GE_BUY`, `SHOP`, or `MONSTER_DROP` leaf step.

### Data files driving this
- `methods.json` — per-skill list of `{skill, minLevel, maxLevel, name,
  xpPerHour, notes, wikiUrl, intensity, risk}`. All 23 skills are seeded, at
  varying depth — a skill covered by two or three broad brackets is thinner
  than one whose method genuinely changes every ten levels, and thin data
  reads as confident because the panel can't tell the difference. Hunter
  was the case that proved it (see the Wilderness-risk section above).
- `item-sources.json` — per-item `{id, displayName, type, ...}`. Only 3
  items seeded, including one full `CRAFT` chain (Zamorak brew ← Cadava
  berries + Jangerberries) to prove the recursion works. Scaling this to
  useful coverage is, like `activities.json`, primarily a data-entry
  project — the OSRS Wiki's structured item/recipe data would be the
  practical source to derive it from in bulk, the same way QuestPath
  derives its quest data from Quest Helper's source rather than hand-typing
  requirements (see the earlier note on that).

### Known limitations, stated plainly
- **Item goals don't check what you already own.** There's no bank/
  inventory reading wired up yet (same open integration point noted
  earlier for collection log), so an item goal always plans for the full
  target quantity rather than "target minus what's already in the bank."
  Goal Planner's `ItemTracker` (see the earlier architecture notes on its
  bank-visibility handling) is the reference implementation to follow here.
- **Drop-rate KC estimates are rough placeholders**, not real droprate
  math — `estimatedKc` in `item-sources.json` is a single guessed number,
  not `1 / dropRate` computed from actual wiki droptable data. Treat every
  `KILL_BOSS` step's kill count as "ballpark," not a promise.
- **No cross-goal deduplication.** If two different requirements along a
  chain both need Agility training, each gets its own independent
  `SkillPathPlanner` call rather than one merged Agility training block
  spanning both — functionally correct (you'd train through both ranges
  regardless) but the output can look redundant on a long chain. Worth
  fixing by collecting all SKILL_LEVEL demands for a Path first and
  planning each skill once at the end, rather than inline per-requirement.

## Tick manipulation as a first-class preference, not a hidden default

Some training methods (tick-perfect drop-and-reclick timing, "3-ticking",
etc.) sit at the top of the xp/hr table specifically because they demand
constant precise timing against the game's tick rate — legitimate,
wiki-documented, and something a meaningful chunk of players deliberately
avoid because of how click-intensive it is. The planner treats this as data,
not an afterthought:

- `TrainingMethod.intensity` is `NORMAL` (default) or `TICK_MANIPULATION`.
- Ranges are allowed to **overlap** for the same skill — a tick-manip method
  and its calmer fallback commonly cover the identical level bracket at very
  different xp/hr (see the Mining 45–99 and Woodcutting 35–99 entries in
  `methods.json` for worked examples of both a NORMAL and a
  TICK_MANIPULATION method occupying the same range).
- `Goal.allowTickManipulation` (set from a checkbox in the panel, defaulting
  to the `allowTickManipulation` config option — off by default) controls
  whether `SkillPathPlanner` considers TICK_MANIPULATION candidates at all.
  When off, it picks the best *remaining* method for each level rather than
  either downgrading silently or recommending tick manipulation anyway.
- If a level range in the data genuinely has **no** non-tick-manip method
  recorded, the planner says so explicitly ("no calmer fallback recorded
  yet") instead of silently falling through to no plan at all — that's a
  real content-database gap worth filling, not a bug.
- Selection is **exclusive, not additive**: choosing "use tick-manipulation
  methods" doesn't add the fast option alongside the normal ones — it shows
  only tick-manipulation methods for each segment, falling back to normal
  methods just for the segments where no tick-manip method is recorded.
  Choosing normal methods never falls back the other way, since that would
  defeat the entire point of picking it. Mixing both intensities into one
  option list was the original design and turned out to be exactly the
  clutter this preference exists to avoid — fixed by having
  `SkillPathPlanner` pick one intensity band per segment rather than
  filtering a combined list.
- Even when tick manipulation is selected, the chosen step is labeled
  `[Tick manipulation]` in its title so the plan stays honest about what
  it's asking of the player rather than blending it in as if it were
  ordinary training.

This preference is threaded through every path that can hit a skill
requirement — a direct skill goal, a skill requirement buried inside a
quest's prerequisite chain, and a skill requirement gating a crafting
recipe for an item goal — so the setting means the same thing everywhere
rather than only applying to the one obvious case.

## Wilderness risk is part of the recommendation, not a footnote

`TrainingMethod.risk` is `SAFE` (default) or `PVP`, and it exists for the
same reason `intensity` does: an xp/hr figure alone silently flattens a real
trade-off. A method trained in the Wilderness costs you your gear and your
caught stock when another player kills you, and that never shows up in the
rate — so a plan that recommends one without saying where it's trained is
recommending a risk the player never agreed to.

- Any `PVP` method is labelled `[Wilderness — PvP risk]` in its option
  title, next to the rate it's being traded against, and its `notes` spell
  out the specific exposure (which Wilderness levels, what's lost on death).
- Unlike `intensity`, risk is **labelled, not filtered**. There's no setting
  that hides dangerous methods, because the safe alternatives are in the
  data for the same brackets anyway — the fix for "this plan sent me to the
  Wilderness" is having the safe option visible beside it, not a toggle that
  quietly removes a legitimate choice.
- Options stay sorted purely by xp/hr, so a fast Wilderness method can still
  sort above a safe one. That's deliberate: the sort is a rate hint and the
  label carries the rest. If a safety-weighted sort is ever wanted, it
  belongs behind an explicit preference rather than a hidden tie-break.

The Hunter 63–99 data is the worked example. The old table had a single
`Black chinchompas` entry starting at 63 (they're 73), rated at 65,000 xp/hr
(they're roughly 145,000 at 73), with no mention of the Wilderness and no
safe alternative recorded at all — so every Hunter plan past 63 pointed at
the Wilderness and understated it by more than half. It now carries
razor-backed kebbits, red chinchompas, rainbow crabs, herbiboar and both
Hunter rumour tiers alongside it, and from 72 upward the Expert rumour tier
(~160,000 xp/hr, entirely safe) sorts above black chinchompas on its own
merits.

Seven methods across six skills now carry `risk: PVP` — the Wilderness
Agility Course, Rogues' Castle chests, zombie pirates, Chaos Temple bones,
Abyss runecrafting, dark crabs and black chinchompas. Each one has at least
one safe method covering the same bracket in the data, which is the
invariant that makes labelling rather than filtering the right call: the
Wilderness is never the only thing the plan can suggest.

## Level scaling is bracketed, and identical neighbours are merged

Some methods change rate enormously across their range: 1.5-tick teaks run
93k xp/hr at level 35 and 235k at 99; lava runes depend less on level than on
which pouches you own, from 43k with none to ~101k with a colossal. One
averaged number for either is wrong at both ends, so they're recorded as
several brackets following the real curve.

That created a second problem, since breakpoints come from *every* method
regardless of intensity (deliberately — so segment boundaries don't move when
the tick-manipulation preference changes). Bracketing teaks at 41/50/61/71/80/90
split the **normal** Woodcutting plan at those levels too, where nothing about
the normal options changes, producing consecutive steps that both read
"Teak trees".

`SkillPathPlanner` now resolves segments in one pass and merges adjacent ones
that resolved to the same methods in a second, before emitting steps. A
Woodcutting 1–99 plan went from 14 steps to 9 at normal pace, while the
tick-manipulation plan keeps all seven teak brackets — each is a genuinely
different rate, so none of them merge. Fine-grained data no longer costs
readability for the players who aren't using it.

Where a rate quoted in a note is a ceiling, the note says what it assumes:
Knights of Ardougne's ~252k is 95+ Thieving in a full rogue outfit, not
something a level-55 player will see.

### …and a run of brackets you spend on one method is one step

Merging equal method *sets* is not enough on its own, because the sets change
around a method that stays put. Thieving 76–99 breaks into eight brackets:
the Knights of Ardougne rate ramps through 141k → 240k, vyres open at 82,
Rogues' Castle at 84, Pyramid Plunder at 91. Blackjacking menaphite thugs
covers the whole range at one rate — so a player who picks it reads their own
method name under eight separate headings, eight times, which is what a player
told us: *"it shows blackjacking thugs from 76-99 but it does so in brackets so
every step is actually the same"*.

Which method a bracket shows depends on what the player has chosen, so this
cannot be settled in the planner — `NextStepPanel` recomputes the runs on every
redraw. Consecutive brackets showing the same method collapse into one step
covering the whole range, with the xp summed and one estimate over the lot:

```
STEP 1 · 11.7M XP
Thieving 76 → 99
✔ Pickpocketing Knights of Ardougne
~58 HRS · 141K–240K XP/HR
Change method (8 level brackets)
```

The estimate is summed bracket by bracket rather than divided once, because the
same method is often several rows with a rising rate, and dividing 11.7M xp by
any single one of those rates is wrong for most of the range. The rate is shown
as the span it actually covers. Thieving 76–99 goes from 8 steps to 1; a full
1–99 plan goes from 14 to 6; Hunter 1–85 from 12 to 7.

Nothing is hidden: `Change method (8 level brackets)` reopens the run as the
individual brackets, each with its own options, and `← Back to one step (76 →
99)` closes it again. A bracket whose option list is already open is never
swept into a run — its choice is on screen, and merging would hide it
mid-decision. A quest route that only covers part of a merged run stays visible
underneath it, labelled with the sub-range it covers, for the same reason quest
routes aren't sorted to the top: folding the shortcut away would be deciding for
the player in the other direction.

## Multiple viable methods, not a forced single winner

Collapsing a level range to one "best" method throws away a real choice:
past Mining 45, Motherlode Mine, Blast Mine, gem rocks, and calcified rocks
are all legitimate, meaningfully different options (xp/hr, GP cost/profit,
click intensity even among normal-pace methods) — the planner has no basis
to silently pick a winner among them.

So `SkillPathPlanner` no longer resolves a segment to a single method.
Instead:

- Segments are split at every point where the *set* of eligible methods
  changes (any method's `minLevel`/`maxLevel` boundary) — not at fixed
  intervals — so each step's option list is exactly the methods valid
  across that whole sub-range, never a stale approximation.
- Every method covering a segment becomes a `PathStep.Option`, sorted by
  xp/hr as a hint, but all of them are kept — see the Mining example in
  `methods.json` (Motherlode Mine, Blast Mine, gem rocks, calcified rocks,
  plus a tick-manip alternative, all overlapping 40–99 with different
  minLevels) and the panel's bulleted rendering under each step.
- This is independent of the *number of alternatives shown within one
  intensity* — turning tick manipulation on doesn't collapse choice down to
  one option either; if two different tick-manip techniques both cover a
  segment, both are shown. What it does do is keep the two intensities from
  being mixed into the same list (see the note above) — one is shown at a
  time, by design, not as a limitation.
- `PathStep` itself changed shape to support this: every step (not just
  TRAIN_SKILL) now carries a `List<Option>`, with the single-item case
  (one option) used for ACQUIRE_ITEM/KILL_BOSS/DO_ACTIVITY/INFO steps so
  there's one consistent shape for the panel to render rather than two
  parallel step representations.

## A plan you can narrow down, not just read

Showing every viable method per segment is right as *data* and wrong as a
default *view*: a Hunter 63-99 plan is a dozen brackets deep, and at five
options each it becomes a wall of text you scroll past rather than a plan you
follow. The panel now folds it:

- **Steps start collapsed** on their top-rated option, with the count of what
  is folded away always visible (`Show 4 other methods`). Nothing is hidden —
  the alternatives are one click off, and the planner still hands the panel
  every one of them.
- **Clicking an option chooses it.** The step collapses to that method with a
  green check, and the link becomes `Change method (4 others)`.
- **A choice carries across brackets.** Choices are remembered by option
  title, not by step, so picking Hunter rumours once collapses every later
  bracket that still offers it. The bracket where it stops being available
  re-opens the choice by itself — which is the moment a player actually wants
  to be asked again, and is why this is keyed on the method rather than on
  the step it was picked in.
- `SkillPathPlanner` no longer writes `(choose one)` into a step title.
  Whether a choice is still open depends on what the player has picked, which
  only the panel knows; baked into the title, a collapsed step went on saying
  "choose one" after they had chosen.

Choices live in the panel for the session. They are deliberately not written
to config yet — worth doing, but it needs a key that survives the option
label changing, which the current title-based one does not.

## Quest routes: a round trip out to Quest Helper and back

Some skills barely need grinding at the bottom. Runecraft 1–32 is covered
outright by Client of Kourend, The Ascent of Arceuus, Enter the Abyss, Temple
of the Eye, The Eyes of Glouphrie and The Slug Menace — so recommending
talisman tiaras there is recommending a grind the player can skip.

A training method may therefore carry a `quests` list and no `xpPerHour`,
because "do these six quests" is not an hourly rate. The panel names them and
points at Quest Helper, which walks the player through each quest *and its own
requirements*; they come back here to pick the path up afterwards. That round
trip is the intended shape of the whole plugin — we map the route, they do the
content elsewhere, they return for the next leg.

**A shortcut is shown, not preferred.** Training methods are this plugin's own
contribution and stay the headline of every bracket; the quest route sits
underneath as a visible alternative. Getting this wrong is easy in both
directions, and both were tried:

- Sorting rate-less methods *last* (the original order) buried the quest route
  under the grind, and since steps collapse to their top option, the plugin
  recommended talisman tiaras while hiding the fact that quests skip the
  bracket entirely.
- Sorting them *first* fixed that and broke the opposite way: the quest route
  became the headline for its whole range, so every plan opened by telling the
  player to go and quest, with the training method folded away behind a click.
  That turns "here is a shortcut" into "leave this plugin".

The resolution is plain xp/hr order in the planner, with the panel rendering
any quest route alongside the top method while a step is still undecided.
Once the player picks something, their choice stands alone — deciding for
them in either direction is the thing to avoid, not one particular direction.

**A quest route is spelled out once per plan.** It spans a whole early range,
so it is an option in every segment inside it — four, for Runecraft 1–32.
Printing its note, its six quest names and its Quest Helper pointer under
each one rebuilt exactly the wall of text the collapsing exists to prevent.
Later segments show a single line referring back.

## The sidebar spends its space on the plan

Two sections used to sit under the planner, each a list of activity cards
whose only action was opening the wiki — the exact round trip this plugin
exists to remove.

- **"Available now" is gone.** It cost a screen of height to offer links the
  player could get from the plan itself. `update()` now takes one list instead
  of two, and the plugin no longer asks the suggestion engine for it.
- **"Almost there" stayed, rewired.** It is the one place the panel volunteers
  something you didn't ask for, so the information was worth keeping — it was
  just wired to the wrong verb. Clicking a card now plans the path to that
  activity and selects it in the Activity dropdown, so the controls agree with
  what is on screen rather than a plan appearing from nowhere. Deleting it
  would have thrown away the suggestion for the sake of the bad link.

The skill dropdown also reads `Hunter` rather than `HUNTER` now. That is a
renderer change only: the values stay uppercase because that is how RuneLite's
`Skill` enum names them and what `PlayerState` is keyed on, and title-casing
the value itself would quietly break every skill lookup in the plugin.

## Two ways in: "I know what I want" and "I don't know what to do"

The sidebar opened straight onto three dropdowns, which answers *what do I
want* and has nothing at all to say to the more common *I don't know what to
do tonight*. The player who asked for this put it plainly: *"I struggled many
times in finding something to do and this perhaps gives that idea"*.

So the panel now opens on a fork. **Plan a path** is everything that was there
before. **Surprise me** rolls one thing you can already do, with a row of mood
filters (Anything · Quests · Bosses · Diaries · Minigames · Skilling), a
`Roll again`, and `Plan it →` which drops the full route underneath the roll.

Two details that decide whether it feels broken:

- **The pool is what you can do right now.** `SuggestionEngine.getAvailableNow`
  already computed it for the old suggestion list — every requirement met,
  not already done — so a roll never offers something you can't start. Logged
  out there is no state to filter by, so it rolls from the whole catalogue and
  says so in the panel rather than sitting empty.
- **The mood filters wrap.** Six of them in a link row walked straight off the
  right edge of a 190px sidebar — a link row lays its children out
  horizontally and never wraps — so they sit three to a line.
- **The draw is weighted by priority, not flat.** Two thirds of the bundled
  activities are quests (168 of 256), so a flat draw would answer "do a quest"
  two times in three. Weighting by each activity's own priority keeps the long
  tail reachable while the notable content comes up more often. A roll also
  remembers its last six answers, so `Roll again` actually changes the answer —
  six and not more, because a narrow category filter can leave a pool only a
  few deep.

On looking players up by username: a hiscores lookup can see levels but not
quests, diaries or collection log, and inside a client we already read all of
it live. The lookup would be a worse version of what the plugin already has, so
the roll uses the live state and the username stays out of it.

## Owning one of something shouldn't make the question unaskable

An item goal subtracts what you already have, which is right — asking for 3 of
something you have 2 of is a one-item job. But it made "how do I get one of
these" unanswerable for anyone who already owns one: the plan came back
*Already done*, and the only way to see a route was to ask for two and read a
plan for the wrong quantity. In the player's words: *"it shouldn't already say I
have one there because then I always need to select minimal of 2 of said
item"*.

So counting what you own is now a stated choice rather than an assumption. The
item block carries a **Count what I already own** checkbox, on by default, and
a plan that came back complete only because of what's in the bank offers
**Plan it anyway, as if I had none** rather than ending there. The plan also
says what made it complete — *"You already have 1, counting your bank,
inventory and gear"* — since "Already done" on its own reads like the plugin
has no route rather than like the item is sitting in your bank. That matters
twice over, because the ownership read can be wrong: the bank snapshot is
whatever the player last opened.

## How the pointer at another plugin actually works

Three states, worded for what the player has:

| | |
|---|---|
| Installed and on | "Quest Helper has the walkthrough for this quest." Plain text, no link — telling someone to install a plugin that is running in the same sidebar is the kind of thing that makes a plugin feel like it isn't paying attention. |
| Installed, switched off | "Quest Helper is installed but switched off — turn it on for step-by-step help." **Clicking it enables the plugin**, off the EDT, and the panel redraws into the first state. |
| Not installed | "Install Quest Helper from the Plugin Hub for step-by-step help ↗", opening `runelite.net/plugin-hub/show/<id>`. |

The middle one used to be a dead-end sentence telling the player to go and do
something the panel could do itself. It is the only thing Next Step does *to*
another plugin, it happens on a click of a line that says so, and a plugin that
refuses to start says so rather than offering the same dead link again.

**What is not possible:** opening another plugin's side panel. `ClientToolbar`
can open a `NavigationButton`, but only the plugin that built one has a
reference to it — there is no registry to look another plugin's up in. So the
handoff ends at "it's installed and ready", and the player clicks its icon.

Detection stays dependency-free: `PluginLookup.match` takes the descriptor
names and class names of the installed plugins and returns an index, so Next
Step never compiles against Quest Helper and runs identically without it. It
is a pure function in its own class because it is the part that can be wrong
invisibly — and was. The class-name fallback used to test for a hardcoded
`com.questhelper` package, so *every* lookup answered "installed" as long as
Quest Helper was there; asking whether Zulrah Helper was installed said yes.
That was caught by chance, in conversation. `PluginLookupTest` now covers it.

## The thing you can click is in a box

Every line in this panel was the same flat column of text, and the only thing
separating a method you could pick from the sentence describing it was a 12px
indent. Four treatments were drawn at the real sidebar width before any of it
was built — hairlines as they were, a bordered card, a left rule, an inset
well — and the bordered card won: a fill one step off the background
(`#2F2D2B`), a 1px edge, 9px of padding, 6px between boxes. A chosen option is
edged in green instead of grey, so a decision shows in the shape of the panel
and not only in the tick on its title.

The box is not decoration, it is the answer to "what can I click": option
boxes hold the things that respond to a click, and the step caption, the step
title and the "change method" link stay outside them. The two options on the
opening screen get the same box for the same reason — there is nothing else
on that screen to tell them apart from the sentence under each.

One trap worth recording, because it is invisible until the text is wrong:
Swing does not wrap a label, so this panel computes a wrap width itself and
builds each line as an HTML table at that width. A box drawn around that text
has to be subtracted from the width or every line inside one runs under its
right edge. `cardInset` is that subtraction, set while a box is being filled.

## The footer sank to the bottom, the hard way

The licence credit sat directly under whatever was on screen, which on a fresh
login is almost nothing — so four lines of attribution arrived immediately
under "Almost there" and read as the answer to the question the player had just
asked. It belongs at the bottom of the panel.

The obvious way to do that hangs the client. `Scrollable.getScrollableTracksViewportHeight()`
returning true while the content is shorter than the viewport stretches the view
so glue can take the slack — and stretching it can make the vertical scrollbar
appear, which takes width away, which is what this panel wraps its text against,
which makes the text taller, which means it no longer fits, which turns tracking
off, which hides the scrollbar. Swing revalidates forever and the panel never
paints. It was caught here because the offline render stopped completing.

So the gap is measured instead: viewport height minus what the content comes to
without the spacer, floored at zero, ignored when it changes by less than 4px,
recomputed when the viewport resizes and after each render. A hairline above it
marks it off as the edge of the panel rather than one more thing to read.

Checking it needed a change to the diagnostics too. `panelshot` built the panel,
clicked through it and photographed it in a single pass on the event thread,
which means nothing the panel schedules for itself — a resize listener, an
`invokeLater` — had run yet. It now builds in one pass and captures in a
second, with the queue drained in between, and the footer shows where it will
really be.

## "Where" is half an answer: what to take comes with it

Three reports, one shape:

- Rolling "Pet snakeling (Zulrah)" and planning it said Zulrah and stopped,
  while picking Zulrah off the activity list gave four kits and seven supply
  lines.
- Asking for an Ancestral robe top said Chambers of Xeric and stopped.
- Asking for 99 Attack said "Maniacal monkeys" and stopped — the one thing a
  player standing in a bank is not asking.

All three ended at the place and left the player to go to the wiki for the
inventory, which is the single thing this plugin exists to stop. They are fixed
in three layers, all feeding the same box:

| | |
|---|---|
| An activity that is a *reason* to fight | `"preparationFrom": "pvm_zulrah"` on the collection log slot. Resolved once at load, never at render, so a reference that no longer resolves is a line in the log at startup instead of a blank space in the panel. |
| An item that drops from a fight | `"preparationFrom"` on the item source. Its `detail` already said "Chambers of Xeric" in prose, but prose is not a reference: "Smoke devils" is the Thermonuclear smoke devil and "Cyclopes in the Warriors' Guild" is not any activity's name, so matching on it would work for some rows and silently fail for others. 19 of the 35 item sources now point at a fight. |
| A training method | `gear` and `supplies` on the method itself, carried into the step's option and rendered inside its box. Recorded on the lowest bracket of a method and shared up the rest at load, exactly as its note already was. |

The heading says whose gear it is — "What to bring to Zulrah" — because a
player who asked for a pet and was handed a blowpipe and anti-venom is owed the
word Zulrah.

Writing the kits exposed the gap underneath: the Fight Caves, the Warriors'
Guild and four other minigames had no preparation at all, which is why Fire cape
and Dragon defender had nothing to borrow. They have kits now. The ones still
bare are the drops with no activity behind them at all — Lizardman shamans,
Dagannoth Kings, the Wilderness bosses — and those need an activity written
before they can have gear.

`iconcoverage` measures the training kits as well as the boss setups now: 762
of 882 lines resolve to at least one picture, 654 are replaced by pictures
outright. That is a floor — it runs against the offline fallback index, and a
client resolves the tradeable half against proper display names.

## It turned out you can open another plugin's panel

This was recorded as impossible, twice: `ClientToolbar` can open a
`NavigationButton`, but only the plugin that built one holds a reference to it,
and there is no registry to look another plugin's up in.

There is no registry, but there is a set. The client keeps the sidebar's
entries, so Next Step reads them reflectively, matches on the tooltip, and
`ClientToolbar.openPanel` does the rest. "Quest Helper has the walkthrough for
this quest. Open it." is now one click, and the fourth state of the handoff.

Reflection into the client's own fields is a thing to be careful with rather
than proud of, so: every part of it is wrapped, a RuneLite release that renames
a field costs this feature and nothing else, and the line falls back to the
sentence it used to be. The matching — exact, then case-insensitive, then
prefix, in that order, because a loose match that beats an exact one opens the
wrong panel — is a pure function in `NavButtonLookup` with its own tests,
which is the same split `PluginLookup` got after its bug.

## The data stopped at the Sailing update

A player asked why the Woodcutting path never mentions ironwood. It did not,
and the reason turned out to be bigger than one tree: the content database was
written before Sailing existed, and three Woodcutting methods are gated behind
it. Ironwood (80 Woodcutting, 72 Sailing, Sunbleak Island), rosewood (92 / 79
Sailing, Drumstick Isle) and camphor (66, 45 Sailing and Troubled Tortugans
started) were all simply absent, along with the engorged bloodwood tree. All
four are in now.

`Skill.SAILING` is in runelite-api and `NextStepPlugin` already walks
`Skill.values()`, so the player's live Sailing level is read today - but there
are **no Sailing training methods and no activity anywhere references Sailing**,
so the plugin cannot plan the 72 Sailing that ironwood needs. Requirements like
that live in a method's note for now, which is how sulliuscep's Bone Voyage and
bloodwood's The Blood Moon Rises are handled - neither of which the data
mentioned either until this pass.

Two corrections fell out of checking the rest: sulliuscep's "~102k at 99 with a
crystal axe" is the *dragon* axe figure, and bloodwood yields sap into buckets
rather than logs, so "the logs sell well" was wrong twice over.

## Attention is not intensity, and not risk

The same player then said the thing that mattered: bloodwood is the best and
also exhausting, while ironwood gives a steady rate for far less effort. The
panel had no way to say so. `Intensity` is a two-value enum - NORMAL or
TICK_MANIPULATION - and the wiki classes bloodwood as the fastest Woodcutting
that is *not* tick manipulation, so bloodwood was correctly NORMAL and sat
beside an ironwood tree you click once every four minutes as though the only
difference were the xp.

So there is a third axis, `TrainingMethod.Attention`, labelled in the card as
`Constant input` or `Nearly AFK`. It is modelled on `Risk.PVP` rather than on
`Intensity`, deliberately: a real cost, decision-changing, invisible in an
xp/hr figure, recorded as data and labelled rather than left for the player to
already know. It does **not** re-rank anything - the planner still sorts by
xp/hr and never prunes - because hiding the fastest method is not an
improvement on failing to describe it.

Three details worth keeping:

- **Unset is not ORDINARY.** A method with no judgement has not been assessed,
  and printing "ordinary" over it would be inventing a fact. The getter returns
  null and the panel prints nothing.
- **Tick-manipulation methods must leave it unset.** They already carry a label;
  two tags saying the same thing is noise. The generator asserts it and
  `ContentDatabaseTest` checks the shipped file.
- **It is populated skill by skill.** Woodcutting is judged end to end and a
  test keeps it that way, because a *partially* judged skill is the dangerous
  state: an unlabelled method next to labelled ones reads as "ordinary".

## Wintertodt named the minigame and said nothing about warm clothing

`TrainingMethod.gear`, `TrainingMethod.supplies`, `inheritPreparation` and
`PathStep.Option.withPreparation` were all implemented. Nothing called
`withPreparation`, and **not one of the 183 methods carried gear or supplies** -
the whole mechanism was dead code. The README said "planning 99 Attack gives
you the inventory for maniacal monkeys", which was never true as shipped.

Wintertodt is the clear case: it is a Firemaking method *and* a minigame whose
entry already lists four warm-clothing slots and a hammer. Copying that into
methods.json would have meant two copies of one answer, so a method can now
name an `activity` to borrow its kit from, exactly as `Activity.preparationFrom`
lets a collection log slot borrow a boss's. Guardians of the Rift was the other
match.

The borrow happens inside `load()`, which now takes the activity list, rather
than in a second call a caller has to remember - six places build this database
and forgetting the second call is invisible: the plan still renders, the gear is
simply gone. That is the bug that was already there.

## One link was answering two questions

Thieving from 55 printed five near-identical blackjacking cards in a row, with
Rogues' Castle and Pyramid Plunder somewhere underneath them. The planner was
right - the brackets genuinely differ, because Knights of Ardougne's rate climbs
through eight rows - but "Show 5 level brackets, 4 other methods" made one link
answer two unrelated questions, and the bracket half buried the other.

They are separate links now. "Show 4 other ways to train this" merges each
alternative across the whole run the same way the headline already was, so
Pyramid Plunder appears **once**, captioned `Covers 91 to 99`, with its rate
range and its note - no bracket repetition to read past. The arithmetic that
only the headline used is now a shared `mergeAcross`, which also taught it to
sum shopping lists over a run instead of taking the first bracket's.

## How many do I actually have to buy

A plan that says "9.2 hours at 1.3M xp/hr" tells you the time and not the cost,
and the division from one to the other is exactly what people were leaving the
client to do in a wiki tab. A method can now record the xp of **one action** and
what that action consumes, and the panel pictures the result with the count
under the icon: 99 Prayer from 70 is 23,423 superior dragon bones.

Two things this got right only after a test said otherwise:

- **Round up to whole actions before applying the per-action quantity.** A
  redwood shield takes two logs; 8.3 shields' worth of xp needs 9 shields and
  therefore 18 logs, not the 17 that falls out of rounding 16.6 at the end.
  Half a shield is not a shield.
- **Never abbreviate a count.** Everywhere else the panel rounds xp to "12.3M",
  because nobody needs the digits. "23k superior dragon bones" is not a number
  you can take to the Grand Exchange.

Only methods naming one concrete item carry a list. `"Dragonhide bodies"` and
`"Cutting gems (sapphire through diamond)"` name a *class*, so there is nothing
to count - and checking them turned up a separate accuracy bug: both quote the
rate of the best material in the class from the bottom of the range, so the
panel claims 313k/hr Crafting from level 63 when black hides need 84. Splitting
them per material fixes the count and the rate together. Also corrected while
checking: a yew longbow (u) needs 70 Fletching, not the 50 we had, and a redwood
shield 92, not 90.

## The generators had drifted, and following the instructions would have deleted work

Before adding items it was worth checking that `gen_data.py` still produced
what ships, because `tools/README.md` tells the next person to regenerate
rather than hand-edit. It did not. Regenerating would have deleted:

- `setups`, `supplies` and `strategyUrl` for **seven minigames**, Wintertodt's
  warm clothing among them - the very kit that had just been wired through to
  the Firemaking path;
- `preparationFrom` on **five collection log slots** and **19 item sources**,
  which is how a twisted bow knows to show you the Chambers of Xeric's setup.

None of it was in the generator. All of it had been hand-edited into the
generated JSON at some point, against this project's own instruction, and the
instruction is the right one - so the generator was taught the data rather than
the instruction being softened. The tables were extracted from the shipped
files programmatically rather than retyped, and the test is simple: run
`gen_data.py`, and `git diff` must be empty. It is.

That property is worth more than the data it protects. It is the difference
between "the generator is how you change this" being true and being a comment.

## 35 item sources, and a dropdown that was going to get worse

The item goal was a `JComboBox` over 35 items. Both halves of that were a
problem: the list was thin, and the control gets worse with every entry added,
which is precisely backwards for a content database meant to grow.

The control first. `SearchPicker` is a text field with its matches underneath,
collapsed at rest so it reads as "this is your choice" and expanding while you
type. The ranking is in `NameSearch`, kept pure and unit-tested because the
behaviour that matters is small and specific: every whitespace-separated term
must appear, so "drag cl" finds Dragon claws; a prefix of the whole name beats
a word start beats a match anywhere; punctuation is ignored on both sides,
because nobody types the apostrophe in "Seers' ring". Two bugs only showed up
in a rendered screenshot - a blank query was being ranked, so the picker opened
on whichever name was shortest rather than first; and clicking the field left
the chosen name in it, so typing "drag" after "Fire cape" produced "Fire
capedrag" and no matches.

Then the data: **35 item sources to 110**. Raids uniques (Chambers, Theatre,
Tombs), the God Wars drop tables at their real 1/381 and 1/508, Zulrah's
jewels, Vorkath, Cerberus's crystals and the boots made from them, Barrows
weapons, slayer drops, skilling unlocks, and the zenyte jewellery. 68 of them
borrow a fight's kit, so asking for Osmumten's fang answers "what do I take to
the Tombs of Amascut?" without a word of new gear data being written.

Two rules held while writing them:

- **No id from memory.** `./gradlew itemid` reads RuneLite's own `ItemID`
  constants and prints every match with its id. `ContentDatabaseTest` then
  checks all 110 shipped ids against those constants and against the display
  name they claim, so an id pointing at a different real item fails the build.
  Two ids typed from memory in the first pass were wrong, and a wrong id is
  invisible - nothing throws, the player just sees the wrong picture.
- **No invented drop rate.** `estimatedKc` is omitted wherever the number is
  not something to state with a straight face: Barrows, where the rate moves
  with how many brothers you kill, and the dragon harpoon. A missing estimate
  reads as "we are not saying". An invented one reads as fact.

## Goals that are not one skill

Two goals the panel could not be asked: "I want 80+ in everything", and "I want
2000 total". Both were answerable one skill at a time, which means doing the
interesting part - working out *which* skills - by hand.

**Base stats** is the simple one: find the skills below the floor, plan each,
cheapest first. Cheapest, not lowest, because the point of the order is to get
skills over the line and xp is what that costs - Runecraft 60 to 80 is less
work than Agility 50 to 80 even though Agility is further behind.

**Total level** is the one with a real decision in it. The rule is: take the
cheapest next level, over and over, until you have enough. That is not a
heuristic - because each skill's levels get dearer as it climbs, repeatedly
taking the cheapest available level also gives the cheapest *set* of that many
levels, and no arrangement beats it.

Three things came out of building it:

- **Levels alone were not enough.** PlayerState tracked level but not xp, and
  "level 62" is anywhere from the start of the bracket to one xp short of the
  end. Comparing the next level in 23 skills against each other on that basis
  is guesswork with arithmetic on top, so `getSkillXp` went in and the plugin
  now reads `client.getSkillExperience` alongside the level.
- **Hitpoints counts but cannot be planned.** It is in the total, and its one
  entry in methods.json has no rate and says why: it rises out of combat xp. A
  plan reading "Hitpoints 70 to 73" would be telling someone to go and do
  something that does not exist, so it is excluded from both goals.
- **Sailing broke the greedy, and the fix was almost wrong twice.** Sailing's
  early levels are the cheapest in the game, so the first version took all
  twelve levels from it and returned a plan with no steps at all - there is no
  Sailing data to turn into steps. The obvious fix, "only consider skills with
  an xp/hr", then quietly dropped Slayer and Farming, which are rate-less *on
  purpose* because Slayer comes a task at a time and Farming a run at a time.
  The test is "has any method at all". Sailing is still counted in the total
  and the plan says why no levels were taken there.

## Still to do before the hub PR

Everything mechanical is done and committed. What is left needs a person:

1. **Run it in a real client.** Nothing in this repository has ever been loaded
   by RuneLite. Every check so far is an offline render (`paneltext`,
   `panelshot`), which catches wrong text and broken layout and cannot catch a
   plugin that fails to load, a nav button that never appears, or a varbit that
   reads differently in a live session. `./gradlew run` side-loads it. This is
   the highest-value item on the list by a distance.
2. **Take a screenshot** once it is running, for the README. An offline render
   is the wrong thing to publish: the item icons come from the client's
   `ItemManager`, so they are missing outside a client, and the picture would
   undersell the panel while looking like a photograph of it.
3. **Create the public GitHub repository and push.** The repository must be
   public for the hub to build it.
4. **Ask the OSRS Wiki Discord** (Bucket channel, contact named on
   `RuneScape:Bucket`) to confirm the attribution approach and how they would
   like it phrased. The licensing note further down this file set this as a
   pre-submission step and it has not been done. Costs nothing, removes the
   ambiguity.
5. **Open the hub PR**: fork `runelite/plugin-hub`, add a file under `plugins/`
   containing `repository=` (the HTTPS clone URL) and `commit=` (the full
   40-character hash), push to the fork, open the PR against master, then watch
   both CI checks. Each later push needs `commit=` updated.

One thing a reviewer may stop on, and it is better to have an answer ready than
to be surprised: the Quest Helper handoff reaches into the client's own fields
by reflection to find another plugin's sidebar button. The hub's README does not
forbid reflection, but it does say that if compliance is hard for them to verify
they will not merge. Every part of it is wrapped, so a RuneLite release that
renames a field costs that one feature and nothing else, and the line falls back
to the plain sentence it used to be. If a reviewer objects, dropping back to the
non-clickable sentence is a small, clean retreat.

## The sources are pure ASCII, because the hub replaces build.gradle

The plugin hub builds a submission in one of two modes. `build=gradle` uses
your own build file; `build=standard` replaces `build.gradle` and
`settings.gradle` with the hub's own, which is what buys the "expedited
review" their README offers for a plugin with no custom dependencies. We want
expedited, and we have no dependencies, so: standard.

The catch is that our `build.gradle` carries this line, and standard mode takes
it away:

```groovy
options.encoding = 'UTF-8'
```

Without it javac falls back to the platform default charset. On a machine where
that is not UTF-8, every em dash in a string literal is decoded as two
characters of garbage, and the panel renders mojibake to a real player. The
hub's replacement build file is not published anywhere in their repository, so
there is no way to look up whether it sets the encoding. Unknowable, and the
failure mode is silent and user-visible.

So the question was turned into one that has no answer to look up: a `\uXXXX`
escape is decoded by javac itself, before the parser sees it, and means the
same character under every encoding. All 139 non-ASCII characters came out of
the Java sources — 37 in string literals became their own escapes, and 102 em
dashes in comments became plain hyphens, since a comment full of escapes is a
comment nobody reads.

Two things made this safe to do mechanically rather than by hand:

- The conversion is semantics-preserving *by construction* for literals: the
  escape denotes the identical character.
- And it was checked rather than assumed. The 79 compiled `.class` files were
  hashed before and after: **byte-for-byte identical**. Then the project was
  recompiled with `options.encoding = 'US-ASCII'` — the exact scenario feared —
  and the class files were identical again. Before the conversion that build
  would have produced garbage; now encoding cannot change what the panel says.

`asciiCheck` runs as part of `./gradlew build` and fails with the file and line
if a non-ASCII character ever comes back. It was tested by planting one.

## The settings that did nothing

Auditing the plugin before publishing turned up something worse than any
missing repository file: of the six settings in the config panel, **five were
never read by any code**. Four `show...` toggles that claimed to filter the
suggestion lists, and a "Use Hiscores as fallback" switch.

The Hiscores one was the serious one. Its description read "Query the OSRS
Hiscores API for KC/CA data not yet cached locally (requires network access)",
it defaulted to **on**, and there is no network code anywhere in this project —
no `URL`, no `HttpClient`, nothing. So it advertised network access this plugin
has never made, to a player reading the settings panel and to a hub reviewer
reading the submission, and the review notes further up this file told a future
me to make a point of that fallback in the PR description. It is deleted.

The other four were wired up rather than deleted, because the panel was already
promising the behaviour and the data supports it in one line: an `Activity` has
a `Category`, so hiding one is a filter. It is applied in `SuggestionEngine`
rather than in the panel, so that an empty list stays honest — a player who
switched quests off should be told there is nothing left to do, not shown a
count including the things being hidden from them. Only the four categories
with a switch can be hidden; MINIGAME, SKILLING, COMBAT_ACHIEVEMENT and
CLUE_SCROLL have no setting, so they always show, and there is a test that says
so. Every default is unchanged, so the plugin behaves exactly as it did.

The general lesson is worth keeping: a dead config option is not a cosmetic
problem. It is the UI making a promise the code does not keep, and nothing in a
build or a test suite will ever catch it.

## What the repository needed before it could be a repository

It was not under version control at all. The pre-publish pass:

| | |
|---|---|
| `.gitignore` | `git add .` would otherwise have committed `build/` (1.4 MB), `.gradle/` (1.1 MB) and a stray `.pyc` into the first commit. |
| `.gitattributes` | Committing `gradlew` from Windows can store it with CRLF, which fails on Linux with a baffling "bad interpreter". |
| `LICENSE` | BSD 2-Clause, the licence the hub's own setup steps point you at. Kept as the bare canonical text so GitHub detects it. |
| `NOTICE.md` | The wiki data is CC BY-NC-SA 3.0 and the code is BSD. Keeping that split explicit is the point; see the licensing note further down this file for the reasoning, which has not changed. |
| `settings.gradle` | Absent, so the project was named after its directory — which is the doubled `next-step-plugin/next-step-plugin`. |
| `runelite-plugin.properties` | `author` was still `YourNameHere`. Added `version` and `build`. |
| Root `icon.png` | The hub lists a plugin with an icon of at most 48x72 at the repository root. This is the same 16x16 nav art scaled 3x by whole pixels through `tools/MakeIcon.java`, not a redraw, so the listing and the sidebar are recognisably one icon. Regenerating the 16x16 produced a byte-identical file, which is the proof the generator still matches what is committed. |
| `README.md` | Was 1,560 lines of this development log, titled "scaffold". Someone landing on the repository needs the plugin explained in a screenful; the log moved here, to `DEVLOG.md`. |
| `mockito-core` | Declared as a test dependency and used by exactly zero tests. The hub asks you to justify every dependency; an unused one is a question you do not need to be asked. |

## Gear as pictures, not just nine item names

A boss's "what to bring" list was nine item names in a row, and a loadout is a
thing players recognise by sight. Each setup now renders a strip of item icons
above its text, six to a row at sidebar width, each hovering to its item name.

Getting there means reading the prose: the gear lines in `activities.json` were
written to be read, not parsed — `Neck: rancour, torture, blood fury`,
`Head/body/legs: Masori (f), Masori, Armadyl`, `8-10 prayer potions (4)`. That
is the right way round, so `ItemTextParser` reads them rather than asking the
data to become a list of item ids. Two things make it tractable: the lines name
their slot often enough to disambiguate shorthand, and a slot prefix naming
several slots means the option is a *set* and expands into one lookup per slot
(so `Head/body/legs: Masori (f)` becomes three pictures of a real kit, not one
arbitrarily chosen helmet).

The parser is deliberately conservative, because a wrong icon beside a boss
setup is worse than no icon:

- every word of a phrase has to appear in the item's name, so "Masori body"
  cannot land on Masori chaps;
- a one-word option with **no slot named** resolves to nothing at all — bare
  "crystal" is a key, a pickaxe and a pair of boots, and guessing is worse than
  silence;
- between equally valid matches the shorter name wins (the plainer item), and
  between names of the same length the bigger dose does, since a guide that says
  "prayer potions" without a number means full ones;
- trailing prose is cut rather than searched: `4+ cooked karambwan for combo
  eating` looks up cooked karambwan.

The text always stays underneath, so anything that doesn't resolve — "skill
cape", "Best pickaxe you can wield", "40 Prayer for Protect from Magic" — costs
nothing. Icons exist only inside a running client, which makes the feature hard
to judge from outside one, so `./gradlew iconcoverage` stands RuneLite's
`ItemID` constants in for the real index and reports what every bundled line
would resolve to. That proxy currently reaches **73% of the 436 gear and supply
lines**, and it is a floor rather than a measurement: constant names lose the
brackets around variants and run dose numbers into the word, so some of the
misses it lists do resolve in a client.

`ItemTextParserTest` is where the guessing is held to account, and the cases
that must come back *empty* matter as much as the ones that must resolve.

### Why half the gear had no picture: RuneLite's search is tradeables only

`ItemManager.search` walks the Grand Exchange price map. Nothing untradeable is
in it — void, barrows gloves, an infernal cape, a slayer helmet — and the
sharpest case is a charged weapon, because the charged **scythe of vitur**
cannot be traded and the only scythe in the price list is "Scythe of vitur
(uncharged)". A best-in-slot melee setup with no scythe in it reads as broken.

Two fixes, both needed:

- **`ItemNameIndex`**, a full name-to-id index built by reflection over
  RuneLite's `ItemID` constants — no client, no network, available in tests and
  in the offline diagnostics. A lookup tries the real item index first, for its
  proper display names, and falls back to this one, which has coarser names
  (`MASORI_BODY_F`, `PRAYER_POTION4`) but all of them. The constants are read
  back as "masori body (f)" and "prayer potion(4)", and the matcher is lenient
  enough to absorb the rest.
- **An unloaded variant is a last resort, not a rejection.** `(uncharged)`,
  `(empty)` and `(u)` used to be rejected outright alongside `(broken)` and
  placeholders. They are the same object with nothing in it, and the picture is
  the same weapon, so they are now taken when nothing better matches and passed
  over when something does.

`iconcoverage` runs against that same fallback index, so what it reports is
what the panel can reach at worst; in a client the tradeable half additionally
resolves against proper display names.

## "You already meet every requirement" is not an answer

A plan that ends there stops exactly where it became useful. The next
question is always *so what do I take?*, and answering it with a wiki link
sends the player out of the sidebar to find out — which is the back-and-forth
this plugin exists to remove.

An Activity can therefore carry `setups` (named kits and their items),
`supplies`, a `strategyUrl` and a `helperPlugin`, and the panel renders a
**What to bring** block both when requirements are already met and at the end
of a full plan.

- **Budget kits are listed first, deliberately.** Someone who has only just
  met the requirements is not holding a twisted bow, and the wiki's
  recommended-equipment tables are best-in-slot by default. A panel that names
  only BiS is no use to the player who most needs it, so each boss lists an
  entry-level kit before the maxed one.
- **Items are joined into a paragraph per kit**, not one slot per line: eleven
  slots across four kits is forty-odd lines in a 225px column. The player is
  filling an inventory, not auditing a slot table.
- **The helper-plugin pointer is generic now.** `helperPointer(name, …)` looks
  up any plugin by its `PluginDescriptor` name, so Zulrah Helper gets the same
  treatment Quest Helper does — "installed and will help", "installed but
  switched off", or a Plugin Hub link — with no build dependency on any of them.
- **The wiki link stays, last.** It is the place to go for depth the panel
  shouldn't try to hold, not the answer to the question the panel was asked.

All 18 PVM activities carry this now. Two shape decisions worth recording:

- **God Wars Dungeon became four activities**, one per boss. The rooms have
  different entry requirements (70 Strength, 70 Ranged, 70 Agility, 70
  Hitpoints), different killcount and completely different gear, so a single
  "God Wars Dungeon bosses" row could not say anything specific enough to act
  on. Each now also names the item that gets you through the door — a hammer
  for Graardor, a mithril grapple for Kree'arra, two ropes for Zilyana — and
  the god item that stops the bodyguards attacking on the way in.
- **Raid kits are written as best-to-worst rows**, matching how the wiki's
  equipment tables read left to right, with a closing line saying so.
  Everything on a row is doable, so a player can scan along it to the first
  thing they own rather than being shown one unreachable kit. Chambers of
  Xeric adds the caveat that gear beyond the general table depends on which
  rooms the raid rolls.

### …and it is where the handoff was missing

A rolled suggestion always lands in this branch, because the roll only offers
things whose requirements are already met. So "Surprise me" would answer
*Lumbridge & Draynor Hard Diary*, the player would click **Plan it**, and the
whole response was one wiki link — with Quest Helper, which has that diary's
entire task list, sitting unmentioned in the same sidebar. The branch now names
it, in the same three states as everywhere else.

That it took a roll to surface this is the point: the branch that fires when
everything is already in place is the easiest one to leave half-finished,
because it is the hardest one to reach while testing.

## Quests are a signpost, not a picker

168 of the 256 activities are quests. In one alphabetical dropdown they
drowned every boss, diary, raid and minigame the picker exists to offer —
and picking a quest *as a goal* is the question Quest Helper answers better
than any path could, since it already lists what you can start and walks you
through it.

So the Activity picker filters `Category.QUEST` out — 88 entries instead of
256 — and quests get their own short section beside the other goal pickers:
a line of explanation and the usual installed-aware Quest Helper pointer.

What this does **not** change is quests as prerequisites. When a quest stands
between the player and something they did ask for, it is still named in the
plan, in order, in its own `[Quests]` block. That is the half of the job
Quest Helper doesn't do, and it stays here.

The suggestion cards under "Almost there" can still surface a quest and still
plan a route to it when clicked. That is deliberate and not an oversight: the
route to a quest — which skills, which earlier quests — is this plugin's
work, and only the walkthrough is the handoff.

## The route is ours; the content is Quest Helper's

This plugin's value is making the **path toward** a piece of content clear —
which quests, diary tiers and skill levels a goal needs, and in what order —
because that is the part that otherwise costs a player a long session of
reading wiki pages. Guiding them through the content once they arrive is not
its job. Quest Helper is a large, mature plugin that already does that
properly, and it ships helper packages for quests, achievement diaries,
miniquests and combat tasks, so a second and worse walkthrough helps nobody.

- `PathStep.Type.DO_QUEST` and `DO_DIARY` are split out from `DO_ACTIVITY`.
  The planner already emits prerequisites contiguously (the resolver walks the
  activity chain before expanding standalone requirements), so the panel
  gathers a run of one type into a single numbered block: a plain bulleted
  list of names, each clickable through to its wiki page. A Kingdom Divided's
  six prerequisite quests went from six numbered steps with a category line
  and a wiki link each to eight lines total.
- `PathStep.isTarget()` marks the one step that *is* the goal. Without it the
  destination gets swept into the "needed first" list above it — asking for
  A Tail of Two Cats would have listed three quests needed before A Tail of
  Two Cats. A target quest or diary instead renders as an ordinary step with
  the Quest Helper pointer under it, which is exactly the handoff point: the
  plan has got you to the content, and the content is Quest Helper's.
- The pointer underneath is worded from what is actually installed, via
  `PluginManager.getPlugins()` and the `PluginDescriptor` name: "Quest Helper
  has the walkthrough for each" when it's installed and on, "installed but
  switched off" when it isn't enabled, and a clickable Plugin Hub link when
  it's absent. Telling someone to install a plugin that's already running in
  the same sidebar is the kind of thing that makes a plugin feel like it
  isn't paying attention.
- **No compile-time dependency on Quest Helper**, deliberately. The lookup is
  by descriptor name (with a `com.questhelper` package check for forks that
  rename themselves), so Next Step builds and runs identically whether or not
  Quest Helper is present, and nothing breaks if their internals change.

The same reasoning should apply before adding anything that overlaps an
established plugin: list it, link it, or point at it rather than rebuild it.

## Why the notes are short

A 240px column at 12px holds about 34 characters a line. Comfortable reading
is 45-75, the sidebar cannot get wider, and **Swing's HTML renderer ignores
`line-height`** — setting it to 140% changed the rendered height by exactly
zero pixels, so extra leading is not available either. The only lever left is
putting fewer words on each line.

Two changes did that:

- **The time estimate left the prose.** It used to be glued on the end of the
  note, so every detail line ended "...but are slower than kebbits — ~3 hrs at
  160k xp/hr": three unrelated facts in one five-line paragraph, with the one
  most players were scanning for buried in the middle of it. It is now
  `PathStep.Option.meta`, rendered as its own tracked `~3 HRS · 160K XP/HR`
  line directly under the method name.
- **The notes themselves were cut.** 19 of them predated the panel getting
  this narrow. The Wilderness ones were the worst offenders because they
  described the Wilderness, which the amber tag above them now says on its
  own — so they only have to state what it costs you. The longest note went
  from 319 characters to 107, and all but one are now under 95.

Two things that bit while doing it, both worth not repeating:

- A note keyed on `(skill, name)` lands on **every bracket of a method**, so
  rewriting the Knights of Ardougne note put the same paragraph on all nine of
  its brackets. A bracketed method is one method: the note belongs on the first
  bracket only.
- The repeat test must **not** include the time estimate. It differs for every
  segment, so counting it meant the prose was never a repeat and printed in
  full under each bracket. The key is title + note + quests; the estimate and
  the risk tags render every time, because the estimate is the part that
  actually changed and a Wilderness warning is not something to suppress as a
  duplicate.

Hunter 1-85 went from 2697px to 2357px with no information removed.

## Two voices: a serif to navigate by, a sans to read

The panel read flat, and the reason was one typeface doing every job: Dialog
sans at 11, 12 and 13px with nothing between plain and bold, in pure white on
grey. Nothing on screen said "this is a heading" except a single point of size
and a bold weight.

Four treatments were mocked at the real 240px width
([canvas](https://claude.ai/artifact/Pt3WQm7BYPqva8bfYgbtYQ)) and the serif one
was chosen:

| | |
|---|---|
| Goal, step titles, method names, section headings | Georgia 16 / 14 / 15 |
| Notes, links, blurbs, the attribution | Segoe UI 12 |
| Step captions, rate lines, tags, slot labels | Segoe UI Semibold 10, tracked 0.1 |

Georgia and Segoe UI ship with Windows, which is what makes this safe: `installed()`
picks the first family the machine actually has (Georgia → Noto Serif → DejaVu
Serif → the logical serif) rather than naming a font and letting Java silently
substitute Dialog, which is how a panel ends up looking identical everywhere
regardless of what it asked for.

Three things changed with it, all from reading it at size:

- **Pure white became a warm off-white** (`#F1EDE6`). White at 13px on this grey
  is glare, and it left nowhere above the body text for the eye to go.
- **The small grey text was too weak** — the one real legibility complaint.
  Notes went `#C0C0C0` at 11px → `#C6C0B5` at **12px**, and the uppercase micro
  labels went `#C8C8C8` plain → `#ADA69C` **semibold**. Tracking alone was never
  going to fix 10px all-caps in grey; weight did. Links sit at `#B9B2A8`,
  deliberately above the note grey, because a control fainter than the prose
  around it reads as disabled.
- **The last of RuneLite's pixel font left the panel.** The game face is built
  for the game viewport; as a section heading or a field caption above a serif
  plan it was the loudest thing on screen. Those are Georgia and tracked micro
  labels now.

## The suggestion cards stopped being cards

The "almost there" list was the one thing left in the sidebar drawing chrome
around its content — a filled `DARKER_GRAY` box per entry, with a hover that
changed the whole box. Fine when it sat at the bottom of a wall of text;
impossible to miss once it moved up under the new opening screen, next to steps
that use nothing but a hairline.

Each entry now reads exactly like a step: a rule, a tracked caption, a serif
name, with the hover on the name rather than a filled panel. Same three parts
in the same order, so the eye learns one pattern instead of two.

## Reading the plan as text instead of pixels

`./gradlew paneltext --args="skill:THIEVING:99 THIEVING=76"` prints what the
panel renders, in order, as text. A PNG is the right check for spacing and the
wrong one for structure: working out from pixels whether eight level brackets
collapsed into one step means counting headings in an image. It drives the panel
too — `pick=Pickpocketing+Knights+of+Ardougne` pre-chooses a method,
`click=Show+3+level+brackets` fires a link, `own=13576x1` puts an item in the
bank — so the views a player reaches by clicking can be diffed rather than
eyeballed.

## Reading the plan at sidebar width

The plan body renders in the platform UI font rather than RuneLite's bundled
RuneScape face. That font is a pixel design meant for the game viewport and
for short labels; the plan is dense multi-line prose in a 225px column, and
at that size it smears. The detail line under each option was the worst case
— the smallest pixel font, at `0x808080` on a dark background — and it is the
most-read text in the panel. Body text is now white, detail text `0xC0C0C0`,
and both are sans-serif. The surrounding RuneLite chrome (section headers,
the goal inputs) keeps the game font, so the panel still looks native.

## Licensing note on wiki-derived data

The OSRS Wiki's text (including what the Bucket API exposes) is **CC
BY-NC-SA 3.0** (confirmed via `meta.runescape.wiki/w/Meta:Copyrights`).
Practically, for this project:

- **Attribution is required, and cheap — and is now actually in the plugin.**
  The panel carries a permanent footer crediting the Old School RuneScape
  Wiki, naming CC BY-NC-SA 3.0 and linking it, stating plainly that this
  plugin owns none of the content, and disclaiming any affiliation with
  Jagex. The same wording is in `runelite-plugin.properties`, so it shows on
  the Plugin Hub listing too. Saying it once, visibly, is the point — the
  per-entry `wikiUrl` links are navigation, not attribution, and a licence
  note that lives only in a README nobody opens protects nobody.
- **We own none of it.** Every xp rate, requirement, drop estimate and quest
  chain in `activities.json`, `methods.json` and `item-sources.json` is a
  fact read off the wiki. The structure and the planner are ours; the content
  is not, and the plugin should never imply otherwise.
- **NonCommercial** is very likely satisfied by a free, unmonetized Plugin
  Hub plugin. Revisit this only if the plugin is ever monetized directly
  (ads, paid tier) — not before.
- **ShareAlike** binds republishing/modifying wiki *pages*; extracting bare
  facts (a skill requirement, a recipe's ingredients, a drop rate) into
  structured JSON is a different kind of reuse than mirroring an article,
  and the Bucket API's own stated purpose ("so external tools don't need to
  scrape wiki pages") signals the wiki's maintainers expect and support
  this. `methods.json`'s `notes` field should stay a short paraphrase in
  our own words rather than lifted guide prose, both as the more cautious
  reading of this clause for prose specifically and as ordinary good
  practice.
- Before an actual Plugin Hub submission (not before — no need to block
  development on this), send one message in the OSRS Wiki Discord's Bucket
  channel (contact named on `RuneScape:Bucket`) confirming this approach
  and how they'd like attribution phrased. Costs nothing, removes all
  ambiguity for a public release. QuestPath's own PR shows the same
  instinct — it explicitly matched its upstream source's license rather
  than assuming reuse was fine by default.

## Done while waiting on the Discord reply

Work that doesn't depend on the licensing/Bucket answer:

- **OR-group requirements** (`Requirement.Type.ANY_OF`, with an `anyOf` list
  of child requirements) — added ahead of time because the
  `achievement_requirement` bucket's requirement trees already use exactly
  this shape (`{"type":"or","units":[...]}`), so the model is ready the
  moment real data starts flowing in rather than needing a rework then.
  `RequirementEvaluator` treats it as met if any child is met.
  `PrerequisiteResolver` passes it through as a standalone requirement (same
  as a bare skill/KC/QP gate — it isn't itself a chainable Activity), and
  `PathPlanner` renders it as an explicit multi-option choice rather than
  silently picking one branch — same "don't collapse a real choice"
  philosophy as the training-method alternatives. See `unlock_warriors_guild`
  in `activities.json` for a worked (deliberately simplified — see its
  description field) example.
- **Combined-stat requirements are now supported too**
  (`Requirement.Type.COMBINED_SKILL_LEVEL`, value = comma-separated skill
  names, threshold = the combined minimum). `unlock_warriors_guild` now
  models the real, accurate gate — 99 Attack, 99 Strength, OR 130 combined —
  instead of the simplified two-branch placeholder from before. Deliberately
  *not* decomposed into per-skill training steps the way a plain
  `SKILL_LEVEL` requirement is: raising Attack vs Strength vs some split of
  both are all valid ways to close a combined gap, and there's no basis
  here to prefer one split over another without an explicit player
  preference this scaffold doesn't collect — so it's surfaced as
  information (current combined total vs. target) rather than a forced
  plan.
- **methods.json expanded** to Woodcutting and Fishing (8 skills total now),
  including one more real tick-manipulation example (Barbarian tick fishing)
  to keep that side of the data growing too. This file was never blocked by
  the Discord question in the first place — it's hand-curated regardless.

## Fixed: missing sidebar icon

`NextStepPlugin.startUp()` loads `/com/nextstep/icon.png` for the
`NavigationButton` — that file didn't exist anywhere in the scaffold until
now, which would have thrown/returned null the moment the plugin actually
loaded in RuneLite (a bug that only shows up at runtime, not by reading the
code). Added a minimal 16x16 placeholder so the plugin actually starts;
swap it for real artwork before a real release.

## Unit tests added

`src/test/java/com/nextstep/engine/` now covers the engine layer end to end
— `RequirementEvaluatorTest`, `SuggestionEngineTest`, `SkillPathPlannerTest`,
`PrerequisiteResolverTest`, and `PathPlannerTest`. All of it is pure Java
with hand-built fixtures (`PlayerState`, `Activity`, `Requirement`,
`TrainingMethod`, `ItemSource` all now have proper constructors for this,
not just Gson-only no-arg ones) — no RuneLite client, no mocking needed.

**These have not been executed** — this sandbox has no network access to
pull the Gradle/RuneLite dependencies needed to run `./gradlew test`. They
were written and manually traced for correctness (see the reasoning in this
conversation for `SkillPathPlannerTest`'s segment-boundary math and
`PrerequisiteResolverTest`'s circular-reference case) but haven't compiled
or run anywhere. **Running them for real is the first thing to do** once
this is in an environment with network access.

One real behavior the tests surfaced while writing them, worth knowing
before it looks like a bug: a `SKILL_LEVEL` requirement with **no** bundled
training-method data **and no authored `hint`** produces zero visible steps
in the plan — it only shows up as a warning (e.g. the Herblore requirement
inside the Zamorak brew crafting test). This is intentional — the
alternative would be a step that just repeats the bare number with nothing
useful to add — but it means a step count can be smaller than expected
whenever `methods.json` has a real coverage gap. `PathPlannerTest`'s
`craftedItemRecursesThroughIngredients` test documents this exact case.

## Picking this up in Claude Code

This whole scaffold was built without the ability to actually run `gradle`
(no network access in this environment). If you're opening this in Claude
Code with normal network access, the highest-value first moves are, in order:

1. `./gradlew test` — first real compile of everything, including whether
   the constructor/field wiring across `Activity`/`Requirement`/
   `TrainingMethod`/`ItemSource` actually lines up the way it's assumed to
   here. Fix whatever breaks; report back what broke, since that's useful
   signal about where this hand-written code was wrong.
2. `./gradlew build` — full build once tests pass.
3. `./gradlew run` (per RuneLite's own dev-mode convention) to actually load
   the plugin in a real client and click through the panel by hand — no
   amount of code review substitutes for actually seeing the "Available
   now" list populate and running a "Plan path" lookup live.
4. Everything in this README's other sections (Bucket-derived data
   generation, the Discord licensing question, methods.json/item-sources.json
   coverage) is unaffected by any of this and can continue in parallel.

## First real build: it compiles, all 35 tests pass

Answering step 1 of the section above. The scaffold was written blind, so the
honest expectation was that the constructor/field wiring across
`Activity`/`Requirement`/`TrainingMethod`/`ItemSource` would not line up. It
did. Nothing broke — `./gradlew test` compiled main and test sources against
RuneLite client 1.12.39 (resolved from `latest.release`) and ran green:

| Test class | Tests |
| --- | --- |
| `PathPlannerTest` | 7 |
| `PrerequisiteResolverTest` | 6 |
| `RequirementEvaluatorTest` | 8 |
| `SkillPathPlannerTest` | 8 |
| `SuggestionEngineTest` | 6 |

35 total, 0 failures, 0 errors. `./gradlew build` also succeeds and produces
`build/libs/next-step-plugin.jar`.

Caveat on how much that proves: these are engine tests over hand-built
`PlayerState` fixtures. They exercise the resolver, planner and evaluator
logic, but nothing here touches `NextStepPlugin`/`NextStepPanel` against a
live `Client`. A green suite means the data model is self-consistent, not
that the plugin behaves correctly in a client. Step 3 below is still the
real test.

Three things had to be fixed or added along the way:

- **No Gradle wrapper existed.** The repo had `build.gradle` but no
  `gradlew`, `gradlew.bat` or `gradle/wrapper/`, so the README's own
  instructions could not run. Generated at Gradle 8.10; these are committed
  now.
- **`Skill.OVERALL` is deprecated** in current RuneLite. It is still returned
  by `Skill.values()`, so `buildPlayerState()` still has to skip it — the
  guard now compares `skill.name()` against `"OVERALL"` instead, which drops
  the deprecated reference and survives the constant eventually being
  removed. (Unrelated but worth knowing: `Skill.values()` now includes
  `SAILING`.)
- **`sourceCompatibility`/`targetCompatibility` at project level** used the
  deprecated `JavaPluginConvention` and would fail on Gradle 9. Moved into a
  `java { }` block.

The build is now warning-free apart from one environmental note: Gradle is
being run on JDK 11, and Gradle 9 will require JDK 17+ to *execute* (projects
can still target 11 via toolchains). Not urgent, but it is what will break
first on a Gradle upgrade.

### Step 3 is wired up but needs a human

`./gradlew run` did not exist either. There is now a `run` task plus
`src/test/java/com/nextstep/NextStepPluginTest.java`, which is RuneLite's
standard dev-mode launcher — a `main()` that calls
`ExternalPluginManager.loadBuiltin(NextStepPlugin.class)` and then
`RuneLite.main(args)`. It is deliberately not a unit test; Gradle's test
detection ignores it because it has no `@Test` methods.

It compiles and the task resolves, but actually running it opens a real
client and requires a game login, so the click-through — watching "Available
now" populate and running a "Plan path" lookup live — is a keyboard-and-eyes
job that has not been done yet. That remains the highest-value unknown.

## Fixed: the panel was unusable in a real client

First hands-on session in a dev client turned up three problems. All three are
fixed; the panel now renders correctly at the real sidebar width.

### The sidebar is 225px and nothing respected that

Controls were oversized and the panel scrolled horizontally. Causes, in order
of how much damage they did:

- Nothing had a maximum size. In a `BoxLayout`, a component with no cap takes
  whatever height is going spare, and reports whatever preferred width its
  content wants — a `JComboBox` full of long activity names happily asked for
  ~400px and dragged the whole panel sideways.
- Mixed `alignmentX`. `JPanel` defaults to centre (0.5), `JLabel` to left
  (0.0). Mixing them in one `BoxLayout` column makes Swing offset components
  against each other horizontally.
- The scrolled content was a plain `JPanel`, so the viewport was willing to
  scroll sideways to reach it. It is now a `Scrollable` that reports
  `getScrollableTracksViewportWidth() == true`, which forces it to the
  viewport width, and horizontal scrolling is switched off outright.
- `ActivityCard` put the name and the category side by side and pinned itself
  to 60px tall. They are stacked now and the height is whatever the content
  needs.

### "Plan path" appeared to do nothing

It was never a planning bug. The planner was producing full routes the whole
time — `./gradlew plandiag` prints them, and every activity in the database
resolves to between 2 and 11 steps. The steps were being added to the results
container and then laid out somewhere the user could not see, so the only
thing that showed was the goal title.

Text was also being clipped on the right, and the cause is worth writing down
because the obvious fix does not work: **`<html><body style='width:180px'>`
does not constrain a `JLabel`.** Swing treats that CSS width as advisory and
still reports a preferred width roughly 45px larger, so every line overflowed
the sidebar and lost its tail. A one-cell table (`<table width='180'>`) is
honoured exactly, and that is what `wrapped()` emits. The wrap width itself is
now measured from the live viewport instead of computed from panel constants,
since border, scrollbar and look-and-feel insets all take a cut.

### Mojibake

`sourceCompatibility` was set but the compiler encoding was not, so javac used
the platform default (windows-1252 on this machine) and every non-ASCII
character in the sources rendered as mojibake — the ellipsis in "Plan a path
to…" came out as `toâ€¦`, and the `→` in "Magic 1 → 55" came out as `?`. Fixed
with `options.encoding = 'UTF-8'`, which RuneLite's own example plugin sets
for exactly this reason.

### Verifying panel changes without logging in

`./gradlew panelshot --args="241 <output>.png [activityId]"` renders the panel
offline at real sidebar width, optionally clicking "Plan path" for a given
activity first, and writes a PNG. It also prints the panel's preferred width
so overflow shows up as a number rather than something you have to spot by
eye. `./gradlew plandiag` dumps what the planner returns for every activity.
Both live in `src/test/java/com/nextstep/diag/` and are not part of the
shipped jar.

### Icon

Replaced. The old one read as a woodcutting axe; it is now three ascending
steps with a forward arrow, drawn as pixel art at 16x16 rather than rendered
with antialiasing, which turns to mush at that size on a dark sidebar.

## Where the plan actually comes from

Two inputs, and it is worth being precise about which is which, because the
limits of the plugin are almost entirely the limits of the second one.

### 1. Live state read from the client

`NextStepPlugin.buildPlayerState()` rebuilds a `PlayerState` snapshot every 50
ticks (~30s) on the client thread:

| Field | Source | Status |
| --- | --- | --- |
| Skill levels | `client.getRealSkillLevel(skill)` for every skill | working |
| Completed quests | `Quest.getState(client) == FINISHED` | working |
| Diary tiers | `DiaryTracker.readInto(client, state)`, via varbits | working |
| Combat level | `client.getLocalPlayer().getCombatLevel()` | working |
| Quest points | — | **always 0**, see below |
| Boss KC | — | **not read** |
| Collection log | — | **not read** |
| Bank / inventory | — | **not read** |

The gaps are load-bearing, not cosmetic. Quest points are hardcoded to `0`,
so any `QUEST_POINTS` requirement is permanently unmet and will always show
up as a step even on a maxed account. Boss KC and collection log slots cannot
be evaluated at all. Nothing reads your bank, so an item plan always assumes
you own none of the ingredients.

### 2. Three bundled JSON files

This is the content database, and it is currently tiny:

- `activities.json` — **256** activities. Each has `requirements`, and this is
  what makes the graph: a `QUEST_COMPLETE` or `DIARY_COMPLETE` requirement
  names another activity in the same file, so the resolver can recurse. PVM
  entries additionally carry `setups`, `supplies`, `strategyUrl` and a
  `helperPlugin`.
- `methods.json` — **176** training methods across 23 skills, each with
  `skill`, `minLevel`, `maxLevel`, `xpPerHour` and optional notes,
  `intensity` and `risk`.
- `item-sources.json` — **5** items.

Everything the panel says is derived from those two inputs and nothing else.
There are no network calls, no wiki scraping at runtime, and no hiscores
lookup.

### How a path gets built

- **Activity goals.** `PrerequisiteResolver` walks the requirement graph
  backwards from the target, skipping any requirement already satisfied by
  your live state — which is why two accounts asking for the same thing get
  different plans. Quest and diary requirements recurse into their own
  activities. A requirement naming something absent from `activities.json` is
  reported as an unresolved warning rather than silently dropped.
- **Skill goals.** `SkillPathPlanner` cuts the level range at every method
  boundary, then lists every method covering each segment sorted by xp/hr,
  never pruning to a single "best". `XpTable` supplies the standard OSRS
  experience curve, so each segment states its xp cost and a time estimate at
  each method's rate.
- **Item goals.** `PathPlanner.planItem` resolves a source recursively,
  expanding `CRAFT` recipes into their ingredients until everything bottoms
  out in a buy/shop/drop leaf, with cycle detection.

### What this means in practice

- xp/hr figures are hand-entered averages from the wiki, not measurements of
  you, and they go stale as the game changes — the whole table was
  re-derived once, after Hunter turned out to be understating its headline
  method by more than half. Time estimates inherit that error. Within one
  bracket the figures are meant to describe the rate **at the level where
  you'd start the method**, not its level-99 ceiling — quoting the ceiling makes a method look better than
  it will be for the player actually reading the step, and a method whose
  rate jumps partway through (extra traps, a diary unlock) should say so in
  its notes instead.
- Drop estimates (`estimatedKc`) are rough averages. "~500 attempts" is not a
  rate you can plan around.
- An item source can carry only **one** prerequisite requirement, so Twisted
  bow lists a Ranged benchmark for raid entry and puts the rest in a hint.
  Expressing "all of these at once" needs a model change.
- With 11 activities and 5 items, most things a player would search for are
  simply not in the database yet. That is the single biggest limit on how
  useful this is, and it is content work rather than code work.

## Fixed: three things that looked broken but were mostly thin output

- **An activity you already qualify for showed a one-item plan.** Zulrah with
  the stats and quests already done rendered as "1. Start learning Zulrah",
  which reads like a failure. `isAlreadyDone` only returns true for things you
  *complete* (quests, diaries, CA tiers, collection log slots); a boss or
  minigame is never "done", so it fell through to a bare target step. `Path`
  now carries `requirementsAlreadyMet` and the panel says so explicitly.
- **Skill plans stated a rate but not a cost.** "Nightmare Zone, ~45000 xp/hr"
  does not answer how long the grind is. Steps now read
  `Attack 75 → 99 · 11.8M xp` with `~263 hrs at 45,000 xp/hr` per method.
  `XpTable` is verified against the known curve (83 / 1,154 / 101,333 /
  737,627 / 6,517,253 / 13,034,431).
- **The item field rejected anything but an exact id.** Typing "Twisted Bow"
  produced "no source data" because lookup only uppercased — it never mapped
  the space to an underscore, and Twisted bow was not in the file anyway. The
  field is now a dropdown of known items (you cannot ask for something
  unsupported), lookup normalises punctuation and spacing, and Twisted bow
  was added as a Chambers of Xeric drop. Any source can now gate on a
  requirement, not just crafting recipes.

Smaller fixes alongside: numbers were formatted in the machine's locale, so
xp read as `11,8M` next to `45,000`; single-option steps printed their own
title twice; and drop steps said "Kill Chambers of Xeric", now
"[Drop] Twisted bow from Chambers of Xeric".

## Content database expansion, bank reading, and a diary bug

### The database is no longer a toy

| File | Before | After |
| --- | --- | --- |
| `activities.json` | 11 | **186** |
| `item-sources.json` | 5 | **35** |

Provenance matters more than the count here:

- **Skill, quest-point and combat-level requirements are wiki-derived**, taken
  from the OSRS Wiki's consolidated `Quests/Skill requirements` table rather
  than typed from memory.
- **Quest-to-quest prerequisite links are hand-entered.** The wiki does not
  tabulate them anywhere fetchable, so the ~80 links in `QUEST_PREREQS` are
  the part a human should review. They cover the well-known chains (the whole
  Dragon Slayer II tree, elf series, Myreque series, Fremennik series, RFD).
- **Every `gameItemId` was read out of RuneLite's own `ItemID` class**, not
  recalled. Worth doing: two of the ids I would have written from memory were
  wrong (ancestral top is 21021, trident of the seas is 11907).
- **Drop estimates are rough averages** and are labelled as such in the UI.

Dragon Slayer II now resolves to a 74-step plan from a fresh account, which is
the behaviour the whole prerequisite resolver existed for and could never
demonstrate with 11 activities.

**Achievement diaries were deliberately left alone.** The wiki's diary page
only publishes aggregate maxima across all twelve regions, not per-region
per-tier requirements, and attaching "Fishing 96" to every elite diary would
be worse than having no diary data. Doing this properly needs 48 individual
page reads. That is the obvious next batch of content work.

### Content errors now fail the build

`ContentDatabaseTest` checks that every `QUEST_COMPLETE` names a real quest,
every `DIARY_COMPLETE` names a real diary tier, every skill name and level is
valid, every craft ingredient resolves, every item carries a usable
`gameItemId`, and ids are unique. This matters because the failure mode is
silent: a requirement naming a missing quest doesn't crash, it just quietly
turns an eight-step chain into a three-step one. Content changes far more
often than code here, so the build should be what notices. 42 tests total.

### Bank, inventory and equipment

`ItemTracker` reads all three item containers, which is what lets the planner
subtract what you already own instead of assuming an empty bank, and is the
only way to know what gear someone actually has.

The three containers are not equally available, and the difference is real
rather than a RuneLite limitation:

- **Equipment and inventory** stream continuously while logged in.
- **The bank** is only sent to the client when the player opens it. Until
  then the data is not client-side at all. So the bank is a snapshot from the
  last time it was opened, persisted to config so it survives logout instead
  of resetting to "you own nothing" every login.

Because of that, `PlayerState.isBankSnapshotAvailable()` exists and item plans
say "Bank contents unknown — open your bank once" rather than confidently
telling you to buy something already sitting in your bank.

A new `ITEM_OWNED` requirement type lets content gate on owning or wearing a
specific item, so gear requirements can be expressed rather than assumed.

### DiaryTracker never worked

It shipped with every varbit id set to `-1` and a comment saying to fill them
in, and the loop skipped every region — so diary completion was never read,
and the earlier claim in this README that diaries were "working" was wrong.
It also assumed each region packed four tiers into one varbit as a bitmask.
RuneLite exposes a separate varbit per region per tier, so there is no bitmask
and no placeholders: `Varbits.DIARY_ARDOUGNE_EASY` and friends are used
directly. Karamja is the one exception — its easy/medium/hard varbits are
progress counters where 2 means complete, not 0/1 flags.

## Diaries, collection log, combat achievements, and quest points

### Quest points were always readable

`buildPlayerState()` hardcoded quest points to `0` with a TODO saying the
`Quest` enum doesn't expose each quest's reward QP. That's true, but beside
the point: the game already keeps a running total in a var player, and
RuneLite exposes it as `VarPlayer.QUEST_POINTS` (101). One line reads it.
Until now every `QUEST_POINTS` requirement was permanently unmet, which is
why "32 Quest Points" showed up as an outstanding step even on accounts with
hundreds.

### Achievement diaries: all 48 tiers

Taken from each region's own wiki page, which does publish per-tier skill and
quest requirements — unlike the summary `Achievement Diary` page, which only
has aggregate maxima across all twelve regions and would have attached
"Fishing 96" to every elite tier.

Diary activity ids are `REGION_TIER` (`VARROCK_EASY`), matching exactly what
`DiaryTracker` writes into `PlayerState`, so completion reads across cleanly.

Two honest caveats:

- The wiki lists tier requirements **cumulatively** — a Hard entry repeats
  Medium's skills. That's kept as-is, since it is what you need in hand to
  finish that tier.
- Some entries are marked "(started)" or "Partial completion of", meaning you
  only need to have *begun* that quest. The requirement model has no way to
  express "begun but not finished", so those became full quest requirements.
  Over-requiring beats dropping the step, but it is a known inaccuracy and the
  obvious reason to add a `QUEST_STARTED` requirement type later.

### Why the wiki rather than Quest Helper

Quest Helper does have this data, and it is a reasonable place to look. It is
a separate codebase under its own licence though, so lifting its tables means
complying with that licence on top of everything else. The wiki route reuses
the CC BY-NC-SA attribution approach this README already committed to for
`methods.json` and quest requirements, which keeps the project on one
licensing story instead of two. Worth revisiting only if a region's page turns
out to be unusable.

### Restored categories

Regenerating the database earlier silently dropped the collection log and
combat achievement entries. Both are back — six CA tiers and six collection
log goals. Note that neither can currently report as *already done*: nothing
populates `completedCombatAchievementTiers` or `collectionLogUnlocks` from the
client yet, so they can be planned toward but not ticked off. That is the same
class of gap quest points had, and is the next one worth closing.

| Category | Count |
| --- | --- |
| QUEST | 168 |
| DIARY | 48 |
| PVM | 15 |
| MINIGAME | 6 |
| COMBAT_ACHIEVEMENT | 6 |
| COLLECTION_LOG | 6 |
| SKILLING | 4 |
| **Total** | **253** |

All 42 tests pass, including the integrity checks — zero dangling quest or
diary references across 253 activities.

## Combat achievements: done. Collection log: possible, but different.

These two looked like the same gap. They are not.

### Combat achievements are just varbits

The game keeps one varbit per tier (`Varbits.COMBAT_ACHIEVEMENT_TIER_EASY`
through `..._GRANDMASTER`, 12863-12868) and the client holds them for the
whole session, so there is nothing to snapshot and nothing to scrape.
`CombatAchievementTracker` reads all six on each refresh. Like the Karamja
diary varbits these are progress counters rather than flags — 0 not started,
1 in progress, 2 complete — so completion is `>= 2`.

Tier keys are `CA_<TIER>`, matching both the activity ids and the value a
`COMBAT_ACHIEVEMENT_TIER` requirement uses, so "have I done this" and "does
this need that" agree on one spelling. (The javadoc previously said the
requirement value was a bare tier name like `GRANDMASTER`; nothing used it
yet, so it now matches the activity id instead.)

### The collection log has no varbit to read

`Varbits.COLLECTION_LOG_NOTIFICATION` is a settings toggle, not progress.
There are a few dozen `VarbitID.COLLECTION_ITEM_*` entries, but they cover a
scattered handful of items that needed special tracking, not the log.

What the log actually is: server-side data sent to the client only when the
player opens the collection log interface, one page at a time. The route other
plugins take is to hook `ScriptID.COLLECTION_DRAW_LIST` (2731) via
`ScriptPostFired` and read the item widgets off `InterfaceID.COLLECTION` (621)
as each page draws, then persist what was seen.

That is workable but its availability is materially worse than the bank:

- The bank fills in from **one** action — open the bank once and the whole
  thing arrives.
- The collection log fills in **per page**. A player who never opens the
  Bosses tab leaves that part permanently unknown, and there is no way to ask
  the server for it.

So the honest design is the same shape as the bank snapshot but with a wider
unknown: record pages as they are browsed, persist them, and have the panel
distinguish "you don't have this" from "never looked". Claiming a slot is
unobtained when the player simply hasn't opened that tab would be worse than
saying nothing.

Not implemented yet. It is a real feature rather than a one-line fix, and it
needs the "never looked" state carried through the model and into the UI to
be worth having.

## Every boss, and saying what to do (2026-11-03)

The rule this round was written down from the user: the plugin is for players
who do not know what to do, *including* things they qualified for long ago.
"You already meet every requirement" with nothing after it is a bug, not a
finished plan.

### What to do, not only whether you can

- A plan whose requirements are met now shows the activity's description
  before the kit. Birdhouse, herb and tree runs said nothing at all until
  this; they now carry the route, the patches or spots and what unlocks each,
  the level tiers, and an inventory. Tree runs are one run (regular, fruit and
  hardwood trees), as players actually do them.
- The 26 oldest bosses and minigames had one-line descriptions that only
  repeated a requirement. They were rewritten from each wiki page as where it
  is, how to get there, what you do and what it is for. Researching them
  turned up wrong facts in the old text (Barbarian Assault is not where Void
  comes from, Kree'arra is not Ranged only) and wrong gates in the data
  (Alchemical Hydra does not need A Kingdom Divided; the God Wars bosses do
  need Troll Stronghold and 60 Strength or Agility; Guardians of the Rift needs
  Temple of the Eye). `tools/activity_text.py` holds the new text.

### 67 new fights

`tools/boss_data.py`: every boss on the wiki's boss list that was missing, and
the combat money makers on the Money making guide that are not bosses
(Tormented Demons, demonic gorillas, wyverns and so on), each with hard
requirements, budget and best-in-slot kits and supplies. Researched in seven
parallel groups, one agent each, then a review pass over the ~2,000 new gear
lines for wrong pictures. `tools/boss_uniques.py` adds 129 of their unique drops
as item goals, with wiki drop rates, so "Venator shard" plans back to Phantom
Muspah.

### Suggested is not the same as allowed

25 of the new fights have no requirement at all, and suggestions were
"requirements met, sorted by priority", so a level 3 account was being told to
do the Inferno. Activities now carry `recommended` stats from the wiki
(`tools/recommended_data.py`). They gate suggestions only, never planning, and
being a few levels short puts a fight under "Almost there" with "Recommended 90
Ranged, you have 87". Wilderness fights are flagged, and a new setting hides
them.

### Quest data now comes from the wiki

`tools/audit_quests.py` reads every quest's infobox and writes
`tools/quest_wiki_data.py`, which `gen_data.py` applies over the hand-made
tables. The first run found about 45 quests with wrong prerequisites and 25
with missing or wrong skill levels. It also found that the Recipe for Disaster
subquests were named differently from RuneLite's `Quest` enum ("Freeing King
Awowogei" against "King Awowogei"), so the plugin could never see them as done
and every Monkey Madness II plan asked for Awowogei again.

### Icons

RuneLite's item search only knows tradeable items, and for an untradeable one
it offered a tradeable relative: the avernic defender's hilt, the dragon
defender's ornament kit, the uncharged scythe. The bundled table now decides and
the live search is the fallback. The parser also prefers an item named with the
very words written over one matched through a slot's other nouns, which fixed
"dragonfire shield" showing the ward and every "robe bottom" showing the top.

### Generator caught up

Several of this day's earlier changes (Last Man Standing, rooftop courses, the
Combat Achievement tier chain, the Barrows sets and the shop items) had been
made in the JSON directly, so regenerating would have deleted them. They are in
`gen_data.py` now, and regenerating reproduces the shipped files.

## Six things at once: yours, last time, kill counts, the task, effort, and the bill (2026-11-28)

Asked what a good next update would be, six ideas came out and the answer was
"all of them". They share a theme: each uses something the plugin already read
and did nothing with.

### The kit you own

`ITEM_OWNED` worked and nothing used it; the bank was read and only item goals
looked at it. A loadout now has a step in front of the written kits, *What you
own*: for each slot, the first option the player has, looking through the
family's kits best first (`Loadout.bestOwned`, pure and tested). It opens there
once it fills at least half the slots, and one step back from the best kit
otherwise - two slots out of eleven is a grid of empty boxes. Owned slots are
edged in the same green a chosen method gets, in every kit, and a slot's hover
marks which options are the player's.

Three things worth keeping:

- **Ownership is by base item.** Ids go through RuneLite's
  `ItemVariationMapping` on both sides, so a charged trident, a degraded Barrows
  helm and an ornamented whip all count as the item the setup names.
- **The plan is only redrawn when something drawn changed.** What a player owns
  changes every time they eat a shark. `GearView` remembers which ids the open
  plan asked about and what it was told, and a refresh that flips none of those
  answers redraws nothing.
- **No bank, no claims.** Until the bank has been opened once, "owned" is what
  is carried, and the plan says so in a line above the kit.

The loadout only draws inside a client, so no offline render covers it. The
selection logic is tested; the drawing was checked by hand in a client.

### Picking up where you left off

`Goal.encode()` and `decode()` turn a goal into one tab-separated line; the
plugin keeps it and the chosen method names per account. The opening screen
puts it on top with the next step named, replanned on each refresh so the line
follows progress. Deliberately a card to click and not a plan reopened for you:
the panel opening on last week's plan would be the panel deciding.

### Kill counts were already on disk

The plan was to map a varp per boss. RuneLite's Chat Commands plugin already
saves every count per account under the group `killcount`, keyed by the name in
the game's own message, so `KillCounts` reads those. The names differ in a
handful of places (the Inferno is counted under TzKal-Zuk, the Dagannoth Kings
are three counts) and that table is the whole of the work. A count is only
shown when there is one: no record means no message was seen, not no kills.
It turned out no activity in the data uses `BOSS_KC`, so gap 2 below was a
trap for the future more than a live bug.

### The Slayer task

Read the way RuneLite's Slayer plugin reads it: two varps and the game's own
task table for the name. `SlayerTasks` maps a task to the activities it can be
spent on, plain monster first and boss after, and `SlayerTasksTest` checks
every id against activities.json. A task with nothing in the database gets a
link to the wiki's page for it, which is honest about where this plugin's
knowledge ends: writing where-and-how for a hundred tasks is its own project.

### Effort, for every skill

Attention was judged for Woodcutting and Sailing only. It now covers all 207
methods, from a table in `gen_methods.py` that has to be complete: the script
stops on a method with no judgement. Most are ORDINARY and print nothing, which
is the point - the label is for the methods that are one extreme or the other.
The roll gained "something low-effort", which draws a nearly-AFK method the
player's levels allow and plans the skill with that method already picked.

### The shopping lists, and the bill

24 more methods carry a list, every xp value read off the wiki. Two were left
out because the wiki did not state the number needed: super antifires (bones
per potion) and gnome benches (not on the Construction page). Cooking has wine
only, because food burns and a count that ignores that leaves the player short.
Dragonhide bodies and cut gems became a row per material; the earlier note here
that the single rows quoted the best material's rate was wrong - they quoted the
*worst* one's, all the way up. Each list now ends in a total at Grand Exchange
prices, rounded, because a price moves by the hour.

The total broke the plan the first time it met a real client. RuneLite only
answers a price on the game thread, the panel asked from Swing's, and the error
landed part-way through drawing: 90 Prayer showed its first step and nothing
after it. No offline render could have caught it, since there is no item
manager outside a client. Prices are now fetched on the game thread and the
plan drawn again when they arrive, the way gear slots already were.

The owned loadout, the Slayer card and the kill counts were all checked in a
logged-in client the same day and were right.

## Five readers, and checking what they said (2026-11-29)

The plugin was read by five agents, each as a different player: someone who has
never played, a new player, a mid-level player back after five years, a
near-maxed main and a mid-game ironman. Each was given a concrete account and
went through what the panel renders for it (`paneltext`, plus a throwaway
harness that prints the real "can do now" and "almost there" lists, since
`paneltext start` feeds the panel a stub pool).

The useful lesson is about the method, not the findings: **the readers were
wrong often enough that nothing they said could be fixed unchecked.** Every
factual claim was looked up on the wiki before any data moved. Claims that did
not survive:

- Hallowed Sepulchre floors 4 and 5 "need 82 and 92". The wiki says 77 and 87,
  which is what `gen_methods.py` already had.
- Rooftop courses "need 10 Agility". Draynor is level 1.
- 2-tick harpooning "is not the fastest Fishing". The wiki says it is.

And the readers could not have known the Chambers of Xeric unique weights
changed in August 2026 (total weight 69 to 60). Their arithmetic for a twisted
bow was right for the old table.

### What was wrong, and is fixed

**Quest data.** `audit_quests.py` had never produced entries for most of the
Recipe for Disaster subquests, so the hand table stood: King Awowogei and Sir
Amik Varze required *the whole quest*, which requires them, and which put 175
quest points and fifteen quests in front of Monkey Madness II. Re-running the
audit fixed the chain from the wiki and added the two subquests that were
missing altogether (Mountain Dwarf, Wartface & Bentnoze). The audit also could
not read a requirement that is nothing but a link (`*[[Priest in Peril]]`, on
His Faithful Servants); it can now. Knight Waves Training Grounds is an activity
page with no requirements field, so its King's Ransom link is by hand in
`QUEST_PREREQS`.

**Raid drop estimates** were hand-entered and matched no points total or team
size. They are computed in `gen_data.py` now, from the reward chests' pages,
and each carries a note saying what it assumes: Chambers of Xeric at 30,000
points a raid, Theatre of Blood per deathless team, Nex per kill for the team.

**Methods.** Guardians of the Rift and the Ourania altar were one flat rate each
and are bracketed from the wiki's tables (Guardians at 88 Runecraft read 30k
where the table says 65k). Mahogany Homes was missing and is in, four tiers.
Kourend favour is gone from the notes. Calcified rocks are in Cam Torum and
give bone shards, not in Lovakengj feeding the Blast Mine. The Wilderness course
note says it takes 52 to enter. Several methods now say in their note what they
need (Dwarf Cannon, Desert Treasure I, Bone Voyage, Children of the Sun), which
is as far as that goes until a method can carry a real requirement.

**A plan no longer leads with a Wilderness method**, whatever its rate, and the
"Show Wilderness suggestions" setting now reaches skill plans: off, it drops
Wilderness methods unless nothing else covers the range. It had only ever
filtered the suggestion list. Herb runs no longer head 15-99 Farming over tree
runs; they tied (neither has an hourly rate) and the tie fell to whichever
unlocked first, so `methods.json` has an `alongside` flag for a method that
gives way in a tie.

**The item planner.**
- A requirement the player already meets is never a step. An either-or
  requirement was printed even with one option met, so a dragon defender opened
  on "Attack level 99" for an account with 145 Attack and Strength combined.
  Unmet, its options are listed nearest first with where the player stands.
- An item behind a quest or diary gets that quest's chain. It used to print
  "Complete Monkey Madness I" and stop, where an activity behind the same quest
  got everything under it.
- A quest reward names its quest and ends in collecting the item. Barrows
  gloves read "Complete quest for Barrows gloves".
- "Grand Exchange - Grand Exchange" for entries whose detail already says where
  to buy.

**Collection log goals went on being suggested for ever**, because nothing
fills `PlayerState`'s collection log fields. `CollectionLogOwnership` marks a
goal done when the player owns the item, or something only made from it. That
is proof one way only: sold the drop, or never opened the bank, and it is still
suggested.

**Kree'arra** was suggested to an account its own text said was not ready
("Recommended 80+ Ranged, Defence and Hitpoints", over data holding the 70s).
The data holds the 80s now.

**`paneltext click=`** crashed on every plan (it read the plan's field off the
panel), and an unknown goal id hung the tool instead of saying so. Both fixed;
all five readers had hit the first.

### What they said that is design, not error

Left alone at the time, for a decision rather than a fix. All eight were built
the same day; see the next section.

1. Every quest's description is the word "Quest", so a rolled quest shows a name
   and nothing else, and on a new account "Surprise me" is a quest 93% of the
   time. Quests have no recommended combat level either, so the guard that keeps
   a level 3 away from a fight never applies to one.
2. Nothing ranks within a category. Every boss is priority 6. Kill counts and
   Combat Achievement points are read and not used for it.
3. "Almost there" looks one requirement deep: one missing quest counts as close
   however far away that quest is.
4. A long plan has no summary, no "start here", and does not say which quest a
   training step is for.
5. Methods have no requirements of their own, so a default can need a quest the
   plan never mentions. The notes say so now; the plan still does not add it.
6. Quests cannot be picked as a goal.
7. No account type: nothing for ironmen (59 items have the Grand Exchange as
   their only source), nothing marking members' content.
8. Low-level methods name what to train on and not how to start.

## The eight design points, built (2026-11-29)

The eight things the readers raised that were design rather than error, taken
in one go. The numbers are theirs.

**1. A quest card says something.** Every quest's description was the word
"Quest". `audit_quests.py` already had each quest's wiki page cached for its
requirements; it now reads the rest of the infobox into `QUEST_INFO`: where the
quest starts, the wiki's difficulty and length, whether a free player can do
it, the combat level the wiki recommends (125 of the 187 have one) and the
hardest enemy the quest makes you kill. `gen_data.py` writes that as the
description, laid out a line each, and the recommended combat level goes in
`recommended`, which is the guard that already keeps a low account away from a
boss. A level 3 is no longer offered Dragon Slayer I. `howTo` shows a quest's
description in its plan, where it used to skip quests.

"Surprise me" drew from one pool weighted by priority, and on a new account
nearly everything in the pool is a quest. It draws the kind of thing first,
evenly from the kinds present, then one of that kind (`NowWhatPanel.pick`).

**2. Order within a category.** `SuggestionEngine.rankWithinCategory`: a fight
or minigame never done before one that has been, and among those the one that
asks most of the player first; quests easiest first by the wiki's grade; diary
tiers in tier order. The roll leans toward the front of that order, three to
one from first to last, and a rolled fight says whether the player has done it.

**3. "Almost there" looks at the quest.** One missing quest, diary tier or
Combat Achievement tier only counts as close when the player can start it now.
The line under it says so.

**4. A long plan opens with what is in it.** "In this plan: 4 skills to train
and 5 quests. Start at the top, with Agility 52 to 55." (`PlanView.summary`;
four steps or more, and not for a single skill's brackets.) A training step a
quest along the way asked for says "For The Dig Site" under its title:
`PrerequisiteChain.askedBy`, carried on `PathStep.neededFor`. Not said when the
asker is the goal, and dropped once that quest is finished.

**5. Methods carry what they need.** `requirements` on a training method, from
the `NEEDS` table in `gen_methods.py`: 32 methods, each with the sentence taken
back out of its note. A method the player cannot use yet sorts behind every one
they can and opens its note with "Needs Sins of the Father first." The plan
does not add the quest as a step; the method simply stops being the default
until it is done. Only quests that must be *finished* are in the table. One that
only has to be started stays in its note, for the reason in gap 5 below.
All of Herblore waits on Druidic Ritual.

**6. A quest can be the goal.** A search box, "Quest", at the foot of the goal
pickers. The 2026 decision to leave quests out ("Quests are a signpost, not a
picker", further up) was about the Activity dropdown drowning in them, and
that still holds: they are searched for, not listed. Quest Helper still gets
the walkthrough. What this adds is the question it does not answer, which is
what stands between the player and starting.

**7. Account type, read from the game.** No setting. `VarbitID.IRONMAN` above
zero is an ironman of some kind; an account is free to play with no membership
days (`VarPlayerID.ACCOUNT_CREDIT`) *and* on a free world, since either alone
proves nothing.
- An ironman is never told to buy on the Grand Exchange. The step reads "Get"
  and gives the entry's other source where it names one ("Dropped by the
  Corporeal Beast"); where it names none it says so and points at the wiki
  page. That is the honest limit: the 59 items with no other source recorded
  still have none recorded. Shopping lists read "Gather" and carry no price.
- A free account is offered only what is marked `freeToPlay`: the 22 free
  quests, Obor, Bryophyta and Last Man Standing. Its skill plans use free
  methods, and where a skill has none the members' ones are shown, marked
  "Members only." with one warning.
- The method table was the members' game, with nothing free past level 30 or
  40. 24 rows were added from the wiki's free-to-play guides. They are
  `freeOnly`: a member never sees them, because several quote a higher rate
  than the method a member is better sent to (yew logs against Wintertodt) and
  would have taken over the members' plans. `ContentDatabaseTest` checks every
  free skill has a free method at every level.

**8. The first method says how to start.** Seventeen level-1 methods have a
note saying where to go and where the tool comes from: the East Lumbridge
Swamp mine and the tutor who hands out a pickaxe, Turael in Burthorpe, the
estate agent and Amy for Mahogany Homes. Each line is from the wiki page for
the shop, tutor or guide it names.

### What a helper got wrong, again

The free-to-play facts were gathered by a second agent told to quote the wiki
line behind each one. It reported back, unprompted, three places where the
brief it was given was wrong: the Hunter guide starts with the Natural History
Quiz and not bird snares, Fletching and Thieving both lead with quests, and the
Farming guide's level 1 section is a list of links. The notes follow the wiki.

### Not done, and worth knowing

- Nothing here was run in a live client. The two values behind account type
  are read the way RuneLite documents them and have not been seen against a
  real ironman or a real free account. (2026-12-04: a free account on a free
  world was read as free to play in the dev client. Ironman is still unseen.)
- Ironman plans avoid the Grand Exchange in item steps only. A training
  method that assumes bought supplies still assumes them; it says "Gather"
  and leaves the gathering to the player.
- The melee and Woodcutting free-to-play guides give almost no hourly rates,
  so those rows have none and no time estimate.
- `paneltext` takes `ironman=1` and `f2p=1`, and a `quest_` id as an activity
  goal.

## A bought item says what it costs and how else to get it (2026-11-29)

Found in the live client the same day: "Buy 1x Ball of wool" said "Grand
Exchange - Strings an amulet" and stopped. No price, and nothing for the player
who would rather shear a sheep.

- A "Buy" step carries its item and count (`PathStep.buying`) and the plan
  prints the Grand Exchange price under it, through the same lookup the
  shopping lists use (`PlanView.priceLine`). Not shown to an ironman.
- 28 of the 59 bought items had no other source written down. `GE_HOW` in
  `gen_data.py` gives each one, from its wiki page, in the "Grand Exchange;
  or ..." form the ironman step already reads. So this also closes most of the
  ironman gap noted above: their step now names the sheep, the shop or the
  altar instead of pointing at the wiki. Soul runes are the one left without.
- The price line cannot be seen outside a client; `paneltext` has no prices.

## Started quests, quests behind methods, and supplies for ironmen (2026-12-04)

Four of the things left open after the eight design points.

**A quest that only has to be started.** `QUEST_STARTED`, met by a quest in
progress or finished (`PlayerState.isQuestStarted`; the plugin now records
`IN_PROGRESS` as well as `FINISHED`). The wiki's "(started)" on a diary
requirement becomes one: 19 requirements over 12 diary tiers, Fairytale II for
the fairy rings being the usual one. In a plan the quest is walked like any
other, since what a quest asks for is what it takes to begin it, and its step
reads "Start Icthlarin's Little Helper" with "Only has to be started, not
finished." under it. If anything else on the chain needs the whole quest, it is
an ordinary quest step. "(partial)" is further in than started, which the
client does not tell us, so those five stay full quest requirements. Two
methods use it too: Calcified rocks (Perilous Moons) and Camphor trees
(Troubled Tortugans).

**A quest every method waits on is a step.** A method behind a quest steps
aside for one the player can use. Where there was no such method, the plan
opened on one they could not use: all of Herblore before Druidic Ritual.
`PathPlanner.train` now puts what the leading method needs in front of the
range, once, with its own chain. A method that is merely faster and locked is
left as an alternative, and its box has a link, "Plan Sins of the Father",
that opens that quest's own plan.

Looking at every skill for a new account turned up the same hole twice more:
Ranged below 45 was a cannon or a crab, both behind quests, and Fishing 47 to
58 was drift nets behind Bone Voyage. The free-to-play rows cover both, and
were hidden from members. A member is now shown them wherever they could use
none of the members' methods (`SkillPathPlanner`), so those plans open on
chickens and fly fishing rather than on a quest.

**An ironman is told how to come by supplies.** Each thing a method uses up
carries a line from its wiki page (`GATHER` in `gen_methods.py`, 31 items):
"Superior dragon bones: Dropped by Vorkath every kill, and sometimes by frost
dragons." Shown under the list only for an ironman.

**"Item" over an item step.** The caption read "Get" above "Buy 1x Ball of
wool", two instructions for one step.

## The rest of the weak list (2026-12-04)

Done the same day, on top of the section above and shipped with it.

**A total level is a requirement.** `TOTAL_LEVEL`, every skill added up
(`PathPlanner.totalLevel`). Last Man Standing is the one user: the wiki's
"750 total and 30 Quest points, or 1,500 total" is written as 750, and either
30 Quest points or 1,500, which is the same thing and fits the one level of
either-or the model has. A plan towards it gets the plan a total level goal
gets, the cheapest next level each time. Casual games need nothing and pay
nothing, so the gate sits on the rewards, and the description says so.
Where a choice is between Quest points and levels, ten points count as one
level per skill, so 30 Quest points is offered ahead of 200 total levels.

**A quest can need another quest only started.** `audit_quests.py` now records
where the wiki's infobox says "Started": Recipe for Disaster and its Sir Amik
Varze part (Legends' Quest), The General's Shadow (Desert Treasure I) and
Dragon Slayer II (Barbarian Training). The last two words are generous: the
wiki means the pyre ship part begun, and Legends' Quest far enough to enter
the Kharazi Jungle, which the client cannot tell from "started". It is still
far closer than asking for the whole of either.

**"Surprise me" knows a quest in progress.** The panel is handed the started
quests as well as the finished ones, so a method that only needs a quest begun
is rolled for an account that has begun it.

**The collection log is listened to.** `CollectionLogReader`. Two things the
game says on its own: the chat line "New item added to your collection log:
..." as a drop lands, and script 4100, run once per obtained item with its id
when the log is searched (the reading WikiSync is built on). Either marks the
goal filled and saves it in the account's RuneLite profile, so the whip that
was sold and the pet left in the house stop being suggested. The plugin does
not open the log, press Search or run a script: it only hears a search the
player makes, or one another plugin makes for them. Not seen in a live client
yet. Ownership (`CollectionLogOwnership`) still covers everyone else.

**Two free-to-play rates.** The Woodcutting guide does have a table for
willows (20-28k at 30, 28-35k at 40, 34-45k at 60, 45-56k at 80), so the one
row is four, each at the bottom of its band. Body runes take the guide's 20k,
which is its figure with a skull sceptre, a Falador teleport and energy
potions; the note says running is slower. The free melee rows and Ranged
below 57 stay without a rate: the guides give none, and none is made up.

## Boss pets and milestones as collection log goals (2026-12-05)

Five collection log goals became 68: every boss pet on the wiki's pet table
(54 new, the Zulrah one was there) and nine unlocks with nothing random in
them (infernal cape, Dizana's quiver, rune defender, fighter torso, the three
void knight pieces, seed box, herb sack). The champion's cape was left out: it
takes ten scrolls at 1 in 5,000 each, which is not something to suggest.

**The goals are data now.** `tools/collection_data.py` holds them, and each
activity carries `logItems` (the log's own item id first, then every form of
it that proves the slot when owned), `logName` (what the game prints in "New
item added to your collection log: ...") and `logFrom` (the activity it comes
from). `CollectionLog` replaces the two classes that had the first five
written into them (`CollectionLogOwnership`, `CollectionLogReader`) and is
built from the activities at start-up. What is heard is saved as item ids;
the names the first version saved are still read.

**A pet asks what its boss asks.** Requirements, recommended stats, the
Wilderness mark and the free-to-play mark are copied from the source activity
in `gen_data.py`, and the plan shows the boss's kit (`preparationFrom`). The
description gives the wiki's rate in words, with the alternatives where there
are any (sacrificing loot at the Royal Titans, team size at the Nightmare).

**Order.** Within the category, a slot from somewhere the player already has
a kill count comes first: a pet is a reason to keep at a boss, not to learn
one. The category itself is still last in the list.

Pet names and ids come from each pet's own wiki page, rates from the pet
table, both read 2026-12-05; a sample of ids was checked with `./gradlew
itemid`. Not seen in a live client.

## The Activity list: a kind, then a search (2026-12-06)

The Activity goal was one dropdown of everything that is not a quest. The pets
took it from about 150 names to 221 in a single alphabet, a pet beside a diary
beside a boss. It is now a small dropdown of kinds (All kinds, Bosses,
Minigames, Skilling, Diaries, Combat Achievements, Collection log) over the
same `SearchPicker` the item and quest goals use. Picking a kind opens the list
narrowed to it; typing searches whatever kind is chosen, and "All kinds" is the
default, so a name can be typed without choosing anything.
`SearchPicker.setEntries` swaps the list and drops a choice that is no longer
in it. A kind with nothing in it (clue scrolls, today) is not offered.

## An ironman's route to a bought item (2026-12-11)

Ironman mode was faked in the dev client for the first time, on a normal
account, with `::setvarb 1777 1` (developer tools; the varbit is
`VarbitID.IRONMAN`, and the change is local and gone at logout). Two things
showed.

**An ancient staff had no route.** The plan said ironmen cannot buy it and
"Eblis also sells one", and stopped: no Desert Treasure I, no price. An amulet
of torture beside it was planned in full, because it is a recipe. All 59
`GE_BUY` items were like the staff.

Each now carries an `ironman` source of its own (`IRONMAN` in
`tools/gen_data.py`), which `ItemSource.forIronman()` puts under the item's
name and the planner follows like any other: a shop behind its quest, a drop
with its rate and its fight, a recipe with its parts. A new `GATHER` type
covers what is chopped, smelted, picked or handed over, and `alsoNeeds` holds
a second requirement (a fury is 90 Crafting and 87 Magic). What the item asks
of its wearer is kept. The generator fails if a bought item has no ironman
source, and so does a test.

Checked against the wiki on the day: Eblis sells the staff once, for 80,000;
warrior ring 1/128 from Rex; spirit shield 8/512 from the Corporeal Beast;
monkey tail 1/1,500 from demonic gorillas; uncut onyx 300,000 Tokkul; onyx
necklace 82 Crafting, amulet 90; Lvl-6 Enchant is 20 earth, 20 fire, 1 cosmic;
the Myths' Guild shard is 1,800,000 behind Dragon Slayer II. Blood and soul
runes go to the Magic Guild Store (66 Magic) rather than the altar: 77
Runecraft and Sins of the Father is no way to get the 20 runes an enchantment
takes.

Not done: about half the 59 are a `GATHER` line with a level or quest in front
of it, not a counted chain. A rune crossbow says what to fletch it from but
does not plan the runite limbs.

**The open plan did not change** when the account type did; it had to be
closed and opened. A real ironman would meet this when the plan remembered
from last time is put back before the game has said what the account is.
`PlanView.setIronman` now makes the plan again when the value changes, and a
change to the varbit refreshes on the next tick.

## Thresholds from the game, and quests that are part-way (2026-12-11)

**Combat Achievement thresholds are read, not written down.** The game sends
what each tier costs (`VarbitID.CA_THRESHOLD_EASY` to `_GRANDMASTER`), and
`PlayerState.getCombatAchievementThreshold` uses that, with the table in
`CombatAchievementTier` standing in until it arrives. The table still matched
the wiki today (41, 169, 436, 1,100, 1,965, 2,697), so nothing was wrong yet.
It also settles something a table cannot: a group ironman's Master and
Grandmaster totals are lower than everyone else's. Unverified in a live
client. The task counts per tier are not sent and are still written down.

**"Partial completion" is no longer the whole quest.** Five diary
requirements (Watchtower for Ardougne Medium, Elemental Workshop II for
Kandarin Medium and Hard, One Small Favour for Western Medium, Monkey Madness
I for Western Hard) are `QUEST_STARTED` with a hint saying how far, from the
task on the diary's wiki page (`PART_WAY` in `tools/gen_data.py`). In a plan
they read "Part of Monkey Madness I" with the note under it. Western Medium
was also missing Monkey Madness I altogether; the wiki lists it, for the Ape
Atoll bass and teak tasks.

The cost, and it is a real one: the game only says begun or finished, so a
player one step into Watchtower now reads as meeting it. Before, a player
with the mind helmet made read as not meeting it. The second is the commoner
case and the note says what is needed, but neither is right.

Not done: `./gradlew questnames` now lists Barbarian Training, so RuneLite
tracks it as a whole; `tools/audit_quests.py` has not been re-run to pick it
up. Its parts and Knight Waves Training Grounds are still untracked.

## Every quest RuneLite tracks is a goal (2026-12-20)

The quest audit was due a re-run (Barbarian Training, see above). Running it
showed something larger: it only read the quests the database already had,
and a quest was only in the database if a table, a diary or another quest
named it. RuneLite tracks 221; 35 were no goal at all. Clock Tower, Monk's
Friend, Observatory Quest, Ratcatchers, Mage Arena II, The Corsair Curse, the
Varlamore quests (Death on the Isle, Meat and Greet, At First Light, Shadows
of Custodia), the Sailing ones (Current Affairs, Prying Times, The Red Reef,
The Graveyard, Crab Quest) and this autumn's releases (The Writing's on the
Wall, The Fractured Archive miniquest) could not be picked or suggested.

`tools/audit_quests.py` now reads every name `./gradlew questnames` prints,
and `gen_data.py` makes a quest of every one the audit read. A release needs a
re-run and nothing else. 222 quests, 443 activities.

Three things the audit had to learn on the way:

- **A miniquest named after what it unlocks.** The page "The Fractured
  Archive" is the raid and "Vale Totems" the minigame; the quest is on
  "... (miniquest)". The audit tries that page when the plain one has no
  quest box, and the wiki link follows it. The same field fixed the links of
  the ten parts of Recipe for Disaster, which pointed at pages that do not
  exist ("Recipe_for_Disaster_-_Evil_Dave").
- **A requirement written as a sentence.** "Finished [[Making History]]" and
  "Completion of [[Family Crest]]" have no bullet and were not read.
- **"Completion of X, which requires the following quests:"** What is nested
  under that line is X's list. The Fractured Archive read as needing eleven
  quests directly; it needs While Guthix Sleeps.

A miniquest now says so ("Experienced miniquest, short."): the wiki gives a
quest the numbered infobox and a miniquest only the details box. Seven that
were already in the database changed wording with it.

The wiki had also begun writing "Kill mithril dragons (level 304)", which
came through as the fight's name. A leading "Kill" or "Defeat" is dropped.

Barbarian Training was already in the generated file from 2026-12-11; the
note above that it was not picked up was out of date. Every existing quest's
requirements came back from the fresh pages unchanged.

Not checked in a client: what RuneLite reports for Learning the Ropes on an
account made before it existed. If it reads as not started, an old account
will be offered a tutorial quest.

## An ironman's routes, counted (2026-12-20)

The ironman section of 2026-12-11 ended with "about half the 59 are a
`GATHER` line". Fourteen of those were a recipe or a drop written as a
sentence, and are one now. Every figure is from the item's wiki page and its
drop and shop tables today.

- **Rune crossbow** is a drop, not a recipe: the crazy archaeologist gives two
  at 5 in 128, about 26 kills, where fletching one needs 91 Smithing for the
  limbs. The sentence had the two the wrong way round.
- **Recipes with their parts:** onyx (an uncut onyx, 300,000 Tokkul), amulet
  of glory (dragonstone, gold bar, wool, cosmic rune; Lvl-5 Enchant is 15
  water, 15 earth, 1 cosmic), godsword blade (three shards, 1 in 762 each
  from any general, planned as one trip), magic stock and unstrung magic
  longbow (magic logs), torstol potion (torstol), dragon sq shield (left half
  1 in 100 from Skotizo, right half 750,000 in the Legends' Guild), ruby
  necklace (gold bar, ruby).
- **Tomes of water and fire** are counted drops of Tempoross (1 in 1,600
  permits, 35 Fishing) and the Wintertodt (1 in 1,000 rolls, 50 Firemaking).
- Nihil shards and chromium ingots are still a sentence, now with rates.

Ten items were added to carry this (`reward_items.py`, last `ENTRIES` block):
uncut onyx, dragonstone, ruby, magic logs, torstol, both shield halves and the
three godsword shards. 562 item sources.

**The gear section did not follow the ironman route.** `PlanView` looked for
the fight behind the item everyone buys, found none, and showed no kit under
an ironman's rune crossbow. It reads the ironman source now.

Still a sentence, and meant to be: what is chopped, picked, smelted or spun,
Treasure Trail rewards, and Bandosian components, where one chestplate gives
three and a recipe has no way to say so.

## The opening screen answers (2026-12-28)

First part of a visual redesign, chosen from three mock-ups ("C, one clear
answer"). The opening screen was a menu: it asked a player who does not know
what to do how they would like to be told. It now opens on one card, "Do this
next".

- **What the card shows**, in this order: the next step of the plan last open;
  with no plan, one thing from the "can do now" list; logged out, a line saying
  so. The suggestion is kept between refreshes, because a card that changes by
  itself cannot be read. Under it: the Slayer task, which opens to the fights
  that count, and the nearest "Almost there".
- **A bar along the top** (`NavBar`; first at the bottom, see below) has the four screens, outside the
  scrolling column. The Back links on each screen are gone; a plan keeps its own.
- **New files:** `HomeView` (the screen, taken out of `NowWhatPanel`),
  `PanelShapes` (cards, rows, buttons, tags), `PanelIcons` (RuneLite's skill
  icons, plus line drawings done in code) and `NavBar`. Rows and buttons are
  real `JButton`s, so the keyboard reaches them.
- **Colours** are named by surface in `PanelStyle`, and the whole panel uses
  them, with 10px clear down each side. Text used to start at the very edge.

**Two things were wrong before.** The card read the planner's raw level
brackets while the plan merges them, so it said "Thieving 70 to 75" about a
plan starting 70 to 91. `PlanView.upcoming` groups steps the way the plan does,
and `HomeViewTest` holds the two together. And a combined requirement printed
the enum names, "165 combined ATTACK+STRENGTH".

"200 Quest Points" is never the card while there is a quest to do: it is a
threshold, not something to go and do.

`PanelWidthTest` now holds content to the padded width. It caught the credit
line at 4px over; its arrows went, its words and links did not.

The other screens followed the same day; see the next section.

## The goal picker, the plan and the rest (2026-12-28)

The remaining screens of the redesign, after the owner tried the first one.

- **Goals** (`GoalView`) was six forms down one page, each with its own box and
  button, so a player had to know what kind of thing Vorkath is before typing
  its name. It is one search over everything, with tiles to browse by kind.
  Picking a boss or a quest plans it at once; a skill or an item asks for its
  number first, and "99 mining" is taken as a whole goal. Lists mark what is
  Done and what is Ready. `SearchPicker` is gone.
- **The plan** is a timeline: a mark per step, with "Do this next" on the same
  step the opening screen names. How to do it and what to bring have pages of
  their own (Path, Fight, Bring); under forty quests nobody found them. With
  nothing in the way it opens on how to do it. A long list of quests shows its
  first five and offers the rest.
- **Surprise** draws the opening screen's card (`AnswerCard`), and **Almost**
  its rows. `ActivityCard` is gone.
- **Movement:** a new screen fades in over 140ms (`ContentPanel.fadeIn`).
  Opening or closing part of a plan no longer jumps to the top, and going back
  from a plan returns to the same place in the list.

Found on the way: Swing wraps only at spaces, so "Attack/Strength/Defence/
Ranged/Magic" ran out of its box (`PanelStyle.breakable`). Gear pictures were
always six to a row; they now fit the room they have. The width test covers
every screen instead of two, and its message shows the words at fault, where
the label's own HTML used to fill it.

The render tools take `click=` and `type=` for any screen, for example
`panelshot --args="242 out.png start all=70 click=Goals type=99+min"`.

## Which trees, the bar on top, and a check for updates (2026-12-28)

From the owner trying the redesign.

- **The bar is at the top.** At the bottom it sat under the wiki credit and
  was easy to miss.
- **A tree run names the trees.** The note listed twenty trees with a level
  each. `TREES` in `gen_methods.py` now holds them as data (`plants`: kind of
  patch, sapling, level, gardener payment, where), and the plan shows "Plant
  now, at level 60": yew, papaya, mahogany, what each gardener wants, and the
  next three to unlock. Levels and payments are from the wiki's seed tables
  and Farming training page, read today; every sapling id is in RuneLite.
- **Missing until now:** camphor (66), ironwood (80) and rosewood (92) as
  hardwoods, the crystal tree (74), and the hardwood patches at Locus Oasis
  and Anglers' Retreat. Redwood was listed as a hardwood; it has its own patch.
- **`tools/check_updates.py`** lists what the wiki changed since the last
  check: quests and bosses we do not have, game updates with the names from
  our data in them, and training guides edited. It takes seconds and changes
  nothing. `tools/last_update_check.txt` holds the date; it starts at
  2026-12-01, and nobody has gone through that first list yet.

## What to wear for combat, and the rates again (2026-12-28)

**Combat training says what to wear.** Nightmare Zone, crabs, naguas, bursting
and the rest named a place and no gear. One list per method could not work: a
dragon scimitar is no help at 45 Attack and a rune one is none at 70. So
`tools/combat_kit.py` holds thirteen kits, each a list of slots with the pieces
best first and what the game asks to wear them, and `KitPicker` takes the first
piece the player can use at the level the step starts from. Requirements were
read from each item's wiki page, rankings from the training guides and strategy
pages.

- A set asks for the whole set's levels on every piece, so obsidian or Blood
  Moon is never shown in part.
- A two-handed weapon drops the shield. Strength is not given a whip, which
  cannot train it alone. A free account sees only free gear.
- Under the pictures one quiet line names up to three upgrades and what each
  takes, "Abyssal whip (70 Attack)". Pieces that take the same thing share one.
- Gear costing tens of millions is left out on purpose. Fire cape, torso, void
  and berserker ring have no level that says when, so they carry a combat level
  that is our own judgement and is never shown as a requirement.

**Rates, against the guides as they stand.** Prayer matched. Corrected:

- Stun-alching 256k to 184k (the old figure had an Ardougne teleport woven in),
  Superheat 97k to 95k, maniacal monkeys split at 94 for Ice Barrage.
- Ice Bursting zombie pirates replaced by barraging bandits in the Wilderness,
  as the guide did.
- Volcanic Mine gave its level 99 rate at 70. It, gem rocks, granite and
  calcified rocks now have a row per bracket. Crashed stars 24.9k.
- New: iron in the Mining Guild from 60 (70k) and lead rocks from 60. Lead has
  no rate, because the guide gives only a ceiling, 90-100k with the best gear.
- The venator bow in Nightmare Zone was offered from 70 and takes 80 Ranged.
- The gemstone crab stopped at 55 for melee. The guide runs it from 30 to 99, and
  the owner trains there while working, so it is on the list all the way.
- Sulphur naguas now ask for Perilous Moons started.

Tests: `KitPickerTest`, including that every quest and diary a piece names
exists and that every combat method has a weapon at the level it opens.

## The active path, as one small box (2027-01-01)

From the owner, after a few days with the redesign: a plan is good to read once
and then only takes up room. Every plan that is not already done now has "Make
this my active path" under its name. It puts the plan away, and the opening screen becomes one
box the size of the Slayer row.

- **What the box counts.** A fight the current Slayer task can be spent on: the
  kills left, with a bar against how many were assigned (`SLAYER_COUNT_ORIGINAL`).
  A skill: the method in hand and the xp left, from real xp. Anything else: the
  next step and how many there are. A kill now asks for a refresh on the next
  tick, as a level-up does; xp follows the ordinary refresh.
- **How many to make**, asked for after trying it: a method with a shopping list
  says the plan's own count, "1,850 potions to lvl 92" or "Oak plank: 412 to lvl
  80", without the name when the method already says it. It runs to the end of that method and the xp to the end of the path,
  so the count names its level. Two ingredients: the first one is counted.
- **It is not the last plan opened.** That one is replaced by every plan looked
  at; this one stays until stopped. Saved per account as `activeGoal`.
- Clicking the box opens the plan, where the button reads "Stop this path". A
  finished goal gets the "Done" card. A finished task says so, and the next
  task is listed under the box if the path cannot count it.
- "Do this next" and the "Almost there" row are not drawn beside the box; both
  are a tab away. A Slayer task the box is not counting still is.

**Found by its test:** at login the "Done" card of the last plan and of the
active path look the same, so the second was not drawn and the buttons were the
first one's.

**Not covered:** a Slayer task with no fight in our data (bloodvelds, say) has no
plan page, so nothing to make active. Its row still counts down. A method with no
shopping list has no count either, such as Mastering Mixology.

**Live:** the owner tried the box in the dev client and it was saved for the
account. The count of potions was added after that and is not yet seen live.

## Herblore rates, and a count for every ordinary potion (2027-01-01)

Adding the missing counts meant reading the wiki's potion table again, and one
rate was wrong from the first commit: **Super antifires are 325,000 xp/hr (130 xp
each), not 450,000**, and need Dragon Slayer II. The plan moved a player at 92
from antifires (393,000) to something slower.

- **Saradomin brews**, 81 to 99, are what gives 450,000 and now lead from 81.
  Antifires stay a choice up to 99, as do Super antifires at their real rate.
- **Extended super antifires**, from 98, asked for by the owner as a choice only:
  20,155 gp of ingredients a potion against 5,810 for a brew that day, for 440,000
  xp/hr. The note says so without the figures, which move.
- "Attack and antipoison potions" is now Attack (1 to 12) and Strength (12 to 30),
  each with its ingredients.
- New ingredients need `./gradlew itemnames`, or the plan shows words for pictures.

## Where this stands

Everything up to the Herblore rates (2027-01-01) is in git. Last brought up to date
on 2027-01-01. The redesign has been on the Plugin Hub since 2026-12-28 (#23348);
the active path and the Herblore rates are in the next update to it.

**Renamed to Now What on 2026-11-03.** Another plugin called Next Step, with the
same `com.nextstep.NextStepPlugin` class, was already on the Plugin Hub. The
package is now `com.nowwhat`, the settings group `nowwhat`. Everything above
this section is history and still uses the old names.

### Working

- Reads from the client: skill levels, completed quests, **quest points**,
  **all 48 diary tiers**, **Combat Achievement tiers and points total**, combat
  level, and bank / inventory / worn equipment.
- 443 activities (222 of them quests, every one RuneLite tracks) and 562 item sources, with zero dangling references. Every
  points shop names the activity its currency is earned in. Every boss on the
  wiki's boss list, plus the non-boss combat money makers.
- Suggestions respect the wiki's recommended stats, and Wilderness content can
  be hidden.
- Planning: prerequisite chains, skill segments with xp and time estimates,
  recursive item sourcing, and item goals that subtract what you already own.
- Panel renders correctly at real sidebar width, with no horizontal scroll.
- 260 tests, including content-integrity checks that fail the build on a bad
  quest reference, skill name, ingredient or missing item id.
- Exercised in a real dev client against a logged-in account; the Combat
  Achievement points total matched the in-game interface.

### Known gaps, in rough priority order

1. **The collection log is heard, not read.** A goal is marked done from
   the "New item added" chat line, from a search of the log, or from owning
   the item (`CollectionLog`). A drop from before the plugin was installed,
   since sold, on an account that never searches its log, is still missed.
   Unverified in a live client.
2. ~~Boss kill counts are not read.~~ Read since 2026-11-28, from the counts
   RuneLite's Chat Commands plugin saves. Only fights it has seen a kill
   message for have one.
3. **Quest links come from the wiki now, but only the direct ones the
   infobox lists.** Miniquests RuneLite cannot track (Barbarian Training's
   parts, Knight Waves Training Grounds) are dropped or never complete.
   Re-run `tools/audit_quests.py` after a quest release, with an empty
   cache; since 2026-12-20 that alone adds the new quests.
4. **No content gates on gear.** A loadout now shows which of its items the
   player owns, but `ITEM_OWNED` is still used by no requirement.
5. ~~"(started)" quest requirements are over-required.~~ `QUEST_STARTED`
   since 2026-12-04, between quests as well. "(partial)" ones are
   `QUEST_STARTED` with a note since 2026-12-11, which under-requires: how
   far into a quest the player is cannot be read.
6. ~~There is no total-level requirement type.~~ `TOTAL_LEVEL` since
   2026-12-04, used by Last Man Standing.
7. ~~Combat Achievement thresholds are written down.~~ Read from the game
   since 2026-12-11; unverified live. The task counts per tier are still
   written down in `CombatAchievementTier`.
8. **Ironman has only been faked**, with `::setvarb 1777 1`. A real ironman
   account has never been seen sending the value.

### Useful commands

| Command | What it does |
| --- | --- |
| `./gradlew test` | 260 tests, including content integrity |
| `./gradlew run` | Launches a dev-mode RuneLite client with the plugin side-loaded, from its own jar so a rebuild cannot reach it |
| `./gradlew panelshot --args="241 out.png activity:<id>"` | Renders the panel offline; also accepts `skill:ATTACK:99` and `item:<ID>` |
| `./gradlew plandiag` | Dumps what the planner returns for every activity |
| `python tools/gen_data.py` | Regenerates the content database |
| `./gradlew -q questnames > names.txt` then `python tools/audit_quests.py <cache> names.txt` | Re-reads every quest's requirements from the wiki |
| `python tools/check_updates.py` | What changed on the wiki since the last check; `--done` moves the date |
| `./gradlew suggestdiag --args="1 40 70 85"` | Which fights an account with every skill at that level is suggested |
