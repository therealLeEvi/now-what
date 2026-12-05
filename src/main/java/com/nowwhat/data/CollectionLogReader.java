package com.nowwhat.data;

import com.nowwhat.model.PlayerState;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * What the collection log itself says the player has, remembered per account.
 * <p>
 * {@link CollectionLogOwnership} can only vouch for an item the player still
 * owns, so a whip that was sold or a pet left in the house kept its goal on
 * the list for good. The game does say what is in the log, at two moments:
 * <ul>
 * <li>as a drop lands, in chat: "New item added to your collection log: ...";</li>
 * <li>when the log is searched, by running a script once for each item in it,
 * with the item's id.</li>
 * </ul>
 * Both are only listened to. The plugin does not open the log, press its
 * search button or run a script of its own, so the second only happens when
 * the player searches their log, or when another plugin that syncs the log
 * does it for them. What is heard is saved, so it is known at the next login.
 * <p>
 * Nothing here holds state: the saved text lives in the account's RuneLite
 * profile and every method takes it and hands it back, so one account's log
 * can never be read as another's.
 */
public final class CollectionLogReader
{
	/** The script the game runs for each obtained item while the log is searched; its second argument is the item id. */
	public static final int ITEM_SCRIPT = 4100;

	private static final String CHAT_PREFIX = "New item added to your collection log:";

	/** The item in the log that fills each goal, by the goal's name, and the name the game prints for it. */
	private static final Map<String, Integer> ITEM;
	private static final Map<String, String> CHAT_NAME;

	static
	{
		Map<String, Integer> item = new LinkedHashMap<>();
		Map<String, String> chat = new LinkedHashMap<>();
		item.put("Abyssal whip", 4151);
		item.put("Fire cape", 6570);
		item.put("Dragon defender", 12954);
		item.put("Vorkath's head", 21907);
		item.put("Pet snakeling (Zulrah)", 12921);
		chat.put("Pet snakeling (Zulrah)", "Pet snakeling");
		ITEM = Collections.unmodifiableMap(item);
		CHAT_NAME = Collections.unmodifiableMap(chat);
	}

	private CollectionLogReader()
	{
	}

	/** The collection log goals this can hear about, for the test that keeps it in step with the data. */
	public static Set<String> goals()
	{
		return ITEM.keySet();
	}

	/** The goal an item in the log fills, or null when it is not one of ours. */
	public static String goalForItem(int itemId)
	{
		for (Map.Entry<String, Integer> goal : ITEM.entrySet())
		{
			if (goal.getValue() == itemId)
			{
				return goal.getKey();
			}
		}
		return null;
	}

	/** The goal a chat line announces, or null when the line is about anything else. */
	public static String goalForChat(String message)
	{
		if (message == null)
		{
			return null;
		}
		String plain = message.replaceAll("<[^>]*>", "").trim();
		if (!plain.startsWith(CHAT_PREFIX))
		{
			return null;
		}
		String item = plain.substring(CHAT_PREFIX.length()).trim();
		for (String goal : ITEM.keySet())
		{
			if (CHAT_NAME.getOrDefault(goal, goal).equalsIgnoreCase(item))
			{
				return goal;
			}
		}
		return null;
	}

	/** The saved text with a goal added to it; the same text back when it was already there. */
	public static String add(String saved, String goal)
	{
		Set<String> goals = read(saved);
		if (!ITEM.containsKey(goal) || !goals.add(goal))
		{
			return saved == null ? "" : saved;
		}
		return String.join("|", goals);
	}

	/** Marks every saved goal as filled. */
	public static void apply(String saved, PlayerState state)
	{
		for (String goal : read(saved))
		{
			state.addCollectionLogUnlock(goal);
		}
	}

	private static Set<String> read(String saved)
	{
		Set<String> goals = new TreeSet<>();
		if (saved != null)
		{
			for (String goal : saved.split("\\|"))
			{
				// A goal that has since left the data is dropped, not carried.
				if (ITEM.containsKey(goal))
				{
					goals.add(goal);
				}
			}
		}
		return goals;
	}
}
