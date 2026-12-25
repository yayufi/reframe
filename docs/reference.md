# Reframe settings reference

[User guide](usage.md) · [Back to Reframe](../README.md)

## Layout

**Switching layouts.** Classic and Modern share the frame size, offsets and dock. New profiles start in **Native** at 100%. Profiles with a saved **Classic scale** start in **Fixed-style**. Saved **Auto** becomes 100%.

**Frame style.** Native keeps the usual layout. **Clear View** moves the minimap, inventory and chat outside the 3D view. RuneLite’s Stretched Mode controls interface scaling in both styles. **Fixed-style** scales the whole frame. Modern keeps its native controls.

**Map only.** Choose **Frame size → Off (map only)** to keep the original game layout and use the map on demand, even when **Enable Docked Map** is checked.

**Compact game.** Choose **Fixed-style** in Reframe and **Resizable - Classic Layout** in game. For the classic appearance, turn off **Transparent Chatbox** and **Transparent Side Panel**. Open a chat tab if you previously minimized chat. Disable Letterbox, Fixed Resizable Hybrid and other plugins that move the same widgets. Start with Stretched Mode off. If another map plugin takes over the minimap globe, choose one left-click handler.

**Panel positions.** In Clear View and Fixed-style the minimap sits above the inventory and chat sits below the scene. RuneLite handles your saved positions and Alt-dragging within the game frame. **Alt + right-click** a moved widget to reset it. Green snap targets are shared between overlays and can appear outside the frame. The optional world map panel has separate layout controls.

The Classic Fixed-style frame is 765 × 503 logical pixels, including a 512 × 334 scene above open, opaque chat. The inventory and minimap share a 249-pixel column. To enter a scale from 100% to 400%, choose **Custom** under **Frame size** and enter the percentage below. Choosing a preset keeps your custom value. All scales keep the same proportions, with up to a pixel of rounding. The game stays at or above 100%. In Fixed-style, Reframe temporarily uses RuneLite's native stretching facilities and restores the prior settings on release.

**Background.** Under **General Settings**, choose **Black**, **Espresso**, **Walnut** or **Sand**. **Espresso** is the default. Choose **Black** for the original appearance. The background fills the margins and the gap between the game and the docked map. Changing it keeps the game and map in place.

**Horizontal offset** and **Vertical offset** start from the game’s position after Reframe makes room for the dock. If the map has already pushed the game up, the first negative step moves it farther up when space allows. Positive values move right or down. Reset both offsets to **0** to return to the fitted position.

- **Alt + left-drag** moves a movable RuneLite overlay into a margin. **Alt + right-click** resets it. To move an individual infobox, use **Shift + right-click → Detach** when offered, then move the detached group. Fixed drawings and game widgets have their own positioning rules.
- **Empty margins** always block ordinary presses and scrolling while the compact layout is active. Alt-drag, Shift + right-click, open context menus and the map panel stay interactive.
- **Transparent Chatbox** is an in-game setting. In Classic Fixed-style with transparent messages visible, the world extends behind them and the camera recenters in the same 512 × 476 area used for minimized chat. The tabs stay in place. In Modern Fixed-style, transparent or minimized chat extends the scene behind the tabs. **Enable click-through in OSRS when using transparent chat.** Otherwise, messages can block clicks on the ground near your character. Reframe leaves this setting under your control. Opaque dialogues and input prompts temporarily restore the shorter view.
- **Minimizable chat** is a Classic Fixed-style option and starts off. Turn it on and click the active channel to fold your messages. The camera expands and recenters in a 512 × 476 area. The tabs, inventory, minimap and frame stay put. Click a channel to show messages again. The view stays tall with transparent chat and returns to 512 × 334 with opaque chat. Reopen chat manually if you disable this option while chat is already folded. An explicit previous choice to turn off Keep chat open carries forward.
- **Large bank** starts with extra rows in both Fixed-style layouts. Click any channel tab to bring back chat, switch channels normally, or click the active tab again to expand the bank. Search and quantity prompts temporarily take priority. Closing the bank clears the temporary fold. With **Minimizable chat** on, Reframe restores the open or minimized view you had before banking. Reframe leaves the game’s own chat preferences untouched.
- The scene mask trims standard world drawings at the camera. A third-party plugin that draws later may still show marks outside it. Source plugins control hit targets.

