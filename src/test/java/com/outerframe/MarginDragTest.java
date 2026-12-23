package com.outerframe;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import com.google.inject.Guice;
import com.google.inject.Injector;
import java.awt.Canvas;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.lang.reflect.Type;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.events.BeforeRender;
import net.runelite.api.events.PostMenuSort;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.RuneLiteConfig;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.input.KeyManager;
import net.runelite.client.input.MouseManager;
import net.runelite.client.ui.ClientUI;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayRenderer;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.tooltip.TooltipOverlay;
import net.runelite.client.ui.overlay.worldmap.WorldMapOverlay;
import net.runelite.client.ui.overlay.infobox.InfoBox;
import net.runelite.client.ui.overlay.infobox.InfoBoxManager;
import net.runelite.client.ui.overlay.infobox.InfoBoxOverlay;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.stretchedmode.TranslateMouseListener;
import net.runelite.client.plugins.stretchedmode.TranslateMouseWheelListener;
import java.util.concurrent.atomic.AtomicReference;
import static org.mockito.Mockito.*;

/** Standalone headless RuneLite overlay test. No application shell, real game or game input. */
@RunWith(Parameterized.class)
public final class MarginDragTest {
    @Parameterized.Parameters(name = "display scale {0}%")
    public static Object[][] scales() {
        return new Object[][] {{100}, {110}, {118}, {150}, {200}};
    }

    static final int W = 1647, H = 1008;
    static final Rectangle FRAME = new Rectangle((W - 765) / 2, (H - 503) / 2, 765, 503);
    private final Canvas source = new Canvas();
    private final BufferedImage image = new BufferedImage(W, H, BufferedImage.TYPE_INT_ARGB);
    private final Dimension display;
    private int[] backdrop;
    private final int percent;

    public MarginDragTest(int percent) {
        // Keep the same logical canvas so all four sides have room for a panel at every scale.
        // Fractional sizes round up to whole display pixels; the two actual ratios can differ.
        this.percent = percent;
        display = new Dimension((W * percent + 99) / 100, (H * percent + 99) / 100);
        source.setSize(display);
    }

    private Point physical(Point p) {
        // Pick a physical pixel within this logical pixel, before RuneLite truncates on input.
        if (display.width == W && display.height == H) return new Point(p);
        return new Point((int) Math.round((p.x + 0.5) * display.width / W),
            (int) Math.round((p.y + 0.5) * display.height / H));
    }

    static final class SamplePanel extends OverlayPanel {
        @Override public Dimension render(Graphics2D graphics) {
            panelComponent.getChildren().add(LineComponent.builder().left("Reward points").right("1 / 1").build());
            return super.render(graphics);
        }
    }

    static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private MouseEvent event(int id, Point logical, int button) {
        Point p = physical(logical);
        int mask = MouseEvent.ALT_DOWN_MASK;
        if (id == MouseEvent.MOUSE_DRAGGED || id == MouseEvent.MOUSE_PRESSED) mask |= MouseEvent.BUTTON1_DOWN_MASK;
        return new MouseEvent(source, id, 1L, mask, p.x, p.y, 1, false, button);
    }

    private void checkWheel(MouseManager mouse, int x, int y) {
        Point logical = new Point(x, y);
        Point p = physical(logical);
        MouseWheelEvent raw = new MouseWheelEvent(source, MouseEvent.MOUSE_WHEEL, 1L, 0,
            p.x, p.y, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, -1);
        MouseWheelEvent translated = mouse.processMouseWheelMoved(raw);
        require(logical.equals(translated.getPoint()), "Wheel coordinates wrong at " + logical);
        require(translated.isConsumed() == !FRAME.contains(logical), "Wheel guard wrong at " + logical);
        require(translated.getWheelRotation() == -1, "Wheel direction changed");
    }

    private void frame(EventBus bus, OverlayRenderer renderer) {
        Graphics2D g = image.createGraphics();
        try {
            g.setColor(Color.CYAN);
            g.fillRect(0, 0, W, H);
            bus.post(new BeforeRender());
            renderer.renderOverlayLayer(g, OverlayLayer.ABOVE_SCENE);
            renderer.renderOverlayLayer(g, OverlayLayer.UNDER_WIDGETS);
            renderer.renderAfterInterface(g, InterfaceID.TOPLEVEL_OSRS_STRETCH, Collections.emptyList());
            renderer.renderOverlayLayer(g, OverlayLayer.ALWAYS_ON_TOP);
            bus.post(new PostMenuSort());
        } finally {
            g.dispose();
        }
    }

    static Injector overlayInjector(Client client, ConfigManager config, EventBus bus) {
        return Guice.createInjector(b -> {
            b.bind(Client.class).toProvider(() -> client);
            b.bind(ConfigManager.class).toProvider(() -> config);
            b.bind(RuneLiteConfig.class).toInstance(new RuneLiteConfig() {});
            b.bind(EventBus.class).toInstance(bus);
            b.bind(ClientUI.class).toProvider(() -> mock(ClientUI.class));
            b.bind(ChatMessageManager.class).toProvider(() -> mock(ChatMessageManager.class));
            b.bind(TooltipOverlay.class).toProvider(() -> stubOverlay(TooltipOverlay.class));
            b.bind(WorldMapOverlay.class).toProvider(() -> stubOverlay(WorldMapOverlay.class));
        });
    }

