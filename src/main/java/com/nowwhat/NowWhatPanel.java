package com.nowwhat;

import static com.nowwhat.PanelStyle.*;

import com.nowwhat.model.Activity;
import com.nowwhat.model.Goal;
import com.nowwhat.model.ItemSource;
import com.nowwhat.model.Path;
import com.nowwhat.model.TrainingMethod;
import com.nowwhat.engine.XpTable;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.ui.PluginPanel;

public class NowWhatPanel extends PluginPanel
{
	private static final String WIKI_URL = "https://oldschool.runescape.wiki/";
	private static final String LICENCE_URL = "https://creativecommons.org/licenses/by-nc-sa/3.0/";
	private static final String ISSUES_URL = "https://github.com/therealLeEvi/now-what/issues";

	private final Function<Goal, Path> pathResolver;
	/** Activities by id, so a finished plan can look up what to wear and bring. */
	private final Map<String, Activity> activitiesById = new HashMap<>();
	/** The scrolling column everything is stacked into. */
	private ContentPanel content;
	/** The measured gap that holds the attribution at the foot of the panel. */
	private final JPanel footerSpacer = new JPanel();
	private final Map<String, ItemSource> itemSourcesById = new HashMap<>();

	private final JPanel almostContainer = new JPanel();
	private final JScrollPane scrollPane;
	/** Which screen the panel is on; each has its tab in the bar along the top. */
	private enum Mode
	{
		START,
		CHOOSE,
		RANDOM,
		/** The list of things the player is close to being able to do. */
		ALMOST
	}

	private Mode mode = Mode.START;
	/**
	 * True while a plan is on screen. The plan then has the sidebar to itself:
	 * the pickers above it and the suggestions below it made one very long
	 * column out of three unrelated things, and the plan - the answer to what
	 * the player just asked - was the part they had to scroll to find.
	 */
	private boolean planOpen;
	/** The opening screen. */
	private final HomeView home;
	private final NavBar nav = new NavBar();
	private final JButton[] tabs = new JButton[Mode.values().length];
	/** Choosing what to plan for. */
	private final GoalView goals;
	/** How far down the last screen was, for coming back to it from a plan. */
	private int scrolledTo;
	/** One rolled suggestion at a time. */
	private final JPanel randomContainer = new JPanel();
	/** Every activity, for a roll made when the player's own state is unknown. */
	private final List<Activity> allActivities;
	/** What the player can do right now, from the suggestion engine. */
	private List<Activity> availableNow = java.util.Collections.emptyList();
	/**
	 * The last few rolls, so "Roll again" actually changes the answer. Small on
	 * purpose: with a narrow category filter the pool can be only a few deep,
	 * and a long memory would empty it.
	 */
	private final java.util.Deque<String> recentRolls = new java.util.ArrayDeque<>();
	private Activity rolled;
	/** The category a roll is restricted to, or null for anything. */
	private Activity.Category rollCategory;
	private final java.util.Random random = new java.util.Random();

	/**
	 * The plan the player had open last, offered back on the opening screen.
	 * <p>
	 * A plan used to last exactly as long as the client stayed open. Someone
	 * working towards 85 Slayer over a fortnight met the same three questions
	 * every evening and answered them the same way; "what was I doing?" is the
	 * commonest form "what now?" takes.
	 */
	private Goal rememberedGoal;
	/** Saves the goal and the chosen methods; the plugin keeps them per account. */
	private java.util.function.BiConsumer<String, String> planMemory = (goal, choices) ->
	{
	};
	/**
	 * The one plan the player has said they are doing, shrunk to a small box on
	 * the opening screen until they stop it. Kept apart from
	 * {@link #rememberedGoal}, which every plan they so much as look at replaces.
	 */
	private Goal activeGoal;
	private java.util.function.Consumer<String> activeMemory = goal ->
	{
	};
	/** Every training method, for a roll that wants something low-effort. */
	private List<TrainingMethod> methods = java.util.Collections.emptyList();
	private Map<String, Integer> levels = java.util.Collections.emptyMap();
	/** True while the roll is after a nearly-AFK training method rather than an activity. */
	private boolean rollChill;
	private TrainingMethod rolledMethod;

	/** Quests, diary tiers and the like the player has finished, by name. */
	private Set<String> finished = java.util.Collections.emptySet();
	/** Quests the player has begun and not finished, by name. */
	private Set<String> started = java.util.Collections.emptySet();
	private boolean freeToPlay;
	private Map<String, Integer> killCounts = java.util.Collections.emptyMap();
	/** Wrapped lines, links and the other small pieces every screen is built from. */
	private final PanelKit kit;
	/** The plan to a goal: its steps, the choices made in it, and what to bring. */
	private final PlanView plan;

