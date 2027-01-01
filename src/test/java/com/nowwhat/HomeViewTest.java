package com.nowwhat;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.nowwhat.model.Activity;
import com.nowwhat.model.Goal;
import com.nowwhat.model.PlayerState;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.SwingUtilities;
import net.runelite.api.Skill;
import org.junit.Test;

/** What the opening screen puts in front of the player, and when. */
public class HomeViewTest
{
	private static final Activity FIGHT = activity("pvm_test", "Test dragon",
		"A dragon that breathes tests. Bring a shield.");
	private static final Activity NEAR = activity("pvm_near", "Nearly there", "Later.");

	/**
	 * The card read the planner's raw level brackets while the plan merged
	 * them, so it said "Thieving 70 to 75" about a first step of 70 to 91.
	 */
	@Test
	public void theCardNamesTheSameStepAsThePlan() throws Exception
	{
		List<String> home = new ArrayList<>();
		List<String> plan = new ArrayList<>();
		SwingUtilities.invokeAndWait(() ->
		{
			NowWhatPanel panel = everySkillAt(70);
			panel.restorePlan(Goal.skillLevel("THIEVING", 99, false).encode(), "");
			home.addAll(NavigationTest.visibleText(panel));
			NavigationTest.press(panel, "Show the plan");
			plan.addAll(NavigationTest.visibleText(panel));
		});
		String step = plan.stream().filter(line -> line.startsWith("Thieving 70")).findFirst()
			.orElseThrow(() -> new AssertionError("no first step in " + plan));
		String levels = "Level " + step.substring("Thieving ".length());
		assertTrue("the plan starts with " + step + ", the card says " + home, home.contains(levels));
		long steps = plan.stream().filter(line -> line.matches("Step \\d+ \u00b7 .*")).count();
		assertTrue("the plan has " + steps + " steps, the card says " + home,
			home.contains("Step 1 of " + steps));
	}

	/** "200 Quest Points" is not something to go and do; the first quest is. */
	@Test
	public void aQuestComesBeforeAThreshold() throws Exception
	{
		List<String> home = new ArrayList<>();
		SwingUtilities.invokeAndWait(() ->
		{
			NowWhatPanel panel = everySkillAt(80);
			panel.restorePlan(Goal.activity("pvm_vorkath", "Vorkath", false).encode(), "");
			home.addAll(NavigationTest.visibleText(panel));
		});
		assertFalse(home.toString(), home.contains("200 Quest Points"));
		assertTrue(home.toString(), home.stream().anyMatch(line -> line.matches("First of \\d+ quests")));
	}

	@Test
	public void withoutAPlanItSuggestsSomethingThePlayerCanDo() throws Exception
	{
		List<String> before = new ArrayList<>();
		List<String> after = new ArrayList<>();
		SwingUtilities.invokeAndWait(() ->
		{
			NowWhatPanel panel = everySkillAt(70);
			panel.update(Collections.singletonList(FIGHT), Collections.singletonList(NEAR),
				Collections.singletonMap(NEAR.getId(), "Needs 91 Slayer, you have 87"));
			before.addAll(NavigationTest.visibleText(panel));
			panel.restorePlan(Goal.skillLevel("THIEVING", 99, false).encode(), "");
			NavigationTest.press(panel, "Forget this plan");
			after.addAll(NavigationTest.visibleText(panel));
		});
		for (List<String> home : java.util.Arrays.asList(before, after))
		{
			assertTrue(home.toString(), home.contains("Test dragon"));
			assertTrue("only the first sentence: " + home,
				home.contains("A dragon that breathes tests."));
			assertTrue(home.toString(), home.contains("Needs 91 Slayer, you have 87"));
		}
	}

	@Test
	public void loggedOutItSaysSo() throws Exception
	{
		List<String> home = new ArrayList<>();
		SwingUtilities.invokeAndWait(() -> home.addAll(NavigationTest.visibleText(NavigationTest.panel())));
		assertTrue(home.toString(), home.contains("Log in to get started"));
	}

	/** The row opens to the fights that count, and a refresh does not shut it again. */
	@Test
	public void theSlayerTaskOpensToItsFights() throws Exception
	{
		List<String> shut = new ArrayList<>();
		List<String> open = new ArrayList<>();
		SwingUtilities.invokeAndWait(() ->
		{
			NowWhatPanel panel = everySkillAt(80);
			panel.setSlayerTask("Gargoyles", 143);
			shut.addAll(NavigationTest.visibleText(panel));
			NavigationTest.press(panel, "143 Gargoyles");
			panel.setSlayerTask("Gargoyles", 142);
			open.addAll(NavigationTest.visibleText(panel));
		});
		assertTrue(shut.toString(), shut.contains("143 Gargoyles"));
		assertTrue(shut.toString(), shut.stream().noneMatch(line -> line.startsWith("Grotesque Guardians")));
		assertTrue(open.toString(), open.contains("142 Gargoyles"));
		assertTrue(open.toString(), open.stream().anyMatch(line -> line.startsWith("Grotesque Guardians")));
	}

