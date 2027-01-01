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
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.PluginPanel;
import org.junit.Test;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Everything the panel scrolls has {@link PluginPanel#PANEL_WIDTH} to live in
 * and never gets more. Horizontal scrolling is switched off, so a component
 * that asks for more does not get a scrollbar to reach it - it overflows the
 * viewport and whatever sits past the right edge is cut off, silently.
 * <p>
 * The check runs inside the scroll pane's viewport, not on the panel itself:
 * PluginPanel is deliberately PANEL_WIDTH + SCROLLBAR_WIDTH wide on the
 * outside, so the panel reporting 242px is correct and the viewport is the
 * 225px that content actually gets.
 * <p>
 * Swing reports a preferred width from content, so any new label, row or button
 * can reintroduce the overflow. This is the guard, not a one-time fix.
 */
public class PanelWidthTest
{
	@Test
	public void nothingInThePanelAsksToBeWiderThanTheSidebar() throws Exception
	{
		final NowWhatPanel[] built = new NowWhatPanel[1];
		SwingUtilities.invokeAndWait(() -> built[0] = panel());
		NowWhatPanel panel = built[0];

		JViewport viewport = viewportOf(panel);
		assertNotNull("expected the panel's content to live in a scroll pane", viewport);

		List<String> offenders = new ArrayList<>();
		// Only the deepest offender is reported: a parent is wide because its
		// child is, and naming the parent sends you looking in the wrong file.
		collect(viewport.getView(), describe(viewport.getView()), offenders);

		assertTrue("these components ask to be wider than the " + PanelStyle.CONTENT_WIDTH
			+ "px the sidebar leaves them:\n  " + String.join("\n  ", offenders), offenders.isEmpty());
	}

	/**
	 * The same check over a rendered plan, which is where the panel's widest
	 * content lives - step cards, option rows, shopping-list quantities and
	 * warning text. The empty state passing says nothing about those.
	 */
	@Test
	public void nothingInARenderedPlanAsksToBeWiderThanTheSidebar() throws Exception
	{
		final List<String> offenders = new ArrayList<>();
		SwingUtilities.invokeAndWait(() ->
		{
			NowWhatPanel panel = panel();
			panel.openGoal(Goal.skillLevel("WOODCUTTING", 99, false));
			Component view = viewportOf(panel).getView();
			// Without this the test passes by rendering nothing at all, which is
			// the one way a width check can be green and worthless.
			assertTrue("expected the click to render a plan", rendersAStep(view));
			collect(view, describe(view), offenders);
		});

		assertTrue("these components ask to be wider than the " + PanelStyle.CONTENT_WIDTH
			+ "px the sidebar leaves them:\n  " + String.join("\n  ", offenders), offenders.isEmpty());
	}

	private static boolean rendersAStep(Component component)
	{
		if (component instanceof JLabel)
		{
			String text = ((JLabel) component).getText();
			if (text != null && text.contains("Step 1"))
			{
				return true;
			}
		}
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				if (rendersAStep(child))
				{
					return true;
				}
			}
		}
		return false;
	}

	/** Every other screen, and each page of a plan that has a fight and a kit. */
	@Test
	public void noScreenAsksToBeWiderThanTheSidebar() throws Exception
	{
		String[][] routes = {{"Goals"}, {"Bosses"}, {"Goals", "Quests"}, {"Goals", "Skills"},
			{"Attack"}, {"Goals", "Goals", "All skills"}, {"Goals", "More"}, {"Surprise"},
			{"Something low-effort"}, {"Almost"}};
		final List<String> offenders = new ArrayList<>();
		SwingUtilities.invokeAndWait(() ->
		{
			NowWhatPanel panel = panel();
			Component view = viewportOf(panel).getView();
			for (String[] route : routes)
			{
				for (String press : route)
				{
					NavigationTest.press(panel, press);
				}
				collect(view, String.join(", ", route), offenders);
			}
			panel.openGoal(Goal.activity("pvm_vorkath", "Vorkath", false));
			for (String page : new String[]{"Path", "Fight", "Bring"})
			{
				NavigationTest.press(panel, page);
				collect(view, "Vorkath, " + page, offenders);
			}
			panel.setSlayerTask("Fossil island wyverns", 143, 170);
			for (Goal goal : new Goal[]{Goal.activity("pvm_vorkath", "Vorkath", false),
				Goal.skillLevel("HERBLORE", 99, false), Goal.baseStats(80, false),
				Goal.activity("pvm_spitting_wyverns", "Spitting Wyverns", false)})
			{
				panel.openGoal(goal);
				NavigationTest.press(panel, "Make this my active path");
				collect(view, "active " + goal.getLabel(), offenders);
			}
		});
		assertTrue("these ask to be wider than the " + PanelStyle.CONTENT_WIDTH + "px they have:\n  "
			+ String.join("\n  ", offenders), offenders.isEmpty());
	}

	private static JViewport viewportOf(Container container)
	{
		for (Component child : container.getComponents())
		{
			if (child instanceof JScrollPane)
			{
				return ((JScrollPane) child).getViewport();
			}
			if (child instanceof Container)
			{
				JViewport found = viewportOf((Container) child);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}

	private static void collect(Component component, String path, List<String> offenders)
	{
		int width = component.getPreferredSize().width;
		boolean blamedAChild = false;
		if (component instanceof Container)
		{
			for (Component child : ((Container) component).getComponents())
			{
				int before = offenders.size();
				collect(child, path + " > " + describe(child), offenders);
				blamedAChild |= offenders.size() > before;
			}
		}
		// The column itself has the whole width; what is in it has the padding
		// down each side taken off.
		int limit = component instanceof ContentPanel
			? PluginPanel.PANEL_WIDTH : PanelStyle.CONTENT_WIDTH;
		if (width > limit && !blamedAChild)
		{
			offenders.add(width + "px: " + path);
		}
	}

	private static String describe(Component component)
	{
		String name = component.getClass().getSimpleName();
		if (name.isEmpty())
		{
			name = component.getClass().getName();
		}
		if (component instanceof JLabel)
		{
			String text = ((JLabel) component).getText();
			if (text != null && !text.isEmpty())
			{
				name += "(\"" + (text.length() > 200 ? text.substring(0, 200) + "..." : text) + "\")";
			}
		}
		return name;
	}

	private static NowWhatPanel panel()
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
			PlayerState state = new PlayerState();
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
