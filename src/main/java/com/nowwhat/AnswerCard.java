package com.nowwhat;

import static com.nowwhat.PanelStyle.*;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JPanel;

/**
 * One thing to do, as a card: what it is, the facts to decide on, and a button.
 * The opening screen and a roll both answer with one of these.
 */
final class AnswerCard
{
	Icon icon;
	/** What this is part of, over {@link #kicker}. */
	String over;
	String kicker;
	String title;
	final List<String> tags = new ArrayList<>();
	String warning;
	String text;
	/** Something to know before trusting the answer, such as being logged out. */
	String caution;
	Double progress;
	String mainText;
	Runnable main;
	String otherText;
	Runnable other;
	/** Set when the card can be put away with the cross in its corner. */
	Runnable forget;

	/** Everything the card says, for telling whether it needs drawing again. */
	String signature()
	{
		return over + "|" + kicker + "|" + title + "|" + tags + "|" + warning + "|" + text + "|"
			+ caution + "|" + progress + "|" + mainText + "|" + otherText + "|" + (forget != null);
	}

	/** @param cardWidth how wide the card will be, for wrapping its text */
	JPanel draw(int cardWidth)
	{
		JPanel box = PanelShapes.card();
		int width = cardWidth - 2 * CARD_PAD;

		JPanel top = new JPanel(new BorderLayout(10, 0));
		top.setOpaque(false);
		top.setAlignmentX(Component.LEFT_ALIGNMENT);
		top.add(PanelShapes.tile(icon, 40), BorderLayout.WEST);
		int beside = width - 50 - (forget != null ? 30 : 0);
		JPanel lines = new JPanel();
		lines.setOpaque(false);
		lines.setLayout(new BoxLayout(lines, BoxLayout.Y_AXIS));
		lines.add(Box.createVerticalGlue());
		if (over != null)
		{
			lines.add(PanelShapes.text(over, SMALL_FONT, PRIMARY, beside));
		}
		lines.add(PanelShapes.text(kicker, SMALL_FONT, SUBTLE, beside));
		lines.add(Box.createVerticalGlue());
		top.add(lines, BorderLayout.CENTER);
		if (forget != null)
		{
			JPanel corner = new JPanel(new BorderLayout());
			corner.setOpaque(false);
			corner.add(PanelShapes.iconButton(PanelIcons.glyph(PanelIcons.Glyph.CLOSE, 12),
				"Forget this plan", forget), BorderLayout.NORTH);
			top.add(corner, BorderLayout.EAST);
		}
		top.setMaximumSize(new Dimension(Integer.MAX_VALUE, top.getPreferredSize().height));
		box.add(top);

		PanelShapes.below(box, 9, PanelShapes.text(title, STEP_TITLE_FONT, PRIMARY, width));
		if (!tags.isEmpty() || warning != null)
		{
			List<JComponent> pieces = new ArrayList<>();
			for (String tag : tags)
			{
				pieces.add(PanelShapes.tag(tag, PRIMARY));
			}
			if (warning != null)
			{
				pieces.add(PanelShapes.tag(warning, WARN));
			}
			PanelShapes.below(box, 8, PanelShapes.flow(pieces, width));
		}
		if (text != null)
		{
			int gap = 8;
			for (String line : text.split("\n"))
			{
				if (!line.trim().isEmpty())
				{
					PanelShapes.below(box, gap, PanelShapes.text(line.trim(), SMALL_FONT, DETAIL, width));
					gap = 4;
				}
			}
		}
		if (caution != null)
		{
			PanelShapes.below(box, 8, PanelShapes.text(caution, SMALL_FONT, WARN, width));
		}
		if (progress != null)
		{
			PanelShapes.below(box, 10, PanelShapes.progress(progress));
		}
		PanelShapes.below(box, 12, PanelShapes.button(mainText, null, true, main));
		if (other != null)
		{
			PanelShapes.below(box, 6, PanelShapes.button(otherText,
				PanelIcons.glyph(PanelIcons.Glyph.DICE, 14), false, other));
		}
		return box;
	}
}