## Combat & XP bar and overlay panels

The **Combat & XP bar** starts off. Turn it on in **General Settings**. It opens with a transparent background and virtual levels enabled. A **~** marks estimated HP. Keep **Show boss health overlay** enabled in OSRS for exact boss HP. Reframe leaves special meters visible.

Click above the minimap to track recent skills, one skill or Total XP. Recent skills stay visible for 12 seconds by default. The **×** clears XP without clearing targets.

The left, right and bottom **Overlay Panels** are optional. Each works with the docked map on or off. Choose a **Panel background** color. In Clear View and Modern Fixed-style, turn off **Clear View Panel** to float the controls without a backdrop, border or shadow.

## World map

Under **Map Options**, turn on **Enable Reframe's Map**. For a dock, also turn on **Enable Docked Map** lower in the same section. Both start off on new profiles.

| Game layout | Frame size | Enable Docked Map | When you close the map |
| --- | --- | --- | --- |
| Resizable - Classic or Modern | Any active scale | On | The panel returns |
| Resizable - Classic or Modern | Any active scale | Off | The map hides |
| Resizable - Classic or Modern | Off (map only) | Ignored | The map hides |
| Fixed Mode | Any | Ignored | The map hides |

In **Fixed Mode** and **Fixed-style**, the regular map fits the 3D view above chat. In Fixed-style it grows when you minimize chat, even with transparent chat enabled.

**In Classic or Modern**, click **−** to minimize the dock. A bronze **+** stays in the same spot. Click it to restore the dock. The game stays in place. Opening the map with any shortcut also restores an enabled dock when there’s room.

**Set a shortcut for on-demand use.** Open **Map Options** in Reframe’s settings. Assign a key to **Map hotkey** or turn on **Use OSRS globe**. The hotkey starts unassigned. The globe shortcuts default to Reframe once the map is enabled. An explicit saved preference takes priority. Without a dock, you need at least one shortcut to open the map.

- **Map hotkey** opens your preferred view or closes either view. The shortcut settings stay visible when the map is off, but only work when you enable the map. Choose an unused combination. OSRS can use **Ctrl+M** for special maps. A modifier by itself does nothing, and Esc is reserved for closing. While typing in map search or an active input prompt, ordinary letters go to the text field.
- **Use OSRS globe** makes a left-click on the globe beside the minimap open Reframe’s map. The game's right-click menu keeps its entries. Choose **Floating World Map** or **Fullscreen World Map** to open that view directly. Other actions, including Ground Markers, pass through to their owners. Modified clicks and plugin callbacks pass through as well. Disable this option to leave both map entries to the game. Your previous setting carries over.
- **Open in fullscreen** opens the map over the whole game frame by default, including chat, inventory and the Clear View panel. The surrounding margins stay visible. This applies to the panel button, hotkey and OSRS globe shortcut.
- **Default zoom** applies to **Reset Zoom**, **Center Map** and leaving either large view. The range is 1 to 9 and the default is 6.

### Floating map

In **Clear View**, the regular map fills the 3D view and stays in place. In **Native**, it starts in the space OSRS reserves for it.

Click **Expand Map** on the dock to open the floating map. The same button becomes **Back to Dock**, or **Back** on a narrow portrait panel. Click **−** on the compass pad to close the floating map and hide the dock together.

![Pinned map with Expand Map](Expand-map.png)

![Compass pad with a red Back to Dock icon in the control column](Exit-map.png)

The controls stay in the margin, where the old map area becomes a compass pad. Drag anywhere on the pad to pan and scroll over it to zoom about the center. Click on the map itself to choose an entrance, marker or route destination. You can still pan and zoom directly on the map. The control panel stays in place during floating mode.

![A portrait dock with a compass pad and red Back to Dock arrows beside the expanded map](Floating-side.png)

