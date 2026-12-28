package com.nowwhat.engine;

import com.nowwhat.data.ItemSourceDatabase;
import com.nowwhat.data.TrainingMethodDatabase;
import com.nowwhat.model.Activity;
import com.nowwhat.model.CombatAchievementTier;
import com.nowwhat.model.Goal;
import com.nowwhat.model.ItemSource;
import com.nowwhat.model.Path;
import com.nowwhat.model.PathStep;
import com.nowwhat.model.PlayerState;
import com.nowwhat.model.PrerequisiteChain;
import com.nowwhat.model.Requirement;
import com.nowwhat.model.TrainingMethod;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Turns a Goal into an ordered Path of concrete actions - the piece
 * neither Goal Planner nor QuestPath provide (see README). Delegates to:
 * <ul>
 *   <li>{@link SkillPathPlanner} for SKILL_LEVEL goals and for expanding any
 *       SKILL_LEVEL requirement found along an activity's prerequisite chain</li>
 *   <li>{@link PrerequisiteResolver} for ACTIVITY goals (quests/diaries/etc)</li>
 *   <li>recursive item-source resolution for ITEM_QUANTITY goals, including
 *       crafting recipes that bottom out in other items</li>
 * </ul>
 */
public class PathPlanner
{
	private final PrerequisiteResolver prerequisiteResolver;
	private final TrainingMethodDatabase trainingMethodDatabase;
	private final ItemSourceDatabase itemSourceDatabase;
	private final SkillPathPlanner skillPathPlanner = new SkillPathPlanner();
	private final Map<String, Activity> activitiesById;

	public PathPlanner(List<Activity> allActivities, PrerequisiteResolver prerequisiteResolver,
		TrainingMethodDatabase trainingMethodDatabase, ItemSourceDatabase itemSourceDatabase)
	{
		this.prerequisiteResolver = prerequisiteResolver;
		this.trainingMethodDatabase = trainingMethodDatabase;
		this.itemSourceDatabase = itemSourceDatabase;
		this.activitiesById = new java.util.HashMap<>();
		for (Activity a : allActivities)
		{
			activitiesById.put(a.getId(), a);
		}
	}

	/** Passed on to the skill planner: see {@link SkillPathPlanner#setAvoidWilderness}. */
	public void setAvoidWilderness(java.util.function.BooleanSupplier avoidWilderness)
	{
		skillPathPlanner.setAvoidWilderness(avoidWilderness);
	}

