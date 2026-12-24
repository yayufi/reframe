package com.outerframe;

import com.outerframe.OuterFrameConfig.Background;
import com.outerframe.atlas.CombatHeader;
import com.outerframe.atlas.CompassDoor;
import com.outerframe.atlas.GameSkin;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.runelite.api.Client;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** Mask world drawings before the normal panels, infoboxes and game widgets. */
final class MarginOverlay extends Overlay
{
    private final Supplier<Frame> current;
    private final Supplier<Client> client;
    private final BooleanSupplier expanded;
    private final BooleanSupplier tallScene;
    private final Supplier<PinnedMapHost> dock;
    private final FrameTrim trim = new FrameTrim();

    private volatile Background style = Background.ESPRESSO;
    private TopHud hud;

    void setHud(TopHud hud)
    {
        this.hud = hud;
    }

    void setBackground(Background selected)
    {
        style = selected == null ? Background.ESPRESSO : selected;
    }

    MarginOverlay(Supplier<Frame> current)
    {
        this(current, () -> null, () -> false);
    }

    MarginOverlay(Supplier<Frame> current, Supplier<Client> client, BooleanSupplier expanded)
    {
        this(current, client, expanded, () -> false);
    }

    MarginOverlay(Supplier<Frame> current, Supplier<Client> client, BooleanSupplier expanded, BooleanSupplier tallScene)
    {
        this(current, client, expanded, tallScene, () -> null);
    }

    MarginOverlay(Supplier<Frame> current, Supplier<Client> client, BooleanSupplier expanded, BooleanSupplier tallScene,
                  Supplier<PinnedMapHost> dock)
    {
        this.dock = dock;
        this.tallScene = tallScene;
        this.current = current;
        this.client = client;
        this.expanded = expanded;
        setPosition(OverlayPosition.DYNAMIC);
        setLayer(OverlayLayer.UNDER_WIDGETS);
        SceneClip.configure(this);
    }

    @Override
    public Dimension render(Graphics2D g)
    {
        Frame f = current.get();
        if (f != null)
        {
            Client active = client.get();
            boolean tall = tallScene.getAsBoolean();
            int height = tall ? FixedPanels.LARGE_HEIGHT : FixedPanels.SCENE_HEIGHT;
            PinnedMapHost map = dock.get();
            PanelLayout panels = f.panels;
            Rectangle dockArea = map == null ? null : map.dockBounds();
            Rectangle envelope = panels == null ? dockArea : panels.dockOutline(f, dockArea);
            SceneClip.paintMargins(g, f, active, height, style.color,
                panels == null ? envelope : panels.trimBounds(envelope));
            if (panels != null)
            {
                if (dockArea != null && envelope.width > dockArea.width)
                {
                    if (panels.left != null) door(g, panels.left, dockArea, false);
                    if (panels.right != null) door(g, panels.right, dockArea, true);
                }
                int header = panels.top != null && !panels.transparent ? panels.top.height : 0;
                GameSkin.overlayPanel(g, panels.left, header);
                GameSkin.overlayPanel(g, panels.right, header);
                GameSkin.overlayPanel(g, panels.bottom);
                GameSkin.overlayPanel(g, panels.between);
                if (header != 0)
                {
                    paintHeader(g, panels, envelope);
                }
                if (hud != null && panels.top != null)
                {
                    hud.draw(g, panels.readout);
                }
            }
            if (active != null && f.mode == PinnedMapHost.Mode.CLASSIC)
            {
                trim.draw(g, active, f, height, tall || expanded.getAsBoolean());
            }
            if (map != null)
            {
                map.paintDock(g);
            }
        }
        return null; // Never become a hover or drag target.
    }

    private static void paintHeader(Graphics2D source, PanelLayout panels, Rectangle dock)
    {
        Graphics2D g = (Graphics2D) source.create();
        try
        {
            // The iron can cross our perimeter, never an adjacent map or filled gap.
            Rectangle neighbor = panels.between != null ? panels.between : dock;
            if (neighbor != null) SceneClip.clipHeader(g, panels, neighbor);
            CombatHeader.paint(g, panels.top, panels.left != null, panels.right != null);
        }
        finally
        {
            g.dispose();
        }
    }

    private static void door(Graphics2D g, Rectangle column, Rectangle dock, boolean right)
    {
        CompassDoor.paint(g, new Rectangle(column.x, dock.y, column.width, dock.height), right);
    }
}