**Without a dock**, the controls sit inside the map. The same applies when the dock cannot fit or overlaps the map. Your saved dock position stays unchanged.

**In Native without a dock**, drag the top grip to move the map or an edge to resize it. Reframe remembers that position and size separately from your dock.

Click the divider to fold the controls. In **Portrait mode**, both rows fold away. The arrows stay at the right end of the divider. If a route is active, **Clear route** stays on the left. Unfold it to see **Map Icons** again. Reframe remembers your choice when you reopen the map during the same session.

![Floating view with controls at the inventory divider](Floating-solo.png)

Click the gold **Fullscreen** icon at the bottom right of the floating map, directly below the red **X**. It fills the game frame and keeps the current location, zoom and route. Without a separate panel, the two icons sit in the control column on the same edge of the frame.

The **You** and **Route** arrows and pins such as Quest Helper and clues move clear of fixed corner controls. You can click a displaced pin to focus its location or Shift-click it to route to its original target. Ordinary map landmarks stay on their geographic tiles. Pan the map slightly to see a landmark behind a control.

![The Quest Helper pin, route and player remain accessible beside the fullscreen icon](Corner-markers.png)

**Exit Fullscreen** returns you to the regular map if you expanded it. You keep the location, zoom and route you were viewing. If you opened fullscreen directly, it closes the map and restores the dock when available.

**To close either view**, click the red **X**, press **Esc** or use the map hotkey. **Exit Fullscreen** and **Back to Dock** use red inward arrows. Closing clears search and restores tracking at your character’s current location, floor and configured zoom. Your route stays active. The dock returns if enabled and space permits. Click **−** to close the expanded map and hide the dock together.

### Position the docked map

Select **Resizable - Classic Layout** or **Resizable - Modern Layout** in game, choose an active **Frame size** and open **Map Options**. Turn on **Enable Docked Map** and choose a side with the two layout checkboxes.

| Portrait mode | Switch sides | Starting position |
| --- | --- | --- |
| Off | Off | Below the game (default) |
| Off | On | Above the game |
| On | Off | Left of the game |
| On | On | Right of the game |

| Setting | Effect |
| --- | --- |
| Dock padding | Gap between the game and the docked map, from 0 to 256 px. The default is 0 px. A previously saved value takes priority. Try 48 px at 110% game scale for a row of infoboxes. |
| Fill padding | Turn the gap into a panel for overlays. |
| Fill panel corners | Extend the horizontal map across the side panels’ width in place of the compass design. Both fill options leave Resizable maps unchanged. |
| Dock size | **Compact** (default) follows the game width or height. **Fill to edge** extends the dock to the edge of the game canvas. **Resizable** lets you position and size the map yourself. |
| Lock position and size | Keeps the Resizable window in place and prevents edge and corner resizing. Panning, zooming and the controls still work. Starts off. |

RuneLite and Dink screenshots automatically include the visible docked map. Minimizing or expanding it leaves the map, compass pad and **+** button out of the capture. Screenshots still cover the entire canvas.

**Move and resize.** Choose **Dock size → Resizable** and leave **Lock position and size** off. The map starts at the Compact position for the selected side and padding.

- Drag the **dotted grip on the top border** to move the map within the RuneLite game canvas.
- Drag an edge to change one dimension or a corner to change both. To resize from the top, grab the border on either side of the dotted grip. The minimum size is 320 × 200 in horizontal view and 320 × 270 in **Portrait mode**.
- Drag the terrain to pan. Keep the window clear of game controls you need to click. Check **Lock position and size** to hide the grip and prevent accidental moves. You can still pan.

**Save two layouts.** Arrange the wide map, then turn on **Portrait mode** and arrange the tall map. Reframe saves each layout separately. After you move or resize a layout, its saved position takes priority over padding and the starting side. **Switch sides** may still shift the game to reserve the other margin. Shrinking the client temporarily shifts or shrinks the map to fit. Restoring the client or leaving fullscreen brings back the saved layout.

