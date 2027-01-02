package com.outerframe;

import com.outerframe.OuterFrameConfig.Background;
import java.awt.Dimension;
import java.awt.Graphics2D;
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
    private final FrameTrim trim = new FrameTrim();

    private volatile Background style = Background.ESPRESSO;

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
            SceneClip.paintMargins(g, f, active, height, style.color);
            if (active != null && f.mode == Frame.Mode.CLASSIC)
            {
                trim.draw(g, active, f, height, tall || expanded.getAsBoolean());
            }
        }
        return null; // Never become a hover or drag target.
    }
}