	public Path plan(Goal goal, PlayerState state)
	{
		List<PathStep> steps = new ArrayList<>();
		List<String> warnings = new ArrayList<>();
		boolean alreadyComplete;
		boolean requirementsAlreadyMet = false;

		switch (goal.getType())
		{
			case SKILL_LEVEL:
			{
				int current = state.getSkillLevel(goal.getSkillName());
				alreadyComplete = current >= goal.getTargetLevel();
				if (!alreadyComplete)
				{
					steps.addAll(train(goal.getSkillName(), current, goal.getTargetLevel(), goal.isAllowTickManipulation(), warnings, state, steps));
				}
				break;
			}
			case ITEM_QUANTITY:
			{
				// Plan for what's still missing, not the full target: asking for 3
				// of something you already have 2 of is a one-item job. Unless the
				// player said not to count what they own - someone who wants the
				// route to an item they already have one of gets told "already
				// done" otherwise, and the goal becomes unaskable.
				ItemSource owned = itemSourceDatabase.getSource(goal.getItemId());
				int have = goal.isCountOwned() && owned != null && owned.getGameItemId() != null
					? state.getOwnedCount(owned.getGameItemId())
					: 0;
				int remaining = goal.getTargetQuantity() - have;

				alreadyComplete = remaining <= 0;
				if (alreadyComplete)
				{
					// Say what made it complete. "Already done" on its own looks
					// like the plugin has no route, when what it means is that the
					// item is already sitting in the bank.
					warnings.add("You already have " + have
						+ ", counting your bank, inventory and gear.");
				}
				if (!alreadyComplete)
				{
					Set<String> visiting = new LinkedHashSet<>();
					// Null when the player asked for the route as if they owned
					// nothing: then no ingredient is counted as owned either.
					Map<Integer, Integer> spent = goal.isCountOwned() ? new java.util.HashMap<>() : null;
					planItem(goal.getItemId(), remaining, state, steps, warnings, visiting,
						goal.isAllowTickManipulation(), spent);
					dropRepeatedPrerequisites(steps);

					if (!state.isBankSnapshotAvailable())
					{
						// Say so rather than quietly telling someone to go buy
						// something that's already sitting in their bank.
						warnings.add("Bank contents unknown \u2014 open your bank once so this "
							+ "can account for what you already have.");
					}
					else if (have > 0)
					{
						warnings.add("You already have " + have + " \u2014 planning for the remaining "
							+ remaining + ".");
					}
				}
				break;
			}
			case ACTIVITY:
			{
				Activity target = activitiesById.get(goal.getActivityId());
				if (target == null)
				{
					warnings.add("Unknown activity id: " + goal.getActivityId());
					return new Path(goal, false, steps, warnings);
				}
				PrerequisiteChain chain = prerequisiteResolver.resolve(target, state);
				alreadyComplete = chain.isAlreadyUnlocked();
				if (!alreadyComplete)
				{
					// Levels before the quests that ask for them. Listed the other
					// way round, the plan opened with a block of quests the player
					// could not start and only then said what to train for them.
					if (state.isFreeToPlay() && !target.isFreeToPlay())
					{
						warnings.add(target.getName() + " is members' content, and this account "
							+ "is free to play.");
					}
					for (Requirement req : chain.getStandaloneRequirements())
					{
						int before = steps.size();
						expandStandaloneRequirement(req, state, steps, warnings, goal.isAllowTickManipulation());
						// Which quest along the way wants the level. Not said when
						// it is the goal itself: that is what the whole plan is for.
						String asker = chain.askedBy(req);
						if (asker != null && !asker.equals(target.getName()))
						{
							markNeededFor(steps, before, asker);
						}
					}
					for (Activity prereq : chain.getRequiredActivitiesInOrder())
					{
						steps.add(activityStep(prereq, chain.partWayNote(prereq), chain.isStartOnly(prereq)));
					}
					warnings.addAll(chain.getUnresolvedReferences());
					planRecommended(target, chain.getStandaloneRequirements(), state, steps, warnings,
						goal.isAllowTickManipulation());
					// A Combat Achievement tier is a points total, not a set of
					// requirements, so "you meet every requirement" was true and
					// useless: the combat level was the only thing it checked.
					// What stands between the player and the tier is the points,
					// so the points become the step.
					CombatAchievementTier tier = CombatAchievementTier.fromKey(target.getId());
					if (tier != null)
					{
						steps.add(combatAchievementPointsStep(tier, state.getCombatAchievementPoints(),
							state.getCombatAchievementThreshold(tier),
							state.isQuestComplete("While Guthix Sleeps")));
					}
					// Nothing was produced by the chain walk, so every requirement is
					// already satisfied - the activity just isn't the kind of thing
					// that gets marked "done" (a boss, a minigame, an unlock).
					requirementsAlreadyMet = steps.isEmpty() && warnings.isEmpty();
					steps.add(new PathStep(stepTypeFor(target.getCategory()), target.getName(),
						"Target: " + target.getCategory(), target.getWikiUrl(), true));
				}
				break;
			}
			case BASE_STATS:
			{
				List<Shortfall> shortfalls = new ArrayList<>();
				for (String skill : PLANNABLE_SKILLS)
				{
					int current = state.getSkillLevel(skill);
					if (current < goal.getTargetLevel())
					{
						shortfalls.add(new Shortfall(skill, current, goal.getTargetLevel(),
							XpTable.xpBetween(current, goal.getTargetLevel())));
					}
				}
				// Hitpoints is never planned - there is no going and training it -
				// but "every skill" names it, so it cannot be passed over in
				// silence either. With it left out altogether, an account with 60
				// Hitpoints asking for 70 in everything was told "already done".
				int hitpoints = state.getSkillLevel("HITPOINTS");
				boolean hitpointsShort = hitpoints < goal.getTargetLevel();
				alreadyComplete = shortfalls.isEmpty() && !hitpointsShort;
				if (hitpointsShort)
				{
					warnings.add("Hitpoints is " + hitpoints + ", below " + goal.getTargetLevel()
						+ ". There is no step for it: it rises on its own as you train "
						+ "the combat skills.");
				}
				if (!shortfalls.isEmpty())
				{
					// Cheapest first. The player asked for a floor, not an order,
					// so the order is ours to choose - and the one that gets the
					// most skills over the line soonest is the one that keeps the
					// list visibly shrinking.
					shortfalls.sort(Comparator.comparingLong(sf -> sf.xp));
					long total = 0;
					for (Shortfall sf : shortfalls)
					{
						total += sf.xp;
					}
					warnings.add(shortfalls.size() + " skill"
						+ (shortfalls.size() == 1 ? " is" : "s are") + " below "
						+ goal.getTargetLevel() + ", "
						+ XpTable.formatXp(total) + " xp in all \u2014 cheapest first.");
					for (Shortfall sf : shortfalls)
					{
						steps.addAll(train(sf.skill, sf.from, sf.to, goal.isAllowTickManipulation(), warnings, state, steps));
					}
				}
				break;
			}
			case TOTAL_LEVEL:
			{
				// Every skill counts towards the total, but only a skill we can
				// describe how to train is a candidate to take levels from.
				// Sailing is the case that proved it: its early levels are the
				// cheapest in the game, so the greedy took all twelve from it
				// and produced a plan with no steps in it at all.
				Map<String, Integer> levels = new LinkedHashMap<>();
				List<String> untrainable = new ArrayList<>();
				int current = 0;
				// Levels the plan cannot add to: they count as they stand.
				int fixed = state.getSkillLevel("HITPOINTS");
				for (String skill : PLANNABLE_SKILLS)
				{
					int level = state.getSkillLevel(skill);
					current += level;
					if (hasTrainingData(skill))
					{
						levels.put(skill, level);
					}
					else
					{
						untrainable.add(capitalize(skill));
						fixed += level;
					}
				}
				// Hitpoints counts towards the total but cannot be chosen: it
				// rises out of combat xp on its own. Counting it and then
				// planning it would be telling the player to go and train
				// something there is no way to go and train.
				current += state.getSkillLevel("HITPOINTS");

				int needed = goal.getTargetLevel() - current;
				alreadyComplete = needed <= 0;
				if (alreadyComplete)
				{
					warnings.add("Your total level is already " + current + ".");
					break;
				}

				if (!untrainable.isEmpty())
				{
					warnings.add("No training data for " + String.join(", ", untrainable)
						+ ", so no levels were planned there \u2014 they still count "
						+ "towards your total.");
				}

				// What the plan itself can reach: 99 in everything it can train,
				// and the rest where it stands. Counting Hitpoints as 99 and the
				// skills with no data as nothing made this fire late or not at all.
				int ceiling = levels.size() * 99 + fixed;
				if (goal.getTargetLevel() > ceiling)
				{
					warnings.add("The skills this can plan top out at a total of " + ceiling
						+ " with the rest where they are now, so " + goal.getTargetLevel()
						+ " is out of this plan's reach.");
				}

				// Take the cheapest next level, over and over. Each skill's
				// levels get dearer as it climbs, so repeatedly taking the
				// cheapest available one is also the cheapest set of that many
				// levels overall - there is no arrangement that beats it.
				Map<String, Integer> targets = new LinkedHashMap<>(levels);
				int taken = 0;
				while (taken < needed)
				{
					String best = null;
					long bestCost = Long.MAX_VALUE;
					for (Map.Entry<String, Integer> entry : targets.entrySet())
					{
						int at = entry.getValue();
						if (at >= 99)
						{
							continue;
						}
						long cost = XpTable.xpForLevel(at + 1) - Math.max(
							XpTable.xpForLevel(at), state.getSkillXp(entry.getKey()));
						if (cost < bestCost)
						{
							bestCost = cost;
							best = entry.getKey();
						}
					}
					if (best == null)
					{
						warnings.add("Every skill with training data is already 99 \u2014 "
							+ (needed - taken) + " level"
							+ (needed - taken == 1 ? "" : "s") + " short of "
							+ goal.getTargetLevel() + ".");
						break;
					}
					targets.put(best, targets.get(best) + 1);
					taken++;
				}

				List<Shortfall> picked = new ArrayList<>();
				for (Map.Entry<String, Integer> entry : targets.entrySet())
				{
					int from = levels.get(entry.getKey());
					if (entry.getValue() > from)
					{
						picked.add(new Shortfall(entry.getKey(), from, entry.getValue(),
							XpTable.xpBetween(from, entry.getValue())));
					}
				}
				picked.sort(Comparator.comparingLong(sf -> sf.xp));

				long total = 0;
				for (Shortfall sf : picked)
				{
					total += sf.xp;
				}
				warnings.add(taken + " level" + (taken == 1 ? "" : "s")
					+ " from " + current + " to " + (current + taken) + ", "
					+ XpTable.formatXp(total) + " xp in all \u2014 the cheapest "
					+ "next level each time.");

				for (Shortfall sf : picked)
				{
					steps.addAll(train(sf.skill, sf.from, sf.to, goal.isAllowTickManipulation(), warnings, state, steps));
				}
				break;
			}
			default:
				warnings.add("Unsupported goal type: " + goal.getType());
				alreadyComplete = false;
		}

		return new Path(goal, alreadyComplete, steps, warnings, requirementsAlreadyMet);
	}

