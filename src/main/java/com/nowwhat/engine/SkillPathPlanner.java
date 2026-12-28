package com.nowwhat.engine;

import com.nowwhat.model.PathStep;
import com.nowwhat.model.PlayerState;
import com.nowwhat.model.Requirement;
import com.nowwhat.model.TrainingMethod;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

/**
 * Given a skill's bundled TrainingMethods and a [fromLevel, toLevel) range,
 * produces an ordered list of TRAIN_SKILL steps.
 * <p>
 * Two design choices worth calling out:
 * <p>
 * <b>Multiple alternatives within one intensity.</b> A segment is never
 * collapsed to a single "best" method - Mining 45+ with normal methods
 * genuinely has several different valid options (Motherlode Mine, Blast
 * Mine, gem rocks, calcified rocks) at different xp/hr with different
 * trade-offs, and the planner has no basis to pick a winner among them. All
 * of them are surfaced as {@link PathStep.Option}s, sorted by xp/hr as a
 * hint but never pruned to one.
 * <p>
 * <b>Exclusive intensity selection, not additive.</b> `preferTickManipulation`
 * picks ONE intensity band per segment rather than showing both together -
 * mixing a tick-manip option into a list of normal ones is clutter for
 * someone who already said they don't want it, and vice versa. The only
 * fallback is one-directional: asking for tick-manipulation falls back to
 * normal methods where none is recorded (since intensity is a preference,
 * not a hard requirement), but asking for normal never falls back to
 * tick-manipulation - that would defeat the entire point of choosing it.
 */
public class SkillPathPlanner
{
	/**
	 * Whether the player has asked not to be sent into the Wilderness. The
	 * setting already hid Wilderness fights from the suggestions; a skill plan
	 * never heard about it, so with it switched off 99 Thieving still opened on
	 * Rogues' Castle.
	 */
	private java.util.function.BooleanSupplier avoidWilderness = () -> false;

	public void setAvoidWilderness(java.util.function.BooleanSupplier avoidWilderness)
	{
		this.avoidWilderness = avoidWilderness;
	}

	public List<PathStep> plan(String skill, int fromLevel, int toLevel, List<TrainingMethod> methods,
		boolean preferTickManipulation, List<String> warningsOut)
	{
		return plan(skill, fromLevel, toLevel, methods, preferTickManipulation, warningsOut, 0);
	}

	/**
	 * @param currentXp the player's experience in the skill, or 0 when it is
	 *                  not known. A plan from "level 82" used to count from the
	 *                  first xp of 82, so a player most of the way to 83 was
	 *                  told to buy a level's worth of bones they did not need.
	 *                  It only counts when it falls inside {@code fromLevel},
	 *                  so a plan that starts somewhere other than where the
	 *                  player stands is unaffected.
	 */
	public List<PathStep> plan(String skill, int fromLevel, int toLevel, List<TrainingMethod> methods,
		boolean preferTickManipulation, List<String> warningsOut, long currentXp)
	{
		return plan(skill, fromLevel, toLevel, methods, preferTickManipulation, warningsOut, currentXp, null);
	}

