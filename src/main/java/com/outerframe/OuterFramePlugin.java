package com.outerframe;

import com.google.inject.Provides;
import com.outerframe.OuterFrameConfig.FrameStyle;
import com.outerframe.PinnedMapHost.Mode;
import com.outerframe.atlas.AtlasService;
import java.awt.Canvas;
import java.awt.Container;
import java.awt.Dimension;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Constants;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.MessageNode;
import net.runelite.api.Player;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.PostClientTick;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InterfaceID.Chatbox;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatColorType;
import net.runelite.client.chat.ChatMessageBuilder;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.PluginChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.plugins.stretchedmode.StretchedModeConfig;
import net.runelite.client.plugins.stretchedmode.StretchedModePlugin;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;

@PluginDescriptor(
    name = "Reframe",
    internalName = "reframe",
    description = "Extra space for overlays in Classic and Modern.",
    tags = {
        "fixed", "mode", "classic", "modern", "ui", "hud", "viewport", "view", "center", "centre",
        "margins", "overlay", "overlays", "layout", "resize",
        "resizable", "outerframe"
    }
)
public class OuterFramePlugin extends Plugin
{
    private static final Map<String, Integer> OLD_SCALES = Map.of("SMALL", 110, "PROPORTIONAL", 118, "ROOMY", 125,
        "MEDIUM", 150, "LARGE", 175, "DOUBLE", 200, "XL", 250, "TRIPLE", 300, "QUAD", 400);
    private static final String TIP_SEEN = "overlayOriginTipSeen";
    // Match the regions where RuneLite's ChatMessageManager suppresses plugin messages.
    private static final Set<Integer> TUTORIAL_ISLAND = Set.of(12336, 12335, 12592, 12080, 12079, 12436);
    private static final String OVERLAY_TIP = new ChatMessageBuilder()
        .append(ChatColorType.HIGHLIGHT).append("[Reframe]")
        .append(ChatColorType.NORMAL).append(" Want your overlays to stay in place when resizing?\n")
        .append("Shift + right-click an overlay and select ")
        .append(ChatColorType.HIGHLIGHT).append("Overlay Origin -> Minimap")
        .append(ChatColorType.NORMAL).append(".")
        .build();

    // Revision 243. CHAT_VIEW indexes these seven buttons. Collapsed chat
    // has a separate value, so it never matches a re-selection.
    private static final int[] CHAT_TABS = {
        Chatbox.CHAT_ALL, Chatbox.CHAT_GAME, Chatbox.CHAT_PUBLIC, Chatbox.CHAT_PRIVATE,
        Chatbox.CHAT_FRIENDSCHAT, Chatbox.CHAT_CLAN, Chatbox.CHAT_TRADE
    };

    @Inject private Client client;
    @Inject private ClientThread clientThread;
    @Inject private OuterFrameConfig config;
    @Inject private OverlayManager overlays;
    @Inject private MouseManager mouse;
    @Inject private ConfigManager configs;
    volatile PinnedMapHost pinned; // Never opened. The map is turned off in this version.
    private volatile OuterFrameConfig.Snap snap = OuterFrameConfig.Snap.BOTTOM;
    private volatile int mapGap;
    private volatile boolean showPanel;
    private volatile NativeScale scaling;
    private volatile int requested;
    private ClassicLayout layout;
    private volatile Frame frame;
    private volatile boolean enabled;
    private volatile boolean menuOpen;
    private volatile int tipTicks;
    private final MarginOverlay background = new MarginOverlay(() -> frame, () -> client,
        () -> layout != null && layout.expanded(), () -> layout != null && layout.tallScene(), () -> pinned);
    private final MarginInput input = new MarginInput(() -> frame, () -> menuOpen);

