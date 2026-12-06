package com.nowwhat.engine;

import com.nowwhat.model.Activity;
import com.nowwhat.model.CombatAchievementTier;
import com.nowwhat.model.PlayerState;
import com.nowwhat.model.Requirement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Filters and ranks activities for a given player.
 * <p>
 * Deliberately kept free of any RuneLite/Client dependency so it can be
 * unit tested with a hand-built PlayerState and doesn't need a running
 * game client.
 */
public class SuggestionEngine
{
	/**
	 * Returns activities the player is NOT yet done with, but for which every
	 * requirement is currently met (i.e. "you can do this right now"),
	 * sorted by priority descending.
	 */
	public List<Activity> getAvailableNow(List<Activity> allActivities, PlayerState state)
	{
		return getAvailableNow(allActivities, state, Collections.emptySet());
	}

	/**
	 * As {@link #getAvailableNow(List, PlayerState)}, but leaving out whole
	 * categories the player has switched off in settings.
	 * <p>
	 * A hidden category is dropped here rather than in the panel so that the
	 * "nothing is available" case stays honest: a player who has turned quests
	 * off should be told there is nothing left to do, not shown a count that
	 * includes the things being hidden from them.
	 *
	 * @param hiddenCategories categories to leave out; a category nobody has a
	 *                         switch for is simply never in this set
	 */
	public List<Activity> getAvailableNow(List<Activity> allActivities, PlayerState state,
		Set<Activity.Category> hiddenCategories)
	{
		return getAvailableNow(allActivities, state, hiddenCategories, false);
	}

	/**
	 * As above, optionally leaving out everything in the Wilderness, for the
	 * player who never wants to be sent where other players can attack them.
	 * <p>
	 * "Available" here means suggested: the game's requirements are met
	 * <em>and</em> so are the stats the wiki recommends. A fight with no
	 * requirement at all is not something to point a level 3 account at.
	 */
	public List<Activity> getAvailableNow(List<Activity> allActivities, PlayerState state,
		Set<Activity.Category> hiddenCategories, boolean hideWilderness)
	{
		List<Activity> result = new ArrayList<>();
		for (Activity activity : allActivities)
		{
			if (isHidden(activity, state, hiddenCategories, hideWilderness))
			{
				continue;
			}
			if (isAlreadyDone(activity, state))
			{
				continue;
			}
			if (meetsAllRequirements(activity, state) && unmetRecommended(activity, state).isEmpty())
			{
				result.add(activity);
			}
		}
		result.sort(Comparator.comparingInt(Activity::getPriority).reversed()
			.thenComparingInt(activity -> rankWithinCategory(activity, state)));
		return result;
	}

	/**
	 * Where an activity stands among the others of its kind; lower is sooner.
	 * <p>
	 * Priority is one number per category - every boss is a 6, every quest a 5 -
	 * so within a category the order was the order of the data file, and a
	 * maxed account was as likely to be pointed at the Giant Mole as at
	 * anything it had not already done a thousand times.
	 * <ul>
	 *   <li>A fight or minigame the player has never done comes before one they
	 *       have, and among those the one that asks most of them comes first:
	 *       it is the nearest to their level, where the list used to make no
	 *       difference between a first boss and a last one.</li>
	 *   <li>Quests go easiest first, by the wiki's own grade. A short Novice
	 *       quest is the better thing to hand someone who asked for anything.</li>
	 *   <li>Diary tiers go in tier order.</li>
	 * </ul>
	 */
	static int rankWithinCategory(Activity activity, PlayerState state)
	{
		if (activity.getCategory() == null)
		{
			return 0;
		}
		switch (activity.getCategory())
		{
			case QUEST:
				// An ungraded quest sits with the middle of the range.
				return activity.getDifficulty() == 0 ? 3 : activity.getDifficulty();
			case PVM:
			case MINIGAME:
				return (state.getBossKillCount(activity.getName()) > 0 ? 1000 : 0)
					+ (200 - asksFor(activity));
			case COLLECTION_LOG:
				// A slot from somewhere the player already goes comes first: a
				// pet is a reason to keep at a boss, not to learn one. Then, as
				// for the fights themselves, the one nearest their level.
				return (activity.getLogFrom() != null
					&& state.getBossKillCount(activity.getLogFrom()) > 0 ? 0 : 1000)
					+ (200 - asksFor(activity));
			case DIARY:
			{
				String id = activity.getId() == null ? "" : activity.getId().toUpperCase(java.util.Locale.ROOT);
				return id.endsWith("_EASY") ? 0 : id.endsWith("_MEDIUM") ? 1 : id.endsWith("_HARD") ? 2 : 3;
			}
			default:
				return 0;
		}
	}