    private static <T extends Overlay> T stubOverlay(Class<T> type) {
        T overlay = mock(type);
        when(overlay.getLayer()).thenReturn(OverlayLayer.ALWAYS_ON_TOP);
        when(overlay.getPosition()).thenReturn(OverlayPosition.DYNAMIC);
        when(overlay.getName()).thenReturn(type.getSimpleName());
        return overlay;
    }

    @Test
    public void nativeOverlayAndInfoboxMoveToAllFourMarginsAndBack() {
        Client client = mock(Client.class);
        Widget hud = mock(Widget.class);
        when(hud.getBounds()).thenReturn(FRAME);
        when(client.getWidget(InterfaceID.ToplevelOsrsStretch.HUD_CONTAINER_FRONT)).thenReturn(hud);
        when(client.getTopLevelInterfaceId()).thenReturn(InterfaceID.TOPLEVEL_OSRS_STRETCH);
        when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
        when(client.getCanvasWidth()).thenReturn(W);
        when(client.getCanvasHeight()).thenReturn(H);
        when(client.getRealDimensions()).thenReturn(new Dimension(W, H));
        when(client.isStretchedEnabled()).thenReturn(display.width != W);
        when(client.getStretchedDimensions()).thenReturn(display);
        when(client.isResized()).thenReturn(true);
        when(client.getViewportWidth()).thenReturn(FRAME.width);
        when(client.getViewportHeight()).thenReturn(FRAME.height);
        when(client.getViewportXOffset()).thenReturn(FRAME.x);
        when(client.getViewportYOffset()).thenReturn(FRAME.y);

        when(client.getMouseCanvasPosition()).thenReturn(new net.runelite.api.Point(0, 0));
        ConfigManager config = mock(ConfigManager.class);
        // A per-test, in-memory profile. RuneLite still chooses the keys, offsets and origin.
        Map<String, Object> profile = new HashMap<>();
        doAnswer(i -> {
            Object value = i.getArgument(2);
            profile.put(i.getArgument(0) + "." + i.getArgument(1), value instanceof Point ? new Point((Point)value) : value);
            return null;
        }).when(config).setConfiguration(anyString(), anyString(), any(Object.class));
        doAnswer(i -> {
            profile.remove(i.getArgument(0) + "." + i.getArgument(1));
            return null;
        }).when(config).unsetConfiguration(anyString(), anyString());
        when(config.getConfiguration(anyString(), anyString(), any(Type.class))).thenAnswer(i ->
            profile.get(i.getArgument(0) + "." + i.getArgument(1)));
        EventBus bus = new EventBus();
        Injector injector = overlayInjector(client, config, bus);
        OverlayRenderer renderer = injector.getInstance(OverlayRenderer.class);
        OverlayManager overlays = injector.getInstance(OverlayManager.class);
        KeyManager keys = injector.getInstance(KeyManager.class);
        MouseManager mouse = injector.getInstance(MouseManager.class);
        SamplePanel panel = new SamplePanel();
        Frame layout = Frame.fit(W, H, 0, 0);
        require(layout != null && FRAME.equals(new Rectangle(layout.x, layout.y, layout.width, layout.height)),
            "Logical game must stay 765 x 503 on " + display);
        overlays.add(new MarginOverlay(() -> layout));
        // Use RuneLite's translators directly. The Stretched Mode plugin is never started.
        mouse.registerMouseListener(0, new TranslateMouseListener(client));
        mouse.registerMouseWheelListener(0, new TranslateMouseWheelListener(client));
        MarginInput input = new MarginInput(() -> layout, () -> false);
        mouse.registerMouseListener(input);
        mouse.registerMouseWheelListener(input);
        for (int delta : new int[] {-1, 0}) {
            checkWheel(mouse, FRAME.x + delta, H / 2);
            checkWheel(mouse, FRAME.x + FRAME.width + delta, H / 2);
            checkWheel(mouse, W / 2, FRAME.y + delta);
            checkWheel(mouse, W / 2, FRAME.y + FRAME.height + delta);
        }
        // Sample the undecorated canvas before adding the draggable panels. It includes
        // the shadow in the narrow infobox lanes directly adjacent to the game.
        frame(bus, renderer);
        backdrop = image.getRGB(0, 0, W, H, null, 0, W);
        overlays.add(panel);
        testMoves(bus, renderer, keys, mouse, overlays, panel);
        overlays.remove(panel);

        InfoBoxManager boxes = injector.getInstance(InfoBoxManager.class);
        boxes.addInfoBox(new InfoBox(new BufferedImage(12, 12, BufferedImage.TYPE_INT_ARGB), mock(Plugin.class)) {
            @Override public String getText() { return "42"; }
            @Override public Color getTextColor() { return Color.WHITE; }
        });
        AtomicReference<Overlay> group = new AtomicReference<>();
        require(overlays.anyMatch(o -> o instanceof InfoBoxOverlay && group.compareAndSet(null, o)), "No infobox group");
        testMoves(bus, renderer, keys, mouse, overlays, group.get());
    }

