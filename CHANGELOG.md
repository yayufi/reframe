# Reframe patch notes

[Back to Reframe](README.md) · [User guide](docs/usage.md)

## 1.0

- Added **Full View** to the **Frame style** drop-down. The minimap, inventory and chat fit completely in the margins, in both Resizable layouts.
- **Clear View** now shows more of the game. The inventory and chat cover more of it than before. For no overlap, choose **Full View**.

## 0.9.2

- Added **Frame size** drop-down: 100% to 250%, or **Custom**. It resizes every frame style, and the percentages keep the classic shape.
- **Game size** is now called **Custom size**, used when you choose **Custom**. In Clear View, it now includes the minimap, inventory and chat. Fixed-style only uses the width. New players start at 956 × 629.
- Reorganized the settings menu, with a **Fixed-style** section and shorter hover text.
- Removed **Game scale**, **Custom scale** and **Keep classic ratio**. Your current size carries over. If Fixed-style was on **Auto**, it switches to **Custom** and may change size once.
- Fixed split private chat, poll notifications, broadcasts and update timers appearing too high in Fixed-style. They now appear directly above the chat box.
- Fixed Clear View being limited to a larger minimum size than Native. Both now go down to 765 × 503.

## 0.9.1

- Permanently removed the world map feature, which was retired in 0.7.0. This deletes its remaining code.
- Nothing else changes, and saved settings carry over.

## 0.9.0

- New frame style: **Clear View**. It makes the 3D view smaller, so the minimap, inventory and chat sit beside it instead of covering it. It works in Resizable Modern and Resizable Classic.
- **Game size** sets the size of the 3D view in Clear View.

## 0.8.0

- Reframe now works in **Resizable Modern** as well as Resizable Classic.
- Choose a **Frame style**. **Native** keeps the usual layout in Modern or Classic, and **Fixed-style** looks like Fixed Mode in Resizable Classic.
- Set the width and height of your game with **Game size** in Native.
- Transparent chat in Fixed-style can now always be minimized. Click the active tab.
- Settings are grouped into **Frame Settings** and **Position & Appearance**. Game size defaults to 1024 × 673.
- **Classic scale** is now called **Game scale**, and **Custom** is now **Custom scale**. Your scale, offsets, background, bank and chat settings carry over, and Classic looks the same as before.
- If you switch to Modern, Reframe now uses Native there. Your Fixed-style settings return when you switch back. **Game scale** no longer has an **Off** option. If you used it, you start in **Native**.
- **Game scale** choices now end at 250%. **Auto** can still go up to 400% on large monitors. If you used 300% or 400%, your game stays the same size under **Custom**.
- Tile markers and resource icons no longer spill over the edges of the game.

## 0.7.0

- Fixed an issue where clicks on visible bank items could reach the game world during an interface refresh.
- Reframe keeps working after a game update as long as the game's interface still matches.
- Turned off Reframe's world map and its dock. Click the globe beside the minimap to open the OSRS world map. The unused map code will be removed in a later update.
- Your saved scale, offsets, background, bank and chat settings carry over. If the dock had moved your game frame, it returns to its centered position.
- **Classic scale → Off** restores the game's usual layout.
- New icon and description.

## 0.6.36

- Fixed a bug that could prevent Reframe’s settings cog from opening when a saved dropdown value was missing or invalid. Reframe checks each dropdown against its supported values and keeps valid selections.
- Fixed a layout bug that restricted the standard boss health overlay to the top-left corner. You can now Alt-drag the bar to the edges of the game view.
- Restored missing **Quick Search** shortcuts to official maps, lobbies and dungeon entrances. Both Gauntlet entries open the lobby.
- Minimize the dock to leave a bronze **+** in the same spot. The game and dock now have matching trim and a soft shadow. At zero padding they share one outline.

## 0.6.35

### Game frame and overlays

- Choose **Black**, **Espresso**, **Walnut** or **Sand** under **General Settings → Background**. Espresso is the default. Choose Black for the original look.
- A thin border frames the game and joins the docked map at **0 px** panel padding. New profiles start at 0 px. Reframe keeps your saved padding.
- RuneLite overlays and tooltips now appear above the docked map. A one-time tip per profile explains how to keep overlays aligned when resizing.
- Reframe restores missing or invalid dropdown values so you can open settings without resetting your profile.

### Map controls and search

- **Center Map** appears in a fixed spot as soon as you stop following your character, even after a short drag.
- **Zoom** becomes **Reset Zoom** when you change the zoom. Click it to restore your preferred zoom without losing your place. On a different floor, click the floor number or the gold arrow to return to your floor.
- Search suggestions open above or below the field so you can see what you type. Up to eight suggestions are visible at once. Scroll for more.
- Folded controls reopen at full width. The divider keeps its height in portrait mode.

### Dungeons, raids and houses

- Browsing and search now use only maps available on the OSRS world map. The **Full Map** entry and extra maps are no longer listed. Areas without a local map show an illustration, including a cottage in player-owned houses and a rolled parchment in raid rooms.
- Choose **View Entrance** or **View Gielinor** to explore from an illustration. You can also right-click the artwork, search for a place or expand the map.
- In both Gauntlets and supported quest areas, the minimap globe and **Ctrl+M** (if enabled in OSRS) open the game’s special map. A separate Reframe hotkey still opens Reframe.
- The Tombs of Amascut pyramid now opens the correct lobby. Map tiles, markers and entrances also line up in Stalker Den, Charred Dungeon, Sunbleak Cave, Minotaurs’ Rest, Isle of Souls Dungeon and the Crumbling Tower basement.
- When you use **View Entrance** or right-click to go back, the entrance icon turns gold if it’s visible. Hover over it for the name.

## [0.6.33](https://github.com/yayufi/reframe/tree/015f7e5a6c6718b09b9056d7e8b97eed6624c102) · Plugin Hub submission

### World map

- Minimize the dock with **−** and restore it with **+**. The game frame stays put.
- Opening the map with your hotkey or the OSRS globe brings the dock back automatically.
- In **Portrait mode**, both rows fold away. The expand arrows stay on the divider, along with **Clear route** when a route is active.
- Gold arrows expand the map. Red arrows mark **Back to Dock** and **Exit Fullscreen**.
- Use the map in **Fixed Mode** or **Resizable - Modern Layout** without changing your Classic settings. Modern remembers the floating map’s size and position.

### Classic layout and banking

- Horizontal and vertical offsets start from the game frame’s position after the map docks.
- With **Large bank** enabled, click a chat tab to talk while banking. Click the active tab again to see more bank rows.
- With **Minimizable chat** enabled, closing the bank restores your previous chat state.

### Settings

- Reframe’s settings are now grouped under **General Settings**, **Map Options** and **Docked Map**.