	/**
	 * @param state the player, or null when nothing is known about them. With
	 *              it, a method they cannot use yet - one behind a quest they
	 *              have not done - gives way to one they can, and says what it
	 *              is waiting for; and a free player is given free methods.
	 */
	public List<PathStep> plan(String skill, int fromLevel, int toLevel, List<TrainingMethod> methods,
		boolean preferTickManipulation, List<String> warningsOut, long currentXp, PlayerState state)
	{
		boolean membersOnlyStretch = false;
		long alreadyGained = 0;
		if (currentXp > XpTable.xpForLevel(fromLevel) && currentXp < XpTable.xpForLevel(fromLevel + 1))
		{
			alreadyGained = currentXp - XpTable.xpForLevel(fromLevel);
		}
		List<PathStep> steps = new ArrayList<>();
		if (fromLevel >= toLevel)
		{
			return steps;
		}

		if (methods.isEmpty())
		{
			warningsOut.add("No training method data for " + skill + " \u2014 check the wiki's training guide manually.");
			return steps;
		}

		// Breakpoints come from ALL methods regardless of intensity, so segment
		// boundaries are identical whichever preference is chosen - only which
		// methods populate each segment's options differs.
		TreeSet<Integer> breakpoints = new TreeSet<>();
		breakpoints.add(fromLevel);
		breakpoints.add(toLevel);
		for (TrainingMethod method : methods)
		{
			if (method.getMinLevel() > fromLevel && method.getMinLevel() < toLevel)
			{
				breakpoints.add(method.getMinLevel());
			}
			if (method.getMaxLevel() > fromLevel && method.getMaxLevel() < toLevel)
			{
				breakpoints.add(method.getMaxLevel());
			}
		}

		Integer[] points = breakpoints.toArray(new Integer[0]);

		// Two passes. The first resolves each raw segment to the methods that
		// survive the intensity preference; the second merges neighbours that
		// resolved to the *same* methods before emitting steps.
		//
		// The merge matters because breakpoints come from every method regardless
		// of intensity (so the boundaries don't shift when the preference does).
		// A method bracketed finely by level - 1.5-tick teaks, which run from 93k
		// at 35 to 222k at 90 - therefore splits the *normal* plan at 41, 50, 61,
		// 71, 80 and 90 too, where nothing about the normal options changes. That
		// produced consecutive steps reading "Teak trees" and then "Teak trees".
		List<Segment> segments = new ArrayList<>();
		for (int i = 0; i < points.length - 1; i++)
		{
			int segmentStart = points[i];
			int segmentEnd = points[i + 1];
			if (segmentStart >= segmentEnd)
			{
				continue;
			}

			List<TrainingMethod> tickCovering = new ArrayList<>();
			List<TrainingMethod> normalCovering = new ArrayList<>();
			for (TrainingMethod method : methods)
			{
				if (method.getMinLevel() <= segmentStart && method.getMaxLevel() >= segmentEnd)
				{
					(method.isTickManipulation() ? tickCovering : normalCovering).add(method);
				}
			}

			List<TrainingMethod> chosen;
			boolean fellBack = false;
			if (preferTickManipulation)
			{
				if (!tickCovering.isEmpty())
				{
					chosen = tickCovering;
				}
				else
				{
					chosen = normalCovering;
					fellBack = !normalCovering.isEmpty();
				}
			}
			else
			{
				// Normal preferred: never falls back to tick-manipulation, even
				// if that's the only thing covering this segment.
				chosen = normalCovering;
			}

			if (state == null || !state.isFreeToPlay())
			{
				// A member is not shown the rows that exist only for free accounts.
				// Unless they could use none of the others. Ranged below 45 was a
				// cannon behind Dwarf Cannon or a crab behind Children of the
				// Sun, and a new member can shoot at a chicken like anyone else.
				List<TrainingMethod> members = new ArrayList<>(chosen);
				members.removeIf(TrainingMethod::isFreeOnly);
				boolean usable = false;
				for (TrainingMethod method : members)
				{
					usable |= waitingFor(method, state) == null;
				}
				if (usable || members.size() == chosen.size())
				{
					chosen = members;
				}
			}

			if (chosen.isEmpty())
			{
				String note = "No training method covers " + skill + " level " + segmentStart + "\u2013" + segmentEnd
					+ " \u2014 gap in the bundled data.";
				if (!preferTickManipulation && !tickCovering.isEmpty())
				{
					note += " (a tick-manipulation method exists here but is excluded by your preference)";
				}
				warningsOut.add(note);
				continue;
			}

			chosen = new ArrayList<>(chosen);
			if (avoidWilderness.getAsBoolean())
			{
				// Dropped outright, unless that would leave the range with no
				// method at all: a gap is worse than a warning label.
				List<TrainingMethod> safe = new ArrayList<>(chosen);
				safe.removeIf(TrainingMethod::isPvpRisk);
				if (!safe.isEmpty())
				{
					chosen = safe;
				}
			}
			if (state != null && state.isFreeToPlay())
			{
				// The same rule as the Wilderness one above: members' methods go,
				// unless they are all there is, and then the plan says so once.
				List<TrainingMethod> free = new ArrayList<>(chosen);
				free.removeIf(method -> !method.isFreeToPlay());
				if (!free.isEmpty())
				{
					chosen = free;
				}
				else
				{
					membersOnlyStretch = true;
				}
			}
			// xp/hr order, rate-less methods last. A quest route ranking
			// first would make it the headline for its whole range, which turns
			// "here is a shortcut" into "go and quest" - the panel keeps such an
			// option visible instead of promoting it (see renderStep).
			//
			// Wilderness methods go behind everything else whatever their rate.
			// The first method is the one a plan is read as recommending, and
			// "the fastest" is not a good enough reason to recommend somewhere
			// the player can be killed for what they carry: the Wilderness
			// Agility Course headed every plan through the 50s. They stay one
			// click away, with their rate and their warning.
			//
			// Last, between methods that tie on rate, one meant to be done
			// alongside the others gives way (see TrainingMethod.isAlongside).
			//
			// First of all, a method the player cannot use yet goes behind every
			// one they can. Agility through the 50s opened on the Hallowed
			// Sepulchre for an account that had never been to Morytania.
			chosen.sort(Comparator.comparing((TrainingMethod method) -> waitingFor(method, state) != null)
				.thenComparing(TrainingMethod::isPvpRisk)
				.thenComparing(Comparator.comparingInt(this::rate).reversed())
				.thenComparing(TrainingMethod::isAlongside));

			Segment previous = segments.isEmpty() ? null : segments.get(segments.size() - 1);
			if (previous != null && previous.end == segmentStart
				&& previous.fellBack == fellBack && previous.methods.equals(chosen))
			{
				previous.end = segmentEnd;
			}
			else
			{
				segments.add(new Segment(segmentStart, segmentEnd, chosen, fellBack));
			}

			if (segments.size() > 200)
			{
				warningsOut.add("Aborted planning " + skill + " after 200 segments \u2014 check methods.json for overlapping/malformed ranges.");
				break;
			}
		}

		for (Segment segment : segments)
		{
			if (segment.fellBack)
			{
				warningsOut.add("No tick-manipulation method recorded for " + skill + " "
					+ segment.start + "\u2013" + segment.end + " \u2014 showing normal methods instead.");
			}

			long segmentXp = XpTable.xpBetween(segment.start, segment.end);
			if (segment.start == fromLevel)
			{
				// Less than a level's worth, so it can never empty the segment.
				segmentXp -= alreadyGained;
			}

			List<PathStep.Option> options = new ArrayList<>();
			KitPicker picker = new KitPicker(state, skill, segment.start);
			for (TrainingMethod method : segment.methods)
			{
				// Compact rather than fully separated: at sidebar width a label
				// like "137,000" gets wrapped after the comma, splitting the
				// number across two lines.
				// The name alone. Rate, time, intensity and Wilderness exposure all
				// travel beside it as data now, so the panel can lay them out rather
				// than hand the player one long wrapped sentence to read back.
				options.add(new PathStep.Option(
					method.getName(),
					notes(method, state),
					timeEstimate(method, segmentXp),
					method.getWikiUrl(),
					method.getQuests(),
					method.isPvpRisk(),
					method.isTickManipulation(),
					method.getXpPerHour(),
					method.getKitSlots().isEmpty() ? method.getGear() : picker.wear(method.getKitSlots()),
					method.getSupplies()
				).withAttention(method.getAttention())
					.withNeeded(shoppingList(method, segmentXp))
					.waitingOn(unmet(method, state))
					.planting(method.getPlants())
					.upgradingTo(picker.upgrades(method.getKitSlots())));
			}

			// No "(choose one)" here: whether a choice is still open depends on
			// what the player has already picked, and only the panel knows that.
			// Baked into the title, a collapsed step went on saying "choose one"
			// after they had chosen.
			String title = capitalize(skill) + " " + segment.start + " \u2192 " + segment.end ;
			steps.add(new PathStep(PathStep.Type.TRAIN_SKILL, title, options)
				.withXpCost(segmentXp)
				.withLevels(skill, segment.start, segment.end));
		}

		if (membersOnlyStretch)
		{
			warningsOut.add("Part of " + capitalize(skill) + " has no free-to-play method recorded, "
				+ "so members' methods are shown there.");
		}
		return steps;
	}