	public NowWhatPanel(NowWhatConfig config, List<Activity> allActivities,
		List<ItemSource> allItemSources, Function<Goal, Path> pathResolver)
	{
		this(config, allActivities, allItemSources, pathResolver, null, null);
	}

	public NowWhatPanel(NowWhatConfig config, List<Activity> allActivities,
		List<ItemSource> allItemSources, Function<Goal, Path> pathResolver,
		PluginManager pluginManager)
	{
		this(config, allActivities, allItemSources, pathResolver, pluginManager, null);
	}

	public NowWhatPanel(NowWhatConfig config, List<Activity> allActivities,
		List<ItemSource> allItemSources, Function<Goal, Path> pathResolver,
		PluginManager pluginManager, ItemManager itemManager)
	{
		super(false);
		this.pathResolver = pathResolver;
		this.kit = new PanelKit(pluginManager);
		this.plan = new PlanView(kit, itemManager, pathResolver, activitiesById, itemSourcesById,
			this::sinkFooter);
		this.home = new HomeView(kit, plan, pathResolver, activitiesById, homeActions(),
			() -> SwingUtilities.invokeLater(this::sinkFooter));
		this.allActivities = allActivities;
		for (Activity activity : allActivities)
		{
			activitiesById.put(activity.getId(), activity);
		}
		for (ItemSource source : allItemSources)
		{
			itemSourcesById.put(source.getId(), source);
		}

		setLayout(new BorderLayout());
		setBackground(BACKGROUND);

		content = new ContentPanel();
		content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
		content.setBackground(BACKGROUND);

		content.setBorder(new EmptyBorder(0, PAD, 0, PAD));

		this.goals = new GoalView(kit, allActivities, allItemSources, activitiesById,
			config.allowTickManipulation(), goalActions());
		column(randomContainer);
		column(almostContainer);
		content.add(home.container());
		content.add(goals.container());
		content.add(randomContainer);

		plan.setOnClose(this::closePlan);
		plan.setActivation(this::isActive, this::toggleActive);
		content.add(plan.container());

		content.add(almostContainer);

		// A measured gap, so the credit sits at the foot of the sidebar instead
		// of following whatever is on screen. On a fresh login there is almost
		// nothing above it, and the licence text arriving directly under
		// "Almost there" reads as the answer to the question the player just
		// asked. See sinkFooter for why this is measured rather than glued.
		footerSpacer.setOpaque(false);
		footerSpacer.setAlignmentX(Component.LEFT_ALIGNMENT);
		footerSpacer.setPreferredSize(new Dimension(1, 0));
		footerSpacer.setMaximumSize(new Dimension(Integer.MAX_VALUE, 0));
		content.add(footerSpacer);
		stack(content, attributionBlock());

		scrollPane = new JScrollPane(content);
		kit.scrollPane = scrollPane;
		scrollPane.setBorder(BorderFactory.createEmptyBorder());
		scrollPane.setBackground(BACKGROUND);
		scrollPane.getViewport().setBackground(BACKGROUND);
		// The ContentPanel below tracks the viewport width, so there is never
		// anything to scroll to horizontally.
		scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
		scrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
		scrollPane.getVerticalScrollBar().setUnitIncrement(16);
		scrollPane.getViewport().addComponentListener(new java.awt.event.ComponentAdapter()
		{
			@Override
			public void componentResized(java.awt.event.ComponentEvent resized)
			{
				sinkFooter();
			}
		});
		add(scrollPane, BorderLayout.CENTER);

		tabs[Mode.START.ordinal()] = nav.add(PanelIcons.Glyph.NOW, "Now",
			"The next thing to do", () -> setMode(Mode.START));
		tabs[Mode.CHOOSE.ordinal()] = nav.add(PanelIcons.Glyph.GOAL, "Goals",
			"Plan a path to a boss, a quest, a level or an item", this::openGoals);
		tabs[Mode.RANDOM.ordinal()] = nav.add(PanelIcons.Glyph.DICE, "Surprise",
			"One thing you can already do, picked at random", this::surprise);
		tabs[Mode.ALMOST.ordinal()] = nav.add(PanelIcons.Glyph.STAIRS, "Almost",
			"What you are a few levels or a quest away from", () -> setMode(Mode.ALMOST));
		add(nav, BorderLayout.NORTH);

		renderAlmost(java.util.Collections.emptyList(), java.util.Collections.emptyMap());
		setMode(Mode.START);
		home.render();
	}

	/** The goal screen as it was left, or back at its start when it is already open. */
	private void openGoals()
	{
		if (mode == Mode.CHOOSE && !planOpen)
		{
			goals.start();
		}
		setMode(Mode.CHOOSE);
	}

	/** Plans a goal and shows the plan. */
	public void openGoal(Goal goal)
	{
		showPlan(pathResolver.apply(goal));
	}

