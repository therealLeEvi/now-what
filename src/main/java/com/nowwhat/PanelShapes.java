package com.nowwhat;

import static com.nowwhat.PanelStyle.*;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;

/**
 * The rounded pieces the panel is built from: cards, clickable rows, buttons,
 * tags and the tile an icon sits on.
 * <p>
 * Everything clickable here is a real button rather than a label with a mouse
 * listener, so it can be reached and pressed from the keyboard.
 */
final class PanelShapes
{
	private static final int CARD_ARC = 14;
	private static final int BUTTON_ARC = 12;

	private PanelShapes()
	{
	}

	static void fill(Graphics g, Component c, Color color, int arc)
	{
		Graphics2D g2 = (Graphics2D) g.create();
		g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g2.setColor(color);
		g2.fillRoundRect(0, 0, c.getWidth(), c.getHeight(), arc, arc);
		g2.dispose();
	}

	private static Color lighter(Color color, int by)
	{
		return new Color(Math.min(255, color.getRed() + by), Math.min(255, color.getGreen() + by),
			Math.min(255, color.getBlue() + by));
	}

	/** The fill for a button's state: lifted under the mouse or keyboard focus. */
	private static Color stateFill(AbstractButton button, Color base)
	{
		if (button.getModel().isPressed())
		{
			return lighter(base, 22);
		}
		return button.getModel().isRollover() || button.isFocusOwner() ? lighter(base, 12) : base;
	}

	/** Takes the platform's own drawing off a button, leaving its behaviour. */
	private static void bare(AbstractButton button)
	{
		button.setContentAreaFilled(false);
		button.setBorderPainted(false);
		button.setFocusPainted(false);
		button.setOpaque(false);
		button.setRolloverEnabled(true);
		button.setCursor(new Cursor(Cursor.HAND_CURSOR));
		button.setAlignmentX(Component.LEFT_ALIGNMENT);
	}

	/** A rounded card, stacked top to bottom, as tall as what is in it. */
	static JPanel card()
	{
		JPanel card = new JPanel()
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				fill(g, this, CARD, CARD_ARC);
			}

