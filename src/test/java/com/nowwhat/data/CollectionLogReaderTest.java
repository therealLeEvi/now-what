package com.nowwhat.data;

import com.nowwhat.model.PlayerState;
import java.util.TreeSet;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class CollectionLogReaderTest
{
	/** Every goal ownership can vouch for is one the log can report too. */
	@Test
	public void coversTheSameGoalsAsOwnership()
	{
		assertEquals(new TreeSet<>(CollectionLogOwnership.goals()), new TreeSet<>(CollectionLogReader.goals()));
	}

	@Test
	public void anItemInTheLogIsMatchedById()
	{
		assertEquals("Abyssal whip", CollectionLogReader.goalForItem(4151));
		assertEquals("Pet snakeling (Zulrah)", CollectionLogReader.goalForItem(12921));
		assertNull(CollectionLogReader.goalForItem(995));
	}

	/** The game prints the pet as "Pet snakeling", and can colour the item's name. */
	@Test
	public void aNewEntryInChatIsMatchedByName()
	{
		assertEquals("Fire cape",
			CollectionLogReader.goalForChat("New item added to your collection log: Fire cape"));
		assertEquals("Pet snakeling (Zulrah)", CollectionLogReader.goalForChat(
			"New item added to your collection log: <col=ef1020>Pet snakeling</col>"));
		assertNull(CollectionLogReader.goalForChat("New item added to your collection log: Bones"));
		assertNull(CollectionLogReader.goalForChat("You have a funny feeling like you're being followed."));
		assertNull(CollectionLogReader.goalForChat(null));
	}

	/** What is heard is kept as text, survives being read back, and fills the goal. */
	@Test
	public void whatIsHeardIsRememberedAndApplied()
	{
		String saved = CollectionLogReader.add(null, "Abyssal whip");
		saved = CollectionLogReader.add(saved, "Vorkath's head");
		assertEquals(saved, CollectionLogReader.add(saved, "Abyssal whip"));
		assertEquals(saved, CollectionLogReader.add(saved, "Not a goal"));

		PlayerState state = new PlayerState();
		CollectionLogReader.apply(saved, state);
		assertTrue(state.hasCollectionLogUnlock("Abyssal whip"));
		assertTrue(state.hasCollectionLogUnlock("Vorkath's head"));
		assertFalse(state.hasCollectionLogUnlock("Fire cape"));

		PlayerState empty = new PlayerState();
		CollectionLogReader.apply(null, empty);
		assertFalse(empty.hasCollectionLogUnlock("Abyssal whip"));
	}
}
