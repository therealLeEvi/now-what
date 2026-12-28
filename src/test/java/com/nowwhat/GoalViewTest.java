package com.nowwhat;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.nowwhat.data.ActivityDatabase;
import com.nowwhat.data.ItemSourceDatabase;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.JFrame;
import javax.swing.JList;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import org.junit.Test;

/** Choosing a goal: that everything can be found, and that finding it plans it. */
public class GoalViewTest
{
	/** Every activity and item the plugin knows is on one of the lists. */
	@Test
	public void browsingReachesEverything() throws Exception
	{
		ActivityDatabase activities = new ActivityDatabase(new Gson());
		activities.load();
		ItemSourceDatabase items = new ItemSourceDatabase(new Gson());
		items.load();
		int[] listed = {0};
		onScreen(panel ->
		{
			for (String kind : new String[]{"Bosses", "Quests", "Items", "Diaries", "Minigames"})
			{
				NavigationTest.press(panel, kind);
				listed[0] += list(panel).getModel().getSize();
				NavigationTest.press(panel, "Back");
			}
			for (String kind : new String[]{"Skilling", "Combat Achievements", "Collection log"})
			{
				NavigationTest.press(panel, "More");
				NavigationTest.press(panel, kind);
				listed[0] += list(panel).getModel().getSize();
				NavigationTest.press(panel, "Back");
				NavigationTest.press(panel, "Back");
			}
		});
		assertEquals(activities.getAllActivities().size() + items.getAllSources().size(), listed[0]);
	}

	/**
	 * Typing used to open a list inside a block that could not grow: the box
	 * took the text and nothing showed underneath to say what it had found.
	 */
	@Test
	public void typingShowsTheMatchesAtTheirFullHeight() throws Exception
	{
		onScreen(panel ->
		{
			field(panel).setText("rune");
			JFrame frame = (JFrame) SwingUtilities.getWindowAncestor(panel);
			frame.validate();
			JList<?> list = list(panel);
			int size = list.getModel().getSize();
			assertTrue("expected several matches, got " + size, size > 3);
			assertEquals("rows cut off", size * list.getFixedCellHeight(), list.getHeight());
			assertTrue("a row is shorter than its own text", list.getFixedCellHeight()
				>= list.getFontMetrics(PanelStyle.OPTION_FONT).getHeight());
		});
	}

	@Test
	public void aBossIsOneSearchAwayFromItsPlan() throws Exception
	{
		onScreen(panel ->
		{
			pressEnter(panel, "vorkath");
			List<String> plan = NavigationTest.visibleText(panel);
			assertTrue(plan.toString(), plan.contains("Vorkath"));
			assertTrue(plan.toString(), plan.contains("Do this next"));

			// And back again, to the search as it was left.
			NavigationTest.press(panel, "Back");
			assertEquals("vorkath", field(panel).getText());
			assertTrue(list(panel).getModel().getSize() > 0);
		});
	}

	@Test
	public void aLevelCanBeTypedWithItsSkill() throws Exception
	{
		for (String typed : new String[]{"99 mining", "Mining 99", "99 min"})
		{
			onScreen(panel ->
			{
				pressEnter(panel, typed);
				List<String> plan = NavigationTest.visibleText(panel);
				assertTrue(typed + " gave " + plan, plan.contains("99 Mining"));
				assertTrue(typed + " gave " + plan, plan.contains("Do this next"));
			});
		}
	}

	/** An item needs a number first, so picking one asks for it. */
	@Test
	public void anItemAsksHowMany() throws Exception
	{
		onScreen(panel ->
		{
			pressEnter(panel, "abyssal whip");
			List<String> asked = NavigationTest.visibleText(panel);
			assertTrue(asked.toString(), asked.contains("How many"));
			NavigationTest.press(panel, "Plan path");
			List<String> plan = NavigationTest.visibleText(panel);
			assertTrue(plan.toString(), plan.stream().anyMatch(line -> line.startsWith("Item, ")));
		});
	}

	@Test
	public void aSearchWithNoMatchSaysSo() throws Exception
	{
		onScreen(panel ->
		{
			field(panel).setText("zzzz");
			List<String> shown = NavigationTest.visibleText(panel);
			assertTrue(shown.toString(), shown.stream().anyMatch(line -> line.startsWith("Nothing matches")));
			field(panel).setText("");
			shown = NavigationTest.visibleText(panel);
			assertTrue(shown.toString(), shown.contains("Bosses"));
			assertFalse(shown.toString(), shown.stream().anyMatch(line -> line.startsWith("Nothing matches")));
		});
	}

	/** Nothing in the way opens on what to do there; it used to need finding. */
	@Test
	public void aPlanWithNothingInTheWayOpensOnHowToDoIt() throws Exception
	{
		List<String> shown = new ArrayList<>();
		onScreen(panel ->
		{
			panel.openGoal(com.nowwhat.model.Goal.activity("pvm_vorkath", "Vorkath", false));
			assertTrue(NavigationTest.visibleText(panel).toString(),
				NavigationTest.visibleText(panel).contains("Fight"));
			NavigationTest.press(panel, "Bring");
			shown.addAll(NavigationTest.visibleText(panel));
		});
		assertTrue(shown.toString(), shown.contains("What to bring"));
		assertFalse("the path is still showing: " + shown, shown.contains("Do this next"));
	}

	/** Types a search and presses Enter on the best match. */
	static void pressEnter(NowWhatPanel panel, String search)
	{
		JTextField field = field(panel);
		field.setText(search);
		for (KeyListener listener : field.getKeyListeners())
		{
			listener.keyPressed(new KeyEvent(field, KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_ENTER, '\n'));
		}
	}

	private static void onScreen(Consumer<NowWhatPanel> check) throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			NowWhatPanel panel = NavigationTest.panel();
			JFrame frame = new JFrame();
			try
			{
				frame.setUndecorated(true);
				frame.add(panel);
				frame.pack();
				frame.setSize(242, 900);
				frame.validate();
				NavigationTest.press(panel, "Goals");
				check.accept(panel);
			}
			finally
			{
				frame.dispose();
			}
		});
	}

	private static JTextField field(Container root)
	{
		return find(root, JTextField.class);
	}

	private static JList<?> list(Container root)
	{
		JList<?> list = find(root, JList.class);
		assertTrue("no list on screen: " + NavigationTest.visibleText(root), list != null);
		return list;
	}

	private static <T> T find(Container root, Class<T> type)
	{
		for (Component child : root.getComponents())
		{
			if (type.isInstance(child))
			{
				return type.cast(child);
			}
			T found = child instanceof Container ? find((Container) child, type) : null;
			if (found != null)
			{
				return found;
			}
		}
		return null;
	}
}
