package com.nowwhat;

import static com.nowwhat.PanelStyle.*;

import com.nowwhat.data.SlayerTasks;
import com.nowwhat.engine.XpTable;
import com.nowwhat.model.Activity;
import com.nowwhat.model.Goal;
import com.nowwhat.model.Path;
import com.nowwhat.model.PathStep;
import com.nowwhat.model.TrainingMethod;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;

/**
 * The opening screen: one thing to do next, and the few others worth knowing.
 * <p>
 * It used to be a menu - plan a path, surprise me, almost there - which asks a
 * player who does not know what to do to choose how they would like to be told.
 * It answers now. The next step of the plan they have open comes first; with
 * no plan, something they can already do; the menu moved to {@link NavBar}.
 * <p>
 * A player who has made a plan their active path has answered the question, so
 * for them the screen is one small box that counts down what is left.
 */
class HomeView
{
	/** What the screen's buttons do, all of which belong to the panel. */
	interface Actions
	{
		void open(Goal goal);

		void open(Activity activity);

		void forget();

		/** Takes the active path off the screen. */
		void stop();

		void surprise();

		void browse();
	}

	private final JPanel column = new JPanel()
	{
		@Override
		public Dimension getMaximumSize()
		{
			return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
		}
	};
	private final PanelKit kit;
	private final PlanView plan;
	private final Function<Goal, Path> pathResolver;
	private final Actions actions;
	private final Map<String, Activity> activitiesById;
	/** Called after a redraw, which can change the page's height. */
	private final Runnable resized;

	private Goal goal;
	private Goal active;
	/** True once the active path has counted down a Slayer task, so its end can be said. */
	private boolean countedTask;
	private String slayerTask;
	private int slayerRemaining;
	private int slayerAssigned;
	private boolean slayerOpen;
	private Map<String, Integer> levels = Collections.emptyMap();
	private List<Activity> availableNow = Collections.emptyList();
	private List<Activity> almost = Collections.emptyList();
	private Map<String, String> missing = Collections.emptyMap();
	/** Held on to between refreshes: a card that changes by itself cannot be read. */
	private Activity suggested;
	private final java.util.Random random = new java.util.Random();
	/** What was last drawn, so a refresh that changes nothing leaves the screen alone. */
	private String drawn;

