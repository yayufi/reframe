package com.outerframe;

import com.google.inject.Provides;
import com.outerframe.OuterFrameConfig.FrameStyle;
import com.outerframe.PinnedMapHost.Mode;
import com.outerframe.atlas.AtlasService;
import java.awt.Canvas;
import java.awt.Container;
import java.awt.Rectangle;
import java.util.Set;
import javax.inject.Inject;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.MessageNode;
import net.runelite.api.Player;
import net.runelite.api.events.ActorDeath;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.FocusChanged;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.InteractingChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.StatChanged;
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
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.statusbars.StatusBarsConfig;
import net.runelite.client.plugins.statusbars.StatusBarsPlugin;
import net.runelite.client.plugins.stretchedmode.StretchedModeConfig;
import net.runelite.client.plugins.stretchedmode.StretchedModePlugin;
import net.runelite.client.input.MouseManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.overlay.OverlayManager;

@PluginDescriptor(
    name = "Reframe",
    internalName = "reframe",
    description = "Adds space for overlays outside the game frame.",
    tags = {
        "fixed", "mode", "classic", "hybrid", "ui", "hud", "viewport", "view", "center", "centre",
        "margins", "overlay", "overlays", "infobox", "letterbox", "layout", "compact", "resize",
        "resizable", "worldmap", "outerframe"
    }
)
public class OuterFramePlugin extends Plugin
{
    private static final String TIP_SEEN = "overlayOriginTipSeen";
    private static final String XP_PIN = "xpPin";
    // Match the regions where RuneLite's ChatMessageManager suppresses plugin messages.
    private static final Set<Integer> TUTORIAL_ISLAND = Set.of(12336, 12335, 12592, 12080, 12079, 12436);
    private static final String OVERLAY_TIP = new ChatMessageBuilder()
        .append(ChatColorType.HIGHLIGHT).append("[Reframe]")
        .append(ChatColorType.NORMAL).append(" Want your overlays to stay in place when resizing?\n")
        .append("Shift + right-click an overlay and select ")
        .append(ChatColorType.HIGHLIGHT).append("Overlay Origin -> Minimap")
        .append(ChatColorType.NORMAL).append(".")
        .build();

