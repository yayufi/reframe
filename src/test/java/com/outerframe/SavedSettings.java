package com.outerframe;

import java.awt.Dimension;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.events.ConfigChanged;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** A player's saved Reframe settings, kept in memory. It starts as an empty profile. */
final class SavedSettings implements OuterFrameConfig
{
    private static final OuterFrameConfig NEW = new OuterFrameConfig() {};
    private static final Map<String, Object> DEFAULTS = Map.ofEntries(
        Map.entry(FRAME_STYLE, NEW.frameStyle()), Map.entry("gameSize", NEW.gameSize()),
        Map.entry("preset", NEW.preset()), Map.entry(BACKGROUND, NEW.background()),
        Map.entry("dx", NEW.dx()), Map.entry("dy", NEW.dy()), Map.entry("largeBank", NEW.largeBank()),
        Map.entry(ALLOW_CHAT_MINIMIZATION, NEW.allowChatMinimization()), Map.entry(MAP_OPT_IN, NEW.pinnedMap()),
        Map.entry(SHOW_MAP_PANEL, NEW.showMapPanel()), Map.entry("fullScreenDefault", NEW.fullScreenDefault()),
        Map.entry("verticalMap", NEW.verticalMap()), Map.entry("invertMapSide", NEW.invertMapSide()),
        Map.entry("mapGap", NEW.mapGap()), Map.entry("mapSizing", NEW.mapSizing()),
        Map.entry("lockMapSize", NEW.lockMapSize()), Map.entry("mapVerticalBounds", NEW.mapVerticalBounds()),
        Map.entry("mapHorizontalBounds", NEW.mapHorizontalBounds()));

    private final Map<String, String> saved = new HashMap<>();
    private final ConfigManager manager = mock(ConfigManager.class);
    private OuterFramePlugin plugin;

    private SavedSettings()
    {
        when(manager.getConfig(OuterFrameConfig.class)).thenReturn(this);
        when(manager.getConfiguration(eq(GROUP), anyString())).thenAnswer(i -> saved.get(i.<String>getArgument(1)));
        when(manager.getConfiguration(eq(GROUP), anyString(), eq(Dimension.class)))
            .thenAnswer(i -> size(saved.get(i.<String>getArgument(1))));
        when(manager.getConfiguration(eq(GROUP), anyString(), eq(Integer.class))).thenAnswer(i -> {
            String value = saved.get(i.<String>getArgument(1));
            return value == null ? null : Integer.valueOf(value);
        });
        doAnswer(i -> save(i.getArgument(1), i.getArgument(2)))
            .when(manager).setConfiguration(eq(GROUP), anyString(), anyString());
        doAnswer(i -> save(i.getArgument(1), i.getArgument(2)))
            .when(manager).setConfiguration(eq(GROUP), anyString(), (Object) any());
        doAnswer(i -> save(i.getArgument(1), null)).when(manager).unsetConfiguration(eq(GROUP), anyString());
        // RuneLite fills in what's missing when a profile opens. Its Reset button replaces everything.
        doAnswer(i -> {
            boolean reset = i.getArgument(1);
            DEFAULTS.forEach((key, value) -> {
                if (reset || !saved.containsKey(key)) save(key, value);
            });
            return null;
        }).when(manager).setDefaultConfiguration(any(), anyBoolean());
    }

    static ConfigManager empty()
    {
        return new SavedSettings().manager;
    }

    /** Tells the plugin about every change from now on, as RuneLite does while it's on. */
    static void connect(ConfigManager manager, OuterFramePlugin plugin)
    {
        ((SavedSettings) manager.getConfig(OuterFrameConfig.class)).plugin = plugin;
    }

    private Object save(String key, Object value)
    {
        String text = value instanceof Dimension ? ((Dimension) value).width + "x" + ((Dimension) value).height
            : value instanceof Enum ? ((Enum<?>) value).name() : value == null ? null : value.toString();
        String old = text == null ? saved.remove(key) : saved.put(key, text);
        if (plugin != null && !Objects.equals(old, text))
        {
            ConfigChanged event = new ConfigChanged();
            event.setGroup(GROUP);
            event.setKey(key);
            event.setOldValue(old);
            event.setNewValue(text);
            plugin.onConfigChanged(event);
        }
        return null;
    }

    private static Dimension size(String value)
    {
        if (value == null) return null;
        String[] sides = value.split("x");
        return new Dimension(Integer.parseInt(sides[0]), Integer.parseInt(sides[1]));
    }

    private String text(String key)
    {
        String value = saved.get(key);
        if (value != null) return value;
        Object missing = DEFAULTS.get(key);
        return missing instanceof Enum ? ((Enum<?>) missing).name() : missing.toString();
    }

    private boolean on(String key) { return Boolean.parseBoolean(text(key)); }
    private int number(String key) { return Integer.parseInt(text(key)); }

    @Override public FrameStyle frameStyle() { return FrameStyle.valueOf(text(FRAME_STYLE)); }
    @Override public Dimension gameSize() { return saved.containsKey("gameSize") ? size(saved.get("gameSize")) : NEW.gameSize(); }
    @Override public String preset() { return text("preset"); }
    @Override public Background background() { return Background.valueOf(text(BACKGROUND)); }
    @Override public int dx() { return number("dx"); }
    @Override public int dy() { return number("dy"); }
    @Override public boolean largeBank() { return on("largeBank"); }
    @Override public boolean allowChatMinimization() { return on(ALLOW_CHAT_MINIMIZATION); }
    @Override public boolean pinnedMap() { return on(MAP_OPT_IN); }
    @Override public boolean showMapPanel() { return on(SHOW_MAP_PANEL); }
    @Override public boolean fullScreenDefault() { return on("fullScreenDefault"); }
    @Override public boolean verticalMap() { return on("verticalMap"); }
    @Override public boolean invertMapSide() { return on("invertMapSide"); }
    @Override public int mapGap() { return number("mapGap"); }
    @Override public MapSizing mapSizing() { return MapSizing.valueOf(text("mapSizing")); }
    @Override public boolean lockMapSize() { return on("lockMapSize"); }
    @Override public String mapVerticalBounds() { return text("mapVerticalBounds"); }
    @Override public String mapHorizontalBounds() { return text("mapHorizontalBounds"); }
}
