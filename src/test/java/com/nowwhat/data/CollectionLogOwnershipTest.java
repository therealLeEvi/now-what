package com.nowwhat.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.nowwhat.engine.RequirementEvaluator;
import com.nowwhat.model.Activity;
import com.nowwhat.model.PlayerState;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.Test;

public class CollectionLogOwnershipTest
{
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

	@Test
	public void owningTheItemFillsTheSlot()
	{
		PlayerState state = owning(4151);
		CollectionLogOwnership.apply(state, id -> id);
		assertTrue(state.hasCollectionLogUnlock("Abyssal whip"));
		assertFalse(state.hasCollectionLogUnlock("Fire cape"));
	}

	@Test
	public void somethingMadeFromTheItemFillsTheSlotToo()
	{
		PlayerState state = owning(12006, 22322);
		CollectionLogOwnership.apply(state, id -> id);
		assertTrue(state.hasCollectionLogUnlock("Abyssal whip"));
		assertTrue(state.hasCollectionLogUnlock("Dragon defender"));
	}

	@Test
	public void aVariantCountsOnceItIsFoldedOntoItsBaseItem()
	{
		// 24223 is the locked fire cape; the client's mapping folds it onto 6570.
		PlayerState state = owning(24223);
		CollectionLogOwnership.apply(state, id -> id == 24223 ? 6570 : id);
		assertTrue(state.hasCollectionLogUnlock("Fire cape"));
	}

	@Test
	public void owningNothingFillsNothing()
	{
		PlayerState state = owning();
		CollectionLogOwnership.apply(state, id -> id);
		for (String goal : CollectionLogOwnership.goals())
		{
			assertFalse(goal, state.hasCollectionLogUnlock(goal));
		}
	}

	/**
	 * A collection log goal added to the data without an entry here would be
	 * suggested for ever, which is the fault this class exists to fix.
	 */
	@Test
	public void everyCollectionLogGoalInTheDataCanBeVouchedFor()
	{
		ActivityDatabase database = new ActivityDatabase(new Gson());
		database.load();
		Set<String> inData = new TreeSet<>();
		for (Activity activity : database.getAllActivities())
		{
			if (activity.getCategory() == Activity.Category.COLLECTION_LOG)
			{
				inData.add(activity.getName());
			}
		}
		assertEquals(inData, new TreeSet<>(CollectionLogOwnership.goals()));
	}

	@Test
	public void aFilledSlotIsNoLongerSuggested()
	{
		ActivityDatabase database = new ActivityDatabase(new Gson());
		database.load();
		PlayerState state = owning(6570);
		CollectionLogOwnership.apply(state, id -> id);
		for (Activity activity : database.getAllActivities())
		{
			if (activity.getName().equals("Fire cape")
				&& activity.getCategory() == Activity.Category.COLLECTION_LOG)
			{
				assertTrue(RequirementEvaluator.isAlreadyDone(activity, state));
				return;
			}
		}
		throw new AssertionError("no Fire cape collection log goal in the data");
	}
}