    private void testMoves(EventBus bus, OverlayRenderer renderer, KeyManager keys, MouseManager mouse, OverlayManager overlays, Overlay panel) {
        // A RuneLite panel gets its preferred size from the previous frame.
        frame(bus, renderer);
        frame(bus, renderer);
        require(FRAME.contains(panel.getBounds()), "Panel should start inside frame: " + panel.getBounds());
        Point[] targets = {new Point(80, 350), new Point(1350, 350), new Point(600, 85), new Point(600, 895), new Point(680, 480)};
        if (percent == 110 && panel instanceof InfoBoxOverlay) {
            // One default-size infobox, physically centered in a 48px gap along each of the four sides.
            Rectangle box = panel.getBounds();
            targets = new Point[] { new Point(600, FRAME.y + FRAME.height + 4),
                new Point(600, FRAME.y - box.height - 4), new Point(FRAME.x - box.width - 4, 420),
                new Point(FRAME.x + FRAME.width + 4, 420), new Point(680, 480) };
        }
        for (Point target : targets) {
            keys.processKeyPressed(new KeyEvent(source, KeyEvent.KEY_PRESSED, 1L, KeyEvent.ALT_DOWN_MASK, KeyEvent.VK_ALT, KeyEvent.CHAR_UNDEFINED));
            Point from = panel.getBounds().getLocation();
            from.translate(15, 11);
            Point to = new Point(target);
            to.translate(15, 11);
            MouseEvent moved = mouse.processMouseMoved(event(MouseEvent.MOUSE_MOVED, from, MouseEvent.NOBUTTON));
            require(from.equals(moved.getPoint()), "Mouse coordinates wrong at " + from);
            frame(bus, renderer);
            require(mouse.processMousePressed(event(MouseEvent.MOUSE_PRESSED, from, MouseEvent.BUTTON1)).isConsumed(), "Alt-press failed at " + from);
            mouse.processMouseDragged(event(MouseEvent.MOUSE_DRAGGED, to, MouseEvent.NOBUTTON));
            frame(bus, renderer);
            require(mouse.processMouseReleased(event(MouseEvent.MOUSE_RELEASED, to, MouseEvent.BUTTON1)).isConsumed(), "Drag failed");
            keys.processKeyReleased(new KeyEvent(source, KeyEvent.KEY_RELEASED, 1L, 0, KeyEvent.VK_ALT, KeyEvent.CHAR_UNDEFINED));
            frame(bus, renderer);
            Rectangle bounds = panel.getBounds();
            require(target.equals(bounds.getLocation()), "Expected " + target + ", got " + bounds);
            boolean inside = FRAME.contains(target);
            require(inside ? FRAME.contains(bounds) : !FRAME.intersects(bounds), "Wrong side of margin");
            if (percent == 110 && panel instanceof InfoBoxOverlay && !inside) {
                // Check both physical edges, allowing for RuneLite's fractional stretch.
                double sx = (double) display.width / W, sy = (double) display.height / H;
                long reach = Math.max(
                    Math.max(Math.round(FRAME.x * sx) - Math.round(bounds.x * sx),
                        Math.round(bounds.getMaxX() * sx) - Math.round(FRAME.getMaxX() * sx)),
                    Math.max(Math.round(FRAME.y * sy) - Math.round(bounds.y * sy),
                        Math.round(bounds.getMaxY() * sy) - Math.round(FRAME.getMaxY() * sy)));
                require(reach > 0 && reach <= 48, "Infobox crosses snapped panel at 110%: " + bounds);
            }
            if (panel instanceof SamplePanel && !inside) {
                overlays.remove(panel);
                SamplePanel reloaded = new SamplePanel();
                overlays.add(reloaded);
                frame(bus, renderer);
                frame(bus, renderer);
                require(target.equals(reloaded.getBounds().getLocation()), "Saved origin lost at " + target);
                overlays.remove(reloaded);
                overlays.add(panel);
                frame(bus, renderer);
            }
            // Sample away from the 3 px game trim when an infobox is just to its right.
            int sampleX = bounds.x >= FRAME.x + FRAME.width ? bounds.x + bounds.width + 2 : bounds.x - 2;
            require(image.getRGB(sampleX, bounds.y) == backdrop[bounds.y * W + sampleX], "Unexpected background");
            require(image.getRGB(bounds.x + 3, bounds.y + 3) != backdrop[(bounds.y + 3) * W + bounds.x + 3], "Missing panel pixels");
        }
    }
}