    @Provides
    OuterFrameConfig provideConfig(ConfigManager manager)
    {
        // This provider runs before RuneLite fills in new defaults for each profile.
        // Only invert an explicit opt-out from the former Keep chat open control once.
        if (manager.getConfiguration(OuterFrameConfig.GROUP, OuterFrameConfig.ALLOW_CHAT_MINIMIZATION) == null
            && "false".equalsIgnoreCase(manager.getConfiguration(OuterFrameConfig.GROUP, "keepChatOpen")))
        {
            manager.setConfiguration(OuterFrameConfig.GROUP, OuterFrameConfig.ALLOW_CHAT_MINIMIZATION, "true");
        }
        migrateDock(manager);
        migrateLocalMap(manager);
        ensureDropdownDefaults(manager);
        return manager.getConfig(OuterFrameConfig.class);
    }

    // RuneLite passes the stored names straight to Enum.valueOf when building the
    // cog. A proxy fallback alone won't work, even when the plugin is disabled.
    private static void ensureDropdownDefaults(ConfigManager manager)
    {
        OuterFrameConfig defaults = new OuterFrameConfig() {};
        // Read this before populating a new profile's first preset. Earlier versions only had Fixed-style.
        // The retired Off scale kept the game's own layout, so those profiles move to Native.
        String scale = manager.getConfiguration(OuterFrameConfig.GROUP, "preset");
        // A saved style that this version doesn't have also moves to Native.
        boolean styled = manager.getConfiguration(OuterFrameConfig.GROUP, OuterFrameConfig.FRAME_STYLE) != null;
        FrameStyle style = styled || scale == null || scale.isEmpty() || "OFF".equals(scale)
            ? FrameStyle.NATIVE : FrameStyle.FIXED_STYLE;
        ensureDropdown(manager, OuterFrameConfig.FRAME_STYLE, style, FrameStyle.values());
        migrateSize(manager, scale);
        ensureDropdown(manager, OuterFrameConfig.BACKGROUND, defaults.background(), OuterFrameConfig.Background.values());
        ensureDropdown(manager, "mapSizing", defaults.mapSizing(), OuterFrameConfig.MapSizing.values());
    }

    // Frame size now sets every style, controls included. Every earlier version saved a Game scale,
    // so convert those profiles once and let players keep the size they had.
    private static void migrateSize(ConfigManager manager, String scale)
    {
        if (scale == null || scale.isEmpty() || "FIT".equals(scale)) return;
        String group = OuterFrameConfig.GROUP, style = manager.getConfiguration(group, OuterFrameConfig.FRAME_STYLE);
        boolean fixed = FrameStyle.FIXED_STYLE.name().equals(style);
        Dimension size = manager.getConfiguration(group, "gameSize", Dimension.class);
        if (fixed && !"AUTO".equals(scale))
        {
            Integer saved = "CUSTOM".equals(scale) ? manager.getConfiguration(group, "percent", Integer.class) : OLD_SCALES.get(scale);
            int percent = saved == null ? 100 : saved;
            manager.setConfiguration(group, "gameSize",
                new Dimension((int) Math.round(7.65 * percent), (int) Math.round(5.03 * percent)));
        }
        else if (size != null && FrameStyle.CLEAR_VIEW.name().equals(style))
        {
            manager.setConfiguration(group, "gameSize", new Dimension(Math.max(Constants.GAME_FIXED_WIDTH, size.width)
                + FrameFit.SIDE, Math.max(Constants.GAME_FIXED_HEIGHT, size.height) + FrameFit.BELOW));
        }
        // Auto depends on the window, so it stays until the player changes Frame size.
        manager.setConfiguration(group, "preset", fixed && "AUTO".equals(scale) ? "FIT" : "");
    }

    private static <E extends Enum<E>> void ensureDropdown(ConfigManager manager, String key, E fallback, E[] choices)
    {
        String stored = manager.getConfiguration(OuterFrameConfig.GROUP, key);
        for (E choice : choices)
        {
            if (choice.name().equals(stored))
            {
                return;
            }
        }
        // Restore just this dropdown, leaving valid choices on the profile intact.
        manager.setConfiguration(OuterFrameConfig.GROUP, key, fallback.name());
    }

