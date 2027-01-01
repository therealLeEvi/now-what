package com.nowwhat;

import com.google.inject.Provides;
import com.nowwhat.data.ActivityDatabase;
import com.nowwhat.data.CombatAchievementTracker;
import com.nowwhat.data.DiaryTracker;
import com.nowwhat.data.ItemSourceDatabase;
import com.nowwhat.data.ItemTracker;
import com.nowwhat.data.KillCounts;
import com.nowwhat.data.TrainingMethodDatabase;
import com.nowwhat.engine.PathPlanner;
import com.nowwhat.engine.PrerequisiteResolver;
import com.nowwhat.engine.SuggestionEngine;
import com.nowwhat.model.Goal;
import com.nowwhat.model.Path;
import com.nowwhat.model.PlayerState;
import java.awt.image.BufferedImage;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import net.runelite.api.gameval.DBTableID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.events.ScriptPreFired;
import net.runelite.api.events.StatChanged;
import net.runelite.api.gameval.InventoryID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.ImageUtil;
import com.nowwhat.model.Activity;

@Slf4j
@PluginDescriptor(
	name = "Now What",
	description = "Suggests what to do next based on your skills, quests, diaries and Combat Achievements",
	tags = {"todo", "goals", "quests", "diaries", "combat achievements", "pvm", "advisor", "planner"}
)
public class NowWhatPlugin extends Plugin
{
	// Refresh isn't event-driven off every relevant varbit change (there are
	// too many to subscribe to individually and reliably); instead we
	// recompute on a timer. The two things a player watches for - a level-up
	// and a change in what they are carrying - do not wait for it: each asks
	// for a refresh on the next tick.
	private static final int REFRESH_INTERVAL_TICKS = 50; // ~30 seconds

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private ConfigManager configManager;

	@Inject
	private NowWhatConfig config;

	@Inject
	private ActivityDatabase activityDatabase;

	@Inject
	private DiaryTracker diaryTracker;

	@Inject
	private TrainingMethodDatabase trainingMethodDatabase;

	@Inject
	private ItemSourceDatabase itemSourceDatabase;

	@Inject
	private ItemTracker itemTracker;

	// Only ever asked whether Quest Helper is installed and on, so the panel can
	// say the right thing when a path needs quests. No API of theirs is touched.
	@Inject
	private net.runelite.client.plugins.PluginManager pluginManager;

	/**
	 * RuneLite's item index and icon source, handed to the panel so a boss's
	 * "what to bring" list can show the gear as pictures rather than only as
	 * nine item names in a row.
	 */
	@Inject
	private net.runelite.client.game.ItemManager itemManager;

	private final SuggestionEngine suggestionEngine = new SuggestionEngine();
	private final CombatAchievementTracker combatAchievementTracker = new CombatAchievementTracker();
	private PrerequisiteResolver prerequisiteResolver;
	private PathPlanner pathPlanner;

	private NowWhatPanel panel;
	private NavigationButton navButton;
	private int ticksSinceRefresh = 0;
	/** The real level last seen per skill, to tell a level-up from an xp drop. */
	private final Map<Skill, Integer> lastLevels = new HashMap<>();

	// Snapshot from the most recent refresh, read by the panel's "check
	// requirements" lookup so that lookups don't need to hop back onto the
	// client thread on every click - a few seconds of staleness is fine here.
	private volatile PlayerState latestState = new PlayerState();