	/**
	 * The skills a plan can actually send someone to train.
	 * <p>
	 * Hitpoints is absent on purpose. It counts towards a total level and it is
	 * in the game's skill list, but there is no such thing as going and
	 * training it - it rises out of combat xp, which is why its one entry in
	 * methods.json has no rate and says so. A total level plan that said
	 * "Hitpoints 70 to 73" would be telling the player to do something that
	 * cannot be done.
	 * <p>
	 * Sailing is present, and was before it had any methods: asking for it
	 * then produced SkillPathPlanner's "no training method data" warning, the
	 * honest answer to "get every skill to 80" and better than quietly leaving
	 * a skill out of a goal that said "every". A skill added to the game after
	 * this one belongs here on the same terms.
	 */
	private static final List<String> PLANNABLE_SKILLS = java.util.Collections.unmodifiableList(
		java.util.Arrays.asList(
			"ATTACK", "DEFENCE", "STRENGTH", "RANGED", "PRAYER", "MAGIC",
			"COOKING", "WOODCUTTING", "FLETCHING", "FISHING", "FIREMAKING", "CRAFTING",
			"SMITHING", "MINING", "HERBLORE", "AGILITY", "THIEVING", "SLAYER", "FARMING",
			"RUNECRAFT", "HUNTER", "CONSTRUCTION", "SAILING"));

	/**
	 * Whether methods.json has anything at all to say about training this.
	 * <p>
	 * Deliberately "any method", not "any method with an xp/hr". Slayer and
	 * Farming are recorded without rates on purpose - Slayer comes a task at a
	 * time and Farming a run at a time, and an hourly figure would be a
	 * fiction - but "do Slayer tasks" is still a real answer to "where do I get
	 * a level". Requiring a rate excluded both of them from total level plans,
	 * which is a worse answer than one without a time estimate on it.
	 */
	private boolean hasTrainingData(String skill)
	{
		return !trainingMethodDatabase.getMethodsFor(skill).isEmpty();
	}

	private static String capitalize(String skill)
	{
		return skill.charAt(0) + skill.substring(1).toLowerCase(java.util.Locale.ROOT);
	}

	/** One skill that is short of where a goal needs it, and what closing that costs. */
	private static final class Shortfall
	{
		private final String skill;
		private final int from;
		private final int to;
		private final long xp;

		private Shortfall(String skill, int from, int to, long xp)
		{
			this.skill = skill;
			this.from = from;
			this.to = to;
			this.xp = xp;
		}
	}

	/**
	 * A SKILL_LEVEL requirement gets expanded into real training steps via
	 * SkillPathPlanner. Everything else (BOSS_KC, QUEST_POINTS, COMBAT_LEVEL,
	 * COMBAT_ACHIEVEMENT_TIER) has no further data-driven expansion in this
	 * scaffold, so it's surfaced as an INFO step using the same description
	 * logic the panel already had, plus the requirement's own `hint` field
	 * if one was authored for it.
	 */
	/**
	 * Quests and diary tiers get their own step types because the panel hands
	 * both off to Quest Helper rather than describing how to do them; everything
	 * else is a plain activity.
	 */
	private static PathStep.Type stepTypeFor(Activity.Category category)
	{
		switch (category)
		{
			case QUEST:
				return PathStep.Type.DO_QUEST;
			case DIARY:
				return PathStep.Type.DO_DIARY;
			default:
				return PathStep.Type.DO_ACTIVITY;
		}
	}

	/**
	 * The stats the wiki recommends for the goal, as steps marked recommended.
	 * <p>
	 * The suggestion list already holds a fight back until these are met, and
	 * says "Recommended 85 Ranged, you have 80" beside it. The plan knew nothing
	 * about them, so clicking that same suggestion answered "you already meet
	 * every requirement" - two parts of one panel disagreeing about one boss.
	 * <p>
	 * A recommended level picks up where a required one leaves off: 70 Ranged
	 * needed and 85 recommended is one stretch to 70 and a recommended one from
	 * 70 to 85, not the first stretch planned twice.
	 */
	private void planRecommended(Activity target, List<Requirement> required, PlayerState state,
		List<PathStep> steps, List<String> warnings, boolean allowTickManipulation)
	{
		for (Requirement rec : target.getRecommended())
		{
			if (RequirementEvaluator.isMet(rec, state))
			{
				continue;
			}
			List<PathStep> extra = new ArrayList<>();
			if (rec.getType() == Requirement.Type.SKILL_LEVEL)
			{
				int from = state.getSkillLevel(rec.getValue());
				for (Requirement hard : required)
				{
					if (hard.getType() == Requirement.Type.SKILL_LEVEL
						&& hard.getValue().equalsIgnoreCase(rec.getValue()))
					{
						from = Math.max(from, hard.getThreshold());
					}
				}
				if (from >= rec.getThreshold())
				{
					continue;
				}
				extra.addAll(train(rec.getValue(), from, rec.getThreshold(), allowTickManipulation, warnings, state, steps));
			}
			else
			{
				if (required.stream().anyMatch(hard -> sameRequirement(rec, hard)))
				{
					continue;
				}
				expandStandaloneRequirement(rec, state, extra, warnings, allowTickManipulation);
			}
			for (PathStep step : extra)
			{
				steps.add(step.asRecommended());
			}
		}
	}