	private GoalView.Actions goalActions()
	{
		return new GoalView.Actions()
		{
			@Override
			public void open(Goal goal)
			{
				openGoal(goal);
			}

			@Override
			public void open(Activity activity)
			{
				planFor(activity);
			}

			@Override
			public void redrawn(boolean moved)
			{
				if (moved)
				{
					scrollTo(0);
					content.fadeIn();
				}
				SwingUtilities.invokeLater(NowWhatPanel.this::sinkFooter);
			}
		};
	}

	private void surprise()
	{
		setMode(Mode.RANDOM);
		roll();
	}

	private HomeView.Actions homeActions()
	{
		return new HomeView.Actions()
		{
			@Override
			public void open(Goal goal)
			{
				openGoal(goal);
			}

			@Override
			public void open(Activity activity)
			{
				planFor(activity);
			}

			@Override
			public void forget()
			{
				rememberedGoal = null;
				remember();
				home.setGoal(null);
				goals.setLast(null);
			}

			@Override
			public void stop()
			{
				// It is usually the plan last open as well, and would come
				// straight back as that.
				if (isActive(rememberedGoal))
				{
					forget();
				}
				setActive(null);
			}

			@Override
			public void surprise()
			{
				NowWhatPanel.this.surprise();
			}

			@Override
			public void browse()
			{
				goals.start();
				setMode(Mode.CHOOSE);
			}
		};
	}

	/**
	 * Visible credit for where every figure in this panel came from.
	 * <p>
	 * None of this content is ours: the xp rates, requirements, drop rates and
	 * quest chains are facts read off the Old School RuneScape Wiki, which
	 * publishes under CC BY-NC-SA 3.0 and asks for attribution. The wiki link
	 * on each individual step is not a substitute for saying so once, plainly,
	 * where the player can see it - and the game itself is Jagex's, which a
	 * third-party tool should state rather than leave ambiguous.
	 */
	private JPanel attributionBlock()
	{
		JPanel block = new JPanel();
		block.setLayout(new BoxLayout(block, BoxLayout.Y_AXIS));
		block.setBackground(BACKGROUND);
		block.setAlignmentX(Component.LEFT_ALIGNMENT);
		block.setBorder(new EmptyBorder(16, 0, 4, 0));

		// A rule above it, for the same reason the steps have one: it marks this
		// off as the edge of the panel rather than one more thing to read.
		block.add(kit.hairline());
		block.add(Box.createVerticalStrut(8));

		// One line. The credit the licence asks for is the wiki's name and
		// the licence's, and both are here; the rest is on the hover, because
		// three paragraphs of it under a two-choice screen read as content.
		JLabel credit = kit.actionLink("Data: OSRS Wiki", () -> PanelKit.openUrl(WIKI_URL));
		credit.setToolTipText("<html>Data from the Old School RuneScape Wiki, used under "
			+ "CC BY-NC-SA 3.0.<br>This plugin owns none of it.<br>Not affiliated with or endorsed "
			+ "by Jagex. RuneScape and Old School<br>RuneScape are trademarks of Jagex Ltd.</html>");
		JLabel licence = kit.actionLink("CC BY-NC-SA 3.0", () -> PanelKit.openUrl(LICENCE_URL));
		licence.setToolTipText(LICENCE_URL);
		block.add(kit.linkRow(java.util.Arrays.asList(credit, licence)));

		// On its own line: it is the one link here a player may be looking for.
		JLabel report = kit.actionLink("Report a problem or idea", () -> PanelKit.openUrl(ISSUES_URL));
		report.setToolTipText("<html>Wrong data, a missing item or an idea?<br>Opens the plugin's "
			+ "issue page on GitHub.</html>");
		block.add(Box.createVerticalStrut(4));
		block.add(kit.linkRow(java.util.Collections.singletonList(report)));

		return block;
	}

	/** Plans a path to an activity, wherever in the panel it was picked. */
	void planFor(Activity activity)
	{
		openGoal(Goal.activity(activity.getId(), activity.getName(), goals.allowsTickManipulation()));
	}

	private static final String[] TIER_WORDS = {"Easy", "Medium", "Hard", "Elite", "Master", "Grandmaster"};

	/**
	 * What an activity is sorted by in the list: its name, except that a diary
	 * or a Combat Achievement tier has its difficulty word swapped for a
	 * number. By name alone the tiers read Easy, Elite, Grandmaster, Hard,
	 * Master, Medium, which is the alphabet's order and nobody's idea of the
	 * order they are done in.
	 */
	static String listKey(Activity activity)
	{
		String name = activity.getName();
		if (activity.getCategory() != Activity.Category.DIARY
			&& activity.getCategory() != Activity.Category.COMBAT_ACHIEVEMENT)
		{
			return name;
		}
		for (int i = 0; i < TIER_WORDS.length; i++)
		{
			String word = " " + TIER_WORDS[i] + " ";
			int at = name.indexOf(word);
			if (at >= 0)
			{
				return name.substring(0, at) + " " + i + " " + name.substring(at + word.length());
			}
		}
		return name;
	}

