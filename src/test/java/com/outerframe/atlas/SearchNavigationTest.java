package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import java.util.List;
import java.util.Set;
import javax.swing.SwingUtilities;
import net.runelite.api.coords.WorldPoint;
import org.junit.Test;
import static com.outerframe.atlas.SearchIndex.Type.*;
import static org.junit.Assert.*;

/** Pick actual search suggestions against a small local index, without loading world data. */
public class SearchNavigationTest {
    private final BaseMap surface = new BaseMap(BaseMap.SURFACE, "Surface", 2000, 2000, 4000, 4000, 3000, 3000, BaseMap.SURFACE);
    private final BaseMap dungeon = new BaseMap(9999, "Asgarnian Ice Dungeon", 2900, 9400, 3100, 9600, 3000, 9500, 9999);

    private void pick(String query, SearchIndex.Hit hit, BaseMap expected, double x, double y) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            MapScreen screen = new MapScreen(null, new OuterFrameConfig() {}, () -> { throw new AssertionError("Unexpected world lookup"); });
            new BigWindow(null, screen);
            try {
                screen.setSize(828, 340);
                screen.setData(new BaseMaps(List.of(surface, dungeon)), new MapData(List.of(), Set.of(),
                    List.of(), List.of(), List.of(), new KindIndex(List.of()), new SearchIndex(List.of(hit))));
                screen.view.setPlayer(new WorldPoint(3222, 3218, 0));
                screen.opened();
                screen.setRouteClear(() -> fail("A search suggestion cleared the route"));
                screen.doLayout();
                var terrain = screen.view.getBounds();
                screen.search.setText(query);
                var items = screen.placeResults(screen.search.getText(), 8);
                assertEquals(1, items.size());
                assertEquals(hit.label, items.get(0).getText());
                items.get(0).doClick(0);
                screen.doLayout();

                assertSame(expected, screen.view.map);
                assertEquals(x, screen.view.targetX, 0);
                assertEquals(y, screen.view.targetY, 0);
                assertFalse(screen.view.following);
                assertNull(screen.view.selected());
                assertNull(screen.sidebar.active);
                assertFalse(screen.iconsShown);
                assertFalse(screen.detailScroll.isVisible());
                assertFalse(screen.typing.isRunning());
                assertEquals("", screen.search.getText());
                assertTrue(screen.sidebar.expanded);
                assertTrue(SwingUtilities.isDescendingFrom(screen.search, screen.sidebar));
                assertTrue(SwingUtilities.isDescendingFrom(screen.sidebar.resetZoom, screen.sidebar));
                assertEquals(terrain, screen.view.getBounds());
                assertTrue(screen.clearRoute.isVisible());
            } finally {
                screen.stop();
            }
        });
    }

    private void entrance(SearchIndex.Type type, PoiType icon) throws Exception {
        WorldPoint point = new WorldPoint(3010, 3150, 0);
        Poi poi = new Poi(icon, dungeon.name, point, surface, null, Needs.NONE, null, dungeon, null);
        pick("ice dungeon", new SearchIndex.Hit(type, poi.name, poi.name, null, poi, point, icon),
            surface, 3010.5, 3150.5);
    }

    @Test
    public void dungeonEntranceCentersWithoutOpeningItsDetails() throws Exception {
        entrance(ICON, PoiType.DUNGEON_ENTRANCE);
    }

    @Test
    public void gameIconCentersWithoutOpeningItsDetails() throws Exception {
        entrance(GAME_ICON, PoiType.GAME_ICON);
    }

    @Test
    public void placeCentersWithoutReplacingTheTools() throws Exception {
        MapData.Place place = new MapData.Place(new WorldPoint(2964, 3378, 0), "Falador", "settlement");
        pick("falador", new SearchIndex.Hit(PLACE, place.name, place.name, null, place, place.point, null),
            surface, 2964.5, 3378.5);
    }

    @Test
    public void mapOpensAtItsCenterWithoutReplacingTheTools() throws Exception {
        pick("ice dungeon", new SearchIndex.Hit(MAP, dungeon.name, dungeon.name, null, dungeon, null, null),
            dungeon, dungeon.centerX, dungeon.centerY);
    }

    @Test
    public void specificFishingSpotCentersWithoutOpeningTheListOfAllSpots() throws Exception {
        WorldPoint point = new WorldPoint(2845, 3430, 0);
        KindIndex.Kind kind = new KindIndex.Kind("Shark fishing spots", null, null);
        kind.entries.add(new KindIndex.Entry("Catherby", point, null, null));
        kind.groups = List.of(new Spawns.Group(kind.label, "Catherby", List.of(point)));
        pick("shark catherby", new SearchIndex.Hit(KIND_PLACE, "Shark fishing spots - Catherby",
            kind.label, "Catherby", kind, point, null), surface, 2845.5, 3430.5);
    }
}
