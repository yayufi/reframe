package com.outerframe;

import com.google.inject.Provides;
import com.outerframe.PinnedMapHost.Mode;
import com.outerframe.atlas.AtlasService;
import java.awt.Canvas;
import java.awt.Container;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InterfaceID.Chatbox;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.callback.ClientThread;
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
    description = "Recreate the classic fixed view and place<br>RuneLite overlays outside the game screen.",
    tags = {
        "fixed", "mode", "classic", "hybrid", "ui", "hud", "viewport", "view", "center", "centre",
        "margins", "overlay", "overlays", "infobox", "letterbox", "layout", "compact", "resize",
        "resizable", "worldmap", "outerframe"
    }
)
public class OuterFramePlugin extends Plugin
{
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
    private volatile PinnedMapHost pinned;
    private volatile OuterFrameConfig.Snap snap = OuterFrameConfig.Snap.BOTTOM;
    private volatile int mapGap;
    private volatile boolean showPanel;
    private volatile boolean mapOnly;
    private volatile NativeScale scaling;
    private volatile int requested;
    private ClassicLayout layout;
    private volatile Frame frame;
    private volatile boolean enabled;
    private volatile boolean menuOpen;
    private final MarginOverlay background = new MarginOverlay(() -> frame, () -> client,
        () -> layout != null && layout.expanded(), () -> layout != null && layout.tallScene());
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
        return manager.getConfig(OuterFrameConfig.class);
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
        requested = ScalePlan.request(config);
        mapGap = config.mapGap();
        snap = OuterFrameConfig.Snap.from(config);
        showPanel = OuterFrameConfig.panelEnabled(config);
        mapOnly = config.preset() == OuterFrameConfig.Preset.OFF;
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
        pinned = new PinnedMapHost(this::openMap, config.pinnedMap());
        scaling = new NativeScale(client, mouse, configs.getConfig(StretchedModeConfig.class));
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
            boolean placement = "verticalMap".equals(key) || "invertMapSide".equals(key)
                || "mapGap".equals(key) || "mapSizing".equals(key) || OuterFrameConfig.SHOW_MAP_PANEL.equals(key);
            boolean visibility = OuterFrameConfig.MAP_OPT_IN.equals(key);
            if (visibility)
            {
                refreshMap();
            }
            if (!placement && !visibility
                && !"preset".equals(key) && !"percent".equals(key)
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
    public void onGameStateChanged(GameStateChanged event)
    {
        frame = null;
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
        if (!enabled || frame == null || event.isConsumed() || event.getMenuAction() != MenuAction.CC_OP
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
            boolean handled = layout != null && layout.chatTab(reselected);
            if (handled || (reselected && !config.allowChatMinimization()))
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
        return mapOnly && id == InterfaceID.TOPLEVEL_OSRS_STRETCH ? Mode.CLASSIC : null;
    }

    @Subscribe(priority = 10)
    public void onBeforeRender(BeforeRender event)
    {
        if (enabled && layout != null)
        {
            menuOpen = client.isMenuOpen();
            GameState state = client.getGameState();
            if (mapOnly)
            {
                // Release the classic HUD once. Margin input and clipping use only this frame.
                layout.release();
                frame = null;
            }
            else
            {
                frame = layout.update();
            }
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
                if (frame == null)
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