**Leave room for overlays.** In Compact and Fill to edge, hold Alt and drag an infobox group into the gap. Increase padding if needed. On a small canvas, the panel shrinks first, then the gap narrows. If a panel cannot fit at the chosen edge, the map may temporarily use another edge or hide until there is room.

RuneLite panels, infoboxes, menus and tooltips can appear above the dock. On desktops that lack support for shaped windows the dock may still intercept mouse input. The game and dock have matching three-pixel trim and a soft shadow. At zero padding an aligned dock shares the game's outline.

## Finding your way

**Center Map** appears near the top of the map whenever tracking pauses, even after a short drag that leaves your character in view. It stays available with the panel open or folded until tracking resumes. The button stays in a fixed position over pins and arrows. Pan to uncover a marker. If space is tight, the button shrinks to a gold crosshair. Click it or the yellow **You** arrow to clear the search and return to your character on the current floor at your preferred zoom. Your route stays active.

**Drag to pan** with the left, middle or right button. A middle-button click on its own has no action. Scroll the wheel or press **+** and **−** to zoom around the center of the map. Double-clicking the terrain leaves the zoom unchanged. When your zoom differs from your default, the **Zoom** label becomes a **Reset Zoom** button with a gold arrow. Click anywhere on the button to restore your preferred zoom without changing your location, floor or tracking mode.

**Floor controls** show the level you’re viewing. Use **↓** and **↑** to change it. When the viewed floor differs from your character’s, a gold return arrow appears on the left. Click the arrow or the floor label to return to your floor and keep the same map position and zoom. Tracking stays paused until you use **Center Map**.

**Search.** Click anywhere in **Search places**, including the magnifying glass, to type. Suggestions appear above or below the field, with up to eight visible at once. Scroll or use the arrow keys for more matches. The arrow next to the field opens **Quick Search**. Choose a map or jump straight to a location on an official OSRS map. For example, **Tombs of Amascut** takes you to the lobby and **Chambers of Xeric** takes you to the entrance. Use **Center Map** to follow your character again.

**Map Icons** opens the key. In **Portrait mode**, look for the four squares beside **Expand Map**. The **Icons** label appears when there’s room. Turn off unwanted icon groups using their checkboxes. Select a group name to change individual icons. Use **Back to Map** (**Back** on narrow panels) to restore the controls. The divider folds the controls away.

![Center Map above the terrain with the controls folded](Horizontal-folded.png)

<table>
  <tr>
    <td width="50%"><img src="Vertical.png" width="352" alt="Portrait dock with the four-square Map Icons button and Expand Map below an active route"></td>
    <td width="50%"><img src="Vertical-folded.png" width="352" alt="Same route with both rows folded away. Clear route stays on the left and the expand symbol stays on the right."></td>
  </tr>
</table>

## Places without a standard chart

- **Welcome home.** A cottage marks a player-owned house. Reframe can show the portal if it saw the approach. A direct teleport or a visit to another player's house can leave the entrance unknown.
- **Native maps.** In the Gauntlet, Corrupted Gauntlet and the Castle Drakan and Sangvesti quest stages with special globe actions, use the globe beside the minimap. OSRS handles **Ctrl+M** if you have it enabled, even if you normally bind it to Reframe. Other Reframe hotkeys still open Reframe. Leaving restores ordinary globe behavior automatically. These transitions never change the saved bindings.
- **Uncharted rooms.** A rolled parchment identifies locations such as raid rooms with no local chart. Mapped areas in the same complex still use their regular map.

On an illustration, a wide button with a green crosshair and sky blue text fills the space used by both the zoom and floor rows. **View Entrance** goes to a known parent map. If there is no verified entrance, **View Gielinor** opens the surface overview. Right-clicking the artwork also works. **Expand Map** opens Gielinor near a known surface location or shows the overview. A place you have already selected or panned to stays in view when you expand. Search works throughout. **Center Map** brings you back to the current location without clearing a route.

## Finding a dungeon entrance

Left-click a linked dungeon icon or choose a dungeon from search. Right-click the map terrain to move one map closer to the surface. The icon you came through is ringed and named in both directions, as if you were hovering over it. It stays while you pan or zoom. Hover over it and move away, choose something else or return to your character to clear it. **Map Icons** filters still apply. The result depends on the area in the center of the map, even if your character is far away. Right-drag pans without going up.

