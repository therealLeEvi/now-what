package com.nowwhat.model;

import java.util.Collections;
import java.util.List;

/**
 * One place to wear something, and the pieces worth putting there, best first.
 * <p>
 * A list of kits.json slots is what a combat method is trained in. The order is
 * advice and the requirements are facts, so the piece to show a player is the
 * first one they can use (see {@code engine.KitPicker}).
 */
public class KitSlot
{
	private String slot;
	private List<Piece> pieces;

	/** No-arg constructor used by Gson when loading kits.json. */
	public KitSlot()
	{
	}

	public KitSlot(String slot, List<Piece> pieces)
	{
		this.slot = slot;
		this.pieces = pieces;
	}

	public String getSlot()
	{
		return slot;
	}

	public List<Piece> getPieces()
	{
		return pieces == null ? Collections.emptyList() : pieces;
	}

	public static class Piece
	{
		/** Usually one; a bow comes with its arrows. */
		private List<String> items;
		private List<Requirement> needs;
		/**
		 * The combat level from which this is worth going to get. Advice, not a
		 * rule of the game: a fire cape has no level to wear it, and is still no
		 * answer to what a level 40 should put on today.
		 */
		private int fromCombat;
		/** The melee skills this can train alone; empty for all of them. */
		private List<String> trains;
		private boolean twoHanded;
		private boolean freeToPlay;

		public Piece()
		{
		}

		public Piece(String item, Requirement... needs)
		{
			this.items = Collections.singletonList(item);
			this.needs = java.util.Arrays.asList(needs);
		}

		public List<String> getItems()
		{
			return items == null ? Collections.emptyList() : items;
		}

		public List<Requirement> getNeeds()
		{
			return needs == null ? Collections.emptyList() : needs;
		}

		public int getFromCombat()
		{
			return fromCombat;
		}

		public List<String> getTrains()
		{
			return trains == null ? Collections.emptyList() : trains;
		}

		public boolean isTwoHanded()
		{
			return twoHanded;
		}

		public boolean isFreeToPlay()
		{
			return freeToPlay;
		}
	}
}