    // Keep the local switch separate. Toggling this build must never grant
    // permission to contact an external map service in an older build.
    private static void migrateLocalMap(ConfigManager manager)
    {
        String group = OuterFrameConfig.GROUP;
        if (manager.getConfiguration(group, OuterFrameConfig.MAP_OPT_IN) != null)
        {
            return;
        }
        String requested = manager.getConfiguration(group, "pinnedMapRequested");
        boolean approved = Boolean.parseBoolean(manager.getConfiguration(group, "pinnedMapConsentV1"));
        if (approved && (requested == null || Boolean.parseBoolean(requested)))
        {
            manager.setConfiguration(group, OuterFrameConfig.MAP_OPT_IN, "true");
        }
    }

    private static void migrateDock(ConfigManager manager)
    {
        String group = OuterFrameConfig.GROUP;
        String old = manager.getConfiguration(group, "mapSnap");
        if (old == null || manager.getConfiguration(group, "verticalMap") != null
            || manager.getConfiguration(group, "invertMapSide") != null)
        {
            return;
        }
        // Apply new defaults once. A profile may still be opened in an older test build.
        if ("7".equals(manager.getConfiguration(group, "mapGap")))
        {
            manager.setConfiguration(group, "mapGap", com.outerframe.atlas.MapPlacement.DEFAULT_GAP);
        }
        if ("FILL".equals(manager.getConfiguration(group, "mapSizing")))
        {
            manager.setConfiguration(group, "mapSizing", OuterFrameConfig.MapSizing.FIT.name());
        }
        manager.setConfiguration(group, "verticalMap", "LEFT".equals(old) || "RIGHT".equals(old));
        manager.setConfiguration(group, "invertMapSide", "TOP".equals(old) || "RIGHT".equals(old));
    }

    private void refreshLayoutSettings()
    {
        background.setBackground(config.background());
        requested = ScalePlan.request(config);
        mapGap = config.mapGap();
        snap = OuterFrameConfig.Snap.from(config);
        showPanel = OuterFrameConfig.panelEnabled(config);
    }

    private void invalidateLayout()
    {
        clientThread.invokeLater(() ->
        {
            if (layout != null)
            {
                layout.invalidate();
            }
        });
    }

    PinnedMapHost.Window openMap()
    {
        AtlasService service = getInjector().getInstance(AtlasService.class);
        try
        {
            service.start();
            return service;
        }
        catch (Exception | LinkageError failure)
        {
            service.stop();
            throw failure;
        }
    }

    @Override
    protected void startUp()
    {
        refreshLayoutSettings();
        scaling = new NativeScale(client, mouse, configs.getConfig(StretchedModeConfig.class));
        tipTicks = 2;
        enabled = true;
        overlays.add(background);
        mouse.registerMouseListener(input);
        mouse.registerMouseWheelListener(input);
        clientThread.invokeLater(() ->
        {
            if (enabled && layout == null)
            {
                layout = new ClassicLayout(client, config);
            }
        });
    }

    @Override
    protected void shutDown()
    {
        enabled = false;
        PinnedMapHost map = pinned;
        pinned = null;
        if (map != null)
        {
            map.close();
        }
        if (scaling != null)
        {
            scaling.close();
            scaling = null;
        }
        frame = null;
        mouse.unregisterMouseListener(input);
        mouse.unregisterMouseWheelListener(input);
        overlays.remove(background);
        clientThread.invokeLater(() ->
        {
            if (layout != null)
            {
                layout.release();
                layout = null;
            }
        });
    }

    @Subscribe
    public void onPluginChanged(PluginChanged event)
    {
        NativeScale current = scaling;
        if (current != null && event.getPlugin() instanceof StretchedModePlugin)
        {
            current.coreToggled();
        }
    }

    @Subscribe
    public void onProfileChanged(ProfileChanged event)
    {
        tipTicks = 2;
        ensureDropdownDefaults(configs);
        refreshLayoutSettings();
        invalidateLayout();
        refreshMap();
    }

    private void refreshMap()
    {
        PinnedMapHost host = pinned;
        if (host != null)
        {
            host.configure(config.pinnedMap());
        }
    }

