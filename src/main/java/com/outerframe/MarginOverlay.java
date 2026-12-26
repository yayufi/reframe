package com.outerframe;

import com.outerframe.OuterFrameConfig.Background;
import com.outerframe.OuterFrameConfig.PanelBackground;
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
    private final FrameTrim trim = new FrameTrim();
    private final MarginCache cache = new MarginCache();

    private volatile Background style = Background.ESPRESSO;
    private static final ConcurrentHashMap<PanelBackground, Paint> GRAIN = new ConcurrentHashMap<>();
    private volatile Paint panel = finish(PanelBackground.WALNUT);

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
        panel = finish(selected == null ? PanelBackground.WALNUT : selected);
    }

    static Paint finish(PanelBackground base)
    {
        if (base == PanelBackground.STONE) return PanelSkin.HEADER_STONE;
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
            Paint fill = panel;
            Color base = style.color;
            cache.draw(g, f, height, base, fill, target -> paintStatic(target, f, height, base, fill));
            SceneClip.cameraBars(g, f, active, height);
            if (active != null && !f.outsideHud && f.mode == Frame.Mode.CLASSIC)
            {
                trim.draw(g, active, f, height, tall || expanded.getAsBoolean());
            }
        }
        else
        {
            cache.clear();
        }
        return null; // Never become a hover or drag target.
    }

    /** Everything here depends only on its arguments. Add anything else that can change to the cache key. */
    private static void paintStatic(Graphics2D g, Frame f, int height, Color base, Paint fill)
    {
        PanelLayout panels = f.panels;
        SceneClip.paintMargins(g, f, null, height, base);
        if (panels == null) return;
        int headerHeight = panels.header == null ? 0 : panels.header.height;
        PanelSkin.paint(g, panels.left, headerHeight, fill);
        PanelSkin.paint(g, panels.right, headerHeight, fill);
        PanelSkin.paint(g, panels.bottom, 0, fill);
        if (panels.header != null)
        {
            Header.paint(g, panels.header, panels.left != null, panels.right != null);
        }
    }
}
