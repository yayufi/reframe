package com.outerframe;

import net.runelite.api.widgets.Widget;
import net.runelite.api.widgets.WidgetPositionMode;
import net.runelite.api.widgets.WidgetSizeMode;

/** Own just the eight layout inputs of a single widget. */
final class RootBounds
{
    final Widget widget;
    private final int x, y, w, h, xm, ym, wm, hm;

    RootBounds(Widget widget)
    {
        this.widget = widget;
        x = widget.getOriginalX();
        y = widget.getOriginalY();
        w = widget.getOriginalWidth();
        h = widget.getOriginalHeight();
        xm = widget.getXPositionMode();
        ym = widget.getYPositionMode();
        wm = widget.getWidthMode();
        hm = widget.getHeightMode();
    }

    boolean matches(Frame f)
    {
        return matches(f.x, f.y, f.width, f.height);
    }

    boolean matches(int x, int y, int w, int h)
    {
        return matchesLayout(x, y, w, h)
            && widget.getRelativeX() == x && widget.getRelativeY() == y;
    }

    boolean matchesLayout(int x, int y, int w, int h)
    {
        return widget.getOriginalX() == x && widget.getOriginalY() == y
            && widget.getOriginalWidth() == w && widget.getOriginalHeight() == h
            && widget.getXPositionMode() == WidgetPositionMode.ABSOLUTE_LEFT
            && widget.getYPositionMode() == WidgetPositionMode.ABSOLUTE_TOP
            && widget.getWidthMode() == WidgetSizeMode.ABSOLUTE
            && widget.getHeightMode() == WidgetSizeMode.ABSOLUTE
            && widget.getWidth() == w && widget.getHeight() == h;
    }

    void apply(Frame f)
    {
        apply(f.x, f.y, f.width, f.height);
    }

    void apply(int x, int y, int w, int h)
    {
        set(x, y, w, h, WidgetPositionMode.ABSOLUTE_LEFT,
            WidgetPositionMode.ABSOLUTE_TOP, WidgetSizeMode.ABSOLUTE, WidgetSizeMode.ABSOLUTE);
        validateTree();
    }

    void restore(boolean attached)
    {
        set(x, y, w, h, xm, ym, wm, hm);
        if (attached)
        {
            validateTree();
        }
    }

    private void set(int x, int y, int w, int h, int xm, int ym, int wm, int hm)
    {
        widget.setXPositionMode(xm);
        widget.setYPositionMode(ym);
        widget.setWidthMode(wm);
        widget.setHeightMode(hm);
        widget.setOriginalX(x);
        widget.setOriginalY(y);
        widget.setOriginalWidth(w);
        widget.setOriginalHeight(h);
    }

    private void validateTree()
    {
        widget.revalidate();
        widget.revalidateScroll();
    }
}
