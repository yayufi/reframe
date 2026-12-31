package com.outerframe;

import com.outerframe.atlas.MapPlacement;
import java.awt.Color;
import java.awt.Dimension;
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
    String FRAME_STYLE = "frameStyle";
    String BACKGROUND = "background";
    String COMPACT_MARGINS = "compactMargins";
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

    @ConfigSection(name = "Frame Settings", description = "Choose a frame style and adjust its settings.",
        position = 0, closedByDefault = false)
    String frameSettings = "frameSettings";

    @ConfigSection(name = "Position & Appearance", description = "Move the game frame and choose its background.",
        position = 1, closedByDefault = false)
    String appearance = "appearance";

    // The map is turned off in this version. Its settings stay hidden so saved profiles
    // keep their values until a later update removes the unused map code.
    String mapDisplay = "map";
    String mapPanelLayout = "mapPanelLayout";

    @ConfigItem(position = 0, keyName = MAP_OPT_IN, name = MAP_TITLE, section = mapDisplay, hidden = true,
        description = "Uses bundled map pictures and game data on this client.<br>"
            + "Dock it in Resizable - Classic or open it on demand in any layout.")
    default boolean pinnedMap()
    {
        return false;
    }

    @ConfigItem(position = 1, keyName = "mapHotkey", name = "Map hotkey", section = mapDisplay, hidden = true,
        description = "Open the map in your default view or close either view.<br>Closing it restores the docked map when enabled.<br>"
            + "OSRS keeps Ctrl+M for special maps when enabled in game.")
    default Keybind mapHotkey()
    {
        return Keybind.NOT_SET;
    }

    @ConfigItem(position = 2, keyName = "globeExpands", name = "Use OSRS globe", section = mapDisplay, hidden = true,
        description = "Left-click the OSRS globe to open Reframe's map.<br>"
            + "Right-click and choose Floating World Map or<br>"
            + "Fullscreen World Map to open that view in Reframe.<br>"
            + "Both open the same map in Fixed Mode.<br>"
            + "Special maps such as the Gauntlet stay with OSRS.<br>Other globe actions stay unchanged.")
    default boolean globeExpands()
    {
        return true;
    }

    @ConfigItem(position = 3, keyName = "fullScreenDefault", section = mapDisplay, hidden = true,
        name = "Fullscreen spans entire client",
        description = "By default, open the map across the entire RuneLite window,<br>"
            + "including the margins. The RuneLite sidebar stays visible.<br>"
            + "Applies to the panel button, hotkey and OSRS globe shortcut.<br>"
            + "Leave off in Modern for a movable, resizable map.<br>"
            + "Fixed Mode already fills the game canvas and ignores this setting.")
    default boolean fullScreenDefault()
    {
        return false;
    }

    /** The map can still open on demand if no panel is shown. */
    static boolean panelEnabled(OuterFrameConfig config)
    {
        return config.showMapPanel();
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

    @ConfigItem(position = 0, keyName = SHOW_MAP_PANEL, name = "Enable Docked Map", section = mapPanelLayout, hidden = true,
        description = "Show the map in a margin beside the game.<br>Minimize hides the dock without moving the game.<br>"
            + "Requires Resizable - Classic, Reframe's map and an active Classic scale.")
    default boolean showMapPanel()
    {
        return true;
    }

    @ConfigItem(position = 1, keyName = "verticalMap", name = "Portrait mode", section = mapPanelLayout, hidden = true,
        description = "Dock a tall map on the left with controls below it.<br>Turn off for a wide map below the game with controls on the right.")
    default boolean verticalMap()
    {
        return false;
    }

    @ConfigItem(position = 2, keyName = "invertMapSide", name = "Switch sides", section = mapPanelLayout, hidden = true,
        description = "Move the map from bottom to top.<br>In Portrait mode, move it from left to right.<br>Saved Resizable positions take priority.")
    default boolean invertMapSide()
    {
        return false;
    }

    @Range(min = 0, max = MapPlacement.MAX_GAP)
    @Units(Units.PIXELS)
    @ConfigItem(position = 3, keyName = "mapGap", name = "Panel padding", section = mapPanelLayout, hidden = true,
        description = "Gap in pixels between the game and the map panel.<br>Try 48 for a row of infoboxes. The gap shrinks in tight spaces.")
    default int mapGap()
    {
        return MapPlacement.DEFAULT_GAP;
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

    @ConfigItem(position = 4, keyName = "mapSizing", name = "Panel size", section = mapPanelLayout, hidden = true,
        description = "Compact aligns the panel with the game.<br>Fill to edge uses the remaining space.<br>Resizable lets you move and resize the panel.")
    default MapSizing mapSizing()
    {
        return MapSizing.FIT;
    }

    @ConfigItem(position = 5, keyName = "lockMapSize", section = mapPanelLayout, hidden = true,
        name = SUBSETTING + "Lock position and size",
        description = SUBSETTING_HELP + "Lock the position and size of a Resizable map panel.<br>You can still drag the map to pan.")
    default boolean lockMapSize()
    {
        return false;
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
    @ConfigItem(position = 4, keyName = "zoomSpacing", section = mapDisplay, hidden = true, name = "\u00a0", description = "")
    default Void zoomSpacing()
    {
        return null;
    }

    @Range(min = 1, max = 9)
    @ConfigItem(position = 5, keyName = "defaultZoom", name = "Default zoom", section = mapDisplay, hidden = true,
        description = "Zoom used by Reset Zoom and Center Map. 1 is far out and 9 is close up.")
    default int defaultZoom()
    {
        return 6;
    }

    @ConfigItem(position = 6, keyName = "routeNote", description = "", section = mapDisplay, hidden = true,
        name = "<html>&nbsp;<br><font color='#FFFFFF'>If using "
            + "<font color='#FF981F'>Shortest Path Plugin</font>,<br>"
            + "Shift + left-click to set<br>or clear a route.</font></html>")
    default Void routeNote()
    {
        return null;
    }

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
            + "This is the whole game, including the minimap, inventory and chat.<br>"
            + "The smallest size is 765 × 503.<br>"
            + "Resizable - Modern layout always uses this size.<br>"
            + "Needs a big enough window. Your size returns when there's room.<br>"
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

    @ConfigItem(position = 5, section = frameSettings, keyName = COMPACT_MARGINS, name = "Compact Clear View",
        description = "Brings the map, inventory and chat closer in Clear View.<br>The slight overlap is intentional.")
    default boolean compactMargins()
    {
        return false;
    }

    @ConfigItem(position = 6, section = frameSettings, keyName = "ratioSpacing", name = "\u00a0", description = "")
    default Void ratioSpacing()
    {
        return null;
    }

    @ConfigItem(position = 7, section = frameSettings, keyName = "scaleHeading",
        name = "<html><b>Fixed-style</b></html>", description = "")
    default Void scaleHeading()
    {
        return null;
    }

    @ConfigItem(position = 8, section = frameSettings, keyName = "preset", name = "Game scale",
        description = "Sets the size of Fixed-style.<br>In game, select Resizable - Classic layout.")
    default Preset preset()
    {
        return Preset.CLASSIC;
    }

    @Range(min = 100, max = 400)
    @Units(Units.PERCENT)
    @ConfigItem(position = 9, section = frameSettings, keyName = "percent",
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

    @ConfigItem(position = 10, section = frameSettings, keyName = "largeBank", name = "Large bank",
        description = "Use the chat area for extra bank rows.<br>Click a chat tab to show messages.<br>"
            + "Click the active tab again to expand the bank.")
    default boolean largeBank()
    {
        return true;
    }

    @ConfigItem(position = 11, section = frameSettings, keyName = ALLOW_CHAT_MINIMIZATION, name = "Minimizable chat",
        description = "In Resizable Classic, click the active tab to hide chat and enlarge the view.<br>"
            + "Transparent chat always lets you do this.<br>"
            + "Click a tab to reopen chat. With this on, closing the bank<br>"
            + "restores your previous chat visibility.")
    default boolean allowChatMinimization()
    {
        return false;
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
