package com.nowwhat;

import static com.nowwhat.PanelStyle.*;

import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/**
 * The panel's screens along the top of the sidebar, always in reach.
 * <p>
 * It was along the bottom at first, under the wiki credit, where it was easy to miss.
 * <p>
 * Outside the scrolling column on purpose. Every screen used to carry its own
 * Back link at the top, so leaving a long one meant scrolling up to find it,
 * and going from one screen to another meant going through the opening one.
 */
class NavBar extends JPanel
{
	private final List<JButton> tabs = new ArrayList<>();

	NavBar()
	{
		super(new GridLayout(1, 0));
		setBackground(BAR);
		setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, HAIRLINE));
	}

	JButton add(PanelIcons.Glyph glyph, String name, String purpose, Runnable open)
	{
		JButton tab = new JButton(name, PanelIcons.glyph(glyph, 18));
		tab.setHorizontalTextPosition(SwingConstants.CENTER);
		tab.setVerticalTextPosition(SwingConstants.BOTTOM);
		tab.setIconTextGap(2);
		tab.setMargin(new java.awt.Insets(0, 0, 0, 0));
		tab.setContentAreaFilled(false);
		tab.setBorderPainted(false);
		tab.setFocusPainted(false);
		tab.setOpaque(false);
		tab.setFont(SMALL_FONT.deriveFont(11f));
		tab.setForeground(SUBTLE);
		tab.setToolTipText(purpose);
		tab.setCursor(new Cursor(Cursor.HAND_CURSOR));
		tab.setPreferredSize(new Dimension(50, 48));
		tab.addActionListener(e -> open.run());
		// The colour is the only thing that says where the mouse is, and the
		// open tab keeps the one it has.
		tab.getModel().addChangeListener(e -> colour(tab));
		tab.addFocusListener(new java.awt.event.FocusAdapter()
		{
			@Override
			public void focusGained(java.awt.event.FocusEvent e)
			{
				colour(tab);
			}

			@Override
			public void focusLost(java.awt.event.FocusEvent e)
			{
				colour(tab);
			}
		});
		tabs.add(tab);
		add(tab);
		return tab;
	}

	private JButton open;

	/** Marks the screen that is showing. */
	void show(JButton current)
	{
		open = current;
		for (JButton tab : tabs)
		{
			colour(tab);
		}
	}

	private void colour(JButton tab)
	{
		tab.setForeground(tab == open ? ACCENT
			: tab.getModel().isRollover() || tab.isFocusOwner() ? PRIMARY : SUBTLE);
	}
}