	private void expandStandaloneRequirement(Requirement req, PlayerState state, List<PathStep> steps,
		List<String> warnings, boolean allowTickManipulation)
	{
		// Nothing to plan for a requirement the player already meets. Each
		// branch below used to make this check for itself and two did not: an
		// either-or requirement was listed even when one of its options was
		// met (a dragon defender opened with "Attack level 99" for an account
		// whose Attack and Strength already added up to the 130 that is the
		// third option), and a finished quest was still printed as a step.
		if (RequirementEvaluator.isMet(req, state))
		{
			return;
		}

		// A quest, diary tier or Combat Achievement tier is not a line of text,
		// it is a chain: Monkey Madness I has quests and levels of its own. An
		// item behind one used to say "Complete Monkey Madness I" and stop.
		Activity gate = prerequisiteResolver.activityFor(req);
		if (gate != null)
		{
			PrerequisiteChain chain = prerequisiteResolver.resolve(gate, state);
			for (Requirement inner : chain.getStandaloneRequirements())
			{
				int before = steps.size();
				expandStandaloneRequirement(inner, state, steps, warnings, allowTickManipulation);
				markNeededFor(steps, before, chain.askedBy(inner));
			}
			for (Activity prereq : chain.getRequiredActivitiesInOrder())
			{
				steps.add(activityStep(prereq, chain.partWayNote(prereq), chain.isStartOnly(prereq)));
			}
			warnings.addAll(chain.getUnresolvedReferences());
			steps.add(activityStep(gate,
				req.getType() == Requirement.Type.QUEST_STARTED ? req.getHint() : null,
				req.getType() == Requirement.Type.QUEST_STARTED));
			return;
		}

		if (req.getType() == Requirement.Type.TOTAL_LEVEL)
		{
			// The plan a total level goal gets: the cheapest next level each time.
			Path total = plan(Goal.totalLevel(req.getThreshold(), allowTickManipulation), state);
			steps.addAll(total.getSteps());
			warnings.addAll(total.getWarnings());
			return;
		}

		if (req.getType() == Requirement.Type.SKILL_LEVEL)
		{
			int current = state.getSkillLevel(req.getValue());
			if (current >= req.getThreshold())
			{
				return; // already met, nothing to plan
			}
			List<PathStep> skillSteps = train(req.getValue(), current, req.getThreshold(), allowTickManipulation, warnings, state, steps);
			if (skillSteps.isEmpty() && req.getHint() != null)
			{
				// Fall back to the authored hint if we have no structured method data for this skill.
				steps.add(new PathStep(PathStep.Type.TRAIN_SKILL,
					req.getValue() + " to " + req.getThreshold(), req.getHint(), null));
			}
			else
			{
				steps.addAll(skillSteps);
			}
			return;
		}

		if (req.getType() == Requirement.Type.COMBINED_SKILL_LEVEL)
		{
			String[] skillNames = req.getValue().split(",");
			int combinedCurrent = 0;
			for (String s : skillNames)
			{
				combinedCurrent += state.getSkillLevel(s.trim());
			}
			if (combinedCurrent >= req.getThreshold())
			{
				return; // already met
			}
			// Deliberately not decomposed into per-skill training steps: raising
			// Attack vs Strength vs splitting between them are all valid ways to
			// close the gap, and there's no basis here to prefer one split over
			// another the way there is for a single-skill requirement - that
			// would need an explicit player preference this scaffold doesn't
			// collect yet, so it's surfaced as information instead of a plan.
			String detail = "Currently " + combinedCurrent + "/" + req.getThreshold() + " combined. Raise "
				+ skillNames(req, " and/or ") + " in whatever split suits you"
				+ (req.getHint() != null ? " \u2014 " + req.getHint() : "");
			steps.add(new PathStep(PathStep.Type.INFO, describeRequirement(req), detail, null));
			return;
		}

		if (req.getType() == Requirement.Type.ANY_OF)
		{
			// Not recursively expanded into full sub-chains per branch (that's
			// a meaningfully bigger undertaking - each branch could itself
			// need its own quest/skill chain resolved). Presented as an
			// explicit choice instead, same philosophy as multiple training
			// methods: don't silently collapse to one branch when the data
			// doesn't give a basis to prefer one over another.
			// Nearest first. The data lists them in the wiki's order, which for
			// the Warriors' Guild is 99 Attack, 99 Strength, then 130 combined:
			// the one almost everybody uses came last, behind "Show 2 other".
			List<Requirement> nearestFirst = new ArrayList<>(req.getAnyOf());
			nearestFirst.sort(java.util.Comparator.comparingInt(child -> gap(child, state)));
			List<PathStep.Option> options = new ArrayList<>();
			for (Requirement child : nearestFirst)
			{
				String standing = standing(child, state);
				String note = child.getHint() == null ? standing
					: standing == null ? child.getHint() : child.getHint() + " " + standing;
				options.add(new PathStep.Option(describeRequirement(child), note, null));
			}
			if (!options.isEmpty())
			{
				steps.add(new PathStep(PathStep.Type.INFO, "Any ONE of the following", options));
			}
			return;
		}

		steps.add(new PathStep(PathStep.Type.INFO, describeRequirement(req), req.getHint(), null));
	}

	/** Skills whose methods are being unlocked, so one cannot send the plan round in a circle. */
	private final ThreadLocal<Set<String>> unlocking = ThreadLocal.withInitial(java.util.HashSet::new);

	/**
	 * The training steps for a level range, with whatever the method leading
	 * each one needs put in front of it.
	 * <p>
	 * A method behind a quest steps aside for one the player can use. Where
	 * there is no such method - all of Herblore before Druidic Ritual - the
	 * plan used to open on a method the player could not use and leave the
	 * quest as a word in its note. Now the quest is a step, with its own chain.
	 *
	 * @param sofar the plan up to here, so a quest already in it is not repeated
	 */
	private List<PathStep> train(String skill, int from, int to, boolean allowTickManipulation,
		List<String> warnings, PlayerState state, List<PathStep> sofar)
	{
		List<PathStep> planned = skillPathPlanner.plan(skill, from, to,
			trainingMethodDatabase.getMethodsFor(skill), allowTickManipulation, warnings,
			state.getSkillXp(skill), state);
		if (!unlocking.get().add(skill))
		{
			return planned;
		}
		try
		{
			List<PathStep> out = new ArrayList<>();
			Set<String> asked = new java.util.HashSet<>();
			for (PathStep step : planned)
			{
				PathStep.Option lead = step.getAlternatives().isEmpty() ? null : step.getAlternatives().get(0);
				for (Requirement req : lead == null ? java.util.Collections.<Requirement>emptyList() : lead.getWaiting())
				{
					if (!asked.add(req.getType() + ":" + req.getValue() + ":" + req.getThreshold()))
					{
						continue;
					}
					List<PathStep> gate = new ArrayList<>();
					expandStandaloneRequirement(req, state, gate, warnings, allowTickManipulation);
					for (PathStep unlock : gate)
					{
						if (!holds(sofar, unlock) && !holds(out, unlock))
						{
							if (unlock.getNeededFor() == null)
							{
								unlock.neededFor(lead.getTitle());
							}
							out.add(unlock);
						}
					}
				}
				out.add(step);
			}
			return out;
		}
		finally
		{
			unlocking.get().remove(skill);
		}
	}

