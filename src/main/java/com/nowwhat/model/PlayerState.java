package com.nowwhat.model;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * A plain-data snapshot of the logged-in player's progress, rebuilt on every
 * refresh cycle (e.g. on GameTick or every N minutes) by NowWhatPlugin.
 * The SuggestionEngine only ever reads from this - it never talks to the
 * RuneLite Client directly, which keeps the engine unit-testable.
 */
public class PlayerState
{
	private final Map<String, Integer> skillLevels = new HashMap<>();
	private final Map<String, Long> skillXp = new java.util.HashMap<>();
	private final Set<String> completedQuests = new HashSet<>();
	private int questPoints;
	private int combatLevel;
	/** Key format "REGION_TIER", e.g. "ARDOUGNE_HARD" */
	private final Set<String> completedDiaryTiers = new HashSet<>();
	private final Map<String, Integer> bossKillCounts = new HashMap<>();
	private final Set<String> completedCombatAchievementTiers = new HashSet<>();
	/** Running Combat Achievement points total, or -1 while it has not been read. */
	private int combatAchievementPoints = -1;
	/** Collection log slots the player owns, by item name. Only reliable once the log has been opened once. */
	private final Set<String> collectionLogUnlocks = new HashSet<>();
	private int collectionLogSlotsTotal;
	private int collectionLogSlotsObtained;

	// What the player owns, keyed by RuneLite item id, summed across bank,
	// inventory and worn equipment. See ItemTracker for why the bank half of
	// this is a snapshot rather than live.
	private Map<Integer, Integer> ownedItems = new HashMap<>();
	private Set<Integer> equippedItems = new HashSet<>();
	private boolean bankSnapshotAvailable;

	public void setSkillLevel(String skill, int level)
	{
		skillLevels.put(skill.toUpperCase(), level);
	}

	/**
	 * Current experience in a skill, or 0 when it is not known.
	 * <p>
	 * Levels alone were enough while every goal named one skill: you are 76
	 * Thieving, you want 99, the xp between those is the plan. A total level
	 * goal has to compare the <em>next</em> level in 23 skills against each
	 * other, and "level 62" could be one xp short of 63 or the whole bracket
	 * away. Without the xp the cheapest-first ordering is guesswork dressed as
	 * arithmetic.
	 */
	public long getSkillXp(String skill)
	{
		Long xp = skillXp.get(skill.toUpperCase());
		return xp == null ? 0 : xp;
	}

	public void setSkillXp(String skill, long xp)
	{
		skillXp.put(skill.toUpperCase(), xp);
	}

	/** Every level read from the client, for the panel to mark finished steps. */
	public Map<String, Integer> getSkillLevels()
	{
		return java.util.Collections.unmodifiableMap(skillLevels);
	}

	public int getSkillLevel(String skill)
	{
		return skillLevels.getOrDefault(skill.toUpperCase(), 1);
	}

	public void addCompletedQuest(String questName)
	{
		completedQuests.add(questName);
	}

	public boolean isQuestComplete(String questName)
	{
		return completedQuests.contains(questName);
	}

	private final Set<String> startedQuests = new HashSet<>();

	/** Quests in progress, by name. Finished ones are not in here. */
	public Set<String> getStartedQuests()
	{
		return java.util.Collections.unmodifiableSet(startedQuests);
	}

	/** A quest that is in progress. A finished one counts as started without being added here. */
	public void addStartedQuest(String questName)
	{
		startedQuests.add(questName);
	}

	public boolean isQuestStarted(String questName)
	{
		return startedQuests.contains(questName) || completedQuests.contains(questName);
	}

	public void setQuestPoints(int qp)
	{
		this.questPoints = qp;
	}

	public int getQuestPoints()
	{
		return questPoints;
	}

	public void setCombatLevel(int level)
	{
		this.combatLevel = level;
	}

	public int getCombatLevel()
	{
		return combatLevel;
	}

	public void addCompletedDiaryTier(String regionTierKey)
	{
		completedDiaryTiers.add(regionTierKey.toUpperCase());
	}

	public boolean isDiaryTierComplete(String regionTierKey)
	{
		return completedDiaryTiers.contains(regionTierKey.toUpperCase());
	}

	public void setBossKillCount(String bossName, int kc)
	{
		bossKillCounts.put(bossName.toUpperCase(), kc);
	}

	public int getBossKillCount(String bossName)
	{
		return bossKillCounts.getOrDefault(bossName.toUpperCase(), 0);
	}

	public void addCompletedCombatAchievementTier(String tier)
	{
		completedCombatAchievementTiers.add(tier.toUpperCase());
	}

