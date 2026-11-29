package com.nowwhat.engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.nowwhat.model.Activity;
import com.nowwhat.model.PlayerState;
import com.nowwhat.model.Requirement;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import org.junit.Before;
import org.junit.Test;

public class SuggestionEngineTest
{
	private final SuggestionEngine engine = new SuggestionEngine();
	private PlayerState state;

	@Before
	public void setUp()
	{
		state = new PlayerState();
	}

	private Activity questRequiringAgility(int requiredLevel)
	{
		return new Activity("q1", "Test Quest", Activity.Category.QUEST,
			Arrays.asList(new Requirement(Requirement.Type.SKILL_LEVEL, "AGILITY", requiredLevel)));
	}

	@Test
	public void availableNowExcludesActivitiesWithUnmetRequirements()
	{
		state.setSkillLevel("AGILITY", 40);
		List<Activity> all = Arrays.asList(questRequiringAgility(50));

		assertTrue(engine.getAvailableNow(all, state).isEmpty());
	}

	@Test
	public void availableNowIncludesActivitiesWithMetRequirements()
	{
		state.setSkillLevel("AGILITY", 50);
		Activity quest = questRequiringAgility(50);
		List<Activity> all = Arrays.asList(quest);

		List<Activity> result = engine.getAvailableNow(all, state);
		assertEquals(1, result.size());
		assertEquals(quest, result.get(0));
	}

	@Test
	public void availableNowExcludesAlreadyCompletedQuests()
	{
		state.setSkillLevel("AGILITY", 50);
		state.addCompletedQuest("Test Quest");
		List<Activity> all = Arrays.asList(questRequiringAgility(50));

		assertTrue(engine.getAvailableNow(all, state).isEmpty());
	}

	@Test
	public void availableNowIsSortedByPriorityDescending()
	{
		Activity low = new Activity("low", "Low priority", Activity.Category.SKILLING, Arrays.asList(), 1);
		Activity high = new Activity("high", "High priority", Activity.Category.SKILLING, Arrays.asList(), 9);

		List<Activity> result = engine.getAvailableNow(Arrays.asList(low, high), state);

		assertEquals(2, result.size());
		assertEquals("high", result.get(0).getId());
		assertEquals("low", result.get(1).getId());
	}

	@Test
	public void almostAvailableRequiresExactlyOneUnmetRequirement()
	{
		state.setSkillLevel("AGILITY", 43); // 4 short: within CLOSE_LEVELS
		state.setSkillLevel("THIEVING", 32); // met
		Activity twoReqsOneUnmet = new Activity("a", "Two reqs", Activity.Category.DIARY, Arrays.asList(
			new Requirement(Requirement.Type.SKILL_LEVEL, "AGILITY", 47),
			new Requirement(Requirement.Type.SKILL_LEVEL, "THIEVING", 32)
		));
		Activity twoReqsBothUnmet = new Activity("b", "Two unmet", Activity.Category.DIARY, Arrays.asList(
			new Requirement(Requirement.Type.SKILL_LEVEL, "AGILITY", 47),
			new Requirement(Requirement.Type.SKILL_LEVEL, "MAGIC", 70)
		));

		List<Activity> result = engine.getAlmostAvailable(Arrays.asList(twoReqsOneUnmet, twoReqsBothUnmet), state);

		assertEquals(1, result.size());
		assertEquals("a", result.get(0).getId());
	}

	@Test
	public void almostAvailableExcludesAlreadyDoneActivities()
	{
		state.setSkillLevel("AGILITY", 40);
		state.addCompletedQuest("Test Quest");
		Activity quest = questRequiringAgility(47); // one unmet req, but already done

		assertFalse(engine.getAlmostAvailable(Arrays.asList(quest), state).contains(quest));
	}

	private Activity available(String id, Activity.Category category)
	{
		return new Activity(id, id, category,
			Arrays.asList(new Requirement(Requirement.Type.SKILL_LEVEL, "AGILITY", 10)));
	}

	@Test
	public void availableNowDropsCategoriesThePlayerSwitchedOff()
	{
		state.setSkillLevel("AGILITY", 50);
		List<Activity> all = Arrays.asList(
			available("quest", Activity.Category.QUEST),
			available("boss", Activity.Category.PVM));

		List<Activity> result = engine.getAvailableNow(all, state,
			EnumSet.of(Activity.Category.QUEST));

		assertEquals(1, result.size());
		assertEquals("boss", result.get(0).getId());
	}

	@Test
	public void availableNowKeepsCategoriesThatHaveNoSwitch()
	{
		// Only four categories have a setting. A minigame cannot be hidden,
		// so it must survive a filter that hides everything that can be.
		state.setSkillLevel("AGILITY", 50);
		List<Activity> all = Arrays.asList(available("pc", Activity.Category.MINIGAME));

		List<Activity> result = engine.getAvailableNow(all, state,
			EnumSet.of(Activity.Category.QUEST, Activity.Category.DIARY,
				Activity.Category.PVM, Activity.Category.COLLECTION_LOG));

		assertEquals(1, result.size());
	}

	@Test
	public void almostAvailableDropsCategoriesThePlayerSwitchedOff()
	{
		state.setSkillLevel("AGILITY", 43); // close enough to list
		Activity quest = questRequiringAgility(47);

		assertTrue(engine.getAlmostAvailable(Arrays.asList(quest), state,
			EnumSet.of(Activity.Category.QUEST)).isEmpty());
		assertEquals(1, engine.getAlmostAvailable(Arrays.asList(quest), state,
			EnumSet.of(Activity.Category.PVM)).size());
	}

