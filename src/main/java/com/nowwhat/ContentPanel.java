package com.nowwhat;

import java.awt.Dimension;
import java.awt.Rectangle;
import javax.swing.JPanel;
import javax.swing.Scrollable;

/**
 * Makes the scrolled content adopt the viewport's width instead of its own
 * preferred width. This is what actually removes horizontal scrolling - a
 * plain JPanel would keep reporting the width of its widest child and the
 * viewport would happily scroll sideways to show it.
 */
class ContentPanel extends JPanel implements Scrollable
{
	private static final int FADE_MILLIS = 140;

	/** How much of the page is still covered while a new one fades in, from 1 to 0. */
	private float veil;
	private long fadeStart;
	private final javax.swing.Timer fade = new javax.swing.Timer(15, e -> step());

	/** Brings a new screen in over a moment instead of in one jump. */
	void fadeIn()
	{
		if (!isShowing())
		{
			return;
		}
		fadeStart = System.nanoTime();
		veil = 0.9f;
		fade.start();
	}

	private void step()
	{
		// By the clock, not by counting ticks: a slow machine drops frames and
		// still finishes on time.
		float passed = (System.nanoTime() - fadeStart) / 1_000_000f / FADE_MILLIS;
		veil = Math.max(0f, 0.9f * (1f - passed));
		if (veil == 0f || !isShowing())
		{
			veil = 0f;
			fade.stop();
		}
		repaint();
	}

	@Override
	protected void paintChildren(java.awt.Graphics g)
	{
		super.paintChildren(g);
		if (veil > 0f)
		{
			java.awt.Color page = PanelStyle.BACKGROUND;
			g.setColor(new java.awt.Color(page.getRed(), page.getGreen(), page.getBlue(),
				Math.round(veil * 255)));
			g.fillRect(0, 0, getWidth(), getHeight());
		}
	}

	@Override
	public Dimension getPreferredScrollableViewportSize()
	{
		return getPreferredSize();
	}

	@Override
	public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction)
	{
		return 16;
	}

	@Override
	public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction)
	{
		return visibleRect.height;
	}

	@Override
	public boolean getScrollableTracksViewportWidth()
	{
		return true;
	}

	/**
	 * False, always - and deliberately, because the obvious way to sink a
	 * footer is to return true while the content is shorter than the viewport
	 * and that hangs the layout.
	 * <p>
	 * Tracking the viewport height stretches the view, which can make the
	 * vertical scrollbar appear; the scrollbar takes width away, which is what
	 * this panel wraps its text against; narrower text is taller, so the
	 * content no longer fits, so tracking turns off, so the scrollbar goes
	 * away. Swing revalidates forever and the panel never paints. The footer
	 * is held down by a spacer this panel measures instead.
	 */
	@Override
	public boolean getScrollableTracksViewportHeight()
	{
		return false;
	}
}