    @Subscribe
    public void onConfigChanged(ConfigChanged event)
    {
        NativeScale current = scaling;
        if (current != null && "stretchedmode".equals(event.getGroup()))
        {
            current.coreSettingsChanged();
        }
        if (OuterFrameConfig.GROUP.equals(event.getGroup()))
        {
            String key = event.getKey();
            // An imported profile can replace or lose a key after the list has cached its proxy.
            if ((event.getNewValue() != null || event.getOldValue() != null)
                && (OuterFrameConfig.BACKGROUND.equals(key) || "mapSizing".equals(key)
                    || OuterFrameConfig.FRAME_STYLE.equals(key)))
            {
                ensureDropdownDefaults(configs);
            }
            if (OuterFrameConfig.BACKGROUND.equals(key))
            {
                background.setBackground(config.background());
                return;
            }
            if ("gameSize".equals(key) && event.getOldValue() != null)
            {
                // The player's own size replaces a saved Auto.
                configs.setConfiguration(OuterFrameConfig.GROUP, "preset", "");
            }
            boolean placement = "verticalMap".equals(key) || "invertMapSide".equals(key)
                || "mapGap".equals(key) || "mapSizing".equals(key) || OuterFrameConfig.SHOW_MAP_PANEL.equals(key);
            boolean visibility = OuterFrameConfig.MAP_OPT_IN.equals(key);
            if (visibility)
            {
                refreshMap();
            }
            boolean framing = OuterFrameConfig.FRAME_STYLE.equals(key) || "gameSize".equals(key)
                || "keepClassicRatio".equals(key);
            if (!placement && !visibility && !framing
                && !"dx".equals(key) && !"dy".equals(key) && !"largeBank".equals(key)
                && !OuterFrameConfig.ALLOW_CHAT_MINIMIZATION.equals(key))
            {
                return;
            }
            refreshLayoutSettings();
            invalidateLayout();
        }
    }

    @Subscribe
    public void onGameTick(GameTick event)
    {
        if (!enabled || tipTicks == 0 || client.getGameState() != GameState.LOGGED_IN)
        {
            return;
        }
        // Allow the welcome message, chat history and linked profile to settle first.
        Player player = client.getLocalPlayer();
        Widget chat = client.getWidget(Chatbox.CHATAREA);
        int tab = client.getVarcIntValue(VarClientID.CHAT_VIEW);
        if (player == null || chat == null || chat.isHidden() || (tab != 0 && tab != 1)
            || TUTORIAL_ISLAND.contains(player.getWorldLocation().getRegionID()))
        {
            return;
        }
        if (--tipTicks > 0 || Boolean.parseBoolean(configs.getConfiguration(OuterFrameConfig.GROUP, TIP_SEEN)))
        {
            return;
        }

        // A local console line. Don't post a chat event for Chat History to replay on a hop.
        MessageNode line = client.addChatMessage(ChatMessageType.CONSOLE, "", OVERLAY_TIP, null, false);
        if (line == null)
        {
            tipTicks = 1;
            return;
        }
        line.setRuneLiteFormatMessage(OVERLAY_TIP);
        configs.setConfiguration(OuterFrameConfig.GROUP, TIP_SEEN, true);
    }

    @Subscribe
    public void onGameStateChanged(GameStateChanged event)
    {
        frame = null;
        if (tipTicks != 0 && event.getGameState() != GameState.LOGGED_IN)
        {
            tipTicks = 2;
        }
        PinnedMapHost map = pinned;
        if (map != null && event.getGameState() != GameState.LOADING && event.getGameState() != GameState.LOGGED_IN)
        {
            map.layout(null);
        }
        NativeScale current = scaling;
        if (current != null && event.getGameState() != GameState.LOADING
            && event.getGameState() != GameState.LOGGED_IN)
        {
            current.request(0);
        }
        if (layout != null)
        {
            if (event.getGameState() == GameState.LOGIN_SCREEN || event.getGameState() == GameState.HOPPING)
            {
                layout.release();
            }
            if (event.getGameState() == GameState.LOGGED_IN)
            {
                layout.invalidate();
            }
        }
    }