	@Test
	public void noHiddenCategoriesMeansTheOldBehaviour()
	{
		state.setSkillLevel("AGILITY", 50);
		List<Activity> all = Arrays.asList(
			available("quest", Activity.Category.QUEST),
			available("boss", Activity.Category.PVM));

		assertEquals(engine.getAvailableNow(all, state).size(),
			engine.getAvailableNow(all, state, EnumSet.noneOf(Activity.Category.class)).size());
	}

	/**
	 * 70 Slayer used to put Cerberus (91) on the list, because one requirement
	 * away was the only test. Far-off levels are not "almost".
	 */
	@Test
	public void almostAvailableLeavesOutRequirementsThatAreFarOff()
	{
		state.setSkillLevel("SLAYER", 87);
		Activity kraken = new Activity("kraken", "Kraken", Activity.Category.PVM, Arrays.asList(
			new Requirement(Requirement.Type.SKILL_LEVEL, "SLAYER", 87 + 1)));
		Activity cerberus = new Activity("cerb", "Cerberus", Activity.Category.PVM, Arrays.asList(
			new Requirement(Requirement.Type.SKILL_LEVEL, "SLAYER", 87 + SuggestionEngine.CLOSE_LEVELS + 1)));

		List<Activity> result = engine.getAlmostAvailable(Arrays.asList(kraken, cerberus), state);

		assertEquals(1, result.size());
		assertEquals("kraken", result.get(0).getId());
	}

	/** A quest the player can start is one thing to do, so what is behind it is close. */
	@Test
	public void aMissingQuestThatCanBeStartedCountsAsAlmost()
	{
		Activity zulrah = new Activity("zulrah", "Zulrah", Activity.Category.PVM, Arrays.asList(
			new Requirement(Requirement.Type.QUEST_COMPLETE, "Regicide", 0)));
		Activity regicide = new Activity("regicide", "Regicide", Activity.Category.QUEST,
			Arrays.asList(new Requirement(Requirement.Type.SKILL_LEVEL, "AGILITY", 56)));
		state.setSkillLevel("AGILITY", 60);

		List<Activity> almost = engine.getAlmostAvailable(Arrays.asList(zulrah, regicide), state);

		assertEquals(1, almost.size());
		assertEquals("zulrah", almost.get(0).getId());
		assertEquals("Needs Regicide done first, which you can start now",
			engine.whatIsMissing(zulrah, state));
	}

	/**
	 * One missing quest used to count as close however far away the quest was.
	 * A quest the player cannot start yet is not a short step.
	 */
	@Test
	public void aMissingQuestThatCannotBeStartedIsNotAlmost()
	{
		Activity zulrah = new Activity("zulrah", "Zulrah", Activity.Category.PVM, Arrays.asList(
			new Requirement(Requirement.Type.QUEST_COMPLETE, "Regicide", 0)));
		Activity regicide = new Activity("regicide", "Regicide", Activity.Category.QUEST,
			Arrays.asList(new Requirement(Requirement.Type.SKILL_LEVEL, "AGILITY", 56)));
		state.setSkillLevel("AGILITY", 20);

		assertTrue(engine.getAlmostAvailable(Arrays.asList(zulrah, regicide), state).isEmpty());
	}

	@Test
	public void aFreePlayerIsOnlyOfferedFreeContent()
	{
		Activity members = new Activity("m", "Members thing", Activity.Category.PVM, Arrays.asList());
		Activity free = new Activity("f", "Free thing", Activity.Category.PVM, Arrays.asList())
			.asFreeToPlay();
		state.setFreeToPlay(true);

		List<Activity> offered = engine.getAvailableNow(Arrays.asList(members, free), state);

		assertEquals(1, offered.size());
		assertEquals("f", offered.get(0).getId());
	}

	@Test
	public void easierQuestsComeBeforeHarderOnes()
	{
		Activity hard = new Activity("h", "Hard", Activity.Category.QUEST, Arrays.asList(), 5)
			.withDifficulty(4);
		Activity easy = new Activity("e", "Easy", Activity.Category.QUEST, Arrays.asList(), 5)
			.withDifficulty(1);

		List<Activity> offered = engine.getAvailableNow(Arrays.asList(hard, easy), state);

		assertEquals("e", offered.get(0).getId());
	}

	/** Untried before tried, and among the untried the one nearest the player's level. */
	@Test
	public void aFightNotYetTriedComesBeforeOneAlreadyDone()
	{
		Activity done = new Activity("d", "Done Boss", Activity.Category.PVM, Arrays.asList(
			new Requirement(Requirement.Type.SKILL_LEVEL, "SLAYER", 90)), 6);
		Activity low = new Activity("l", "Low Boss", Activity.Category.PVM, Arrays.asList(
			new Requirement(Requirement.Type.SKILL_LEVEL, "SLAYER", 10)), 6);
		Activity high = new Activity("g", "High Boss", Activity.Category.PVM, Arrays.asList(
			new Requirement(Requirement.Type.SKILL_LEVEL, "SLAYER", 80)), 6);
		state.setSkillLevel("SLAYER", 95);
		state.setBossKillCount("Done Boss", 40);

		List<Activity> offered = engine.getAvailableNow(Arrays.asList(done, low, high), state);

		assertEquals("g", offered.get(0).getId());
		assertEquals("l", offered.get(1).getId());
		assertEquals("d", offered.get(2).getId());
	}

	@Test
	public void whatIsMissingNamesTheLevelAndWhereYouAre()
	{
		state.setSkillLevel("SLAYER", 87);
		Activity cerberus = new Activity("cerb", "Cerberus", Activity.Category.PVM, Arrays.asList(
			new Requirement(Requirement.Type.SKILL_LEVEL, "SLAYER", 91)));

		assertEquals("Needs 91 Slayer, you have 87", engine.whatIsMissing(cerberus, state));
	}
}
