package com.outerframe.atlas;

import java.awt.*;
import javax.swing.*;
import static java.awt.BorderLayout.*;

/** A details page docked inside the map sidebar. Closing it cannot close the map. */
class Floating extends JPanel {
    static final Color LIGHT = new Color(0xf0dfbf);
    JComponent content;

    Floating(String title, Runnable close) {
        super(new BorderLayout());
        setVisible(false);
        setBorder(BorderFactory.createLineBorder(MapSidebar.INK));
        setBackground(MapSidebar.SHADE);
        JPanel bar = new JPanel(new BorderLayout(4, 0));
        bar.setOpaque(false);
        bar.setPreferredSize(new Dimension(120, 31));
        JLabel name = GameSkin.caption(title, MapSidebar.GOLD, GameSkin.BOLD, SwingConstants.CENTER);
        name.setForeground(MapSidebar.GOLD);
        name.setFont(MapSidebar.LABEL);
        bar.add(name, CENTER);
        var previous = new MapSidebar.RuneButton("", "BACK");
        previous.setToolTipText("Back to map tools");
        previous.addActionListener(e -> close.run());
        bar.add(previous, WEST);
        // Balance the back button so that the header stays centered.
        bar.add(Box.createHorizontalStrut(40), EAST);
        add(bar, NORTH);
    }

    void setContent(JComponent shown) {
        if (content != null) {
            remove(content);
        }
        content = shown;
        add(shown, CENTER);
        revalidate();
    }
}
