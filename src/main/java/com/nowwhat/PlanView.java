package com.nowwhat;

import static com.nowwhat.PanelStyle.*;

import com.nowwhat.engine.XpTable;
import com.nowwhat.model.Activity;
import com.nowwhat.model.Goal;
import com.nowwhat.model.ItemSource;
import com.nowwhat.model.Path;
import com.nowwhat.model.PathStep;
import com.nowwhat.model.TrainingMethod;
import java.awt.Color;
import java.awt.Component;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.game.ItemManager;

/**
 * The plan to a goal as the sidebar shows it: the steps in order, which
 * method the player picked for each, what is already behind them, how to do
 * the thing at the end and what to take to it.
 * <p>
 * Split out of the panel, which keeps the goal pickers and the opening
 * screens. Everything a plan remembers between redraws lives here.
 */
class PlanView
{
	private final JPanel pathResultContainer = new JPanel();
	/** Where the next line goes: the step being drawn, or the page itself. */
	private JPanel into = pathResultContainer;

	/** The pages of a plan. Only the ones it has something for are offered. */
	private enum Tab
	{
		PATH, HOW, BRING
	}

	private Tab tab = Tab.PATH;
	/** The step to be getting on with, marked on the timeline; null when there is none. */
	private PathStep nextStep;
	/**
	 * The player's real levels, for telling which plan steps are behind them.
	 * Empty when logged out, which means nothing is finished - the honest answer
	 * when the panel has nothing to go on.
	 */
	private Map<String, Integer> levels = java.util.Collections.emptyMap();
	/** Names of the quests, diary tiers and the like that the game reports as complete. */
	private Set<String> doneActivities = java.util.Collections.emptySet();
	/**
	 * Whether finished steps are listed or folded away. Folded by default: a
	 * base-stats plan over thirteen skills is long enough that scrolling past
	 * the part you have already done to reach the part you are on is the main
	 * thing wrong with it.
	 */
	private boolean showFinishedSteps;
	/** An account that cannot use the Grand Exchange: shopping lists are not priced for it. */
	private boolean ironman;

	void setIronman(boolean ironman)
	{
		boolean changed = this.ironman != ironman;
		this.ironman = ironman;
		if (changed && lastPath != null)
		{
			// The account type can arrive after a remembered plan was put
			// back at login. Left alone, an ironman's plan went on saying
			// "Buy" until it was closed and opened again.
			renderPath(pathResolver.apply(lastPath.getGoal()), false);
		}
	}
	/**
	 * Option titles the player has picked, so a step with a choice can collapse
	 * to the one they chose instead of listing five every time.
	 * <p>
	 * Keyed by option title rather than by step, deliberately: pick "Hunter
	 * rumours" once and every later bracket that still offers it stays
	 * collapsed to it, while the bracket where it stops being available
	 * re-opens the choice on its own - which is exactly the point at which a
	 * player wants to be asked again.
	 */
	private final Set<String> chosenOptions = new HashSet<>();
	/**
	 * Step titles whose full option list is currently open. Steps start closed
	 * showing their top-rated option, because a plan that lists five methods for
	 * each of a dozen brackets is unreadable before it is informative - the
	 * alternatives are one click away and the count is always visible, so
	 * nothing is hidden, just folded.
	 */
	private final Set<String> expandedSteps = new HashSet<>();
	/** Last rendered path, so choosing an option can re-render without re-planning. */
	private Path lastPath;
	/**
	 * Option bodies already spelled out in the render currently being built,
	 * keyed on their exact text.
	 * <p>
	 * A method that spans a wide range is an option in every segment inside it
	 * - Runecraft's quest route covers four, Farming's tree runs cover three -
	 * and repeating its note, its quest list and its Quest Helper pointer under
	 * each one rebuilds the wall of text the collapsing exists to prevent.
	 * <p>
	 * Keying on the body text rather than on the method is what makes this safe:
	 * a method with an xp/hr rate carries a per-segment time estimate in its
	 * detail line ("~4.1 hrs at 130k xp/hr"), so its text differs between
	 * segments and it is never suppressed. Only genuinely identical bodies -
	 * which in practice means the rate-less, passive methods - collapse.
	 */
	private final Set<String> optionBodiesShown = new HashSet<>();

	private final PanelKit kit;
	/** Everything that turns written gear and supply lines into pictures. */
	private final GearView gear;
	private final Function<Goal, Path> pathResolver;
	/** Activities by id, so a finished plan can look up what to wear and bring. */
	private final Map<String, Activity> activitiesById;
	private final Map<String, ItemSource> itemSourcesById;
	/** Asks the panel to re-seat its footer once a plan has changed the page's height. */
	private final Runnable sinkFooter;

	PlanView(PanelKit kit, ItemManager itemManager, Function<Goal, Path> pathResolver,
		Map<String, Activity> activitiesById, Map<String, ItemSource> itemSourcesById,
		Runnable sinkFooter)
	{
		this.kit = kit;
		this.pathResolver = pathResolver;
		this.activitiesById = activitiesById;
		this.itemSourcesById = itemSourcesById;
		this.sinkFooter = sinkFooter;
		pathResultContainer.setLayout(new BoxLayout(pathResultContainer, BoxLayout.Y_AXIS));
		pathResultContainer.setBackground(BACKGROUND);
		pathResultContainer.setAlignmentX(Component.LEFT_ALIGNMENT);
		this.gear = new GearView(itemManager, pathResultContainer, kit::resultLine, () -> kit.wrapWidth(0), () ->
		{
			if (lastPath != null)
			{
				// Not scrolled to the top: the player did not ask for this redraw.
				renderPath(lastPath, false);
			}
		});
	}

	/** What the plan's Back link does. The panel replaces this to bring its own screens back. */
	private Runnable onClose = this::clearPath;

	void setOnClose(Runnable onClose)
	{
		this.onClose = onClose;
	}

	/** Whether a goal is the player's active path, and what the button for that does. */
	private Predicate<Goal> isActive = goal -> false;
	private Consumer<Goal> toggleActive = goal ->
	{
	};

	void setActivation(Predicate<Goal> isActive, Consumer<Goal> toggleActive)
	{
		this.isActive = isActive;
		this.toggleActive = toggleActive;
	}

	/** Shrinks the plan to the small box on the opening screen, or takes it off there. */
	private void renderActivation(Goal goal)
	{
		boolean active = isActive.test(goal);
		into.add(PanelShapes.button(active ? "Stop this path" : "Make this my active path", null, !active, () ->
		{
			toggleActive.accept(goal);
			// Still open after stopping: the button has changed what it says.
			if (lastPath != null)
			{
				redraw();
			}
		}));
		into.add(javax.swing.Box.createVerticalStrut(12));
	}

	/** The column the plan is drawn into, for the panel to place. */
	JPanel container()
	{
		return pathResultContainer;
	}

	/** Lets gear be drawn as a worn-equipment loadout, which needs the game thread for slots. */
	void setClientThread(ClientThread clientThread)
	{
		gear.setClientThread(clientThread);
	}

	/** Told whenever the player picks a method, so the panel can keep the choice. */
	private Runnable onChoice = () ->
	{
	};

	void setOnChoice(Runnable onChoice)
	{
		this.onChoice = onChoice;
	}

	/** The method names the player has picked, for keeping between sessions. */
	Set<String> chosen()
	{
		return java.util.Collections.unmodifiableSet(chosenOptions);
	}

	/** Puts back the choices of an earlier session. */
	void setChosen(java.util.Collection<String> titles)
	{
		chosenOptions.clear();
		chosenOptions.addAll(titles);
	}

	/** Picks a method by name before a plan is drawn, as if it had been clicked in it. */
	void prefer(String title)
	{
		chosenOptions.add(title);
		onChoice.run();
	}

	/**
	 * What the player owns, in any variant, and whether their bank is part of
	 * that. An open plan is drawn again when it changes, without moving the
	 * view: a loadout that still shows the helm you just bought as missing is
	 * the plan being wrong, but nobody asked for the redraw.
	 */
	void setOwned(Set<Integer> owned, boolean bankSeen)
	{
		if (gear.setOwned(owned, bankSeen) && lastPath != null)
		{
			renderPath(lastPath, false);
		}
	}

	/** Kill counts by activity id; only fights with a count on record are in it. */
	private Map<String, Integer> killCounts = java.util.Collections.emptyMap();

	void setKillCounts(Map<String, Integer> byActivityId)
	{
		killCounts = byActivityId == null ? java.util.Collections.emptyMap() : byActivityId;
	}

	/**
	 * How many times the player has done the thing this plan ends in, when
	 * RuneLite has a count for it. Said only when there is one: no count means
	 * no kill message has been seen, which is not the same as never having been.
	 */
	private void renderKillCount(Path path)
	{
		Activity target = preparationFor(path);
		Integer count = target == null ? null : killCounts.get(target.getId());
		if (count == null || count <= 0)
		{
			return;
		}
		JLabel line = kit.resultLine("Your " + target.getName() + " count: "
			+ exact(count), SUBTLE, 0);
		line.setFont(SMALL_FONT);
		stack(into, line);
	}

	/**
	 * Renders a Path (from any of the three goal types) as an ordered,
	 * numbered list of concrete steps, plus any warnings the planner hit.
	 */
	void renderPath(Path path)
	{
		renderPath(path, true);
	}

	/** Draws the same plan again, leaving the view where the player has it. */
	private void redraw()
	{
		renderPath(lastPath, false);
	}

