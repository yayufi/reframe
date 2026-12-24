package com.outerframe;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.Player;
import net.runelite.api.gameval.InterfaceID.HpbarHud;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.game.NPCManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/** Simulate both overlay passes around the OSRS widget draw. */
public class NativeBossBarTest
{
    private static final int[] DECORATIONS = {HpbarHud.HP_BAR_EXTRA, HpbarHud.HP_BAR_1,
        HpbarHud.HP_BAR_2, HpbarHud.HEALTH_BAR_LOWER_THRESHOLD, HpbarHud.HEALTH_BAR_UPPER_THRESHOLD};
    private final Client client = mock(Client.class);
    private final TopHud hud = new TopHud(client, mock(NPCManager.class),
        new SkillIconManager(), new TooltipManager());
    private final Rectangle top = new Rectangle(30, 40, 765, 36);
    private final Graphics2D g = new BufferedImage(825, 590, BufferedImage.TYPE_INT_RGB).createGraphics();
    private LayoutTest.Root hp;

    static LayoutTest.Root standardBoss(Client client)
    {
        LayoutTest.Root hp = new LayoutTest.Root(false);
        hp.wm = hp.hm = 0;
        hp.w = 200;
        hp.h = 42;
        hp.widget.revalidate();
        Player player = mock(Player.class);
        Widget title = mock(Widget.class);
        Widget fill = mock(Widget.class);
        when(client.getLocalPlayer()).thenReturn(player);
        when(client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC)).thenReturn(NpcID.COWBOSS);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS)).thenReturn(1);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(58);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP)).thenReturn(58);
        when(client.getWidget(HpbarHud.HP)).thenReturn(hp.widget);
        when(hp.widget.getParentId()).thenReturn(HpbarHud.HPDODGER);
        when(client.getWidget(HpbarHud.CREATURE_NAME)).thenReturn(title);
        when(title.getText()).thenReturn("Brutus");
        when(client.getWidget(HpbarHud.HEALTH_BAR_REMAINING)).thenReturn(fill);
        when(fill.getTextColor()).thenReturn(0x00cc00);
        for (int id : DECORATIONS)
        {
            Widget decoration = mock(Widget.class);
            when(decoration.isHidden()).thenReturn(true);
            when(client.getWidget(id)).thenReturn(decoration);
        }
        return hp;
    }

    @Before public void setup()
    {
        hp = standardBoss(client);
        when(client.getGameState()).thenReturn(GameState.LOGGED_IN);
        when(client.getCanvasWidth()).thenReturn(825);
        when(client.getCanvasHeight()).thenReturn(590);
        hud.tick();
    }

    @After public void finish()
    {
        g.dispose();
        verify(hp.widget, never()).setHidden(anyBoolean());
        verify(hp.widget, never()).setOriginalX(anyInt());
        verify(hp.widget, never()).setOriginalY(anyInt());
        verify(hp.widget, never()).setRelativeX(anyInt());
        verify(hp.widget, never()).setRelativeY(anyInt());
        verify(client, never()).setVarbit(anyInt(), anyInt());
    }

    @Test public void fullHealthBeforeFirstHitAndUpdatesBetweenFrames()
    {
        for (int current : new int[]{58, 58, 45, 39, 0})
        {
            when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(current);
            hud.tick();
            assertEquals(current, hud.health.boss().hp);
            assertNull(hud.health.target());
            hud.draw(g, top);
            assertEquals(0, hp.width);
            assertEquals(0, hp.height);
            assertFalse(hp.widget.isHidden());
            hud.render(g);
            assertEquals(200, hp.width);
            assertEquals(42, hp.height);
        }
    }

    @Test public void ordinaryGreenCanChangeDuringTheFightWithoutBringingBackTheNativeBar()
    {
        Widget fill = client.getWidget(HpbarHud.HEALTH_BAR_REMAINING);
        for (int color : new int[]{0x00cc00, 0x00c800, 0xff00c800, 0xff00cc00})
        {
            when(fill.getTextColor()).thenReturn(color);
            hud.draw(g, top);
            assertEquals(0, hp.width);
            assertEquals(0, hp.height);
            hud.render(g);
            assertEquals(200, hp.width);
            assertEquals(42, hp.height);
        }
        for (int color : new int[]{0x00c700, 0x00c801, 0x00ff00, 0x009ccc, 0xff009ccc})
        {
            when(fill.getTextColor()).thenReturn(color);
            hud.draw(g, top);
            assertEquals(200, hp.width);
            hud.render(g);
        }
    }

    private NPC noIdBrutus()
    {
        NPC npc = mock(NPC.class);
        when(npc.getId()).thenReturn(NpcID.COWBOSS);
        when(npc.getName()).thenReturn("Brutus");
        when(npc.getHealthScale()).thenReturn(-1);
        when(npc.getHealthRatio()).thenReturn(-1);
        when(client.getLocalPlayer().getInteracting()).thenReturn(npc);
        when(client.getVarpValue(VarPlayerID.HPBAR_HUD_NPC)).thenReturn(-1);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(40);
        when(client.getWidget(HpbarHud.HEALTH_BAR_REMAINING).getTextColor()).thenReturn(0x00c800);
        hud.tick();
        return npc;
    }

    @Test public void namedBrutusWithoutAnIdRequiresTheLiveTitleAndCurrentExactHp()
    {
        NPC npc = noIdBrutus();
        assertEquals("Brutus", hud.health.boss().name);
        assertEquals(40, hud.health.boss().hp);
        assertFalse(hud.health.boss().estimated);
        hud.draw(g, top);
        assertEquals(0, hp.width);
        hud.render(g);
        assertEquals(200, hp.width);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(39);
        assertFalse(hud.health.canReplaceNative());
        hud.tick();
        assertTrue(hud.health.canReplaceNative());
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP)).thenReturn(75);
        assertFalse(hud.health.canReplaceNative());
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BASEHP)).thenReturn(58);
        when(client.getWidget(HpbarHud.CREATURE_NAME).isHidden()).thenReturn(true);
        assertFalse(hud.health.canReplaceNative());
        when(client.getWidget(HpbarHud.CREATURE_NAME).isHidden()).thenReturn(false);
        when(npc.getName()).thenReturn("Something else");
        assertTrue(hud.health.canReplaceNative());
        when(npc.getName()).thenReturn("Brutus");
        when(npc.getId()).thenReturn(NpcID.COWBOSS_PET);
        assertTrue(hud.health.canReplaceNative());
        when(client.getLocalPlayer().getInteracting()).thenReturn(null);
        assertTrue(hud.health.canReplaceNative());
        when(client.getWidget(HpbarHud.CREATURE_NAME).getText()).thenReturn("");
        assertFalse(hud.health.canReplaceNative());
    }

    @Test public void noIdCannotOverrideOtherMetersOrReplaceMissingHealth()
    {
        noIdBrutus();
        assertTrue(hud.health.canReplaceNative());
        for (int id : DECORATIONS)
        {
            Widget feature = client.getWidget(id);
            when(feature.isHidden()).thenReturn(false);
            hud.draw(g, top);
            assertEquals(200, hp.width);
            when(feature.isHidden()).thenReturn(true);
        }
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS_DISABLED)).thenReturn(1);
        assertFalse(hud.health.canReplaceNative());
        when(hp.widget.isHidden()).thenReturn(true);
        hud.health.clear();
        hud.tick();
        assertNull(hud.health.boss());
        hud.draw(g, top);
        verify(hp.widget, never()).setOriginalWidth(anyInt());
    }

    @Test public void clientThatDoesNotApplyRequestedSizeGetsItsDimensionsBackImmediately()
    {
        doNothing().when(hp.widget).revalidate();
        hud.draw(g, top);
        verify(hp.widget).setOriginalWidth(0);
        assertEquals(200, hp.w);
        assertEquals(42, hp.h);
        hud.render(g);
        verify(hp.widget, times(1)).setOriginalWidth(200);
    }

    @Test public void compactShieldAndOrdinaryBarCanAlternateBetweenDraws()
    {
        Widget fill = client.getWidget(HpbarHud.HEALTH_BAR_REMAINING);
        Widget title = client.getWidget(HpbarHud.CREATURE_NAME);
        NPCComposition def = mock(NPCComposition.class);
        when(client.getNpcDefinition(NpcID.COWBOSS)).thenReturn(def);
        when(def.getName()).thenReturn("Brutus");
        when(title.isHidden()).thenReturn(true);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS_COMPACT_ENABLED)).thenReturn(1);
        hp.w = 138;
        hp.h = 24;
        hp.widget.revalidate();
        hud.tick();
        for (int color : new int[]{0x00c800, 0x009ccc, 0x00c800})
        {
            when(fill.getTextColor()).thenReturn(color);
            hud.draw(g, top);
            assertEquals(color == 0x009ccc ? 138 : 0, hp.width);
            hud.render(g);
            assertEquals(138, hp.width);
            assertEquals(24, hp.height);
        }
    }

    @Test public void compactUsesItsOwnSizeAndTheGameCanResizeBetweenPasses()
    {
        hp.w = 138;
        hp.h = 24;
        hp.widget.revalidate();
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_BOSS_COMPACT_ENABLED)).thenReturn(1);
        NPCComposition def = mock(NPCComposition.class);
        when(client.getNpcDefinition(NpcID.COWBOSS)).thenReturn(def);
        when(def.getName()).thenReturn("Brutus");
        when(client.getWidget(HpbarHud.CREATURE_NAME).isHidden()).thenReturn(true);
        hud.tick();
        assertEquals("Brutus", hud.health.boss().name);
        assertEquals(58, hud.health.boss().hp);
        hud.draw(g, top);
        assertEquals(0, hp.width);
        assertEquals(0, hp.height);
        hud.render(g);
        assertEquals(138, hp.width);
        assertEquals(24, hp.height);
        when(client.getVarbitValue(VarbitID.HPBAR_HUD_HP)).thenReturn(42);
        hud.tick();
        assertEquals(42, hud.health.boss().hp);
        hud.draw(g, top);
        assertEquals(0, hp.width);
        hp.w = 180;
        hud.render(g);
        assertEquals(180, hp.width);
        assertEquals(24, hp.height);
    }

    @Test public void neverOverwriteANewWidgetOrAnotherPluginsCollapse()
    {
        hp.h = 0;
        hud.draw(g, top);
        hud.render(g);
        verify(hp.widget, never()).setOriginalHeight(anyInt());
        hp.h = 42;
        hud.draw(g, top);
        assertEquals(0, hp.width);
        Widget other = mock(Widget.class);
        when(client.getWidget(HpbarHud.HP)).thenReturn(other);
        hud.render(g);
        verifyNoInteractions(other);
    }

    @Test public void specialDisplaysAndIncompleteInterfacesAreNeverSuppressed()
    {
        for (int id : DECORATIONS)
        {
            Widget piece = client.getWidget(id);
            when(piece.isHidden()).thenReturn(false);
            hud.draw(g, top);
            assertEquals(200, hp.width);
            when(piece.isHidden()).thenReturn(true);
        }
        when(client.getVarpValue(VarPlayerID.HPBAR_HUD_SHOW_EXTRA_BAR)).thenReturn(1);
        hud.draw(g, top);
        when(client.getVarpValue(VarPlayerID.HPBAR_HUD_SHOW_EXTRA_BAR)).thenReturn(0);
        Widget fill = client.getWidget(HpbarHud.HEALTH_BAR_REMAINING);
        when(fill.getTextColor()).thenReturn(0x009ccc);
        hud.draw(g, top);
        when(fill.getTextColor()).thenReturn(0x00cc00);
        when(client.getWidget(HpbarHud.HP_BAR_1)).thenReturn(null);
        hud.draw(g, top);
        verify(hp.widget, never()).setOriginalWidth(anyInt());
    }

    @Test public void slimStoneBarOnlyReplacesNativeWhenFullyVisible()
    {
        top.height = 32;
        hud.panel.setStyle(false, false, false);
        g.setClip(top.x, top.y, top.width, 31);
        hud.draw(g, top);
        verify(hp.widget, never()).setOriginalWidth(anyInt());
        g.setClip(top);
        hud.draw(g, top);
        assertEquals(0, hp.width);
        hud.render(g);
        assertEquals(200, hp.width);
        assertEquals(42, hp.height);
    }

    @Test public void noHandoffDuringResizeClippingOrLoading()
    {
        g.setClip(31, 40, 764, 36);
        hud.draw(g, top);
        g.setClip(null);
        hud.draw(g, new Rectangle(0, 0, 765, 18));
        when(client.getCanvasWidth()).thenReturn(765);
        hud.draw(g, top);
        when(client.getCanvasWidth()).thenReturn(825);
        when(client.getGameState()).thenReturn(GameState.LOADING);
        hud.draw(g, top);
        verify(hp.widget, never()).setOriginalWidth(anyInt());
    }

    @Test public void unknownParentsAndInteractiveWidgetsStayIntact()
    {
        when(hp.widget.getClickMask()).thenReturn(1);
        hud.draw(g, top);
        when(hp.widget.getClickMask()).thenReturn(0);
        when(hp.widget.getParentId()).thenReturn(HpbarHud.HPDODGERSIDE);
        hud.draw(g, top);
        verify(hp.widget, never()).setOriginalWidth(anyInt());
    }
}