	/** A vertical, left-aligned, transparent strip - the shape every screen uses. */
	private void column(JPanel panel)
	{
		panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
		panel.setBackground(BACKGROUND);
		panel.setAlignmentX(Component.LEFT_ALIGNMENT);
	}

	/** Where the last plan and the chosen methods are kept between sessions. */
	public void setPlanMemory(java.util.function.BiConsumer<String, String> memory)
	{
		this.planMemory = memory;
		plan.setOnChoice(this::remember);
	}

	/**
	 * Hands back what an earlier session saved: the goal as {@link Goal#encode()}
	 * wrote it, and the chosen method names one to a line. Either may be null.
	 */
	public void restorePlan(String goal, String choices)
	{
		List<String> picked = new ArrayList<>();
		if (choices != null)
		{
			for (String title : choices.split("\n"))
			{
				if (!title.isEmpty())
				{
					picked.add(title);
				}
			}
		}
		plan.setChosen(picked);
		rememberedGoal = known(Goal.decode(goal));
		home.setGoal(rememberedGoal);
		goals.setLast(rememberedGoal);
	}

	/**
	 * The goal, or null for one naming something a later version no longer
	 * ships: it would plan to nowhere, so it is dropped rather than offered.
	 */
	private Goal known(Goal goal)
	{
		if (goal == null
			|| (goal.getActivityId() != null && !activitiesById.containsKey(goal.getActivityId()))
			|| (goal.getItemId() != null && !itemSourcesById.containsKey(goal.getItemId())))
		{
			return null;
		}
		return goal;
	}

	/** Where the active path is kept between sessions; given null when there is none. */
	public void setActiveMemory(java.util.function.Consumer<String> memory)
	{
		activeMemory = memory;
	}

	/** Hands back the active path an earlier session saved, or null for none. */
	public void restoreActive(String goal)
	{
		activeGoal = known(Goal.decode(goal));
		home.setActive(activeGoal);
	}

	private boolean isActive(Goal goal)
	{
		return activeGoal != null && goal != null && activeGoal.encode().equals(goal.encode());
	}

	private void setActive(Goal goal)
	{
		activeGoal = goal;
		activeMemory.accept(goal == null ? null : goal.encode());
		home.setActive(goal);
	}

	/**
	 * Making a plan the active one puts it away as the small box, which is what
	 * the player asked for. Stopping it leaves the plan open, so a slip is one
	 * click to undo.
	 */
	private void toggleActive(Goal goal)
	{
		if (isActive(goal))
		{
			setActive(null);
			return;
		}
		setActive(goal);
		setMode(Mode.START);
	}

	private void remember()
	{
		planMemory.accept(rememberedGoal == null ? null : rememberedGoal.encode(),
			String.join("\n", plan.chosen()));
	}

	/** The assigned Slayer task, from the plugin's refresh; a null name for none. */
	public void setSlayerTask(String name, int remaining)
	{
		setSlayerTask(name, remaining, 0);
	}

	/** @param assigned how many the task was for to begin with, or 0 when not known */
	public void setSlayerTask(String name, int remaining, int assigned)
	{
		home.setSlayerTask(name, remaining, assigned);
	}

	/** Every training method, so a roll can offer a low-effort one. */
	public void setTrainingMethods(List<TrainingMethod> all)
	{
		methods = all == null ? java.util.Collections.emptyList() : all;
	}

	/** What the player owns, in any variant, and whether the bank is part of it. */
	/**
	 * What kind of account this is, read from the game on each refresh: an
	 * ironman cannot use the Grand Exchange, and a free player cannot use
	 * members' methods.
	 */
	public void setAccount(boolean ironman, boolean freeToPlay)
	{
		this.freeToPlay = freeToPlay;
		plan.setIronman(ironman);
	}

	public void setOwned(Set<Integer> ownedBaseIds, boolean bankSeen)
	{
		plan.setOwned(ownedBaseIds, bankSeen);
	}

	/** Kill counts by activity id, for the fights RuneLite has a count for. */
	public void setKillCounts(Map<String, Integer> byActivityId)
	{
		killCounts = byActivityId == null ? java.util.Collections.emptyMap() : byActivityId;
		plan.setKillCounts(byActivityId);
	}