1. Search for **Asgarnia Ice Cave** and select it. Right-click once to see the surface entrance near Mudskipper Point.
2. Try **Mor Ul Rek**. One right-click takes you to Karamja Dungeon. Another takes you to the volcano entrance.
3. Use the map hotkey or **Esc** to return to your character. You can also click **Center Map** on the map itself.

A map can contain several disconnected rooms. Pan to the room of interest first. Reframe uses the map center, floor and known connections to choose a way out. It does not check whether your character can use that entrance. If no verified path to the surface exists, the map shows a world overview with **No mapped entrance**. Reframe has no right-click menu on the map. Right-clicking the surface does nothing. The globe has its own menu as described above.

## Offscreen markers and routes

| Gesture | Action |
| --- | --- |
| Left-click a Quest Helper, clue or other location pin | Focus the place the pin points to. |
| Left-click the red Route arrow, flag at the edge or its label | Center on the selected destination without changing the route. |
| Left-click the yellow You arrow or its label | Return to your character and resume tracking. |
| Shift + left-click a destination when no Reframe route is active | Request a route to a map tile or to the original location of a marker. |
| Shift + left-click again anywhere on the map terrain | Clear the active Reframe route. |
| Click **Clear route** | Cancel the same route using only the mouse. |

For optional routing, install and enable [Shortest Path](https://github.com/Skretzo/shortest-path) in the same RuneLite client. **Map Options** shows the Shift + left-click shortcut under **Default zoom**. Reframe never moves your character. Without Shortest Path, you can still use the markers to navigate the map. To change your destination, clear the first route and then Shift-click the new location.

![Yellow You and red Route arrows beside offscreen guide markers](Edge-arrows.png)

The **Route** arrow points toward a destination outside the visible area. If the destination is on another map or floor, a red flag appears at the edge instead. Click it to switch to the destination. Click **Center Map** to return to your character.

![Active route and Shift-click reminder](Route.png)

Reframe displays location pins that plugins expose to RuneLite for the current chart. When a plugin enables edge snapping, Reframe keeps its marker inside the map and separates overlapping edge pins when space allows. A plugin can supply a separate destination for a marker. Reframe uses it for both focusing and routing. Shift-clicking a linked dungeon entrance targets its tile without entering the map.

The route preview comes from Shortest Path. Gold shows walking, purple marks transport endpoints and the red flag marks your chosen destination. The path can finish on a nearby reachable tile. It shortens as you follow it and refreshes after detours. If you change travel settings, clear the preview and request a new one. Use Shortest Path for drawing in the game and minimap. Clearing a route checks that the destination still matches. If another plugin has temporary Shortest Path settings, only the Reframe preview clears. Two routes to the same destination with no overrides can be indistinguishable.

## Coverage

- The integrated renderer uses the World Map Plus picture set and overview images. Nearby images are cached in memory. The pictures are a snapshot. New areas or seasonal changes can look different until a new build updates the pictures. Reframe still needs the client's map definitions, key, labels and sprites.
- Reframe uses the game's official world map coverage for display, search and navigation. The available maps depend on the game’s map definitions. Additional area records can supply location names for the illustrations. Some places lack links or have incomplete quest and skill requirements. Only linked icons take you inside. An unlinked icon may simply show a name or highlight its location.
- Search covers places and landmarks. Item and monster search, the older map plugin’s party sharing, custom house and boat views and its route planner are inactive. Some shared source files and historical credits remain.
- Pins need a visible image and a location from the other plugin. Hidden quest steps, overlays drawn directly on the game scene and uncharted instances can lack a usable map point. Reframe cannot reconstruct an undisclosed location.
- No game account was used in the build checks. Windows behavior, live cache loading, plugin interactions and performance still need in-game verification.

## Example areas

![Varrock](Varrock.png)

![Asgarnia Ice Cave](Ice.png)

![World overview](Overview.png)
