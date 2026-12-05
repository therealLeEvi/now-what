package com.nowwhat.engine;

import com.nowwhat.model.Requirement;
import com.nowwhat.model.PlayerState;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.nowwhat.model.PathStep;
import com.nowwhat.model.TrainingMethod;
import com.nowwhat.model.TrainingMethod.Intensity;
import com.nowwhat.model.TrainingMethod.Risk;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class SkillPathPlannerTest
{
	private final SkillPathPlanner planner = new SkillPathPlanner();

	private static TrainingMethod normal(int min, int max, String name, Integer xpHr)
	{
		return new TrainingMethod("MINING", min, max, name, xpHr, null, null, Intensity.NORMAL);
	}

	private static TrainingMethod tick(int min, int max, String name, Integer xpHr)
	{
		return new TrainingMethod("MINING", min, max, name, xpHr, null, null, Intensity.TICK_MANIPULATION);
	}

	private static TrainingMethod wilderness(int min, int max, String name, Integer xpHr)
	{
		return new TrainingMethod("MINING", min, max, name, xpHr, null, null, Intensity.NORMAL, Risk.PVP);
	}

	@Test
	public void noDataProducesNoStepsAndAWarning()
	{
		List<String> warnings = new ArrayList<>();
		List<PathStep> steps = planner.plan("MINING", 1, 50, new ArrayList<>(), false, warnings);

		assertTrue(steps.isEmpty());
		assertEquals(1, warnings.size());
	}

	@Test
	public void alreadyAtOrAboveTargetProducesNoSteps()
	{
		List<String> warnings = new ArrayList<>();
		List<PathStep> steps = planner.plan("MINING", 50, 40,
			Arrays.asList(normal(1, 99, "Iron ore", 20000)), false, warnings);

		assertTrue(steps.isEmpty());
		assertTrue(warnings.isEmpty());
	}

	@Test
	public void segmentsSplitAtMethodBoundaries()
	{
		// Two non-overlapping methods covering the full range: expect exactly
		// two segments, split precisely at the boundary between them.
		List<TrainingMethod> methods = Arrays.asList(
			normal(1, 15, "Copper/Tin", 8000),
			normal(15, 40, "Iron ore", 20000)
		);
		List<String> warnings = new ArrayList<>();

		List<PathStep> steps = planner.plan("MINING", 1, 40, methods, false, warnings);

		assertEquals(2, steps.size());
		assertTrue(steps.get(0).getTitle().contains("1"));
		assertTrue(steps.get(0).getTitle().contains("15"));
		assertTrue(steps.get(1).getTitle().contains("15"));
		assertTrue(steps.get(1).getTitle().contains("40"));
		assertTrue(warnings.isEmpty());
	}

	@Test
	public void overlappingNormalMethodsAreAllOfferedAsAlternatives()
	{
		// The exact scenario from the conversation: several normal methods,
		// none pruned, all offered together with the widest-agreement range
		// grouped as one step.
		List<TrainingMethod> methods = Arrays.asList(
			normal(40, 99, "Motherlode Mine", 45000),
			normal(43, 99, "Blast Mine", 50000),
			normal(40, 99, "Gem rocks", 35000),
			normal(45, 99, "Calcified rocks", 40000)
		);
		List<String> warnings = new ArrayList<>();

		List<PathStep> steps = planner.plan("MINING", 40, 99, methods, false, warnings);

		// Breakpoints at 40, 43, 45, 99 -> three segments.
		assertEquals(3, steps.size());

		// Segment [40,43): only Motherlode + Gem rocks cover it.
		assertEquals(2, steps.get(0).getAlternatives().size());
		// Segment [43,45): Motherlode + Gem rocks + Blast Mine.
		assertEquals(3, steps.get(1).getAlternatives().size());
		// Segment [45,99): all four.
		assertEquals(4, steps.get(2).getAlternatives().size());

		// Every step should offer a choice given more than one alternative.
		assertTrue(steps.get(2).hasChoice());
	}

	@Test
	public void alternativesAreSortedByXpPerHourDescending()
	{
		List<TrainingMethod> methods = Arrays.asList(
			normal(1, 99, "Slow method", 10000),
			normal(1, 99, "Fast method", 50000),
			normal(1, 99, "Medium method", 25000)
		);
		List<String> warnings = new ArrayList<>();

		List<PathStep> steps = planner.plan("MINING", 1, 99, methods, false, warnings);

		assertEquals(1, steps.size());
		List<PathStep.Option> options = steps.get(0).getAlternatives();
		assertEquals(3, options.size());
		// Titles are the bare method name now, so these compare exactly.
		assertEquals("Fast method", options.get(0).getTitle());
		assertEquals("Medium method", options.get(1).getTitle());
		assertEquals("Slow method", options.get(2).getTitle());
	}

	@Test
	public void wildernessMethodsAreFlaggedAndShownAlongsideSafeOnes()
	{
		// The reason risk is recorded at all: a rate alone can't tell you that
		// one of these two options can get you killed by another player.
		List<TrainingMethod> methods = Arrays.asList(
			wilderness(1, 99, "Wilderness rocks", 90000),
			normal(1, 99, "Safe rocks", 80000)
		);
		List<String> riskWarnings = new ArrayList<>();

		List<PathStep> riskSteps = planner.plan("MINING", 1, 40, methods, false, riskWarnings);

		assertEquals(1, riskSteps.size());
		List<PathStep.Option> riskOptions = riskSteps.get(0).getAlternatives();
		// Risk is flagged, not filtered - the safe option stays on the list.
		assertEquals(2, riskOptions.size());
		// The flag travels as data rather than as text welded into the name, so
		// the panel can render it as a tag instead of a longer sentence.
		//
		// It is listed after the safe one although it is faster: the first
		// option is the one a plan reads as recommending, and a rate is not
		// reason enough to recommend somewhere the player can be killed.
		assertEquals("Safe rocks", riskOptions.get(0).getTitle());
		assertTrue(!riskOptions.get(0).isPvpRisk());
		assertEquals("Wilderness rocks", riskOptions.get(1).getTitle());
		assertTrue(riskOptions.get(1).isPvpRisk());
	}

	@Test
	public void wildernessMethodsAreLeftOutWhenThePlayerHasSwitchedTheWildernessOff()
	{
		List<TrainingMethod> methods = Arrays.asList(
			wilderness(1, 99, "Wilderness rocks", 90000),
			normal(1, 99, "Safe rocks", 80000)
		);
		SkillPathPlanner avoiding = new SkillPathPlanner();
		avoiding.setAvoidWilderness(() -> true);

		List<PathStep> steps = avoiding.plan("MINING", 1, 40, methods, false, new ArrayList<>());

		assertEquals(1, steps.size());
		assertEquals(1, steps.get(0).getAlternatives().size());
		assertEquals("Safe rocks", steps.get(0).getAlternatives().get(0).getTitle());
	}

	@Test
	public void aWildernessMethodIsKeptWhenItIsTheOnlyOneThereIs()
	{
		// Switched off or not, a range with no method at all is a worse answer
		// than one with a warning on it.
		List<TrainingMethod> methods = Arrays.asList(wilderness(1, 99, "Wilderness rocks", 90000));
		SkillPathPlanner avoiding = new SkillPathPlanner();
		avoiding.setAvoidWilderness(() -> true);

		List<PathStep> steps = avoiding.plan("MINING", 1, 40, methods, false, new ArrayList<>());

		assertEquals(1, steps.size());
		assertTrue(steps.get(0).getAlternatives().get(0).isPvpRisk());
	}

	@Test
	public void safeMethodsCarryNoRiskLabel()
	{
		List<String> warnings = new ArrayList<>();
		List<PathStep> steps = planner.plan("MINING", 1, 40,
			Arrays.asList(normal(1, 99, "Iron ore", 20000)), false, warnings);

		assertTrue(!steps.get(0).getAlternatives().get(0).isPvpRisk());
	}

	@Test
	public void adjacentSegmentsResolvingToTheSameMethodsAreMerged()
	{
		// A finely level-bracketed tick method (as 1.5-tick teaks are, running
		// 93k at 35 to 222k at 90) adds breakpoints the normal plan has no use
		// for. Without merging, a normal-pace player got consecutive steps
		// listing the identical single method.
		List<TrainingMethod> methods = Arrays.asList(
			normal(1, 99, "Steady rocks", 30000),
			tick(1, 25, "Tick rocks A", 90000),
			tick(25, 50, "Tick rocks B", 120000),
			tick(50, 99, "Tick rocks C", 150000)
		);
		List<String> warnings = new ArrayList<>();

		List<PathStep> normalPlan = planner.plan("MINING", 1, 70, methods, false, warnings);

		// One unbroken step, not three slices of the same method.
		assertEquals(1, normalPlan.size());
		assertEquals(1, normalPlan.get(0).getAlternatives().size());
		assertTrue(normalPlan.get(0).getTitle().contains("1"));
		assertTrue(normalPlan.get(0).getTitle().contains("70"));

		// The tick plan still gets every bracket, because each one is a
		// genuinely different method with a different rate.
		List<PathStep> tickPlan = planner.plan("MINING", 1, 70, methods, true, new ArrayList<>());
		assertEquals(3, tickPlan.size());
	}

	@Test
	public void mergingStopsWhereTheMethodSetActuallyChanges()
	{
		List<TrainingMethod> methods = Arrays.asList(
			normal(1, 99, "Steady rocks", 30000),
			normal(40, 99, "Better rocks", 50000)
		);
		List<String> warnings = new ArrayList<>();

		List<PathStep> steps = planner.plan("MINING", 1, 60, methods, false, warnings);

		assertEquals(2, steps.size());
		assertEquals(1, steps.get(0).getAlternatives().size());
		assertEquals(2, steps.get(1).getAlternatives().size());
	}

	@Test
	public void questRouteMethodsCarryTheirQuestsIntoTheOption()
	{
		// A rate-less "do these quests" method has to reach the panel with its
		// quest names attached, or the panel has nothing to hand to Quest Helper.
		TrainingMethod quests = new TrainingMethod("MINING", 1, 40, "Quests", null,
			"These cover the early levels", null, Intensity.NORMAL);
		TrainingMethod grind = normal(1, 40, "Copper ore", 20000);
		List<String> warnings = new ArrayList<>();

		List<PathStep> steps = planner.plan("MINING", 1, 30,
			Arrays.asList(quests, grind), false, warnings);

		assertEquals(1, steps.size());
		// Training leads - the quest route is an alternative the panel keeps
		// visible, not the headline for the whole bracket.
		assertTrue(steps.get(0).getAlternatives().get(0).getTitle().contains("Copper ore"));
		assertEquals("Quests", steps.get(0).getAlternatives().get(1).getTitle());
	}

	/**
	 * The judgement has to survive the trip from methods.json to the card, or
	 * the data is recorded and never seen.
	 */
	@Test
	public void attentionTravelsFromTheMethodToTheOption()
	{
		TrainingMethod hard = normal(1, 99, "Two-tick sap cycle", 130000)
			.withAttention(TrainingMethod.Attention.DEMANDING);
		TrainingMethod easy = normal(1, 99, "One tree every four minutes", 66000)
			.withAttention(TrainingMethod.Attention.AFK);

		List<PathStep> steps = new SkillPathPlanner().plan("MINING", 1, 99,
			java.util.Arrays.asList(hard, easy), false, new ArrayList<>());

		assertEquals(1, steps.size());
		java.util.Map<String, TrainingMethod.Attention> byName = new java.util.HashMap<>();
		for (PathStep.Option option : steps.get(0).getAlternatives())
		{
			byName.put(option.getTitle(), option.getAttention());
		}
		assertEquals(TrainingMethod.Attention.DEMANDING, byName.get("Two-tick sap cycle"));
		assertEquals(TrainingMethod.Attention.AFK, byName.get("One tree every four minutes"));
	}

	/** Xp already gained inside the starting level comes off the first step, and only that. */
	@Test
	public void xpAlreadyGainedInTheCurrentLevelIsNotPlannedAgain()
	{
		List<TrainingMethod> methods =
			java.util.Collections.singletonList(normal(1, 99, "Motherlode Mine", 40000));
		long full = XpTable.xpBetween(82, 85);
		long halfway = XpTable.xpForLevel(82) + 100000;

		List<PathStep> steps = new SkillPathPlanner().plan("MINING", 82, 85, methods, false,
			new ArrayList<>(), halfway);
		assertEquals(full - 100000, steps.get(0).getXpCost());

		// Xp that does not belong to the starting level says nothing about it.
		steps = new SkillPathPlanner().plan("MINING", 82, 85, methods, false,
			new ArrayList<>(), XpTable.xpForLevel(60) + 5);
		assertEquals(full, steps.get(0).getXpCost());
	}

	/**
	 * An unjudged method must come through as null, not ORDINARY. The panel
	 * prints nothing either way, but conflating the two would turn "nobody has
	 * assessed this" into a claim that it is unremarkable.
	 */
	@Test
	public void anUnjudgedMethodReachesTheOptionWithNoJudgement()
	{
		List<PathStep> steps = new SkillPathPlanner().plan("MINING", 1, 99,
			java.util.Collections.singletonList(normal(1, 99, "Motherlode Mine", 40000)),
			false, new ArrayList<>());

		assertEquals(1, steps.size());
		assertNull(steps.get(0).getAlternatives().get(0).getAttention());
	}

	/**
	 * The shopping list is the range's xp divided by one action's xp. This is
	 * the arithmetic a player was leaving the client to do in a wiki tab, so it
	 * had better be right.
	 */
	@Test
	public void aShoppingListIsTheRangeXpOverTheActionXp()
	{
		// 1 -> 2 Mining is 83 xp; at 10 xp an action that is 9 actions, rounded up.
		TrainingMethod method = normal(1, 99, "Offering bones", 50000)
			.withConsumption(10, new TrainingMethod.Consumed("Dragon bones", 1));

		List<PathStep> steps = new SkillPathPlanner().plan("MINING", 1, 2,
			java.util.Collections.singletonList(method), false, new ArrayList<>());

		List<PathStep.Option.Needed> needed = steps.get(0).getAlternatives().get(0).getNeeded();
		assertEquals(1, needed.size());
		assertEquals("Dragon bones", needed.get(0).getItem());
		assertEquals(9, needed.get(0).getQuantity());
	}

	/** Two logs a shield means twice the logs, not twice the actions. */
	@Test
	public void aConsumedQuantityPerActionMultiplies()
	{
		TrainingMethod method = normal(1, 99, "Redwood shields", 50000)
			.withConsumption(10, new TrainingMethod.Consumed("Redwood logs", 2));

		List<PathStep> steps = new SkillPathPlanner().plan("MINING", 1, 2,
			java.util.Collections.singletonList(method), false, new ArrayList<>());

		List<PathStep.Option.Needed> needed = steps.get(0).getAlternatives().get(0).getNeeded();
		assertEquals(18, needed.get(0).getQuantity());
	}

	/**
	 * Most methods do not consume anything countable - a minigame, a stretch of
	 * combat - and must come through with no list rather than an empty-looking
	 * one the panel would still head "Buy".
	 */
	@Test
	public void aMethodWithNoCountableActionHasNoShoppingList()
	{
		List<PathStep> steps = new SkillPathPlanner().plan("MINING", 1, 99,
			java.util.Collections.singletonList(normal(1, 99, "Motherlode Mine", 40000)),
			false, new ArrayList<>());

		assertTrue(steps.get(0).getAlternatives().get(0).getNeeded().isEmpty());
	}

	/**
	 * A method behind a quest the player has not done gives way to one they can
	 * use, whatever its rate, and says what it is waiting for.
	 */
	@Test
	public void aMethodThePlayerCannotUseYetGoesBehindOneTheyCan()
	{
		TrainingMethod sepulchre = normal(52, 62, "Hallowed Sepulchre", 60000).withRequirements(
			new Requirement(Requirement.Type.QUEST_COMPLETE, "Sins of the Father", 0));
		TrainingMethod rooftop = normal(52, 62, "Rooftop", 45000);
		PlayerState state = new PlayerState();

		List<PathStep> steps = planner.plan("MINING", 52, 62, Arrays.asList(sepulchre, rooftop), false,
			new ArrayList<>(), 0, state);

		List<PathStep.Option> options = steps.get(0).getAlternatives();
		assertEquals("Rooftop", options.get(0).getTitle());
		assertEquals("Hallowed Sepulchre", options.get(1).getTitle());
		assertEquals("Needs Sins of the Father first.", options.get(1).getDetail());

		// With the quest done it is simply the faster method again.
		state.addCompletedQuest("Sins of the Father");
		steps = planner.plan("MINING", 52, 62, Arrays.asList(sepulchre, rooftop), false,
			new ArrayList<>(), 0, state);
		assertEquals("Hallowed Sepulchre", steps.get(0).getAlternatives().get(0).getTitle());
		assertNull(steps.get(0).getAlternatives().get(0).getDetail());
	}

	@Test
	public void aFreePlayerIsGivenFreeMethodsWhereThereAreAny()
	{
		TrainingMethod members = normal(1, 50, "Members rock", 90000);
		TrainingMethod free = normal(1, 30, "Free rock", 20000).asFreeToPlay();
		PlayerState state = new PlayerState();
		state.setFreeToPlay(true);
		List<String> warnings = new ArrayList<>();

		List<PathStep> steps = planner.plan("MINING", 1, 50, Arrays.asList(members, free), false,
			warnings, 0, state);

		// 1-30 has a free method, so the members' one is gone from it.
		assertEquals(1, steps.get(0).getAlternatives().size());
		assertEquals("Free rock", steps.get(0).getAlternatives().get(0).getTitle());
		// 30-50 has none: the members' method stays, marked, and the plan says so.
		assertEquals("Members rock", steps.get(1).getAlternatives().get(0).getTitle());
		assertEquals("Members only.", steps.get(1).getAlternatives().get(0).getDetail());
		assertEquals(1, warnings.size());
	}

	/** A method that only needs a quest begun is usable while that quest is in progress. */
	@Test
	public void aStartedQuestIsEnoughForAMethodThatOnlyNeedsItStarted()
	{
		TrainingMethod rocks = normal(41, 60, "Calcified rocks", 40000).withRequirements(
			new Requirement(Requirement.Type.QUEST_STARTED, "Perilous Moons", 0));
		PlayerState state = new PlayerState();

		List<PathStep> steps = planner.plan("MINING", 41, 60, Arrays.asList(rocks), false,
			new ArrayList<>(), 0, state);
		PathStep.Option option = steps.get(0).getAlternatives().get(0);
		assertEquals("Needs Perilous Moons started first.", option.getDetail());
		assertEquals(1, option.getWaiting().size());

		state.addStartedQuest("Perilous Moons");
		steps = planner.plan("MINING", 41, 60, Arrays.asList(rocks), false, new ArrayList<>(), 0, state);
		option = steps.get(0).getAlternatives().get(0);
		assertNull(option.getDetail());
		assertTrue(option.getWaiting().isEmpty());
	}
}
