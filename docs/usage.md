# Using Reframe

[Back to the project](../README.md)

## Layout

**Map only.** Choose **Classic scale → Off (map only)**. This leaves the game layout unchanged and skips the panel even when **Show map panel** is checked. Turn on **Enable Reframe's Map** and assign **Toggle map hotkey** or enable **Replace globe shortcuts** under **Map Options**.

**Compact game.** Select **Resizable - Classic Layout** in game. For the classic appearance, turn off **Transparent Chatbox** and **Transparent Side Panel**. The [setup note](Setup.png) appears above **Classic scale** in the settings panel. If you moved your chatbox, inventory or minimap, hold **Alt** and **right-click** each one to restore its default position. Open a chat tab if you previously minimized chat. Disable Letterbox, Fixed Resizable Hybrid and other plugins that move the same widgets. Start with Stretched Mode off. If another map plugin takes over the minimap globe, choose one left-click handler.

The frame is 765 × 503 logical pixels, including a 512 × 334 scene above open, opaque chat. The inventory and minimap share a 249-pixel column. Each preset and the Custom scale use the same proportions, with up to a pixel of rounding. **Auto (fit window)** chooses a preset that also leaves space for the map panel when enabled. Where space permits, it budgets about 30% of the canvas height for a top or bottom map, or 25% of its width for a side map, up to the compact map size. The game stays at or above 100%. Positive offsets move the game right and down. The plugin temporarily uses RuneLite's native stretching facilities and restores the prior settings on release.

For a compact bottom panel, leave **Vertical layout** and **Invert default side** off. To try a wider view, set the **Classic scale** preset to **Custom %**, use **129%** with offsets **0** and **−134**, then choose **83 px** padding and **Fill to edge**. On a 1,647 × 1,008 game canvas this gives a 987 × 649 game frame and a 987 × 269 panel. The available canvas excludes the RuneLite sidebar and window borders.

- **Alt + left-drag** moves a movable RuneLite overlay into a black margin. **Alt + right-click** resets it. To move an individual infobox, use **Shift + right-click → Detach** when offered, then move the detached group. Fixed drawings and game widgets have their own positioning rules.
- **Empty margins** always block ordinary presses and scrolling while the compact layout is active. Alt-drag, Shift + right-click, open context menus and the map panel stay interactive.
- **Transparent Chatbox** is an in-game setting. With transparent messages visible, the world extends behind them and the camera recenters in the same 512 × 476 area used for minimized chat. The tabs stay in place. **Enable click-through in OSRS when using transparent chat.** Otherwise, messages can block clicks on the ground near your character. Reframe leaves this setting under your control. Opaque dialogues and input prompts temporarily restore the shorter view.
- **Allow chat minimization** starts off. Turn it on and click the active channel to fold your messages. The camera expands and recenters in a 512 × 476 area. The tabs, inventory, minimap and frame stay put. Click a channel to show messages again. The view stays tall with transparent chat and returns to 512 × 334 with opaque chat. Reopen chat manually if you disable this option while chat is already folded. An explicit previous choice to turn off Keep chat open carries forward.
- **Large bank** can fold chat automatically even when manual minimization is off. It respects chat you hid yourself. Recognized input prompts temporarily use the chat space. Disable Large bank if an interface behaves unexpectedly. Reframe does not move bank items.
- The scene mask trims standard world drawings at the camera. A third-party plugin that draws later may still show marks outside it. Source plugins control hit targets.

## World map

Turn on **Enable Reframe's Map**. It is off for fresh profiles. Reframe carries an enabled earlier map forward if the profile had already opted in. The local switch is separate from any old network permission. **Show map panel** is on by default.

| How you want to play | Classic scale | Show map panel | When you close the map |
| --- | --- | --- | --- |
| Keep a map beside the game | Any active scale | On | The panel returns |
| Use the compact game with a map on demand | Any active scale | Off | The map hides |
| Keep your existing game layout | Off (map only) | Ignored | The map hides |

**Set a shortcut for on-demand use.** Open **Map Options** in Reframe’s settings. Assign a key to **Toggle map hotkey** or turn on **Replace globe shortcuts**. The hotkey starts unassigned. The globe shortcuts default to Reframe once the map is enabled. An explicit saved preference takes priority. When the panel is hidden, you need at least one of them to open the map.

- **Toggle map hotkey** opens your preferred view or closes either view. The shortcut settings stay visible when the map is off, but only work when you enable the map. Choose an unused combination, such as **Ctrl+M** if it is available. A modifier by itself does nothing, and Esc is reserved for closing. While typing in map search or an active input prompt, ordinary letters go to the text field.
- **Replace globe shortcuts** makes a left-click on the globe beside the minimap open Reframe’s map. The game's right-click menu keeps its entries. Choose **Floating World Map** or **Fullscreen World Map** to open that view directly. Other actions, including Ground Markers, pass through to their owners. Modified clicks and plugin callbacks pass through as well. Disable this option to leave both map entries to the game. Your previous setting carries over.
- **Open full screen by default** starts off. Turn it on to expand the map across the entire RuneLite window, including the black margins. The RuneLite sidebar stays visible. This applies to the panel button, hotkey and OSRS globe shortcut. The button reads **Full Screen** when enabled. The two explicit globe menu choices still open their named views.
- **Default zoom** applies to **Center Map** and to leaving either large view. The range is 1 to 9 and the default is 6.

