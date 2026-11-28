package com.nowwhat.data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Which of this plugin's fights count towards a Slayer task.
 * <p>
 * "143 gargoyles" is the most direct answer there is to what to do next, and
 * the game already knows it. What it does not say is that the Grotesque
 * Guardians count as gargoyles, or that a hellhound task is the only time
 * Cerberus can be fought at all - so a task is matched to every activity in the
 * database it can be spent on, the plain monster first and its boss after.
 * <p>
 * Keyed on the task's name as the game writes it, lower case. The ids are
 * checked against activities.json by SlayerTasksTest, so a renamed activity
 * fails the build instead of quietly dropping out of the panel.
 */
public final class SlayerTasks
{
	private static final String WIKI_TASK_URL = "https://oldschool.runescape.wiki/w/Slayer_task/";

	private SlayerTasks()
	{
	}

	private static final Map<String, List<String>> FIGHTS = new HashMap<>();

	static
	{
		task("gargoyles", "pvm_gargoyles", "pvm_grotesque_guardians");
		task("abyssal demons", "pvm_abyssal_sire");
		task("cave kraken", "pvm_kraken");
		task("hellhounds", "pvm_cerberus");
		task("smoke devils", "pvm_thermonuclear_smoke_devil");
		task("hydras", "pvm_hydras", "pvm_alchemical_hydra");
		task("dagannoth", "pvm_dagannoth_kings");
		task("black demons", "pvm_demonic_gorillas", "pvm_skotizo");
		task("greater demons", "pvm_tormented_demons", "pvm_kril_tsutsaroth", "pvm_skotizo");
		task("kalphite", "pvm_kalphite_queen");
		task("aviansies", "pvm_kreearra");
		task("blue dragons", "pvm_vorkath");
		task("black dragons", "pvm_brutal_black_dragons", "pvm_king_black_dragon");
		task("green dragons", "pvm_green_dragons");
		task("lava dragons", "pvm_lava_dragons");
		task("frost dragons", "pvm_frost_dragons");
		task("rune dragons", "pvm_rune_dragons");
		task("adamant dragons", "pvm_adamant_dragons");
		task("lizardmen", "pvm_lizardman_shamans");
		task("vampyres", "pvm_vyrewatch_sentinels");
		task("skeletal wyverns", "pvm_skeletal_wyverns");
		task("fossil island wyverns", "pvm_spitting_wyverns");
		task("kurask", "pvm_kurasks");
		task("basilisks", "pvm_basilisk_knights");
		task("cave horrors", "pvm_cave_horrors");
		task("wyrms", "pvm_wyrms");
		task("drakes", "pvm_drakes");
		task("araxytes", "pvm_araxxor");
		task("revenants", "pvm_revenants");
		task("scorpions", "pvm_scorpia");
		task("bears", "pvm_callisto");
		task("spiders", "pvm_sarachnis", "pvm_venenatis");
		task("skeletons", "pvm_vetion");
		task("rats", "pvm_scurrius");
		task("hill giants", "pvm_obor");
		task("moss giants", "pvm_bryophyta");
	}

	private static void task(String name, String... activityIds)
	{
		FIGHTS.put(name, Arrays.asList(activityIds));
	}

	/** Every task name in the table, for the test that checks its ids. */
	static Map<String, List<String>> table()
	{
		return Collections.unmodifiableMap(FIGHTS);
	}

	/**
	 * The activities a task can be spent on, best match first, as activity ids.
	 *
	 * @param idsByName every activity's id by its lower-case name, which is how
	 *                  a boss task ("Zulrah") finds its own fight
	 */
	public static List<String> activitiesFor(String taskName, Map<String, String> idsByName)
	{
		if (taskName == null)
		{
			return Collections.emptyList();
		}
		String key = taskName.toLowerCase(Locale.ROOT).trim();
		List<String> ids = new ArrayList<>();
		String sameName = idsByName.get(key);
		if (sameName != null)
		{
			ids.add(sameName);
		}
		for (String id : FIGHTS.getOrDefault(key, Collections.emptyList()))
		{
			if (!ids.contains(id))
			{
				ids.add(id);
			}
		}
		return ids;
	}

	/** The wiki's page for a task: where each kind of the monster is and what it needs. */
	public static String wikiUrl(String taskName)
	{
		String page = taskName.trim().replace(' ', '_');
		if (!page.isEmpty())
		{
			page = page.substring(0, 1).toUpperCase(Locale.ROOT) + page.substring(1);
		}
		return WIKI_TASK_URL + page;
	}
}
