package com.nowwhat.engine;

import com.nowwhat.model.KitSlot;
import com.nowwhat.model.PlayerState;
import com.nowwhat.model.Requirement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Chooses what to wear for a combat method: in every slot, the best piece this
 * player can use at the level the step starts from.
 * <p>
 * A fixed list would be wrong for nearly everyone. "Dragon scimitar" is no help
 * at 45 Attack, and neither is a rune one at 70.
 */
final class KitPicker
{
	private static final int MOST_UPGRADES = 3;

	private final PlayerState state;
	private final String skill;
	private final int level;

	/**
	 * @param state null when nothing is known about the player, who is then
	 *              taken to have the skill's level and nothing else
	 * @param level the level the step starts from, which for a later step of a
	 *              plan is above the one the player has now
	 */
	KitPicker(PlayerState state, String skill, int level)
	{
		this.state = state == null ? new PlayerState() : state;
		this.skill = skill.toUpperCase(Locale.ROOT);
		this.level = level;
	}

	/** The items to put on, weapon first. */
	List<String> wear(List<KitSlot> kit)
	{
		List<String> items = new ArrayList<>();
		boolean handsFull = false;
		for (KitSlot slot : kit)
		{
			if (handsFull && isShield(slot))
			{
				continue;
			}
			KitSlot.Piece piece = best(slot);
			if (piece != null)
			{
				items.addAll(piece.getItems());
				handsFull |= piece.isTwoHanded();
			}
		}
		return items;
	}

	/**
	 * The next better piece in each slot and what it takes, "abyssal whip (70
	 * Attack)", nearest first. One that needs more than two things is not next.
	 * Pieces that take the same thing share a line, as an armour set does.
	 */
	List<String> upgrades(List<KitSlot> kit)
	{
		List<Upgrade> found = new ArrayList<>();
		boolean handsFull = false;
		for (KitSlot slot : kit)
		{
			if (handsFull && isShield(slot))
			{
				continue;
			}
			KitSlot.Piece now = best(slot);
			handsFull |= now != null && now.isTwoHanded();
			Upgrade next = null;
			for (KitSlot.Piece piece : slot.getPieces())
			{
				if (piece == now)
				{
					break;
				}
				if (!fits(piece) || isWearable(slot, piece.getItems()))
				{
					continue;
				}
				Upgrade upgrade = new Upgrade(piece);
				// Level with another: the later one is the smaller step up.
				if (upgrade.missing.size() <= 2 && (next == null || upgrade.levels <= next.levels))
				{
					next = upgrade;
				}
			}
			if (next != null)
			{
				found.add(next);
			}
		}
		found.sort(Comparator.comparingInt(upgrade -> upgrade.levels));
		Map<String, List<String>> byNeed = new LinkedHashMap<>();
		for (Upgrade upgrade : found)
		{
			byNeed.computeIfAbsent(String.join(", ", upgrade.missing), need -> new ArrayList<>())
				.add(upgrade.piece.getItems().get(0));
		}
		List<String> lines = new ArrayList<>();
		byNeed.forEach((need, items) -> lines.add(String.join(", ", items) + " (" + need + ")"));
		// Counted in lines and not in pieces, or a set would be cut in half.
		return lines.subList(0, Math.min(MOST_UPGRADES, lines.size()));
	}

	/** A set can ask more of an item than the item does by itself, and then it is nothing new. */
	private boolean isWearable(KitSlot slot, List<String> items)
	{
		return slot.getPieces().stream().anyMatch(piece -> piece.getItems().equals(items)
			&& fits(piece) && piece.getNeeds().stream().allMatch(this::isMet));
	}

	private static boolean isShield(KitSlot slot)
	{
		return "shield".equals(slot.getSlot());
	}

	private KitSlot.Piece best(KitSlot slot)
	{
		for (KitSlot.Piece piece : slot.getPieces())
		{
			if (fits(piece) && piece.getNeeds().stream().allMatch(this::isMet))
			{
				return piece;
			}
		}
		return null;
	}

	/** Whether this is a piece for this player at all, whatever their levels. */
	private boolean fits(KitSlot.Piece piece)
	{
		return (piece.isFreeToPlay() || !state.isFreeToPlay())
			&& state.getCombatLevel() >= piece.getFromCombat()
			// Slayer or Hitpoints: any style will do, so nothing is ruled out.
			&& (piece.getTrains().isEmpty() || !isMelee(skill) || piece.getTrains().contains(skill));
	}

	private static boolean isMelee(String skill)
	{
		return "ATTACK".equals(skill) || "STRENGTH".equals(skill) || "DEFENCE".equals(skill);
	}

	private int levelOf(String name)
	{
		String wanted = name.trim();
		return wanted.equals(skill) ? Math.max(level, state.getSkillLevel(wanted))
			: state.getSkillLevel(wanted);
	}

	private int total(Requirement req)
	{
		int total = 0;
		for (String name : req.getValue().split(","))
		{
			total += levelOf(name);
		}
		return total;
	}

	private boolean isMet(Requirement req)
	{
		switch (req.getType())
		{
			case SKILL_LEVEL:
			case COMBINED_SKILL_LEVEL:
				return total(req) >= req.getThreshold();
			default:
				return RequirementEvaluator.isMet(req, state);
		}
	}

	private final class Upgrade
	{
		private final KitSlot.Piece piece;
		private final List<String> missing = new ArrayList<>();
		/** How far off it is. A quest counts as ten levels, to sort beside them. */
		private int levels;

		private Upgrade(KitSlot.Piece piece)
		{
			this.piece = piece;
			for (Requirement req : piece.getNeeds())
			{
				if (isMet(req))
				{
					continue;
				}
				switch (req.getType())
				{
					case SKILL_LEVEL:
						missing.add(req.getThreshold() + " " + title(req.getValue()));
						levels += req.getThreshold() - total(req);
						break;
					case COMBINED_SKILL_LEVEL:
						missing.add(req.getThreshold() + " Attack and Strength together");
						levels += req.getThreshold() - total(req);
						break;
					case DIARY_COMPLETE:
						missing.add(diary(req.getValue()));
						levels += 10;
						break;
					default:
						// "Recipe for Disaster - Culinaromancer" is the end of the one quest.
						missing.add(req.getValue().split(" - ")[0]);
						levels += 10;
				}
			}
		}
	}

	/** "WESTERN_HARD" as "hard Western diary". */
	private static String diary(String key)
	{
		int split = key.lastIndexOf('_');
		return key.substring(split + 1).toLowerCase(Locale.ROOT) + " " + title(key.substring(0, split))
			+ " diary";
	}

	private static String title(String key)
	{
		return key.charAt(0) + key.substring(1).toLowerCase(Locale.ROOT).replace('_', ' ');
	}
}