	/**
	 * What a method is waiting for before this player can use it, as words
	 * ("Sins of the Father"), or null when they can use it now or nothing is
	 * known about them.
	 */
	static List<Requirement> unmet(TrainingMethod method, PlayerState state)
	{
		List<Requirement> unmet = new ArrayList<>();
		if (state != null)
		{
			for (Requirement req : method.getRequirements())
			{
				if (!RequirementEvaluator.isMet(req, state))
				{
					unmet.add(req);
				}
			}
		}
		return unmet;
	}

	static String waitingFor(TrainingMethod method, PlayerState state)
	{
		if (state == null)
		{
			return null;
		}
		List<String> missing = new ArrayList<>();
		for (Requirement req : method.getRequirements())
		{
			if (RequirementEvaluator.isMet(req, state))
			{
				continue;
			}
			switch (req.getType())
			{
				case SKILL_LEVEL:
					missing.add(req.getThreshold() + " " + req.getValue().charAt(0)
						+ req.getValue().substring(1).toLowerCase(java.util.Locale.ROOT));
					break;
				case QUEST_STARTED:
					missing.add(req.getValue() + " started");
					break;
				case TOTAL_LEVEL:
					missing.add("a total level of " + req.getThreshold());
					break;
				default:
					missing.add(req.getValue());
			}
		}
		if (missing.isEmpty())
		{
			return null;
		}
		return missing.size() == 1 ? missing.get(0)
			: String.join(", ", missing.subList(0, missing.size() - 1)) + " and " + missing.get(missing.size() - 1);
	}

