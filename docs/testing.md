# Testing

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