### Floating map

The floating view covers the whole classic game frame, including chat and inventory. The surrounding margins remain available for overlays. With Classic scale off, the game already occupies the whole game canvas, so there are no additional margins.

**With a panel**, click **Expand Map** to move the map over the game. The same button changes to **Exit Map** without moving. Click it a second time to return to the game. If you fold the controls, the button keeps its position and the gold corners switch direction. The hotkey and globe can temporarily unfold the controls.

![Pinned map with Expand Map](Expand-map.png)

![Compass pad with the Exit Map action in the control column](Exit-map.png)

The controls stay in the margin, where the old map area becomes a compass pad. Drag anywhere on the pad to pan and scroll over it to zoom about the center. The pad has no buttons. Click on the map itself to choose an entrance, marker or route destination. You can still pan and zoom directly on the map. The control panel stays in place during floating mode.

![Side-mounted compass pad controlling a single map](Floating-side.png)

**Without a panel**, the controls occupy the classic inventory column. You can fold them away. Reframe also uses this layout when the panel cannot fit or a manually placed panel overlaps the game. Your saved panel bounds stay unchanged.

![Floating view with controls at the inventory divider](Floating-solo.png)

**To use the whole canvas**, click the gold **Full Screen** icon at the bottom right of the floating map, directly below the red **X**. This keeps the current location, zoom and route. Without a separate panel, the two icons sit in the control column on the same edge of the frame.

The **You** and **Route** arrows and pins such as Quest Helper and clues move away from both buttons as they reach the edge. You can click a displaced pin to focus its location or Shift-click it to route to its original target. Ordinary map landmarks stay on their geographic tiles. Pan the map slightly to see a landmark behind a control.

![The Quest Helper pin, route and player remain accessible beside the full-screen icon](Corner-markers.png)

**To close**, press **Esc** or use the assigned hotkey. In floating mode you can also click the top-right **X** or **Exit Map** in the original panel button position when a separate panel is visible. In full screen click **Exit Full Screen** to return directly to the game. Closing either view clears search and restores tracking at your character’s current location, floor and configured zoom. It keeps the route active. The panel returns if enabled and space permits. A second Escape is available to the game.

### Position the map panel

In Reframe’s settings, turn on **Map Options → Show map panel** and select an active classic scale. Open **Map Panel Layout** when you want to adjust the layout. **Choose a side** with two checkboxes. The first sets the control layout. The second flips the starting side.

| Vertical layout | Invert default side | Starting position |
| --- | --- | --- |
| Off | Off | Below the game (default) |
| Off | On | Above the game |
| On | Off | Left of the game |
| On | On | Right of the game |

| Setting | Effect |
| --- | --- |
| Panel padding | Gap between the game and the docked map, from 0 to 256 px. The default is 18 px. A previously saved value takes priority. Try 48 px at 110% game scale for a row of infoboxes. |
| Panel size | **Compact** (default) follows the game width or height. **Fill to edge** extends the panel to the edge of the game canvas. **Resizable** lets you position and size the map yourself. |
| Lock position and size | Keeps the Resizable window in place and prevents edge and corner resizing. Panning, zooming and the controls still work. Starts off. |
| Include in screenshots | On by default. Includes the pinned panel in RuneLite screenshots and captures from plugins such as Dink. Turn it off to reduce rendering work. |

**Screenshots.** Reframe draws a copy of the visible pinned panel on the game canvas. The screenshot keeps the full canvas, including the margins. When you expand the map, the floating view, compass pad and full-screen map stay out of the capture. Closing the expanded view restores the pinned panel in screenshots.

**Move and resize.** Choose **Panel size → Resizable** and leave **Lock position and size** off. The map starts at the Compact position for the selected side and padding.

- Drag the **dotted grip on the top border** to move the map within the RuneLite game canvas.
- Drag an edge to change one dimension or a corner to change both. To resize from the top, grab the border on either side of the dotted grip. The minimum size is 320 × 200 in horizontal view and 320 × 270 in vertical view.
- Drag the terrain to pan. Keep the window clear of game controls you need to click. Check **Lock position and size** to hide the grip and prevent accidental moves. You can still pan.

**Save two layouts.** Set up the horizontal map, check **Vertical layout** and arrange the vertical layout separately. Switch back to recall the first one. After you move or resize a layout, its saved position takes priority over padding and the starting side. Inverting the side may still shift the game to reserve the other margin. Shrinking the client temporarily shifts or shrinks the map to fit. Restoring the client or leaving full screen brings back the saved layout.