	/** @param opened true for a plan just asked for, which starts at its top on its first page */
	private void renderPath(Path path, boolean opened)
	{
		lastPath = path;
		optionBodiesShown.clear();
		gear.beginRender();
		pathResultContainer.removeAll();
		into = pathResultContainer;

		Upcoming next = path.isAlreadyComplete() || path.isRequirementsAlreadyMet() ? null : upcoming(path);
		nextStep = next == null ? null : next.first;
		renderHeader(path, next);
		renderKillCount(path);

		if (path.isAlreadyComplete())
		{
			// An item goal can be "already done" purely because one is sitting in
			// the bank, which is a dead end for the player who wants a second one
			// - or whose bank this plugin has read wrong. Offer the route anyway
			// rather than making them inflate the quantity until a plan appears.
			Goal goal = path.getGoal();
			stack(into, spaced(kit.resultLine("Already done.", CHOSEN, 0), 10));
			if (goal.getType() == Goal.Type.ITEM_QUANTITY && goal.isCountOwned())
			{
				PanelShapes.below(into, 8, PanelShapes.button("Plan it anyway", null, false,
					() -> renderPath(pathResolver.apply(goal.ignoringWhatIsOwned()))));
			}
		}
		else
		{
			renderActivation(path.getGoal());
			renderPages(path, opened);
		}

		for (String warning : path.getWarnings())
		{
			stack(into, spaced(kit.resultLine("! " + warning, WARN, 0), 8));
		}

		pathResultContainer.revalidate();
		pathResultContainer.repaint();

		SwingUtilities.invokeLater(() ->
		{
			sinkFooter.run();
			if (opened)
			{
				kit.scrollPane.getViewport().setViewPosition(new java.awt.Point(0, 0));
			}
		});
	}

	private static JLabel spaced(JLabel label, int above)
	{
		label.setBorder(new EmptyBorder(above, 0, 1, 0));
		return label;
	}

	/** The way back, what the plan is for, and how much of it is left. */
	private void renderHeader(Path path, Upcoming next)
	{
		Goal goal = path.getGoal();
		String kind = kindOf(goal);
		String left;
		if (path.isAlreadyComplete())
		{
			left = "done";
		}
		else if (path.isRequirementsAlreadyMet() || next == null)
		{
			left = "ready to go";
		}
		else
		{
			left = next.total + (next.total == 1 ? " step" : " steps") + " to go";
		}

		JPanel head = new JPanel(new java.awt.BorderLayout(8, 0));
		head.setOpaque(false);
		head.setBorder(new EmptyBorder(10, 0, 10, 0));
		JPanel back = PanelShapes.centred(PanelShapes.iconButton(
			PanelIcons.glyph(PanelIcons.Glyph.CHEVRON_LEFT, 14), "Back", () -> onClose.run()), 0, 0);
		back.setBorder(new EmptyBorder(0, 0, 0, 0));
		head.add(back, java.awt.BorderLayout.WEST);
		int width = kit.wrapWidth(0) - 24 - 32 - 16;
		JPanel words = new JPanel();
		words.setOpaque(false);
		words.setLayout(new BoxLayout(words, BoxLayout.Y_AXIS));
		words.add(PanelShapes.text(goal.getLabel(), STEP_TITLE_FONT, PRIMARY, width));
		words.add(PanelShapes.text(kind + ", " + left, SMALL_FONT, SUBTLE, width));
		head.add(words, java.awt.BorderLayout.CENTER);
		JPanel picture = PanelShapes.centred(
			PanelShapes.tile(PanelIcons.of(goal, activitiesById), 32), 0, 0);
		picture.setBorder(new EmptyBorder(0, 0, 0, 0));
		head.add(picture, java.awt.BorderLayout.EAST);
		stack(into, head);
	}

	/** What sort of goal this is, in a word or two. */
	private String kindOf(Goal goal)
	{
		Activity activity = activitiesById.get(goal.getActivityId());
		if (activity != null)
		{
			switch (activity.getCategory())
			{
				case PVM:
					return "Boss";
				case QUEST:
					return "Quest";
				case DIARY:
					return "Diary";
				case MINIGAME:
					return "Minigame";
				case CLUE_SCROLL:
					return "Clues";
				default:
					return "Activity";
			}
		}
		return goal.getItemId() != null ? "Item" : goal.getSkillName() != null ? "Skill" : "All skills";
	}

	/**
	 * The path, what to do at the end of it, and what to take there, each on a
	 * page of its own. In one column the kit for a boss sat under forty quests,
	 * where nobody who did not already know it was there would find it.
	 */
	private void renderPages(Path path, boolean opened)
	{
		Activity goalActivity = targetActivity(path);
		String howTo = howTo(goalActivity);
		Activity kit = preparationFor(path);
		boolean met = path.isRequirementsAlreadyMet();

		List<Tab> pages = new ArrayList<>();
		if (!met)
		{
			pages.add(Tab.PATH);
		}
		if (howTo != null)
		{
			pages.add(Tab.HOW);
		}
		if (kit != null)
		{
			pages.add(Tab.BRING);
		}
		if (opened || !pages.contains(tab))
		{
			// Nothing in the way opens on how to do it: "can I" is answered,
			// and "what do I do" is the question left.
			tab = pages.isEmpty() ? Tab.PATH : pages.get(0);
		}
		if (pages.size() > 1)
		{
			List<String> names = new ArrayList<>();
			for (Tab page : pages)
			{
				names.add(page == Tab.PATH ? "Path" : page == Tab.BRING ? "Bring"
					: goalActivity.getCategory() == Activity.Category.PVM ? "Fight" : "How to");
			}
			stack(into, PanelShapes.segments(names, pages.indexOf(tab), at ->
			{
				renderPage(pages.get(at));
			}));
			into.add(javax.swing.Box.createVerticalStrut(12));
		}

		if (met && (pages.isEmpty() || tab == pages.get(0)))
		{
			stack(into, this.kit.resultLine("You already meet every requirement, so you can "
				+ "start this now.", CHOSEN, 0));
		}
		if (tab == Tab.HOW)
		{
			renderHowTo(howTo);
		}
		else if (tab == Tab.BRING)
		{
			renderPreparation(kit, borrowedFrom(path, kit));
		}
		else if (met)
		{
			renderHandover(path);
		}
		else if (path.getSteps().isEmpty())
		{
			if (path.getWarnings().isEmpty())
			{
				stack(into, this.kit.resultLine("Nothing to plan \u2014 should be achievable right now.",
					PRIMARY, 0));
			}
		}
		else
		{
			renderSteps(path);
		}
	}

	/** Turns to another page of the plan, from its top. */
	private void renderPage(Tab page)
	{
		tab = page;
		redraw();
		SwingUtilities.invokeLater(() ->
			kit.scrollPane.getViewport().setViewPosition(new java.awt.Point(0, 0)));
	}

	/**
	 * Something the player already qualifies for that this plugin has no page
	 * on: a quest or a diary, mostly. That is exactly when Quest Helper is most
	 * useful, and it is where every rolled suggestion lands.
	 */
	private void renderHandover(Path path)
	{
		for (PathStep step : path.getSteps())
		{
			if (step.isTarget() && isHandedOff(step))
			{
				stack(into, kit.questHelperPointer(step.getType(), 1));
				break;
			}
		}
		for (PathStep step : path.getSteps())
		{
			for (PathStep.Option option : step.getAlternatives())
			{
				if (option.getWikiUrl() != null)
				{
					stack(into, kit.wikiLink(option.getWikiUrl(), 0));
				}
			}
		}
	}

	private void renderSteps(Path path)
	{
		List<PathStep> steps = path.getSteps();
		if (onlyRecommendedInTheWay(path))
		{
			// The suggestion list holds a fight back until the recommended
			// stats are met; the plan has to say the same thing it does,
			// without pretending the game is what stops the player.
			stack(into, kit.resultLine("You meet every requirement, so nothing stops "
				+ "you going now. The steps below only close the gap to the stats the wiki "
				+ "recommends.", CHOSEN, 0));
		}
		String summary = summary(steps.stream().filter(step -> !isFinished(step))
			.collect(java.util.stream.Collectors.toList()));
		if (summary != null)
		{
			JLabel line = kit.resultLine(summary, DETAIL, 0);
			line.setFont(SMALL_FONT);
			stack(into, line);
		}

		// Steps the player is already past come out of the list, so what is
		// left is what there is left to do. They are a link away, not gone:
		// a plan that quietly drops things is a plan you cannot check.
		int done = finishedCount(path);
		if (done > 0)
		{
			stack(into, doneLink(showFinishedSteps
				? "Hide the " + done + " finished"
				: done + " step" + (done == 1 ? "" : "s") + " done already \u2014 show "
					+ (done == 1 ? "it" : "them")));
			if (!showFinishedSteps)
			{
				List<PathStep> left = new ArrayList<>();
				for (PathStep step : steps)
				{
					if (!isFinished(step))
					{
						left.add(step);
					}
				}
				steps = left;
			}
		}
		if (steps.isEmpty() && done > 0)
		{
			stack(into, kit.resultLine("Every step in this plan is behind you \u2014 plan it again "
				+ "to see what is next.", CHOSEN, 0));
		}
		if (into.getComponentCount() > 0)
		{
			into.add(javax.swing.Box.createVerticalStrut(8));
		}

		int number = 1;
		for (int at = 0; at < steps.size(); at++)
		{
			PathStep step = steps.get(at);
			final int here = number;

			// A run of prerequisite quests (or diary tiers) collapses into one
			// listed block: naming them and their order is this plugin's job,
			// walking you through them is Quest Helper's. The goal itself is
			// excluded - it's the destination, not something needed first.
			if (isHandedOff(step) && !step.isTarget())
			{
				int end = at;
				while (end + 1 < steps.size()
					&& steps.get(end + 1).getType() == step.getType()
					&& !steps.get(end + 1).isTarget())
				{
					end++;
				}
				List<PathStep> items = steps.subList(at, end + 1);
				onTimeline(items, end + 1 == steps.size(), () -> renderHandoffBlock(here, items));
				at = end;
				number++;
				continue;
			}

			// Consecutive brackets that resolve to the same method are one
			// stretch of play, not several steps. Thieving 76-99 breaks into
			// eight brackets because the Knights of Ardougne rate ramps and
			// other methods come and go around it - but a player blackjacking
			// thugs is doing one thing for all 23 levels, and reading the same
			// method name under eight headings says otherwise. The brackets are
			// still there, one link away.
			int runEnd = sameMethodRunEnd(steps, at);
			if (runEnd > at)
			{
				List<PathStep> run = steps.subList(at, runEnd + 1);
				String runKey = runKey(run);
				boolean last = runEnd + 1 == steps.size();
				if (expandedSteps.contains(runKey))
				{
					stack(into, runLink(runKey, "\u2190 Back to one step ("
						+ run.get(0).getLevelFrom() + " \u2192 "
						+ run.get(run.size() - 1).getLevelTo() + ")"));
					for (int i = 0; i < run.size(); i++)
					{
						final PathStep bracket = run.get(i);
						final int numbered = number++;
						onTimeline(java.util.Collections.singletonList(bracket),
							last && i == run.size() - 1, () -> renderStep(numbered, bracket));
					}
				}
				else
				{
					onTimeline(run, last, () -> renderMergedRun(here, run, runKey));
					number++;
				}
				at = runEnd;
				continue;
			}

			onTimeline(java.util.Collections.singletonList(step), at + 1 == steps.size(),
				() -> renderStep(here, step));
			number++;
		}
	}

