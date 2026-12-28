package com.nowwhat;

import static com.nowwhat.PanelStyle.*;

import com.nowwhat.data.NameSearch;
import com.nowwhat.model.Activity;
import com.nowwhat.model.Goal;
import com.nowwhat.model.ItemSource;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Choosing a goal: one search over everything, and tiles for browsing by kind.
 * <p>
 * This was six forms down one page, each with its own box and its own "Plan
 * path" button, so a player had to know which kind of thing Vorkath is before
 * they could type its name. Now there is one box, and picking a boss or a quest
 * plans it at once. Only a goal that needs a number (a level, how many of an
 * item) asks one more question.
 */
class GoalView
{
	/** What picking something does, which belongs to the panel. */
	interface Actions
	{
		void open(Goal goal);

		void open(Activity activity);

		/** Called after a redraw; {@code moved} when it is a different page. */
		void redrawn(boolean moved);
	}

	/** The kinds of goal, each a page of its own. */
	enum Kind
	{
		BOSSES("Bosses", Activity.Category.PVM),
		QUESTS("Quests", Activity.Category.QUEST),
		SKILLS("Skills", null),
		ITEMS("Items", null),
		DIARIES("Diaries", Activity.Category.DIARY),
		MINIGAMES("Minigames", Activity.Category.MINIGAME),
		ALL_SKILLS("All skills", null),
		MORE("More", null),
		SKILLING("Skilling", Activity.Category.SKILLING),
		COMBAT_ACHIEVEMENTS("Combat Achievements", Activity.Category.COMBAT_ACHIEVEMENT),
		COLLECTION_LOG("Collection log", Activity.Category.COLLECTION_LOG),
		CLUES("Clue scrolls", Activity.Category.CLUE_SCROLL);

		final String title;
		private final Activity.Category category;

		Kind(String title, Activity.Category category)
		{
			this.title = title;
			this.category = category;
		}
	}

	private static final Kind[] TILES = {Kind.BOSSES, Kind.QUESTS, Kind.SKILLS, Kind.ITEMS,
		Kind.DIARIES, Kind.MINIGAMES, Kind.ALL_SKILLS, Kind.MORE};
	private static final Kind[] UNDER_MORE = {Kind.SKILLING, Kind.COMBAT_ACHIEVEMENTS,
		Kind.COLLECTION_LOG, Kind.CLUES};

	/** Every skill where the game's own skill tab has it, three to a row. */
	private static final String[] SKILLS = {
		"ATTACK", "HITPOINTS", "MINING", "STRENGTH", "AGILITY", "SMITHING",
		"DEFENCE", "HERBLORE", "FISHING", "RANGED", "THIEVING", "COOKING",
		"PRAYER", "CRAFTING", "FIREMAKING", "MAGIC", "FLETCHING", "WOODCUTTING",
		"RUNECRAFT", "SLAYER", "FARMING", "CONSTRUCTION", "HUNTER", "SAILING"
	};

	/** Beyond this a search needs another letter, not a longer list. */
	private static final int MAX_RESULTS = 40;
	private static final int ROW_HEIGHT = 32;
	/** "99 mining" or "mining 99". */
	private static final Pattern LEVEL_FIRST = Pattern.compile("(\\d{1,2})\\s+(\\D+)");
	private static final Pattern LEVEL_LAST = Pattern.compile("(\\D+?)\\s+(\\d{1,2})");

	/** Something that can be a goal. */
	private static final class Entry
	{
		private final Kind kind;
		private final String name;
		private Activity activity;
		private ItemSource item;
		private String skill;
		/** The level typed along with a skill's name, or 0. */
		private int level;

		private Entry(Kind kind, String name)
		{
			this.kind = kind;
			this.name = name;
		}

		private String getName()
		{
			return name;
		}
	}

	private final PanelKit kit;
	private final Actions actions;
	private final Map<String, Activity> activitiesById;
	private final List<Entry> entries = new ArrayList<>();

	private final JPanel column = tall();
	private final JPanel headingRow = new JPanel(new BorderLayout(6, 0));
	private final JPanel searchRow;
	private static final String HINT = "Vorkath, 99 Mining, fire cape";
	private final HintField field = new HintField(HINT);
	private final JButton clear;
	private final JPanel body = tall();
	/** The matches on screen, when there are any. */
	private JList<Entry> results;

