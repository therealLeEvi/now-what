package com.nowwhat;

import com.nowwhat.model.Activity;
import com.nowwhat.model.Goal;
import java.awt.BasicStroke;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;

/**
 * The panel's pictures: the game's skill icons, which RuneLite ships, and a
 * handful of line drawings for things that have no skill.
 * <p>
 * The drawings are code rather than image files so they stay sharp on a scaled
 * display and take whatever colour the component they sit in is using.
 */
final class PanelIcons
{
	private static final SkillIconManager SKILLS = new SkillIconManager();
	private static final Map<String, Icon> SKILL_ICONS = new HashMap<>();

	private PanelIcons()
	{
	}

	/** Drawn on a 16 by 16 grid. "M" starts a line and "L" continues it. */
	enum Glyph
	{
		NOW("M8 2 L8 5 M8 11 L8 14 M2 8 L5 8 M11 8 L14 8 M7 7 L9 7 L9 9 L7 9 L7 7"),
		GOAL("M4 14 L4 2.5 L12 2.5 L10 5.5 L12 8.5 L4 8.5"),
		DICE("M3 3 L13 3 L13 13 L3 13 L3 3 M6 6 L6 6.01 M10 6 L10 6.01 M8 8 L8 8.01 "
			+ "M6 10 L6 10.01 M10 10 L10 10.01"),
		STAIRS("M2.5 13 L5.5 13 L5.5 10 L8.5 10 L8.5 7 L11.5 7 L11.5 4 L14 4"),
		CHEVRON("M6 3.5 L10.5 8 L6 12.5"),
		CHEVRON_DOWN("M3.5 6 L8 10.5 L12.5 6"),
		CLOSE("M4.5 4.5 L11.5 11.5 M11.5 4.5 L4.5 11.5"),
		QUEST("M8 1.5 L9.7 6.3 L14.5 8 L9.7 9.7 L8 14.5 L6.3 9.7 L1.5 8 L6.3 6.3 L8 1.5"),
		TICK("M3.5 8.5 L6.5 11.5 L12.5 4.5"),
		CHEVRON_LEFT("M10 3.5 L5.5 8 L10 12.5"),
		SEARCH("M11.2 7 L10 10 L7 11.2 L4 10 L2.8 7 L4 4 L7 2.8 L10 4 L11.2 7 M10 10 L13.5 13.5"),
		CHEST("M2.5 6.5 L4 3.5 L12 3.5 L13.5 6.5 L13.5 12.5 L2.5 12.5 L2.5 6.5 L13.5 6.5 M8 6.5 L8 8.5"),
		BOOK("M8 4 L3 3 L3 12 L8 13 L13 12 L13 3 L8 4 L8 13"),
		TROPHY("M5 2.5 L11 2.5 L11 6 L9 9 L7 9 L5 6 L5 2.5 M8 9 L8 12.5 M5.5 13 L10.5 13 "
			+ "M5 4 L3 4 L3.5 6.5 L5.3 7 M11 4 L13 4 L12.5 6.5 L10.7 7"),
		BARS("M3 13 L3 9 M6.4 13 L6.4 6 M9.8 13 L9.8 8 M13.2 13 L13.2 3"),
		DOTS("M3.5 8 L3.5 8.01 M8 8 L8 8.01 M12.5 8 L12.5 8.01");

		private final Path2D shape = new Path2D.Double();

		Glyph(String path)
		{
			String[] words = path.split(" ");
			for (int i = 0; i + 1 < words.length; i += 2)
			{
				double x = Double.parseDouble(words[i].substring(1));
				double y = Double.parseDouble(words[i + 1]);
				if (words[i].charAt(0) == 'M')
				{
					shape.moveTo(x, y);
				}
				else
				{
					shape.lineTo(x, y);
				}
			}
		}
	}

	/** A line drawing in the foreground colour of whatever it is placed in. */
	static Icon glyph(Glyph glyph, int size)
	{
		return new Icon()
		{
			@Override
			public void paintIcon(Component c, Graphics g, int x, int y)
			{
				Graphics2D g2 = (Graphics2D) g.create();
				g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
				g2.setColor(c.getForeground());
				g2.translate(x, y);
				g2.scale(size / 16.0, size / 16.0);
				g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
				g2.draw(glyph.shape);
				g2.dispose();
			}

			@Override
			public int getIconWidth()
			{
				return size;
			}

			@Override
			public int getIconHeight()
			{
				return size;
			}
		};
	}

	/** A tick box, outlined while empty and filled when ticked. */
	static Icon checkbox(boolean ticked)
	{
		return new Icon()
		{
			@Override
			public void paintIcon(Component c, Graphics g, int x, int y)
			{
				Graphics2D g2 = (Graphics2D) g.create();
				g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
				g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
				g2.translate(x, y);
				g2.setColor(ticked ? PanelStyle.ACCENT : PanelStyle.BAR);
				g2.fillRoundRect(0, 0, 15, 15, 5, 5);
				if (ticked)
				{
					g2.setColor(PanelStyle.ON_ACCENT);
					g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
					g2.draw(Glyph.TICK.shape);
				}
				else
				{
					g2.setColor(((javax.swing.AbstractButton) c).getModel().isRollover()
						|| c.isFocusOwner() ? PanelStyle.ACCENT : PanelStyle.TILE);
					g2.drawRoundRect(0, 0, 15, 15, 5, 5);
				}
				g2.dispose();
			}

			@Override
			public int getIconWidth()
			{
				return 16;
			}

			@Override
			public int getIconHeight()
			{
				return 16;
			}
		};
	}

	/** The picture for a kind of activity, the same one wherever it is named. */
	static Icon of(Activity.Category category, int size)
	{
		switch (category)
		{
			case PVM:
				return skill("ATTACK");
			case QUEST:
				return glyph(Glyph.QUEST, size);
			case DIARY:
				return glyph(Glyph.BOOK, size);
			case MINIGAME:
				return glyph(Glyph.TROPHY, size);
			default:
				return glyph(Glyph.GOAL, size);
		}
	}

	static Icon of(Goal goal, Map<String, Activity> activitiesById)
	{
		if (goal.getSkillName() != null)
		{
			return skill(goal.getSkillName());
		}
		Activity activity = activitiesById.get(goal.getActivityId());
		if (activity != null)
		{
			return of(activity.getCategory(), 22);
		}
		return glyph(goal.getItemId() != null ? Glyph.CHEST : Glyph.BARS, 22);
	}

	/**
	 * The game's icon for a skill, by the name RuneLite's Skill enum gives it.
	 * An unknown name, or a client that no longer has the picture, gets the
	 * goal flag: a missing icon must never cost the player the panel.
	 */
	static Icon skill(String name)
	{
		return SKILL_ICONS.computeIfAbsent(name == null ? "" : name.toUpperCase(Locale.ROOT), key ->
		{
			try
			{
				BufferedImage image = SKILLS.getSkillImage(Skill.valueOf(key), false);
				if (image != null)
				{
					return new ImageIcon(image);
				}
			}
			catch (RuntimeException e)
			{
				// Falls through to the drawing.
			}
			return glyph(Glyph.GOAL, 20);
		});
	}
}