	/** Draws one step beside its mark on the line that runs down the plan. */
	private void onTimeline(List<PathStep> steps, boolean last, Runnable draw)
	{
		boolean done = true;
		for (PathStep step : steps)
		{
			done &= isFinished(step);
		}
		PanelShapes.Mark mark = done ? PanelShapes.Mark.DONE
			: steps.contains(nextStep) ? PanelShapes.Mark.NOW
			: steps.get(0).isTarget() ? PanelShapes.Mark.GOAL : PanelShapes.Mark.LATER;
		JPanel page = into;
		int outer = kit.cardInset;
		into = PanelShapes.timelineStep(mark, last);
		kit.cardInset = outer + PanelShapes.RAIL;
		try
		{
			if (mark == PanelShapes.Mark.NOW)
			{
				JLabel now = kit.resultLine("Do this next", ACCENT, 0);
				now.setFont(SMALL_FONT);
				stack(into, now);
			}
			draw.run();
			stack(page, into);
		}
		finally
		{
			into = page;
			kit.cardInset = outer;
		}
	}

	/** A step's name with a quiet line under it: its number, and what it costs or is. */
	private void renderStepTitle(String title, int number, PathStep step)
	{
		JLabel name = kit.resultLine(title, isFinished(step) ? SUBTLE : PRIMARY, 0);
		name.setFont(STEP_TITLE_FONT);
		stack(into, name);
		JLabel caption = kit.resultLine(stepCaption(number, step), SUBTLE, 0);
		caption.setFont(SMALL_FONT);
		stack(into, caption);
	}

	/**
	 * A long plan in one sentence: "In this plan: 3 skills to train, 4 quests
	 * and 2 things to get." Where to begin is marked on the timeline instead.
	 * Null for a plan short enough to take in at a glance.
	 */
	static String summary(List<PathStep> steps)
	{
		Set<String> skills = new LinkedHashSet<>();
		Set<String> quests = new LinkedHashSet<>();
		Set<String> diaries = new LinkedHashSet<>();
		int errands = 0;
		int count = 0;
		for (PathStep step : steps)
		{
			if (step.isTarget())
			{
				continue;
			}
			count++;
			switch (step.getType())
			{
				case TRAIN_SKILL:
					if (step.getSkill() != null)
					{
						skills.add(step.getSkill());
					}
					break;
				case DO_QUEST:
					quests.add(step.getTitle());
					break;
				case DO_DIARY:
					diaries.add(step.getTitle());
					break;
				case ACQUIRE_ITEM:
				case KILL_BOSS:
					errands++;
					break;
				default:
					break;
			}
		}
		if (count < 4)
		{
			return null;
		}
		List<String> parts = new ArrayList<>();
		if (!skills.isEmpty())
		{
			parts.add(skills.size() + (skills.size() == 1 ? " skill" : " skills") + " to train");
		}
		if (!quests.isEmpty())
		{
			parts.add(quests.size() + (quests.size() == 1 ? " quest" : " quests"));
		}
		if (!diaries.isEmpty())
		{
			parts.add(diaries.size() + (diaries.size() == 1 ? " diary tier" : " diary tiers"));
		}
		if (errands > 0)
		{
			parts.add(errands + (errands == 1 ? " thing" : " things") + " to get");
		}
		// One skill and nothing else is a list of brackets, not a plan to sum up.
		if (parts.isEmpty() || (parts.size() == 1 && skills.size() == 1))
		{
			return null;
		}
		String list = parts.size() == 1 ? parts.get(0)
			: String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.get(parts.size() - 1);
		return "In this plan: " + list + ".";
	}

	/** True when the plan has steps on the way to its goal and every one is only recommended. */
	private static boolean onlyRecommendedInTheWay(Path path)
	{
		boolean any = false;
		for (PathStep step : path.getSteps())
		{
			if (step.isTarget())
			{
				continue;
			}
			if (!step.isRecommended())
			{
				return false;
			}
			any = true;
		}
		return any;
	}

	/** The activity a path is aimed at, or null for skill and item goals. */
	private Activity targetActivity(Path path)
	{
		String id = path.getGoal().getActivityId();
		return id == null ? null : activitiesById.get(id);
	}

	/** The activity's own description, when it says more than what kind of thing it is. */
	static String howTo(Activity activity)
	{
		if (activity == null || activity.getHowTo() == null)
		{
			return null;
		}
		Activity.Category category = activity.getCategory();
		// A diary tier's description is a label and nothing more. A quest's
		// used to be too; it now says where the quest starts, how long it is
		// and what has to be fought, which is worth a player's reading before
		// Quest Helper takes them through it.
		if (category == Activity.Category.DIARY || "Quest".equals(activity.getHowTo().trim()))
		{
			return null;
		}
		String text = activity.getHowTo().trim();
		return text.isEmpty() ? null : text;
	}

	/**
	 * The how-to text, laid out: a gap before each paragraph, a short line
	 * ending in a colon as a heading, and "* " lines as an indented list under
	 * it, in the same dash-and-indent style as the inventory below.
	 */
	/** The list marker the inventory uses, as a number so the source stays ASCII. */
	private static final String EN_DASH = String.valueOf((char) 0x2013);

	private void renderHowTo(String text)
	{
		for (String raw : text.split("\n"))
		{
			String line = raw.trim();
			if (line.isEmpty())
			{
				continue;
			}
			JLabel label;
			if (line.startsWith("* "))
			{
				label = kit.resultLine(EN_DASH + " " + line.substring(2).trim(), DETAIL, 12);
				label.setFont(SMALL_FONT);
			}
			else if (line.endsWith(":") && line.length() <= 60)
			{
				label = kit.resultLine(line.substring(0, line.length() - 1), PRIMARY, 0);
				label.setFont(STEP_TITLE_FONT);
				label.setBorder(new EmptyBorder(10, 0, 2, 0));
			}
			else
			{
				// A paragraph of five sentences is a wall in a column this
				// narrow, so prose is broken into a couple of sentences at a time.
				for (String chunk : paragraphs(line))
				{
					JLabel paragraph = kit.resultLine(chunk, DETAIL, 0);
					paragraph.setBorder(new EmptyBorder(6, 0, 1, 0));
					stack(into, paragraph);
				}
				continue;
			}
			stack(into, label);
		}
	}

	/** Sentences regrouped into paragraphs of about two, never splitting one. */
	static List<String> paragraphs(String prose)
	{
		List<String> out = new ArrayList<>();
		StringBuilder current = new StringBuilder();
		for (String sentence : prose.split("(?<=[.!?])\\s+(?=[A-Z])"))
		{
			if (current.length() > 0 && current.length() + sentence.length() > PARAGRAPH_CHARS)
			{
				out.add(current.toString());
				current.setLength(0);
			}
			if (current.length() > 0)
			{
				current.append(' ');
			}
			current.append(sentence);
		}
		if (current.length() > 0)
		{
			out.add(current.toString());
		}
		return out;
	}

	/** Roughly two sentences, or four or five lines at sidebar width. */
	private static final int PARAGRAPH_CHARS = 170;

	/**
	 * The activity whose gear answers this plan, which is not always the thing
	 * the plan was asked for.
	 * <p>
	 * "Ancestral robe top" is a plan that ends in Chambers of Xeric and "Pet
	 * snakeling" is a plan that ends in Zulrah, and in both cases the player's
	 * next question is the one Chambers of Xeric and Zulrah already answer. The
	 * panel used to hand that answer over only when the goal happened to be the
	 * fight itself, so asking for the drop told you where to go and then stopped
	 * - exactly where picking the boss off the Activity list keeps going.
	 */
	private Activity preparationFor(Path path)
	{
		Activity own = targetActivity(path);
		if (own != null)
		{
			return own.hasPreparation() ? own : null;
		}

		ItemSource source = itemSourcesById.get(path.getGoal().getItemId());
		if (source == null)
		{
			return null;
		}
		// A crafted item has no fight of its own, but its pieces do. An abyssal
		// bludgeon is three Sire drops and a venator bow is Muspah shards, and
		// the plan for either is a trip to that boss - so its gear is what the
		// player needs. Only when every piece comes from the same boss, though:
		// a godsword's hilt and blade shards are four different fights, and
		// picking one boss's gear would answer a quarter of the question.
		Set<String> fights = new LinkedHashSet<>();
		fightsBehind(source, fights, new HashSet<>());
		if (fights.size() != 1)
		{
			return null;
		}
		Activity fight = activitiesById.get(fights.iterator().next());
		return fight != null && fight.hasPreparation() ? fight : null;
	}

	/** Every boss page an item or its recipe's pieces come from. */
	private void fightsBehind(ItemSource source, Set<String> fights, Set<String> visiting)
	{
		if (!visiting.add(source.getId()))
		{
			return;
		}
		if (ironman)
		{
			// The route the plan itself took: an ironman's rune crossbow is a
			// trip to the crazy archaeologist, where everyone else's is a
			// purchase with no fight behind it.
			source = source.forIronman();
		}
		if (source.getPreparationFrom() != null)
		{
			fights.add(source.getPreparationFrom());
		}
		for (ItemSource.Ingredient ingredient : source.getIngredients())
		{
			ItemSource part = itemSourcesById.get(ingredient.getItemId());
			if (part != null)
			{
				fightsBehind(part, fights, visiting);
			}
		}
	}