	/**
	 * Grows or shrinks the gap above the attribution so it ends up at the bottom
	 * of the sidebar.
	 * <p>
	 * Measured rather than glued: a Scrollable that tracks the viewport height
	 * hangs this panel (see ContentPanel), and glue inside a scroll pane gets no
	 * leftover height to take because the view is sized to its own preferred
	 * height. So the gap is worked out here - viewport height minus what the
	 * content comes to without it - and left at zero whenever the content is
	 * already taller than the viewport, which is the usual case once a plan is
	 * on screen. Changes under 4px are ignored: the one thing worse than a
	 * footer in the wrong place is a layout that keeps relaying itself.
	 */
	private void sinkFooter()
	{
		if (scrollPane == null || content == null)
		{
			return;
		}
		int spacer = footerSpacer.getPreferredSize().height;
		int withoutSpacer = content.getPreferredSize().height - spacer;
		int want = Math.max(0, scrollPane.getViewport().getHeight() - withoutSpacer);
		if (Math.abs(want - spacer) < 4)
		{
			return;
		}
		footerSpacer.setPreferredSize(new Dimension(1, want));
		footerSpacer.setMaximumSize(new Dimension(Integer.MAX_VALUE, want));
		footerSpacer.setMinimumSize(new Dimension(1, want));
		content.revalidate();
	}

	/** Shows one screen and clears whatever the last one left on the page. */
	private void setMode(Mode next)
	{
		mode = next;
		planOpen = false;
		// A plan belongs to the question that produced it.
		plan.clearPath();
		if (next != Mode.RANDOM)
		{
			randomContainer.removeAll();
		}
		showScreen();
		scrollTo(0);
	}

	private void scrollTo(int y)
	{
		SwingUtilities.invokeLater(() ->
			scrollPane.getViewport().setViewPosition(new java.awt.Point(0, y)));
	}

	/**
	 * Puts a plan on screen by itself; its own Back link closes it. Whatever screen
	 * asked for it is hidden, not cleared, so going back finds the pickers as
	 * they were left and a rolled suggestion still rolled.
	 */
	private void showPlan(Path path)
	{
		if (path != null && path.getGoal() != null)
		{
			rememberedGoal = path.getGoal();
			remember();
			home.setGoal(rememberedGoal);
			goals.setLast(rememberedGoal);
		}
		if (!planOpen)
		{
			scrolledTo = scrollPane.getViewport().getViewPosition().y;
		}
		planOpen = true;
		showScreen();
		plan.renderPath(path);
	}

	private void closePlan()
	{
		planOpen = false;
		plan.clearPath();
		showScreen();
		// Back to the place in the list the plan was opened from.
		scrollTo(scrolledTo);
	}

	/** Makes what is visible agree with the mode and with whether a plan is open. */
	private void showScreen()
	{
		home.container().setVisible(!planOpen && mode == Mode.START);
		goals.container().setVisible(!planOpen && mode == Mode.CHOOSE);
		randomContainer.setVisible(!planOpen && mode == Mode.RANDOM);
		plan.container().setVisible(planOpen);
		// A screen of its own, reached from the opening one. Sitting under
		// every other screen it made each of them a long page, and the opening
		// screen - two choices - the longest of all.
		boolean almost = !planOpen && mode == Mode.ALMOST;
		almostContainer.setVisible(almost);
		content.fadeIn();
		// A plan opened from any screen is a goal while it is on show.
		nav.show(tabs[(planOpen ? Mode.CHOOSE : mode).ordinal()]);
		revalidate();
		repaint();
		SwingUtilities.invokeLater(this::sinkFooter);
	}

	/**
	 * Picks one thing to do, from what the player can actually do right now.
	 * <p>
	 * The kind of thing is drawn first, then the thing. More than half the
	 * bundled activities are quests, and on a new account nearly everything
	 * open is one: drawn from a single pool, "Surprise me" answered "do a
	 * quest" nineteen times in twenty there. Each kind the player can do
	 * anything in now gets a fair turn, and the category filter is there for
	 * when they do have a mood in mind.
	 * <p>
	 * Within a kind the draw leans toward the front of the list, which the
	 * suggestion engine has put in order: fights not yet tried and nearest the
	 * player's level, quests easiest first.
	 */
	private void roll()
	{
		if (rollChill)
		{
			rollChillMethod();
			return;
		}
		rolledMethod = null;
		List<Activity> pool = new ArrayList<>();
		// Logged out there is no player state to filter by, so the whole
		// catalogue is the pool and the panel says so rather than sitting empty.
		for (Activity activity : availableNow.isEmpty() ? allActivities : availableNow)
		{
			if (rollCategory != null && activity.getCategory() != rollCategory)
			{
				continue;
			}
			if (!recentRolls.contains(activity.getId()))
			{
				pool.add(activity);
			}
		}
		if (pool.isEmpty())
		{
			// Everything left is something we just offered: start the memory over
			// rather than refusing to roll.
			recentRolls.clear();
			for (Activity activity : availableNow.isEmpty() ? allActivities : availableNow)
			{
				if (rollCategory == null || activity.getCategory() == rollCategory)
				{
					pool.add(activity);
				}
			}
		}

		rolled = weightedPick(pool);
		if (rolled != null)
		{
			recentRolls.addLast(rolled.getId());
			while (recentRolls.size() > 6)
			{
				recentRolls.removeFirst();
			}
		}
		renderRoll();
	}

