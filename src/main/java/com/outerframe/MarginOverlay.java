package com.outerframe;

import com.outerframe.OuterFrameConfig.Background;
import com.outerframe.OuterFrameConfig.PanelBackground;
import com.outerframe.atlas.CombatHeader;
import com.outerframe.atlas.CompassDoor;
import com.outerframe.atlas.GameSkin;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.Rectangle;
import java.awt.TexturePaint;
import java.awt.image.BufferedImage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.runelite.api.Client;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.util.ImageUtil;

/** Mask world drawings before the normal panels, infoboxes and game widgets. */
final class MarginOverlay extends Overlay
{
    private final Supplier<Frame> current;
    private final Supplier<Client> client;
    private final BooleanSupplier expanded;
    private final BooleanSupplier tallScene;
    private final Supplier<PinnedMapHost> dock;
    private final FrameTrim trim = new FrameTrim();
    private final MarginCache cache = new MarginCache();

    private volatile Background style = Background.ESPRESSO;
    private static final ConcurrentHashMap<PanelBackground, Paint> GRAIN = new ConcurrentHashMap<>();
    private volatile Paint panel = finish(PanelBackground.DEFAULT);
    private TopHud hud;

    void setHud(TopHud hud)
    {
        this.hud = hud;
    }

    /** Free the stored artwork while there is no frame. Client thread only. */
    void release()
    {
        cache.clear();
    }

    void setBackground(Background selected)
    {
        style = selected == null ? Background.ESPRESSO : selected;
    }

    void setPanels(PanelBackground selected)
    {
        panel = finish(selected == null ? PanelBackground.DEFAULT : selected);
    }

    static Paint finish(PanelBackground base)
    {
        return base == PanelBackground.BLACK ? base.color : GRAIN.computeIfAbsent(base, MarginOverlay::stone);
    }

    // The original seamless fine grain encodes brightness offsets of -4 to +4 around neutral gray.
    private static Paint stone(PanelBackground base)
    {
        BufferedImage mask = ImageUtil.loadImageResource(MarginOverlay.class, "panel-grain.png");
        int w = mask.getWidth(), h = mask.getHeight();
        int[] pixels = mask.getRGB(0, 0, w, h, null, 0, w);
        for (int i = 0; i < pixels.length; i++)
        {
            int shade = (pixels[i] & 255) - 128;
            if (base == PanelBackground.ESPRESSO) shade = Math.round(shade * .78f);
            pixels[i] = base.color.getRGB() + shade * 0x010101;
        }
        BufferedImage tile = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        tile.setRGB(0, 0, w, h, pixels, 0, w);
        return new TexturePaint(tile, new Rectangle(w, h));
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
            int height = f.sceneHeight(tall);
            PinnedMapHost map = dock.get();
            PanelLayout panels = f.panels;
            Paint fill = panel;
            Rectangle dockArea = map == null ? null : map.dockBounds();
            Color base = style.color;
            cache.draw(g, f, height, base, fill, dockArea, target -> paintStatic(target, f, height, base, fill, dockArea));
            SceneClip.cameraBars(g, f, active, height);
            if (hud != null && panels != null && panels.top != null)
            {
                hud.draw(g, panels.readout);
            }
            if (active != null && !f.outsideHud && f.mode == PinnedMapHost.Mode.CLASSIC)
            {
                trim.draw(g, active, f, height, tall || expanded.getAsBoolean());
            }
            if (map != null)
            {
                map.paintDock(g);
            }
        }
        else
        {
            cache.clear();
        }
        return null; // Never become a hover or drag target.
    }

    /** Everything here depends only on its arguments. Add anything else that can change to the cache key. */
    private static void paintStatic(Graphics2D g, Frame f, int height, Color base, Paint fill, Rectangle dockArea)
    {
        PanelLayout panels = f.panels;
        Rectangle envelope = panels == null ? dockArea : panels.dockOutline(f, dockArea);
        SceneClip.paintMargins(g, f, null, height, base,
            panels == null ? envelope : panels.trimBounds(envelope), fill);
        if (panels == null) return;
        if (dockArea != null && envelope.width > dockArea.width)
        {
            if (panels.left != null) door(g, panels.left, dockArea, false);
            if (panels.right != null) door(g, panels.right, dockArea, true);
        }
        int header = panels.top != null && !panels.transparent ? panels.top.height : 0;
        GameSkin.overlayPanel(g, panels.left, header, fill);
        GameSkin.overlayPanel(g, panels.right, header, fill);
        GameSkin.overlayPanel(g, panels.bottom, 0, fill);
        GameSkin.overlayPanel(g, panels.between, 0, fill);
        if (header != 0)
        {
            paintHeader(g, panels, envelope);
        }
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