	/** One button puts the plan away as a small box that counts the xp down and opens it again. */
	@Test
	public void anActivePathIsOneSmallBox() throws Exception
	{
		List<String> home = new ArrayList<>();
		List<String> again = new ArrayList<>();
		List<String> looked = new ArrayList<>();
		List<String> stopped = new ArrayList<>();
		List<String> saved = new ArrayList<>();
		SwingUtilities.invokeAndWait(() ->
		{
			NowWhatPanel panel = everySkillAt(70);
			panel.setActiveMemory(saved::add);
			panel.openGoal(Goal.skillLevel("THIEVING", 99, false));
			NavigationTest.press(panel, "Make this my active path");
			home.addAll(NavigationTest.visibleText(panel));
			// Looking at another plan must not replace the one being done.
			panel.openGoal(Goal.activity("pvm_vorkath", "Vorkath", false));
			NavigationTest.press(panel, "Now");
			looked.addAll(NavigationTest.visibleText(panel));
			NavigationTest.press(panel, "99 Thieving");
			again.addAll(NavigationTest.visibleText(panel));
			NavigationTest.press(panel, "Stop this path");
			again.addAll(NavigationTest.visibleText(panel));
			NavigationTest.press(panel, "Now");
			stopped.addAll(NavigationTest.visibleText(panel));
		});
		for (List<String> box : java.util.Arrays.asList(home, looked))
		{
			assertTrue(box.toString(), box.contains("Your active path"));
			assertTrue(box.toString(), box.contains("99 Thieving"));
			assertTrue(box.toString(), box.stream().anyMatch(line -> line.matches("[\\d,]+ xp to go")));
			assertFalse("nothing else on the screen: " + box, box.contains("Do this next"));
			assertFalse(box.toString(), box.contains("Something else"));
		}
		assertTrue("the box opens the plan: " + again, again.contains("Stop this path"));
		assertTrue("stopping leaves it open: " + again, again.contains("Make this my active path"));
		assertTrue(stopped.toString(), stopped.contains("Do this next"));
		assertEquals(java.util.Arrays.asList(Goal.skillLevel("THIEVING", 99, false).encode(), null), saved);
	}

	/** The box gives the same number the plan's shopping list does, and the level it lasts to. */
	@Test
	public void anActiveSkillCountsWhatIsLeftToMake() throws Exception
	{
		for (String[] skill : new String[][]{{"HERBLORE", "99 Herblore", "([\\d,]+) potions to lvl \\d+"},
			{"PRAYER", "99 Prayer", "([\\d,]+) to lvl \\d+"},
			{"CONSTRUCTION", "99 Construction", "[A-Z][a-z ]+: ([\\d,]+) to lvl \\d+"}})
		{
			List<String> plan = new ArrayList<>();
			List<String> box = new ArrayList<>();
			SwingUtilities.invokeAndWait(() ->
			{
				NowWhatPanel panel = everySkillAt(70, "Druidic Ritual");
				panel.openGoal(Goal.skillLevel(skill[0], 99, false));
				plan.addAll(NavigationTest.visibleText(panel));
				NavigationTest.press(panel, "Make this my active path");
				box.addAll(NavigationTest.visibleText(panel));
			});
			String line = box.stream().filter(text -> text.matches(skill[2])).findFirst()
				.orElseThrow(() -> new AssertionError("no count in " + box));
			String count = line.replaceAll(skill[2], "$1");
			assertTrue(count + " is not in the plan: " + plan, plan.stream().anyMatch(text ->
				text.matches("(.*[^\\d,])?" + count + "([^\\d,].*)?")));
			assertTrue(box.toString(), box.contains(skill[1]));
			assertTrue(box.toString(), box.stream().anyMatch(text -> text.matches("[\\d,]+ xp to go")));
		}
	}

	/** On a Slayer task the box is the count, and says when it is over. */
	@Test
	public void anActiveSlayerFightCountsTheTaskDown() throws Exception
	{
		List<List<String>> seen = new ArrayList<>();
		SwingUtilities.invokeAndWait(() ->
		{
			NowWhatPanel panel = everySkillAt(99);
			panel.restoreActive(Goal.activity("pvm_gargoyles", "Gargoyles", false).encode());
			panel.setSlayerTask("Gargoyles", 23, 150);
			seen.add(NavigationTest.visibleText(panel));
			panel.setSlayerTask("Gargoyles", 22, 150);
			seen.add(NavigationTest.visibleText(panel));
			panel.setSlayerTask(null, 0, 0);
			seen.add(NavigationTest.visibleText(panel));
			panel.setSlayerTask("Hydras", 90, 90);
			seen.add(NavigationTest.visibleText(panel));
		});
		assertTrue(seen.get(0).toString(), seen.get(0).contains("23 Gargoyles"));
		assertFalse("one box, not two: " + seen.get(0), seen.get(0).contains("Also waiting"));
		assertTrue(seen.get(1).toString(), seen.get(1).contains("22 Gargoyles"));
		assertTrue(seen.get(2).toString(), seen.get(2).contains("Slayer task finished"));
		assertTrue("the next task is listed: " + seen.get(3), seen.get(3).contains("90 Hydras"));
		assertFalse(seen.get(3).toString(), seen.get(3).contains("Slayer task finished"));
	}

