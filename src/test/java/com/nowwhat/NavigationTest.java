package com.nowwhat;

import com.google.gson.Gson;
import com.nowwhat.data.ActivityDatabase;
import com.nowwhat.data.ItemSourceDatabase;
import com.nowwhat.data.TrainingMethodDatabase;
import com.nowwhat.engine.PathPlanner;
import com.nowwhat.engine.PrerequisiteResolver;
import com.nowwhat.model.Goal;
import com.nowwhat.model.PlayerState;
import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static org.junit.Assert.assertTrue;

/**
 * Getting from one screen to another.
 * <p>
 * The goal form once had no way back to the opening screen, so the half of the
 * panel for a player with nothing particular in mind became unreachable by
 * using the other half. The bar along the top is what prevents that now.
 */
public class NavigationTest
{
	@Test
	public void everyScreenIsReachableFromEveryOther() throws Exception
	{
		String[][] tabs = {
			{"Now", "Do this next"}, {"Goals", "What are you after?"},
			{"Surprise", "Something to do"}, {"Almost", "Almost there"},
		};
		final List<String> wrong = new ArrayList<>();
		SwingUtilities.invokeAndWait(() ->
		{
			NowWhatPanel panel = panel();
			for (String[] from : tabs)
			{
				for (String[] to : tabs)
				{
					press(panel, from[0]);
					press(panel, to[0]);
					String screen = String.join(" / ", visibleText(panel));
					if (!screen.contains(to[1]))
					{
						wrong.add(from[0] + " to " + to[0] + ": " + screen);
					}
				}
			}
		});
		assertTrue(String.join("\n", wrong), wrong.isEmpty());
	}

	/** A plan has the sidebar to itself, and used to have only its own Back link out. */
	@Test
	public void aTabLeavesAnOpenPlan() throws Exception
	{
		final List<String> open = new ArrayList<>();
		final List<String> after = new ArrayList<>();
		SwingUtilities.invokeAndWait(() ->
		{
			NowWhatPanel panel = panel();
			panel.restorePlan(Goal.skillLevel("THIEVING", 99, false).encode(), "");
			press(panel, "Show the plan");
			open.addAll(visibleText(panel));
			press(panel, "Now");
			after.addAll(visibleText(panel));
		});
		assertTrue("expected a plan: " + open, open.stream().anyMatch(line -> line.contains("Step 1 \u00b7")));
		assertTrue("expected the opening screen: " + after, after.contains("Do this next"));
		assertTrue("the plan is still showing: " + after,
			after.stream().noneMatch(line -> line.contains("Step 1 \u00b7")));
	}

	@Test
	public void theRollIsOneClickFromTheGoalForm() throws Exception
	{
		final List<String> rolled = new ArrayList<>();
		SwingUtilities.invokeAndWait(() ->
		{
			NowWhatPanel panel = panel();
			press(panel, "Goals");
			press(panel, "Surprise");
			rolled.addAll(visibleText(panel));
		});

		// Logged out, the roll draws from the whole catalogue and says so.
		assertTrue("expected a rolled suggestion: " + rolled,
			rolled.stream().anyMatch(line -> line.contains("Roll again")));
	}

	/** Presses the first button on screen whose name starts this way. */
	static void press(Container root, String name)
	{
		assertTrue("no button on screen called " + name + "; found " + visibleText(root),
			pressIn(root, name));
	}

	private static boolean pressIn(Container root, String name)
	{
		for (Component child : root.getComponents())
		{
			if (!child.isVisible())
			{
				continue;
			}
			if (child instanceof JButton)
			{
				String called = child.getAccessibleContext().getAccessibleName();
				if (called != null && called.startsWith(name))
				{
					((JButton) child).doClick();
					return true;
				}
			}
			if (child instanceof Container && pressIn((Container) child, name))
			{
				return true;
			}
		}
		return false;
	}

	static List<String> visibleText(Container root)
	{
		List<String> lines = new ArrayList<>();
		collect(root, lines);
		return lines;
	}

	/**
	 * Words under containers that are actually showing. {@code isVisible} is
	 * what the panel switches between screens, and a test that reads hidden
	 * containers would pass whatever screen was on.
	 */
	private static void collect(Container container, List<String> found)
	{
		for (Component child : container.getComponents())
		{
			if (!child.isVisible())
			{
				continue;
			}
			String text = child instanceof JLabel ? ((JLabel) child).getText()
				: child instanceof JButton ? ((JButton) child).getText() : null;
			if (text != null && !text.isEmpty())
			{
				found.add(strip(text));
			}
			if (child instanceof Container)
			{
				collect((Container) child, found);
			}
		}
	}

	private static String strip(String html)
	{
		return html == null ? "" : html.replaceAll("<[^>]*>", " ").replaceAll("\\s+", " ").trim();
	}

	static NowWhatPanel panel()
	{
		try
		{
			return panel(new PlayerState());
		}
		catch (RuntimeException e)
		{
			throw e;
		}
		catch (Exception e)
		{
			throw new RuntimeException(e);
		}
	}

	static NowWhatPanel panel(PlayerState state)
	{
		try
		{
			Gson gson = new Gson();
			ActivityDatabase ad = new ActivityDatabase(gson);
			ad.load();
			TrainingMethodDatabase tm = new TrainingMethodDatabase(gson);
			tm.load(ad.getAllActivities());
			ItemSourceDatabase is = new ItemSourceDatabase(gson);
			is.load();
			PathPlanner planner = new PathPlanner(ad.getAllActivities(),
				new PrerequisiteResolver(ad.getAllActivities()), tm, is);
			NowWhatConfig config = new NowWhatConfig()
			{
			};
			return new NowWhatPanel(config, ad.getAllActivities(), is.getAllSources(),
				goal -> planner.plan(goal, state));
		}
		catch (RuntimeException e)
		{
			throw e;
		}
		catch (Exception e)
		{
			throw new RuntimeException(e);
		}
	}
}
