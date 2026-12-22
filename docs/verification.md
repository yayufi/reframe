# Reframe 0.6.33 verification notes

[Back to the project](../README.md)

## Local build

The plugin uses the Hub ID `reframe` and keeps the `outerframe` configuration group for existing profiles. These checks use simulated client state. RuneLite review and live in-game testing are separate.

A clean Gradle 8.10 build with JDK 17 and RuneLite 1.13.10 passed all 316 tests across 48 suites. The development JAR contains 206 Java 11 classes. All 204 packaged resources matched the source files. No production class calls `setForcedPosition`. The local Plugin Hub v6 API recorder checked 566 recorded symbols against 635 disallowed entries and found no matches. That check excludes Java platform methods.

## Classic panel placement

Reframe sets the default geometry of the minimap, chatbox and inventory. RuneLite owns the resolved position of each movable panel. Reframe leaves shared snap targets and saved preferences alone.

RuneLite’s overlay renderer was tested with simulated widgets. The tests compare each panel with its draggable outline after positioning, check a moved top-right snap target at the edge of the canvas, exercise resizing and resetting all three panels, and check that the raid points overlay stays put. A separate paint test checks that the minimap and inventory trim follow the corresponding parent widgets and disappear when those parents are hidden. In the renderer tests, minimizing chat moved both tested overlay positions by 142 pixels. The same tests measured 284 pixels on the previous 0.6.14 layout. The game’s own hidden chat and Reframe’s temporary bank fold use separate layout paths.

Live play remains unverified. Check the following in a supported client before release.

- Alt-drag each panel with the game centered and then against the right edge. Check that its outline follows it and that the controls respond where drawn.
- Reset a moved panel with Alt + right-click. Resize the client and switch between the classic view and map only.
- Minimize chat and check that the visible scene above the tabs accepts clicks. Reopen chat and check that overlays return to their original height.

## Chat while banking

Tests simulate channel clicks, the active tab, bank searches, quantity prompts, bank replacement, transparent chat and toggling the layout. The game handles channel selection. Reframe changes the bank and chat bounds without writing chat preferences or simulating input.

For an in-game check, open a bank with chat visible. Click a tab, switch channels, type a message and click the active tab to expand the bank again. Check a search and a quantity prompt. Close the bank and confirm chat reopens. Then turn on **Minimizable chat**, minimize chat before banking, open a channel while banking and close the bank. Chat should return to its minimized view. Click a tab to reopen it.

These checks have not yet been repeated in a live game on 0.6.33. If the game itself has chat minimized when you turn off **Minimizable chat**, click a channel to reopen it. Reframe only reverses its own temporary fold.

## Player feedback before this build

The developer tested the classic layout on multiple monitors and reported that cutscenes stayed within the game frame. They also confirmed that the pinned map appeared in live Dink screenshots. These observations predate the changes to the map controls in 0.6.13.

## Map controls

The Modern floating map was tested with simulated native bounds, a scaled canvas, negative monitor coordinates, drag gestures and a fresh window using the saved profile. Tests also cover temporary window clamping, switching to fullscreen and keeping Classic and Fixed layouts separate.

Fold the controls, close the map, then reopen it using the hotkey and the globe. Check the red **X** while viewing icon filters and with the controls folded. On narrow portrait panels, **Back to Dock** shortens to **Back** and keeps its red arrows.

In simulated layout switches, Fixed Mode and Resizable - Modern opened the map on demand with the Classic dock enabled. The Classic scale, dock position and minimized state returned after switching back. The checks include a 117% custom profile and equal-sized canvases switching layouts.

In Fixed Mode both globe entries and the hotkey opened a single map, including with **Fullscreen spans entire client** checked. Tests checked that the lower-right button had no click area, that the red **X** worked with the controls folded, and that the extra view was still available in Modern and Classic.

The dark iron bracket sits flush inside the dock frame at every padding setting. The button and both rivets stay in place as **−** changes to **+**. The open dock uses a rectangular window. On platforms that support shaped windows, only the minimized **+** uses a window shaped to the bracket. Tests check the position of the button and the two rivets on all four sides at 0, 3, 4, 18 and 48 px padding. The two button renders match pixel for pixel outside the vertical stroke of the plus sign and its shadow.

Check the dock in a supported client with **Enable Docked Map** on.

- Set both offsets to zero and dock the map below the game. Leave room above the frame. Decrease **Vertical offset** by one and check that the game moves up immediately. Repeat with a side dock and **Horizontal offset**.
- Try all four sides, with 0 and 18 px padding. At the dock corner facing the game, click **−**, then **+** without moving the pointer. Check that the bracket stays inside the frame and the game and button stay in place. Minimize again and reopen the map with the hotkey or either globe shortcut. The dock should return when space permits.
- Click **Expand Map** and then **Back to Dock**. The dock should stay visible. Expand again and click **−**. Check both floating and full-window views. The map should close and the dock should hide without clearing the route.

