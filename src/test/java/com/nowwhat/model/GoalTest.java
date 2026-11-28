package com.nowwhat.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** A remembered goal has to come back as the goal it was, or not at all. */
public class GoalTest
{
	private static Goal roundTrip(Goal goal)
	{
		return Goal.decode(goal.encode());
	}

	@Test
	public void aSkillGoalSurvivesBeingSaved()
	{
		Goal back = roundTrip(Goal.skillLevel("THIEVING", 99, true));

		assertEquals(Goal.Type.SKILL_LEVEL, back.getType());
		assertEquals("THIEVING", back.getSkillName());
		assertEquals(99, back.getTargetLevel());
		assertTrue(back.isAllowTickManipulation());
		assertEquals("99 Thieving", back.getLabel());
	}

	@Test
	public void anItemGoalKeepsItsQuantityAndWhetherOwnedCounts()
	{
		Goal back = roundTrip(Goal.itemQuantity("DRAGON_CLAWS", 2, "Dragon claws", false, false));

		assertEquals(Goal.Type.ITEM_QUANTITY, back.getType());
		assertEquals("DRAGON_CLAWS", back.getItemId());
		assertEquals(2, back.getTargetQuantity());
		assertFalse(back.isCountOwned());
		assertFalse(back.isAllowTickManipulation());
	}

	@Test
	public void activityBaseStatsAndTotalGoalsSurviveToo()
	{
		Goal activity = roundTrip(Goal.activity("pvm_zulrah", "Zulrah", false));
		assertEquals("pvm_zulrah", activity.getActivityId());
		assertEquals("Zulrah", activity.getLabel());

		assertEquals(80, roundTrip(Goal.baseStats(80, false)).getTargetLevel());
		assertEquals(Goal.Type.TOTAL_LEVEL, roundTrip(Goal.totalLevel(2000, false)).getType());
	}

	@Test
	public void anythingElseIsNoGoalRatherThanAnError()
	{
		assertNull(Goal.decode(null));
		assertNull(Goal.decode(""));
		assertNull(Goal.decode("not a goal"));
		assertNull(Goal.decode("NO_SUCH_TYPE\t\t1\t\t0\t\t0\t1\tx"));
		assertNull(Goal.decode("SKILL_LEVEL\tATTACK\tninety\t\t0\t\t0\t1\tx"));
		// A skill goal with no skill would plan to nowhere.
		assertNull(Goal.decode("SKILL_LEVEL\t\t99\t\t0\t\t0\t1\tx"));
	}
}
