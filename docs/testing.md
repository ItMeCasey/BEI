# Testing

## 2026.12.9: hover text above the item panel (the twelve 26.x builds)

- Real client on all twelve builds (isolated launcher, `BEI_SCREENS=hover`, `tipworld`): one frame each with an item's hover text overlapping the item panel. The hover text is on top of the panel in every frame. The same run with the old Forge 26.3 code shows it cut off by the panel.
- Fabric 26.4, same run: a slot in the middle of the screen before, under and after an open recipe popup. Its hover text shows before and after, and is hidden while the popup covers it.
- Fabric 26.4 crashed at startup before this version (a mixin aimed at a method the game no longer has). It now starts, joins a world and opens the inventory.
- Not run: the full screen tour.

## 2026-12-19: Fabric builds (all 6 versions, unreleased)

- **Build & unit tests (`build apiJar test --no-daemon`, 402/402 passed, 0 failed, 0 skipped)**:
  - Fabric `26.4`: 58 tests passed (JEI + REI bridges)
  - Fabric `26.3`: 58 tests passed (JEI + REI bridges; rebuilt with `FluidArt` water-tint fix)
  - Fabric `26.2`: 54 tests passed (JEI + REI bridges)
  - Fabric `26.1.2`: 54 tests passed (JEI + REI bridges)
  - Fabric `1.21.1`: 123 tests passed (JEI + REI + EMI bridges, including `ReiBridgeTest` and `EmiBridgeTest`)
  - Fabric `1.20.1`: 55 tests passed (JEI + REI + EMI bridges, including `ReiBridgeTest` and `EmiBridgeTest`; JDK 17; `ReiBridgeTest` initializes a `CLIENT` `FabricLauncherBase` mock for Architectury's `EnvExecutor`)
- **Live isolated client checks (`launch-isolated.ps1`)**:
  - Fabric `26.3`: full `BEI_SCREENS=1` quickplay run (`tipworld`), 22 screenshots saved, `BEI-SCR done`, zero BEI/mixin/bridge errors. Caught grey water tint in `bei_scr_bookmarks_left.png`, fixed in `FluidArt.java` and rebuilt.
  - Fabric `1.21.1`: clean boot on JDK 21 (`Barely Enough Items loaded (Fabric 1.21.1)`), sound engine and atlases initialized, zero errors, zero self-conflict warnings, zero mixin errors.
- **`modci.py collect` & jar audit**:
  - `modci.py collect` exited `0` (`stripped 0 entries`) on `26.3`, `1.21.1`, and `1.20.1`.
  - All 6 main jars contain `mezz/jei/api/**` and `me/shedaniel/rei/api/**`; `1.21.1` and `1.20.1` also contain `dev/emi/emi/api/**` plus all 5 `dev/emi/emi/api/stack/*` classes.
  - Zero `dev/architectury/**` and zero `ShotTour` across all 6 main jars.
  - `1.21.1` (127 intermediary classes) and `1.20.1` (120 intermediary classes + verified `bei-fabric-1.20.1-refmap.json`) are properly remapped to intermediary.
  - All 6 `-api.jar`s contain only `com/itmecasey/bei/api/**` + `META-INF/MANIFEST.MF` (23 entries, 0 extra).
- Not run: live client checks on `26.4`, `26.2`, `26.1.2`, and `1.20.1`, or dedicated server joins on Fabric.

## 2026.12.3: NeoForge and Forge 26.4 (new builds)

- Unit tests (`gradlew test`, 49 tests) and compile pass on NeoForge 26.4 and Forge 26.4. `build apiJar` succeeds on both, and `publish_maven.py --dry-run` lists `bei-api:26.4-forge-2026.12.3` and `26.4-neoforge-2026.12.3` (22 classes each).
- Dedicated server (`runServer`) starts with BEI on both loaders and prints Done, with no client-class errors. Forge logs a netty kqueue error in its debug-file appender (a dev-environment quirk).
- Real-client screen tour (`BEI_SCREENS`, isolated launcher) on NeoForge 26.4: 16 frames in `docs/frames/neoforge-26.4` (browser, search, variants, recipe popup, stations, uses, settings, theme, cheat mode, planner, HUD). The first run found that the container screen's `hoveredSlot` field is gone in 26.4; `Ui` now calls `getHoveredSlot()`.
- Forge 26.4: same tour, 16 frames in `docs/frames/forge-26.4`, `BEI-SCR done`, no errors beyond the offline Realms 401.
- Not run: a client joined to a dedicated server.

## 2026.12.1: every build and a dedicated server

- Cheat mode gives the clicked variant, in a real client on all ten builds (isolated launcher, `BEI_SCREENS=variantgive`, real clicks on grid cells, singleplayer, search `&minecraft:potion` cell 1 and `&minecraft:enchanted_book` cell 1): NeoForge and Forge 26.3, 26.2 and 26.1.2, NeoForge and Forge 1.21.1, Forge 1.20.1. Each gave a Mundane Potion with its `potion_contents` (a `Potion` tag on 1.20.1) and an Enchanted Book with its stored enchantments (Aqua Affinity on 26.x and 1.21.1, Protection 4 on 1.20.1). The 1.20.1 NeoForge build has the same source as Forge; its dev client cannot start (its dev run is plain Forge 47.1.47 and the mod needs NeoForge 47.1.106), so it was not run.
- Dedicated server: a client joined a real dedicated server (creative, so the server allows cheats) and received the same variants, on NeoForge 26.2, Forge 26.2 and Forge 1.20.1. All three servers started with BEI and no client-class errors. On 1.20.1 the dev client's `--quickPlayMultiplayer` joins without pinging the server first, so Forge's handshake timed out (a dev-launch quirk, not BEI); the tour's `BEI_JOIN=<host:port>` pings first, as the multiplayer list does, and joined.
- Old client against a new server: an old client only sends the old `give` message. On the 1.20.1 dedicated server a plain item (Block of Diamond) clicked in cheat mode went through that message (no data, so the client sends the old one) and arrived, so the new server still takes it.
- Popup keys: with the recipe popup open and the search box focused, a typed character and Backspace edited the search (text 'z', then empty) with the popup staying open, and Escape closed it (NeoForge 26.2 tour, `variantmark`). A stale variant bookmark (data matching nothing) showed as the plain Water Bottle entry and was removed again.
- Bookmarks: the `variantmark` tour on NeoForge 26.2 bookmarked three potion variants as three bookmarks and removing them left none; the stack-matching fix compiled and its unit tests passed on 26.2 NeoForge, 1.21.1 NeoForge and 1.20.1 Forge, and CI built all ten.
- Test tooling: the tour's synthetic click must use the game's own left-button constant (26.3 renumbered mouse buttons: left is 1), and Forge 1.20.1 needs `--no-configure-on-demand` for `runClient`. `-Pbei_connect=<host:port>` joins a dev server on 26.2 NeoForge, 26.2 Forge and 1.20.1 Forge.

## 2026.12.1: variant give, variant recipes, popup that stays open

- Unit tests (`StackDataTest`, `RecipeVariantFilterTest`) and compile pass on all ten builds (1.20.1 needs Java 17 for Gradle).
- Real client, NeoForge 26.2 with Barely Tinkered's 2026.12.1 jar in the mods folder (isolated launcher, `BEI_SCREENS=variantgive` and `variantrecipe`, real clicks on the browser grid, singleplayer so the server has BEI):
  - Cheat mode, inventory target: a click on the Steel Modular Pickaxe entry gave a Steel Modular Pickaxe with its `gear_data` (steel head, wood handle, leather collar); a click on a potion entry gave a Water Bottle with its `potion_contents`; the enchanted book entry gave an enchanted book.
  - Recipes: `modular_part` has 780 recipes in the index. Opening the popup on a Brass Armor Plate part showed 2 (that part's recipe), on a Wood Tool Handle 2 (its recipe). A plain item (Steel Ingot) still shows all of its recipes (2 of 2). The popup was opened with real part stacks taken from the recipe outputs, because the browser grid listed a single `modular_part` entry in that world.
  - Popup: a click on another item in the list while the popup was open replaced its content (Flint and Steel, then Steel Ingot, then the Steel Modular Pickaxe) and the popup stayed open; Escape closed it in one press.
- Not done in a client: the other nine builds, a dedicated server, and an old client with a new server (the old `give` message is unchanged and still registered; the fallback is by the code path, not run).

## 2026.11.21: fluid list

- Real client, NeoForge 26.2, alone and next to Emberfall (the way Emberfall's test client runs, with BarelySorts and SMWTI; BEI tag tray off): frames in `docs/frames/neoforge-26.2-emberfall`. Fluid list shows water, lava, Ember Lava and Moon Water with textures. Empty bucket, then water bucket, given from the browser in cheat mode: both arrived. Hovering the search box shows no tooltip; hovering a recipe item shows its tooltip above the window.
- Emberfall's test client had loaded `bei-neoforge-26.2-2026.11.14.jar` from this repo's build folder, an older build than the source.
- Unit tests (`FluidIndexTest`) and compile on all ten builds. The other nine were not started in a client.

## 2026.11.18 / 2026.11.19: no hints in the interface

- Unit tests (`gradlew test`, through the Gradle slot) pass on NeoForge 26.3 and Forge 26.3.
- Real-client screen tour (`BEI_SCREENS`, isolated launcher) on NeoForge 26.3 and Forge 26.3: frames in `docs/frames/neoforge-26.3` and `docs/frames/forge-26.3` (browser, search, group and item tooltips, variants, recipe popup, stations, uses, settings, themes, cheat mode, planner). The settings popup, recipe popup and group tooltip show names and values only; no leftover hint text.
- The other eight builds compile; they carry the same change.