	private static boolean holds(List<PathStep> steps, PathStep step)
	{
		for (PathStep other : steps)
		{
			if (other.getType() == step.getType() && other.getTitle().equals(step.getTitle()))
			{
				return true;
			}
		}
		return false;
	}

	/** Says on every step added since {@code from} what it is needed for, unless it already says. */
	private static void markNeededFor(List<PathStep> steps, int from, String what)
	{
		if (what == null)
		{
			return;
		}
		for (int i = from; i < steps.size(); i++)
		{
			if (steps.get(i).getNeededFor() == null)
			{
				steps.get(i).neededFor(what);
			}
		}
	}

	/**
	 * The step for something an ironman would otherwise be told to buy.
	 * <p>
	 * "Buy 1x Dragon scimitar - Grand Exchange" is no plan at all for an
	 * account that cannot use the Grand Exchange, and 59 items had nothing
	 * else. Where the entry names another source after the Grand Exchange, that
	 * is what is shown; where it names none, the step says so and points at the
	 * wiki page, which lists every shop and drop. Not pretending to know is
	 * better than sending them to a clerk who will not serve them.
	 */
	static PathStep ironmanStep(ItemSource source, int quantity)
	{
		String detail = source.getDetail();
		String other = null;
		if (detail != null && detail.startsWith("Grand Exchange;"))
		{
			other = detail.substring("Grand Exchange;".length()).trim();
			if (other.startsWith("also "))
			{
				other = other.substring(5);
			}
			else if (other.startsWith("or "))
			{
				other = other.substring(3);
			}
			if (other.endsWith("."))
			{
				other = other.substring(0, other.length() - 1);
			}
			other = Character.toUpperCase(other.charAt(0)) + other.substring(1);
		}
		String text = "Ironmen cannot buy this on the Grand Exchange. "
			+ (other != null ? other + "."
				: "The wiki page lists the shops, drops and ways to make it.");
		return new PathStep(PathStep.Type.ACQUIRE_ITEM,
			"Get " + quantity + "x " + source.getDisplayName(), text, source.getWikiUrl());
	}

	/** A quest, diary tier or similar as a step of a plan, the way an activity goal lists it. */
	private static PathStep activityStep(Activity activity, String hint, boolean startOnly)
	{
		if (!startOnly)
		{
			return activityStep(activity, hint);
		}
		// "Start", in the title, because the plan would otherwise send the
		// player through a whole quest for a fairy ring.
		String detail = "Only has to be started, not finished."
			+ (activity.getDescription() != null ? "\n" + activity.getDescription() : "");
		// A hint here is how far in the quest has to be. "Start" would be
		// wrong for that: the mind helmet is not made on the first step.
		return new PathStep(stepTypeFor(activity.getCategory()),
			(hint != null ? "Part of " : "Start ") + activity.getName(),
			hint != null ? hint : detail, activity.getWikiUrl());
	}

	private static PathStep activityStep(Activity activity, String hint)
	{
		String detail = activity.getCategory()
			+ (activity.getDescription() != null ? " \u2014 " + activity.getDescription() : "");
		return new PathStep(stepTypeFor(activity.getCategory()), activity.getName(),
			hint != null ? hint : detail, activity.getWikiUrl());
	}

	/** How far the player is from a level requirement; large for anything that is not one. */
	private static int gap(Requirement req, PlayerState state)
	{
		switch (req.getType())
		{
			case SKILL_LEVEL:
				return Math.max(0, req.getThreshold() - state.getSkillLevel(req.getValue()));
			case COMBINED_SKILL_LEVEL:
				// Per skill, or 130 across two skills looks further off than 99 in
				// one to an account at level 1, when it is plainly the nearer.
				return Math.max(0, req.getThreshold() - combined(req, state))
					/ req.getValue().split(",").length;
			case TOTAL_LEVEL:
				// Per skill, for the same reason.
				return Math.max(0, req.getThreshold() - totalLevel(state)) / (PLANNABLE_SKILLS.size() + 1);
			case QUEST_POINTS:
				// Ten points to a level: a handful of short quests is far less
				// work than a level in every skill, and 30 Quest points must
				// not rank behind 200 total levels because 30 is the bigger
				// number per skill.
				return Math.max(0, req.getThreshold() - state.getQuestPoints()) / 10;
			default:
				return Integer.MAX_VALUE;
		}
	}

	/** The skills a plan can train: every skill but Hitpoints. */
	static List<String> plannableSkills()
	{
		return PLANNABLE_SKILLS;
	}

	/**
	 * Every skill added up, as the game's own total: the skills a plan can
	 * train, and Hitpoints. A skill the state has no level for counts as 1.
	 */
	static int totalLevel(PlayerState state)
	{
		int total = state.getSkillLevel("HITPOINTS");
		for (String skill : PLANNABLE_SKILLS)
		{
			total += state.getSkillLevel(skill);
		}
		return total;
	}

	/** "You have 72." for a level requirement, null for anything else. */
	private static String standing(Requirement req, PlayerState state)
	{
		switch (req.getType())
		{
			case SKILL_LEVEL:
				return "You have " + state.getSkillLevel(req.getValue()) + ".";
			case COMBINED_SKILL_LEVEL:
				return "You have " + combined(req, state) + ".";
			case TOTAL_LEVEL:
				return "You have " + format(totalLevel(state)) + ".";
			case QUEST_POINTS:
				return "You have " + state.getQuestPoints() + ".";
			default:
				return null;
		}
	}

	/** "ATTACK,STRENGTH" as a player would write it: "Attack + Strength". */
	private static String skillNames(Requirement req, String between)
	{
		List<String> names = new ArrayList<>();
		for (String skill : req.getValue().split(","))
		{
			names.add(capitalize(skill.trim()));
		}
		return String.join(between, names);
	}

	private static int combined(Requirement req, PlayerState state)
	{
		int sum = 0;
		for (String skill : req.getValue().split(","))
		{
			sum += state.getSkillLevel(skill.trim());
		}
		return sum;
	}