	public boolean isCombatAchievementTierComplete(String tier)
	{
		return completedCombatAchievementTiers.contains(tier.toUpperCase());
	}

	public void setCombatAchievementPoints(int points)
	{
		combatAchievementPoints = points;
	}

	private final java.util.Map<CombatAchievementTier, Integer> combatAchievementThresholds =
		new java.util.EnumMap<>(CombatAchievementTier.class);

	/** What the game itself says a tier costs for this account; zero or less is ignored. */
	public void setCombatAchievementThreshold(CombatAchievementTier tier, int points)
	{
		if (points > 0)
		{
			combatAchievementThresholds.put(tier, points);
		}
	}

	/**
	 * The points total that unlocks a tier: the game's own figure for this
	 * account where it has been read, the written-down one until then. The
	 * game's is the better number twice over. It moves by itself when Jagex
	 * adds tasks, and a group ironman's Master and Grandmaster totals are
	 * lower than everyone else's, which no single table can say.
	 */
	public int getCombatAchievementThreshold(CombatAchievementTier tier)
	{
		Integer live = combatAchievementThresholds.get(tier);
		return live != null ? live : tier.getPointsToUnlock();
	}

	/** -1 when unknown, which is not the same as having none. */
	public int getCombatAchievementPoints()
	{
		return combatAchievementPoints;
	}

	public void addCollectionLogUnlock(String itemName)
	{
		collectionLogUnlocks.add(itemName);
	}

	public boolean hasCollectionLogUnlock(String itemName)
	{
		return collectionLogUnlocks.contains(itemName);
	}

	public void setCollectionLogProgress(int obtained, int total)
	{
		this.collectionLogSlotsObtained = obtained;
		this.collectionLogSlotsTotal = total;
	}

	public int getCollectionLogSlotsObtained()
	{
		return collectionLogSlotsObtained;
	}

	public int getCollectionLogSlotsTotal()
	{
		return collectionLogSlotsTotal;
	}

	public void setOwnedItems(Map<Integer, Integer> items)
	{
		this.ownedItems = items;
	}

	/** How many of this item the player has across bank, inventory and equipment. */
	public int getOwnedCount(int itemId)
	{
		return ownedItems.getOrDefault(itemId, 0);
	}

	/** The id of everything the player has at least one of. */
	public Set<Integer> getOwnedItemIds()
	{
		return java.util.Collections.unmodifiableSet(ownedItems.keySet());
	}

	/** Boss names with a kill count on record, as they were set. */
	public Map<String, Integer> getBossKillCounts()
	{
		return java.util.Collections.unmodifiableMap(bossKillCounts);
	}

	private String slayerTask;
	private int slayerTaskRemaining;
	private int slayerTaskAssigned;

	private boolean ironman;
	private boolean freeToPlay;

	/**
	 * An ironman of any kind, group ones included: none of them can use the
	 * Grand Exchange, which is the one thing a plan needs to know about them.
	 */
	public boolean isIronman()
	{
		return ironman;
	}

	public void setIronman(boolean ironman)
	{
		this.ironman = ironman;
	}

	/**
	 * An account with no membership. False until it is known otherwise, so a
	 * member is never shown a cut-down list because a value had not arrived.
	 */
	public boolean isFreeToPlay()
	{
		return freeToPlay;
	}

	public void setFreeToPlay(boolean freeToPlay)
	{
		this.freeToPlay = freeToPlay;
	}

	/**
	 * The assigned Slayer task, how many are left to kill and how many there
	 * were to begin with; a null name for none.
	 */
	public void setSlayerTask(String name, int remaining, int assigned)
	{
		this.slayerTaskAssigned = assigned;
		this.slayerTask = name;
		this.slayerTaskRemaining = remaining;
	}

	/** What the player's Slayer master last assigned, or null when there is no task. */
	public String getSlayerTask()
	{
		return slayerTask;
	}

	/** How many the task was for when it was given; 0 when the game does not say. */
	public int getSlayerTaskAssigned()
	{
		return slayerTaskAssigned;
	}

	public int getSlayerTaskRemaining()
	{
		return slayerTaskRemaining;
	}

	public void setEquippedItems(Set<Integer> items)
	{
		this.equippedItems = items;
	}

	public boolean isEquipped(int itemId)
	{
		return equippedItems.contains(itemId);
	}

	public Set<Integer> getEquippedItems()
	{
		return equippedItems;
	}

	/**
	 * False until the player has opened their bank at least once. A plan built
	 * without this should say so rather than assume an empty bank.
	 */
	public boolean isBankSnapshotAvailable()
	{
		return bankSnapshotAvailable;
	}

	public void setBankSnapshotAvailable(boolean available)
	{
		this.bankSnapshotAvailable = available;
	}
}
