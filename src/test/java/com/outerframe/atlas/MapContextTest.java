package com.outerframe.atlas;

import com.outerframe.OuterFrameConfig;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.events.GameStateChanged;
import net.runelite.client.ui.overlay.worldmap.WorldMapPointManager;
import net.runelite.api.WorldView;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.gameval.VarbitID;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class MapContextTest {
    private final Client client = mock(Client.class);
    private final WorldView world = mock(WorldView.class);

    @Test public void bothGauntletsKeepTheLobbyAndHonorTheGameHotkeySetting() {
        when(client.getVarbitValue(VarbitID.PLAYER_IN_GAUNTLET)).thenReturn(1);
        var normal = MapContext.detect(client, new WorldPoint(1888, 5664, 0), null);
        assertEquals("The Gauntlet", normal.name);
        assertTrue(normal.nativeHotkey);
        assertEquals("View Gauntlet Map", normal.nativeAction);
        assertEquals(34, normal.anchorMap);
        assertEquals(new WorldPoint(3224, 12505, 0), normal.anchor);
        assertEquals(new WorldPoint(2239, 3384, 0), normal.surface);
        when(client.getVarbitValue(VarbitID.GAUNTLET_CORRUPTED)).thenReturn(1);
        when(client.getVarbitValue(VarbitID.SETTINGS_WORLD_MAP_HOTKEY_DISABLED)).thenReturn(1);
        var corrupted = MapContext.detect(client, new WorldPoint(1952, 5664, 0), null);
        assertEquals("The Corrupted Gauntlet", corrupted.name);
        assertEquals(normal.anchor, corrupted.anchor);
        assertEquals(normal.nativeAction, corrupted.nativeAction);
        assertFalse(corrupted.nativeHotkey);
    }

    @Test public void castleAndSangvestiMapsHaveDifferentQuestCutoffs() {
        when(client.getVarbitValue(VarbitID.IN_CASTLE_DRAKAN_INSTANCE)).thenReturn(1);
        when(client.getVarbitValue(VarbitID.MYQ6)).thenReturn(82, 83);
        assertEquals("View Castle Map", MapContext.globeAction(client));
        assertNull(MapContext.globeAction(client));
        when(client.getVarbitValue(VarbitID.IN_CASTLE_DRAKAN_INSTANCE)).thenReturn(0);
        when(client.getVarbitValue(VarbitID.IN_SANGVESTI_INSTANCE)).thenReturn(1);
        when(client.getVarbitValue(VarbitID.MYQ6)).thenReturn(88, 89);
        assertEquals("View Sangvesti Map", MapContext.globeAction(client));
        assertNull(MapContext.globeAction(client));
    }

    @Test public void guestsAndBuildersUseTheHouseSceneAndOnlyAKnownApproach() {
        var room = new WorldPoint(1950, 7054, 0);
        when(client.getTopLevelWorldView()).thenReturn(world);
        when(world.isInstance()).thenReturn(true);
        when(world.getMapRegions()).thenReturn(new int[]{7534, 7790});
        when(client.getVarbitValue(VarbitID.POH_HOUSE_LOCATION)).thenReturn(4);
        var guest = MapContext.detect(client, room, new WorldPoint(2951, 3224, 0));
        assertTrue(guest.house);
        assertNull(guest.nativeAction);
        assertEquals(new WorldPoint(2952, 3224, 0), guest.anchor);
        when(client.getVarbitValue(VarbitID.POH_BUILDING_MODE)).thenReturn(1);
        var building = MapContext.detect(client, new WorldPoint(5000, 5000, 2), null);
        assertTrue(building.house);
        assertNull(building.anchor);
        assertNull(building.surface);
        when(world.isInstance()).thenReturn(false);
        assertNull(MapContext.detect(client, room, null));
    }

    @Test public void labelsAreIndependentOfPartyStatusAndNeverOfferANativeRaidMap() {
        BaseMaps maps = LocalMapIndexTest.chartIndex().maps;
        when(client.getVarbitValue(VarbitID.TOA_CLIENT_PARTYSTATUS)).thenReturn(2);
        when(client.getVarbitValue(VarbitID.TOB_CLIENT_PARTYSTATUS)).thenReturn(2);
        assertNull(MapContext.detect(client, new WorldPoint(3353, 9119, 0), null));
        int[][] examples = {{3279,5238,1233,3573,0}, {3168,4448,3677,3219,0}, {3936,5408,3358,2711,1}};
        for (int i = 0; i < examples.length; i++) {
            int[] sample = examples[i];
            WorldPoint point = new WorldPoint(sample[0], sample[1], 0);
            assertNull(maps.find(point));
            MapContext context = MapContext.resolve(maps, point, null);
            assertEquals(maps.local.catalog.byId(11001 + i).getName(), context.name);
            assertNull(context.nativeAction);
            assertFalse(context.nativeHotkey);
            assertEquals(0, context.anchorMap);
            assertEquals(new WorldPoint(sample[2], sample[3], sample[4]), context.anchor);
        }
        assertNull(MapContext.resolve(maps, new WorldPoint(1888, 5664, 0), null).nativeAction);
        assertNull(MapContext.resolve(maps, null, null));
        assertNull(MapContext.resolve(null, new WorldPoint(3279, 5238, 0), null));
    }

    @Test public void liveTrackingDropsTheOldRoomOnLoadingAndResetsOnLogout() throws Exception {
        var atlas = new AtlasService();
        atlas.client = client;
        atlas.worldMapPoints = mock(WorldMapPointManager.class);
        Player player = mock(Player.class);
        when(client.getLocalPlayer()).thenReturn(player);
        when(client.getWorldView(0)).thenReturn(world);
        when(client.getTopLevelWorldView()).thenReturn(world);
        when(player.getWorldView()).thenReturn(world);
        when(world.isTopLevel()).thenReturn(true);
        when(player.getLocalLocation()).thenReturn(new LocalPoint(7 * 128, 6 * 128, 0));
        var index = LocalMapIndexTest.chartIndex();
        var center = index.maps.surface();
        when(world.getBaseX()).thenReturn(center.centerX - 7);
        when(world.getBaseY()).thenReturn(center.centerY - 6);
        SwingUtilities.invokeAndWait(() -> {
            atlas.screen = new MapScreen(null, new OuterFrameConfig() {}, () -> WorldData.NONE);
            atlas.screen.view.setMaps(index.maps);
        });
        try {
            var event = new GameStateChanged();
            event.setGameState(GameState.LOGGED_IN);
            atlas.onGameStateChanged(event);
            var view = atlas.screen.view;
            SwingUtilities.invokeAndWait(() -> {
                assertNotNull(view.player);
                assertFalse(view.noticeVisible());
            });
            event.setGameState(GameState.LOADING);
            atlas.onGameStateChanged(event);
            SwingUtilities.invokeAndWait(() -> assertNull(view.player));
            int[][][] scene = new int[4][13][13];
            scene[0][0][0] = ((3279 >> 3) << 14) | ((5238 >> 3) << 3);
            when(world.isInstance()).thenReturn(true);
            when(world.getInstanceTemplateChunks()).thenReturn(scene);
            event.setGameState(GameState.LOGGED_IN);
            atlas.onGameStateChanged(event);
            SwingUtilities.invokeAndWait(() -> {
                assertEquals(new WorldPoint(3279, 5238, 0), view.player);
                assertTrue(view.noticeVisible());
                assertEquals("Chambers of Xeric", view.context.name);
            });
            // Reusing a scene tile for another activity must not leave a stale title.
            scene[0][0][0] = ((1888 >> 3) << 14) | ((5664 >> 3) << 3);
            when(client.getVarbitValue(VarbitID.PLAYER_IN_GAUNTLET)).thenReturn(1);
            atlas.updatePlayer(player);
            SwingUtilities.invokeAndWait(() -> assertTrue(view.context.nativeHotkey));
            when(client.getVarbitValue(VarbitID.SETTINGS_WORLD_MAP_HOTKEY_DISABLED)).thenReturn(1);
            atlas.updatePlayer(player);
            SwingUtilities.invokeAndWait(() -> {
                assertFalse(view.context.nativeHotkey);
                assertEquals("The Gauntlet", view.context.name);
                view.setFollowing(false);
            });
            event.setGameState(GameState.LOGIN_SCREEN);
            atlas.onGameStateChanged(event);
            SwingUtilities.invokeAndWait(() -> {
                assertTrue(view.following);
                assertNull(view.context);
                assertNull(view.player);
            });
        } finally {
            SwingUtilities.invokeAndWait(atlas.screen::stop);
        }
    }
}