	@Provides
	NowWhatConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(NowWhatConfig.class);
	}

	@Override
	protected void startUp()
	{
		activityDatabase.load();
		collectionLog = com.nowwhat.data.CollectionLog.of(activityDatabase.getAllActivities());
		// The activities go in too: a method that is really an activity takes that
		// activity's kit, so the skill path pictures the same gear the
		// suggestion list does.
		trainingMethodDatabase.load(activityDatabase.getAllActivities());
		itemSourceDatabase.load();
		itemTracker.load();
		prerequisiteResolver = new PrerequisiteResolver(activityDatabase.getAllActivities());
		pathPlanner = new PathPlanner(activityDatabase.getAllActivities(), prerequisiteResolver,
			trainingMethodDatabase, itemSourceDatabase);
		pathPlanner.setAvoidWilderness(() -> !config.showWilderness());

		panel = new NowWhatPanel(config, activityDatabase.getAllActivities(),
			itemSourceDatabase.getAllSources(), this::resolvePath, pluginManager, itemManager);
		// Gear is drawn in the shape of the worn-equipment tab, and which slot an
		// item goes in can only be asked on the game thread.
		panel.setClientThread(clientThread);
		panel.setTrainingMethods(trainingMethodDatabase.getAllMethods());
		// The last plan and the methods picked in it, kept per account so the
		// panel can offer to pick up where the player left off.
		panel.setPlanMemory((goal, choices) ->
		{
			if (configManager.getRSProfileKey() == null)
			{
				return;
			}
			saveOrClear(LAST_GOAL_KEY, goal);
			saveOrClear(LAST_CHOICES_KEY, choices);
		});
		panel.setActiveMemory(goal ->
		{
			if (configManager.getRSProfileKey() != null)
			{
				saveOrClear(ACTIVE_GOAL_KEY, goal);
			}
		});
		// Lets the panel open another plugin's sidebar panel when it points at
		// one - the toolbar is the only thing that can.

		final BufferedImage icon = ImageUtil.loadImageResource(getClass(), "/com/nowwhat/icon.png");

		navButton = NavigationButton.builder()
			.tooltip("Now What")
			.icon(icon)
			.priority(5)
			.panel(panel)
			.build();

		clientToolbar.addNavigation(navButton);

		if (client.getGameState() == GameState.LOGGED_IN)
		{
			refresh();
		}
	}

	@Override
	protected void shutDown()
	{
		clientToolbar.removeNavigation(navButton);
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		if (event.getGameState() == GameState.LOGGED_IN)
		{
			ticksSinceRefresh = REFRESH_INTERVAL_TICKS; // force refresh next tick
		}
	}

	/**
	 * Equipment and inventory stream in continuously; the bank arrives only
	 * when the player opens it. Either way a change is worth a refresh, since
	 * what you own feeds straight into what the planner tells you to go get.
	 */
	@Subscribe
	public void onItemContainerChanged(ItemContainerChanged event)
	{
		if (itemTracker.onContainerChanged(event.getContainerId(), event.getItemContainer()))
		{
			ticksSinceRefresh = REFRESH_INTERVAL_TICKS; // refresh on the next tick
		}
	}

	/**
	 * A level-up is what finishes a training step, and it used to sit on screen
	 * as unfinished until the timer came round, up to half a minute later. Only
	 * the level matters: an xp drop arrives every few ticks while training and
	 * changes nothing the panel shows.
	 */
	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		Integer before = lastLevels.put(event.getSkill(), event.getLevel());
		// The first sighting counts as well: that is the levels arriving after
		// login, and a snapshot taken before them has every skill at 1.
		if (before == null || before != event.getLevel())
		{
			ticksSinceRefresh = REFRESH_INTERVAL_TICKS; // refresh on the next tick
		}
	}

	/**
	 * Claiming a Combat Achievement tier, earning the points for one, or a kill
	 * on a Slayer task shows on the next tick and not up to half a minute later.
	 */
	@Subscribe
	public void onVarbitChanged(net.runelite.api.events.VarbitChanged event)
	{
		if (com.nowwhat.data.CombatAchievementTracker.watches(event.getVarbitId())
			|| event.getVarbitId() == VarbitID.IRONMAN
			|| event.getVarpId() == VarPlayerID.SLAYER_COUNT)
		{
			ticksSinceRefresh = REFRESH_INTERVAL_TICKS; // refresh on the next tick
		}
	}

	private static final String CONFIG_GROUP = "nowwhat";
	private static final String LAST_GOAL_KEY = "lastGoal";
	private static final String LAST_CHOICES_KEY = "lastChoices";
	private static final String ACTIVE_GOAL_KEY = "activeGoal";
	private static final String COLLECTION_LOG_KEY = "collectionLog";
	/** The collection log goals in the data, and how to tell each is filled. */
	private com.nowwhat.data.CollectionLog collectionLog =
		com.nowwhat.data.CollectionLog.of(java.util.Collections.emptyList());

	/**
	 * The game runs this script once for every item the player has in their
	 * collection log when the log is searched. Listening is all this does: the
	 * plugin never opens the log or runs anything in it.
	 */
	@Subscribe
	public void onScriptPreFired(ScriptPreFired event)
	{
		if (event.getScriptId() != com.nowwhat.data.CollectionLog.ITEM_SCRIPT
			|| event.getScriptEvent() == null)
		{
			return;
		}
		Object[] args = event.getScriptEvent().getArguments();
		if (args != null && args.length > 1 && args[1] instanceof Integer)
		{
			rememberLogged(collectionLog.goalForItem((Integer) args[1]));
		}
	}

	/** "New item added to your collection log: Abyssal whip", as the drop lands. */
	@Subscribe
	public void onChatMessage(ChatMessage event)
	{
		if (event.getType() == net.runelite.api.ChatMessageType.GAMEMESSAGE)
		{
			rememberLogged(collectionLog.goalForChat(event.getMessage()));
		}
	}

	/** Saves a collection log goal as filled, for this account, for good. */
	private void rememberLogged(String goal)
	{
		if (goal == null || configManager.getRSProfileKey() == null)
		{
			return;
		}
		String before = configManager.getRSProfileConfiguration(CONFIG_GROUP, COLLECTION_LOG_KEY);
		String after = collectionLog.add(before, goal);
		if (!after.equals(before))
		{
			configManager.setRSProfileConfiguration(CONFIG_GROUP, COLLECTION_LOG_KEY, after);
			ticksSinceRefresh = REFRESH_INTERVAL_TICKS; // refresh on the next tick
		}
	}
	/** The account whose remembered plan the panel currently holds. */
	private String memoryLoadedFor;

	private void saveOrClear(String key, String value)
	{
		if (value == null || value.isEmpty())
		{
			configManager.unsetRSProfileConfiguration(CONFIG_GROUP, key);
		}
		else
		{
			configManager.setRSProfileConfiguration(CONFIG_GROUP, key, value);
		}
	}

	/** Another account has logged in: what was known about the last one's items goes. */
	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		lastLevels.clear();
		memoryLoadedFor = null;
		itemTracker.load();
		ticksSinceRefresh = REFRESH_INTERVAL_TICKS;
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		ticksSinceRefresh++;
		if (ticksSinceRefresh >= REFRESH_INTERVAL_TICKS)
		{
			ticksSinceRefresh = 0;
			refresh();
		}
	}

	/**
	 * Rebuilds PlayerState from the live client (must run on the client
	 * thread) then hands it to the suggestion engine off-thread and pushes
	 * results to the Swing panel.
	 */
	private void refresh()
	{
		clientThread.invoke(() ->
		{
			// No Hitpoints xp means the levels have not come in yet - a real
			// account starts with 1,154. A snapshot now would say level 1 in
			// everything, and a plan made from it starts at "1 to 30". Their
			// arrival asks for a refresh of its own.
			if (client.getSkillExperience(Skill.HITPOINTS) == 0)
			{
				return;
			}
			PlayerState state = buildPlayerState();
			latestState = state;

			// Once per account: the plan they had open last time.
			String account = configManager.getRSProfileKey();
			final boolean restore = account != null && !account.equals(memoryLoadedFor);
			final String lastGoal = restore
				? configManager.getRSProfileConfiguration(CONFIG_GROUP, LAST_GOAL_KEY) : null;
			final String lastChoices = restore
				? configManager.getRSProfileConfiguration(CONFIG_GROUP, LAST_CHOICES_KEY) : null;
			final String activeGoal = restore
				? configManager.getRSProfileConfiguration(CONFIG_GROUP, ACTIVE_GOAL_KEY) : null;
			if (restore)
			{
				memoryLoadedFor = account;
			}

			// Kill counts by activity id, which is what the panel looks them up by.
			final Map<String, Integer> killCounts = new HashMap<>();
			for (Activity activity : activityDatabase.getAllActivities())
			{
				int kc = state.getBossKillCount(activity.getName());
				if (kc > 0)
				{
					killCounts.put(activity.getId(), kc);
				}
			}

			// An owned item counts in any of its forms: a charged trident is still
			// the trident the setup names, and a degraded Barrows helm is still
			// the helm.
			final Set<Integer> owned = new java.util.HashSet<>();
			for (int id : state.getOwnedItemIds())
			{
				owned.add(net.runelite.client.game.ItemVariationMapping.map(id));
			}

			final Set<String> started = new java.util.HashSet<>(state.getStartedQuests());

			SwingUtilities.invokeLater(() ->
			{
				if (restore)
				{
					panel.restorePlan(lastGoal, lastChoices);
					panel.restoreActive(activeGoal);
				}
				panel.setAccount(state.isIronman(), state.isFreeToPlay());
				panel.setStartedQuests(started);
				panel.setOwned(owned, state.isBankSnapshotAvailable());
				panel.setKillCounts(killCounts);
				panel.setSlayerTask(state.getSlayerTask(), state.getSlayerTaskRemaining(),
					state.getSlayerTaskAssigned());
				Set<Activity.Category> hidden = hiddenCategories();
				// Before the suggestions, because this can rebuild a rendered
				// plan and the update below repaints around it.
				Set<String> finished = new java.util.HashSet<>();
				for (Activity activity : activityDatabase.getAllActivities())
				{
					if (com.nowwhat.engine.RequirementEvaluator.isAlreadyDone(activity, state))
					{
						finished.add(activity.getName());
					}
				}
				panel.setProgress(state.getSkillLevels(), finished);
				boolean hideWilderness = !config.showWilderness();
				List<Activity> almost = suggestionEngine.getAlmostAvailable(
					activityDatabase.getAllActivities(), state, hidden, hideWilderness);
				Map<String, String> missing = new HashMap<>();
				for (Activity activity : almost)
				{
					missing.put(activity.getId(), suggestionEngine.whatIsMissing(activity, state));
				}
				panel.update(
					suggestionEngine.getAvailableNow(activityDatabase.getAllActivities(), state, hidden,
						hideWilderness),
					almost, missing
				);
			});
		});
	}

	/**
	 * The categories the player has switched off in settings.
	 * <p>
	 * Only the four categories with a switch can appear here. MINIGAME,
	 * SKILLING, COMBAT_ACHIEVEMENT and CLUE_SCROLL have no setting of their
	 * own, so they are never hidden - adding a switch is what would change
	 * that, not adding a category.
	 */
	private Set<Activity.Category> hiddenCategories()
	{
		Set<Activity.Category> hidden = EnumSet.noneOf(Activity.Category.class);
		if (!config.showQuests())
		{
			hidden.add(Activity.Category.QUEST);
		}
		if (!config.showDiaries())
		{
			hidden.add(Activity.Category.DIARY);
		}
		if (!config.showPvm())
		{
			hidden.add(Activity.Category.PVM);
		}
		if (!config.showCollectionLog())
		{
			hidden.add(Activity.Category.COLLECTION_LOG);
		}
		return hidden;
	}

	private PlayerState buildPlayerState()
	{
		PlayerState state = new PlayerState();

		for (Skill skill : Skill.values())
		{
			// Skill.OVERALL is deprecated but still returned by values(); compare by
			// name so this keeps working if it is eventually dropped from the enum.
			if ("OVERALL".equals(skill.name()))
			{
				continue;
			}
			state.setSkillLevel(skill.name(), client.getRealSkillLevel(skill));
			// The xp too, not just the level: a total level plan compares the
			// cost of the next level in one skill against the next level in
			// another, and "level 62" is anywhere from the start of the bracket
			// to one xp short of the end of it.
			state.setSkillXp(skill.name(), client.getSkillExperience(skill));
		}

		for (Quest quest : Quest.values())
		{
			net.runelite.api.QuestState questState = quest.getState(client);
			if (questState == net.runelite.api.QuestState.FINISHED)
			{
				state.addCompletedQuest(quest.getName());
			}
			else if (questState == net.runelite.api.QuestState.IN_PROGRESS)
			{
				state.addStartedQuest(quest.getName());
			}
		}

		// The Quest enum doesn't expose each quest's reward QP, so an earlier
		// version gave up and left this at 0 - which silently made every
		// QUEST_POINTS requirement permanently unmet. The game already tracks the
		// running total in a varp; just read it.
		state.setQuestPoints(client.getVarpValue(VarPlayerID.QP));

		if (client.getLocalPlayer() != null)
		{
			state.setCombatLevel(client.getLocalPlayer().getCombatLevel());
		}

		diaryTracker.readInto(client, state);
		combatAchievementTracker.readInto(client, state);
		// Read here as well as on change. The change events for what is carried
		// and worn can arrive before the account they belong to is known, and
		// are then dropped with the last account's items; the client still has
		// both, so asking it is always right.
		itemTracker.load();
		itemTracker.onContainerChanged(InventoryID.INV, client.getItemContainer(InventoryID.INV));
		itemTracker.onContainerChanged(InventoryID.WORN, client.getItemContainer(InventoryID.WORN));
		itemTracker.writeInto(state);
		// The collection log itself is only readable while it is open; what the
		// player owns is known now, and owning the item proves the slot.
		collectionLog.applyOwned(state, net.runelite.client.game.ItemVariationMapping::map);
		// And what the log itself has told us, on any earlier day: that covers
		// the whip that was sold and the pet left in the house.
		collectionLog.apply(
			configManager.getRSProfileConfiguration(CONFIG_GROUP, COLLECTION_LOG_KEY), state);

		readKillCounts(state);
		readSlayerTask(state);
		readAccountType(state);

		return state;
	}

	/**
	 * Kill counts, from what RuneLite's Chat Commands plugin has already saved
	 * for this account. Read-only, and nothing is recorded for a fight it has
	 * never seen a kill message for - see {@link KillCounts}.
	 */
	private void readKillCounts(PlayerState state)
	{
		for (Activity activity : activityDatabase.getAllActivities())
		{
			Activity.Category category = activity.getCategory();
			if (category != Activity.Category.PVM && category != Activity.Category.MINIGAME)
			{
				continue;
			}
			int kc = KillCounts.lookUp(activity.getName(), key ->
				configManager.getRSProfileConfiguration(KillCounts.CONFIG_GROUP, key, int.class));
			if (kc > 0)
			{
				state.setBossKillCount(activity.getName(), kc);
			}
		}
	}

	/**
	 * Whether this is an ironman and whether it has membership, both read from
	 * the game so there is no setting to get wrong. Any ironman value above
	 * zero is some kind of ironman, group ones included, and none of them can
	 * use the Grand Exchange. An account counts as free only with no membership
	 * days left and on a free world: either one alone is not proof.
	 */
	private void readAccountType(PlayerState state)
	{
		try
		{
			state.setIronman(client.getVarbitValue(VarbitID.IRONMAN) > 0);
			boolean membersWorld = client.getWorldType().contains(net.runelite.api.WorldType.MEMBERS);
			state.setFreeToPlay(!membersWorld && client.getVarpValue(VarPlayerID.ACCOUNT_CREDIT) <= 0);
		}
		catch (RuntimeException e)
		{
			log.debug("Could not read the account type", e);
		}
	}

	/** The game's id for "a boss", where the boss itself is named in a second value. */
	private static final int SLAYER_BOSS_TASK = 98;

	/**
	 * The assigned Slayer task, read the way RuneLite's own Slayer plugin reads
	 * it: how many are left, which task, and the task's name out of the game's
	 * own table. Client thread only. Any failure means "no task known", which
	 * costs the panel one card and nothing else.
	 */
	private void readSlayerTask(PlayerState state)
	{
		try
		{
			int remaining = client.getVarpValue(VarPlayerID.SLAYER_COUNT);
			if (remaining <= 0)
			{
				return;
			}
			int taskId = client.getVarpValue(VarPlayerID.SLAYER_TARGET);
			int row;
			if (taskId == SLAYER_BOSS_TASK)
			{
				List<Integer> rows = client.getDBRowsByValue(DBTableID.SlayerTaskSublist.ID,
					DBTableID.SlayerTaskSublist.COL_TASK_SUBTABLE_ID, 0,
					client.getVarbitValue(VarbitID.SLAYER_TARGET_BOSSID));
				if (rows.isEmpty())
				{
					return;
				}
				row = (Integer) client.getDBTableField(rows.get(0),
					DBTableID.SlayerTaskSublist.COL_TASK, 0)[0];
			}
			else
			{
				List<Integer> rows = client.getDBRowsByValue(DBTableID.SlayerTask.ID,
					DBTableID.SlayerTask.COL_ID, 0, taskId);
				if (rows.isEmpty())
				{
					return;
				}
				row = rows.get(0);
			}
			String name = (String) client.getDBTableField(row,
				DBTableID.SlayerTask.COL_NAME_UPPERCASE, 0)[0];
			state.setSlayerTask(name, remaining, client.getVarpValue(VarPlayerID.SLAYER_COUNT_ORIGINAL));
		}
		catch (RuntimeException e)
		{
			log.debug("Could not read the Slayer task", e);
		}
	}

	/**
	 * Called from the panel (EDT) when the user sets a skill/item/activity
	 * goal and asks for a path. Uses the cached snapshot from the last
	 * refresh rather than touching the client thread synchronously from a
	 * UI click.
	 */
	private Path resolvePath(Goal goal)
	{
		return pathPlanner.plan(goal, latestState);
	}
}