	/**
	 * Picks a nearly-AFK training method the player can use at their level.
	 * <p>
	 * The other moods roll an activity; this one rolls a way to train, because
	 * "something I can do while watching a film" is a question about effort,
	 * and effort is recorded on methods. Each method is offered once, at the
	 * bracket the player is in, in a skill they have not finished.
	 */
	private void rollChillMethod()
	{
		rolled = null;
		// By name alone: the Nightmare Zone is one idea, not three because it
		// trains Attack, Strength and Defence. It is offered for whichever of
		// those is furthest behind.
		Map<String, TrainingMethod> pool = new java.util.LinkedHashMap<>();
		for (TrainingMethod method : methods)
		{
			if (method.getAttention() != TrainingMethod.Attention.AFK || method.isPvpRisk())
			{
				continue;
			}
			Integer level = levels.get(method.getSkill().toUpperCase(Locale.ROOT));
			// Logged out there are no levels to go by, so every method is in.
			if (level != null && (level < method.getMinLevel() || level >= method.getMaxLevel()))
			{
				continue;
			}
			// Nor one the player cannot use: behind a quest they have not done,
			// or members only on a free account.
			if (method.isFreeOnly() && !freeToPlay)
			{
				continue;
			}
			if (level != null && (!usable(method) || (freeToPlay && !method.isFreeToPlay())))
			{
				continue;
			}
			TrainingMethod already = pool.get(method.getName());
			Integer other = already == null ? null
				: levels.get(already.getSkill().toUpperCase(Locale.ROOT));
			if (already == null || (level != null && other != null && level < other))
			{
				pool.put(method.getName(), method);
			}
		}
		List<String> keys = new ArrayList<>(pool.keySet());
		keys.removeIf(key -> recentRolls.contains("method:" + key));
		if (keys.isEmpty())
		{
			recentRolls.clear();
			keys.addAll(pool.keySet());
		}
		if (keys.isEmpty())
		{
			rolledMethod = null;
		}
		else
		{
			String key = keys.get(random.nextInt(keys.size()));
			rolledMethod = pool.get(key);
			recentRolls.addLast("method:" + key);
			while (recentRolls.size() > 6)
			{
				recentRolls.removeFirst();
			}
		}
		renderRoll();
	}

	/** Whether every quest and level a method needs first is behind the player. */
	private boolean usable(TrainingMethod method)
	{
		for (com.nowwhat.model.Requirement req : method.getRequirements())
		{
			switch (req.getType())
			{
				case QUEST_COMPLETE:
					if (!finished.contains(req.getValue()))
					{
						return false;
					}
					break;
				case QUEST_STARTED:
					if (!finished.contains(req.getValue()) && !started.contains(req.getValue()))
					{
						return false;
					}
					break;
				case SKILL_LEVEL:
				{
					Integer level = levels.get(req.getValue().toUpperCase(Locale.ROOT));
					if (level != null && level < req.getThreshold())
					{
						return false;
					}
					break;
				}
				default:
					break;
			}
		}
		return true;
	}

	/** Plans the skill a rolled method trains, with that method already picked in the plan. */
	private void planMethod(TrainingMethod method)
	{
		// To the top of the method's own range, across all of its brackets.
		int target = method.getMaxLevel();
		for (TrainingMethod other : methods)
		{
			if (other.getSkill().equals(method.getSkill()) && other.getName().equals(method.getName()))
			{
				target = Math.max(target, other.getMaxLevel());
			}
		}
		plan.prefer(method.getName());
		showPlan(pathResolver.apply(Goal.skillLevel(method.getSkill(), Math.min(99, target), false)));
	}

	private AnswerCard methodCard(TrainingMethod method)
	{
		AnswerCard card = new AnswerCard();
		card.icon = PanelIcons.skill(method.getSkill());
		card.kicker = "Train " + GoalView.titleCase(method.getSkill());
		card.title = method.getName();
		card.tags.add("Nearly AFK");
		if (method.getXpPerHour() != null && method.getXpPerHour() > 0)
		{
			card.tags.add("From " + XpTable.formatXp(method.getXpPerHour()) + " xp/hr");
		}
		card.text = method.getNotes();
		if (levels.isEmpty())
		{
			card.caution = "Rolled from every method. Log in so this can pick one for your levels.";
		}
		card.main = () -> planMethod(method);
		return card;
	}