	private Kind kind;
	/** A skill or an item waiting for its number. */
	private Entry picked;

	private final JCheckBox tickManipulation;
	private final JCheckBox countOwned;
	private final JSpinner level = spinner(99, 2, 99);
	private final JSpinner quantity = spinner(1, 1, 10000);
	private final JSpinner baseStats = spinner(70, 2, 99);
	/** From every skill at 1 with Hitpoints at 10, to every skill at 99. */
	private final JSpinner totalLevel = spinner(1500, 33, 2376);

	private Goal last;
	private Map<String, Integer> levels = Collections.emptyMap();
	private Set<String> finished = Collections.emptySet();
	private Set<String> ready = Collections.emptySet();

	GoalView(PanelKit kit, List<Activity> activities, List<ItemSource> items,
		Map<String, Activity> activitiesById, boolean allowTickManipulation, Actions actions)
	{
		this.kit = kit;
		this.actions = actions;
		this.activitiesById = activitiesById;

		List<Activity> sorted = new ArrayList<>(activities);
		sorted.sort(Comparator.comparing(NowWhatPanel::listKey));
		for (Kind of : Kind.values())
		{
			if (of == Kind.SKILLS)
			{
				for (String skill : SKILLS)
				{
					Entry entry = new Entry(of, titleCase(skill));
					entry.skill = skill;
					entries.add(entry);
				}
			}
			else if (of == Kind.ITEMS)
			{
				List<ItemSource> named = new ArrayList<>(items);
				named.sort(Comparator.comparing(ItemSource::getDisplayName));
				for (ItemSource item : named)
				{
					Entry entry = new Entry(of, item.getDisplayName());
					entry.item = item;
					entries.add(entry);
				}
			}
			else if (of.category != null)
			{
				for (Activity activity : sorted)
				{
					if (activity.getCategory() == of.category)
					{
						Entry entry = new Entry(of, activity.getName());
						entry.activity = activity;
						entries.add(entry);
					}
				}
			}
		}

		tickManipulation = checkbox("Use tick-manipulation methods",
			"<html>On: shows tick-manipulation methods (falls back to normal methods only where none are recorded).<br>"
				+ "Off: shows only normal methods, never tick-manipulation.<br>"
				+ "Either way you see one intensity, not both mixed together.</html>");
		tickManipulation.setSelected(allowTickManipulation);
		countOwned = checkbox("Count what I already own",
			"<html>On: plans only what is missing from your bank, inventory and gear.<br>"
				+ "Off: plans the full route as if you had none, for when you are after another.</html>");
		countOwned.setSelected(true);
		// Plain digits. The default editor groups by locale, so 1500 renders as
		// "1.500" for anyone in Europe, which reads as one and a half.
		totalLevel.setEditor(new JSpinner.NumberEditor(totalLevel, "0"));
		fit(totalLevel);

		headingRow.setOpaque(false);
		headingRow.setAlignmentX(Component.LEFT_ALIGNMENT);
		clear = PanelShapes.iconButton(PanelIcons.glyph(PanelIcons.Glyph.CLOSE, 10), "Clear the search",
			() -> field.setText(""));
		searchRow = searchRow();
		listen();

		column.add(headingRow);
		column.add(searchRow);
		column.add(body);
		render();
	}

	JPanel container()
	{
		return column;
	}

	boolean allowsTickManipulation()
	{
		return tickManipulation.isSelected();
	}

	/** The plan last open, offered again under the tiles. */
	void setLast(Goal goal)
	{
		last = goal;
		if (atStart())
		{
			render();
		}
	}

	/** Where the player stands, for the marks beside each name. */
	void setProgress(Map<String, Integer> levels, Set<String> finished)
	{
		boolean changed = !levels.equals(this.levels);
		this.levels = levels;
		this.finished = finished;
		if (changed && kind == Kind.SKILLS && picked == null && field.getText().trim().isEmpty())
		{
			render();
		}
		column.repaint();
	}

	void setAvailable(List<Activity> available)
	{
		Set<String> ids = new HashSet<>();
		for (Activity activity : available)
		{
			ids.add(activity.getId());
		}
		ready = ids;
		column.repaint();
	}