	/**
	 * How many Combat Achievement points stand between the player and a tier,
	 * and what that means in tasks.
	 * <p>
	 * The task count is a floor, not a forecast: it assumes every point comes
	 * from the tier's own tasks. Lower-tier tasks still count toward the total,
	 * and they are usually the quicker points, which the detail says.
	 */
	static PathStep combatAchievementPointsStep(CombatAchievementTier tier, int points, boolean ghommalGone)
	{
		return combatAchievementPointsStep(tier, points, tier.getPointsToUnlock(), ghommalGone);
	}

	/** @param needed the points total that unlocks the tier for this account */
	static PathStep combatAchievementPointsStep(CombatAchievementTier tier, int points, int needed,
		boolean ghommalGone)
	{
		String where = "Find them in the Character Summary tab, then Combat Achievements, "
			+ "filtered to " + tier.getLabel() + " and Incomplete.";
		if (points < 0)
		{
			return new PathStep(PathStep.Type.DO_ACTIVITY,
				"Reach " + format(needed) + " Combat Achievement points",
				tier.getLabel() + " tasks are worth " + tier.getPointsPerTask() + " points each, and "
					+ "tasks from any easier tier still count toward the total. "
					+ "Log in for your current total. " + where,
				tier.getTaskListUrl());
		}

		int missing = needed - points;
		if (missing <= 0)
		{
			return new PathStep(PathStep.Type.DO_ACTIVITY,
				"Claim the " + tier.getLabel() + " tier rewards",
				"You have " + format(points) + " points, past the " + format(needed)
					+ " this tier needs. Speak to "
					// Ghommal dies in While Guthix Sleeps, and Laidee Gnonock
					// takes the door and the rewards from then on.
					+ (ghommalGone ? "Laidee Gnonock" : "Ghommal")
					+ " at the door of the Warriors' Guild for the rewards.",
				"https://oldschool.runescape.wiki/w/Combat_Achievements#Rewards");
		}

		int tasks = (missing + tier.getPointsPerTask() - 1) / tier.getPointsPerTask();
		return new PathStep(PathStep.Type.DO_ACTIVITY,
			"Earn " + format(missing) + " more Combat Achievement points",
			"You have " + format(points) + " of the " + format(needed) + " needed. "
				+ "That is " + tasks + " " + tier.getLabel() + " task" + (tasks == 1 ? "" : "s")
				+ " at " + tier.getPointsPerTask() + " points each (the tier has " + tier.getTaskCount()
				+ "), or more tasks from easier tiers you skipped, which are often the faster points. "
				+ where,
			tier.getTaskListUrl());
	}

	/** True when {@code b} already covers {@code a}: same kind, same skill, at least as high. */
	/**
	 * Which fight an item drops from, as a key two pieces of the same kit share,
	 * or null for anything that is not a plain drop. Keyed on the drop's own
	 * "from" text as well as its boss page, so Hydras and the Alchemical Hydra
	 * - which share a gear page - stay separate trips.
	 */
	private String fightOf(String itemId)
	{
		ItemSource part = itemSourceDatabase.getSource(itemId);
		if (part == null || part.getType() != ItemSource.SourceType.MONSTER_DROP
			|| part.getDetail() == null)
		{
			return null;
		}
		return part.getDetail() + "|" + part.getPreparationFrom();
	}

	/**
	 * Several drops from the same fight, as one kill step: "Hydra's eye, Hydra's
	 * fang and Hydra's heart from Hydras". Each piece's requirement is planned
	 * once, however many pieces share it.
	 */
	private void planDropsTogether(List<ItemSource.Ingredient> parts, int quantity, PlayerState state,
		List<PathStep> steps, List<String> warnings, boolean allowTickManipulation)
	{
		List<ItemSource> sources = new ArrayList<>();
		List<Requirement> planned = new ArrayList<>();
		for (ItemSource.Ingredient ingredient : parts)
		{
			ItemSource part = itemSourceDatabase.getSource(ingredient.getItemId());
			sources.add(part);
			Requirement req = part.getSkillRequirement();
			if (req != null && planned.stream().noneMatch(done -> sameRequirement(req, done)))
			{
				expandStandaloneRequirement(req, state, steps, warnings, allowTickManipulation);
				planned.add(req);
			}
		}

		List<String> names = new ArrayList<>();
		for (ItemSource part : sources)
		{
			names.add(part.getDisplayName());
		}
		ItemSource first = sources.get(0);
		String title = joinNames(names) + " from " + first.getDetail();

		// Each piece's own average, rather than one total. The pieces roll
		// independently, so adding their averages together would overstate the
		// trip, and the honest figure for "all of them" depends on the drop
		// table in ways a single number would hide.
		String unit = first.getAttemptUnit();
		boolean sameRate = sources.stream().allMatch(s -> s.getEstimatedKc() != null
			&& s.getEstimatedKc().equals(first.getEstimatedKc()))
			&& parts.stream().allMatch(p -> p.getQuantity() == parts.get(0).getQuantity());
		String kcNote;
		if (sameRate)
		{
			kcNote = "~" + format(first.getEstimatedKc() * parts.get(0).getQuantity() * quantity)
				+ " " + unit + " on average for each piece \u2014 rough average, not a guaranteed rate";
		}
		else
		{
			List<String> each = new ArrayList<>();
			for (int i = 0; i < sources.size(); i++)
			{
				ItemSource part = sources.get(i);
				each.add(part.getEstimatedKc() == null
					? part.getDisplayName() + " rate unknown"
					: "~" + format(part.getEstimatedKc() * parts.get(i).getQuantity() * quantity)
						+ " " + unit + " for " + part.getDisplayName());
			}
			kcNote = String.join(", ", each) + " \u2014 rough averages, not guaranteed rates";
		}

		Activity fight = first.getPreparationFrom() == null
			? null
			: activitiesById.get(first.getPreparationFrom());
		steps.add(new PathStep(PathStep.Type.KILL_BOSS, title, withNote(kcNote, first),
			fight != null && fight.getWikiUrl() != null ? fight.getWikiUrl() : first.getWikiUrl()));
	}

