package com.outerframe;

import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.runelite.client.input.MouseAdapter;
import net.runelite.client.input.MouseWheelListener;

/**
 * Registered after the overlay renderer. Never consume moves, drags or releases:
 * a drag or camera rotation begun inside the game must be able to end outside it.
 */
final class MarginInput extends MouseAdapter implements MouseWheelListener
{
    private final Supplier<Frame> current;
    private final BooleanSupplier menuOpen;

    MarginInput(Supplier<Frame> current, BooleanSupplier menuOpen)
    {
        this.current = current;
        this.menuOpen = menuOpen;
    }

    private boolean blank(MouseEvent e)
    {
        Frame f = current.get();
        return f != null && f.outside(e.getX(), e.getY()) && !menuOpen.getAsBoolean();
    }

    @Override
    public MouseEvent mousePressed(MouseEvent e)
    {
        // Shift + right-click opens RuneLite's own overlay / infobox menus.
        if (blank(e) && !(e.isShiftDown() && e.getButton() == MouseEvent.BUTTON3))
        {
            e.consume();
        }
        return e;
    }

    @Override
    public MouseWheelEvent mouseWheelMoved(MouseWheelEvent e)
    {
        if (blank(e))
        {
            e.consume();
        }
        return e;
    }
}