	HomeView(PanelKit kit, PlanView plan, Function<Goal, Path> pathResolver,
		Map<String, Activity> activitiesById, Actions actions, Runnable resized)
	{
		this.kit = kit;
		this.plan = plan;
		this.pathResolver = pathResolver;
		this.activitiesById = activitiesById;
		this.actions = actions;
		this.resized = resized;
		column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));
		column.setBackground(BACKGROUND);
		column.setAlignmentX(Component.LEFT_ALIGNMENT);
	}

	JPanel container()
	{
		return column;
	}

	void setGoal(Goal goal)
	{
		this.goal = goal;
		render();
	}

	/** The path to show as the small box, or null for the usual screen. */
	void setActive(Goal active)
	{
		this.active = active;
		countedTask = false;
		render();
	}

	void setSlayerTask(String task, int remaining, int assigned)
	{
		slayerTask = task;
		slayerRemaining = remaining;
		slayerAssigned = assigned;
		render();
	}

	void setLevels(Map<String, Integer> levels)
	{
		this.levels = levels;
	}

	void setSuggestions(List<Activity> availableNow, List<Activity> almost, Map<String, String> missing)
	{
		this.availableNow = availableNow;
		this.almost = almost;
		this.missing = missing;
		render();
	}

	void render()
	{
		Path activePath = active == null ? null : resolve(active);
		if (activePath != null && !activePath.isAlreadyComplete())
		{
			renderActive(activePath);
			return;
		}
		AnswerCard card = card(activePath);
		List<Activity> fights = slayerFights();
		Activity near = almost.isEmpty() ? null : almost.get(0);
		String signature = (activePath != null) + card.signature() + "#" + slayerTask + slayerRemaining + slayerOpen
			+ "#" + (near == null ? "" : near.getId() + missing.get(near.getId()))
			+ "#" + kit.wrapWidth(0);
		if (signature.equals(drawn))
		{
			return;
		}
		drawn = signature;

		column.removeAll();
		addHeading("Do this next");
		card.otherText = "Something else";
		card.other = actions::surprise;
		column.add(card.draw(kit.wrapWidth(0)));

		boolean task = slayerTask != null && slayerRemaining > 0;
		if (task || near != null)
		{
			addAlsoWaiting();
		}
		if (task)
		{
			addSlayerTask(fights);
		}
		if (near != null)
		{
			String why = missing.get(near.getId());
			PanelShapes.below(column, task ? 6 : 0, PanelShapes.row(PanelIcons.of(near.getCategory(), 22), near.getName(),
				why == null ? "Almost there" : why.split(", which ")[0], PanelIcons.glyph(PanelIcons.Glyph.CHEVRON, 12),
				rowText(), () -> actions.open(near)));
		}
		column.revalidate();
		column.repaint();
		resized.run();
	}

	private void addHeading(String words)
	{
		JLabel heading = PanelShapes.text(words, HEADER_FONT, PRIMARY, kit.wrapWidth(0));
		heading.setBorder(new EmptyBorder(14, 0, 10, 0));
		column.add(heading);
	}

	private void addAlsoWaiting()
	{
		JLabel also = PanelShapes.text("Also waiting", BODY_BOLD, SUBTLE, kit.wrapWidth(0));
		also.setBorder(new EmptyBorder(14, 0, 7, 0));
		column.add(also);
	}

	private void addSlayerTask(List<Activity> fights)
	{
		column.add(slayerRow(fights));
		if (slayerOpen)
		{
			PanelShapes.below(column, 4, slayerFightList(fights));
		}
	}

	/**
	 * The active path as one small box that opens the whole plan. The only other
	 * thing beside it is a Slayer task it is not already counting down.
	 */
	private void renderActive(Path path)
	{
		List<Activity> fights = slayerFights();
		boolean task = slayerTask != null && slayerRemaining > 0;
		boolean counting = fights.stream().anyMatch(fight -> fight.getId().equals(active.getActivityId()));
		if (task)
		{
			countedTask = counting;
		}

		String title = active.getLabel();
		List<String> details = new ArrayList<>();
		Double done = null;
		PlanView.Upcoming next = path.isRequirementsAlreadyMet() ? null : plan.upcoming(path);
		if (counting)
		{
			title = slayerRemaining + " " + slayerTask;
			details.add(active.getLabel().equalsIgnoreCase(slayerTask) ? "Your Slayer task"
				: "Slayer task, " + active.getLabel());
			if (slayerAssigned >= slayerRemaining)
			{
				done = 1 - slayerRemaining / (double) slayerAssigned;
			}
		}
		else if (countedTask)
		{
			details.add("Slayer task finished");
			done = 1.0;
		}
		else if (next == null)
		{
			details.add("Ready to go");
		}
		else
		{
			String toMake = countInWords(next);
			if (toMake == null)
			{
				details.add(nextInWords(next));
			}
			else
			{
				details.add(next.option.getTitle());
				details.add(toMake);
			}
			long left = active.getType() == Goal.Type.SKILL_LEVEL ? xpLeft(path) : 0;
			if (left > 0)
			{
				details.add(PlanView.exact(left) + " xp to go");
				done = 1 - left / (double) XpTable.xpForLevel(active.getTargetLevel());
			}
			else
			{
				details.add(next.total + (next.total == 1 ? " step" : " steps") + " to go");
			}
		}

		String signature = "active#" + active.encode() + title + details + done + "#" + (counting ? ""
			: slayerTask + slayerRemaining + slayerOpen) + "#" + kit.wrapWidth(0);
		if (signature.equals(drawn))
		{
			return;
		}
		drawn = signature;

		final Goal wanted = active;
		column.removeAll();
		addHeading("Your active path");
		column.add(PanelShapes.row(counting ? PanelIcons.skill("SLAYER") : PanelIcons.of(active, activitiesById),
			title, details, done, PanelIcons.glyph(PanelIcons.Glyph.CHEVRON, 12), rowText(),
			() -> actions.open(wanted)));
		if (task && !counting)
		{
			addAlsoWaiting();
			addSlayerTask(fights);
		}
		column.revalidate();
		column.repaint();
		resized.run();
	}

	/** "Antifire potions to level 92", or the name of a step that is not training. */
	private String nextInWords(PlanView.Upcoming next)
	{
		PathStep step = next.first;
		if (step.getType() != PathStep.Type.TRAIN_SKILL || !step.hasLevels() || next.option == null)
		{
			return step.getTitle();
		}
		return next.option.getTitle() + " to " + levelInWords(next);
	}

	/** "level 92" in the active path's own skill, "92 Herblore" in any other. */
	private String levelInWords(PlanView.Upcoming next)
	{
		String skill = next.first.getSkill();
		return skill.equalsIgnoreCase(active.getSkillName()) ? "level " + next.last.getLevelTo()
			: next.last.getLevelTo() + " " + GoalView.titleCase(skill);
	}

	/**
	 * "1,850 potions to lvl 92" or "Oak plank: 412 to lvl 80", from the
	 * plan's own shopping list. Null for a method that uses nothing countable.
	 * The level is said because the xp under it runs to the end of the path.
	 */
	private String countInWords(PlanView.Upcoming next)
	{
		PathStep step = next.first;
		if (step.getType() != PathStep.Type.TRAIN_SKILL || !step.hasLevels() || next.option == null
			|| next.option.getNeeded().isEmpty())
		{
			return null;
		}
		PathStep.Option.Needed first = next.option.getNeeded().get(0);
		long count = first.getQuantity();
		String what = PlanView.exact(count);
		if ("HERBLORE".equalsIgnoreCase(step.getSkill()))
		{
			// A potion takes one unfinished potion, so the first ingredient counts the potions.
			what += count == 1 ? " potion" : " potions";
		}
		else if (!next.option.getTitle().toLowerCase(java.util.Locale.ROOT)
			.contains(first.getItem().toLowerCase(java.util.Locale.ROOT)))
		{
			// The line above already names the bones in "Gilded altar with dragon bones".
			what = first.getItem() + ": " + what;
		}
		// Short, so that five digits and the level stay on one line.
		return what + " to " + levelInWords(next).replace("level ", "lvl ");
	}

	/** The xp still to earn in the active path's own skill, counted from the player's real xp. */
	private long xpLeft(Path path)
	{
		long left = 0;
		for (PathStep step : path.getSteps())
		{
			if (step.getType() == PathStep.Type.TRAIN_SKILL
				&& active.getSkillName().equalsIgnoreCase(step.getSkill()))
			{
				left += step.getXpCost();
			}
		}
		return left;
	}

	/** Row padding, tile, arrow and the gaps between them come off the width. */
	private int rowText()
	{
		return kit.wrapWidth(0) - 78;
	}

	private int cardText()
	{
		return kit.wrapWidth(0) - 2 * CARD_PAD;
	}

	/** @param finished the active path once it is complete, which is said before anything else */
	private AnswerCard card(Path finished)
	{
		if (finished != null)
		{
			AnswerCard card = goalCard(active, finished);
			card.forget = actions::stop;
			card.main = () ->
			{
				actions.stop();
				actions.browse();
			};
			return card;
		}
		Path path = goal == null ? null : resolve(goal);
		return path != null ? goalCard(goal, path) : suggestionCard();
	}

	/** The plan to a goal, or null when it cannot be planned. */
	private Path resolve(Goal goal)
	{
		try
		{
			return pathResolver.apply(goal);
		}
		catch (RuntimeException e)
		{
			return null;
		}
	}

	/** The next step of a plan: the one the player last had open, or their active path once done. */
	private AnswerCard goalCard(Goal goal, Path path)
	{
		final Goal wanted = goal;
		AnswerCard card = new AnswerCard();
		card.forget = actions::forget;
		card.icon = PanelIcons.of(goal, activitiesById);
		card.title = goal.getLabel();
		card.mainText = "Show the plan";
		card.main = () -> actions.open(wanted);

		PlanView.Upcoming next = plan.upcoming(path);
		if (path.isAlreadyComplete())
		{
			card.kicker = "Done";
			card.text = "Time for a new goal?";
			card.mainText = "Pick a goal";
			card.main = actions::browse;
			return card;
		}
		if (path.isRequirementsAlreadyMet() || next == null)
		{
			card.kicker = "Nothing in the way";
			Activity activity = activitiesById.get(goal.getActivityId());
			card.text = activity == null ? "You can go now." : brief(activity);
			card.mainText = "Show me how";
			return card;
		}

		card.over = goal.getLabel();
		card.kicker = "Step " + next.number + " of " + next.total;
		PathStep step = next.first;
		if (step.getType() == PathStep.Type.TRAIN_SKILL && step.hasLevels() && next.option != null)
		{
			card.icon = PanelIcons.skill(step.getSkill());
			card.title = next.option.getTitle();
			card.tags.add("Level " + step.getLevelFrom() + " \u2192 " + next.last.getLevelTo());
			if (next.option.getMeta() != null)
			{
				for (String fact : next.option.getMeta().split(" \u00b7 "))
				{
					card.tags.add(fact);
				}
			}
			if (next.option.getAttention() == TrainingMethod.Attention.AFK)
			{
				card.tags.add("Nearly AFK");
			}
			else if (next.option.getAttention() == TrainingMethod.Attention.DEMANDING)
			{
				card.tags.add("Constant input");
			}
			card.warning = next.option.isPvpRisk() ? "Wilderness, PvP risk" : null;
			card.text = next.option.getDetail();
		}
		else
		{
			card.title = step.getTitle();
			if (step.getType() == PathStep.Type.DO_QUEST || step.getType() == PathStep.Type.DO_DIARY)
			{
				card.icon = PanelIcons.of(step.getType() == PathStep.Type.DO_QUEST
					? Activity.Category.QUEST : Activity.Category.DIARY, 22);
				if (next.count > 1)
				{
					card.tags.add("First of " + next.count
						+ (step.getType() == PathStep.Type.DO_QUEST ? " quests" : " diaries"));
				}
			}
			card.text = step.getNeededFor() == null ? null : "For " + step.getNeededFor() + ".";
		}
		if (goal.getType() == Goal.Type.SKILL_LEVEL && step.getSkill() != null)
		{
			long target = XpTable.xpForLevel(goal.getTargetLevel());
			Integer level = levels.get(goal.getSkillName().toUpperCase(Locale.ROOT));
			if (level != null && target > 0)
			{
				card.progress = XpTable.xpForLevel(level) / (double) target;
			}
		}
		return card;
	}

	/** Something the player can do now, for whoever has no plan to go on with. */
	private AnswerCard suggestionCard()
	{
		AnswerCard card = new AnswerCard();
		if (availableNow.isEmpty())
		{
			card.icon = PanelIcons.glyph(PanelIcons.Glyph.GOAL, 22);
			card.kicker = "Welcome";
			card.title = levels.isEmpty() ? "Log in to get started" : "Pick something to aim for";
			card.text = levels.isEmpty()
				? "Suggestions come from your own levels, quests and gear. You can already plan a goal."
				: "A boss, a quest, a level or an item, and everything it takes to get there.";
			card.mainText = "Pick a goal";
			card.main = actions::browse;
			return card;
		}
		if (suggested == null || !availableNow.contains(suggested))
		{
			suggested = NowWhatPanel.pick(availableNow, random);
		}
		final Activity activity = suggested;
		card.icon = PanelIcons.of(activity.getCategory(), 22);
		card.kicker = "You can do this now";
		card.title = activity.getName();
		card.text = brief(activity);
		card.mainText = "Show me how";
		card.main = () -> actions.open(activity);
		return card;
	}

	/** The first sentence of what an activity is, which says enough to decide on. */
	static String brief(Activity activity)
	{
		String told = activity.getHowTo();
		if (told == null || told.trim().isEmpty())
		{
			told = activity.getDescription();
		}
		if (told == null)
		{
			return null;
		}
		String line = told.trim().split("\n")[0].trim();
		int end = line.indexOf(". ");
		return end < 0 ? line : line.substring(0, end + 1);
	}

	/** The plugin's own fights that count towards the assigned task. */
	private List<Activity> slayerFights()
	{
		if (slayerTask == null || slayerRemaining <= 0)
		{
			return Collections.emptyList();
		}
		Map<String, String> idsByName = new HashMap<>();
		for (Activity activity : activitiesById.values())
		{
			if (activity.getCategory() == Activity.Category.PVM)
			{
				idsByName.put(activity.getName().toLowerCase(Locale.ROOT), activity.getId());
			}
		}
		List<Activity> fights = new ArrayList<>();
		for (String id : SlayerTasks.activitiesFor(slayerTask, idsByName))
		{
			Activity fight = activitiesById.get(id);
			if (fight != null)
			{
				fights.add(fight);
			}
		}
		return fights;
	}

	/**
	 * The Slayer task. The game has already answered "what now?" for anyone
	 * holding one; what it does not say is that the task can be spent on a
	 * boss, which is what the row opens to show.
	 */
	private Component slayerRow(List<Activity> fights)
	{
		return PanelShapes.row(PanelIcons.skill("SLAYER"), slayerRemaining + " " + slayerTask,
			fights.size() > 1 ? "Slayer task, " + fights.size() + " ways" : "Your Slayer task",
			PanelIcons.glyph(slayerOpen ? PanelIcons.Glyph.CHEVRON_DOWN : PanelIcons.Glyph.CHEVRON, 12),
			rowText(), () ->
			{
				slayerOpen = !slayerOpen;
				render();
			});
	}

	private JPanel slayerFightList(List<Activity> fights)
	{
		JPanel box = PanelShapes.card();
		int outer = kit.cardInset;
		kit.cardInset = 2 * CARD_PAD;
		try
		{
			if (!fights.isEmpty())
			{
				box.add(PanelShapes.text("These count, with what to bring:", SMALL_FONT, SUBTLE,
					cardText()));
			}
			boolean own = false;
			for (final Activity fight : fights)
			{
				own |= fight.getName().equalsIgnoreCase(slayerTask);
				JLabel link = kit.resultLine(fight.getName() + " \u2192", ACCENT, 0);
				kit.makeClickable(link, () -> actions.open(fight));
				PanelShapes.below(box, 4, link);
			}
			if (!own)
			{
				final String url = SlayerTasks.wikiUrl(slayerTask);
				JLabel wiki = kit.actionLink("Where to find them \u2197", () -> PanelKit.openUrl(url));
				wiki.setToolTipText(url);
				PanelShapes.below(box, fights.isEmpty() ? 0 : 6, wiki);
			}
		}
		finally
		{
			kit.cardInset = outer;
		}
		return box;
	}
}