	/**
	 * Removes a prerequisite the plan already asked for. A recipe is planned one
	 * ingredient at a time, and two ingredients behind the same quest or the
	 * same Slayer level each asked for it, so the plan said "train Slayer to
	 * 85" twice. Only prerequisites are folded: two "buy" or "kill" steps for
	 * different ingredients are different errands even when they read alike.
	 */
	static void dropRepeatedPrerequisites(List<PathStep> steps)
	{
		Set<String> seen = new java.util.HashSet<>();
		steps.removeIf(step ->
		{
			if (step.getType() == PathStep.Type.ACQUIRE_ITEM || step.getType() == PathStep.Type.KILL_BOSS)
			{
				return false;
			}
			String key = step.getType() + "|" + step.getTitle() + "|" + step.getDetail()
				+ "|" + step.getSkill() + "|" + step.getLevelFrom() + "|" + step.getLevelTo();
			return !seen.add(key);
		});
	}

	/**
	 * How many of an ingredient still have to be got, once what the player owns
	 * is taken off, with a line saying so whenever something was.
	 *
	 * @param spent what earlier ingredients have already claimed, per game item
	 *              id, so a part two recipes share is not counted as owned
	 *              twice; null to count nothing as owned
	 */
	private int stillNeeded(ItemSource.Ingredient ingredient, int wanted, PlayerState state,
		Map<Integer, Integer> spent, List<String> warnings)
	{
		ItemSource source = itemSourceDatabase.getSource(ingredient.getItemId());
		if (spent == null || source == null || source.getGameItemId() == null)
		{
			return wanted;
		}
		int id = source.getGameItemId();
		int use = Math.min(wanted, state.getOwnedCount(id) - spent.getOrDefault(id, 0));
		if (use <= 0)
		{
			return wanted;
		}
		spent.merge(id, use, Integer::sum);
		if (use == wanted)
		{
			warnings.add("You already have " + (wanted == 1 ? "the " : "the " + format(wanted) + " ")
				+ source.getDisplayName() + " this needs, so that is left out.");
		}
		else
		{
			warnings.add("You already have " + format(use) + " of the " + format(wanted) + " "
				+ source.getDisplayName() + " this needs \u2014 planning for the other "
				+ format(wanted - use) + ".");
		}
		return wanted - use;
	}

	/** The kill-count estimate, then how the drop works, where the data says. */
	private static String withNote(String kcNote, ItemSource source)
	{
		return source.getNote() == null ? kcNote : kcNote + ". " + source.getNote();
	}

	/** "a", "a and b", "a, b and c". */
	static String joinNames(List<String> names)
	{
		if (names.size() <= 1)
		{
			return names.isEmpty() ? "" : names.get(0);
		}
		return String.join(", ", names.subList(0, names.size() - 1))
			+ " and " + names.get(names.size() - 1);
	}

	private static boolean sameRequirement(Requirement a, Requirement b)
	{
		return b != null && a.getType() == b.getType()
			&& java.util.Objects.equals(a.getValue(), b.getValue())
			&& b.getThreshold() >= a.getThreshold();
	}

	private static String format(int n)
	{
		return String.format(java.util.Locale.ROOT, "%,d", n);
	}

	/** Shortfall human-readable label for a single requirement, used both standalone and inside ANY_OF choices. */
	private String describeRequirement(Requirement req)
	{
		switch (req.getType())
		{
			case SKILL_LEVEL:
				return req.getValue() + " level " + req.getThreshold();
			case BOSS_KC:
				return req.getValue() + ": " + req.getThreshold() + " kills";
			case QUEST_POINTS:
				return req.getThreshold() + " Quest Points";
			case COMBAT_LEVEL:
				return "Combat level " + req.getThreshold();
			case TOTAL_LEVEL:
				return "Total level " + format(req.getThreshold());
			case COMBAT_ACHIEVEMENT_TIER:
				return "Combat Achievements: " + req.getValue() + " tier";
			case QUEST_COMPLETE:
				return "Complete " + req.getValue();
			case QUEST_STARTED:
				return "Start " + req.getValue();
			case DIARY_COMPLETE:
				return req.getValue() + " diary";
			case COMBINED_SKILL_LEVEL:
				return req.getThreshold() + " combined " + skillNames(req, " + ");
			default:
				return req.getType() + " " + req.getValue() + " " + req.getThreshold();
		}
	}

