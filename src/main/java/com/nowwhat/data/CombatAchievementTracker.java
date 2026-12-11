package com.nowwhat.data;

import net.runelite.api.Client;
import net.runelite.api.gameval.VarbitID;

/**
 * Reads Combat Achievement tier completion out of varbits.
 *
 * <p>Unlike the collection log, this needs no interface scraping and no
 * snapshotting: the game keeps one varbit per tier and the client has them
 * for the whole session, so tier completion is simply readable whenever the
 * player is logged in.
 *
 * <p>The tier varbits are progress counters rather than plain flags - 0 is
 * not started, 1 is in progress, 2 is complete - which is the same shape as
 * the Karamja diary varbits. If a completed tier ever fails to register, that
 * threshold is the first thing to check with the Var Inspector in developer
 * mode.
 *
 * <p>Keys written here are {@code CA_<TIER>}, matching both the activity ids
 * in activities.json and the values a {@code COMBAT_ACHIEVEMENT_TIER}
 * requirement uses, so "have I done this tier" and "does this need that tier"
 * agree on one spelling.
 */
public class CombatAchievementTracker
{
	private static final int COMPLETE = 2;

	private static final String[] TIERS = {
		"EASY", "MEDIUM", "HARD", "ELITE", "MASTER", "GRANDMASTER"
	};

	private static final int[] TIER_VARBITS = {
		VarbitID.CA_TIER_STATUS_EASY,
		VarbitID.CA_TIER_STATUS_MEDIUM,
		VarbitID.CA_TIER_STATUS_HARD,
		VarbitID.CA_TIER_STATUS_ELITE,
		VarbitID.CA_TIER_STATUS_MASTER,
		VarbitID.CA_TIER_STATUS_GRANDMASTER,
	};

	/** The points total each tier unlocks at, as the game holds it for this account. */
	private static final int[] THRESHOLD_VARBITS = {
		VarbitID.CA_THRESHOLD_EASY,
		VarbitID.CA_THRESHOLD_MEDIUM,
		VarbitID.CA_THRESHOLD_HARD,
		VarbitID.CA_THRESHOLD_ELITE,
		VarbitID.CA_THRESHOLD_MASTER,
		VarbitID.CA_THRESHOLD_GRANDMASTER,
	};

	/** Whether a change to this varbit changes what {@link #readInto} would say. */
	public static boolean watches(int varbitId)
	{
		if (varbitId == VarbitID.CA_POINTS)
		{
			return true;
		}
		for (int i = 0; i < TIER_VARBITS.length; i++)
		{
			if (TIER_VARBITS[i] == varbitId || THRESHOLD_VARBITS[i] == varbitId)
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * Populates completed Combat Achievement tiers on the state accumulator.
	 * Call once per refresh cycle from the plugin, on the client thread.
	 */
	public void readInto(Client client, com.nowwhat.model.PlayerState state)
	{
		for (int i = 0; i < TIERS.length; i++)
		{
			if (client.getVarbitValue(TIER_VARBITS[i]) >= COMPLETE)
			{
				state.addCompletedCombatAchievementTier("CA_" + TIERS[i]);
			}
		}

		// The running total every tier threshold is measured against. Read
		// alongside the tier flags so "how far am I from Master" can be
		// answered with a number rather than a wiki link. If the panel ever
		// shows a total that disagrees with the in-game interface, check
		// this varbit in the Var Inspector first.
		state.setCombatAchievementPoints(client.getVarbitValue(VarbitID.CA_POINTS));

		// What each tier costs, from the game rather than from the table in
		// CombatAchievementTier, which is only as fresh as its last edit. A
		// zero means the value has not arrived, and the table stands in.
		com.nowwhat.model.CombatAchievementTier[] tiers = com.nowwhat.model.CombatAchievementTier.values();
		for (int i = 0; i < tiers.length; i++)
		{
			state.setCombatAchievementThreshold(tiers[i], client.getVarbitValue(THRESHOLD_VARBITS[i]));
		}
	}
}