	private Activity weightedPick(List<Activity> pool)
	{
		return pick(pool, random);
	}

	/**
	 * One of the pool: a kind drawn evenly from the kinds present, then one of
	 * that kind, the first in the list three times as likely as the last.
	 */
	static Activity pick(List<Activity> pool, java.util.Random random)
	{
		if (pool.isEmpty())
		{
			return null;
		}
		Map<Activity.Category, List<Activity>> byKind = new java.util.LinkedHashMap<>();
		for (Activity activity : pool)
		{
			byKind.computeIfAbsent(activity.getCategory(), kind -> new ArrayList<>()).add(activity);
		}
		List<List<Activity>> kinds = new ArrayList<>(byKind.values());
		List<Activity> kind = kinds.get(random.nextInt(kinds.size()));
		int size = kind.size();
		int total = 0;
		for (int i = 0; i < size; i++)
		{
			total += weight(i, size);
		}
		int target = random.nextInt(total);
		for (int i = 0; i < size; i++)
		{
			target -= weight(i, size);
			if (target < 0)
			{
				return kind.get(i);
			}
		}
		return kind.get(size - 1);
	}

	/** Three for the front of a list, falling evenly to one at the back. */
	private static int weight(int index, int size)
	{
		return size <= 1 ? 1 : 100 + 200 * (size - 1 - index) / (size - 1);
	}

	private void renderRoll()
	{
		randomContainer.removeAll();
		stack(randomContainer, sectionHeader("Something to do"));
		randomContainer.add(categoryRow());

		AnswerCard card = rollChill && rolledMethod != null ? methodCard(rolledMethod)
			: rolled != null ? rolledCard(rolled) : null;
		if (card == null)
		{
			PanelShapes.below(randomContainer, 12, PanelShapes.text(rollChill
				? "No low-effort method recorded for your levels yet."
				: "Nothing to pick from in that category.", SMALL_FONT, SUBTLE, kit.wrapWidth(0)));
		}
		else
		{
			card.mainText = "Show me how";
			card.otherText = "Roll again";
			card.other = this::roll;
			PanelShapes.below(randomContainer, 12, card.draw(kit.wrapWidth(0)));
		}

		randomContainer.revalidate();
		randomContainer.repaint();
		content.fadeIn();
		SwingUtilities.invokeLater(this::sinkFooter);
	}

	private AnswerCard rolledCard(Activity activity)
	{
		AnswerCard card = new AnswerCard();
		card.icon = PanelIcons.of(activity.getCategory(), 22);
		card.kicker = kindName(activity.getCategory());
		card.title = activity.getName();
		// A line each for a quest's start and its hardest fight; anything
		// longer is the plan's to lay out, and gets its one-line form.
		card.text = activity.getCategory() == Activity.Category.QUEST
			? activity.getHowTo() : activity.getDescription();
		if ((activity.getCategory() == Activity.Category.PVM
			|| activity.getCategory() == Activity.Category.MINIGAME) && !availableNow.isEmpty())
		{
			Integer kills = killCounts.get(activity.getId());
			card.tags.add(kills == null || kills <= 0 ? "New to you" : "Your count: " + kills);
		}
		if (availableNow.isEmpty())
		{
			card.caution = "Rolled from everything. Log in so this can pick something you can do now.";
		}
		card.main = () -> planFor(activity);
		return card;
	}

	private static String kindName(Activity.Category category)
	{
		if (category == null)
		{
			return "Activity";
		}
		if (category == Activity.Category.PVM)
		{
			return "Boss";
		}
		return GoalView.titleCase(category.name().replace('_', ' '));
	}

	/**
	 * What to roll from. Not a dropdown: at seven entries a few chips are fewer
	 * clicks than opening one, and they show what the choices are.
	 */
	private JPanel categoryRow()
	{
		List<JButton> chips = new ArrayList<>();
		chips.add(categoryChip("Anything", null));
		chips.add(categoryChip("Quests", Activity.Category.QUEST));
		chips.add(categoryChip("Bosses", Activity.Category.PVM));
		chips.add(categoryChip("Diaries", Activity.Category.DIARY));
		chips.add(categoryChip("Minigames", Activity.Category.MINIGAME));
		chips.add(categoryChip("Skilling", Activity.Category.SKILLING));
		// A mood rather than a category: it rolls a way to train, not a place to go.
		JButton chill = PanelShapes.chip("Something low-effort", rollChill, () ->
		{
			rollChill = true;
			roll();
		});
		chill.setToolTipText("A nearly-AFK training method you can use at your levels");
		chips.add(chill);
		return PanelShapes.flow(chips, kit.wrapWidth(0));
	}

