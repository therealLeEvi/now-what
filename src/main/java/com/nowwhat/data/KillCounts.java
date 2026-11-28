package com.nowwhat.data;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Where to find a fight's kill count among the ones RuneLite already keeps.
 * <p>
 * The game sends no list of kill counts; it prints one line in chat after a
 * kill. RuneLite's own Chat Commands plugin has read those lines for years and
 * saves each count per account, under the name the game used in the message.
 * Reading what it saved costs nothing and needs no chat parsing of our own -
 * but the game's names are not always this plugin's names. A kill at the
 * Inferno is counted under TzKal-Zuk, and the three Dagannoth Kings are three
 * separate counts.
 * <p>
 * Nothing here can tell "never killed" from "never seen": a count only exists
 * once the message has been printed with RuneLite running. So a missing count
 * is reported as unknown, and the panel says nothing rather than "0".
 */
public final class KillCounts
{
	/** The settings group RuneLite's Chat Commands plugin saves kill counts in. */
	public static final String CONFIG_GROUP = "killcount";

	private KillCounts()
	{
	}

	/**
	 * Activity names whose count is kept under another name. Several keys mean
	 * the fight is several counts, which are added together.
	 */
	private static final Map<String, List<String>> ALIASES = new HashMap<>();

	static
	{
		alias("the inferno", "tzkal-zuk");
		alias("fight caves", "tztok-jad");
		alias("barrows", "barrows chests");
		alias("the gauntlet", "gauntlet", "corrupted gauntlet");
		alias("dagannoth kings", "dagannoth rex", "dagannoth prime", "dagannoth supreme");
		alias("fortis colosseum", "sol heredit");
		alias("moons of peril", "lunar chests", "lunar chest");
		alias("araxxor and araxytes", "araxxor");
		alias("the nightmare", "nightmare");
		alias("the leviathan", "leviathan");
		alias("the whisperer", "whisperer");
		alias("the hueycoatl", "hueycoatl");
		alias("the fractured archive", "fractured archive");
	}

	private static void alias(String name, String... keys)
	{
		ALIASES.put(name, Arrays.asList(keys));
	}

	/** The saved names to look under for this activity, lower case as they are stored. */
	static List<String> keysFor(String activityName)
	{
		String name = activityName.toLowerCase(Locale.ROOT).trim();
		List<String> keys = new ArrayList<>();
		keys.add(name);
		List<String> aliases = ALIASES.get(name);
		if (aliases != null)
		{
			keys.addAll(aliases);
		}
		return keys;
	}

	/**
	 * The kill count for an activity, or -1 when none has been recorded.
	 *
	 * @param saved looks a saved count up by its lower-case name, null for none
	 */
	public static int lookUp(String activityName, Function<String, Integer> saved)
	{
		int total = -1;
		for (String key : keysFor(activityName))
		{
			Integer count = saved.apply(key);
			if (count != null && count > 0)
			{
				total = Math.max(total, 0) + count;
			}
		}
		return total;
	}
}