**Leave room for overlays.** In Compact and Fill to edge, hold Alt and drag an infobox group into the gap. Increase padding if needed. On a small canvas, the panel shrinks first, then the gap narrows. If a panel cannot fit at the chosen edge, the map may temporarily use another edge or hide until there is room.

## Finding your way

**Center Map** appears near the top of the map when you pan away from your character. With the controls folded, it stays available until tracking resumes. The button moves clear of pointers and quest pins, and shrinks to a gold crosshair if space is tight. Click it or the yellow **You** arrow to clear the search and return to your character on the current floor at your preferred zoom. Your route stays active.

**Drag to pan** with the left, middle or right button. A middle-button click on its own has no action. Scroll the wheel or press **+** and **−** to zoom. Double-clicking the terrain leaves the zoom unchanged. The floor arrows browse levels. Click **My floor** to restore the player's floor. Click anywhere in **Search places**, including the magnifying glass, to type. The arrow opens the alphabetical list. Choosing a result goes directly to that location. Try Lumbridge, Varrock or Asgarnia Ice Cave.

**Map Icons** opens the key. Vertical panels shorten the label to **Icons** to make room for the gold symbol on **Expand Map**. Turn off unwanted icon groups using their checkboxes. Select a group name to change individual icons. Use **Back to Map** (**Back** on narrow panels) to restore the controls. The divider folds the controls away.

![Center Map above the terrain with the controls folded](Horizontal-folded.png)

![Vertical layout with Icons and Expand Map](Vertical.png)

## Finding a dungeon entrance

Left-click a linked dungeon icon or choose a dungeon from search. Right-click the map terrain to move one map closer to the surface. A gold ring marks the entrance on that map. The result depends on the area in the center of the map, even if your character is far away. Right-drag pans without going up.

1. Search for **Asgarnia Ice Cave** and select it. Right-click once to see the surface entrance near Mudskipper Point.
2. Try **Mor Ul Rek**. One right-click takes you to Karamja Dungeon. Another takes you to the volcano entrance.
3. Use **Exit Full Screen**, the map hotkey or **Esc** to return to your character. In a pinned panel you can also press **Center Map**.

![Entrance on the surface after leaving Asgarnia Ice Cave](IceSurface.png)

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

For optional routing, install and enable [Shortest Path](https://github.com/Skretzo/shortest-path) in the same RuneLite client. The [Map Options panel](Map-options.png) shows the Shift + left-click shortcut under **Default zoom**. Reframe never moves your character. Without Shortest Path, you can still use the markers to navigate the map. To change your destination, clear the first route and then Shift-click the new location.

![Yellow You and red Route arrows beside offscreen guide markers](Edge-arrows.png)

The **Route** arrow points toward a destination outside the visible area. If the destination is on another map or floor, a red flag appears at the edge instead. Click it to switch to the destination. Click **Center Map** to return to your character.

![Active route and Shift-click reminder](Route.png)

Reframe displays location pins that plugins expose to RuneLite for the current chart. When a plugin enables edge snapping, Reframe keeps its marker inside the map and separates overlapping edge pins when space allows. A plugin can supply a separate destination for a marker. Reframe uses it for both focusing and routing. Shift-clicking a linked dungeon entrance targets its tile without entering the map.

The route preview comes from Shortest Path. Gold shows walking, purple marks transport endpoints and the red flag marks your chosen destination. The path can finish on a nearby reachable tile. It shortens as you follow it. After a detour or a change to travel settings, clear the preview and request a new one. Use Shortest Path for drawing in the game and minimap. The clear action verifies that the target still matches. Another route to the exact same destination can be indistinguishable.

## Coverage

- The integrated renderer uses the World Map Plus picture set and overview images. Nearby images are cached in memory. The pictures are a snapshot. New areas or seasonal changes can look different until a new build updates the pictures. Reframe still needs the client's map definitions, key, labels and sprites.
- The included catalogue covers 244 maps and 3,812 marker positions. The client provides the player position. Extra charts use their own projections. Some places lack links or have incomplete quest and skill requirements. Only linked icons take you inside. An unlinked icon may simply show a name or highlight its location.
- Search covers places and landmarks. Item and monster search, the older map plugin’s party sharing, custom house and boat views and its route planner are inactive. Some shared source files and historical credits remain.
- Pins need a visible image and a location from the other plugin. Hidden quest steps, overlays drawn directly on the game scene and uncharted instances can lack a usable map point. Reframe cannot reconstruct an undisclosed location.
- No game account was used in the build checks. Windows behavior, live cache loading, plugin interactions and performance still need in-game verification.

## Example areas

![Varrock](Varrock.png)

![Asgarnia Ice Cave](Ice.png)

![World overview](Overview.png)