	/** Back to the tiles with nothing typed. */
	void start()
	{
		show(null);
	}

	private boolean atStart()
	{
		return kind == null && picked == null && field.getText().trim().isEmpty();
	}

	private void show(Kind next)
	{
		picked = null;
		kind = next;
		if (!field.getText().isEmpty())
		{
			field.setText("");
		}
		render();
		actions.redrawn(true);
	}

	private void back()
	{
		if (picked != null)
		{
			// The search or the list it was picked from is still there.
			picked = null;
			render();
			actions.redrawn(true);
			return;
		}
		boolean underMore = java.util.Arrays.asList(UNDER_MORE).contains(kind);
		show(underMore ? Kind.MORE : null);
	}

	private void choose(Entry entry)
	{
		if (entry.activity != null)
		{
			actions.open(entry.activity);
		}
		else if (entry.level > 0)
		{
			actions.open(Goal.skillLevel(entry.skill, entry.level, allowsTickManipulation()));
		}
		else
		{
			picked = entry;
			quantity.setValue(1);
			render();
			actions.redrawn(true);
		}
	}

	private void render()
	{
		String query = field.getText().trim();
		boolean asking = picked != null || kind == Kind.ALL_SKILLS;
		heading(picked != null ? picked.name : kind != null ? kind.title : "What are you after?",
			picked != null || kind != null);
		searchRow.setVisible(!asking);
		clear.setVisible(!query.isEmpty());
		field.hint = kind == null || kind == Kind.MORE ? HINT
			: "Search " + of(kind).size() + " " + kind.title.toLowerCase(Locale.ROOT);

		results = null;
		body.removeAll();
		body.setBorder(new EmptyBorder(asking ? 0 : 10, 0, 0, 0));
		if (picked != null)
		{
			body.add(picked.skill != null ? levelCard() : itemCard());
		}
		else if (kind == Kind.ALL_SKILLS)
		{
			allSkills();
		}
		else if (!query.isEmpty())
		{
			list(search(query));
		}
		else if (kind == null)
		{
			tiles();
		}
		else if (kind == Kind.MORE)
		{
			for (Kind under : UNDER_MORE)
			{
				int count = of(under).size();
				if (count > 0)
				{
					PanelShapes.below(body, body.getComponentCount() == 0 ? 0 : 6,
						PanelShapes.row(iconFor(under), under.title, count + " to pick from",
							PanelIcons.glyph(PanelIcons.Glyph.CHEVRON, 12), kit.wrapWidth(0) - 78,
							() -> show(under)));
				}
			}
		}
		else if (kind == Kind.SKILLS)
		{
			skillGrid();
		}
		else
		{
			list(of(kind));
		}
		column.revalidate();
		column.repaint();
		actions.redrawn(false);
	}

