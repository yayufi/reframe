# Reframe patch notes

[Back to Reframe](README.md) · [User guide](docs/usage.md)

## 1.0.1

- Improved performance with side panels and Clear View. Reframe now saves the frame artwork instead of redrawing it every frame.
- The map checks unfinished quests a few at a time and no longer rechecks finished ones.
- Reframe now stays on after most game updates. If an update changes the interface it depends on, the layout pauses and a chat message tells you.
- The map now rings and names the entrance you just used, as if you were hovering over it. It works both when you go into a dungeon and when you right-click to go back.
- **Docked Map** settings are now under their own heading in **Map Options**, so everything for the map is in one place. **Panel padding** and **Panel size** are now **Dock padding** and **Dock size**, and **Full-frame map** is now **Open in fullscreen**. Your saved settings carry over.
- The **Combat & XP bar** is now off by default for new profiles. Existing profiles keep their current setting.
- Reframe has a new icon and a shorter Plugin Hub description.

## 1.0.0

- Fixed an issue that let tile highlights and resource icons appear outside the game frame.
- Choose **Native**, **Clear View** or **Fixed-style** in either Resizable layout. Clear View moves the minimap, inventory and chat outside the 3D view. Fixed-style scales the whole frame.
- New profiles start in Native at 100%. Profiles with a saved Classic scale start in Fixed-style.
- **Frame size** replaces **Classic scale**. Saved **Auto** selections switch to **100%**. Your custom percentage stays saved.
- See boss and target HP above the game. Track your three most recent skills, one skill or Total XP.
- Add overlay panels to the left, right or bottom with or without the map. Choose a panel color or turn off **Clear View Panel** to let the controls float.
- **Large bank** now works in Modern Fixed-style too.
- The regular map fits the 3D view in Clear View, Fixed-style and Fixed Mode. **Full-frame map** fills the game frame and leaves the margins visible.
- Zoom in and out around the center of the map. Shortest Path routes now update as you move and take detours.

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
