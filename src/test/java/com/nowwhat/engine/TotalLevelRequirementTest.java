package com.nowwhat.engine;

import com.nowwhat.data.ItemSourceDatabase;
import com.nowwhat.data.TrainingMethodDatabase;
import com.nowwhat.model.Activity;
import com.nowwhat.model.Goal;
import com.nowwhat.model.PathStep;
import com.nowwhat.model.PlayerState;
import com.nowwhat.model.Requirement;
import com.nowwhat.model.TrainingMethod;
import com.nowwhat.model.TrainingMethod.Intensity;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Competitive Last Man Standing: 750 total level and 30 Quest points, or 1,500
 * total level. Written as 750, and either 30 Quest points or 1,500.
 */
public class TotalLevelRequirementTest
{
	private static final List<Requirement> ENTRY = Arrays.asList(
		new Requirement(Requirement.Type.TOTAL_LEVEL, "TOTAL_LEVEL", 750),
		Requirement.anyOf(new Requirement(Requirement.Type.QUEST_POINTS, "QUEST_POINTS", 30),
			new Requirement(Requirement.Type.TOTAL_LEVEL, "TOTAL_LEVEL", 1500)));

	/** Every skill the game totals at the same level: 24 skills in all. */
	private static PlayerState allAt(int level, int questPoints)
	{
		PlayerState state = new PlayerState();
		for (String skill : PathPlanner.plannableSkills())
		{
			state.setSkillLevel(skill, level);
		}
		state.setSkillLevel("HITPOINTS", level);
		state.setQuestPoints(questPoints);
		return state;
	}

	private static boolean allowed(PlayerState state)
	{
		for (Requirement req : ENTRY)
		{
			if (!RequirementEvaluator.isMet(req, state))
			{
				return false;
			}
		}
		return true;
	}

	@Test
	public void theTotalIsEverySkillAddedUp()
	{
		assertEquals(24 * 40, PathPlanner.totalLevel(allAt(40, 0)));
	}

	@Test
	public void entryFollowsTheWikisRule()
	{
		assertFalse("under 750", allowed(allAt(30, 200)));
		assertTrue("750 and 30 Quest points", allowed(allAt(32, 30)));
		assertFalse("750 without the Quest points", allowed(allAt(32, 29)));
		assertTrue("1,500 without them", allowed(allAt(63, 0)));
	}

	/** A plan towards it trains the levels, the way a total level goal does. */
	@Test
	public void aPlanTrainsTheLevelsThatAreMissing()
	{
		Activity lms = new Activity("lms", "Last Man Standing", Activity.Category.MINIGAME, ENTRY);
		List<Activity> all = Collections.singletonList(lms);
		TrainingMethod logs = new TrainingMethod("WOODCUTTING", 1, 99, "Trees", 30000, null, null,
			Intensity.NORMAL);
		PathPlanner planner = new PathPlanner(all, new PrerequisiteResolver(all),
			TrainingMethodDatabase.of(Collections.singletonList(logs)),
			ItemSourceDatabase.of(Collections.emptyList()));

		// 24 x 31 = 744: six levels short, with the Quest points in hand.
		List<PathStep> steps = planner.plan(Goal.activity("lms", "Last Man Standing", false), allAt(31, 40))
			.getSteps();
		assertEquals(PathStep.Type.TRAIN_SKILL, steps.get(0).getType());
		assertTrue(steps.stream().noneMatch(step -> step.getTitle().startsWith("Any ONE")));
		assertEquals("Last Man Standing", steps.get(steps.size() - 1).getTitle());
	}
}
