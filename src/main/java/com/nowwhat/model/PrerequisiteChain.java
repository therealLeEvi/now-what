package com.nowwhat.model;

import java.util.List;

/**
 * Result of resolving "what do I need to do to unlock X".
 */
public class PrerequisiteChain
{
	private final Activity target;
	private final boolean alreadyUnlocked;
	/** Other activities (quests/diary tiers) you must complete first, in the order to do them. */
	private final List<Activity> requiredActivitiesInOrder;
	/** Requirements that aren't themselves a trackable activity (skill levels, KC, QP, combat level). */
	private final List<Requirement> standaloneRequirements;
	/** Requirement values referenced (e.g. a quest name) that weren't found in the activity database - can't be chained further. */
	private final List<String> unresolvedReferences;
	/**
	 * Which quest or tier along the chain asked for each standalone
	 * requirement, by the requirement object itself. A plan for Desert
	 * Treasure II trains nine skills, and without this it could not say which
	 * of a dozen quests any one of them was for.
	 */
	private final java.util.Map<Requirement, String> askedBy;

	public PrerequisiteChain(Activity target, boolean alreadyUnlocked, List<Activity> requiredActivitiesInOrder,
		List<Requirement> standaloneRequirements, List<String> unresolvedReferences)
	{
		this.target = target;
		this.alreadyUnlocked = alreadyUnlocked;
		this.requiredActivitiesInOrder = requiredActivitiesInOrder;
		this.standaloneRequirements = standaloneRequirements;
		this.unresolvedReferences = unresolvedReferences;
		this.askedBy = new java.util.IdentityHashMap<>();
	}

	/** As above, with who asked for each standalone requirement. */
	public PrerequisiteChain(Activity target, boolean alreadyUnlocked, List<Activity> requiredActivitiesInOrder,
		List<Requirement> standaloneRequirements, List<String> unresolvedReferences,
		java.util.Map<Requirement, String> askedBy)
	{
		this.target = target;
		this.alreadyUnlocked = alreadyUnlocked;
		this.requiredActivitiesInOrder = requiredActivitiesInOrder;
		this.standaloneRequirements = standaloneRequirements;
		this.unresolvedReferences = unresolvedReferences;
		this.askedBy = askedBy;
	}

	private java.util.Set<String> startOnly = java.util.Collections.emptySet();

	/** Names the quests on this chain that only have to be started. */
	public PrerequisiteChain startOnly(java.util.Set<String> questNames)
	{
		this.startOnly = questNames;
		return this;
	}

	private java.util.Map<String, String> partWay = java.util.Collections.emptyMap();

	/** For the quests that have to be part-way done: how far, by quest name. */
	public PrerequisiteChain partWay(java.util.Map<String, String> notes)
	{
		this.partWay = notes;
		return this;
	}

	/** How far into a start-only quest the chain needs the player, or null when begun is enough. */
	public String partWayNote(Activity activity)
	{
		return activity == null ? null : partWay.get(activity.getName());
	}

	/** True for a quest on the chain that has to be begun and no more. */
	public boolean isStartOnly(Activity activity)
	{
		return activity != null && startOnly.contains(activity.getName());
	}

	/** The name of the activity that asked for this requirement, or null when it is not known. */
	public String askedBy(Requirement requirement)
	{
		return askedBy.get(requirement);
	}

	public Activity getTarget()
	{
		return target;
	}

	public boolean isAlreadyUnlocked()
	{
		return alreadyUnlocked;
	}

	public List<Activity> getRequiredActivitiesInOrder()
	{
		return requiredActivitiesInOrder;
	}

	public List<Requirement> getStandaloneRequirements()
	{
		return standaloneRequirements;
	}

	public List<String> getUnresolvedReferences()
	{
		return unresolvedReferences;
	}
}
