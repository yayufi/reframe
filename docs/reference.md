# Reframe settings reference

[User guide](usage.md) · [Back to Reframe](../README.md)

## Layout

**Switching layouts.** Classic and Modern share the same settings. **Native**, **Clear View** and **Full View** work in both. **Fixed-style** works in Classic, and acts as **Native** in Modern. New profiles start in **Native** with **Frame size** on **Custom**, at 956 × 629. Profiles from earlier versions start in **Fixed-style** at their saved scale. The game’s own **Fixed Mode** is left alone.

**Frame style.** Native keeps the usual layout. **Clear View** makes the 3D view smaller, so the minimap, inventory and chat cover less of it. **Full View** makes it smaller still, so nothing covers it. RuneLite’s Stretched Mode controls interface scaling in all three. **Fixed-style** looks like Fixed Mode in Resizable Classic and scales the whole frame.

**Frame size** sets the size of the whole game in every frame style, including the minimap, inventory and chat. Percentages are based on the classic 765 × 503, so 125% is 956 × 629. In a window that’s too small for it, the game keeps the classic shape. In Fixed-style, rounding can change the size by a pixel or two. The game fits the available space and returns to your saved size when there’s room. The smallest size is 765 × 503. Stretched Mode can increase the minimum size.

**Custom size** is used when **Frame size** is set to **Custom**. Enter a width and height, then press Enter or Tab. It starts at 956 × 629, the same as 125%. The lowest size is 765 × 503. Type any lower number, such as 1, to get the lowest. The box shows it the next time you open the settings. Fixed-style only uses the width and keeps the classic shape.

**Turn off the frame.** Turn off Reframe in RuneLite’s plugin list to restore the original game layout without resetting your other settings.

**Compact game.** Choose **Fixed-style** in Reframe and **Resizable - Classic Layout** in game. For the classic appearance, turn off **Transparent Chatbox** and **Transparent Side Panel**. Open a chat tab if you previously minimized chat. Disable Letterbox, Fixed Resizable Hybrid and other plugins that move the same widgets. Start with Stretched Mode off.

**Panel positions.** In Fixed-style the minimap sits above the inventory and chat sits below the scene. Clear View leaves the minimap, inventory and chat where the game puts them. Its 3D view ends at the minimap circle and a little above Modern’s rows of buttons, with the same edges in Classic. The inventory, the minimap orbs and the top of chat hang over it on purpose. Full View leaves room for all of them and a small gap, with the same margins in both layouts. Split private chat, poll notifications, broadcasts and update timers show just inside its bottom edge, or in the margin while chat is minimized. In Modern, RuneLite’s Status Bars fit beside the view at their default **Bar width**. Wider bars reach over it. The bank and other game windows stay clear of chat and the inventory. RuneLite handles your saved positions and Alt-dragging within the game frame. **Alt + right-click** a moved widget to reset it. Green snap targets are shared between overlays and can appear outside the frame.

The Fixed-style frame is 765 × 503 logical pixels, including a 512 × 334 scene above open, opaque chat. The inventory and minimap share a 249-pixel column. **Frame size** scales the entire frame. With **Custom**, the scale follows the width in **Custom size**, rounded to a whole percentage. In Fixed-style, Reframe temporarily uses RuneLite's native stretching facilities and restores the prior settings on release.

**Background.** Under **Position & Appearance**, choose **Black**, **Espresso**, **Walnut** or **Sand**. **Espresso** is the default. Choose **Black** for the original appearance. Changing the background keeps the frame in place.

**Horizontal offset** and **Vertical offset** move the frame. Positive values move right or down. Reset both offsets to **0** to center the layout.

- **Alt + left-drag** moves a movable RuneLite overlay into a margin. **Alt + right-click** resets it. To move an individual infobox, use **Shift + right-click → Detach** when offered, then move the detached group. Fixed drawings and game widgets have their own positioning rules.
- **Empty margins** always block ordinary presses and scrolling while the compact layout is active. Alt-drag, Shift + right-click and open context menus stay interactive.
- **Transparent Chatbox** is an in-game setting. In Fixed-style with transparent messages visible, the world extends behind them and the camera recenters in the same 512 × 476 area used for minimized chat. The tabs stay in place. **Enable click-through in OSRS when using transparent chat.** Otherwise, messages can block clicks on the ground near your character. Reframe leaves this setting under your control. Opaque dialogues and input prompts temporarily restore the shorter view.
- **Minimizable chat** is a Fixed-style option and starts off. Turn it on and click the active channel to fold your messages. With **Transparent Chatbox** on, you can always do this. The camera expands and recenters in a 512 × 476 area. The tabs, inventory, minimap and frame stay put. Click a channel to show messages again. The view stays tall with transparent chat and returns to 512 × 334 with opaque chat. Reopen chat manually if you disable this option while chat is already folded. An explicit previous choice to turn off Keep chat open carries forward.
- **Large bank** starts with extra rows in Fixed-style. Click any channel tab to bring back chat, switch channels normally, or click the active tab again to expand the bank. Search and quantity prompts temporarily take priority. Closing the bank clears the temporary fold. With **Minimizable chat** on, Reframe restores the open or minimized view you had before banking. Reframe leaves the game’s own chat preferences untouched.
- The scene mask trims standard world drawings at the camera. A third-party plugin that draws later may still show marks outside it. Source plugins control hit targets.

**Layout sources.** The layout draws on Fixed Resizable Hybrid at [`f5cff9f`](https://github.com/Lapask/fixed-resizable-hybrid/tree/f5cff9f1174d8d41a094a8d26d4c009eaee7af25) and Letterbox at [`e257c64`](https://github.com/randall-hash/letterbox/tree/e257c644ab63cd3759efa5b6893ba08942d1cb65).
