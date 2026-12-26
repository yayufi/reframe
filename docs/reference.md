# Reframe settings reference

[User guide](usage.md) · [Back to Reframe](../README.md)

## Layout

**Switching layouts.** Reframe applies its game frame only in **Resizable - Classic Layout**. **Fixed Mode** and **Resizable - Modern Layout** keep the game's own layout. Switch back to Classic to use your saved scale again.

**Turn off the frame.** Choose **Classic scale → Off** to restore the original game layout without resetting your other settings.

**Compact game.** Select **Resizable - Classic Layout** in game. For the classic appearance, turn off **Transparent Chatbox** and **Transparent Side Panel**. The in-game instructions stay visible above **General Settings**, even when you collapse that section. Open a chat tab if you previously minimized chat. Disable Letterbox, Fixed Resizable Hybrid and other plugins that move the same widgets. Start with Stretched Mode off.

**Panel positions.** By default the minimap sits above the inventory and chat sits below the scene. RuneLite handles your saved positions and Alt-dragging within the game frame. **Alt + right-click** a moved widget to reset it. Green snap targets are shared between overlays and can appear outside the frame.

The frame is 765 × 503 logical pixels, including a 512 × 334 scene above open, opaque chat. The inventory and minimap share a 249-pixel column. To enter a scale from 100% to 400%, choose **Custom** under **Classic scale** and enter the percentage below. Choosing a preset keeps your custom value. All scales keep the same proportions, with up to a pixel of rounding. **Auto** chooses the largest preset that fits with room for the margins. The game stays at or above 100%. The plugin temporarily uses RuneLite's native stretching facilities and restores the prior settings on release.

**Background.** Under **General Settings**, choose **Black**, **Espresso**, **Walnut** or **Sand**. **Espresso** is the default. Choose **Black** for the original appearance. Changing the background keeps the game in place.

**Horizontal offset** and **Vertical offset** move the game frame. Positive values move right or down. Reset both offsets to **0** to center the game.

- **Alt + left-drag** moves a movable RuneLite overlay into a margin. **Alt + right-click** resets it. To move an individual infobox, use **Shift + right-click → Detach** when offered, then move the detached group. Fixed drawings and game widgets have their own positioning rules.
- **Empty margins** always block ordinary presses and scrolling while the compact layout is active. Alt-drag, Shift + right-click and open context menus stay interactive.
- **Transparent Chatbox** is an in-game setting. With transparent messages visible, the world extends behind them and the camera recenters in the same 512 × 476 area used for minimized chat. The tabs stay in place. **Enable click-through in OSRS when using transparent chat.** Otherwise, messages can block clicks on the ground near your character. Reframe leaves this setting under your control. Opaque dialogues and input prompts temporarily restore the shorter view.
- **Minimizable chat** starts off. Turn it on and click the active channel to fold your messages. The camera expands and recenters in a 512 × 476 area. The tabs, inventory, minimap and frame stay put. Click a channel to show messages again. The view stays tall with transparent chat and returns to 512 × 334 with opaque chat. Reopen chat manually if you disable this option while chat is already folded. An explicit previous choice to turn off Keep chat open carries forward.
- **Large bank** starts with extra rows. Click any channel tab to bring back chat, switch channels normally, or click the active tab again to expand the bank. Search and quantity prompts temporarily take priority. Closing the bank clears the temporary fold. With **Minimizable chat** on, Reframe restores the open or minimized view you had before banking. Reframe leaves the game’s own chat preferences untouched.
- The scene mask trims standard world drawings at the camera. A third-party plugin that draws later may still show marks outside it. Source plugins control hit targets.