### Other map checks

- **Divider rivets.** In both portrait and horizontal layouts, the rivets stay at the outer edges. Buttons cover them as needed. Tests check both ends when folding, reopening and clearing a route, including the exposed lower end in Fixed Mode.

- **Portrait mode.** Both rows fold into a 33 px divider. On a 352 × 503 dock, the map grows from 379 to 452 px tall. The four-square button disappears and clicks in the vacated space reach the map. The arrows stay at the right end of the divider and change from gold to red in place when the map expands. An active route adds the full **Clear route** label on the left. The 34 × 33 px arrow button matches the folded horizontal button pixel for pixel at rest, on hover and when pressed. Tests cover both sides, resizing, reopening the controls and switching to the compass pad.
- **Center Map.** Simulated clicks in wide and tall panels restored tracking, floor and zoom, cleared the search and kept the active route. Tests cover folding after a pan, dragging from the button, returning from a different chart and avoiding quest pins, the destination flag and both edge arrows.

## Docked map screenshots

RuneLite screenshots automatically include the docked map while it’s visible. Check that minimizing and expanding it both remove the map from screenshots. The **+** button and compass pad should also stay out of captures.

An earlier offline check passed 96 cases using RuneLite’s overlay renderer and [Dink’s screenshot code](https://github.com/pajlads/DinkPlugin/blob/eb8394f9dd34c5c5144e39dee1828400eef8232c/src/main/java/dinkplugin/util/Utils.java). The checks covered all four sides at 100% and 129% game scale, including changes in size, visibility and player location. Across three panel sizes and five simulated display scales from 100% to 200%, the panel looked identical pixel for pixel with capture enabled and disabled.

Two additional captures verified the new Center Map button in folded horizontal and vertical panels. The checks used simulated windows and game state.

An isolated Java2D benchmark measured the cost of copying a cached panel at the same resolution. Median copy times were about 0.04 ms for 842 × 358 and 0.13–0.17 ms for 1,600 × 700. The benchmark excludes Swing rendering, cache updates and live game performance.

## Settings panel

**General Settings** opens by default. It groups **Classic scale**, the indented **Custom** field, both offsets, **Large bank** and **Minimizable chat**. The scale menu keeps **100% (native)** and **Off (map only)** and shows higher presets as percentages. Switching between **400%** and **Custom** preserves the saved custom percentage. **Map Options** starts with **Enable Reframe's Map**. **Docked Map** starts with **Enable Docked Map**, **Portrait mode** and **Switch sides**. **Lock position and size** sits beside its checkbox below **Panel size**. Under **Map Options**, **Use OSRS globe** and **Fullscreen spans entire client** each fit on one line at both sidebar widths (225 and 242 px). The settings tests check section order, all four starting positions, saved preferences and the complete rendered tooltip.

The [in-game instructions](Setup.png) have a bold white heading and two steps. White space separates the instructions from **General Settings**. Blank lines separate the scale controls from the offsets, the offsets from **Large bank** and the map checkboxes from **Default zoom**. These spacers do not create saved preferences. The settings tests open RuneLite’s configuration panel on fresh and existing profiles, verify that the instructions stay visible when the section collapses and compare the rendered pixels before, during and after hover. A separate note after **Default zoom** has a blank line above it, highlights **Shortest Path Plugin** in orange and explains the optional Shift + left-click shortcut. The note has no saved setting.

## Earlier development build (0.6.9)

JDK 17, Java 11 bytecode, Gradle 8.10, RuneLite 1.13.10. This is a development build. No game account, live client session or Windows desktop was used. These earlier checks predate the submission candidate.

- 251 tests across 45 suites passed without failures, errors or skips. The RuneLite development launcher reached its help output.
- The local Plugin Hub packaging check built an 8,759,923-byte package. All 203 resources matched and the icon and descriptor checks passed. The local scanner found zero disallowed references among 744 API entries. RuneLite review and approval are separate.
- The original pre-submission development JAR SHA-256 was edf0a5255f1cd75b1a80369bb605964be0b6140ae32524c3ebb870c50770be46.

## Search checks

The name remains **Reframe**. We tested the local listing with RuneLite 1.13.10's Plugin Hub and installed-plugin search. We also ran the [RuneLite website filter](https://github.com/runelite/runelite.net/blob/master/src/modules/plugin-hub.js) locally on the listing fields.

| Search | 0.6.8 | 0.6.9 |
| --- | --- | --- |
| fixed mode | No match | All three matched |
| classic | All three matched | All three matched |
| UI | No match | All three matched |
| HUD | No match | All three matched |
| viewport | No match | All three matched |
| view center | No match | All three matched |
| hybrid | No match | All three matched |

The checks also found Reframe by its name and by the terms fixed, center, letterbox, margins, overlay and world map in the new build. These local checks establish search matches only. Live availability requires publication, and result order depends on other listings.

The current build tests that the two tag lists agree, that the search terms are covered and that the Hub identifier and configuration group match their expected values. The following display and chat checks also include results from the previous build.

## Settings and chat

- The new display name **Reframe** uses 48 px. With a scrollbar visible, RuneLite allowed 138 px for the plugin name in a 242 px sidebar and 128 px at 225 px. Both the descriptor and manifest use the same title. The current Hub identifier is `reframe`. Profile keys remain in the `outerframe` group.
- The [settings preview](Setup.png) shows the normal 242 px sidebar. Headless Swing renders at widths of 242 and 225 px showed both instructions on separate lines without clipping. Opening or resetting settings created no profile value for the note.
- The tooltip test checks that Classic scale describes sizing and Auto without repeating the setup steps.
- Mocked client widgets exercised a switch from opaque to transparent chat and back without changing frame size. The logical scene center moved from (260, 171) to (260, 242), matching the minimized position. Chat stayed open. The test checked both click-through values, the channel tabs, private messages, status icons and restoration on disable.
- Tests also covered dialogue and input layers, missing chat widgets, bank expansion, a quantity prompt and a normal-sized bank. The transparent view keeps the ordinary modal area above the chat.

## Earlier map checks

The following results include separate desktop and data checks from previous builds. This revision reran the automated suite but did not repeat every external map check.

### Panel controls

- **Stationary pointer.** On a virtual Linux desktop, 18 pairs of clicks opened and closed the floating map without any pointer movement. The checks covered each of the four panel sides, open and folded controls, active and inactive routes, and 320 × 200 and 320 × 270 custom panels. The bottom panel and side panel examples kept identical button bounds and the restored panel matched the original pixel for pixel.
- **Corner buttons.** The X and Fullscreen buttons measure 29 × 29 px. The virtual display tests checked hit ownership across each button and clicked both centers in the bottom and left layouts. Dragging where the compass button used to be panned the map. Fullscreen kept the current pan, zoom and route. Without a separate map panel, the two controls lined up in the inventory column.
- **Markers.** A Quest Helper point and an active Shortest Path destination both moved clear of the bottom-right button. A second destination directly behind the button could still be focused. The click targets retained their original coordinates. Other tests covered both corners, a crowded short edge and 486 combinations of sizes and bearings for the player and route arrows. Stationary geographic icons stay anchored and may sit behind a corner control until the map is panned.
- **Globe.** **Use OSRS globe** keeps the original `globeExpands` preference. The settings check covered the revised label, left-click, both named right-click entries, other globe actions and the saved value.
- **Settings.** The settings test checked the full-window tooltip, the sidebar exception and which controls it affects. It also checked that the docking tooltip mentions the Classic scale requirement. A default change updated the next action without moving the current view.
- **Limits.** The fixed button position applies when the panel stays in place during the transition. Fullscreen replaces the panel. A manually placed panel that overlaps the game switches to the single-window layout. Use the corner X or Esc to exit that layout.

## Floating map and route destination

- **Real desktop windows.** Swing ran on a virtual Linux display with a simulated RuneLite owner. The map matched the 842 × 553 game rectangle on a 1,647 × 1,008 canvas. The separate 842 × 358 panel retained its configured 15 px gap for this test. The top-right X and Escape restored the pinned panel. Before and after captures matched pixel for pixel. Owner movement, hide and show, vertical placement, folded controls, on-demand mode and disposal passed.
- **Geometry.** Additional tests used negative monitor coordinates, an odd stretch factor, an overlapping custom rectangle, a panel toggle while open, minimize and logout. The unpinned view lined up with the inventory divider. Fresh settings use 18 px padding.
- **Input.** Simulated RuneLite menu events exercised a plain left-click, both named map choices, modified clicks, disabled shortcuts, callback entries and unrelated actions. Tests also exercised the settings cog, keyboard, pad drags, wheel, release outside the pad and cancellation on hide.
- **Shortest Path.** A simulated trip from Lumbridge to (3212, 3275) kept one route through bottom-panel, side-panel, fullscreen and unpinned views. The provider ended at (3212, 3274). Clicking the red arrow centered on the requested tile. A later Shift-click cleared it. Four additional destination checks covered a Quest Helper marker, an edge shared with the player and other markers, a different chart and the Rat Pits projection. The examples under docs include this trip.
- **Screenshots.** The plugin rendered the panels, terrain and route. The desktop, player and game events were simulated. The isolated display and provider checks are additional development checks outside the Gradle test suite.

## Controls and markers

- **Mouse input.** Shift + left-click set a destination and a second Shift + left-click cleared it on another tile, on a dungeon icon and on a guide icon. The Clear route button stayed in sync. Middle clicks had no action, even with a route selected. Middle and right drags panned. Double-clicking terrain left zoom alone. The wheel still zoomed. The old nearby-teleport page was removed.
- **You arrow.** A plain click on the yellow arrow or label returned to the player at the configured zoom and current floor. The test covered eight directions in tall and wide views. A drag that started on the arrow panned without centering. An active route survived recentering.
- **Offscreen markers.** Tested the [Quest Helper marker and coordinate mapper](https://github.com/Zoinkwiz/quest-helper/tree/b7cd9948b4c8ecadaa6856e5b9df5c089f75bc33), RuneLite’s Clue Scroll marker and a custom marker with its own target. The test used the original marker classes, a resource anchor for Quest Helper and simulated image getters for the clue. All eleven provider round trips matched the returned route geometry and cleared safely. Edge markers stayed separately clickable in both layouts. No source markers were mutated. Live quest progress, other plugins and unusual instance mappings still need in-game testing.
- **Rat Pits.** The quest marker mapped (2962, 9651) to chart position (3026, 9651). The route request targeted (2962, 9651). Shortest Path picked the reachable adjacent tile (2962, 9650). The panel kept all three returned points and verified the original destination when clearing.
- **Panel spacing.** The 18 px default was checked in the simulated desktop layout and settings tests. Explicit padding remains configurable from 0 to 256 px. A saved 15 px value stays in existing profiles.

## Map behavior

The Swing tests used a simulated player, RuneLite events and local game data. The captures in docs show the rendered Java controls.

- **Fullscreen exit**. Clicking Exit Fullscreen, pressing Esc or using the map hotkey restored tracking, current character location, map, plane and configured zoom. This also worked from the search field with Esc and a modified hotkey, and when closing and reopening a map with no pinned panel. The active route survived. Checks included an underground player and a player on plane 1. Clearing a search on an already pinned panel left its position alone.
- **Navigation**. Direct search for Asgarnia Ice Cave followed by right-click reached the entrance at (3007, 3150) in both layouts. Panning to Rat Pits selected (3018, 3232). Mor Ul Rek reached (2863, 9572) in Karamja Dungeon, then (2856, 3168) on the surface. Seven ascent checks verified the selected marker and the rendered gold ring. No map context menu appeared on the surface. Right-dragging panned without ascending.
- **Coverage**. The catalogue test used synthetic native chart headers and the bundled tables of 411 linked markers and 76 supplementary physical connections. It checked that 108 of 243 non-surface charts have a verified chain to the surface and that repeated ascent terminates. The other 135 use an overview and a notice. These counts include special and instance maps. A map link does not guarantee walkability or account access.
- **Routing**. Shortest Path 1.23.3 ran against a simulated game client. The 23-point and 55-point previews matched the provider routes exactly. Clearing a stale preview kept a newer destination. A replacement to the same tile is indistinguishable by the target check. The map also ran without the provider.
- **Local data**. All 26 source packs passed verification. All 4,164 detailed tile images matched the original 272,891,904 decoded pixels. The offline map runs recorded zero network attempts and zero wrong-thread reads. The first build and RuneLite itself can require network access.

## Live checks still needed

Try switching between Classic, Modern and Fixed Mode with the dock minimized. In Fixed Mode, check both globe choices and the hotkey, then close the map with the red **X** or **Esc**. Return to Classic and check the dock and game position.

1. Check Windows scaling and your usual plugins on the supported game revision. The compact frame guard expects revision 243. Switch transparency on with chat open. Minimize and reopen chat with Minimizable chat enabled. The camera center should stay put throughout. Confirm click-through follows the in-game option. Check a dialogue and a bank quantity prompt, then turn transparency off with chat visible. The scene should return above chat.
2. Try a Quest Helper pin at the edge, click You, and test both Shift-click gestures. Pan to a different dungeon wing and right-click. Check the entrance ring. Close fullscreen while moving to confirm that the panel tracks the character and leaves the selected route intact.
3. Verify the two OSRS globe map entries and Ground Markers with your usual menu plugins. Toggle the default, change focus, switch layouts with an active route and close the map using each exit. Review artwork distribution rights and package size before a public release. The bundled imagery is the 2026-08-12_a snapshot.
