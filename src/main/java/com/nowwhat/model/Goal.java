package com.nowwhat.model;

/**
 * A player-set target for the path planner to plan a route towards.
 * Deliberately a plain discriminated-union-style class rather than a class
 * hierarchy, to keep (de)serialization and Swing form-binding simple.
 */
public class Goal
{
	public enum Type
	{
		/** Reach a skill level. skillName + targetLevel. */
		SKILL_LEVEL,
		/** Own N of an item (bank + inventory + equipment). itemId + targetQuantity. */
		ITEM_QUANTITY,
		/** Unlock/complete something already in the Activity database. activityId. */
		ACTIVITY,
		/**
		 * Bring every skill up to targetLevel. targetLevel.
		 * <p>
		 * "I want 80+ in everything" is a different question from "I want 80
		 * Thieving", and answering it one skill at a time means working out
		 * which skills are short, in what order, by hand.
		 */
		BASE_STATS,
		/**
		 * Reach a total level. targetLevel holds the total, not a skill level.
		 * <p>
		 * Which levels to take is the whole question, and the answer is the
		 * cheapest next level each time - see PathPlanner.
		 */
		TOTAL_LEVEL
	}

	private final Type type;
	private final String skillName;
	private final int targetLevel;
	private final String itemId;
	private final int targetQuantity;
	private final String activityId;
	private final String label;
	private final boolean allowTickManipulation;
	/**
	 * Whether an ITEM_QUANTITY goal counts what the player already has towards
	 * the target.
	 * <p>
	 * It does by default, since asking for 3 of something you already have 2 of
	 * is a one-item job. But that makes "how do I get one of these" unanswerable
	 * for anyone who already owns one - the plan comes back "already done", and
	 * the only way to see the route is to ask for two and read a plan for the
	 * wrong quantity. So it is the player's call, not an assumption.
	 */
	private final boolean countOwned;

	private Goal(Type type, String skillName, int targetLevel, String itemId, int targetQuantity,
		String activityId, String label, boolean allowTickManipulation)
	{
		this(type, skillName, targetLevel, itemId, targetQuantity, activityId, label,
			allowTickManipulation, true);
	}

	private Goal(Type type, String skillName, int targetLevel, String itemId, int targetQuantity,
		String activityId, String label, boolean allowTickManipulation, boolean countOwned)
	{
		this.countOwned = countOwned;
		this.type = type;
		this.skillName = skillName;
		this.targetLevel = targetLevel;
		this.itemId = itemId;
		this.targetQuantity = targetQuantity;
		this.activityId = activityId;
		this.label = label;
		this.allowTickManipulation = allowTickManipulation;
	}

	public static Goal skillLevel(String skillName, int targetLevel, boolean allowTickManipulation)
	{
		return new Goal(Type.SKILL_LEVEL, skillName.toUpperCase(), targetLevel, null, 0, null,
			targetLevel + " " + capitalize(skillName), allowTickManipulation);
	}

	public static Goal itemQuantity(String itemId, int targetQuantity, String displayName, boolean allowTickManipulation)
	{
		return itemQuantity(itemId, targetQuantity, displayName, allowTickManipulation, true);
	}

	public static Goal itemQuantity(String itemId, int targetQuantity, String displayName,
		boolean allowTickManipulation, boolean countOwned)
	{
		return new Goal(Type.ITEM_QUANTITY, null, 0, itemId.toUpperCase(), targetQuantity, null,
			displayName + " x" + targetQuantity, allowTickManipulation, countOwned);
	}

	/** Every skill at {@code level} or better. */
	public static Goal baseStats(int level, boolean allowTickManipulation)
	{
		return new Goal(Type.BASE_STATS, null, level, null, 0, null,
			level + "+ in every skill", allowTickManipulation);
	}

	/** A total level target, not a single skill's level. */
	public static Goal totalLevel(int total, boolean allowTickManipulation)
	{
		return new Goal(Type.TOTAL_LEVEL, null, total, null, 0, null,
			total + " total level", allowTickManipulation);
	}

	public static Goal activity(String activityId, String displayName, boolean allowTickManipulation)
	{
		return new Goal(Type.ACTIVITY, null, 0, null, 0, activityId, displayName, allowTickManipulation);
	}

	private static String capitalize(String s)
	{
		if (s.isEmpty())
		{
			return s;
		}
		return s.substring(0, 1).toUpperCase() + s.substring(1).toLowerCase();
	}

	public Type getType()
	{
		return type;
	}

	public String getSkillName()
	{
		return skillName;
	}

	public int getTargetLevel()
	{
		return targetLevel;
	}

	public String getItemId()
	{
		return itemId;
	}

	public int getTargetQuantity()
	{
		return targetQuantity;
	}

	public String getActivityId()
	{
		return activityId;
	}

	public String getLabel()
	{
		return label;
	}

	/**
	 * Which training intensity the planner should show for skill segments -
	 * true prefers tick-manipulation methods (falling back to normal methods
	 * only where no tick-manip method is recorded), false shows only normal
	 * methods and never falls back to tick-manipulation. Exclusive, not
	 * additive: the plan shows one intensity band per segment, not both
	 * mixed together.
	 */
	public boolean isAllowTickManipulation()
	{
		return allowTickManipulation;
	}

	/** @see #countOwned */
	public boolean isCountOwned()
	{
		return countOwned;
	}

	/**
	 * This goal as one line of text, so the last plan a player had open can be
	 * kept between sessions and offered back to them.
	 * <p>
	 * Tab-separated rather than JSON: every field is a name, a number or a flag,
	 * none of which can hold a tab, and the reader below can then be a plain
	 * split that has nothing to do with how the class happens to be laid out.
	 */
	public String encode()
	{
		return String.join("\t",
			type.name(),
			skillName == null ? "" : skillName,
			String.valueOf(targetLevel),
			itemId == null ? "" : itemId,
			String.valueOf(targetQuantity),
			activityId == null ? "" : activityId,
			allowTickManipulation ? "1" : "0",
			countOwned ? "1" : "0",
			label == null ? "" : label.replace('\t', ' '));
	}

	/**
	 * Reads back what {@link #encode()} wrote, or null for anything else. A goal
	 * saved by an older version, or damaged in the settings file, is simply not
	 * offered back - it is a convenience, and never worth failing over.
	 */
	public static Goal decode(String text)
	{
		if (text == null || text.isEmpty())
		{
			return null;
		}
		String[] parts = text.split("\t", -1);
		if (parts.length != 9)
		{
			return null;
		}
		try
		{
			Type type = Type.valueOf(parts[0]);
			String skill = parts[1].isEmpty() ? null : parts[1];
			int level = Integer.parseInt(parts[2]);
			String item = parts[3].isEmpty() ? null : parts[3];
			int quantity = Integer.parseInt(parts[4]);
			String activity = parts[5].isEmpty() ? null : parts[5];
			// A goal with nothing to aim at would plan to nowhere.
			if ((type == Type.SKILL_LEVEL && skill == null)
				|| (type == Type.ITEM_QUANTITY && item == null)
				|| (type == Type.ACTIVITY && activity == null))
			{
				return null;
			}
			return new Goal(type, skill, level, item, quantity, activity, parts[8],
				"1".equals(parts[6]), "1".equals(parts[7]));
		}
		catch (IllegalArgumentException e)
		{
			return null;
		}
	}

	/** The same goal again, planned as if the player owned none of it yet. */
	public Goal ignoringWhatIsOwned()
	{
		return new Goal(type, skillName, targetLevel, itemId, targetQuantity, activityId, label,
			allowTickManipulation, false);
	}
}
