package com.outerframe;

import com.outerframe.LayoutTest.Root;
import com.outerframe.LayoutTest.Scene;
import net.runelite.api.ScriptID;
import net.runelite.api.gameval.InterfaceID.Bankmain;
import net.runelite.api.gameval.InterfaceID.Chatbox;
import net.runelite.api.gameval.InterfaceID.PmChat;
import net.runelite.api.gameval.SpriteID;
import net.runelite.api.gameval.VarClientID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.Widget;
import org.junit.Test;
import static net.runelite.api.gameval.InterfaceID.ToplevelOsrsStretch.*;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class FixedPanelsTest
{
    private final Scene s = new Scene();
    private final Root chat = add(CHAT_CONTAINER);
    private final Root area = add(Chatbox.CHATAREA);
    private final Root buttons = add(Chatbox.CONTROLS);
    private final Root front = add(VIEWPORT_TRACKER_FRONT);
    private final Root hud = add(HUD_CONTAINER_FRONT);
    private final Root modal = add(MAINMODAL);
    private final Widget prompt = mock(Widget.class);
    private final Widget bank = mock(Widget.class);
    private Root bankLayer;

    private Root add(int id)
    {
        Root r = new Root(false);
        when(s.client.getWidget(id)).thenReturn(r.widget);
        return r;
    }

    private void openBank()
    {
        bankLayer = add(Bankmain.INFINITE);
        // Original 512 x 334 modal and fill-parent bank layer.
        modal.w = 512;
        modal.h = 334;
        modal.wm = modal.hm = 0;
        modal.xm = modal.ym = 1;
        modal.widget.revalidate();
        when(s.client.getWidget(Bankmain.UNIVERSE)).thenReturn(bank);
        when(bank.getParentId()).thenReturn(Bankmain.INFINITE);
        when(bank.getOnLoadListener()).thenReturn(new Object[]{ScriptID.BANKMAIN_INIT, -2147483645});
        when(s.client.getWidget(Chatbox.MES_LAYER)).thenReturn(prompt);
        when(prompt.isSelfHidden()).thenReturn(true);
        add(Bankmain.ITEMS);
        add(Bankmain.SCROLLBAR);
    }

    private static void box(Root r, int x, int y, int w, int h)
    {
        assertArrayEquals(new int[]{x, y, w, h}, new int[]{r.left, r.top, r.width, r.height});
    }

    private void check(ClassicLayout layout, boolean expanded)
    {
        assertNotNull(layout.update());
        assertEquals(expanded, layout.expanded());
        box(s.world, 4, 4, 512, 334);
        box(front, 4, 4, 512, expanded ? 476 : 334);
        box(hud, 0, 0, 512, expanded ? 476 : 334);
        box(chat, 0, expanded ? 480 : 338, 519, expanded ? 23 : 165);
        box(area, 0, expanded ? 23 : 0, 519, 142);
        box(buttons, 0, expanded ? 0 : 142, 519, 23);
        assertEquals(480, chat.top + buttons.top);
        if (expanded)
        {
            assertEquals(chat.top, front.top + front.height);
            assertEquals(chat.height, area.top);
            box(modal, 0, 0, 512, 476);
            box(bankLayer, 0, 0, 512, 476);
        }
        else
        {
            assertEquals(chat.top, s.world.top + s.world.height);
        }
        verify(area.widget, never()).setHidden(anyBoolean());
        verify(s.client, never()).setVarcIntValue(anyInt(), anyInt());
    }

    @Test
    public void exactSizeCanvasStillAppliesNativeGeometryAndSprites()
    {
        when(s.client.getCanvasWidth()).thenReturn(765);
        when(s.client.getCanvasHeight()).thenReturn(503);
        Root map = add(MAP_CONTAINER);
        Root dial = add(MINIMAP);
        Root compass = add(COMPASSCLICK);
        Root side = add(SIDE_MENU);
        Root inv = add(SIDE_CONTAINER);
        Root stone = add(SIDE_BACKGROUND);
        stone.sprite = 897;
        dial.sprite = 1178;
        check(s.layout, false);
        box(map, 516, 4, 249, 163);
        box(dial, 54, 5, 145, 151);
        box(compass, 30, 2, 29, 29);
        box(side, 516, 167, 249, 336);
        box(inv, 31, 38, 190, 261);
        box(stone, 31, 38, 190, 261);
        assertEquals(SpriteID.FIXED_MAP_MASK, dial.sprite);
        assertEquals(SpriteID.SIDE_BACKGROUND, stone.sprite);
        check(s.layout, false);
        verify(dial.widget, times(1)).revalidate();
        verify(stone.widget, times(1)).setSpriteId(anyInt());
        verify(s.vp, times(1)).revalidate();
        assertEquals(260, s.world.left + s.world.width / 2);
        assertEquals(171, s.world.top + s.world.height / 2);
        s.layout.release();
        assertEquals(897, stone.sprite);
        assertEquals(1178, dial.sprite);
        assertEquals(1, s.world.hm);
    }

    @Test
    public void bankingUsesOnlyResizeTimerAndClosesCleanly()
    {
        assertTrue(new OuterFrameConfig() {}.largeBank());
        check(s.layout, false);
        openBank();
        check(s.layout, true);
        check(s.layout, true);
        verify(s.client, times(1)).runScript(839, Bankmain.UNIVERSE, Bankmain.INFINITE,
            Integer.MIN_VALUE, Integer.MIN_VALUE, Bankmain.SCROLLBAR, Bankmain.ITEMS);
        verify(bank, never()).setOriginalHeight(anyInt());
        verify(s.client, never()).runScript(eq(ScriptID.BANKMAIN_INIT), any());
        when(s.client.getWidget(Bankmain.UNIVERSE)).thenReturn(null);
        check(s.layout, false);
        assertEquals(334, modal.height);
        assertEquals(1, modal.ym);
        assertEquals(1, bankLayer.hm);
        assertEquals(1, bankLayer.wm);
    }

    @Test
    public void quantitySearchAndRunelitePromptsTakePrecedence()
    {
        openBank();
        check(s.layout, true);
        for (int mode : new int[]{1, 11, -2, -3})
        {
            when(s.client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(mode);
            check(s.layout, false);
            assertEquals(334, modal.height);
            when(s.client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(0);
            check(s.layout, true);
        }
        when(prompt.isSelfHidden()).thenReturn(false);
        check(s.layout, false);
        when(prompt.isSelfHidden()).thenReturn(true);
        check(s.layout, true);
        when(bank.isHidden()).thenReturn(true);
        check(s.layout, false);
    }

    @Test
    public void optionSwitchAndDisableAtBankAreReversible()
    {
        openBank();
        OuterFrameConfig config = mock(OuterFrameConfig.class);
        when(config.frameStyle()).thenReturn(OuterFrameConfig.FrameStyle.FIXED_STYLE);
        ClassicLayout layout = new ClassicLayout(s.client, config);
        check(layout, false);
        when(config.largeBank()).thenReturn(true);
        layout.invalidate();
        check(layout, true);
        when(config.largeBank()).thenReturn(false);
        layout.invalidate();
        check(layout, false);
        when(config.largeBank()).thenReturn(true);
        layout.invalidate();
        check(layout, true);
        layout.release();
        assertFalse(layout.expanded());
        assertEquals(1, bankLayer.wm);
        assertEquals(334, modal.height);
        assertEquals(1, chat.hm);
        assertEquals(1, buttons.hm);
        assertEquals(1, front.wm);
        assertEquals(1, s.world.hm);
    }

    @Test
    public void skipPartialAndUnknownBanks()
    {
        openBank();
        when(bank.getOnLoadListener()).thenReturn(new Object[]{123});
        check(s.layout, false);
        when(bank.getOnLoadListener()).thenReturn(new Object[]{ScriptID.BANKMAIN_INIT});
        when(bank.getParentId()).thenReturn(-1);
        check(s.layout, false);
        when(bank.getParentId()).thenReturn(Bankmain.INFINITE);
        when(s.client.getWidget(Bankmain.ITEMS)).thenReturn(null);
        check(s.layout, false);
        add(Bankmain.ITEMS);
        when(s.client.getWidget(Chatbox.MES_LAYER)).thenReturn(null);
        check(s.layout, false);
        verify(bankLayer.widget, never()).setOriginalHeight(anyInt());
    }

    @Test
    public void failureInResizeKeepsChatAndSceneUsable()
    {
        openBank();
        doThrow(new IllegalStateException("Simulated missing handler")).when(s.client).runScript(
            839, Bankmain.UNIVERSE, Bankmain.INFINITE, Integer.MIN_VALUE,
            Integer.MIN_VALUE, Bankmain.SCROLLBAR, Bankmain.ITEMS);
        check(s.layout, false);
        check(s.layout, false);
        assertEquals(334, modal.height);
        assertEquals(1, bankLayer.hm);
        verify(s.client, times(1)).runScript(839, Bankmain.UNIVERSE, Bankmain.INFINITE,
            Integer.MIN_VALUE, Integer.MIN_VALUE, Bankmain.SCROLLBAR, Bankmain.ITEMS);
    }

    @Test
    public void recoverRewrittenChatAndReplacedSprite()
    {
        Root old = add(SIDE_BACKGROUND);
        old.sprite = 897;
        check(s.layout, false);
        Root replacement = add(SIDE_BACKGROUND);
        replacement.sprite = 3200;
        area.w = 123;
        chat.x = 50;
        check(s.layout, false);
        assertEquals(897, old.sprite);
        assertEquals(SpriteID.SIDE_BACKGROUND, replacement.sprite);
        s.layout.release();
        assertEquals(3200, replacement.sprite);
    }

    private void minimizeChat()
    {
        when(s.client.getVarcIntValue(VarClientID.CHAT_VIEW)).thenReturn(1337);
        when(area.widget.isSelfHidden()).thenReturn(true);
        when(s.client.getWidget(Chatbox.MES_LAYER)).thenReturn(prompt);
        when(prompt.isSelfHidden()).thenReturn(true);
    }

    private void checkTallScene(boolean atBank)
    {
        assertNotNull(s.layout.update());
        assertTrue(s.layout.tallScene());
        assertEquals(atBank, s.layout.expanded());
        box(s.world, 4, 4, 512, 476);
        assertEquals(260, s.world.left + s.world.width / 2);
        assertEquals(242, s.world.top + s.world.height / 2);
        box(front, 4, 4, 512, 476);
        box(hud, 0, 0, 512, 476);
        boolean hidden = area.widget.isSelfHidden();
        box(chat, 0, hidden ? 338 : 480, 519, hidden ? 165 : 23);
        box(area, 0, hidden ? 0 : 23, 519, 142);
        box(buttons, 0, hidden ? 142 : 0, 519, 23);
        assertEquals(480, chat.top + buttons.top);
        assertEquals(s.world.top + s.world.height, chat.top + (hidden ? area.height : 0));
        verify(area.widget, never()).setHidden(anyBoolean());
        verify(s.client, never()).setVarcIntValue(anyInt(), anyInt());
    }

    @Test
    public void collapsingAndRestoringChatRecentersOnlyTheScene()
    {
        Root back = add(VIEWPORT_TRACKER_BACK);
        Root rearHud = add(HUD_CONTAINER_BACK);
        Root pm = add(PM_CONTAINER);
        Root map = add(MAP_CONTAINER);
        Root inventory = add(SIDE_CONTAINER);
        Root multi = add(MULTIWAY_ICON);
        Root grave = add(GRAVESTONE);
        check(s.layout, false);
        Frame frame = s.layout.update();
        minimizeChat();
        checkTallScene(false);
        checkTallScene(false);
        assertSame(frame, s.layout.update());
        box(back, 4, 4, 512, 476);
        box(rearHud, 0, 0, 512, 476);
        box(pm, 4, 4, 512, 476);
        box(multi, 472, 438, 25, 25);
        box(grave, 469, 453, 30, 25);
        box(map, 516, 4, 249, 163);
        box(inventory, 31, 38, 190, 261);
        verify(s.vp, times(2)).revalidate();
        when(s.client.getVarcIntValue(VarClientID.CHAT_VIEW)).thenReturn(0);
        when(area.widget.isSelfHidden()).thenReturn(false);
        check(s.layout, false);
        assertFalse(s.layout.tallScene());
        assertEquals(171, s.world.top + s.world.height / 2);
        box(back, 4, 4, 512, 334);
        box(pm, 4, 4, 512, 334);
        box(rearHud, 0, 0, 512, 334);
        verify(s.client, times(1)).runScript(904, CONTROL, 1130);
        minimizeChat();
        checkTallScene(false);
        s.layout.release();
        assertFalse(s.layout.tallScene());
        for (Root slot : new Root[]{s.world, back, rearHud, pm, front, hud, multi, grave, chat, area, buttons})
        {
            assertEquals(1, slot.hm);
            assertEquals(1, slot.wm);
        }
    }

    private void openTransparentChat()
    {
        when(s.client.getVarbitValue(VarbitID.CHATBOX_TRANSPARENCY)).thenReturn(1);
        when(s.client.getVarcIntValue(VarClientID.CHAT_VIEW)).thenReturn(0);
        when(area.widget.isSelfHidden()).thenReturn(false);
        when(s.client.getWidget(Chatbox.MES_LAYER)).thenReturn(prompt);
        when(prompt.isSelfHidden()).thenReturn(true);
        add(Chatbox.CHATDISPLAY);
        add(Chatbox.MES_LAYER_HIDE);
    }

    private void checkTransparentChat()
    {
        assertNotNull(s.layout.update());
        assertTrue(s.layout.tallScene());
        assertFalse(s.layout.expanded());
        box(s.world, 4, 4, 512, 476);
        assertEquals(242, s.world.top + s.world.height / 2);
        box(front, 4, 4, 512, 334);
        box(hud, 0, 0, 512, 334);
        box(chat, 0, 338, 519, 165);
        box(area, 0, 0, 519, 142);
        box(buttons, 0, 142, 519, 23);
        assertEquals(s.world.top + s.world.height, chat.top + buttons.top);
    }

    @Test
    public void togglingTransparencyCentersTheSceneWithoutHidingMessagesOrChangingInput()
    {
        Root pm = add(PM_CONTAINER);
        Root multi = add(MULTIWAY_ICON);
        Root grave = add(GRAVESTONE);
        Root back = add(VIEWPORT_TRACKER_BACK);
        Root rearHud = add(HUD_CONTAINER_BACK);
        Root background = add(Chatbox.CHAT_BACKGROUND);
        check(s.layout, false);
        Frame frame = s.layout.update();
        openTransparentChat();
        for (int clicks : new int[]{0, 1})
        {
            when(s.client.getVarbitValue(VarbitID.TRANSPARENT_CHATBOX_BLOCKCLICK)).thenReturn(clicks);
            checkTransparentChat();
            box(back, 4, 4, 512, 476);
            box(rearHud, 0, 0, 512, 476);
            box(pm, 4, 4, 512, 334);
            box(multi, 472, 296, 25, 25);
            box(grave, 469, 311, 30, 25);
            assertSame(frame, s.layout.update());
        }
        verify(s.vp, times(2)).revalidate();
        minimizeChat();
        checkTallScene(false);
        openTransparentChat();
        checkTransparentChat();
        when(s.client.getVarbitValue(VarbitID.CHATBOX_TRANSPARENCY)).thenReturn(0);
        check(s.layout, false);
        assertFalse(s.layout.tallScene());
        assertEquals(171, s.world.top + s.world.height / 2);
        when(s.client.getVarbitValue(VarbitID.CHATBOX_TRANSPARENCY)).thenReturn(1);
        checkTransparentChat();
        s.layout.release();
        assertFalse(s.layout.tallScene());
        assertEquals(1, s.world.hm);
        assertEquals(1, chat.hm);
        for (Root slot : new Root[]{chat, area, buttons, background})
        {
            verify(slot.widget, never()).setHidden(anyBoolean());
            verify(slot.widget, never()).setNoClickThrough(anyBoolean());
            verify(slot.widget, never()).setNoScrollThrough(anyBoolean());
        }
        verify(s.client, never()).setVarbit(anyInt(), anyInt());
        verify(s.client, never()).setVarcIntValue(anyInt(), anyInt());
    }

    @Test
    public void dialogueAndMissingWidgetsTemporarilyOverrideTransparentChat()
    {
        openTransparentChat();
        checkTransparentChat();
        Widget display = s.client.getWidget(Chatbox.CHATDISPLAY);
        Widget normal = s.client.getWidget(Chatbox.MES_LAYER_HIDE);
        when(display.isHidden()).thenReturn(true);
        check(s.layout, false);
        when(display.isHidden()).thenReturn(false);
        when(normal.isSelfHidden()).thenReturn(true);
        check(s.layout, false);
        when(normal.isSelfHidden()).thenReturn(false);
        when(s.client.getVarcIntValue(VarClientID.CRM_OVERLAY_ACTIVE)).thenReturn(1);
        check(s.layout, false);
        when(s.client.getVarcIntValue(VarClientID.CRM_OVERLAY_ACTIVE)).thenReturn(0);
        when(prompt.isSelfHidden()).thenReturn(false);
        check(s.layout, false);
        when(prompt.isSelfHidden()).thenReturn(true);
        when(s.client.getWidget(Chatbox.CHATDISPLAY)).thenReturn(null);
        check(s.layout, false);
        when(s.client.getWidget(Chatbox.CHATDISPLAY)).thenReturn(display);
        checkTransparentChat();
    }

    @Test
    public void transparentChatReturnsAfterBankFoldAndQuantityPrompt()
    {
        openTransparentChat();
        checkTransparentChat();
        openBank();
        checkTallScene(true);
        box(bankLayer, 0, 0, 512, 476);
        when(s.client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(1);
        check(s.layout, false);
        when(s.client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(0);
        checkTallScene(true);
        when(s.client.getWidget(Bankmain.UNIVERSE)).thenReturn(null);
        checkTransparentChat();
        assertEquals(334, modal.height);
        assertEquals(1, bankLayer.hm);
    }

    @Test
    public void transparentChatKeepsStandardBankAboveMessagesWhenLargeBankIsOff()
    {
        openTransparentChat();
        openBank();
        ClassicLayout compactBank = new ClassicLayout(s.client, new OuterFrameConfig()
        {
            @Override public FrameStyle frameStyle() { return FrameStyle.FIXED_STYLE; }
            @Override public boolean largeBank() { return false; }
        });
        assertNotNull(compactBank.update());
        assertFalse(compactBank.expanded());
        assertTrue(compactBank.tallScene());
        assertEquals(334, modal.height);
        assertEquals(chat.top, front.top + front.height);
        box(s.world, 4, 4, 512, 476);
        box(chat, 0, 338, 519, 165);
        box(area, 0, 0, 519, 142);
        compactBank.release();
    }

    @Test
    public void promptsAndIncompleteChatOverrideMinimizedSelection()
    {
        minimizeChat();
        when(area.widget.isSelfHidden()).thenReturn(false);
        check(s.layout, false);
        when(area.widget.isSelfHidden()).thenReturn(true);
        checkTallScene(false);
        when(s.client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(11);
        check(s.layout, false);
        when(s.client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(0);
        when(prompt.isSelfHidden()).thenReturn(false);
        check(s.layout, false);
        when(prompt.isSelfHidden()).thenReturn(true);
        checkTallScene(false);
        when(buttons.widget.isHidden()).thenReturn(true);
        check(s.layout, false);
        when(buttons.widget.isHidden()).thenReturn(false);
        when(s.client.getWidget(Chatbox.MES_LAYER)).thenReturn(null);
        check(s.layout, false);
        when(s.client.getWidget(Chatbox.MES_LAYER)).thenReturn(prompt);
        checkTallScene(false);
    }

    @Test
    public void bankPreservesManualCollapseAcrossQuantityPromptsAndExit()
    {
        minimizeChat();
        checkTallScene(false);
        openBank();
        checkTallScene(true);
        box(bankLayer, 0, 0, 512, 476);
        when(s.client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(1);
        check(s.layout, false);
        when(s.client.getVarcIntValue(VarClientID.MESLAYERMODE)).thenReturn(0);
        checkTallScene(true);
        when(s.client.getWidget(Bankmain.UNIVERSE)).thenReturn(null);
        checkTallScene(false);
        assertEquals(334, modal.height);
        assertEquals(1, bankLayer.hm);
    }

    private void checkWhisper(Root pm, int line, int chatTop)
    {
        when(s.client.getWidget(PmChat.PM1).getOriginalY()).thenReturn(line);
        assertNotNull(s.layout.update());
        // The game measures a line's bottom edge up from the bottom of its parent.
        assertEquals(chatTop - 4, pm.top + pm.height - line);
        assertEquals(4, pm.top);
        assertEquals(512, pm.width);
    }

    @Test
    public void splitPrivateChatSitsRightAboveChat()
    {
        Root pm = add(PM_CONTAINER);
        add(PmChat.PM1);
        // Lines skip the 165 pixels of open chat, or just its buttons.
        checkWhisper(pm, 169, 338);
        openTransparentChat();
        checkWhisper(pm, 169, 338);
        minimizeChat();
        checkWhisper(pm, 27, 480);
        // The line keeps its old offset until the next message rebuilds the box.
        checkWhisper(pm, 169, 480);
        when(s.client.getVarcIntValue(VarClientID.CHAT_VIEW)).thenReturn(0);
        when(area.widget.isSelfHidden()).thenReturn(false);
        checkWhisper(pm, 27, 338);
        checkWhisper(pm, 4, 338);
        s.layout.release();
        assertEquals(1, pm.hm);
    }

    @Test
    public void whispersFromABankVisitReturnAboveChat()
    {
        Root pm = add(PM_CONTAINER);
        add(PmChat.PM1);
        checkWhisper(pm, 169, 338);
        openBank();
        checkWhisper(pm, 169, 338);
        assertEquals(23, chat.height);
        // One arriving now only skips the folded chat's 23 pixels.
        checkWhisper(pm, 27, 338);
        when(s.client.getWidget(Bankmain.UNIVERSE)).thenReturn(null);
        checkWhisper(pm, 27, 338);
        assertEquals(165, chat.height);
        checkWhisper(pm, 169, 338);
    }
}
