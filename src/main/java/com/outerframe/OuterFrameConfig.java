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
    String GAME_SIZE = "gameSize";
    String KEEP_RATIO = "keepClassicRatio";
    String INTERFACE_SCALE = "interfaceScale";
    String BACKGROUND = "background";
    String PANEL_BACKGROUND = "panelBackground";
    String ALLOW_CHAT_MINIMIZATION = "allowChatMinimization";

    @ConfigSection(name = "General Settings", description = "Choose the game size, frame style, position and background.",
        position = 0, closedByDefault = false)
    String generalSettings = "generalSettings";

    @ConfigSection(name = "Fixed-style Options", description = "Choose the scale, bank and chat options for Fixed-style.",
        position = 1, closedByDefault = false)
    String fixedStyleOptions = "fixedStyleOptions";

    @ConfigSection(name = "Overlay Panels",
        description = "Alt-drag overlays into panels around the game.",
        position = 2, closedByDefault = false)
    String extraPanels = "extraPanels";

    @ConfigItem(position = 0, keyName = "header", name = "Header", section = extraPanels,
        description = "Add a stone header above the game and any side panels.<br>"
            + "Alt-drag overlays onto it.")
    default boolean header()
    {
        return false;
    }

    @ConfigItem(position = 1, keyName = "clearViewPanel", name = "Clear View backdrop", section = extraPanels,
        description = "Add stone behind the minimap, inventory and chat<br>"
            + "in Clear View and Modern Fixed-style.<br>"
            + "Matches the Header even when it's off.<br>"
            + "Turn off for floating, borderless controls without shadows.")
    default boolean clearViewPanel()
    {
        return true;
    }

    @ConfigItem(position = 2, section = extraPanels, keyName = "panelSpacing", name = "\u00a0", description = "")
    default Void panelSpacing()
    {
        return null;
    }

    @ConfigItem(position = 3, keyName = "leftPanel", name = "Left panel", section = extraPanels,
        description = "Alt-drag overlays into a panel to the left of the game.<br>"
            + "Extends to the bottom corner.")
    default boolean leftPanel()
    {
        return false;
    }

    @ConfigItem(position = 4, keyName = "rightPanel", name = "Right panel", section = extraPanels,
        description = "Alt-drag overlays into a panel to the right of the game.<br>"
            + "Extends to the bottom corner.")
    default boolean rightPanel()
    {
        return false;
    }

    @ConfigItem(position = 5, keyName = "bottomPanel", name = "Bottom panel", section = extraPanels,
        description = "Alt-drag overlays into a panel below the game.<br>"
            + "Matches the width of the game.")
    default boolean bottomPanel()
    {
        return false;
    }

    @ConfigItem(position = 6, keyName = PANEL_BACKGROUND, name = "Panel background", section = extraPanels,
        description = "Choose a background for the left, right and bottom panels only.<br>"
            + "Walnut is the default.<br>"
            + "Stone matches the Header and Clear View backdrop.")
    default PanelBackground panelBackground()
    {
        return PanelBackground.WALNUT;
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

    // Retain the original keys for older clients. They only seed the new settings once.
    @ConfigItem(keyName = "preset", name = "Previous preset", description = "", hidden = true)
    default Preset preset()
    {
        return Preset.CLASSIC;
    }

    @ConfigItem(keyName = "percent", name = "Previous custom scale", description = "", hidden = true)
    default int percent()
    {
        return 118;
    }

    @ConfigItem(position = 0, section = generalSettings, keyName = GAME_SIZE, name = "Game size",
        description = "Set the width and height of your game in Native or Clear View.<br>"
            + "Clear View adds the controls outside this area.<br>"
            + "Your size returns when the window has room.<br>"
            + "For Fixed-style, use Interface scale.")
    default Dimension gameSize()
    {
        return new Dimension(765, 503);
    }

    @ConfigItem(position = 1, section = generalSettings, keyName = KEEP_RATIO, name = "Keep classic ratio",
        description = "Ignores height to preserve the classic 765 × 503 ratio.<br>"
            + "Adjust width above to your comfort.")
    default boolean keepClassicRatio()
    {
        return false;
    }

    enum FrameStyle
    {
        NATIVE("Native"), CLEAR_VIEW("Clear View"), FIXED_STYLE("Fixed-style"), OFF("Off");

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
            + "Choose Resizable Classic in game for the full fixed layout.<br>Off restores the game layout.")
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
        BLACK(Background.BLACK), ESPRESSO(Background.ESPRESSO),
        WALNUT(Background.WALNUT), SAND(Background.SAND),
        STONE("Stone", new Color(PanelSkin.HEADER_RGB));

        final Color color;
        private final String label;

        PanelBackground(Background base)
        {
            this(base.toString(), base.color);
        }

        PanelBackground(String label, Color color)
        {
            this.label = label;
            this.color = color;
        }

        @Override public String toString() { return label; }
    }

    @ConfigItem(position = 6, section = generalSettings, keyName = BACKGROUND, name = "Background",
        description = "Choose a solid color for the margins around the game.")
    default Background background()
    {
        return Background.ESPRESSO;
    }

    @Range(min = 100, max = 400)
    @Units(Units.PERCENT)
    @ConfigItem(position = 0, section = fixedStyleOptions, keyName = INTERFACE_SCALE, name = "Interface scale",
        description = "Scale the entire game and interface in Fixed-style.<br>"
            + "Choose 100% to 400%. Your scale returns when there’s room.")
    default int interfaceScale()
    {
        return 100;
    }

    @ConfigItem(position = 1, section = fixedStyleOptions, keyName = "largeBank", name = "Large bank",
        description = "Use the chat area for extra bank rows.<br>Click a chat tab to show messages.<br>"
            + "Click the active tab again to expand the bank.")
    default boolean largeBank()
    {
        return true;
    }

    @ConfigItem(position = 2, section = fixedStyleOptions, keyName = ALLOW_CHAT_MINIMIZATION, name = "Minimizable chat",
        description = "In Resizable Classic, click the active tab to hide chat and enlarge the view.<br>"
            + "Click a tab to reopen chat. With this on, closing the bank<br>"
            + "restores your previous chat visibility.")
    default boolean allowChatMinimization()
    {
        return false;
    }
}