    private static final String UPDATE_NOTICE = new ChatMessageBuilder()
        .append(ChatColorType.HIGHLIGHT).append("[Reframe]")
        .append(ChatColorType.NORMAL).append(" A game update changed the interface, so Reframe's layout is paused until the plugin is updated.")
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
    @Inject private PluginManager plugins;
    private volatile PinnedMapHost pinned;
    private volatile int topHeight;
    private volatile boolean showVirtualLevels;
    private volatile int xpTimeout;
    private volatile TopHud hud;
    private volatile boolean mapOnly;
    private volatile NativeScale scaling;
    private volatile int requested;
    private ClassicLayout layout;
    private volatile Frame frame;
    private volatile boolean enabled;
    private volatile boolean menuOpen;
    private volatile int tipTicks;
    private volatile boolean updateNoticed;
    private final MarginOverlay background = new MarginOverlay(() -> frame, () -> client,
        () -> layout != null && layout.expanded(), () -> layout != null && layout.tallScene(), () -> pinned);
    private final MarginInput input = new MarginInput(() -> frame, () -> menuOpen, () -> hud);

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
        // Read the previous layout before populating a new profile's first preset.
        String group = OuterFrameConfig.GROUP;
        FrameStyle style = defaults.frameStyle();
        if (manager.getConfiguration(group, "frameStyle") == null)
        {
            String outside = manager.getConfiguration(group, "outsideHud");
            if (Boolean.parseBoolean(outside)) style = FrameStyle.CLEAR_VIEW;
            else if (outside != null || manager.getConfiguration(group, "preset") != null) style = FrameStyle.FIXED_STYLE;
        }
        ensureDropdown(manager, "frameStyle", style, FrameStyle.values());
        ensureDropdown(manager, "preset", defaults.preset(), OuterFrameConfig.Preset.values());
        ensureDropdown(manager, OuterFrameConfig.BACKGROUND, defaults.background(), OuterFrameConfig.Background.values());
        ensureDropdown(manager, OuterFrameConfig.PANEL_BACKGROUND, defaults.panelBackground(), OuterFrameConfig.PanelBackground.values());
        ensureDropdown(manager, "mapSizing", defaults.mapSizing(), OuterFrameConfig.MapSizing.values());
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
        background.setPanels(config.panelBackground());
        requested = ScalePlan.request(config);
        topHeight = PanelLayout.topHeight(config);
        showVirtualLevels = config.showVirtualLevels();
        xpTimeout = config.xpTimeout();
        mapOnly = config.preset() == OuterFrameConfig.Preset.OFF;
    }

    private void refreshBarWidth()
    {
        if (layout != null) layout.barWidth(configs.getConfiguration(StatusBarsConfig.GROUP, "barWidth", Integer.class));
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

    TopHud openHud()
    {
        return getInjector().getInstance(TopHud.class);
    }

    private void resetHud()
    {
        TopHud previous = hud;
        hud = null;
        background.setHud(null);
        if (previous != null)
        {
            previous.nativeBoss.restore();
            previous.dismiss();
            overlays.remove(previous);
        }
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
        pinned = new PinnedMapHost(this::openMap, config.pinnedMap());
        scaling = new NativeScale(client, mouse, configs.getConfig(StretchedModeConfig.class));
        tipTicks = 2;
        updateNoticed = false;
        enabled = true;
        overlays.add(background);
        mouse.registerMouseListener(input);
        mouse.registerMouseWheelListener(input);
        clientThread.invokeLater(() ->
        {
            if (enabled && layout == null)
            {
                layout = new ClassicLayout(client, config);
                refreshBarWidth();
                layout.statusBars(plugins.getPlugins().stream()
                    .anyMatch(p -> p instanceof StatusBarsPlugin && plugins.isPluginActive(p)));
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
            resetHud();
            background.release();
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
        if (event.getPlugin() instanceof StatusBarsPlugin)
        {
            clientThread.invokeLater(() ->
            {
                if (layout != null) layout.statusBars(event.isLoaded());
            });
        }
        NativeScale current = scaling;
        if (current != null && event.getPlugin() instanceof StretchedModePlugin)
        {
            current.coreToggled();
        }
    }

    @Subscribe
    public void onProfileChanged(ProfileChanged event)
    {
        clientThread.invokeLater(this::resetHud);
        clientThread.invokeLater(this::refreshBarWidth);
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
        if (StatusBarsConfig.GROUP.equals(event.getGroup()) && "barWidth".equals(event.getKey()))
        {
            clientThread.invokeLater(this::refreshBarWidth);
        }
        if (OuterFrameConfig.GROUP.equals(event.getGroup()))
        {
            String key = event.getKey();
            // An imported profile can replace or lose a key after the list has cached its proxy.
            if ((event.getNewValue() != null || event.getOldValue() != null)
                && (OuterFrameConfig.BACKGROUND.equals(key) || OuterFrameConfig.PANEL_BACKGROUND.equals(key)
                    || "preset".equals(key) || "frameStyle".equals(key) || "mapSizing".equals(key)))
            {
                ensureDropdownDefaults(configs);
            }
            if (OuterFrameConfig.PANEL_BACKGROUND.equals(key))
            {
                background.setPanels(config.panelBackground());
                return;
            }
            if (OuterFrameConfig.BACKGROUND.equals(key))
            {
                background.setBackground(config.background());
                return;
            }
            if ("showVirtualLevels".equals(key))
            {
                showVirtualLevels = config.showVirtualLevels();
                return;
            }
            if ("xpTimeout".equals(key))
            {
                xpTimeout = config.xpTimeout();
                return;
            }
            boolean placement = "verticalMap".equals(key) || "invertMapSide".equals(key)
                || "topPanel".equals(key) || "leftPanel".equals(key) || "rightPanel".equals(key)
                || "bottomPanel".equals(key) || "clearViewPanel".equals(key) || "transparentBar".equals(key)
                || "fillGap".equals(key) || "fillPanelCorners".equals(key)
                || "mapGap".equals(key) || "mapSizing".equals(key) || OuterFrameConfig.SHOW_MAP_PANEL.equals(key);
            boolean visibility = OuterFrameConfig.MAP_OPT_IN.equals(key);
            if (visibility)
            {
                refreshMap();
            }
            if (!placement && !visibility
                && !"preset".equals(key) && !"percent".equals(key) && !"frameStyle".equals(key)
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
    public void onInteractingChanged(InteractingChanged event)
    {
        if (enabled && hud != null && event.getTarget() != null && event.getSource() == client.getLocalPlayer()
            && client.getGameState() == GameState.LOGGED_IN)
        {
            hud.health.onInteraction(event.getTarget());
        }
    }

    @Subscribe
    public void onActorDeath(ActorDeath event)
    {
        if (enabled && hud != null && client.getGameState() == GameState.LOGGED_IN)
        {
            hud.health.onDeath(event.getActor());
        }
    }

    @Subscribe
    public void onFocusChanged(FocusChanged event)
    {
        TopHud active = hud;
        if (!event.isFocused() && active != null) active.dismiss();
    }

    @Subscribe
    public void onStatChanged(StatChanged event)
    {
        if (enabled && hud != null && client.getGameState() == GameState.LOGGED_IN)
        {
            hud.panel.onStatChanged(event);
        }
    }

    @Subscribe
    public void onGameTick(GameTick event)
    {
        if (enabled && hud != null && client.getGameState() == GameState.LOGGED_IN)
        {
            hud.tick();
        }
        boolean paused = !updateNoticed && !mapOnly && layout != null && layout.pausedByUpdate();
        if (!enabled || tipTicks == 0 && !paused || client.getGameState() != GameState.LOGGED_IN)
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
        if (paused)
        {
            // Once per start. The tip can wait for a later tick.
            updateNoticed = post(UPDATE_NOTICE);
            return;
        }
        if (--tipTicks > 0 || Boolean.parseBoolean(configs.getConfiguration(OuterFrameConfig.GROUP, TIP_SEEN)))
        {
            return;
        }

        if (!post(OVERLAY_TIP))
        {
            tipTicks = 1;
            return;
        }
        configs.setConfiguration(OuterFrameConfig.GROUP, TIP_SEEN, true);
    }

    // A local console line. Don't post a chat event for Chat History to replay on a hop.
    private boolean post(String message)
    {
        MessageNode line = client.addChatMessage(ChatMessageType.CONSOLE, "", message, null, false);
        if (line == null) return false;
        line.setRuneLiteFormatMessage(message);
        return true;
    }

    @Subscribe
    public void onGameStateChanged(GameStateChanged event)
    {
        frame = null;
        if (hud != null) hud.nativeBoss.restore();
        if (event.getGameState() != GameState.LOADING && event.getGameState() != GameState.LOGGED_IN)
        {
            resetHud();
        }
        else if (hud != null && event.getGameState() == GameState.LOADING)
        {
            hud.dismiss();
            hud.health.clear();
        }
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
        if (!enabled || active == null || layout == null || !layout.fixedStyle()
            || event.isConsumed() || event.getMenuAction() != MenuAction.CC_OP
            || event.getId() != 1 || (event.getParam1() >>> 16) != InterfaceID.CHATBOX)
        {
            return;
        }
        boolean modern = active.mode == Mode.FRAMED_MODERN;
        if (!client.isResized() || client.getTopLevelInterfaceId()
            != (modern ? InterfaceID.TOPLEVEL_PRE_EOC : InterfaceID.TOPLEVEL_OSRS_STRETCH))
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
            if (layout.chatTab(reselected) || (!modern && reselected && !config.allowChatMinimization()))
            {
                event.consume();
            }
            return;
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
        return mapOnly && id == InterfaceID.TOPLEVEL_OSRS_STRETCH ? Mode.NATIVE_CLASSIC : null;
    }

    @Subscribe(priority = 10)
    public void onBeforeRender(BeforeRender event)
    {
        // A loading transition or interrupted frame can skip the final overlay pass.
        if (hud != null) hud.nativeBoss.restore();
        if (enabled && layout != null)
        {
            menuOpen = client.isMenuOpen();
            GameState state = client.getGameState();
            if (mapOnly)
            {
                // Release the framed HUD once. Margin input and clipping use only this frame.
                layout.release();
                frame = null;
            }
            else
            {
                frame = layout.update();
            }
            if (hud != null && (topHeight == 0 || mapOnly))
            {
                resetHud();
            }
            if (hud == null && topHeight > 0 && frame != null && frame.panels != null && frame.panels.top != null)
            {
                hud = openHud();
                hud.panel.track(XpPicker.restore(configs.getConfiguration(OuterFrameConfig.GROUP, XP_PIN)));
                background.setHud(hud);
                overlays.add(hud);
            }
            if (hud != null)
            {
                hud.panel.setVirtualLevels(showVirtualLevels);
                hud.panel.setXpTimeout(xpTimeout);
                int before = hud.panel.selected();
                hud.prepare(frame, menuOpen || state != GameState.LOGGED_IN);
                if (before != hud.panel.selected())
                {
                    String pin = XpPicker.key(hud.panel.selected());
                    if (pin == null) configs.unsetConfiguration(OuterFrameConfig.GROUP, XP_PIN);
                    else configs.setConfiguration(OuterFrameConfig.GROUP, XP_PIN, pin);
                }
            }
            PinnedMapHost map = pinned;
            if (map != null && state != GameState.LOADING)
            {
                Mode mode = frame == null && map.enabled() && state == GameState.LOGGED_IN ? standaloneMode() : null;
                // Only the client thread can read OSRS widget bounds. Keep the floating
                // area separate from the full game rectangle used by an expanded dock.
                boolean sceneMap = frame != null && (frame.outsideHud || layout.fixedStyle());
                Mode currentMode = frame == null ? mode : frame.mode;
                Widget floater = !sceneMap && map.enabled() && Mode.floatingMap(currentMode)
                    ? client.getWidget(currentMode == Mode.NATIVE_CLASSIC
                        ? InterfaceID.ToplevelOsrsStretch.FLOATER : InterfaceID.ToplevelPreEoc.FLOATER) : null;
                Rectangle bounds = floater == null ? null : floater.getBounds();
                if (mode != null)
                {
                    map.layoutCanvas(client.getCanvasWidth(), client.getCanvasHeight(), mode, bounds);
                }
                else if (sceneMap)
                {
                    map.layoutScene(frame, layout.chatMinimized(), layout.tallScene());
                }
                else
                {
                    map.layout(frame, bounds);
                }
            }
            NativeScale current = scaling;
            if (current != null && state != GameState.LOADING)
            {
                // Respect the requested scale up to the available space in this layout.
                if (frame == null || !layout.fixedStyle())
                {
                    current.request(0);
                    return;
                }
                // Cap the requested size against the unscaled window.
                Canvas canvas = client.getCanvas();
                Container host = canvas == null ? null : canvas.getParent();
                if (host != null && host.getWidth() > 0 && host.getHeight() > 0)
                {
                    current.request(ScalePlan.fit(requested, host.getWidth(), host.getHeight(), topHeight,
                        frame.mode == Mode.FRAMED_MODERN ? PanelLayout.modernWidth(layout.barWidth()) : 0));
                }
            }
        }
    }
}
