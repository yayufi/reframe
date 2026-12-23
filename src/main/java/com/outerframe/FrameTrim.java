package com.outerframe;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.image.BufferedImage;
import java.util.Map;
import net.runelite.api.Client;
import net.runelite.api.SpritePixels;
import net.runelite.api.gameval.InterfaceID.Toplevel;
import net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch;
import net.runelite.api.gameval.SpriteID;
import net.runelite.api.widgets.Widget;

/** Native fixed-frame decoration absent from the resizable widget tree. Client thread only. */
final class FrameTrim
{
    // Widget positions are relative to interface 548. All artwork comes from the running client.
    private final Piece left = new Piece(Toplevel.CONTROL, SpriteID.BACKLEFT1, 0, 4, 4, 334);
    private final Piece[] pieces = {
        left,
        new Piece(Toplevel.GAMEFRAME_GRAPHIC0, SpriteID.MAIN_TOP, 0, 0, 717, 4),
        new Piece(Toplevel.GAMEFRAME_GRAPHIC1, SpriteID.MINI_TOPRIGHT, 717, 0, 48, 4)
    };
    private final Piece[] minimap = {
        new Piece(Toplevel.MAPCONTAINER_GRAPHIC0, SpriteID.MINI_BOTTOM, 0, 156, 249, 8),
        new Piece(Toplevel.MAPCONTAINER_GRAPHIC1, SpriteID.MINI_LEFT, 0, 0, 29, 156),
        new Piece(Toplevel.MAPCONTAINER_GRAPHIC2, SpriteID.MINI_RIGHT, 201, 0, 48, 156)
    };
    private final Piece side = new Piece(Toplevel.GAMEFRAME_GRAPHIC6, SpriteID.SIDE_BACKGROUND_LEFT2, 3, 171, 28, 128);

    void draw(Graphics2D g, Client client, Frame f, int sceneHeight, boolean extendSides)
    {
        // Clear stale pixels outside the 3D scene, including the space behind a taller bank.
        Color saved = g.getColor();
        Paint paint = g.getPaint();
        g.setColor(Color.BLACK);
        g.fillRect(f.x, f.y, 516, 4);
        g.fillRect(f.x, f.y + 4, 4, sceneHeight);
        g.fillRect(f.x + 516, f.y, 249, 503);
        int bottom = 4 + sceneHeight;
        g.fillRect(f.x, f.y + bottom, 516, f.height - bottom);
        g.setColor(saved);
        g.setPaint(paint);

        Map<Integer, SpritePixels> widgets = client.getWidgetSpriteOverrides();
        Map<Integer, SpritePixels> sprites = client.getSpriteOverrides();
        for (Piece p : pieces)
        {
            p.draw(g, client, widgets, sprites, f.x, f.y);
        }

        // Read the resolved parent positions. Decorations follow RuneLite's placement,
        // including a saved snap or reset, without changing any widget or anchor.
        Widget map = client.getWidget(ToplevelOsrsStretch.MAP_CONTAINER);
        Widget inventory = client.getWidget(ToplevelOsrsStretch.SIDE_MENU);
        if (map == null || !map.isHidden())
        {
            int x = map == null ? 516 : map.getRelativeX();
            int y = map == null ? 4 : map.getRelativeY();
            // The fixed bottom seam is one pixel taller than the movable parent.
            // At the bottom edge that pixel would bleed into the overlay margin.
            Graphics2D local = (Graphics2D) g.create(f.x, f.y, f.width, f.height);
            try
            {
                for (Piece p : minimap)
                {
                    p.draw(local, client, widgets, sprites, x, y);
                }
            }
            finally
            {
                local.dispose();
            }
        }
        if (inventory == null || !inventory.isHidden())
        {
            side.draw(g, client, widgets, sprites, f.x + (inventory == null ? 516 : inventory.getRelativeX()),
                f.y + (inventory == null ? 167 : inventory.getRelativeY()));
        }
        if (extendSides && left.image != null)
        {
            // Continue the stone edges down to the chat buttons for an extended scene or bank.
            g.drawImage(left.image, f.x, f.y + 338, 4, 142, null);
            g.drawImage(left.image, f.x + 519, f.y + 338, -3, 142, null);
        }
    }

    private static final class Piece
    {
        private final Integer widgetId, spriteId;
        private final int x, y, w, h;
        private SpritePixels override;
        private BufferedImage image;
        private int retry;

        Piece(int widgetId, int spriteId, int x, int y, int w, int h)
        {
            this.widgetId = widgetId;
            this.spriteId = spriteId;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        void draw(Graphics2D g, Client client, Map<Integer, SpritePixels> widgets,
                  Map<Integer, SpritePixels> sprites, int left, int top)
        {
            refresh(client, widgets, sprites);
            if (image != null)
            {
                g.drawImage(image, left + x, top + y, w, h, null);
            }
        }

        private void refresh(Client client, Map<Integer, SpritePixels> widgets, Map<Integer, SpritePixels> sprites)
        {
            SpritePixels current = widgets.get(widgetId);
            if (current == null)
            {
                current = sprites.get(spriteId);
            }
            if (current == override && (image != null || retry-- > 0))
            {
                return;
            }
            override = current;
            if (current == null)
            {
                SpritePixels[] loaded = client.getSprites(client.getIndexSprites(), spriteId, 0);
                current = loaded == null || loaded.length == 0 ? null : loaded[0];
            }
            image = current == null ? null : current.toBufferedImage();
            retry = 30; // The cache may still be fetching a sprite when the layout first appears.
        }
    }
}