			@Override
			public Dimension getMaximumSize()
			{
				return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
			}
		};
		card.setOpaque(false);
		card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
		card.setAlignmentX(Component.LEFT_ALIGNMENT);
		card.setBorder(new EmptyBorder(CARD_PAD, CARD_PAD, CARD_PAD, CARD_PAD));
		return card;
	}

	/** An icon centred on a lighter square; several skill icons are nearly black. */
	static JComponent tile(Icon icon, int size)
	{
		JLabel tile = new JLabel(icon, JLabel.CENTER)
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				fill(g, this, TILE, 10);
				super.paintComponent(g);
			}
		};
		tile.setForeground(PRIMARY);
		Dimension square = new Dimension(size, size);
		tile.setPreferredSize(square);
		tile.setMinimumSize(square);
		tile.setMaximumSize(square);
		return tile;
	}

	/** A full-width button. The main one on a screen is solid; any other is not. */
	static JButton button(String text, Icon icon, boolean main, Runnable action)
	{
		Color base = main ? ACCENT : RAISED;
		JButton button = new JButton(text, icon)
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				fill(g, this, stateFill(this, base), BUTTON_ARC);
				super.paintComponent(g);
			}
		};
		bare(button);
		button.setForeground(main ? ON_ACCENT : PRIMARY);
		button.setFont(STEP_TITLE_FONT);
		button.setIconTextGap(7);
		button.setPreferredSize(new Dimension(80, 34));
		button.setMinimumSize(new Dimension(40, 34));
		button.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
		button.addActionListener(e -> action.run());
		return button;
	}

	/** A button that is only an icon, with its purpose as the tooltip and spoken name. */
	static JButton iconButton(Icon icon, String purpose, Runnable action)
	{
		JButton button = new JButton(icon)
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				if (getModel().isRollover() || isFocusOwner())
				{
					fill(g, this, RAISED, BUTTON_ARC);
				}
				super.paintComponent(g);
			}
		};
		bare(button);
		button.setForeground(SUBTLE);
		button.setToolTipText(purpose);
		button.getAccessibleContext().setAccessibleName(purpose);
		Dimension square = new Dimension(24, 24);
		button.setPreferredSize(square);
		button.setMinimumSize(square);
		button.setMaximumSize(square);
		button.addActionListener(e -> action.run());
		return button;
	}

	/**
	 * A clickable row: an icon, a title over a line of detail, and an arrow.
	 *
	 * @param textWidth how wide the two lines may be before they wrap
	 */
	static JButton row(Icon icon, String title, String detail, Icon arrow, int textWidth,
		Runnable action)
	{
		return row(icon, title, java.util.Collections.singletonList(detail), null, arrow, textWidth, action);
	}

	/** @param done how far along it is, from 0 to 1, drawn as a bar; null for no bar */
	static JButton row(Icon icon, String title, List<String> details, Double done, Icon arrow,
		int textWidth, Runnable action)
	{
		JButton row = framed(title + ". " + String.join(". ", details), action);
		row.setLayout(new BorderLayout(9, 0));

		JPanel lines = new JPanel();
		lines.setOpaque(false);
		lines.setLayout(new BoxLayout(lines, BoxLayout.Y_AXIS));
		lines.setBorder(new EmptyBorder(8, 0, 8, 0));
		lines.add(Box.createVerticalGlue());
		lines.add(text(title, STEP_TITLE_FONT, PRIMARY, textWidth));
		for (String detail : details)
		{
			lines.add(text(detail, SMALL_FONT, SUBTLE, textWidth));
		}
		if (done != null)
		{
			below(lines, 6, progress(done));
		}
		lines.add(Box.createVerticalGlue());

		row.add(centred(tile(icon, 32), 8, 0), BorderLayout.WEST);
		row.add(lines, BorderLayout.CENTER);
		JLabel pointer = new JLabel(arrow);
		pointer.setForeground(SUBTLE);
		pointer.setBorder(new EmptyBorder(0, 0, 0, 8));
		row.add(pointer, BorderLayout.EAST);
		return row;
	}

	/** A card that is one big button, sized by the labels laid out inside it. */
	private static JButton framed(String spokenName, Runnable action)
	{
		JButton row = new JButton()
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				fill(g, this, stateFill(this, CARD), CARD_ARC);
			}

			// A button sizes itself by its own text and icon. This one has
			// neither: it is a frame around the labels laid out inside it.
			@Override
			public Dimension getPreferredSize()
			{
				return getLayout().preferredLayoutSize(this);
			}

			@Override
			public Dimension getMinimumSize()
			{
				return getPreferredSize();
			}

			@Override
			public Dimension getMaximumSize()
			{
				return new Dimension(Integer.MAX_VALUE, getPreferredSize().height);
			}
		};
		bare(row);
		// The theme's button border takes its space whether or not it is painted.
		row.setBorder(new EmptyBorder(0, 0, 0, 0));
		row.getAccessibleContext().setAccessibleName(spokenName);
		row.addActionListener(e -> action.run());
		return row;
	}

	/** Holds a fixed-size piece in the middle of however tall its row turns out. */
	static JPanel centred(Component child, int left, int right)
	{
		JPanel holder = new JPanel(new java.awt.GridBagLayout());
		holder.setOpaque(false);
		holder.setBorder(new EmptyBorder(8, left, 8, right));
		holder.add(child);
		return holder;
	}

	/**
	 * Wrapped text with no tooltip. A tooltip gives a label its own mouse
	 * listener, which would swallow the click meant for the row around it.
	 */
	static JLabel text(String words, java.awt.Font font, Color color, int width)
	{
		String safe = words.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
		JLabel label = new JLabel();
		label.setFont(font);
		label.setForeground(color);
		// One line stays plain: the HTML renderer is only worth it for wrapping.
		label.setText(label.getFontMetrics(font).stringWidth(words) <= width
			? words : wrapped(safe, width));
		label.setAlignmentX(Component.LEFT_ALIGNMENT);
		return label;
	}

	/** A small rounded fact: "230K xp/hr", "Nearly AFK". */
	static JLabel tag(String words, Color color)
	{
		JLabel tag = new JLabel(words)
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				fill(g, this, RAISED, getHeight());
				super.paintComponent(g);
			}
		};
		tag.setFont(SMALL_FONT);
		tag.setForeground(color);
		tag.setBorder(new EmptyBorder(1, 7, 2, 7));
		return tag;
	}

	/** A square way in to one kind of thing: its picture, its name and how many there are. */
	static JButton tileButton(Icon icon, String name, String count, Runnable action)
	{
		JButton tile = framed(name, action);
		tile.setLayout(new BorderLayout(0, 6));
		tile.setBorder(new EmptyBorder(9, 10, 8, 10));
		JLabel picture = new JLabel(icon, JLabel.LEFT);
		picture.setForeground(PRIMARY);
		picture.setPreferredSize(new Dimension(24, 24));
		tile.add(picture, BorderLayout.NORTH);
		JPanel words = new JPanel(new BorderLayout(4, 0));
		words.setOpaque(false);
		words.add(text(name, STEP_TITLE_FONT, PRIMARY, 200), BorderLayout.CENTER);
		words.add(text(count, SMALL_FONT, SUBTLE, 200), BorderLayout.EAST);
		tile.add(words, BorderLayout.CENTER);
		return tile;
	}

	/** One skill as the game's skill tab shows it: icon and level, named on hover. */
	static JButton skillButton(Icon icon, String level, String name, Runnable action)
	{
		JButton button = framed(name, action);
		button.setToolTipText(name);
		button.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.CENTER, 6, 0));
		button.setBorder(new EmptyBorder(5, 0, 4, 0));
		JLabel picture = new JLabel(icon);
		picture.setPreferredSize(new Dimension(25, 25));
		button.add(picture);
		if (!level.isEmpty())
		{
			JLabel at = text(level, STEP_TITLE_FONT, PRIMARY, 60);
			at.setPreferredSize(new Dimension(20, 25));
			button.add(at);
		}
		return button;
	}

	/** One of a few choices in a row, filled when it is the one in force. */
	static JButton chip(String name, boolean on, Runnable action)
	{
		JButton chip = new JButton(name)
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				fill(g, this, stateFill(this, on ? ACCENT : CARD), getHeight());
				super.paintComponent(g);
			}
		};
		bare(chip);
		chip.setBorder(new EmptyBorder(4, 9, 5, 9));
		chip.setFont(SMALL_FONT);
		chip.setForeground(on ? ON_ACCENT : PRIMARY);
		Dimension size = chip.getPreferredSize();
		chip.setMinimumSize(size);
		chip.setMaximumSize(size);
		chip.addActionListener(e -> action.run());
		return chip;
	}

	/** A few pages of one thing, side by side, the open one raised. */
	static JPanel segments(List<String> names, int open, java.util.function.IntConsumer choose)
	{
		JPanel bar = new JPanel(new java.awt.GridLayout(1, 0, 2, 0))
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				fill(g, this, BAR, CARD_ARC);
			}
		};
		bar.setOpaque(false);
		bar.setBorder(new EmptyBorder(3, 3, 3, 3));
		for (int i = 0; i < names.size(); i++)
		{
			final int at = i;
			JButton segment = new JButton(names.get(i))
			{
				@Override
				protected void paintComponent(Graphics g)
				{
					if (at == open || getModel().isRollover() || isFocusOwner())
					{
						fill(g, this, at == open ? RAISED : CARD, BUTTON_ARC);
					}
					super.paintComponent(g);
				}
			};
			bare(segment);
			segment.setMargin(new java.awt.Insets(0, 0, 0, 0));
			segment.setFont(STEP_TITLE_FONT);
			segment.setForeground(at == open ? PRIMARY : SUBTLE);
			segment.setPreferredSize(new Dimension(40, 26));
			segment.addActionListener(e -> choose.accept(at));
			bar.add(segment);
		}
		return bar;
	}

	/** Where a step stands on the timeline. */
	enum Mark
	{
		DONE, NOW, LATER, GOAL
	}

	/** Room for the line and its dots down the left of a plan. */
	static final int RAIL = 24;

	/** One step of a plan: a mark on a line running down to the next one. */
	static JPanel timelineStep(Mark mark, boolean last)
	{
		JPanel step = new JPanel()
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				Graphics2D g2 = (Graphics2D) g.create();
				g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
				if (!last)
				{
					g2.setColor(mark == Mark.DONE ? CHOSEN.darker() : RAISED);
					g2.fillRect(7, 21, 2, Math.max(0, getHeight() - 21));
				}
				g2.setStroke(new java.awt.BasicStroke(2f));
				switch (mark)
				{
					case DONE:
						g2.setColor(CHOSEN);
						g2.fillOval(1, 3, 14, 14);
						g2.setColor(BACKGROUND);
						g2.draw(new java.awt.geom.Line2D.Double(4.8, 10.2, 7.2, 12.6));
						g2.draw(new java.awt.geom.Line2D.Double(7.2, 12.6, 11.6, 7.8));
						break;
					case NOW:
						g2.setColor(ACCENT);
						g2.drawOval(2, 4, 12, 12);
						g2.fillOval(5, 7, 6, 6);
						break;
					case GOAL:
						setForeground(ACCENT);
						PanelIcons.glyph(PanelIcons.Glyph.GOAL, 16).paintIcon(this, g2, 0, 2);
						break;
					default:
						g2.setColor(TILE);
						g2.drawOval(2, 4, 12, 12);
						break;
				}
				g2.dispose();
			}
		};
		step.setOpaque(false);
		step.setLayout(new BoxLayout(step, BoxLayout.Y_AXIS));
		step.setBorder(new EmptyBorder(0, RAIL, last ? 4 : 16, 0));
		return step;
	}

	/** Lays small pieces side by side, starting a new line when one runs out. */
	static JPanel flow(List<? extends JComponent> pieces, int width)
	{
		JPanel lines = new JPanel();
		lines.setOpaque(false);
		lines.setLayout(new BoxLayout(lines, BoxLayout.Y_AXIS));
		lines.setAlignmentX(Component.LEFT_ALIGNMENT);
		JPanel line = null;
		int used = 0;
		for (JComponent piece : pieces)
		{
			int want = piece.getPreferredSize().width;
			if (line == null || used + 4 + want > width)
			{
				if (line != null)
				{
					lines.add(Box.createVerticalStrut(4));
				}
				line = new JPanel();
				line.setOpaque(false);
				line.setLayout(new BoxLayout(line, BoxLayout.X_AXIS));
				line.setAlignmentX(Component.LEFT_ALIGNMENT);
				lines.add(line);
				used = 0;
			}
			else
			{
				line.add(Box.createHorizontalStrut(4));
				used += 4;
			}
			line.add(piece);
			used += want;
		}
		return lines;
	}

	/** How far along something is, from 0 to 1. */
	static JComponent progress(double done)
	{
		JComponent bar = new JComponent()
		{
			@Override
			protected void paintComponent(Graphics g)
			{
				fill(g, this, RAISED, getHeight());
				Graphics2D g2 = (Graphics2D) g.create();
				g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
					RenderingHints.VALUE_ANTIALIAS_ON);
				g2.setColor(ACCENT);
				// Never shorter than it is tall, so the first level shows at all.
				int width = (int) Math.round(getWidth() * Math.max(0, Math.min(1, done)));
				g2.fillRoundRect(0, 0, Math.max(getHeight(), width), getHeight(),
					getHeight(), getHeight());
				g2.dispose();
			}
		};
		bar.setPreferredSize(new Dimension(40, 6));
		bar.setMinimumSize(new Dimension(40, 6));
		bar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 6));
		bar.setAlignmentX(Component.LEFT_ALIGNMENT);
		return bar;
	}

	/** Adds a child to a top-to-bottom container with a gap above it. */
	static void below(Container parent, int gap, Component child)
	{
		if (gap > 0)
		{
			parent.add(Box.createVerticalStrut(gap));
		}
		parent.add(child);
	}
}