	/** Reaching the goal is said, and putting it away does not bring it straight back. */
	@Test
	public void aFinishedActivePathSaysSoOnce() throws Exception
	{
		List<String> done = new ArrayList<>();
		List<String> after = new ArrayList<>();
		SwingUtilities.invokeAndWait(() ->
		{
			NowWhatPanel panel = everySkillAt(99);
			String goal = Goal.skillLevel("THIEVING", 99, false).encode();
			panel.restorePlan(goal, "");
			panel.restoreActive(goal);
			done.addAll(NavigationTest.visibleText(panel));
			NavigationTest.press(panel, "Forget this plan");
			after.addAll(NavigationTest.visibleText(panel));
		});
		assertTrue(done.toString(), done.contains("Done"));
		assertFalse(after.toString(), after.contains("99 Thieving"));
	}

	/** A tree run names the trees for this level, not all twenty of them. */
	@Test
	public void aTreeRunSaysWhatToPlantAtThisLevel() throws Exception
	{
		String[][] expected = {
			{"15", "Oak sapling"},
			{"60", "Yew sapling", "Papaya sapling", "Mahogany sapling"},
			{"99", "Magic sapling", "Dragonfruit sapling", "Rosewood sapling", "Calquat sapling",
				"Crystal sapling", "Celastrus sapling", "Redwood sapling"},
		};
		com.nowwhat.data.ActivityDatabase activities =
			new com.nowwhat.data.ActivityDatabase(new com.google.gson.Gson());
		activities.load();
		com.nowwhat.data.TrainingMethodDatabase methods =
			new com.nowwhat.data.TrainingMethodDatabase(new com.google.gson.Gson());
		methods.load(activities.getAllActivities());
		com.nowwhat.model.TrainingMethod run = methods.getAllMethods().stream()
			.filter(method -> !method.getPlants().isEmpty()).findFirst().orElseThrow(AssertionError::new);
		for (String[] row : expected)
		{
			List<String> planted = new ArrayList<>();
			PlanView.plantNow(run.getPlants(), Integer.parseInt(row[0]))
				.forEach(plant -> planted.add(plant.getItem()));
			assertEquals("at level " + row[0],
				java.util.Arrays.asList(row).subList(1, row.length), planted);
		}

		List<String> shown = new ArrayList<>();
		SwingUtilities.invokeAndWait(() ->
		{
			NowWhatPanel panel = everySkillAt(60);
			panel.openGoal(Goal.skillLevel("FARMING", 99, false));
			shown.addAll(NavigationTest.visibleText(panel));
		});
		assertTrue(shown.toString(), shown.contains("Yew sapling"));
		assertTrue(shown.toString(), shown.contains("Pay 10 cactus spines"));
		assertFalse("too low for it: " + shown, shown.contains("Magic sapling"));
	}

	/** The bar was at the bottom, under the wiki credit, where it was easy to miss. */
	@Test
	public void theBarIsAtTheTop() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			NowWhatPanel panel = everySkillAt(60);
			java.awt.BorderLayout layout = (java.awt.BorderLayout) panel.getLayout();
			assertTrue(layout.getLayoutComponent(java.awt.BorderLayout.NORTH) instanceof NavBar);
		});
	}

	@Test
	public void aBriefIsTheFirstSentence()
	{
		assertEquals("A dragon that breathes tests.", HomeView.brief(FIGHT));
		assertEquals("Later.", HomeView.brief(NEAR));
	}

	private static NowWhatPanel everySkillAt(int level, String... questsDone)
	{
		PlayerState state = new PlayerState();
		Map<String, Integer> levels = new HashMap<>();
		for (Skill skill : Skill.values())
		{
			state.setSkillLevel(skill.name(), level);
			levels.put(skill.name(), level);
		}
		for (String quest : questsDone)
		{
			state.addCompletedQuest(quest);
		}
		NowWhatPanel panel = NavigationTest.panel(state);
		panel.setProgress(levels, Collections.emptySet());
		return panel;
	}

	private static Activity activity(String id, String name, String description)
	{
		return new com.google.gson.Gson().fromJson("{\"id\":\"" + id + "\",\"name\":\"" + name
			+ "\",\"category\":\"PVM\",\"description\":\"" + description
			+ "\",\"requirements\":[]}", Activity.class);
	}
}
