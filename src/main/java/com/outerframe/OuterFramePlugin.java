package com.outerframe;

import com.google.inject.Provides;
import com.outerframe.Frame.Mode;
import com.outerframe.OuterFrameConfig.FrameStyle;
import java.awt.Canvas;
import java.awt.Container;
import java.util.Set;
import javax.inject.Inject;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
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
        "resizable", "outerframe"
    }
)
public class OuterFramePlugin extends Plugin
{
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
    private volatile boolean frameOff;
    private volatile boolean header;
    private volatile NativeScale scaling;
    private volatile int requested;
    private ClassicLayout layout;
    private volatile Frame frame;
    private volatile boolean enabled;
    private volatile boolean menuOpen;
    private volatile int tipTicks;
    private volatile boolean updateNoticed;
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
        ensureDropdownDefaults(manager);
        OuterFrameConfig profile = manager.getConfig(OuterFrameConfig.class);
        GameSize.migrate(manager, profile);
        return profile;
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

    private void refreshLayoutSettings()
    {
        background.setBackground(config.background());
        background.setPanels(config.panelBackground());
        int scale = config.interfaceScale();
        requested = scale == 0 ? ScalePlan.request(config) : Math.max(100, Math.min(400, scale));
        header = config.header();
        frameOff = config.frameStyle() == FrameStyle.OFF || requested < 0;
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

    @Override
    protected void startUp()
    {
        refreshLayoutSettings();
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
        clientThread.invokeLater(this::refreshBarWidth);
        tipTicks = 2;
        ensureDropdownDefaults(configs);
        GameSize.migrate(configs, config);
        refreshLayoutSettings();
        invalidateLayout();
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
                    || "preset".equals(key) || "frameStyle".equals(key)))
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
            boolean dimensions = OuterFrameConfig.GAME_SIZE.equals(key) || OuterFrameConfig.KEEP_RATIO.equals(key);
            boolean placement = "leftPanel".equals(key) || "rightPanel".equals(key)
                || "bottomPanel".equals(key) || "header".equals(key) || "clearViewPanel".equals(key);
            if (!placement && !dimensions && !OuterFrameConfig.INTERFACE_SCALE.equals(key)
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
    public void onGameTick(GameTick event)
    {
        boolean paused = !updateNoticed && !frameOff && layout != null && layout.pausedByUpdate();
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
        if (tipTicks != 0 && event.getGameState() != GameState.LOGGED_IN)
        {
            tipTicks = 2;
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

    // Several input cycles can run before the next paint. Game scripts may have
    // reset a parent during this cycle, clipping a still-visible bank item.
    @Subscribe(priority = -10)
    public void onPostClientTick(PostClientTick event)
    {
        if (enabled && !frameOff && frame != null && layout != null)
        {
            frame = layout.repairAfterTick();
        }
    }

    @Subscribe(priority = 10)
    public void onBeforeRender(BeforeRender event)
    {
        if (enabled && layout != null)
        {
            menuOpen = client.isMenuOpen();
            GameState state = client.getGameState();
            if (frameOff)
            {
                // Release the framed HUD once. Margin input and clipping use only this frame.
                layout.release();
                frame = null;
            }
            else
            {
                frame = layout.update();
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
                    current.request(ScalePlan.fit(requested, host.getWidth(), host.getHeight(),
                        frame.mode == Mode.FRAMED_MODERN ? PanelLayout.modernWidth(layout.barWidth()) : 0, header));
                }
            }
        }
    }
}
