package com.nowwhat.data;

import com.nowwhat.model.PlayerState;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.IntUnaryOperator;

/**
 * Marks a collection log goal as done when the player owns the item.
 * <p>
 * The plugin never read the collection log: {@link PlayerState} had a place for
 * its unlocks and nothing filled it, so "Abyssal whip" and "Fire cape" were
 * suggested for good, to accounts wearing both. The log itself can only be read
 * while the player has it open, which is no basis for a suggestion list that
 * has to be right at login.
 * <p>
 * What is known at login is what the player owns. Owning the item, or something
 * that can only be made from it, proves the slot is filled. The reverse does not
 * hold, and this does not pretend it does: a player who got the drop and sold it
 * still sees the suggestion, and so does one whose bank has not been opened
 * since the plugin was installed. {@link CollectionLogReader} covers some of
 * those, from what the log says when it is searched or added to.
 */
public final class CollectionLogOwnership
{
	/**
	 * Collection log goal, by the activity's name, to the items that prove it.
	 * Ids read from {@code ./gradlew itemid}, not from memory; a charged,
	 * locked or ornamented copy is folded onto these by the caller's mapping.
	 */
	private static final Map<String, int[]> PROOF;

	static
	{
		Map<String, int[]> proof = new LinkedHashMap<>();
		// The whip, or the tentacle a whip is consumed to make.
		proof.put("Abyssal whip", new int[]{4151, 12006});
		proof.put("Fire cape", new int[]{6570});
		// The defender, or the avernic defender it is consumed to make.
		proof.put("Dragon defender", new int[]{12954, 22322});
		// The head (the drop, and the copy Dragon Slayer II gives), or Ava's
		// assembler, which takes a head to make.
		proof.put("Vorkath's head", new int[]{21907, 2425, 22109});
		proof.put("Pet snakeling (Zulrah)", new int[]{12921, 12939, 12940});
		PROOF = Collections.unmodifiableMap(proof);
	}

	private CollectionLogOwnership()
	{
	}

	/** The collection log goals this can vouch for, for the test that keeps it in step with the data. */
	public static Set<String> goals()
	{
		return PROOF.keySet();
	}

	/**
	 * Adds an unlock to {@code state} for every goal whose item is among those owned.
	 *
	 * @param canonical folds a variant of an item onto its base form (RuneLite's
	 *                  {@code ItemVariationMapping::map} in the client)
	 */
	public static void apply(PlayerState state, IntUnaryOperator canonical)
	{
		for (Map.Entry<String, int[]> goal : PROOF.entrySet())
		{
			for (int owned : state.getOwnedItemIds())
			{
				if (proves(goal.getValue(), owned, canonical))
				{
					state.addCollectionLogUnlock(goal.getKey());
					break;
				}
			}
		}
	}

	private static boolean proves(int[] proof, int owned, IntUnaryOperator canonical)
	{
		int base = canonical.applyAsInt(owned);
		for (int id : proof)
		{
			if (id == owned || id == base)
			{
				return true;
			}
		}
		return false;
	}
}
