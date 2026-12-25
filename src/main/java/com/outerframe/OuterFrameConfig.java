package com.outerframe;

import java.awt.Color;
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
    String BACKGROUND = "background";
    String PANEL_BACKGROUND = "panelBackground";
    String ALLOW_CHAT_MINIMIZATION = "allowChatMinimization";

    // Swing shrinks the empty cell as the scrollbar takes space. RuneLite appends
    // a colon and a line break to the name in tooltips, so close the table at
    // the start of the description to keep the colon beside the label.
    String SUBSETTING = "<html><body><table cellpadding=0 cellspacing=0><tr><td width=100></td>"
        + "<td nowrap style='padding-right:7px'>";
    String SUBSETTING_HELP = "</td></tr></table>";

    @ConfigSection(name = "General Settings", description = "Choose the frame size, style, position and background.",
        position = 0, closedByDefault = false)
    String generalSettings = "generalSettings";

    @ConfigSection(name = "Fixed-style Options", description = "Customize the bank and chat in Fixed-style.",
        position = 1, closedByDefault = true)
    String fixedStyleOptions = "fixedStyleOptions";

    @ConfigSection(name = "Overlay Panels",
        description = "Alt-drag overlays into panels around the game.",
        position = 2, closedByDefault = true)
    String extraPanels = "extraPanels";

    @ConfigItem(position = 0, keyName = "leftPanel", name = "Left panel", section = extraPanels,
        description = "Alt-drag overlays into a panel to the left of the game.<br>"
            + "Extends to the bottom corner.")
    default boolean leftPanel()
    {
        return false;
    }

    @ConfigItem(position = 1, keyName = "rightPanel", name = "Right panel", section = extraPanels,
        description = "Alt-drag overlays into a panel to the right of the game.<br>"
            + "Extends to the bottom corner.")
    default boolean rightPanel()
    {
        return false;
    }

    @ConfigItem(position = 2, keyName = "bottomPanel", name = "Bottom panel", section = extraPanels,
        description = "Alt-drag overlays into a panel below the game.<br>"
            + "Matches the width of the game.")
    default boolean bottomPanel()
    {
        return false;
    }

    @ConfigItem(position = 3, keyName = "header", name = "Header", section = extraPanels,
        description = "Add a stone header above the game and any side panels.<br>"
            + "Alt-drag overlays onto it.")
    default boolean header()
    {
        return false;
    }

    @ConfigItem(position = 4, keyName = "clearViewPanel", name = "Clear View Panel", section = extraPanels,
        description = "Turn off for floating, borderless controls without a backdrop or shadow.<br>"
            + "Applies to Clear View and to Fixed-style in Modern.")
    default boolean clearViewPanel()
    {
        return true;
    }

    @ConfigItem(position = 5, keyName = PANEL_BACKGROUND, name = "Panel background", section = extraPanels,
        description = "Choose a color for overlay panels.<br>"
            + "Default keeps the original dark brown.<br>All colors have a fine stone grain except Black.")
    default PanelBackground panelBackground()
    {
        return PanelBackground.DEFAULT;
    }

    enum Preset
    {
        OFF("Off", -2),
        CLASSIC("100% (native)", 100),
        SMALL("110%", 110),
        PROPORTIONAL("118%", 118),
        ROOMY("125%", 125),
        MEDIUM("150%", 150),
        LARGE("175%", 175),
        DOUBLE("200%", 200),
        XL("250%", 250),
        TRIPLE("300%", 300),
        QUAD("400%", 400),
        CUSTOM("Custom", -1);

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

    @ConfigItem(position = 0, section = generalSettings, keyName = "preset", name = "Frame size",
        description = "Resize the game frame. Fixed-style also scales the interface.<br>Off restores the game layout.")
    default Preset preset()
    {
        return Preset.CLASSIC;
    }

    @Range(min = 100, max = 400)
    @Units(Units.PERCENT)
    @ConfigItem(position = 1, section = generalSettings, keyName = "percent",
        name = SUBSETTING + "Custom size",
        description = SUBSETTING_HELP + "Choose Custom under Frame size.<br>Enter a value from 100% to 400%.")
    default int percent()
    {
        return 118;
    }

    enum FrameStyle
    {
        NATIVE("Native"), CLEAR_VIEW("Clear View"), FIXED_STYLE("Fixed-style");

        private final String label;
        FrameStyle(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }

    @ConfigItem(position = 2, section = generalSettings, keyName = "frameStyle", name = "Frame style",
        description = "Native keeps the usual game layout.<br>"
            + "Clear View moves the minimap, inventory and chat outside the scene.<br>"
            + "Use Stretched Mode to scale the interface in either style.<br><br>"
            + "Fixed-style scales the entire frame. In Modern, transparent<br>"
            + "or minimized chat extends the view behind the tabs.<br>"
            + "Choose Resizable Classic in game for the full fixed layout.")
    default FrameStyle frameStyle()
    {
        return FrameStyle.NATIVE;
    }

    @ConfigItem(position = 3, section = generalSettings, keyName = "scaleSpacing", name = "\u00a0", description = "")
    default Void scaleSpacing()
    {
        return null;
    }

    @Range(min = -7680, max = 7680)
    @ConfigItem(position = 4, section = generalSettings, keyName = "dx", name = "Horizontal offset",
        description = "Positive moves right. Negative moves left.<br>Zero centers the layout.")
    default int dx()
    {
        return 0;
    }

    @Range(min = -4320, max = 4320)
    @ConfigItem(position = 5, section = generalSettings, keyName = "dy", name = "Vertical offset",
        description = "Positive moves down. Negative moves up.<br>Zero centers the layout.")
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

    enum PanelBackground
    {
        DEFAULT(null), BLACK(Background.BLACK), ESPRESSO(Background.ESPRESSO),
        WALNUT(Background.WALNUT), SAND(Background.SAND);

        final Color color;
        private final String label;

        PanelBackground(Background base)
        {
            color = base == null ? new Color(0x281f1b) : base.color;
            label = base == null ? "Default" : base.toString();
        }

        @Override public String toString() { return label; }
    }

    @ConfigItem(position = 6, section = generalSettings, keyName = BACKGROUND, name = "Background",
        description = "Choose a solid color for the margins around the game.")
    default Background background()
    {
        return Background.ESPRESSO;
    }

    @ConfigItem(position = 0, section = fixedStyleOptions, keyName = "largeBank", name = "Large bank",
        description = "Use the chat area for extra bank rows.<br>Click a chat tab to show messages.<br>"
            + "Click the active tab again to expand the bank.")
    default boolean largeBank()
    {
        return true;
    }

    @ConfigItem(position = 1, section = fixedStyleOptions, keyName = ALLOW_CHAT_MINIMIZATION, name = "Minimizable chat",
        description = "In Resizable Classic, click the active tab to hide chat and enlarge the view.<br>"
            + "Click a tab to reopen chat. With this on, closing the bank<br>"
            + "restores your previous chat visibility.")
    default boolean allowChatMinimization()
    {
        return false;
    }
}