	/**
	 * Whose gear this is, when it is not the goal's own - the name to put in the
	 * heading. Null when the player asked for the fight itself and no heading
	 * beyond "What to bring" is needed.
	 */
	private String borrowedFrom(Path path, Activity preparation)
	{
		if (preparation.getId().equals(path.getGoal().getActivityId()))
		{
			// An activity that borrowed its own gear from another one already
			// knows whose it is.
			return preparation.getPreparationSource();
		}
		return preparation.getName();
	}

	/**
	 * What to wear, what to bring, and who helps once you're there.
	 * <p>
	 * Items are joined into a paragraph per kit rather than listed one slot per
	 * line: eleven slots across four kits is forty-odd lines in a 225px column,
	 * which is a wall, and the player is reading this to fill an inventory, not
	 * to audit a slot table.
	 */
	private void renderPreparation(Activity activity, String borrowedFrom)
	{
		// Named when the gear is someone else's: asking for a pet snakeling and
		// being handed a blowpipe and anti-venom only makes sense once the panel
		// has said the word "Zulrah" out loud.
		JLabel whose = kit.resultLine(borrowedFrom == null
			? "What to bring" : "What to bring to " + borrowedFrom, PRIMARY, 0);
		whose.setFont(STEP_TITLE_FONT);
		stack(into, whose);
		if (gear.ownedWithoutBank())
		{
			// Without it "what you own" is what you are carrying, and a kit
			// shown as mostly missing would be wrong about most of it.
			JLabel note = kit.resultLine("Open your bank once and the kit below will mark "
				+ "what you already own.", SUBTLE, 0);
			note.setFont(SMALL_FONT);
			stack(into, note);
		}

		for (List<Activity.GearSetup> family : GearView.setupFamilies(activity.getSetups()).values())
		{
			if (family.size() > 1)
			{
				String first = family.get(0).getName().trim();
				if (gear.renderSetupFamily(first.substring(0, first.indexOf(" (")), family))
				{
					continue;
				}
			}
			for (Activity.GearSetup setup : family)
			{
				gear.renderSetup(setup);
			}
		}

		if (!activity.getSupplies().isEmpty())
		{
			JLabel label = kit.resultLine("Inventory", PRIMARY, 0);
			label.setBorder(new EmptyBorder(6, 0, 0, 0));
			stack(into, label);
			GearView.Pictured supplies = gear.iconsFor(activity.getSupplies());
			gear.stackIcons(pathResultContainer, supplies);
			for (String supply : supplies.getInWords())
			{
				JLabel line = kit.resultLine("\u2013 " + supply, DETAIL, 12);
				line.setFont(SMALL_FONT);
				stack(into, line);
			}
		}

		if (activity.getHelperPlugin() != null)
		{
			stack(into, kit.helperPointer(activity.getHelperPlugin(),
				activity.getHelperPluginId(), "will help you through the fight itself.",
				"in-fight help", 0));
		}

		if (activity.getStrategyUrl() != null)
		{
			JLabel link = kit.resultLine("Full strategy on the wiki \u2197",
				ACCENT, 0);
			link.setFont(SMALL_FONT);
			link.setToolTipText(activity.getStrategyUrl());
			kit.makeClickable(link, () -> PanelKit.openUrl(activity.getStrategyUrl()));
			stack(into, link);
		}
	}

	/** Quests and diary tiers are both Quest Helper's territory, not ours. */
	private static boolean isHandedOff(PathStep step)
	{
		return step.getType() == PathStep.Type.DO_QUEST
			|| step.getType() == PathStep.Type.DO_DIARY;
	}

	/**
	 * Renders the quests or diary tiers a path needs as a plain numbered list -
	 * name, order, and a wiki link on each - followed by a pointer to Quest
	 * Helper.
	 * <p>
	 * Deliberately shallow. Quest Helper is a large, mature plugin that walks
	 * players through quests, diaries, miniquests and combat tasks properly, and
	 * a second, worse walkthrough helps nobody. What this plugin knows that
	 * Quest Helper doesn't is *which* of them a particular goal requires and in
	 * what order - and that is the part that otherwise costs a player a long
	 * session of reading wiki pages.
	 */
	private void renderHandoffBlock(int number, List<PathStep> items)
	{
		boolean diaries = items.get(0).getType() == PathStep.Type.DO_DIARY;
		if (items.size() == 1)
		{
			PathStep only = items.get(0);
			renderStepTitle(only.getTitle(), number, only);
			if (only.getTitle().startsWith("Part of ") && only.getDetail() != null)
			{
				JLabel howFar = kit.resultLine(only.getDetail(), DETAIL, 0);
				howFar.setFont(SMALL_FONT);
				stack(into, howFar);
			}
			if (only.getWikiUrl() != null)
			{
				stack(into, kit.wikiLink(only.getWikiUrl(), 0));
			}
			stack(into, kit.questHelperPointer(only.getType(), 1));
			return;
		}

		JLabel header = kit.resultLine(items.size() + (diaries ? " diary tiers" : " quests")
			+ " needed first", PRIMARY, 0);
		header.setFont(STEP_TITLE_FONT);
		stack(into, header);
		JLabel order = kit.resultLine("Step " + number + " \u00b7 in this order", SUBTLE, 0);
		order.setFont(SMALL_FONT);
		stack(into, order);

		// The first few, because the first is the one to do. Forty names in a
		// row pushed everything after them off the page.
		String key = "quests:" + items.get(items.size() - 1).getTitle();
		boolean all = items.size() <= QUESTS_SHOWN + 1 || expandedSteps.contains(key);
		JPanel card = kit.optionCard(false);
		int outer = kit.cardInset;
		kit.cardInset = outer + CARD_INSET;
		try
		{
			for (PathStep item : all ? items : items.subList(0, QUESTS_SHOWN))
			{
				boolean done = isFinished(item);
				JLabel line = kit.resultLine((done ? "\u2714 " : "") + item.getTitle(),
					done ? CHOSEN : PRIMARY, 0);
				if (item.getWikiUrl() != null)
				{
					line.setToolTipText(item.getWikiUrl());
					kit.makeClickable(line, () -> PanelKit.openUrl(item.getWikiUrl()));
				}
				stack(card, line);
				if (item.getTitle().startsWith("Part of ") && item.getDetail() != null)
				{
					// How far in the quest has to be, which is the whole point of
					// the line: "Part of Monkey Madness I" alone says nothing.
					JLabel howFar = kit.resultLine(item.getDetail(), SUBTLE, 8);
					howFar.setFont(SMALL_FONT);
					stack(card, howFar);
				}
			}
			if (items.size() > QUESTS_SHOWN + 1)
			{
				JLabel more = runLink(key, all ? "Show fewer"
					: "Show " + (items.size() - QUESTS_SHOWN) + " more");
				more.setBorder(new EmptyBorder(5, 0, 0, 0));
				stack(card, more);
			}
		}
		finally
		{
			kit.cardInset = outer;
		}
		stack(into, card);
		stack(into, kit.questHelperPointer(items.get(0).getType(), items.size()));
	}

	/** How many of a long list of quests show before the rest are asked for. */
	private static final int QUESTS_SHOWN = 5;

	/** One step on its own: caption, title, and its option or option list. */
	private void renderStep(int number, PathStep step)
	{
		renderStepTitle(step.getTitle(), number, step);
		if (step.getNeededFor() != null && !doneActivities.contains(step.getNeededFor()))
		{
			// Which quest wants this. A plan of nine skills and a dozen quests
			// read as two unrelated lists without it.
			JLabel why = kit.resultLine("For " + step.getNeededFor(), SUBTLE, 0);
			why.setFont(SMALL_FONT);
			stack(into, why);
		}

		Activity goal = step.isTarget() && lastPath != null ? targetActivity(lastPath) : null;
		if (goal != null && howTo(goal) != null)
		{
			// The thing itself. Its own page says how it goes; here, a line of it.
			JLabel what = kit.resultLine(HomeView.brief(goal), DETAIL, 0);
			what.setFont(SMALL_FONT);
			stack(into, what);
			JLabel more = kit.resultLine("How to do it \u2192", ACCENT, 0);
			more.setFont(SMALL_FONT);
			kit.makeClickable(more, () -> renderPage(Tab.HOW));
			stack(into, more);
			if (isHandedOff(step))
			{
				stack(into, kit.questHelperPointer(step.getType(), 1));
			}
		}
		else if (!step.hasChoice())
		{
			renderOption(step, step.getAlternatives().get(0), false);
			// Reaching a quest or diary you asked for is exactly where
			// Quest Helper takes over.
			if (isHandedOff(step))
			{
				stack(into, kit.questHelperPointer(step.getType(), 1));
			}
		}
		else if (expandedSteps.contains(step.getTitle()))
		{
			JLabel hint = kit.resultLine("Click one to keep just that method:", SUBTLE, 0);
			hint.setFont(SMALL_FONT);
			stack(into, hint);

			PathStep.Option picked = chosenFrom(step);
			for (PathStep.Option option : step.getAlternatives())
			{
				renderOption(step, option, option == picked);
			}
			stack(into, toggleLink(step, "Collapse", null));
		}
		else
		{
			PathStep.Option picked = chosenFrom(step);
			PathStep.Option shown = picked != null ? picked : step.getAlternatives().get(0);
			renderOption(step, shown, picked != null);

			// Undecided steps also show the quest route, if there is one.
			// Training is the plugin's own path and stays the headline,
			// but a bracket a player can quest straight past shouldn't
			// have that fact folded away behind "show 1 other" - that
			// would be deciding for them in the other direction. Once
			// they have actually picked something, their choice stands
			// alone.
			int shownCount = 1;
			if (picked == null)
			{
				for (PathStep.Option other : step.getAlternatives())
				{
					if (other != shown && !other.getQuests().isEmpty())
					{
						renderOption(step, other, false);
						shownCount++;
					}
				}
			}

			int others = step.getAlternatives().size() - shownCount;
			if (picked != null)
			{
				stack(into, toggleLink(step, "Change method",
					others + (others == 1 ? " other" : " others")));
			}
			else if (others > 0)
			{
				stack(into, toggleLink(step, "Show " + others
					+ " other method" + (others == 1 ? "" : "s"), null));
			}
		}
	}

