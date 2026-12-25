package com.outerframe;

import com.outerframe.atlas.MapPlacement;
import java.awt.Color;
import lombok.RequiredArgsConstructor;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Keybind;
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
    Color DEFAULT_WALK_COLOR = new Color(255, 233, 28);
    Color DEFAULT_JUMP_COLOR = new Color(190, 120, 255);

    String MAP_TITLE = "Enable Reframe's Map";
    String MAP_OPT_IN = "localMapEnabled";
    // Stable profile key used by earlier versions, independent of the label.
    String SHOW_MAP_PANEL = "pinMapStrip";
    String MAP_MODERN_BOUNDS = "mapModernBounds";

    // Swing shrinks the empty cell as the scrollbar takes space. RuneLite appends
    // a colon and a line break to the name in tooltips, so close the table at
    // the start of the description to keep the colon beside the label.
    String SUBSETTING = "<html><body><table cellpadding=0 cellspacing=0><tr><td width=100></td>"
        + "<td nowrap style='padding-right:7px'>";
    String SUBSETTING_HELP = "</td></tr></table>";

    @ConfigSection(name = "General Settings", description = "Choose the frame size, style, position, background and Combat & XP bar.",
        position = 0, closedByDefault = false)
    String generalSettings = "generalSettings";

    @ConfigSection(name = "Fixed-style Options", description = "Customize the bank and chat in Fixed-style.",
        position = 1, closedByDefault = true)
    String fixedStyleOptions = "fixedStyleOptions";

    @ConfigSection(name = "Map Options", description = "Turn on the map, set its shortcuts and zoom, and dock it beside the game.",
        position = 7, closedByDefault = true)
    String mapDisplay = "map";

    @ConfigSection(name = "Overlay Panels",
        description = "Alt-drag overlays into panels around the game, with or without a map.",
        position = 8, closedByDefault = true)
    String extraPanels = "extraPanels";

    @ConfigItem(position = 0, keyName = MAP_OPT_IN, name = MAP_TITLE, section = mapDisplay,
        description = "Uses bundled map pictures and game data on this client.<br>"
            + "Dock it in Classic or Modern or open it on demand in any layout.")
    default boolean pinnedMap()
    {
        return false;
    }

    @ConfigItem(position = 1, keyName = "mapHotkey", name = "Map hotkey", section = mapDisplay,
        description = "Open the map in your default view or close either view.<br>Closing it restores the docked map when enabled.<br>"
            + "OSRS keeps Ctrl+M for special maps when enabled in game.")
    default Keybind mapHotkey()
    {
        return Keybind.NOT_SET;
    }

    @ConfigItem(position = 2, keyName = "globeExpands", name = "Use OSRS globe", section = mapDisplay,
        description = "Left-click the OSRS globe to open Reframe's map.<br>"
            + "Right-click and choose Floating World Map or<br>"
            + "Fullscreen World Map to open that view in Reframe.<br>"
            + "Special maps such as the Gauntlet stay with OSRS.<br>Other globe actions stay unchanged.")
    default boolean globeExpands()
    {
        return true;
    }

    @ConfigItem(position = 3, keyName = "fullScreenDefault", section = mapDisplay,
        name = "Open in fullscreen",
        description = "Cover the whole game frame, including chat<br>"
            + "and inventory. The margins stay visible.<br>"
            + "Leave off to cover just the 3D view in Clear View,<br>Fixed-style and Fixed Mode.<br>"
            + "Applies to the panel button, hotkey and OSRS globe shortcut.")
    default boolean fullScreenDefault()
    {
        return false;
    }

    /** The map can still open on demand if no panel is shown. */
    static boolean panelEnabled(OuterFrameConfig config)
    {
        return config.showMapPanel() && config.preset() != Preset.OFF;
    }

    @RequiredArgsConstructor
    enum Snap
    {
        BOTTOM("Bottom"),
        TOP("Top"),
        LEFT("Left"),
        RIGHT("Right");

        private final String label;

        @Override
        public String toString()
        {
            return label;
        }

        // RuneLite's config proxy only implements annotated instance methods.
        public static Snap from(OuterFrameConfig config)
        {
            boolean invert = config.invertMapSide();
            if (config.verticalMap())
            {
                return invert ? RIGHT : LEFT;
            }
            return invert ? TOP : BOTTOM;
        }
    }

    @ConfigItem(position = 8, keyName = SHOW_MAP_PANEL, name = "Enable Docked Map", section = mapDisplay,
        description = "Show the map in a margin beside the game.<br>Minimize hides the dock without moving the game.<br>"
            + "Requires Classic or Modern, Reframe's map and an active Frame size.")
    default boolean showMapPanel()
    {
        return false;
    }

    @ConfigItem(position = 9, keyName = "verticalMap", name = "Portrait mode", section = mapDisplay,
        description = "Dock a tall map on the left with controls below it.<br>Turn off for a wide map below the game with controls on the right.")
    default boolean verticalMap()
    {
        return false;
    }

    @ConfigItem(position = 10, keyName = "invertMapSide", name = "Switch sides", section = mapDisplay,
        description = "Move the map from bottom to top.<br>In Portrait mode, move it from left to right.<br>Saved Resizable positions take priority.")
    default boolean invertMapSide()
    {
        return false;
    }

    @Range(min = 0, max = MapPlacement.MAX_GAP)
    @Units(Units.PIXELS)
    @ConfigItem(position = 11, keyName = "mapGap", name = "Dock padding", section = mapDisplay,
        description = "Gap in pixels between the game and the docked map.<br>Try 48 for a row of infoboxes. The gap shrinks in tight spaces.")
    default int mapGap()
    {
        return MapPlacement.DEFAULT_GAP;
    }

    @ConfigItem(position = 12, keyName = "fillGap", section = mapDisplay,
        name = SUBSETTING + "Fill padding",
        description = SUBSETTING_HELP + "Turn the gap between the game and map into an overlay panel.<br>"
            + "At 0 px, the panel is 64 px tall or 210 px wide in Portrait mode.<br>"
            + "Applies to Compact and Fill to edge.")
    default boolean fillGap()
    {
        return false;
    }

    @RequiredArgsConstructor
    enum MapSizing
    {
        FIT("Compact"),
        FILL("Fill to edge"),
        CUSTOM("Resizable");

        private final String label;

        @Override
        public String toString()
        {
            return label;
        }
    }

    @ConfigItem(position = 13, keyName = "fillPanelCorners", name = "Fill panel corners", section = mapDisplay,
        description = "Extend the horizontal map under side panels instead of showing the stone compass.<br>"
            + "Applies to Compact and Fill to edge. Resizable maps keep their own bounds.")
    default boolean fillPanelCorners()
    {
        return false;
    }

    @ConfigItem(position = 14, keyName = "mapSizing", name = "Dock size", section = mapDisplay,
        description = "Compact aligns the dock with the game.<br>Fill to edge uses the remaining space.<br>Resizable lets you move and resize the dock.")
    default MapSizing mapSizing()
    {
        return MapSizing.FIT;
    }

    @ConfigItem(position = 15, keyName = "lockMapSize", section = mapDisplay,
        name = SUBSETTING + "Lock position and size",
        description = SUBSETTING_HELP + "Lock the position and size of a Resizable dock.<br>You can still drag the map to pan.")
    default boolean lockMapSize()
    {
        return false;
    }

    @ConfigItem(position = 0, keyName = "leftPanel", name = "Left panel", section = extraPanels,
        description = "Alt-drag overlays into a panel to the left of the game.<br>"
            + "Extends to the bottom corner, with or without a map.")
    default boolean leftPanel()
    {
        return false;
    }

    @ConfigItem(position = 1, keyName = "rightPanel", name = "Right panel", section = extraPanels,
        description = "Alt-drag overlays into a panel to the right of the game.<br>"
            + "Extends to the bottom corner, with or without a map.")
    default boolean rightPanel()
    {
        return false;
    }

    @ConfigItem(position = 2, keyName = "bottomPanel", name = "Bottom panel", section = extraPanels,
        description = "Alt-drag overlays into a panel below the game.<br>"
            + "Matches the width of the game, with or without a map.")
    default boolean bottomPanel()
    {
        return false;
    }

    @ConfigItem(position = 3, keyName = "clearViewPanel", name = "Clear View Panel", section = extraPanels,
        description = "Turn off for floating, borderless controls without a backdrop or shadow.<br>"
            + "Applies to Clear View and to Fixed-style in Modern.")
    default boolean clearViewPanel()
    {
        return true;
    }

    @ConfigItem(position = 4, keyName = PANEL_BACKGROUND, name = "Panel background", section = extraPanels,
        description = "Choose a color for overlay panels and filled map padding.<br>"
            + "Default keeps the original dark brown.<br>All colors have a fine stone grain except Black.")
    default PanelBackground panelBackground()
    {
        return PanelBackground.DEFAULT;
    }

    @ConfigItem(keyName = "mapHorizontalBounds", name = "", description = "", hidden = true)
    default String mapHorizontalBounds()
    {
        return "";
    }

    @ConfigItem(keyName = "mapVerticalBounds", name = "", description = "", hidden = true)
    default String mapVerticalBounds()
    {
        return "";
    }

    @ConfigItem(keyName = MAP_MODERN_BOUNDS, name = "", description = "", hidden = true)
    default String mapModernBounds()
    {
        return "";
    }

    // Blank label rows keep each control aligned with its own caption.
    // As with the setup note, Void and a null default leave profiles untouched.
    @ConfigItem(position = 4, keyName = "zoomSpacing", section = mapDisplay, name = "\u00a0", description = "")
    default Void zoomSpacing()
    {
        return null;
    }

    @Range(min = 1, max = 9)
    @ConfigItem(position = 5, keyName = "defaultZoom", name = "Default zoom", section = mapDisplay,
        description = "Zoom used by Reset Zoom and Center Map. 1 is far out and 9 is close up.")
    default int defaultZoom()
    {
        return 6;
    }

    @ConfigItem(position = 6, keyName = "routeNote", description = "", section = mapDisplay,
        name = "<html>&nbsp;<br><font color='#FFFFFF'>If using "
            + "<font color='#FF981F'>Shortest Path Plugin</font>,<br>"
            + "Shift + left-click to set<br>or clear a route.</font></html>")
    default Void routeNote()
    {
        return null;
    }

    // A caption, not a control: everything below it in Map Options belongs to the dock.
    @ConfigItem(position = 7, keyName = "dockHeading", description = "", section = mapDisplay,
        name = "<html>&nbsp;<div style='border-top:1px solid #4D4D4D;padding-top:3px;width:154px'>"
            + "<font color='#DC8A00'><b>Docked Map</b></font></div></html>")
    default Void dockHeading()
    {
        return null;
    }

    enum Preset
    {
        OFF("Off (map only)", -2),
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
        description = "Resize the game frame. Fixed-style also scales the interface.<br>Off keeps the map only.")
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
        description = "Positive moves right. Negative moves left.<br>Zero is the center adjusted to fit a docked map.")
    default int dx()
    {
        return 0;
    }

    @Range(min = -4320, max = 4320)
    @ConfigItem(position = 5, section = generalSettings, keyName = "dy", name = "Vertical offset",
        description = "Positive moves down. Negative moves up.<br>Zero is the center adjusted to fit a docked map.")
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

    @ConfigItem(position = 7, section = generalSettings, keyName = "bankSpacing", name = "\u00a0", description = "")
    default Void bankSpacing()
    {
        return null;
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

    @ConfigItem(position = 10, section = generalSettings, keyName = "topPanel", name = "Combat & XP bar",
        description = "Shows boss and target HP above the game,<br>"
            + "with up to three recent skills. Click above the minimap<br>"
            + "to track one skill or Total XP. Hover for exact XP.<br>"
            + "The × clears XP from this bar. A ~ marks estimated HP.<br>"
            + "Keep Show boss health overlay on in OSRS for exact HP.<br>"
            + "Reframe hides the duplicate when it can show the full bar.")
    default boolean topPanel()
    {
        return false;
    }

    @ConfigItem(position = 11, section = generalSettings, keyName = "transparentBar",
        name = SUBSETTING + "Transparent bar",
        description = SUBSETTING_HELP + "Show Combat & XP without a stone frame.<br>"
            + "Side panels start at the top of the game.")
    default boolean transparentBar()
    {
        return true;
    }

    @ConfigItem(position = 12, section = generalSettings, keyName = "showVirtualLevels",
        name = SUBSETTING + "Show virtual levels",
        description = SUBSETTING_HELP + "Show progress past level 99 in the Combat & XP bar.<br>"
            + "Skill priority stays the same.")
    default boolean showVirtualLevels()
    {
        return true;
    }

    @Range(min = 0, max = Integer.MAX_VALUE)
    @Units(Units.SECONDS)
    @ConfigItem(position = 13, section = generalSettings, keyName = "xpTimeout",
        name = SUBSETTING + "XP display time",
        description = SUBSETTING_HELP + "How long each recent skill stays visible after its last XP gain.<br>"
            + "Enter seconds, or 0 for no timeout.<br>"
            + "Pinned skills and Total XP stay until you change or clear them.")
    default int xpTimeout()
    {
        return TopPanel.DEFAULT_XP_TIMEOUT;
    }

    /** The map's Icons panel: kinds of icons hidden (one per line). */
    @ConfigItem(keyName = "iconsOff", name = "", description = "", hidden = true)
    default String iconsOff()
    {
        return "";
    }

    @ConfigItem(keyName = "questStatus", name = "", description = "", hidden = true)
    default boolean questStatus()
    {
        return true;
    }

    @ConfigItem(keyName = "hideCompletedQuests", name = "", description = "", hidden = true)
    default boolean hideCompletedQuests()
    {
        return false;
    }

    @ConfigItem(keyName = "markLocked", name = "", description = "", hidden = true)
    default boolean markLocked()
    {
        return true;
    }

    @ConfigItem(keyName = "onlyUsable", name = "", description = "", hidden = true)
    default boolean onlyUsable()
    {
        return false;
    }

    @ConfigItem(keyName = "iconSize", name = "", description = "", hidden = true)
    default int iconSize()
    {
        return 18;
    }

    /** Icon kinds whose destination lines are hidden. */
    @ConfigItem(keyName = "linesOff", name = "", description = "", hidden = true)
    default String linesOff()
    {
        return "FAIRY_RING";
    }

    @ConfigItem(keyName = "showLabels", name = "", description = "", hidden = true)
    default boolean showLabels()
    {
        return true;
    }

    // Retain preferences for builds with pathfinding, without exposing inactive controls.
    @ConfigItem(hidden = true, keyName = "routeGame", name = "Show in game",
        description = "Draw the path and next action in the game view. Reframe's map always shows the route.")
    default boolean routeGame()
    {
        return true;
    }

    @ConfigItem(hidden = true, keyName = "routeMinimap", name = "Show on minimap",
        description = "Draw route dots on the OSRS minimap independently of the game view.")
    default boolean routeMinimap()
    {
        return false;
    }

    @ConfigItem(hidden = true, keyName = "routeStyle", name = "Path style",
        description = "Choose how the route looks on the ground in the game view.")
    default RouteStyle routeStyle()
    {
        return RouteStyle.TILES;
    }

    @ConfigItem(hidden = true, keyName = "routeColor", name = "Walk color",
        description = "Walking sections of the route.")
    default Color routeColor()
    {
        return DEFAULT_WALK_COLOR;
    }

    @ConfigItem(hidden = true, keyName = "routeJumpColor", name = "Transport color",
        description = "Teleports, transports and passages.")
    default Color routeJumpColor()
    {
        return DEFAULT_JUMP_COLOR;
    }

    @Range(min = 1, max = 16)
    @Units(Units.PIXELS)
    @ConfigItem(hidden = true, keyName = "routeLineWidth", name = "Line width",
        description = "Line thickness in the game view for Lines or Lines with arrows.")
    default int routeLineWidth()
    {
        return 3;
    }

    @Range(min = 0, max = 255)
    @ConfigItem(hidden = true, keyName = "routeTileFill", name = "Tile fill opacity",
        description = "Tile fill in the game view. 0 is transparent and 255 is solid.")
    default int routeTileFill()
    {
        return 75;
    }

    @Range(min = 0, max = 255)
    @ConfigItem(hidden = true, keyName = "routeTileBorder", name = "Tile border opacity",
        description = "Tile outline in the game view. 0 hides the border and 255 is solid.")
    default int routeTileBorder()
    {
        return 0;
    }

    @ConfigItem(hidden = true, keyName = "routeTileWidth", name = "Tile border width",
        description = "Tile border thickness from 0.5 to 8 pixels. Increase border opacity to see the outline.")
    default double routeTileWidth()
    {
        return 1.5;
    }

    @RequiredArgsConstructor
    enum RouteStyle
    {
        TILES("Tiles"),
        LINES("Lines"),
        ARROWS("Lines with arrows");

        final String name;

        @Override
        public String toString()
        {
            return name;
        }
    }
}
