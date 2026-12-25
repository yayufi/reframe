package com.outerframe;

import net.runelite.api.Client;
import net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch;
import net.runelite.api.gameval.InterfaceID.ToplevelPreEoc;
import net.runelite.api.widgets.Widget;

/** A reversible claim on one component. A reopened interface can reuse the same ID. */
final class PanelSlot
{
    private final int id;
    private final boolean movable;
    private final int x, y, w, h, sprite;
    private RootBounds saved;
    private int oldSprite;

    PanelSlot(int id)
    {
        this(id, 0, 0, 0, 0);
    }

    PanelSlot(int id, int x, int y, int w, int h)
    {
        this(id, x, y, w, h, -1);
    }

    PanelSlot(int id, int x, int y, int w, int h, int sprite)
    {
        this.id = id;
        movable = id == ToplevelOsrsStretch.MAP_CONTAINER
            || id == ToplevelOsrsStretch.CHAT_CONTAINER
            || id == ToplevelPreEoc.CHAT_CONTAINER
            || id == ToplevelOsrsStretch.SIDE_MENU;
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        this.sprite = sprite;
    }

    void apply(Client client)
    {
        fit(client, x, y, w, h);
    }

    boolean fit(Client client, int left, int top, int width, int height)
    {
        Widget widget = client.getWidget(id);
        if (saved != null && saved.widget != widget)
        {
            restore(client, false);
        }
        if (widget == null)
        {
            return false;
        }
        if (saved == null)
        {
            saved = new RootBounds(widget);
            if (sprite >= 0)
            {
                oldSprite = widget.getSpriteId();
            }
        }
        if (sprite >= 0 && widget.getSpriteId() != sprite)
        {
            widget.setSpriteId(sprite);
        }
        // For draggable parents we supply the default layout. RuneLite owns the
        // resolved position, which can legitimately differ after a drag or snap.
        if (movable ? saved.matchesLayout(left, top, width, height)
            : saved.matches(left, top, width, height))
        {
            return false;
        }
        saved.apply(left, top, width, height);
        return true;
    }

    void restore(Client client, boolean attached)
    {
        RootBounds state = saved;
        if (state != null)
        {
            saved = null;
            if (sprite >= 0 && state.widget.getSpriteId() == sprite)
            {
                state.widget.setSpriteId(oldSprite);
            }
            state.restore(attached && client.getWidget(id) == state.widget);
        }
    }
}