	/**
	 * The last index of the run of level brackets starting at `at` that all show
	 * the same method, or `at` itself when the next bracket differs.
	 * <p>
	 * Which method a bracket shows depends on what the player has chosen, so this
	 * cannot be settled in the planner - it is recomputed on every redraw. A
	 * bracket whose option list is open is never swept into a run: its choice is
	 * on screen and merging would hide it mid-decision.
	 */
	private int sameMethodRunEnd(List<PathStep> steps, int at)
	{
		return sameMethodRunEnd(steps, at, false);
	}

	/** @param evenIfOpen merge across a bracket whose option list is open in the plan */
	private int sameMethodRunEnd(List<PathStep> steps, int at, boolean evenIfOpen)
	{
		PathStep first = steps.get(at);
		PathStep.Option shown = displayed(first);
		if (shown == null || !mergeable(first, evenIfOpen))
		{
			return at;
		}

		int end = at;
		while (end + 1 < steps.size())
		{
			PathStep next = steps.get(end + 1);
			if (!mergeable(next, evenIfOpen)
				|| next.isRecommended() != first.isRecommended()
				|| !next.getSkill().equals(first.getSkill())
				|| next.getLevelFrom() != steps.get(end).getLevelTo())
			{
				break;
			}
			PathStep.Option nextShown = displayed(next);
			if (nextShown == null || !nextShown.getTitle().equals(shown.getTitle()))
			{
				break;
			}
			end++;
		}
		return end;
	}

	private boolean mergeable(PathStep step, boolean evenIfOpen)
	{
		return step.getType() == PathStep.Type.TRAIN_SKILL
			&& step.hasLevels()
			&& (evenIfOpen || !expandedSteps.contains(step.getTitle()));
	}

	/** Where a plan stands: the step to be getting on with, as the plan itself shows it. */
	static final class Upcoming
	{
		/** This step's number and how many there are, counted the way the plan numbers them. */
		int number;
		int total;
		/** The step, or the first and last of the run of brackets or quests shown as one. */
		PathStep first;
		PathStep last;
		int count;
		/** The method over the whole run; null for a step that is not training. */
		PathStep.Option option;
	}

	/**
	 * The next thing to do in a plan, or null when only the goal itself is left.
	 * <p>
	 * Grouped exactly as the plan groups its steps. The opening screen used to
	 * read the planner's raw steps instead, so it said "Thieving 70 to 75" about
	 * a plan whose first step was 70 to 91.
	 */
	Upcoming upcoming(Path path)
	{
		List<PathStep> left = new ArrayList<>();
		for (PathStep step : path.getSteps())
		{
			if (!isFinished(step))
			{
				left.add(step);
			}
		}
		Upcoming found = null;
		// A threshold such as "200 Quest Points" is not something to go and do;
		// the quests after it are. It is the answer only when nothing else is.
		Upcoming threshold = null;
		int number = 0;
		for (int at = 0; at < left.size(); at++)
		{
			PathStep step = left.get(at);
			int end = at;
			if (isHandedOff(step) && !step.isTarget())
			{
				while (end + 1 < left.size()
					&& left.get(end + 1).getType() == step.getType()
					&& !left.get(end + 1).isTarget())
				{
					end++;
				}
			}
			else
			{
				end = sameMethodRunEnd(left, at, true);
			}
			number++;
			boolean info = step.getType() == PathStep.Type.INFO;
			if (!step.isTarget() && found == null && (!info || threshold == null))
			{
				Upcoming here = new Upcoming();
				here.number = number;
				here.first = step;
				here.last = left.get(end);
				here.count = end - at + 1;
				PathStep.Option shown = displayed(step);
				if (step.getType() == PathStep.Type.TRAIN_SKILL && shown != null)
				{
					here.option = mergeAcross(left.subList(at, end + 1), shown.getTitle()).option;
				}
				if (info)
				{
					threshold = here;
				}
				else
				{
					found = here;
				}
			}
			at = end;
		}
		Upcoming next = found != null ? found : threshold;
		if (next != null)
		{
			next.total = number;
		}
		return next;
	}

	/** The option a collapsed step shows: the chosen one, else the top-rated one. */
	private PathStep.Option displayed(PathStep step)
	{
		PathStep.Option picked = chosenFrom(step);
		if (picked != null)
		{
			return picked;
		}
		return step.getAlternatives().isEmpty() ? null : step.getAlternatives().get(0);
	}

	/** This run's identity in the expanded set - its range plus its method. */
	private String runKey(List<PathStep> run)
	{
		PathStep first = run.get(0);
		PathStep last = run.get(run.size() - 1);
		PathStep.Option shown = displayed(first);
		return "run:" + first.getSkill() + ":" + first.getLevelFrom() + "-" + last.getLevelTo()
			+ ":" + (shown == null ? "" : shown.getTitle());
	}

	private PathStep.Option matching(PathStep step, String title)
	{
		for (PathStep.Option option : step.getAlternatives())
		{
			if (option.getTitle().equals(title))
			{
				return option;
			}
		}
		return null;
	}

	/**
	 * A run of brackets as one step: the whole range in the title, the summed xp
	 * in the caption, one estimate covering the lot.
	 * <p>
	 * The estimate is summed bracket by bracket rather than divided once, because
	 * the same method is often recorded as several rows with a rising rate -
	 * Knights of Ardougne goes 141k at 75 to 240k at 95 - and dividing the total
	 * xp by any one of those rates would be wrong for most of the range. The rate
	 * is then shown as the span it actually covers.
	 */

	/**
	 * One method's whole showing across a merged run of brackets: the levels it
	 * actually covers, the xp it would carry over them, and its rate as the span
	 * it really spans rather than any single bracket's figure.
	 * <p>
	 * Pulled out because the headline and the alternatives need exactly the same
	 * arithmetic. It used to exist only for the headline, which is why the other
	 * ways to train a skill were only visible by expanding the brackets - and a
	 * method recorded in eight brackets then printed eight near-identical cards
	 * for the player to read past. Pyramid Plunder opening at 91 is not a
	 * footnote to Thieving; it is the answer for a third of the range.
	 */
	private static final class Across
	{
		private PathStep.Option option;
		private int from = Integer.MAX_VALUE;
		private int to = 0;
		private long xp;
		private int rateLow = Integer.MAX_VALUE;

		private boolean found()
		{
			return option != null;
		}
	}

	private Across mergeAcross(List<PathStep> run, String title)
	{
		Across across = new Across();
		PathStep.Option template = null;
		String detail = null;
		double hours = 0;
		boolean timed = true;
		int rateHigh = 0;

		for (PathStep bracket : run)
		{
			PathStep.Option here = matching(bracket, title);
			if (here == null)
			{
				continue;
			}
			if (template == null)
			{
				template = here;
			}
			across.from = Math.min(across.from, bracket.getLevelFrom());
			across.to = Math.max(across.to, bracket.getLevelTo());
			across.xp += bracket.getXpCost();
			if (detail == null && here.getDetail() != null && !here.getDetail().isEmpty())
			{
				// A bracketed method carries its note on its first bracket only,
				// so a run starting part-way up it would otherwise show no note
				// at all - the one place the note is most wanted.
				detail = here.getDetail();
			}
			Integer rate = here.getXpPerHour();
			if (rate == null || rate <= 0)
			{
				// A rate-less bracket (a quest route) would make any total a lie
				// about part of the range, so no estimate is shown at all.
				timed = false;
				continue;
			}
			across.rateLow = Math.min(across.rateLow, rate);
			rateHigh = Math.max(rateHigh, rate);
			hours += bracket.getXpCost() / (double) rate;
		}

		// Shopping lists add up over the run. Taking the first bracket's would
		// understate a merged range by however many brackets followed it, which
		// is the one way a count like this can be worse than no count at all.
		Map<String, Long> totals = new LinkedHashMap<>();
		Map<String, String> gathering = new java.util.HashMap<>();
		for (PathStep bracket : run)
		{
			PathStep.Option here = matching(bracket, title);
			if (here == null)
			{
				continue;
			}
			for (PathStep.Option.Needed line : here.getNeeded())
			{
				totals.merge(line.getItem(), line.getQuantity(), Long::sum);
				if (line.getGather() != null)
				{
					gathering.put(line.getItem(), line.getGather());
				}
			}
		}
		List<PathStep.Option.Needed> needed = new ArrayList<>();
		for (Map.Entry<String, Long> entry : totals.entrySet())
		{
			needed.add(new PathStep.Option.Needed(entry.getKey(), entry.getValue(),
				gathering.get(entry.getKey())));
		}

		if (template == null)
		{
			return across;
		}

		String meta = null;
		if (timed && hours > 0)
		{
			meta = "~" + XpTable.formatHours(hours) + " \u00b7 "
				+ (across.rateLow == rateHigh
					? XpTable.formatXp(across.rateLow) + " xp/hr"
					: XpTable.formatXp(across.rateLow) + "\u2013" + XpTable.formatXp(rateHigh)
						+ " xp/hr");
		}
		across.option = new PathStep.Option(template.getTitle(), detail, meta,
			template.getWikiUrl(), template.getQuests(), template.isPvpRisk(),
			template.isTickManipulation(), template.getXpPerHour(), template.getGear(),
			template.getSupplies())
			.withAttention(template.getAttention())
			.withNeeded(needed)
			.waitingOn(template.getWaiting())
			.planting(template.getPlants())
			.upgradingTo(template.getUpgrades());
		return across;
	}

