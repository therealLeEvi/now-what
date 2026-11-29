package com.nowwhat;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.nowwhat.model.Activity;
import com.nowwhat.model.PathStep;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.Test;

/**
 * The one-line summary over a long plan, and the draw behind "Surprise me".
 * Both are plain functions of a list, so neither needs a panel built.
 */
public class PlanSummaryTest
{
	private static PathStep train(String skill, int from, int to)
	{
		String title = skill.charAt(0) + skill.substring(1).toLowerCase() + " " + from + " \u2192 " + to;
		return new PathStep(PathStep.Type.TRAIN_SKILL, title,
			Collections.singletonList(new PathStep.Option("Method", null, null)))
			.withLevels(skill, from, to);
	}

	@Test
	public void aLongPlanSaysWhatIsInItAndWhereToStart()
	{
		List<PathStep> steps = Arrays.asList(
			train("AGILITY", 52, 60),
			train("AGILITY", 60, 70),
			train("THIEVING", 40, 50),
			new PathStep(PathStep.Type.DO_QUEST, "The Dig Site", null, null),
			new PathStep(PathStep.Type.DO_QUEST, "Temple of Ikov", null, null),
			new PathStep(PathStep.Type.ACQUIRE_ITEM, "Buy 1x Rope", null, null),
			new PathStep(PathStep.Type.DO_QUEST, "Desert Treasure I", null, null, true));

		assertEquals("In this plan: 2 skills to train, 2 quests and 1 thing to get. "
			+ "Start at the top, with Agility 52 to 60.", PlanView.summary(steps));
	}

	@Test
	public void aShortPlanNeedsNoSummary()
	{
		assertNull(PlanView.summary(Arrays.asList(
			train("AGILITY", 52, 60),
			new PathStep(PathStep.Type.DO_QUEST, "The Dig Site", null, null),
			new PathStep(PathStep.Type.DO_QUEST, "Desert Treasure I", null, null, true))));
	}

	/**
	 * On a new account nearly everything open is a quest. Drawn from one pool,
	 * the roll was a quest nineteen times in twenty; each kind now gets a turn.
	 */
	@Test
	public void theRollGivesEachKindOfThingAFairTurn()
	{
		List<Activity> pool = new ArrayList<>();
		for (int i = 0; i < 40; i++)
		{
			pool.add(new Activity("q" + i, "Quest " + i, Activity.Category.QUEST, Collections.emptyList()));
		}
		pool.add(new Activity("boss", "Boss", Activity.Category.PVM, Collections.emptyList()));
		pool.add(new Activity("game", "Game", Activity.Category.MINIGAME, Collections.emptyList()));

		Random random = new Random(7);
		int quests = 0;
		for (int i = 0; i < 3000; i++)
		{
			if (NowWhatPanel.pick(pool, random).getCategory() == Activity.Category.QUEST)
			{
				quests++;
			}
		}
		assertTrue("quests were " + quests + " of 3000 rolls", quests > 800 && quests < 1200);
	}

	/** The front of a kind's list is what the engine ranked first, and is drawn more often. */
	@Test
	public void theRollLeansTowardTheFrontOfTheList()
	{
		List<Activity> pool = new ArrayList<>();
		for (int i = 0; i < 10; i++)
		{
			pool.add(new Activity("b" + i, "Boss " + i, Activity.Category.PVM, Collections.emptyList()));
		}
		Random random = new Random(7);
		int first = 0;
		int last = 0;
		for (int i = 0; i < 6000; i++)
		{
			String id = NowWhatPanel.pick(pool, random).getId();
			first += id.equals("b0") ? 1 : 0;
			last += id.equals("b9") ? 1 : 0;
		}
		assertTrue(first + " against " + last, first > last * 2);
	}

	/** A "Buy" step says what it costs; nothing while the price is unknown. */
	@Test
	public void aBuyStepSaysWhatItCosts()
	{
		assertEquals("About 150 gp at Grand Exchange prices", PlanView.priceLine(150, 1));
		assertEquals("About 3,000 gp at Grand Exchange prices (150 gp each)", PlanView.priceLine(150, 20));
		assertNull(PlanView.priceLine(0, 5));
		assertNull(PlanView.priceLine(-1, 5));
	}
}
