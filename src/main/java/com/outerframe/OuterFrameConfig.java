package com.outerframe;

import java.awt.Color;
import java.awt.Dimension;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;

/**
 * Declare every item directly here. RuneLite lists inherited items when building the
 * settings UI, but registers defaults only for methods declared on the bound interface.
 */
@ConfigGroup(OuterFrameConfig.GROUP)
public interface OuterFrameConfig extends Config
{
    String GROUP = "outerframe";
    String FRAME_STYLE = "frameStyle";
    String FRAME_SCALE = "frameScale";
    String CUSTOM_SIZE = "customSize";
    String BACKGROUND = "background";
    String ALLOW_CHAT_MINIMIZATION = "allowChatMinimization";

    @ConfigSection(name = "Fixed-style", description = "Only Fixed-style uses these.", position = 4)
    String fixedSettings = "fixedSettings";

    @ConfigSection(name = "Position & Appearance", description = "Moves the game and sets its background.", position = 5)
    String appearance = "appearance";

    enum Preset
    {
        CUSTOM("Custom", 0),
        CLASSIC("100%", 100),
        SMALL("110%", 110),
        PROPORTIONAL("118%", 118),
        ROOMY("125%", 125),
        MEDIUM("150%", 150),
        LARGE("175%", 175),
        DOUBLE("200%", 200),
        XL("250%", 250);

        private final String label;
        final int percent;

        Preset(String label, int percent)
        {
            this.label = label;
            this.percent = percent;
        }

        @Override
        public String toString()
        {
            return label;
        }
    }

    enum FrameStyle
    {
        NATIVE("Native"),
        CLEAR_VIEW("Clear View"),
        FULL_VIEW("Full View"),
        FIXED_STYLE("Fixed-style");

        private final String label;

        FrameStyle(String label)
        {
            this.label = label;
        }

        @Override
        public String toString()
        {
            return label;
        }
    }

    @ConfigItem(position = 0, keyName = FRAME_STYLE, name = "Frame style",
        description = "Native: Most obstructed view.<br>"
            + "Clear View: Less obstructed view.<br>"
            + "Full View: Unobstructed view.<br>"
            + "Fixed-style: Requires Resizable - Classic layout.")
    default FrameStyle frameStyle()
    {
        return FrameStyle.NATIVE;
    }

    @ConfigItem(position = 1, keyName = FRAME_SCALE, name = "Frame size",
        description = "Sizes in classic ratio.<br>"
            + "100%: 765 × 503<br>"
            + "110%: 842 × 553<br>"
            + "118%: 903 × 594<br>"
            + "125%: 956 × 629<br>"
            + "150%: 1148 × 755<br>"
            + "175%: 1339 × 880<br>"
            + "200%: 1530 × 1006<br>"
            + "250%: 1913 × 1258")
    default Preset preset()
    {
        return Preset.CUSTOM;
    }

    @ConfigItem(position = 2, keyName = CUSTOM_SIZE, name = "Custom size",
        description = "Set Frame size to Custom to use this.<br>Lowest: 765 × 503.<br>Fixed-style only uses the first number.")
    default Dimension customSize()
    {
        return new Dimension(956, 629); // The same as 125%.
    }

    @ConfigItem(position = 3, keyName = "sizeSpacing", name = "\u00a0", description = "")
    default Void sizeSpacing()
    {
        return null;
    }

    @ConfigItem(position = 2, section = appearance, keyName = "scaleSpacing", name = "\u00a0", description = "")
    default Void scaleSpacing()
    {
        return null;
    }

    @Range(min = -7680, max = 7680)
    @ConfigItem(position = 0, section = appearance, keyName = "dx", name = "Horizontal offset",
        description = "Moves the game left or right.<br>0 is centered.")
    default int dx()
    {
        return 0;
    }

    @Range(min = -4320, max = 4320)
    @ConfigItem(position = 1, section = appearance, keyName = "dy", name = "Vertical offset",
        description = "Moves the game up or down.<br>0 is centered.")
    default int dy()
    {
        return 0;
    }

    enum Background
    {
        BLACK("Black", 0x000000),
        ESPRESSO("Espresso", 0x1F1916),
        WALNUT("Walnut", 0x49382D),
        SAND("Sand", 0xA38B71);

        private final String label;
        public final Color color;

        Background(String label, int rgb)
        {
            this.label = label;
            this.color = new Color(rgb);
        }

        @Override
        public String toString()
        {
            return label;
        }
    }

    @ConfigItem(position = 3, section = appearance, keyName = BACKGROUND, name = "Background",
        description = "The color around your game.")
    default Background background()
    {
        return Background.ESPRESSO;
    }

    @ConfigItem(position = 0, section = fixedSettings, keyName = "largeBank", name = "Large bank",
        description = "Uses the chat area for extra bank rows.<br>Click a chat tab to see messages.")
    default boolean largeBank()
    {
        return true;
    }

    @ConfigItem(position = 1, section = fixedSettings, keyName = ALLOW_CHAT_MINIMIZATION, name = "Minimizable chat",
        description = "Click the active chat tab to hide chat.")
    default boolean allowChatMinimization()
    {
        return false;
    }
}