	/** The method's note, opened with what it is waiting for when the player cannot use it yet. */
	private static String notes(TrainingMethod method, PlayerState state)
	{
		String waiting = waitingFor(method, state);
		String lead = waiting == null ? null : "Needs " + waiting + " first.";
		if (state != null && state.isFreeToPlay() && !method.isFreeToPlay())
		{
			lead = lead == null ? "Members only." : "Members only. " + lead;
		}
		if (lead == null)
		{
			return method.getNotes();
		}
		return method.getNotes() == null || method.getNotes().isEmpty() ? lead : lead + " " + method.getNotes();
	}

	/** A level range that resolved to one particular set of methods. */
	private static final class Segment
	{
		private final int start;
		private int end;
		private final List<TrainingMethod> methods;
		private final boolean fellBack;

		private Segment(int start, int end, List<TrainingMethod> methods, boolean fellBack)
		{
			this.start = start;
			this.end = end;
			this.methods = methods;
			this.fellBack = fellBack;
		}
	}

	/**
	 * The wall-clock estimate for this method over this segment, as its own
	 * short line. How long a segment takes is what a player actually compares
	 * methods on, and it cannot be read off an xp/hr figure without doing the
	 * arithmetic - but buried at the end of a three-clause note it may as well
	 * not be there.
	 *
	 * @return null for a method with no hourly rate, such as a quest route.
	 */
	private String timeEstimate(TrainingMethod method, long segmentXp)
	{
		Integer xpPerHour = method.getXpPerHour();
		if (xpPerHour == null || xpPerHour <= 0 || segmentXp <= 0)
		{
			return null;
		}
		return "~" + XpTable.formatHours(segmentXp / (double) xpPerHour)
			+ " \u00b7 " + XpTable.formatXp(xpPerHour) + " xp/hr";
	}

	/**
	 * What this method's materials come to over this many xp.
	 * <p>
	 * Rounded up, per item, because a shopping list that is one bone short is
	 * not a shopping list. The count is deliberately exact arithmetic on the xp
	 * rather than an estimate: a player buying 44,048 dragon bones wants the
	 * number the xp implies, and if the figure behind it is approximate - as a
	 * 50% bone-save chance is - that belongs in the method's note, where the
	 * reason can be given.
	 *
	 * @return empty when the method records no countable actions
	 */
	private List<PathStep.Option.Needed> shoppingList(TrainingMethod method, long segmentXp)
	{
		if (!method.hasShoppingList() || segmentXp <= 0)
		{
			return java.util.Collections.emptyList();
		}
		// Rounded up to whole actions BEFORE the per-action quantity is applied.
		// A redwood shield takes two logs, and 8.3 actions' worth of xp needs 9
		// shields and therefore 18 logs - not the 17 that comes out of rounding
		// 16.6 at the end. Half a shield is not a shield.
		long actions = (long) Math.ceil(segmentXp / method.getXpPerAction());
		List<PathStep.Option.Needed> needed = new ArrayList<>();
		for (TrainingMethod.Consumed consumed : method.getConsumes())
		{
			long quantity = (long) Math.ceil(actions * consumed.getEach());
			if (quantity > 0)
			{
				needed.add(new PathStep.Option.Needed(consumed.getItem(), quantity, consumed.getGather()));
			}
		}
		return needed;
	}

	private int rate(TrainingMethod method)
	{
		return method.getXpPerHour() != null ? method.getXpPerHour() : -1;
	}

	private String capitalize(String s)
	{
		if (s.isEmpty())
		{
			return s;
		}
		return s.substring(0, 1).toUpperCase() + s.substring(1).toLowerCase();
	}
}
