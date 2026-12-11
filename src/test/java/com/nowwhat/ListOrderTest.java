package com.nowwhat;

import static org.junit.Assert.assertEquals;

import com.google.gson.Gson;
import com.nowwhat.data.ActivityDatabase;
import com.nowwhat.model.Activity;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.Test;

/**
 * The activity list runs a set of tiers in the order they are done, not the
 * order the alphabet puts their names in.
 */
public class ListOrderTest
{
	private static List<String> listed(Activity.Category kind, String startsWith)
	{
		ActivityDatabase database = new ActivityDatabase(new Gson());
		database.load();
		return database.getAllActivities().stream()
			.filter(a -> a.getCategory() == kind && a.getName().startsWith(startsWith))
			.sorted(Comparator.comparing(NowWhatPanel::listKey))
			.map(Activity::getName)
			.collect(Collectors.toList());
	}

	@Test
	public void combatAchievementTiersRunEasyToGrandmaster()
	{
		assertEquals(Arrays.asList(
			"Combat Achievements: Easy tier",
			"Combat Achievements: Medium tier",
			"Combat Achievements: Hard tier",
			"Combat Achievements: Elite tier",
			"Combat Achievements: Master tier",
			"Combat Achievements: Grandmaster tier"),
			listed(Activity.Category.COMBAT_ACHIEVEMENT, ""));
	}

	@Test
	public void aDiarysTiersRunEasyToElite()
	{
		assertEquals(Arrays.asList(
			"Ardougne Easy Diary",
			"Ardougne Medium Diary",
			"Ardougne Hard Diary",
			"Ardougne Elite Diary"),
			listed(Activity.Category.DIARY, "Ardougne"));
	}
}