	private JButton categoryChip(String text, Activity.Category category)
	{
		return PanelShapes.chip(text, !rollChill && rollCategory == category, () ->
		{
			rollChill = false;
			rollCategory = category;
			roll();
		});
	}

	private JLabel sectionHeader(String text)
	{
		JLabel label = PanelShapes.text(text, HEADER_FONT, PRIMARY, kit.wrapWidth(0));
		label.setBorder(new EmptyBorder(14, 0, 10, 0));
		return label;
	}

	/** Lets gear be drawn as a worn-equipment loadout, which needs the game thread for slots. */
	public void setClientThread(ClientThread clientThread)
	{
		plan.setClientThread(clientThread);
	}

	/**
	 * The player's current levels, pushed in by NowWhatPlugin on the Swing
	 * thread after each refresh.
	 * <p>
	 * A plan is rendered once and then sat there while the player went and did
	 * it, so a step stayed on screen after it was finished and the list only
	 * ever got longer to scroll through. The rendered plan is rebuilt when, and
	 * only when, this changes which steps count as finished - it is called on
	 * every refresh, and rebuilding the panel each time would make it flicker
	 * for no reason.
	 */
	public void setProgress(Map<String, Integer> currentLevels)
	{
		plan.setProgress(currentLevels, java.util.Collections.emptySet());
	}

	/**
	 * @param finishedActivities the name of every quest, diary tier and other
	 *                           activity with a done state that the player has
	 *                           reached
	 */
	/** Quests in progress, which is all some training methods ask of a quest. */
	public void setStartedQuests(Set<String> startedQuests)
	{
		started = startedQuests == null ? java.util.Collections.emptySet() : startedQuests;
	}

	public void setProgress(Map<String, Integer> currentLevels, Set<String> finishedActivities)
	{
		levels = currentLevels == null ? java.util.Collections.emptyMap() : currentLevels;
		finished = finishedActivities == null ? java.util.Collections.emptySet() : finishedActivities;
		home.setLevels(levels);
		goals.setProgress(levels, finished);
		plan.setProgress(currentLevels, finishedActivities);
	}

	public void update(List<Activity> almostAvailable)
	{
		update(java.util.Collections.emptyList(), almostAvailable);
	}

	/**
	 * @param availableNowList what the player can do right now, which is also
	 *                         the pool a roll draws from
	 */
	public void update(List<Activity> availableNowList, List<Activity> almostAvailable)
	{
		update(availableNowList, almostAvailable, java.util.Collections.emptyMap());
	}

	/**
	 * @param missingById per activity id, the line saying what is still in the
	 *                    way ("Needs 91 Slayer, you have 87"). A suggestion
	 *                    that only named a category and a boss left the player
	 *                    to work out for themselves why it was "almost".
	 */
	public void update(List<Activity> availableNowList, List<Activity> almostAvailable,
		Map<String, String> missingById)
	{
		this.availableNow = availableNowList;
		home.setSuggestions(availableNowList, almostAvailable, missingById);
		goals.setAvailable(availableNowList);
		if (mode == Mode.RANDOM && rolled == null && rolledMethod == null)
		{
			// The panel can open before the first refresh arrives; once it does,
			// a roll that had nothing to draw from gets its answer.
			roll();
		}
		renderAlmost(almostAvailable, missingById);
	}

	/** What is on the "Almost there" screen, so a refresh that changes nothing leaves it alone. */
	private String almostDrawn;

	private void renderAlmost(List<Activity> almost, Map<String, String> missingById)
	{
		StringBuilder signature = new StringBuilder().append(kit.wrapWidth(0));
		for (Activity activity : almost)
		{
			signature.append('|').append(activity.getId()).append(missingById.get(activity.getId()));
		}
		if (signature.toString().equals(almostDrawn))
		{
			return;
		}
		almostDrawn = signature.toString();

		almostContainer.removeAll();
		stack(almostContainer, sectionHeader("Almost there"));
		almostContainer.add(PanelShapes.text(almost.isEmpty()
			? "Nothing close enough to list yet."
			: "Each of these is one step away.", SMALL_FONT, SUBTLE, kit.wrapWidth(0)));
		boolean first = true;
		for (Activity activity : almost)
		{
			String missing = missingById.get(activity.getId());
			PanelShapes.below(almostContainer, first ? 10 : 6, PanelShapes.row(
				PanelIcons.of(activity.getCategory(), 22), activity.getName(),
				missing == null ? kindName(activity.getCategory())
					: missing.replace(", which you can start now", ""),
				PanelIcons.glyph(PanelIcons.Glyph.CHEVRON, 12), kit.wrapWidth(0) - 78,
				() -> planFor(activity)));
			first = false;
		}
		almostContainer.revalidate();
		almostContainer.repaint();
	}
}
