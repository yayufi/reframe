package com.outerframe;

import java.awt.EventQueue;
import net.runelite.api.Client;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.stretchedmode.StretchedModeConfig;
import net.runelite.client.plugins.stretchedmode.TranslateMouseListener;
import net.runelite.client.plugins.stretchedmode.TranslateMouseWheelListener;

/**
 * The client thread requests a percentage. The EDT owns all stretch and input changes,
 * just like RuneLite's Stretched Mode. No writes to the user's Stretched Mode profile.
 */
final class NativeScale
{
    private final Client client;
    private final MouseManager mouse;
    private final StretchedModeConfig core;
    private final TranslateMouseListener pointer;
    private final TranslateMouseWheelListener wheel;
    private volatile int desired;
    private boolean closed;
    private boolean standalone;
    private boolean active;

    NativeScale(Client client, MouseManager mouse, StretchedModeConfig core)
    {
        this.client = client;
        this.mouse = mouse;
        this.core = core;
        pointer = new TranslateMouseListener(client);
        wheel = new TranslateMouseWheelListener(client);
    }

    void request(int percent)
    {
        if (desired != percent)
        {
            desired = percent;
            EventQueue.invokeLater(this::apply);
        }
    }

    // RuneLite posts PluginChanged synchronously after the core plugin has installed
    // or removed its own pair of translators. Never leave two pairs registered.
    void coreToggled()
    {
        removeTranslators();
        active = false;
        apply();
    }

    void coreSettingsChanged()
    {
        // Wait until the core ConfigChanged subscriber has applied the user's values.
        EventQueue.invokeLater(this::apply);
    }

    private void apply()
    {
        if (closed)
        {
            return;
        }
        int percent = desired;
        if (percent == 0 || (percent == 100 && (standalone || !client.isStretchedEnabled())))
        {
            restore();
            return;
        }
        if (!client.isStretchedEnabled() && !standalone)
        {
            mouse.registerMouseListener(0, pointer);
            mouse.registerMouseWheelListener(0, wheel);
            standalone = true;
            client.setStretchedEnabled(true);
        }
        active = true;
        client.setStretchedIntegerScaling(false);
        client.setStretchedKeepAspectRatio(true);
        client.setScalingFactor(percent - 100);
        client.invalidateStretching(true);
    }

    private void removeTranslators()
    {
        if (standalone)
        {
            mouse.unregisterMouseListener(pointer);
            mouse.unregisterMouseWheelListener(wheel);
            standalone = false;
        }
    }

    private void restore()
    {
        if (!active)
        {
            return;
        }
        if (standalone)
        {
            client.setStretchedEnabled(false);
            removeTranslators();
        }
        client.setScalingFactor(core.scalingFactor());
        client.setStretchedIntegerScaling(core.integerScaling());
        client.setStretchedKeepAspectRatio(core.keepAspectRatio());
        client.invalidateStretching(true);
        active = false;
    }

    void close()
    {
        closed = true;
        restore();
    }
}
