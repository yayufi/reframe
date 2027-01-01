package com.outerframe;

import java.awt.Color;
import java.awt.Dimension;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

/**
 * Declare every item directly here. RuneLite lists inherited items when building the
 * settings UI, but registers defaults only for methods declared on the bound interface.
 */
@ConfigGroup(OuterFrameConfig.GROUP)
public interface OuterFrameConfig extends Config
{
    String GROUP = "outerframe";
    String FRAME_STYLE = "frameStyle";
    String BACKGROUND = "background";
    String ALLOW_CHAT_MINIMIZATION = "allowChatMinimization";

    // Swing shrinks the empty cell as the scrollbar takes space. RuneLite appends
    // a colon and a line break to the name in tooltips, so close the table at
    // the start of the description to keep the colon beside the label.
    String SUBSETTING = "<html><body><table cellpadding=0 cellspacing=0><tr><td width=100></td>"
        + "<td nowrap style='padding-right:7px'>";
    String SUBSETTING_HELP = "</td></tr></table>";

    @ConfigSection(name = "Frame Settings", description = "Choose a frame style and adjust its settings.",
        position = 0, closedByDefault = false)
    String frameSettings = "frameSettings";

    @ConfigSection(name = "Position & Appearance", description = "Move the game frame and choose its background.",
        position = 1, closedByDefault = false)
    String appearance = "appearance";

    enum Preset
    {
        CLASSIC("100% (native)", 100),
        SMALL("110%", 110),
        PROPORTIONAL("118%", 118),
        ROOMY("125%", 125),
        MEDIUM("150%", 150),
        LARGE("175%", 175),
        DOUBLE("200%", 200),
        XL("250%", 250),
        CUSTOM("Custom", -1),
        AUTO("Auto", 0);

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

    @ConfigItem(position = 0, section = frameSettings, keyName = FRAME_STYLE, name = "Frame style",
        description = "In game, select a Resizable layout, Classic or Modern. Fixed mode isn't supported.<br><br>"
            + "Native keeps the usual game layout.<br>"
            + "Clear View makes the 3D view smaller, so the minimap, inventory<br>"
            + "and chat sit beside it instead of covering it.<br>"
            + "Fixed-style uses Resizable - Classic layout to look like Fixed mode.<br>"
            + "In Resizable - Modern layout, Fixed-style acts as Native.")
    default FrameStyle frameStyle()
    {
        return FrameStyle.NATIVE;
    }

    @ConfigItem(position = 1, section = frameSettings, keyName = "styleSpacing", name = "\u00a0", description = "")
    default Void styleSpacing()
    {
        return null;
    }

    @ConfigItem(position = 2, section = frameSettings, keyName = "sizeHeading",
        name = "<html><b>Native &amp; Clear View</b></html>", description = "")
    default Void sizeHeading()
    {
        return null;
    }

    @ConfigItem(position = 3, section = frameSettings, keyName = "gameSize", name = "Game size",
        description = "Set the width and height of your game in Native or Clear View.<br>"
            + "In Clear View, this is the size of the 3D view.<br>"
            + "Resizable - Modern layout always uses this size.<br>"
            + "Your size returns when the window has room.<br>"
            + "For Fixed-style, use Game scale.")
    default Dimension gameSize()
    {
        return new Dimension(1024, 673);
    }

    @ConfigItem(position = 4, section = frameSettings, keyName = "keepClassicRatio", name = "Keep classic ratio",
        description = "Ignores height setting above to preserve the classic 765 × 503 ratio.<br>"
            + "Adjust width above to your comfort.")
    default boolean keepClassicRatio()
    {
        return false;
    }

    @ConfigItem(position = 5, section = frameSettings, keyName = "ratioSpacing", name = "\u00a0", description = "")
    default Void ratioSpacing()
    {
        return null;
    }

    @ConfigItem(position = 6, section = frameSettings, keyName = "scaleHeading",
        name = "<html><b>Fixed-style</b></html>", description = "")
    default Void scaleHeading()
    {
        return null;
    }

    @ConfigItem(position = 7, section = frameSettings, keyName = "preset", name = "Game scale",
        description = "Sets the size of Fixed-style.<br>In game, select Resizable - Classic layout.")
    default Preset preset()
    {
        return Preset.CLASSIC;
    }

    @Range(min = 100, max = 400)
    @Units(Units.PERCENT)
    @ConfigItem(position = 8, section = frameSettings, keyName = "percent",
        name = SUBSETTING + "Custom scale",
        description = SUBSETTING_HELP + "Choose Custom under Game scale.<br>Enter a value from 100% to 400%.")
    default int percent()
    {
        return 118;
    }

    @ConfigItem(position = 2, section = appearance, keyName = "scaleSpacing", name = "\u00a0", description = "")
    default Void scaleSpacing()
    {
        return null;
    }

    @Range(min = -7680, max = 7680)
    @ConfigItem(position = 0, section = appearance, keyName = "dx", name = "Horizontal offset",
        description = "Positive moves right. Negative moves left.<br>Zero centers the game.")
    default int dx()
    {
        return 0;
    }

    @Range(min = -4320, max = 4320)
    @ConfigItem(position = 1, section = appearance, keyName = "dy", name = "Vertical offset",
        description = "Positive moves down. Negative moves up.<br>Zero centers the game.")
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
        description = "Choose a solid color for the margins around the game.")
    default Background background()
    {
        return Background.ESPRESSO;
    }

    @ConfigItem(position = 9, section = frameSettings, keyName = "largeBank", name = "Large bank",
        description = "Use the chat area for extra bank rows.<br>Click a chat tab to show messages.<br>"
            + "Click the active tab again to expand the bank.")
    default boolean largeBank()
    {
        return true;
    }

    @ConfigItem(position = 10, section = frameSettings, keyName = ALLOW_CHAT_MINIMIZATION, name = "Minimizable chat",
        description = "In Resizable Classic, click the active tab to hide chat and enlarge the view.<br>"
            + "Transparent chat always lets you do this.<br>"
            + "Click a tab to reopen chat. With this on, closing the bank<br>"
            + "restores your previous chat visibility.")
    default boolean allowChatMinimization()
    {
        return false;
    }
}
