package com.outerframe;

import com.google.inject.Provides;
import com.outerframe.Frame.Mode;
import com.outerframe.OuterFrameConfig.FrameStyle;
import java.awt.Canvas;
import java.awt.Container;
import java.awt.Dimension;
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
    private static final int W = Constants.GAME_FIXED_WIDTH, H = Constants.GAME_FIXED_HEIGHT;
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
    private volatile NativeScale scaling;
    private volatile int requested;
    private ClassicLayout layout;
    private volatile Frame frame;
    private volatile boolean enabled;
    private volatile boolean menuOpen;
    private volatile int tipTicks;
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
        return manager.getConfig(OuterFrameConfig.class);
    }

    // RuneLite passes the stored names straight to Enum.valueOf when building the
    // cog. A proxy fallback alone won't work, even when the plugin is disabled.
    private static void ensureDropdownDefaults(ConfigManager manager)
    {
        OuterFrameConfig defaults = new OuterFrameConfig() {};
        // Read this before the old scale is converted. Earlier versions only had Fixed-style.
        // The retired Off scale kept the game's own layout, so those profiles move to Native.
        String scale = manager.getConfiguration(OuterFrameConfig.GROUP, "preset");
        // A saved style that this version doesn't have also moves to Native.
        boolean styled = manager.getConfiguration(OuterFrameConfig.GROUP, OuterFrameConfig.FRAME_STYLE) != null;
        FrameStyle style = styled || scale == null || "OFF".equals(scale) ? FrameStyle.NATIVE : FrameStyle.FIXED_STYLE;
        ensureDropdown(manager, OuterFrameConfig.FRAME_STYLE, style, FrameStyle.values());
        migrateSize(manager);
        ensureDropdown(manager, OuterFrameConfig.FRAME_SCALE, defaults.preset(), OuterFrameConfig.Preset.values());
        ensureDropdown(manager, OuterFrameConfig.BACKGROUND, defaults.background(), OuterFrameConfig.Background.values());
    }

    // Keeps the size from earlier versions, which saved Game scale for everyone. This runs once.
    private static void migrateSize(ConfigManager manager)
    {
        String group = OuterFrameConfig.GROUP, scale = manager.getConfiguration(group, "preset");
        if (scale == null) return;
        manager.unsetConfiguration(group, "preset");
        String style = manager.getConfiguration(group, OuterFrameConfig.FRAME_STYLE);
        Dimension size = manager.getConfiguration(group, "gameSize", Dimension.class);
        if (size != null && FrameStyle.CLEAR_VIEW.name().equals(style))
        {
            // Clear View's size left out the controls, which took 207 x 136 in those versions.
            size = new Dimension(Math.max(W, size.width) + 207, Math.max(H, size.height) + 136);
        }
        // Only Fixed-style used the percentage. Auto is gone, so it becomes Custom too.
        OuterFrameConfig.Preset next = OuterFrameConfig.Preset.CUSTOM;
        if (FrameStyle.FIXED_STYLE.name().equals(style))
        {
            Integer custom = manager.getConfiguration(group, "percent", int.class);
            int percent = "TRIPLE".equals(scale) ? 300 : "QUAD".equals(scale) ? 400
                : !"CUSTOM".equals(scale) ? 0 : custom == null ? 118 : Math.max(100, Math.min(400, custom));
            for (OuterFrameConfig.Preset choice : OuterFrameConfig.Preset.values())
            {
                if (percent == 0 ? choice.name().equals(scale) : choice.percent == percent) next = choice;
            }
            // Not in the menu. This width gives the same scale.
            if (percent > 0 && next == OuterFrameConfig.Preset.CUSTOM)
            {
                size = new Dimension((int) Math.round(W * percent / 100.0), (int) Math.round(H * percent / 100.0));
            }
        }
        if (size != null)
        {
            // Keep classic ratio is gone too. Save the height it gave.
            int width = Math.max(W, size.width);
            boolean ratio = Boolean.parseBoolean(manager.getConfiguration(group, "keepClassicRatio"));
            manager.setConfiguration(group, OuterFrameConfig.CUSTOM_SIZE, new Dimension(width,
                ratio ? (int) Math.round((double) H * width / W) : Math.max(H, size.height)));
        }
        manager.setConfiguration(group, OuterFrameConfig.FRAME_SCALE, next.name());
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
        requested = ScalePlan.request(config);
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
                && (OuterFrameConfig.BACKGROUND.equals(key) || OuterFrameConfig.FRAME_SCALE.equals(key)
                    || OuterFrameConfig.FRAME_STYLE.equals(key)))
            {
                ensureDropdownDefaults(configs);
            }
            if (OuterFrameConfig.BACKGROUND.equals(key))
            {
                background.setBackground(config.background());
                return;
            }
            // Typing a small number is a quick way to the lowest size.
            Dimension size = OuterFrameConfig.CUSTOM_SIZE.equals(key) ? config.customSize() : null;
            if (size != null && (size.width < W || size.height < H))
            {
                configs.setConfiguration(OuterFrameConfig.GROUP, key,
                    new Dimension(Math.max(W, size.width), Math.max(H, size.height))); // This calls us again.
                return;
            }
            if (!OuterFrameConfig.FRAME_STYLE.equals(key) && !OuterFrameConfig.FRAME_SCALE.equals(key)
                && !OuterFrameConfig.CUSTOM_SIZE.equals(key)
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

    @Subscribe(priority = 10)
    public void onBeforeRender(BeforeRender event)
    {
        if (enabled && layout != null)
        {
            menuOpen = client.isMenuOpen();
            GameState state = client.getGameState();
            frame = layout.update();
            NativeScale current = scaling;
            if (current != null && state != GameState.LOADING)
            {
                if (frame == null || frame.mode != Mode.CLASSIC)
                {
                    current.request(0);
                    return;
                }
                // Measure the unscaled host, never our own scaled canvas.
                Canvas canvas = client.getCanvas();
                Container host = canvas == null ? null : canvas.getParent();
                if (host != null && host.getWidth() > 0 && host.getHeight() > 0)
                {
                    current.request(ScalePlan.fit(requested, host.getWidth(), host.getHeight()));
                }
            }
        }
    }
}