	private void renderMergedRun(int number, List<PathStep> run, String runKey)
	{
		PathStep first = run.get(0);
		PathStep last = run.get(run.size() - 1);
		PathStep.Option shown = displayed(first);
		boolean picked = chosenFrom(first) != null;

		long totalXp = 0;
		Set<String> allTitles = new LinkedHashSet<>();
		for (PathStep bracket : run)
		{
			totalXp += bracket.getXpCost();
			for (PathStep.Option option : bracket.getAlternatives())
			{
				allTitles.add(option.getTitle());
			}
		}

		String title = capitalize(first.getSkill()) + " " + first.getLevelFrom()
			+ " \u2192 " + last.getLevelTo();
		PathStep.Option merged = mergeAcross(run, shown.getTitle()).option;
		// Single-option by construction, so renderOption leaves the name
		// unclickable: choosing happens in the brackets, which are one link away.
		PathStep mergedStep = new PathStep(PathStep.Type.TRAIN_SKILL, title,
			java.util.Collections.singletonList(merged))
			.withXpCost(totalXp)
			.withLevels(first.getSkill(), first.getLevelFrom(), last.getLevelTo());
		if (first.isRecommended())
		{
			mergedStep.asRecommended();
		}
		mergedStep.neededFor(first.getNeededFor());

		renderStepTitle(title, number, mergedStep);
		renderOption(mergedStep, merged, picked);

		// A quest route that skips part of this range stays visible even merged.
		// Folding it away behind a link would be the same mistake as sorting it to
		// the top, in the other direction: the player is told to train, with the
		// shortcut off screen.
		Set<String> questsAlreadyShown = new HashSet<>();
		if (!picked)
		{
			Set<String> questsShown = questsAlreadyShown;
			for (PathStep bracket : run)
			{
				for (PathStep.Option option : bracket.getAlternatives())
				{
					if (option.getQuests().isEmpty()
						|| option.getTitle().equals(shown.getTitle())
						|| !questsShown.add(option.getTitle()))
					{
						continue;
					}

					int from = first.getLevelTo();
					int to = first.getLevelFrom();
					for (PathStep other : run)
					{
						if (matching(other, option.getTitle()) != null)
						{
							from = Math.min(from, other.getLevelFrom());
							to = Math.max(to, other.getLevelTo());
						}
					}
					if (from > first.getLevelFrom() || to < last.getLevelTo())
					{
						stack(into, kit.microLabel("Shortcut \u00b7 covers "
							+ from + " \u2192 " + to, SUBTLE, 6, 12));
					}
					renderOption(bracket, option, false);
				}
			}
		}

		// The other ways to train this range, each once, merged the same way the
		// headline is - and deliberately NOT behind the bracket expansion. Those
		// are two different questions ("what else could I do?" and "where does
		// the rate change?"), and one link answering both meant the second
		// buried the first: Thieving 65-84 printed five near-identical
		// blackjacking cards, with Rogues' Castle and Pyramid Plunder somewhere
		// underneath them.
		List<Across> alternatives = new ArrayList<>();
		if (!picked)
		{
			for (String other : allTitles)
			{
				if (other.equals(shown.getTitle()) || questsAlreadyShown.contains(other))
				{
					continue;
				}
				Across across = mergeAcross(run, other);
				if (across.found())
				{
					alternatives.add(across);
				}
			}
			// Fastest first, by the rate at the bottom of each one's range: the
			// same figure, and the same order, the planner ranks a single
			// bracket's options by.
			alternatives.sort((a, b) -> b.rateLow != a.rateLow
				? Integer.compare(b.rateLow, a.rateLow)
				: a.option.getTitle().compareTo(b.option.getTitle()));
		}

		String altKey = runKey + "|alts";
		if (!alternatives.isEmpty())
		{
			if (expandedSteps.contains(altKey))
			{
				// A multi-option step, so each title stays clickable: picking one
				// of these is the same act as picking it inside a bracket.
				List<PathStep.Option> options = new ArrayList<>();
				for (Across across : alternatives)
				{
					options.add(across.option);
				}
				PathStep altStep = new PathStep(PathStep.Type.TRAIN_SKILL, title, options)
					.withLevels(first.getSkill(), first.getLevelFrom(), last.getLevelTo());
				JLabel hint = kit.resultLine("Click one to keep just that method:", SUBTLE, 0);
				hint.setFont(SMALL_FONT);
				stack(into, hint);
				for (Across across : alternatives)
				{
					// Only where it does not cover the whole run. "Covers 91 to
					// 99" is the fact worth a line; repeating the step's own
					// levels under every option would not be.
					if (across.from > first.getLevelFrom() || across.to < last.getLevelTo())
					{
						stack(into, kit.microLabel("Covers " + across.from
							+ " \u2192 " + across.to, SUBTLE, 6, 12));
					}
					renderOption(altStep, across.option, false);
				}
				stack(into, runLink(altKey, "Hide other methods"));
			}
			else
			{
				int others = alternatives.size();
				stack(into, runLink(altKey, "Show " + others + " other way"
					+ (others == 1 ? "" : "s") + " to train this"));
			}
		}

		stack(into, runLink(runKey, picked
			? "Change method (" + run.size() + " level brackets)"
			: "Show " + run.size() + " level brackets"));
	}

	/** Opens or closes a merged run of level brackets. */
	/**
	 * Folds the steps the player is already past away, or brings them back.
	 * <p>
	 * Its own state rather than an entry in {@code expandedSteps}: that set is
	 * keyed by step, and this is one switch for the whole plan.
	 */
	private JLabel doneLink(String text)
	{
		JLabel link = kit.resultLine(text, ACCENT, 0);
		link.setFont(SMALL_FONT);
		kit.makeClickable(link, () ->
		{
			showFinishedSteps = !showFinishedSteps;
			redraw();
		});
		return link;
	}

	private JLabel runLink(String runKey, String text)
	{
		JLabel link = kit.resultLine(text, ACCENT, 0);
		link.setFont(SMALL_FONT);
		kit.makeClickable(link, () ->
		{
			if (!expandedSteps.remove(runKey))
			{
				expandedSteps.add(runKey);
			}
			redraw();
		});
		return link;
	}

	private String capitalize(String text)
	{
		if (text == null || text.isEmpty())
		{
			return text == null ? "" : text;
		}
		return text.substring(0, 1).toUpperCase(java.util.Locale.ROOT)
			+ text.substring(1).toLowerCase(java.util.Locale.ROOT);
	}

	/**
	 * The option this step is collapsed to, or null while the choice is still
	 * open. Only collapses on an unambiguous match - if two of a step's options
	 * were somehow both chosen, showing the list again beats picking for them.
	 */
	private PathStep.Option chosenFrom(PathStep step)
	{
		PathStep.Option found = null;
		for (PathStep.Option option : step.getAlternatives())
		{
			if (chosenOptions.contains(option.getTitle()))
			{
				if (found != null)
				{
					return null;
				}
				found = option;
			}
		}
		return found;
	}

	/**
	 * One option: its title, its detail line and its wiki link. When the step
	 * still has an open choice the title is clickable, and clicking it collapses
	 * the step to that option.
	 */
	private void renderOption(PathStep step, PathStep.Option option, boolean selected)
	{
		JPanel card = kit.optionCard(selected);
		int outer = kit.cardInset;
		kit.cardInset = outer + CARD_INSET;
		try
		{
			fillOption(card, step, option, selected);
		}
		finally
		{
			kit.cardInset = outer;
		}

		// A repeat whose every line was suppressed as already-said would
		// otherwise leave an empty box behind.
		if (card.getComponentCount() > 0)
		{
			stack(into, card);
		}
	}