	/**
	 * Recursively resolves how to obtain `quantity` of `itemId`, expanding
	 * CRAFT recipes into their ingredients (and any skill requirement the
	 * craft needs) until everything bottoms out in a GE_BUY / SHOP /
	 * MONSTER_DROP leaf, or we give up with a warning.
	 */
	private void planItem(String itemId, int quantity, PlayerState state, List<PathStep> steps,
		List<String> warnings, Set<String> visiting, boolean allowTickManipulation,
		Map<Integer, Integer> spent)
	{
		String key = itemId.toUpperCase();
		if (visiting.contains(key))
		{
			warnings.add("Circular crafting recipe detected involving " + itemId);
			return;
		}

		ItemSource source = itemSourceDatabase.getSource(itemId);
		if (source == null)
		{
			warnings.add("No source data for item: " + itemId + " \u2014 check the wiki manually.");
			return;
		}

		if (state.isIronman())
		{
			// The shop, drop or recipe an ironman uses instead of the Grand
			// Exchange, planned like any other source from here on.
			source = source.forIronman();
		}

		visiting.add(key);

		// Any source can gate on a requirement, not just a crafting recipe: you
		// cannot farm a raid drop without the stats to survive the raid. Expanded
		// before the acquisition step so the prerequisite reads first.
		if (source.getSkillRequirement() != null)
		{
			Requirement own = source.getSkillRequirement();
			expandStandaloneRequirement(own, state, steps, warnings, allowTickManipulation);
			// A quest requirement's hint is about the item, not the quest: "55
			// Defence to wear". The quest is listed by name with the others in
			// front of it, where there is no room for a note, so the note gets
			// a line of its own under the item's name.
			if (own.getHint() != null && prerequisiteResolver.activityFor(own) != null)
			{
				steps.add(new PathStep(PathStep.Type.INFO, source.getDisplayName(), own.getHint(), null));
			}
		}

		for (Requirement also : source.getAlsoNeeds())
		{
			expandStandaloneRequirement(also, state, steps, warnings, allowTickManipulation);
		}

		switch (source.getType())
		{
			case GATHER:
				steps.add(new PathStep(PathStep.Type.ACQUIRE_ITEM,
					"Get " + quantity + "x " + source.getDisplayName(), source.getDetail(),
					source.getWikiUrl()));
				break;
			case GE_BUY:
				if (state.isIronman())
				{
					steps.add(ironmanStep(source, quantity));
					break;
				}
				steps.add(new PathStep(PathStep.Type.ACQUIRE_ITEM,
					"Buy " + quantity + "x " + source.getDisplayName(),
					// Some entries open their own detail with where to buy ("Grand
					// Exchange; also dropped by..."), which read "Grand Exchange -
					// Grand Exchange" with the label put in front of it again.
					source.getDetail() == null ? "Grand Exchange"
						: source.getDetail().startsWith("Grand Exchange") ? source.getDetail()
						: "Grand Exchange \u2014 " + source.getDetail(),
					source.getWikiUrl())
					.buying(source.getGameItemId() == null ? 0 : source.getGameItemId(), quantity));
				break;
			case SHOP:
			{
				// A points shop that only quotes its price is a dead end. "250
				// points" says nothing about where points come from, how long
				// they take or what to bring, and the player is left to go and
				// find out somewhere else - which is the whole thing this panel
				// is for. Where the currency has an activity behind it, that
				// activity becomes a step in its own right, ahead of the
				// purchase, carrying its own description and kit.
				String earns = source.getCurrencyFrom();
				Activity earner = earns == null ? null : activitiesById.get(earns);
				if (earner != null)
				{
					// The earner's own entry requirements come first. The herb
					// sack only asks for 58 Herblore, but its points come from
					// Tithe Farm, which asks for 34 Farming - and without this the
					// plan sent someone at 20 Farming to a minigame they could not
					// enter. One the item already asked for is not repeated.
					for (Requirement entry : earner.getRequirements())
					{
						if (!RequirementEvaluator.isMet(entry, state)
							&& !sameRequirement(entry, source.getSkillRequirement()))
						{
							expandStandaloneRequirement(entry, state, steps, warnings, allowTickManipulation);
						}
					}
					steps.add(new PathStep(stepTypeFor(earner.getCategory()), earner.getName(),
						earner.getCategory() + (earner.getDescription() != null
							? " \u2014 " + earner.getDescription()
							: ""),
						earner.getWikiUrl()));
				}
				else if (earns != null)
				{
					warnings.add("Unknown activity id: " + earns);
				}
				steps.add(new PathStep(PathStep.Type.ACQUIRE_ITEM,
					"Buy " + quantity + "x " + source.getDisplayName(),
					"Shop: " + source.getDetail(), source.getWikiUrl()));
				break;
			}
			case MONSTER_DROP:
			{
				String kcNote = source.getEstimatedKc() != null
					? ("~" + String.format(java.util.Locale.ROOT, "%,d", source.getEstimatedKc() * quantity)
					+ " " + source.getAttemptUnit() + " for " + quantity
					+ (quantity == 1 ? " drop" : " drops") + " \u2014 rough average, not a guaranteed rate")
					: "Drop rate unknown \u2014 check the wiki's droptable page";
				steps.add(new PathStep(PathStep.Type.KILL_BOSS,
					source.getDisplayName() + " from " + source.getDetail(),
					withNote(kcNote, source), source.getWikiUrl()));
				break;
			}
			case QUEST_REWARD:
			{
				// The quest or diary is the work, and it is named and planned
				// with its whole chain: by the requirement above when the entry
				// carries one, here when it only names the quest in its detail
				// (Barrows gloves and "Recipe for Disaster"). What is left is
				// picking the reward up. This used to be a second step reading
				// "Complete quest for Barrows gloves", which named no quest.
				Requirement own = source.getSkillRequirement();
				boolean planned = own != null && prerequisiteResolver.activityFor(own) != null;
				Activity quest = planned ? null : prerequisiteResolver.questNamed(source.getDetail());
				if (quest != null)
				{
					expandStandaloneRequirement(new Requirement(Requirement.Type.QUEST_COMPLETE, quest.getName(), 0), state, steps,
						warnings, allowTickManipulation);
					planned = true;
				}
				if (planned)
				{
					steps.add(new PathStep(PathStep.Type.ACQUIRE_ITEM,
						"Collect " + quantity + "x " + source.getDisplayName(),
						quest != null ? "Reward from " + quest.getName() : source.getDetail(),
						source.getWikiUrl()));
				}
				else
				{
					steps.add(new PathStep(PathStep.Type.DO_QUEST,
						"Complete quest for " + source.getDisplayName(),
						source.getDetail(), source.getWikiUrl()));
				}
				break;
			}
			case CRAFT:
			{
				// Pieces that drop from the same fight are one trip, not three. A
				// brimstone ring is the eye, fang and heart of the same hydra, and
				// planned one ingredient at a time it read as "kill hydras" three
				// times over, each with its own copy of the Slayer requirement.
				//
				// What is already owned comes off first. Only the finished item
				// used to be checked against the bank, so someone holding two of
				// a ring's three parts was sent to get all three again.
				List<ItemSource.Ingredient> toGet = new ArrayList<>();
				for (ItemSource.Ingredient ingredient : source.getIngredients())
				{
					int left = stillNeeded(ingredient, ingredient.getQuantity() * quantity, state, spent,
						warnings);
					if (left > 0)
					{
						toGet.add(new ItemSource.Ingredient(ingredient.getItemId(), left));
					}
				}
				Map<String, List<ItemSource.Ingredient>> byFight = new LinkedHashMap<>();
				for (ItemSource.Ingredient ingredient : toGet)
				{
					String fight = fightOf(ingredient.getItemId());
					if (fight != null)
					{
						byFight.computeIfAbsent(fight, f -> new ArrayList<>()).add(ingredient);
					}
				}
				Set<String> plannedFights = new LinkedHashSet<>();
				for (ItemSource.Ingredient ingredient : toGet)
				{
					String fight = fightOf(ingredient.getItemId());
					List<ItemSource.Ingredient> together = fight == null ? null : byFight.get(fight);
					if (together != null && together.size() > 1)
					{
						if (plannedFights.add(fight))
						{
							// The quantities in toGet are already totals.
							planDropsTogether(together, 1, state, steps, warnings,
								allowTickManipulation);
						}
						continue;
					}
					planItem(ingredient.getItemId(), ingredient.getQuantity(), state, steps,
						warnings, visiting, allowTickManipulation, spent);
				}
				steps.add(new PathStep(PathStep.Type.ACQUIRE_ITEM,
					"Craft " + quantity + "x " + source.getDisplayName(),
					source.getDetail(), source.getWikiUrl()));
				break;
			}
			default:
				warnings.add("Unknown source type for " + itemId);
		}

		visiting.remove(key);
	}
}