	private void heading(String text, boolean canGoBack)
	{
		headingRow.removeAll();
		int width = kit.wrapWidth(0);
		if (canGoBack)
		{
			headingRow.add(PanelShapes.iconButton(PanelIcons.glyph(PanelIcons.Glyph.CHEVRON_LEFT, 14),
				"Back", this::back), BorderLayout.WEST);
			width -= 30;
		}
		headingRow.add(PanelShapes.text(text, HEADER_FONT, PRIMARY, width), BorderLayout.CENTER);
		headingRow.setBorder(new EmptyBorder(canGoBack ? 10 : 14, 0, canGoBack ? 6 : 10, 0));
		headingRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, headingRow.getPreferredSize().height));
	}

	private List<Entry> of(Kind wanted)
	{
		List<Entry> found = new ArrayList<>();
		for (Entry entry : entries)
		{
			if (entry.kind == wanted)
			{
				found.add(entry);
			}
		}
		return found;
	}

	private List<Entry> search(String query)
	{
		List<Entry> scope = kind == null || kind == Kind.MORE ? entries : of(kind);
		List<Entry> found = new ArrayList<>();
		if (kind == null || kind == Kind.SKILLS)
		{
			found.addAll(levelsTyped(query));
		}
		found.addAll(NameSearch.rank(query, scope, Entry::getName, MAX_RESULTS));
		return found;
	}

	/** "99 min" is a whole goal already, so it is offered as one. */
	private List<Entry> levelsTyped(String query)
	{
		Matcher first = LEVEL_FIRST.matcher(query);
		Matcher after = LEVEL_LAST.matcher(query);
		String name;
		int wanted;
		if (first.matches())
		{
			wanted = Integer.parseInt(first.group(1));
			name = first.group(2);
		}
		else if (after.matches())
		{
			name = after.group(1);
			wanted = Integer.parseInt(after.group(2));
		}
		else
		{
			return Collections.emptyList();
		}
		List<Entry> found = new ArrayList<>();
		if (wanted < 2 || wanted > 99)
		{
			return found;
		}
		for (Entry skill : NameSearch.rank(name, of(Kind.SKILLS), Entry::getName, 3))
		{
			Entry entry = new Entry(Kind.SKILLS, wanted + " " + skill.name);
			entry.skill = skill.skill;
			entry.level = wanted;
			found.add(entry);
		}
		return found;
	}

	private void tiles()
	{
		JPanel grid = new JPanel(new GridLayout(0, 2, 6, 6));
		grid.setOpaque(false);
		grid.setAlignmentX(Component.LEFT_ALIGNMENT);
		for (Kind tile : TILES)
		{
			int count = of(tile).size();
			grid.add(PanelShapes.tileButton(iconFor(tile), tile.title, count == 0 ? "" : "" + count,
				() -> show(tile)));
		}
		grid.setMaximumSize(new Dimension(Integer.MAX_VALUE, grid.getPreferredSize().height));
		body.add(grid);

		if (last != null)
		{
			final Goal goal = last;
			JLabel again = PanelShapes.text("Pick up again", BODY_BOLD, SUBTLE, kit.wrapWidth(0));
			again.setBorder(new EmptyBorder(14, 0, 7, 0));
			body.add(again);
			body.add(PanelShapes.row(PanelIcons.of(goal, activitiesById), goal.getLabel(),
				"Your last plan", PanelIcons.glyph(PanelIcons.Glyph.CHEVRON, 12),
				kit.wrapWidth(0) - 78, () -> actions.open(goal)));
		}
		PanelShapes.below(body, 10, tickManipulation);
	}

	/** The game's skill tab: an icon and the player's level, where they expect it. */
	private void skillGrid()
	{
		JPanel grid = new JPanel(new GridLayout(0, 3, 5, 5));
		grid.setOpaque(false);
		grid.setAlignmentX(Component.LEFT_ALIGNMENT);
		for (Entry entry : of(Kind.SKILLS))
		{
			Integer at = levels.get(entry.skill);
			grid.add(PanelShapes.skillButton(PanelIcons.skill(entry.skill),
				at == null ? "" : at.toString(), entry.name, () -> choose(entry)));
		}
		grid.setMaximumSize(new Dimension(Integer.MAX_VALUE, grid.getPreferredSize().height));
		body.add(grid);
	}

	private JPanel levelCard()
	{
		final String skill = picked.skill;
		Integer at = levels.get(skill);
		JPanel card = PanelShapes.card();
		card.add(question(PanelIcons.skill(skill), at == null ? "Get to level" : "From level " + at + " to",
			level));
		PanelShapes.below(card, 12, PanelShapes.button("Plan path", null, true, () ->
			actions.open(Goal.skillLevel(skill, value(level), allowsTickManipulation()))));
		return card;
	}

	private JPanel itemCard()
	{
		final ItemSource item = picked.item;
		JPanel card = PanelShapes.card();
		card.add(question(iconFor(Kind.ITEMS), "How many", quantity));
		PanelShapes.below(card, 6, countOwned);
		PanelShapes.below(card, 8, PanelShapes.button("Plan path", null, true, () ->
			actions.open(Goal.itemQuantity(item.getId(), value(quantity), item.getDisplayName(),
				allowsTickManipulation(), countOwned.isSelected()))));
		return card;
	}

	/**
	 * A floor under every skill, or a total. "I want 80 in everything" answered
	 * one skill at a time means working out by hand which are short.
	 */
	private void allSkills()
	{
		JPanel floor = PanelShapes.card();
		floor.add(question(PanelIcons.glyph(PanelIcons.Glyph.BARS, 20), "Every skill at least", baseStats));
		PanelShapes.below(floor, 12, PanelShapes.button("Plan path", null, true, () ->
			actions.open(Goal.baseStats(value(baseStats), allowsTickManipulation()))));
		body.add(floor);

		JPanel total = PanelShapes.card();
		total.add(question(PanelIcons.glyph(PanelIcons.Glyph.STAIRS, 20), "A total level of", totalLevel));
		PanelShapes.below(total, 12, PanelShapes.button("Plan path", null, true, () ->
			actions.open(Goal.totalLevel(value(totalLevel), allowsTickManipulation()))));
		PanelShapes.below(body, 8, total);
	}

	/** A picture, a few words, and the number that finishes them. */
	private JPanel question(Icon icon, String words, JSpinner number)
	{
		JPanel row = new JPanel(new BorderLayout(10, 0));
		row.setOpaque(false);
		row.setAlignmentX(Component.LEFT_ALIGNMENT);
		row.add(PanelShapes.tile(icon, 32), BorderLayout.WEST);
		int width = kit.wrapWidth(0) - 2 * CARD_PAD - 52 - number.getPreferredSize().width;
		row.add(PanelShapes.text(words, SMALL_FONT, PRIMARY, width), BorderLayout.CENTER);
		row.add(PanelShapes.centred(number, 0, 0), BorderLayout.EAST);
		row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
		return row;
	}

	private static int value(JSpinner spinner)
	{
		try
		{
			// A number typed but not yet left is still the number meant.
			spinner.commitEdit();
		}
		catch (java.text.ParseException e)
		{
			// Not a number: the last good one stands.
		}
		return (Integer) spinner.getValue();
	}

	private void list(List<Entry> found)
	{
		if (found.isEmpty())
		{
			body.add(PanelShapes.text("Nothing matches that. Try fewer letters.", SMALL_FONT, SUBTLE,
				kit.wrapWidth(0)));
			return;
		}
		DefaultListModel<Entry> model = new DefaultListModel<>();
		for (Entry entry : found)
		{
			model.addElement(entry);
		}
		final JList<Entry> list = new JList<>(model);
		list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
		list.setOpaque(false);
		list.setFixedCellHeight(ROW_HEIGHT);
		// The list takes the width it is given, not that of its longest name.
		// One too long is cut short, and shown in full on hover.
		list.setFixedCellWidth(60);
		list.setCellRenderer(new Row());
		list.setAlignmentX(Component.LEFT_ALIGNMENT);
		list.setMaximumSize(new Dimension(Integer.MAX_VALUE, found.size() * ROW_HEIGHT));
		list.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
		if (!field.getText().trim().isEmpty())
		{
			list.setSelectedIndex(0);
		}
		MouseAdapter mouse = new MouseAdapter()
		{
			@Override
			public void mouseMoved(MouseEvent e)
			{
				list.setSelectedIndex(list.locationToIndex(e.getPoint()));
			}

			@Override
			public void mouseClicked(MouseEvent e)
			{
				int at = list.locationToIndex(e.getPoint());
				if (at >= 0)
				{
					choose(list.getModel().getElementAt(at));
				}
			}
		};
		list.addMouseListener(mouse);
		list.addMouseMotionListener(mouse);
		list.addKeyListener(new KeyAdapter()
		{
			@Override
			public void keyPressed(KeyEvent e)
			{
				if (e.getKeyCode() == KeyEvent.VK_ENTER && list.getSelectedValue() != null)
				{
					choose(list.getSelectedValue());
				}
			}
		});
		results = list;
		body.add(list);
	}

	/** One name in a list: its picture, and whether it is done, ready, or what kind it is. */
	private final class Row extends JPanel implements ListCellRenderer<Entry>
	{
		private final JLabel icon = new JLabel();
		private final JLabel name = new JLabel();
		private final JLabel mark = new JLabel();
		private boolean lit;

		private Row()
		{
			super(new BorderLayout(8, 0));
			setOpaque(false);
			setBorder(new EmptyBorder(0, 8, 0, 8));
			icon.setPreferredSize(new Dimension(20, 20));
			icon.setHorizontalAlignment(JLabel.CENTER);
			icon.setForeground(SUBTLE);
			name.setFont(OPTION_FONT);
			mark.setFont(SMALL_FONT);
			add(icon, BorderLayout.WEST);
			add(name, BorderLayout.CENTER);
			add(mark, BorderLayout.EAST);
		}

		@Override
		public Component getListCellRendererComponent(JList<? extends Entry> list, Entry entry,
			int index, boolean selected, boolean focused)
		{
			lit = selected;
			boolean done = entry.activity != null && finished.contains(entry.name);
			// Among one kind the same picture on every row says nothing.
			icon.setVisible(kind == null || entry.skill != null);
			icon.setIcon(entry.skill != null ? PanelIcons.skill(entry.skill) : iconFor(entry.kind));
			name.setText(entry.name);
			name.setForeground(done ? SUBTLE : PRIMARY);
			boolean can = entry.activity != null && ready.contains(entry.activity.getId());
			mark.setText(done ? "Done" : can ? "Ready" : kind == null ? single(entry.kind) : "");
			mark.setIcon(done ? PanelIcons.glyph(PanelIcons.Glyph.TICK, 12) : null);
			mark.setForeground(can || done ? CHOSEN : SUBTLE);
			setToolTipText(entry.name);
			return this;
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			if (lit)
			{
				PanelShapes.fill(g, this, CARD, 10);
			}
		}
	}

	/** One of a kind, for the end of a line: "Quest". */
	private static String single(Kind kind)
	{
		switch (kind)
		{
			case BOSSES:
				return "Boss";
			case QUESTS:
				return "Quest";
			case SKILLS:
				return "Skill";
			case ITEMS:
				return "Item";
			case DIARIES:
				return "Diary";
			case MINIGAMES:
				return "Minigame";
			case CLUES:
				return "Clue";
			default:
				return "";
		}
	}

	private static Icon iconFor(Kind kind)
	{
		switch (kind)
		{
			case SKILLS:
				return PanelIcons.skill("MINING");
			case ITEMS:
				return PanelIcons.glyph(PanelIcons.Glyph.CHEST, 20);
			case ALL_SKILLS:
				return PanelIcons.glyph(PanelIcons.Glyph.BARS, 20);
			case MORE:
				return PanelIcons.glyph(PanelIcons.Glyph.DOTS, 20);
			default:
				return PanelIcons.of(kind.category, 20);
		}
	}

	private JPanel searchRow()
	{
		JPanel row = new JPanel(new BorderLayout(6, 0))
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				PanelShapes.fill(g, this, field.isFocusOwner() ? ACCENT : RAISED, 12);
				Graphics2D g2 = (Graphics2D) g.create(1, 1, getWidth() - 2, getHeight() - 2);
				g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g2.setColor(BAR);
				g2.fillRoundRect(0, 0, getWidth() - 2, getHeight() - 2, 10, 10);
				g2.dispose();
			}
		};
		row.setOpaque(false);
		row.setAlignmentX(Component.LEFT_ALIGNMENT);
		row.setBorder(new EmptyBorder(0, 10, 0, 5));
		JLabel glass = new JLabel(PanelIcons.glyph(PanelIcons.Glyph.SEARCH, 14));
		glass.setForeground(SUBTLE);
		row.add(glass, BorderLayout.WEST);
		row.add(field, BorderLayout.CENTER);
		row.add(PanelShapes.centred(clear, 0, 0), BorderLayout.EAST);
		row.setPreferredSize(new Dimension(CONTENT_WIDTH, 34));
		row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
		return row;
	}

	private void listen()
	{
		field.setToolTipText("Type a boss, a quest, an item or a level");
		field.getAccessibleContext().setAccessibleName("Search for a goal");
		field.getDocument().addDocumentListener(new DocumentListener()
		{
			@Override
			public void insertUpdate(DocumentEvent e)
			{
				render();
			}

			@Override
			public void removeUpdate(DocumentEvent e)
			{
				render();
			}

			@Override
			public void changedUpdate(DocumentEvent e)
			{
				// Styling only; a plain field has none.
			}
		});
		field.addFocusListener(new java.awt.event.FocusAdapter()
		{
			@Override
			public void focusGained(java.awt.event.FocusEvent e)
			{
				searchRow.repaint();
			}

			@Override
			public void focusLost(java.awt.event.FocusEvent e)
			{
				searchRow.repaint();
			}
		});
		field.addKeyListener(new KeyAdapter()
		{
			@Override
			public void keyPressed(KeyEvent e)
			{
				if (e.getKeyCode() == KeyEvent.VK_ESCAPE)
				{
					field.setText("");
				}
				else if (results == null)
				{
					return;
				}
				else if (e.getKeyCode() == KeyEvent.VK_DOWN || e.getKeyCode() == KeyEvent.VK_UP)
				{
					int by = e.getKeyCode() == KeyEvent.VK_DOWN ? 1 : -1;
					int next = Math.max(0, Math.min(results.getModel().getSize() - 1,
						results.getSelectedIndex() + by));
					results.setSelectedIndex(next);
					results.ensureIndexIsVisible(next);
				}
				else if (e.getKeyCode() == KeyEvent.VK_ENTER && results.getSelectedValue() != null)
				{
					choose(results.getSelectedValue());
				}
				else
				{
					return;
				}
				e.consume();
			}
		});
	}

	/**
	 * A text field with a hint painted into it while it is empty. Painted, not
	 * typed in: hint text put there as real text is a value, and gets searched for.
	 */
	private static final class HintField extends JTextField
	{
		private String hint;

		private HintField(String hint)
		{
			this.hint = hint;
			setOpaque(false);
			setBorder(new EmptyBorder(0, 0, 0, 0));
			setFont(SMALL_FONT);
			setForeground(PRIMARY);
			setCaretColor(PRIMARY);
			setColumns(1);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			super.paintComponent(g);
			if (!getText().isEmpty())
			{
				return;
			}
			Graphics2D g2 = (Graphics2D) g.create();
			g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
			g2.setColor(new Color(0x8E, 0x90, 0x92));
			g2.setFont(getFont());
			FontMetrics metrics = g2.getFontMetrics();
			g2.drawString(hint, 0, (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent());
			g2.dispose();
		}
	}

	/** A top-to-bottom strip that is never taller than what is in it. */
	private static JPanel tall()
	{
		JPanel panel = new JPanel()
		{
			// Asked for on every layout, never fixed: a height set while the
			// list was closed once left the matches six pixels to show in.
			@Override
			public Dimension getMaximumSize()
			{
				return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
			}
		};
		panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
		panel.setOpaque(false);
		panel.setAlignmentX(Component.LEFT_ALIGNMENT);
		return panel;
	}

	private static JCheckBox checkbox(String text, String hint)
	{
		JCheckBox box = new JCheckBox(text);
		box.setOpaque(false);
		box.setForeground(SUBTLE);
		box.setFont(SMALL_FONT);
		box.setFocusPainted(false);
		// The theme draws an empty box in almost the colour of this page.
		box.setIcon(PanelIcons.checkbox(false));
		box.setSelectedIcon(PanelIcons.checkbox(true));
		box.setIconTextGap(7);
		box.setBorder(new EmptyBorder(2, 0, 2, 0));
		box.setCursor(new java.awt.Cursor(java.awt.Cursor.HAND_CURSOR));
		box.setToolTipText(hint);
		box.setAlignmentX(Component.LEFT_ALIGNMENT);
		return box;
	}

	private static JSpinner spinner(int value, int min, int max)
	{
		JSpinner spinner = new JSpinner(new SpinnerNumberModel(value, min, max, 1));
		fit(spinner);
		return spinner;
	}

	/** Makes a spinner wide enough for the largest number it can hold. */
	private static void fit(JSpinner spinner)
	{
		int digits = String.valueOf(((SpinnerNumberModel) spinner.getModel()).getMaximum()).length();
		((JSpinner.DefaultEditor) spinner.getEditor()).getTextField().setColumns(Math.max(2, digits));
		spinner.setPreferredSize(null);
		Dimension want = spinner.getPreferredSize();
		Dimension size = new Dimension(Math.max(56, want.width), want.height);
		spinner.setPreferredSize(size);
		spinner.setMinimumSize(size);
		spinner.setMaximumSize(size);
	}

	/** HUNTER as a player would write it. */
	static String titleCase(String skill)
	{
		return skill.substring(0, 1).toUpperCase(Locale.ROOT) + skill.substring(1).toLowerCase(Locale.ROOT);
	}
}
