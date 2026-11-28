package com.nowwhat.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import com.nowwhat.model.Activity;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.Before;
import org.junit.Test;

public class SlayerTasksTest
{
	private final Map<String, String> idsByName = new HashMap<>();
	private final Map<String, Activity> byId = new HashMap<>();

	@Before
	public void setUp()
	{
		ActivityDatabase database = new ActivityDatabase(new Gson());
		database.load();
		for (Activity activity : database.getAllActivities())
		{
			byId.put(activity.getId(), activity);
			if (activity.getCategory() == Activity.Category.PVM)
			{
				idsByName.put(activity.getName().toLowerCase(Locale.ROOT), activity.getId());
			}
		}
	}

	/** A renamed or removed activity must fail here, not vanish from the panel. */
	@Test
	public void everyFightInTheTableIsARealActivity()
	{
		List<String> missing = new ArrayList<>();
		for (Map.Entry<String, List<String>> task : SlayerTasks.table().entrySet())
		{
			for (String id : task.getValue())
			{
				if (!byId.containsKey(id))
				{
					missing.add(task.getKey() + " -> " + id);
				}
			}
		}
		assertEquals("slayer tasks naming activities that do not exist: " + missing,
			0, missing.size());
	}

	@Test
	public void aTaskListsThePlainMonsterBeforeItsBoss()
	{
		assertEquals(Arrays.asList("pvm_gargoyles", "pvm_grotesque_guardians"),
			SlayerTasks.activitiesFor("Gargoyles", idsByName));
	}

	@Test
	public void aBossTaskFindsItsOwnFightByName()
	{
		assertEquals(Collections.singletonList("pvm_zulrah"),
			SlayerTasks.activitiesFor("Zulrah", idsByName));
	}

	@Test
	public void aTaskWithNothingInTheDatabaseListsNothing()
	{
		assertTrue(SlayerTasks.activitiesFor("Bloodveld", idsByName).isEmpty());
		assertTrue(SlayerTasks.activitiesFor(null, idsByName).isEmpty());
	}

	@Test
	public void theWikiPageIsNamedAfterTheTask()
	{
		assertEquals("https://oldschool.runescape.wiki/w/Slayer_task/Abyssal_demons",
			SlayerTasks.wikiUrl("Abyssal demons"));
	}
}
