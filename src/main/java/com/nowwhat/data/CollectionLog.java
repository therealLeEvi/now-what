package com.nowwhat.data;

import com.nowwhat.model.Activity;
import com.nowwhat.model.PlayerState;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.IntUnaryOperator;

/**
 * Which collection log goals the player has already filled.
 * <p>
 * The game has no varbit for a slot, so this goes on three things it does
 * tell us, none of which needs the log opened by the plugin:
 * <ul>
 * <li><b>What the player owns.</b> Known at login. Owning the item, or
 * something that can only be made from it, proves the slot. The reverse does
 * not hold: a whip that was sold and a pet left in the house are not owned.</li>
 * <li><b>The chat line as a drop lands</b>: "New item added to your
 * collection log: ...".</li>
 * <li><b>A search of the log.</b> The game runs a script once for each item
 * in the log, with the item's id.</li>
 * </ul>
 * The last two are only listened to. The plugin does not open the log, press
 * its search button or run a script of its own, so a search is heard only
 * when the player makes one, or another plugin that syncs the log makes it
 * for them. What is heard is saved in the account's RuneLite profile, as the
 * log's item ids, so it is known at the next login.
 * <p>
 * The goals themselves are data: every COLLECTION_LOG activity names the log's
 * own item and the forms of it that prove the slot ({@code logItems}) and the
 * name the game prints for it ({@code logName}). Nothing here holds an
 * account's state: the saved text is handed in and handed back, so one
 * account's log can never be read as another's.
 */
public final class CollectionLog
{
	/** The script the game runs for each obtained item while the log is searched; its second argument is the item id. */
	public static final int ITEM_SCRIPT = 4100;

	private static final String CHAT_PREFIX = "New item added to your collection log:";

	/** The log's own item for each goal, by the goal's name. */
	private final Map<String, Integer> logItem = new LinkedHashMap<>();
	private final Map<Integer, String> goalByLogItem = new LinkedHashMap<>();
	private final Map<String, String> goalByChatName = new LinkedHashMap<>();
	/** Every item that proves each goal when owned. */
	private final Map<String, int[]> proof = new LinkedHashMap<>();

	private CollectionLog()
	{
	}

	public static CollectionLog of(Collection<Activity> activities)
	{
		CollectionLog log = new CollectionLog();
		for (Activity activity : activities)
		{
			if (activity.getCategory() != Activity.Category.COLLECTION_LOG || activity.getLogItems().isEmpty())
			{
				continue;
			}
			int[] ids = activity.getLogItems().stream().mapToInt(Integer::intValue).toArray();
			log.logItem.put(activity.getName(), ids[0]);
			log.goalByLogItem.put(ids[0], activity.getName());
			log.proof.put(activity.getName(), ids);
			if (activity.getLogName() != null)
			{
				log.goalByChatName.put(activity.getLogName().toLowerCase(Locale.ROOT), activity.getName());
			}
		}
		return log;
	}

	/** The goals this can vouch for, by name. */
	public Set<String> goals()
	{
		return Collections.unmodifiableSet(logItem.keySet());
	}

	/** The goal an item in the log fills, or null when it is not one of ours. */
	public String goalForItem(int itemId)
	{
		return goalByLogItem.get(itemId);
	}

	/** The goal a chat line announces, or null when the line is about anything else. */
	public String goalForChat(String message)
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
		return goalByChatName.get(plain.substring(CHAT_PREFIX.length()).trim().toLowerCase(Locale.ROOT));
	}

	/** The saved text with a goal added to it; the same text back when it was already there. */
	public String add(String saved, String goal)
	{
		Set<Integer> items = read(saved);
		Integer item = logItem.get(goal);
		if (item == null || !items.add(item))
		{
			return saved == null ? "" : saved;
		}
		StringBuilder out = new StringBuilder();
		for (int id : items)
		{
			out.append(out.length() == 0 ? "" : "|").append(id);
		}
		return out.toString();
	}

	/** Marks every saved goal as filled. */
	public void apply(String saved, PlayerState state)
	{
		for (int item : read(saved))
		{
			state.addCollectionLogUnlock(goalByLogItem.get(item));
		}
	}

	/**
	 * Marks a goal as filled for every one whose item is among those owned.
	 *
	 * @param canonical folds a variant of an item onto its base form (RuneLite's
	 *                  {@code ItemVariationMapping::map} in the client)
	 */
	public void applyOwned(PlayerState state, IntUnaryOperator canonical)
	{
		Set<Integer> owned = new java.util.HashSet<>();
		for (int id : state.getOwnedItemIds())
		{
			owned.add(id);
			owned.add(canonical.applyAsInt(id));
		}
		for (Map.Entry<String, int[]> goal : proof.entrySet())
		{
			for (int id : goal.getValue())
			{
				if (owned.contains(id))
				{
					state.addCollectionLogUnlock(goal.getKey());
					break;
				}
			}
		}
	}

	/**
	 * The saved log items that are still goals. The first version saved goal
	 * names in place of ids, so a name is read too; a goal that has since left
	 * the data is dropped, not carried.
	 */
	private Set<Integer> read(String saved)
	{
		Set<Integer> items = new TreeSet<>();
		if (saved == null)
		{
			return items;
		}
		for (String token : saved.split("\\|"))
		{
			Integer item = logItem.get(token);
			if (item == null)
			{
				try
				{
					item = Integer.valueOf(token.trim());
				}
				catch (NumberFormatException e)
				{
					continue;
				}
			}
			if (goalByLogItem.containsKey(item))
			{
				items.add(item);
			}
		}
		return items;
	}
}