    @Subscribe
    public void onMenuOptionClicked(MenuOptionClicked event)
    {
        // Only the native Switch tab action on a chat button can fold chat.
        // All filter actions, other tabs and RuneLite menu entries pass through.
        Frame active = frame;
        if (!enabled || active == null || active.mode != Mode.CLASSIC
            || event.isConsumed() || event.getMenuAction() != MenuAction.CC_OP
            || event.getId() != 1 || (event.getParam1() >>> 16) != InterfaceID.CHATBOX)
        {
            return;
        }
        if (!client.isResized()
            || client.getTopLevelInterfaceId() != InterfaceID.TOPLEVEL_OSRS_STRETCH)
        {
            return;
        }
        int view = client.getVarcIntValue(VarClientID.CHAT_VIEW);
        if (view != FixedPanels.COLLAPSED_CHAT && (view < 0 || view >= CHAT_TABS.length))
        {
            return;
        }
        for (int tab = 0; tab < CHAT_TABS.length; tab++)
        {
            if (event.getParam1() != CHAT_TABS[tab])
            {
                continue;
            }
            Widget area = client.getWidget(Chatbox.CHATAREA);
            boolean reselected = tab == view && area != null && !area.isHidden();
            // The game still selects other channels and reopens natively minimized chat.
            // For a bank fold, change only the available space, never the native selection.
            // Transparent chat already shows the game behind it, so it can always be minimized.
            boolean handled = layout != null && layout.chatTab(reselected);
            if (handled || (reselected && !config.allowChatMinimization() && !FixedPanels.transparentChat(client)))
            {
                event.consume();
            }
            return;
        }
    }

    // Several input cycles can run before the next paint. Game scripts may have
    // reset a parent during this cycle, clipping a still-visible bank item.
    @Subscribe(priority = -10)
    public void onPostClientTick(PostClientTick event)
    {
        if (enabled && frame != null && layout != null)
        {
            frame = layout.repairAfterTick();
        }
    }

    // Only use a standalone map for recognized game interfaces. A missing
    // Classic frame can also mean a transient resize or failed layout check.
    private Mode standaloneMode()
    {
        int id = client.getTopLevelInterfaceId();
        if (!client.isResized())
        {
            return id == InterfaceID.TOPLEVEL ? Mode.FIXED : null;
        }
        if (id == InterfaceID.TOPLEVEL_PRE_EOC)
        {
            return Mode.MODERN;
        }
        return null;
    }

    @Subscribe(priority = 10)
    public void onBeforeRender(BeforeRender event)
    {
        if (enabled && layout != null)
        {
            menuOpen = client.isMenuOpen();
            GameState state = client.getGameState();
            frame = layout.update();
            PinnedMapHost map = pinned;
            if (map != null && state != GameState.LOADING)
            {
                Mode mode = frame == null && map.enabled() && state == GameState.LOGGED_IN ? standaloneMode() : null;
                if (mode != null)
                {
                    // Read the native floating area only on the client thread. The
                    // map never moves this widget or writes the game's map settings.
                    Widget floater = mode == Mode.MODERN ? client.getWidget(InterfaceID.ToplevelPreEoc.FLOATER) : null;
                    map.layoutCanvas(client.getCanvasWidth(), client.getCanvasHeight(), mode,
                        floater == null ? null : floater.getBounds());
                }
                else
                {
                    map.layout(frame);
                }
            }
            NativeScale current = scaling;
            if (current != null && state != GameState.LOADING)
            {
                if (frame == null || frame.mode != Mode.CLASSIC)
                {
                    current.request(0);
                    return;
                }
                // Measure the unscaled host, never feed our scaled canvas back into Auto.
                Canvas canvas = client.getCanvas();
                Container host = canvas == null ? null : canvas.getParent();
                if (host != null && host.getWidth() > 0 && host.getHeight() > 0)
                {
                    current.request(ScalePlan.fit(requested, host.getWidth(), host.getHeight(),
                        showPanel && map != null && map.enabled(), snap, mapGap));
                }
            }
        }
    }
}