	/** The contents of one option box. */
	private void fillOption(JPanel card, PathStep step, PathStep.Option option, boolean selected)
	{
		// A single-option step mirrors its own title into that option, so
		// printing both just says the same thing twice.
		if (!option.getTitle().equals(step.getTitle()))
		{
			String bullet = selected ? "\u2714 " : "";
			JLabel title = kit.resultLine(bullet + option.getTitle(), selected ? CHOSEN : PRIMARY, 0);
			title.setFont(OPTION_FONT);
			if (step.hasChoice() && !selected)
			{
				kit.makeClickable(title, () -> choose(step, option));
			}
			stack(card, title);
		}

		boolean questRoute = !option.getQuests().isEmpty();
		// The time estimate is deliberately NOT part of this key. It differs for
		// every segment a method spans, so counting it would mean the prose was
		// never a repeat and the same three-line note printed under all nine
		// Knights of Ardougne brackets.
		String body = String.join("", option.getTitle(), String.valueOf(option.getDetail()),
			String.valueOf(option.getQuests()));
		boolean alreadySaid = !optionBodiesShown.add(body);

		// Tags and the estimate always render. A Wilderness warning is not
		// something to suppress as a duplicate, and the estimate is the one part
		// that genuinely changed since the last time this method appeared.
		List<javax.swing.JComponent> tags = new ArrayList<>();
		if (option.isPvpRisk())
		{
			tags.add(PanelShapes.tag("Wilderness, PvP risk", WARN));
		}
		if (option.getMeta() != null && !option.getMeta().isEmpty())
		{
			for (String fact : option.getMeta().split(" \u00b7 "))
			{
				tags.add(PanelShapes.tag(fact, PRIMARY));
			}
		}
		if (option.isTickManipulation())
		{
			tags.add(PanelShapes.tag("Tick manipulation", PRIMARY));
		}
		// The attention cost, where it has been judged. Deliberately not amber:
		// amber is reserved for "you can lose what you brought". A method being
		// hard work is a trade-off to weigh, not a warning.
		if (option.getAttention() == TrainingMethod.Attention.DEMANDING)
		{
			tags.add(PanelShapes.tag("Constant input", PRIMARY));
		}
		else if (option.getAttention() == TrainingMethod.Attention.AFK)
		{
			tags.add(PanelShapes.tag("Nearly AFK", PRIMARY));
		}
		if (!tags.isEmpty())
		{
			PanelShapes.below(card, card.getComponentCount() == 0 ? 0 : 4,
				PanelShapes.flow(tags, kit.wrapWidth(0)));
			card.add(javax.swing.Box.createVerticalStrut(4));
		}

		if (alreadySaid)
		{
			// Said in full once already. A quest route is worth pointing back to;
			// for an ordinary method the estimate above is the news.
			if (questRoute)
			{
				JLabel repeat = kit.resultLine("The same quests as above \u2014 they cover this "
					+ "range too.", DETAIL, 0);
				repeat.setFont(SMALL_FONT);
				stack(card, repeat);
			}
			return;
		}

		if (option.getDetail() != null && !option.getDetail().isEmpty())
		{
			JLabel detail = kit.resultLine(option.getDetail(), DETAIL, 0);
			detail.setFont(SMALL_FONT);
			stack(card, detail);
		}

		renderPlants(card, option.getPlants(), step.getLevelFrom());

		// What to take, in the box with the method that needs it. The same
		// pictures a boss setup gets: "Maniacal monkeys" answers where to go and
		// leaves the player in the bank wondering what to bring, which is the
		// question they were going to the wiki for.
		renderKit(card, "Wear", option.getGear(), true);
		if (!option.getUpgrades().isEmpty())
		{
			stack(card, quietLine("Next: " + String.join("; ", option.getUpgrades()) + "."));
		}
		renderKit(card, "Bring", option.getSupplies(), false);
		renderNeeded(card, option.getNeeded());

		// Name the quests, then let Quest Helper take the player through each
		// one and its own requirements; they come back here afterwards to pick
		// the path up.
		if (questRoute)
		{
			for (String quest : option.getQuests())
			{
				stack(card, kit.resultLine("\u2022 " + quest, PRIMARY, 0));
			}
			stack(card,
				kit.questHelperPointer(PathStep.Type.DO_QUEST, option.getQuests().size()));
		}

		// A method the player cannot use yet names the quest in its note. One
		// click from there to what that quest takes, so the note is not a
		// dead end.
		for (com.nowwhat.model.Requirement waiting : option.getWaiting())
		{
			Activity quest = questNamed(waiting);
			if (quest != null && !inPlan(quest.getName()))
			{
				// The note above says so when the quest only has to be started; said here
				// as well, the link ran off the edge of the card.
				stack(card, kit.linkRow(java.util.Collections.singletonList(kit.actionLink(
					"Plan " + quest.getName(),
					() -> renderPath(pathResolver.apply(Goal.activity(quest.getId(), quest.getName(),
						lastPath != null && lastPath.getGoal().isAllowTickManipulation()))))), 0));
			}
		}

		// What a "Buy" step costs. Without it the plan said to buy a thing and
		// left the player to find out whether they could afford it.
		String price = step.getBuyItemId() > 0 && !ironman
			? priceLine(gear.priceOf(step.getBuyItemId()), step.getBuyQuantity()) : null;
		if (price != null)
		{
			JLabel cost = kit.resultLine(price, DETAIL, 0);
			cost.setFont(SMALL_FONT);
			cost.setBorder(new EmptyBorder(4, 0, 1, 0));
			stack(card, cost);
		}

		if (option.getWikiUrl() != null)
		{
			stack(card, kit.linkRow(java.util.Collections.singletonList(
				kit.actionLink("Wiki \u2197", () -> PanelKit.openUrl(option.getWikiUrl()))), 0));
		}
	}

	/** Whether the plan on screen already has this quest as a step of its own. */
	private boolean inPlan(String questName)
	{
		if (lastPath == null)
		{
			return false;
		}
		for (PathStep step : lastPath.getSteps())
		{
			if (step.getType() == PathStep.Type.DO_QUEST
				&& (step.getTitle().equals(questName) || step.getTitle().equals("Start " + questName)))
			{
				return true;
			}
		}
		return false;
	}

	/** The quest a method is waiting on, or null when it waits on something else. */
	private Activity questNamed(com.nowwhat.model.Requirement waiting)
	{
		if (waiting.getType() != com.nowwhat.model.Requirement.Type.QUEST_COMPLETE
			&& waiting.getType() != com.nowwhat.model.Requirement.Type.QUEST_STARTED)
		{
			return null;
		}
		for (Activity activity : activitiesById.values())
		{
			if (activity.getCategory() == Activity.Category.QUEST
				&& activity.getName().equals(waiting.getValue()))
			{
				return activity;
			}
		}
		return null;
	}

	/**
	 * The price under a "Buy" step, or null while it is being fetched or when
	 * the Grand Exchange quotes none. Rounded for the reason the shopping
	 * list's total is: a price moves by the hour.
	 */
	static String priceLine(long each, int quantity)
	{
		if (each <= 0)
		{
			return null;
		}
		String one = XpTable.formatXp(each) + " gp";
		return quantity <= 1
			? "About " + one + " at Grand Exchange prices"
			: "About " + XpTable.formatXp(each * quantity) + " gp at Grand Exchange prices ("
				+ one + " each)";
	}

	/**
	 * Supplies no shop or Grand Exchange offer will get you. "Buy 167,500 blessed
	 * bone shards" sends a player looking for something that cannot be traded.
	 */
	private static final Set<String> MADE_NOT_BOUGHT =
		java.util.Collections.singleton("blessed bone shards");

	/**
	 * What this range will use up, one to a line, each picture with its full count beside it.
	 * <p>
	 * Pictured like the gear, because it is the same question one step
	 * later: the plan says 16 hours at a gilded altar, and the player's next
	 * move is to work out how many dragon bones that is and go and buy them.
	 * Doing that division in the panel is the difference between a plan you can
	 * read and a plan you can act on - and it was being done on the wiki, in
	 * another tab, with the numbers copied across by hand.
	 */
	private void renderNeeded(JPanel card, List<PathStep.Option.Needed> needed)
	{
		if (needed.isEmpty())
		{
			return;
		}

		boolean allMade = true;
		for (PathStep.Option.Needed line : needed)
		{
			allMade &= MADE_NOT_BOUGHT.contains(line.getItem().toLowerCase(java.util.Locale.ROOT));
		}
		stack(card, kit.microLabel(allMade ? "Make" : ironman ? "Gather" : "Buy", SUBTLE, 6, 12));
		GearView.Pictured pictured = new GearView.Pictured();
		// What the list comes to at the Grand Exchange. A plan that says 23,423
		// bones has told you how many and not whether you can afford them, and
		// that sum is the next thing a player leaves the client to work out.
		long cost = 0;
		boolean priced = false;
		boolean unpriced = false;
		// A price still on its way; the plan is drawn again when it arrives,
		// and no total is better than one that is missing an item.
		boolean pending = false;
		for (PathStep.Option.Needed line : needed)
		{
			boolean made = MADE_NOT_BOUGHT.contains(line.getItem().toLowerCase(java.util.Locale.ROOT));
			Integer id = gear.firstItemFor(line.getItem());
			if (id == null || pictured.names.size() >= GearView.MAX_ICONS)
			{
				// No sprite for it: the count is the point, so it goes back to
				// words rather than being dropped.
				pictured.inWords.add(exact(line.getQuantity()) + " "
					+ line.getItem().toLowerCase(java.util.Locale.ROOT));
				unpriced |= !made;
				continue;
			}
			pictured.names.putIfAbsent(id, line.getItem());
			pictured.counts.put(id, exact(line.getQuantity()));
			if (!made)
			{
				long each = gear.priceOf(id);
				if (each == GearView.PRICE_PENDING)
				{
					pending = true;
				}
				else if (each > 0)
				{
					cost += each * line.getQuantity();
					priced = true;
				}
				else
				{
					unpriced = true;
				}
			}
		}
		gear.stackCountedRows(card, pictured);
		for (String words : pictured.getInWords())
		{
			JLabel line = kit.resultLine(words, DETAIL, 0);
			line.setFont(SMALL_FONT);
			stack(card, line);
		}
		if (ironman)
		{
			if (!allMade)
			{
				// A Grand Exchange total means nothing to an account that
				// cannot use it; what matters is that the list is theirs to fill.
				JLabel own = kit.resultLine("As an ironman you gather or make these yourself.",
					DETAIL, 0);
				own.setFont(SMALL_FONT);
				own.setBorder(new EmptyBorder(4, 0, 1, 0));
				stack(card, own);
				for (PathStep.Option.Needed line : needed)
				{
					if (line.getGather() != null)
					{
						JLabel how = kit.resultLine(line.getItem() + ": " + line.getGather() + ".",
							DETAIL, 0);
						how.setFont(SMALL_FONT);
						stack(card, how);
					}
				}
			}
		}
		else if (priced && !pending)
		{
			// Rounded, unlike the counts: a price moves by the hour, and the
			// digits of one would claim more than is known.
			JLabel total = kit.resultLine((unpriced ? "At least " : "About ")
				+ XpTable.formatXp(cost) + " gp at Grand Exchange prices", DETAIL, 0);
			total.setFont(SMALL_FONT);
			total.setBorder(new EmptyBorder(4, 0, 1, 0));
			stack(card, total);
		}
	}

	/**
	 * A count in full, with thousands separators - never abbreviated.
	 * <p>
	 * Everywhere else in the panel an xp figure is rounded to "12.3M", because
	 * nobody needs the digits of an xp total. A shopping list is the opposite:
	 * "23k superior dragon bones" is not a number you can take to the Grand
	 * Exchange, and rounding it is how the player ends up two bones short at
	 * level 98.
	 */
	static String exact(long quantity)
	{
		return String.format(java.util.Locale.ROOT, "%,d", quantity);
	}

	/** The best of each kind of patch at this level, in the order the kinds are written. */
	static List<TrainingMethod.Plant> plantNow(List<TrainingMethod.Plant> plants, int level)
	{
		Map<String, TrainingMethod.Plant> best = new LinkedHashMap<>();
		for (TrainingMethod.Plant plant : plants)
		{
			TrainingMethod.Plant other = best.get(plant.getKind());
			if (plant.getLevel() <= level && (other == null || plant.getLevel() > other.getLevel()))
			{
				best.put(plant.getKind(), plant);
			}
		}
		return new ArrayList<>(best.values());
	}