	/** The highest level an activity requires or recommends, as a rough measure of how far along it is. */
	private static int asksFor(Activity activity)
	{
		int highest = 0;
		for (Requirement req : activity.getRequirements())
		{
			highest = Math.max(highest, levelOf(req));
		}
		for (Requirement req : activity.getRecommended())
		{
			highest = Math.max(highest, levelOf(req));
		}
		return highest;
	}

	private static int levelOf(Requirement req)
	{
		switch (req.getType())
		{
			case SKILL_LEVEL:
				return req.getThreshold();
			case COMBINED_SKILL_LEVEL:
				return req.getThreshold() / Math.max(1, req.getValue().split(",").length);
			case COMBAT_LEVEL:
				// On the same scale as a skill: combat tops out at 126.
				return req.getThreshold() * 99 / 126;
			case ANY_OF:
			{
				// The easiest way in is what the activity really asks.
				int lowest = Integer.MAX_VALUE;
				for (Requirement option : req.getAnyOf())
				{
					lowest = Math.min(lowest, levelOf(option));
				}
				return lowest == Integer.MAX_VALUE ? 0 : lowest;
			}
			default:
				return 0;
		}
	}

	/**
	 * Returns activities the player is close to unlocking - exactly one
	 * requirement away, and that one a short step (see {@link #CLOSE_LEVELS}) -
	 * so the panel can show "almost there" suggestions
	 * (e.g. "2 more Mining levels unlocks Diary tier X").
	 */
	public List<Activity> getAlmostAvailable(List<Activity> allActivities, PlayerState state)
	{
		return getAlmostAvailable(allActivities, state, Collections.emptySet());
	}

	/**
	 * As {@link #getAlmostAvailable(List, PlayerState)}, but leaving out whole
	 * categories the player has switched off in settings.
	 */
	public List<Activity> getAlmostAvailable(List<Activity> allActivities, PlayerState state,
		Set<Activity.Category> hiddenCategories)
	{
		return getAlmostAvailable(allActivities, state, hiddenCategories, false);
	}

	/** As above, optionally leaving out everything in the Wilderness. */
	public List<Activity> getAlmostAvailable(List<Activity> allActivities, PlayerState state,
		Set<Activity.Category> hiddenCategories, boolean hideWilderness)
	{
		Map<String, Activity> gates = gates(allActivities);
		List<Activity> result = new ArrayList<>();
		for (Activity activity : allActivities)
		{
			if (isHidden(activity, state, hiddenCategories, hideWilderness))
			{
				continue;
			}
			if (isAlreadyDone(activity, state))
			{
				continue;
			}
			if (isAlmost(activity, state, gates))
			{
				result.add(activity);
			}
		}
		return result;
	}

	/**
	 * Every quest, diary tier and Combat Achievement tier, by what a
	 * requirement calls it, so "one quest away" can look at the quest.
	 */
	private static Map<String, Activity> gates(List<Activity> allActivities)
	{
		Map<String, Activity> gates = new HashMap<>();
		for (Activity activity : allActivities)
		{
			if (activity.getCategory() == Activity.Category.QUEST)
			{
				gates.put(Requirement.Type.QUEST_COMPLETE + ":" + activity.getName(), activity);
				gates.put(Requirement.Type.QUEST_STARTED + ":" + activity.getName(), activity);
			}
			else if (activity.getCategory() == Activity.Category.DIARY && activity.getId() != null)
			{
				gates.put(Requirement.Type.DIARY_COMPLETE + ":"
					+ activity.getId().toUpperCase(java.util.Locale.ROOT), activity);
			}
			else if (activity.getCategory() == Activity.Category.COMBAT_ACHIEVEMENT && activity.getId() != null)
			{
				gates.put(Requirement.Type.COMBAT_ACHIEVEMENT_TIER + ":"
					+ activity.getId().toUpperCase(java.util.Locale.ROOT), activity);
			}
		}
		return gates;
	}

