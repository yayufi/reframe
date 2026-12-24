package com.outerframe;

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.Objects;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.KeyCode;
import net.runelite.api.Point;
import net.runelite.client.game.NPCManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;

/** The strip is painted behind widgets. Only its open picker goes above the minimap. */
final class TopHud extends Overlay
{
    private static final int CLEAR = -2, NONE = -1;
    final TopHealth health;
    final TopPanel panel;
    final NativeBossBar nativeBoss;
    private final Client client;
    private final SkillIconManager icons;
    private XpPicker picker;
    private Rectangle xpArea;
    private int width, height;
    private boolean clearAvailable;
    private int pending = NONE;
    private long pressedUntil;

    @Inject
    TopHud(Client client, NPCManager npcs, SkillIconManager icons, TooltipManager tooltips)
    {
        this.client = client;
        this.icons = icons;
        health = new TopHealth(client, npcs);
        panel = new TopPanel(client, icons, tooltips);
        nativeBoss = new NativeBossBar(client);
        setLayer(OverlayLayer.ALWAYS_ON_TOP);
        setPosition(OverlayPosition.DYNAMIC);
        setPriority(PRIORITY_HIGHEST);
        setMovable(false);
        setSnappable(false);
    }

    void tick()
    {
        health.update();
        panel.baseline();
        panel.onGameTick();
    }

    // Only geometry and click intent cross the EDT/client-thread boundary.
    synchronized void prepare(Frame frame, boolean menuOpen)
    {
        Rectangle top = frame == null || frame.panels == null ? null : frame.panels.readout;
        if (top != null)
        {
            PanelLayout panels = frame.panels;
            panel.setStyle(panels.transparent, panels.left != null, panels.right != null);
        }
        Rectangle next = top == null || menuOpen ? null : panel.xpBounds(top);
        if (next == null || !Objects.equals(next, xpArea)
            || width != frame.canvasWidth || height != frame.canvasHeight)
        {
            dismiss();
            xpArea = next;
            if (next == null) return;
            width = frame.canvasWidth;
            height = frame.canvasHeight;
        }
        if (pending == CLEAR) panel.clearXp();
        else if (pending >= 0) panel.track(pending);
        pending = NONE;
        clearAvailable = panel.hasXp();
        if (picker != null && client.isKeyPressed(KeyCode.KC_ESCAPE)) picker = null;
    }

    synchronized void dismiss()
    {
        picker = null;
        pressedUntil = 0;
        pending = NONE;
    }

    synchronized boolean press(MouseEvent e)
    {
        if (xpArea == null || e.isConsumed() || e.isAltDown() || e.getButton() != MouseEvent.BUTTON1)
        {
            picker = null;
            return false;
        }
        int x = e.getX(), y = e.getY();
        if (e.isShiftDown() || e.isControlDown())
        {
            // Dismiss without selecting a skill or clicking the game behind the picker.
            boolean inside = picker != null && picker.bounds().contains(x, y);
            picker = null;
            return inside;
        }
        if (xpArea.contains(x, y))
        {
            if (picker == null && clearAvailable && x >= xpArea.x + xpArea.width - TopPanel.CLEAR_WIDTH)
            {
                picker = null;
                pending = CLEAR;
                pressedUntil = 0;
            }
            else
            {
                pressedUntil = System.nanoTime() + 85_000_000L;
                picker = picker == null ? new XpPicker(xpArea, width, height) : null;
            }
            return true;
        }
        XpPicker open = picker;
        picker = null;
        if (open == null || !open.bounds().contains(x, y)) return false;
        pending = open.hit(x, y);
        return true;
    }

    void draw(Graphics2D graphics, Rectangle bounds)
    {
        synchronized (this)
        {
            panel.setInteraction(pressedUntil != 0 && System.nanoTime() - pressedUntil < 0, picker != null);
        }
        panel.setCombat(health);
        panel.draw(graphics, bounds, health.boss(), health.target());
        nativeBoss.afterStrip(graphics, bounds, health);
    }

    @Override
    public Dimension render(Graphics2D g)
    {
        // ALWAYS_ON_TOP follows the game's widgets, even with the picker shut.
        nativeBoss.restore();
        XpPicker open;
        synchronized (this)
        {
            open = picker;
        }
        if (open != null && !client.isMenuOpen())
        {
            Point pointer = client.getMouseCanvasPosition();
            open.draw(g, icons, panel.selected(), pointer == null ? -1 : pointer.getX(),
                pointer == null ? -1 : pointer.getY());
        }
        return null;
    }
}