	/** The next thing each kind of patch opens up to after this level, soonest first. */
	static List<TrainingMethod.Plant> plantNext(List<TrainingMethod.Plant> plants, int level)
	{
		Map<String, TrainingMethod.Plant> next = new LinkedHashMap<>();
		for (TrainingMethod.Plant plant : plants)
		{
			TrainingMethod.Plant other = next.get(plant.getKind());
			if (plant.getLevel() > level && (other == null || plant.getLevel() < other.getLevel()))
			{
				next.put(plant.getKind(), plant);
			}
		}
		List<TrainingMethod.Plant> soonest = new ArrayList<>(next.values());
		soonest.sort(java.util.Comparator.comparingInt(TrainingMethod.Plant::getLevel));
		return soonest;
	}

	/**
	 * What to put in the ground on this run. The player's level decides it, and
	 * the panel knows the level, so it says "Yew sapling" and not "yew 60,
	 * magic 75, ...".
	 */
	private void renderPlants(JPanel card, List<TrainingMethod.Plant> plants, int level)
	{
		List<TrainingMethod.Plant> now = plantNow(plants, level);
		if (now.isEmpty())
		{
			return;
		}
		stack(card, kit.microLabel("Plant now, at level " + level, SUBTLE, 6, 0));
		for (TrainingMethod.Plant plant : now)
		{
			gear.stackItemWithNotes(card, plant.getItem(),
				plant.getPay() == null ? null : "Pay " + plant.getPay(), plant.getWhere());
		}
		List<TrainingMethod.Plant> next = plantNext(plants, level);
		if (!next.isEmpty())
		{
			List<String> names = new ArrayList<>();
			for (TrainingMethod.Plant plant : next.subList(0, Math.min(3, next.size())))
			{
				names.add(plant.getShortName().toLowerCase(Locale.ROOT) + " at " + plant.getLevel());
			}
			stack(card, quietLine("Next: " + String.join(", ", names) + "."));
		}
	}

	/** What comes after what is shown above it. */
	private JLabel quietLine(String text)
	{
		JLabel line = kit.resultLine(text, SUBTLE, 0);
		line.setFont(SMALL_FONT);
		line.setBorder(new EmptyBorder(4, 0, 1, 0));
		return line;
	}

	/** One labelled row of gear or supplies inside an option box. */
	private void renderKit(JPanel card, String label, List<String> items, boolean worn)
	{
		if (items.isEmpty())
		{
			return;
		}
		stack(card, kit.microLabel(label, SUBTLE, 6, 0));
		GearView.Pictured pictured;
		if (worn)
		{
			pictured = gear.stackGear(card, items);
		}
		else
		{
			pictured = gear.iconsFor(items);
			gear.stackIcons(card, pictured);
		}
		for (String remaining : pictured.getInWords())
		{
			JLabel line = kit.resultLine(remaining, DETAIL, 0);
			line.setFont(SMALL_FONT);
			stack(card, line);
		}
	}

	/** Records a choice for this step and redraws the plan around it. */
	private void choose(PathStep step, PathStep.Option option)
	{
		// Drop any sibling first, so a step never has two chosen options.
		for (PathStep.Option other : step.getAlternatives())
		{
			chosenOptions.remove(other.getTitle());
		}
		chosenOptions.add(option.getTitle());
		expandedSteps.remove(step.getTitle());
		// Picking a method re-forms the runs around it, so no run stays expanded
		// under a key that described the old arrangement.
		expandedSteps.removeIf(key -> key.startsWith("run:"));
		onChoice.run();
		redraw();
	}

	/** Opens or closes a step's full option list. */
	private JLabel toggleLink(PathStep step, String text, String suffix)
	{
		JLabel link = kit.resultLine(text + (suffix == null ? "" : " (" + suffix + ")"),
			ACCENT, 0);
		link.setFont(SMALL_FONT);
		kit.makeClickable(link, () ->
		{
			if (!expandedSteps.remove(step.getTitle()))
			{
				expandedSteps.add(step.getTitle());
			}
			redraw();
		});
		return link;
	}

	private String prefixFor(PathStep.Type type)
	{
		switch (type)
		{
			case TRAIN_SKILL:
				return "[Train] ";
			case ACQUIRE_ITEM:
				return "[Item] ";
			case KILL_BOSS:
				return "[Drop] ";
			case DO_ACTIVITY:
				return "[Do] ";
			case DO_QUEST:
				return "[Quest] ";
			case DO_DIARY:
				return "[Diary] ";
			default:
				return "";
		}
	}

	/**
	 * The uppercase line above a step: its number, plus the one fact worth
	 * putting there - what the step costs in xp, or what kind of thing it is.
	 */
	private String stepCaption(int number, PathStep step)
	{
		String caption = "Step " + number;
		if (step.getXpCost() > 0)
		{
			caption = caption + " \u00b7 " + XpTable.formatXp(step.getXpCost()) + " xp";
		}
		else
		{
			String kind = prefixFor(step.getType()).replace("[", "").replace("]", "").trim();
			caption = kind.isEmpty() ? caption : caption + " \u00b7 " + kind;
		}
		// Reached only while finished steps are being shown, since otherwise
		// they are not in the list to caption. Without it they read as work
		// still to do, which is the opposite of why they were unfolded.
		if (step.isRecommended())
		{
			// Nothing in the game insists on this one, and a step that looks
			// like the rest reads as one more thing in the way.
			caption = caption + " \u00b7 recommended";
		}
		return isFinished(step) ? caption + " \u00b7 done" : caption;
	}

	/** Drops the rendered plan and puts the goal pickers back in view. */
	void clearPath()
	{
		lastPath = null;
		optionBodiesShown.clear();
		pathResultContainer.removeAll();
		pathResultContainer.revalidate();
		pathResultContainer.repaint();
		SwingUtilities.invokeLater(() ->
			kit.scrollPane.getViewport().setViewPosition(new java.awt.Point(0, 0)));
	}

	/**
	 * @param finishedActivities the name of every quest, diary tier and other
	 *                           activity with a done state that the player has
	 *                           reached. A plan is not planned again while it is
	 *                           open, so without this a quest finished since
	 *                           stayed listed as still to do.
	 */
	void setProgress(Map<String, Integer> currentLevels, Set<String> finishedActivities)
	{
		int before = lastPath == null ? 0 : finishedCount(lastPath);
		Map<String, Integer> levelsBefore = levels;
		levels = currentLevels == null
			? java.util.Collections.emptyMap()
			: new java.util.HashMap<>(currentLevels);
		Set<String> doneBefore = doneActivities;
		doneActivities = finishedActivities == null
			? java.util.Collections.emptySet()
			: new java.util.HashSet<>(finishedActivities);
		if (lastPath != null && !lastPath.isAlreadyComplete()
			&& lastPath.getGoal().getType() == Goal.Type.ACTIVITY
			&& doneActivities.contains(lastPath.getGoal().getLabel())
			&& !doneBefore.contains(lastPath.getGoal().getLabel()))
		{
			// The goal itself was reached while its plan was open: a Combat
			// Achievement tier claimed, a quest handed in. The plan sat there
			// still telling the player to go and claim it. Made again, it
			// says "Already done."
			renderPath(pathResolver.apply(lastPath.getGoal()), false);
		}
		else if (lastPath != null && levelsBefore.isEmpty() && !levels.isEmpty())
		{
			// The plan was opened before the player's levels were known, so it
			// starts every skill at 1. None of its steps were ever theirs to
			// finish: it is made again outright, with nothing kept as done.
			renderPath(pathResolver.apply(lastPath.getGoal()), false);
		}
		else if (lastPath != null && !levelsBefore.isEmpty() && !levels.isEmpty()
			&& !levels.equals(levelsBefore))
		{
			// A level went up while the plan was open. Folding finished steps
			// away is not enough here: a step from 75 to 77 is not finished at
			// 76, but its xp, its hours and its shopping list are all wrong.
			// So the plan is made again from where the player now stands, with
			// the methods they picked kept, and without moving the view.
			renderPath(keepingFinished(lastPath, pathResolver.apply(lastPath.getGoal())), false);
		}
		else if (lastPath != null && finishedCount(lastPath) != before)
		{
			// Not scrolled to the top: this re-render was not asked for, and
			// yanking the view while the player is mid-read is worse than the
			// stale step it is fixing.
			renderPath(lastPath, false);
		}
	}

	/**
	 * Whether the player is already past this step.
	 * <p>
	 * Skill training is judged by level, and a quest or diary tier on the way
	 * by whether the game says it is complete. A purchase or a boss kill has
	 * nothing to compare, and guessing would hide a step that still needs doing
	 * - so those are never folded away. Nor is the goal itself: a plan whose
	 * destination vanished from it would read as a plan to nowhere.
	 */
	private boolean isFinished(PathStep step)
	{
		if ((step.getType() == PathStep.Type.DO_QUEST || step.getType() == PathStep.Type.DO_DIARY
			|| step.getType() == PathStep.Type.DO_ACTIVITY) && !step.isTarget())
		{
			return doneActivities.contains(step.getTitle());
		}
		if (step.getType() != PathStep.Type.TRAIN_SKILL || step.getSkill() == null
			|| step.getLevelTo() <= 0 || levels.isEmpty())
		{
			return false;
		}
		Integer at = levels.get(step.getSkill().toUpperCase(Locale.ROOT));
		return at != null && at >= step.getLevelTo();
	}

	/**
	 * The new plan with the old one's finished steps put back at the front.
	 * <p>
	 * A plan made again starts from where the player stands, so everything
	 * already behind them is simply absent from it - and the steps they
	 * finished while watching would vanish instead of folding away as done.
	 */
	private Path keepingFinished(Path old, Path fresh)
	{
		if (fresh == null || fresh.isAlreadyComplete())
		{
			return fresh;
		}
		List<PathStep> steps = new ArrayList<>();
		for (PathStep step : old.getSteps())
		{
			if (isFinished(step))
			{
				steps.add(step);
			}
		}
		if (steps.isEmpty())
		{
			return fresh;
		}
		steps.addAll(fresh.getSteps());
		return new Path(fresh.getGoal(), false, steps, fresh.getWarnings(),
			fresh.isRequirementsAlreadyMet());
	}

	private int finishedCount(Path path)
	{
		int done = 0;
		for (PathStep step : path.getSteps())
		{
			if (isFinished(step))
			{
				done++;
			}
		}
		return done;
	}
}
