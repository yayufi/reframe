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
    String ALLOW_CHAT_MINIMIZATION = "allowChatMinimization";
    Color DEFAULT_WALK_COLOR = new Color(255, 233, 28);
    Color DEFAULT_JUMP_COLOR = new Color(190, 120, 255);

    String MAP_TITLE = "Enable Reframe's Map";
    String MAP_OPT_IN = "localMapEnabled";
    // Stable profile key used by earlier versions, independent of the label.
    String SHOW_MAP_PANEL = "pinMapStrip";

    @ConfigItem(position = 6, keyName = MAP_OPT_IN, name = MAP_TITLE,
        description = "Uses bundled map pictures and game data on this client.<br>Show it beside the game or open it on demand.")
    default boolean pinnedMap()
    {
        return false;
    }

    @ConfigSection(name = "Map Options", description = "Set map visibility, shortcuts and default zoom.",
        position = 7, closedByDefault = true)
    String mapDisplay = "map";

    @ConfigSection(name = "Map Panel Layout",
        description = "Adjust the map panel beside the game.<br>Requires Show map panel and an active Classic scale.",
        position = 8, closedByDefault = true)
    String mapPanelLayout = "mapPanelLayout";

    @ConfigItem(position = 0, keyName = SHOW_MAP_PANEL, name = "Show map panel", section = mapDisplay,
        description = "Show a map panel in the margin beside the game.<br>Requires an active Classic scale.")
    default boolean showMapPanel()
    {
        return true;
    }

    @ConfigItem(position = 1, keyName = "mapHotkey", name = "Toggle map hotkey", section = mapDisplay,
        description = "Open the map in your default view or close either view.<br>Closing it restores the map panel when enabled.")
    default Keybind mapHotkey()
    {
        return Keybind.NOT_SET;
    }

    @ConfigItem(position = 2, keyName = "globeExpands", name = "Replace globe shortcuts", section = mapDisplay,
        description = "Left-click the OSRS globe to open Reframe's map.<br>"
            + "Right-click and choose Floating World Map or<br>"
            + "Fullscreen World Map to open that view in Reframe.<br>"
            + "Other globe actions stay unchanged.")
    default boolean globeExpands()
    {
        return true;
    }

    @ConfigItem(position = 3, keyName = "fullScreenDefault", name = "Open full screen by default", section = mapDisplay,
        description = "Expands the map across the entire RuneLite window,<br>"
            + "including the black margins. The RuneLite sidebar stays visible.<br>"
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

    @ConfigItem(position = 0, keyName = "verticalMap", name = "Vertical layout", section = mapPanelLayout,
        description = "Place the panel on the left with controls below the map.<br>When off, it starts below the game with controls on the right.")
    default boolean verticalMap()
    {
        return false;
    }

    @ConfigItem(position = 1, keyName = "invertMapSide", name = "Invert default side", section = mapPanelLayout,
        description = "Switch the panel to the top or, in vertical layout, the right.<br>Saved Resizable positions take priority.")
    default boolean invertMapSide()
    {
        return false;
    }

    @Range(min = 0, max = MapPlacement.MAX_GAP)
    @Units(Units.PIXELS)
    @ConfigItem(position = 2, keyName = "mapGap", name = "Panel padding", section = mapPanelLayout,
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

    @ConfigItem(position = 3, keyName = "mapSizing", name = "Panel size", section = mapPanelLayout,
        description = "Compact aligns the panel with the game.<br>Fill to edge uses the remaining space.<br>Resizable lets you move and resize the panel.")
    default MapSizing mapSizing()
    {
        return MapSizing.FIT;
    }

    @ConfigItem(position = 4, keyName = "lockMapSize", name = "Lock position and size", section = mapPanelLayout,
        description = "Keep a Resizable panel in place at its current size.<br>You can still drag the map to pan.")
    default boolean lockMapSize()
    {
        return false;
    }

    @ConfigItem(position = 5, keyName = "includeMapInScreenshots", name = "Include in screenshots", section = mapPanelLayout,
        description = "Include the pinned map panel in RuneLite screenshots.<br>Turn this off to reduce rendering work.")
    default boolean includeMapInScreenshots()
    {
        return true;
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

    @Range(min = 1, max = 9)
    @ConfigItem(position = 4, keyName = "defaultZoom", name = "Default zoom", section = mapDisplay,
        description = "Zoom used by Center Map. 1 is far out and 9 is close up.")
    default int defaultZoom()
    {
        return 6;
    }

    @ConfigItem(position = 5, keyName = "routeNote", description = "", section = mapDisplay,
        name = "<html>&nbsp;<br><font color='#FFFFFF'>If using "
            + "<font color='#FF981F'>Shortest Path Plugin</font>,<br>"
            + "Shift + left-click to set<br>or clear a route.</font></html>")
    default Void routeNote()
    {
        return null;
    }

    enum Preset
    {
        OFF("Off (map only)", -2),
        CLASSIC("100%  (native)", 100),
        SMALL("110%", 110),
        PROPORTIONAL("118%", 118),
        ROOMY("125%", 125),
        MEDIUM("150%", 150),
        LARGE("175%", 175),
        DOUBLE("200%  (2x)", 200),
        XL("250%", 250),
        TRIPLE("300%  (3x)", 300),
        QUAD("400%  (4x)", 400),
        CUSTOM("Custom %", -1),
        AUTO("Auto (fit window)", 0);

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

    // RuneLite renders a label without an editor for Void. A null default
    // leaves no preference to save or migrate when the user resets the panel.
    // Set both colors explicitly so RuneLite's row hover cannot recolor this note.
    @ConfigItem(position = -1, keyName = "setupNote", description = "",
        name = "<html><font color='#FF981F'>In-game setup</font><br>"
            + "<font color='#FFFFFF'>Select Resizable - Classic Layout.<br>"
            + "Turn off Transparent Chatbox<br>"
            + "for the classic look, or leave it on<br>"
            + "with click-through.</font><br>&nbsp;</html>")
    default Void setupNote()
    {
        return null;
    }

    @ConfigItem(position = 0, keyName = "preset", name = "Classic scale",
        description = "Set the size of the game frame.<br>Auto picks the largest preset that fits the window<br>"
            + "with room for the margins and any visible map panel.")
    default Preset preset()
    {
        return Preset.CLASSIC;
    }

    @Range(min = 100, max = 400)
    @Units(Units.PERCENT)
    @ConfigItem(position = 1, keyName = "percent", name = "Custom scale",
        description = "Used with Custom %. The game always uses 765 x 503 logical pixels.")
    default int percent()
    {
        return 118;
    }

    @ConfigItem(position = 2, keyName = "largeBank", name = "Large bank",
        description = "Extend the bank down to the chat buttons. Chat returns for prompts and when the bank closes.")
    default boolean largeBank()
    {
        return true;
    }

    @ConfigItem(position = 3, keyName = ALLOW_CHAT_MINIMIZATION, name = "Allow chat minimization",
        description = "Click the active chat tab to hide messages and enlarge the game view. Click a tab to reopen chat.")
    default boolean allowChatMinimization()
    {
        return false;
    }

    @Range(min = -7680, max = 7680)
    @ConfigItem(position = 4, keyName = "dx", name = "Horizontal offset",
        description = "Pixels from center. Positive moves right. Zero centers the game.")
    default int dx()
    {
        return 0;
    }

    @Range(min = -4320, max = 4320)
    @ConfigItem(position = 5, keyName = "dy", name = "Vertical offset",
        description = "Pixels from center. Positive moves down. Zero centers the game.")
    default int dy()
    {
        return 0;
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