	/**
	 * A short step away, one of two ways: one requirement short and that one
	 * close, with the recommended stats already there; or every requirement met
	 * and only a few levels of recommended stats to go. A fight that is a
	 * requirement away and also far below its recommended stats is not close,
	 * whatever the requirement says.
	 */
	private boolean isAlmost(Activity activity, PlayerState state, Map<String, Activity> gates)
	{
		List<Requirement> recommended = unmetRecommended(activity, state);
		if (meetsAllRequirements(activity, state))
		{
			if (recommended.isEmpty())
			{
				return false;
			}
			for (Requirement req : recommended)
			{
				if (!isClose(req, state))
				{
					return false;
				}
			}
			return true;
		}
		Requirement missing = theOneMissing(activity, state);
		return missing != null && isClose(missing, state) && recommended.isEmpty()
			&& canBeStarted(missing, state, gates);
	}

	/**
	 * Whether the one quest, diary tier or Combat Achievement tier in the way
	 * is itself something the player can do now.
	 * <p>
	 * One missing quest used to count as close however far away that quest
	 * was: Zulrah was "almost there" for an account with nothing but Regicide
	 * to go, and Regicide a dozen quests and five skills off. One step deep was
	 * the whole look. Now the step has to be one the player can take.
	 */
	private boolean canBeStarted(Requirement missing, PlayerState state, Map<String, Activity> gates)
	{
		if (missing.getValue() == null)
		{
			return true;
		}
		String value = missing.getType() == Requirement.Type.QUEST_COMPLETE
			|| missing.getType() == Requirement.Type.QUEST_STARTED
			? missing.getValue() : missing.getValue().toUpperCase(java.util.Locale.ROOT);
		Activity gate = gates.get(missing.getType() + ":" + value);
		// Not a quest or tier, or one the data does not hold: nothing to look into.
		return gate == null || meetsAllRequirements(gate, state);
	}

	/** The recommended stats this player does not have yet, in the order the data lists them. */
	private List<Requirement> unmetRecommended(Activity activity, PlayerState state)
	{
		List<Requirement> unmet = new ArrayList<>();
		for (Requirement req : activity.getRecommended())
		{
			if (!isRequirementMet(req, state))
			{
				unmet.add(req);
			}
		}
		return unmet;
	}

	/**
	 * How many levels short still counts as "almost". One requirement away used
	 * to be the whole test, so 70 Slayer put Cerberus (91) on the list beside
	 * things two levels off, and on a high-level account the far-off ones were
	 * most of what was left.
	 */
	static final int CLOSE_LEVELS = 5;
	/** Quest points come a few at a time, so the margin is wider than for a level. */
	static final int CLOSE_QUEST_POINTS = 10;
	/** A total level is every skill at once, so "a few levels away" is more of them. */
	static final int CLOSE_TOTAL_LEVELS = 25;

	/** The single requirement standing in the way, or null when there are none or several. */
	private Requirement theOneMissing(Activity activity, PlayerState state)
	{
		Requirement missing = null;
		for (Requirement req : activity.getRequirements())
		{
			if (!isRequirementMet(req, state))
			{
				if (missing != null)
				{
					return null;
				}
				missing = req;
			}
		}
		return missing;
	}

	/**
	 * Whether a requirement is a short step away. A level is close within a
	 * few levels; a quest or a Combat Achievement tier is one thing to do, so
	 * it counts as close however long that thing takes - the plan says how long.
	 */
	private boolean isClose(Requirement req, PlayerState state)
	{
		switch (req.getType())
		{
			case SKILL_LEVEL:
				return req.getThreshold() - state.getSkillLevel(req.getValue()) <= CLOSE_LEVELS;
			case COMBAT_LEVEL:
				return req.getThreshold() - state.getCombatLevel() <= CLOSE_LEVELS;
			case COMBINED_SKILL_LEVEL:
				return req.getThreshold() - combinedLevel(req, state) <= CLOSE_LEVELS;
			case QUEST_POINTS:
				return req.getThreshold() - state.getQuestPoints() <= CLOSE_QUEST_POINTS;
			case TOTAL_LEVEL:
				return req.getThreshold() - PathPlanner.totalLevel(state) <= CLOSE_TOTAL_LEVELS;
			case ANY_OF:
				for (Requirement option : req.getAnyOf())
				{
					if (isClose(option, state))
					{
						return true;
					}
				}
				return false;
			default:
				return true;
		}
	}

