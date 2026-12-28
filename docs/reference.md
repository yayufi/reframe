# Reframe settings reference

[User guide](usage.md) · [Back to Reframe](../README.md)

## Layout

**Switching layouts.** Classic and Modern share the same settings. New profiles start in **Native** at 1024 × 673. Profiles from earlier versions start in **Fixed-style** at their saved scale. The game’s own **Fixed Mode** is left alone.

**Frame style.** Native keeps the usual layout. **Clear View** moves the minimap, inventory and chat to the edges of the 3D view. RuneLite’s Stretched Mode controls interface scaling in both styles. **Fixed-style** scales the whole frame. Modern keeps its native controls.

**Game size** sets the width and height in Native and Clear View. Clear View adds the minimap, inventory and chat outside this area. The game fits the available space and returns to your saved size when there’s room. Stretched Mode can increase the minimum size.

**Keep classic ratio** starts off. Enter a width and height, then press Enter or Tab. Turn it on to calculate the game height from the width at the classic 765 × 503 ratio. The height box keeps your custom value. Uncheck the option to use that height again.

**Turn off the frame.** Turn off Reframe in RuneLite’s plugin list to restore the original game layout without resetting your other settings.

**Compact game.** Choose **Fixed-style** in Reframe and **Resizable - Classic Layout** in game. For the classic appearance, turn off **Transparent Chatbox** and **Transparent Side Panel**. Open a chat tab if you previously minimized chat. Disable Letterbox, Fixed Resizable Hybrid and other plugins that move the same widgets. Start with Stretched Mode off.

**Panel positions.** In Clear View and Fixed-style the minimap sits above the inventory and chat sits below the scene. In Clear View the scene ends beside Modern’s inventory, with the same edges in Classic. The minimap orbs and the top of chat hang slightly over it, and so does the edge of Classic’s inventory. In Modern, RuneLite’s Status Bars also hang over the edge of the scene. The bank and other game windows stay clear of chat and the inventory. **Stone backdrop** puts stone behind them in Clear View and Modern Fixed-style. It’s on by default for new profiles. RuneLite handles your saved positions and Alt-dragging within the game frame. **Alt + right-click** a moved widget to reset it. Green snap targets are shared between overlays and can appear outside the frame.

The Classic Fixed-style frame is 765 × 503 logical pixels, including a 512 × 334 scene above open, opaque chat. The inventory and minimap share a 249-pixel column. In Modern, which keeps its own minimap, inventory and tabs, the frame is 765 × 515, so the inventory fits under the minimap. There the scene is 558 × 347 and ends beside the inventory. If your window is shorter than that, the frame uses the height it has, down to 503. The minimap orbs hang slightly over the scene, and so do RuneLite’s Status Bars. Choose **Frame Settings → Game scale** to scale the entire frame. For a scale of your own from 100% to 400%, choose **Custom** and enter the percentage below. **Auto** picks the largest preset that leaves room for the margins. Your Native and Clear View dimensions stay as they are. In Fixed-style, Reframe temporarily uses RuneLite's native stretching facilities and restores the prior settings on release.

**Background.** Under **Position & Appearance**, choose **Black**, **Espresso**, **Walnut** or **Sand**. **Espresso** is the default. Choose **Black** for the original appearance. Changing the background keeps the frame in place.

**Horizontal offset** and **Vertical offset** move the frame. Positive values move right or down. Reset both offsets to **0** to center the layout.

- **Alt + left-drag** moves a movable RuneLite overlay into a margin. **Alt + right-click** resets it. To move an individual infobox, use **Shift + right-click → Detach** when offered, then move the detached group. Fixed drawings and game widgets have their own positioning rules.
- **Empty margins** always block ordinary presses and scrolling while the compact layout is active. Alt-drag, Shift + right-click and open context menus stay interactive.
- **Transparent Chatbox** is an in-game setting. In Classic Fixed-style with transparent messages visible, the world extends behind them and the camera recenters in the same 512 × 476 area used for minimized chat. The tabs stay in place. In Modern Fixed-style, transparent or minimized chat extends the scene to the bottom of the frame, behind the tabs. **Enable click-through in OSRS when using transparent chat.** Otherwise, messages can block clicks on the ground near your character. Reframe leaves this setting under your control. Opaque dialogues and input prompts temporarily restore the shorter view.
- **Minimizable chat** is a Classic Fixed-style option and starts off. Turn it on and click the active channel to fold your messages. With **Transparent Chatbox** on, you can always do this. The camera expands and recenters in a 512 × 476 area. The tabs, inventory, minimap and frame stay put. Click a channel to show messages again. The view stays tall with transparent chat and returns to 512 × 334 with opaque chat. Reopen chat manually if you disable this option while chat is already folded. An explicit previous choice to turn off Keep chat open carries forward.
- **Large bank** starts with extra rows in both Fixed-style layouts. Click any channel tab to bring back chat, switch channels normally, or click the active tab again to expand the bank. Search and quantity prompts temporarily take priority. Closing the bank clears the temporary fold. With **Minimizable chat** on, Reframe restores the open or minimized view you had before banking. Reframe leaves the game’s own chat preferences untouched.
- The scene mask trims standard world drawings at the camera. A third-party plugin that draws later may still show marks outside it. Source plugins control hit targets.

**Layout sources.** The layout draws on Fixed Resizable Hybrid at [`f5cff9f`](https://github.com/Lapask/fixed-resizable-hybrid/tree/f5cff9f1174d8d41a094a8d26d4c009eaee7af25) and Letterbox at [`e257c64`](https://github.com/randall-hash/letterbox/tree/e257c644ab63cd3759efa5b6893ba08942d1cb65).
