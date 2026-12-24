package com.outerframe;

import java.awt.Dimension;
import java.awt.Rectangle;

/** Supply the Swing tests with the exact game and panel geometry produced by Classic. */
public final class PanelFixture
{
    public final Rectangle game;
    public final PanelLayout panels;

    public PanelFixture(OuterFrameConfig config, Dimension logical, Dimension view)
    {
        Frame frame = PanelLayout.fit(logical, view, config);
        game = new Rectangle(frame.x, frame.y, frame.width, frame.height);
        panels = frame.panels;
    }
}