	/**
	 * The line under an "Almost there" suggestion saying what is in the way,
	 * e.g. "Needs 91 Slayer, you have 87". Null when nothing is missing or more
	 * than one thing is.
	 */
	public String whatIsMissing(Activity activity, PlayerState state)
	{
		if (meetsAllRequirements(activity, state))
		{
			List<Requirement> recommended = unmetRecommended(activity, state);
			if (recommended.isEmpty())
			{
				return null;
			}
			// Said as a recommendation, not a need: nothing stops the player
			// going now, and the line should not claim otherwise.
			List<String> parts = new ArrayList<>();
			for (Requirement req : recommended)
			{
				parts.add(describe(req, state));
			}
			return "Recommended " + String.join(", and ", parts);
		}
		Requirement missing = theOneMissing(activity, state);
		return missing == null ? null : "Needs " + describe(missing, state);
	}

	private String describe(Requirement req, PlayerState state)
	{
		switch (req.getType())
		{
			case SKILL_LEVEL:
				return req.getThreshold() + " " + titleCase(req.getValue())
					+ ", you have " + state.getSkillLevel(req.getValue());
			case COMBAT_LEVEL:
				return "combat level " + req.getThreshold() + ", you are " + state.getCombatLevel();
			case COMBINED_SKILL_LEVEL:
			{
				List<String> names = new ArrayList<>();
				for (String skill : req.getValue().split(","))
				{
					names.add(titleCase(skill.trim()));
				}
				return req.getThreshold() + " " + String.join(" + ", names)
					+ " combined, you have " + combinedLevel(req, state);
			}
			case QUEST_POINTS:
				return req.getThreshold() + " Quest points, you have " + state.getQuestPoints();
			case TOTAL_LEVEL:
				return "a total level of " + req.getThreshold() + ", you have "
					+ PathPlanner.totalLevel(state);
			case QUEST_COMPLETE:
				// Only listed when the quest can be started, so say so.
				return req.getValue() + " done first, which you can start now";
			case QUEST_STARTED:
				return req.getValue() + " started first, which you can do now";
			case COMBAT_ACHIEVEMENT_TIER:
			{
				CombatAchievementTier tier = CombatAchievementTier.fromKey(req.getValue());
				return (tier != null ? "the " + tier.getLabel() : req.getValue())
					+ " Combat Achievement tier first";
			}
			case ANY_OF:
			{
				// Only the options that are close: the far ones are not what
				// put this on the list.
				List<String> close = new ArrayList<>();
				for (Requirement option : req.getAnyOf())
				{
					if (isClose(option, state))
					{
						close.add(describe(option, state));
					}
				}
				return String.join(", or ", close);
			}
			default:
				return req.getValue();
		}
	}

	private static int combinedLevel(Requirement req, PlayerState state)
	{
		int total = 0;
		for (String skill : req.getValue().split(","))
		{
			total += state.getSkillLevel(skill.trim());
		}
		return total;
	}

	private static String titleCase(String skill)
	{
		String lower = skill.toLowerCase(java.util.Locale.ROOT);
		return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
	}

	/** An activity with no category at all is never hidden: it has no switch. */
	private boolean isHidden(Activity activity, PlayerState state,
		Set<Activity.Category> hiddenCategories, boolean hideWilderness)
	{
		if (hideWilderness && activity.isWilderness())
		{
			return true;
		}
		// A free player cannot do members' content whatever their levels say.
		if (state.isFreeToPlay() && !activity.isFreeToPlay())
		{
			return true;
		}
		return activity.getCategory() != null && hiddenCategories.contains(activity.getCategory());
	}

	private boolean isAlreadyDone(Activity activity, PlayerState state)
	{
		return RequirementEvaluator.isAlreadyDone(activity, state);
	}

	private boolean meetsAllRequirements(Activity activity, PlayerState state)
	{
		for (Requirement req : activity.getRequirements())
		{
			if (!isRequirementMet(req, state))
			{
				return false;
			}
		}
		return true;
	}

	private boolean isRequirementMet(Requirement req, PlayerState state)
	{
		return RequirementEvaluator.isMet(req, state);
	}
}
