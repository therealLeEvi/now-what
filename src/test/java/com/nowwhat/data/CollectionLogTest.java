package com.nowwhat.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.nowwhat.engine.RequirementEvaluator;
import com.nowwhat.model.Activity;
import com.nowwhat.model.PlayerState;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.BeforeClass;
import org.junit.Test;

public class CollectionLogTest
{
	private static ActivityDatabase database;
	private static CollectionLog log;

	@BeforeClass
	public static void load()
	{
		database = new ActivityDatabase(new Gson());
		database.load();
		log = CollectionLog.of(database.getAllActivities());
	}

	private static PlayerState owning(int... ids)
	{
		Map<Integer, Integer> items = new HashMap<>();
		for (int id : ids)
		{
			items.put(id, 1);
		}
		PlayerState state = new PlayerState();
		state.setOwnedItems(items);
		return state;
	}

	/**
	 * A collection log goal with no item could never be told as filled, and
	 * would be suggested for ever. Two goals on one log item, or printed under
	 * one name, would fill each other.
	 */
	@Test
	public void everyGoalInTheDataCanBeToldAsFilled()
	{
		Set<Integer> items = new HashSet<>();
		Set<String> names = new HashSet<>();
		int goals = 0;
		for (Activity activity : database.getAllActivities())
		{
			if (activity.getCategory() != Activity.Category.COLLECTION_LOG)
			{
				continue;
			}
			goals++;
			assertFalse(activity.getName(), activity.getLogItems().isEmpty());
			assertNotNull(activity.getName(), activity.getLogName());
			assertTrue(activity.getName(), items.add(activity.getLogItems().get(0)));
			assertTrue(activity.getName(), names.add(activity.getLogName().toLowerCase()));
			assertEquals(activity.getName(), log.goalForItem(activity.getLogItems().get(0)));
			assertEquals(activity.getName(), log.goalForChat(
				"New item added to your collection log: " + activity.getLogName()));
			if (activity.getLogFrom() != null)
			{
				String from = activity.getLogFrom();
				assertTrue(from, database.getAllActivities().stream().anyMatch(a -> a.getName().equals(from)));
			}
		}
		assertEquals(goals, log.goals().size());
		assertTrue(goals > 60);
	}

	@Test
	public void owningTheItemFillsTheSlot()
	{
		PlayerState state = owning(4151);
		log.applyOwned(state, id -> id);
		assertTrue(state.hasCollectionLogUnlock("Abyssal whip"));
		assertFalse(state.hasCollectionLogUnlock("Fire cape"));
	}

	/** A tentacle is a whip used up; an avernic defender a dragon one, and a rune one before it. */
	@Test
	public void somethingMadeFromTheItemFillsTheSlotToo()
	{
		PlayerState state = owning(12006, 22322);
		log.applyOwned(state, id -> id);
		assertTrue(state.hasCollectionLogUnlock("Abyssal whip"));
		assertTrue(state.hasCollectionLogUnlock("Dragon defender"));
		assertTrue(state.hasCollectionLogUnlock("Rune defender"));
	}

	@Test
	public void aVariantCountsOnceItIsFoldedOntoItsBaseItem()
	{
		// 24223 is the locked fire cape; the client's mapping folds it onto 6570.
		PlayerState state = owning(24223);
		log.applyOwned(state, id -> id == 24223 ? 6570 : id);
		assertTrue(state.hasCollectionLogUnlock("Fire cape"));
	}

	/** A pet changed into its other form is still that pet. */
	@Test
	public void aPetInAnotherFormIsStillThatPet()
	{
		PlayerState state = owning(22319);
		log.applyOwned(state, id -> id);
		assertTrue(state.hasCollectionLogUnlock("Jal-Nib-Rek (The Inferno)"));
	}

	@Test
	public void owningNothingFillsNothing()
	{
		PlayerState state = owning();
		log.applyOwned(state, id -> id);
		for (String goal : log.goals())
		{
			assertFalse(goal, state.hasCollectionLogUnlock(goal));
		}
	}

	@Test
	public void aFilledSlotIsNoLongerSuggested()
	{
		PlayerState state = owning(6570);
		log.applyOwned(state, id -> id);
		for (Activity activity : database.getAllActivities())
		{
			if (activity.getName().equals("Fire cape")
				&& activity.getCategory() == Activity.Category.COLLECTION_LOG)
			{
				assertTrue(RequirementEvaluator.isAlreadyDone(activity, state));
			}
		}
	}

	@Test
	public void anItemInTheLogIsMatchedById()
	{
		assertEquals("Abyssal whip", log.goalForItem(4151));
		assertEquals("Pet snakeling (Zulrah)", log.goalForItem(12921));
		assertEquals("Vorki (Vorkath)", log.goalForItem(21992));
		assertNull(log.goalForItem(995));
		// The tentacle proves the whip when owned, but it is not the whip's slot.
		assertNull(log.goalForItem(12006));
	}

	/** The game prints the pet's own name, and can colour it. */
	@Test
	public void aNewEntryInChatIsMatchedByName()
	{
		assertEquals("Fire cape", log.goalForChat("New item added to your collection log: Fire cape"));
		assertEquals("Pet snakeling (Zulrah)", log.goalForChat(
			"New item added to your collection log: <col=ef1020>Pet snakeling</col>"));
		assertEquals("Hellpuppy (Cerberus)", log.goalForChat("New item added to your collection log: Hellpuppy"));
		assertNull(log.goalForChat("New item added to your collection log: Bones"));
		assertNull(log.goalForChat("You have a funny feeling like you're being followed."));
		assertNull(log.goalForChat(null));
	}

	/** What is heard is kept as the log's item ids, survives being read back, and fills the goal. */
	@Test
	public void whatIsHeardIsRememberedAndApplied()
	{
		String saved = log.add(null, "Abyssal whip");
		saved = log.add(saved, "Vorki (Vorkath)");
		assertEquals("4151|21992", saved);
		assertEquals(saved, log.add(saved, "Abyssal whip"));
		assertEquals(saved, log.add(saved, "Not a goal"));

		PlayerState state = new PlayerState();
		log.apply(saved, state);
		assertTrue(state.hasCollectionLogUnlock("Abyssal whip"));
		assertTrue(state.hasCollectionLogUnlock("Vorki (Vorkath)"));
		assertFalse(state.hasCollectionLogUnlock("Fire cape"));

		PlayerState empty = new PlayerState();
		log.apply(null, empty);
		assertFalse(empty.hasCollectionLogUnlock("Abyssal whip"));
	}

	/** The first version saved goal names; an account that has those keeps them. */
	@Test
	public void whatTheFirstVersionSavedIsStillRead()
	{
		PlayerState state = new PlayerState();
		log.apply("Abyssal whip|Vorkath's head|Gone since", state);
		assertTrue(state.hasCollectionLogUnlock("Abyssal whip"));
		assertTrue(state.hasCollectionLogUnlock("Vorkath's head"));
		assertEquals("4151|6570|21907", log.add("Abyssal whip|Vorkath's head", "Fire cape"));
	}
}
