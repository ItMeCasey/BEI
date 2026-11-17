# Testing

## 2026.11.21: fluid list

- Real client, NeoForge 26.2, alone and next to Emberfall (the way Emberfall's test client runs, with BarelySorts and SMWTI; BEI tag tray off): frames in `docs/frames/neoforge-26.2-emberfall`. Fluid list shows water, lava, Ember Lava and Moon Water with textures. Empty bucket, then water bucket, given from the browser in cheat mode: both arrived. Hovering the search box shows no tooltip; hovering a recipe item shows its tooltip above the window.
- Emberfall's test client had loaded `bei-neoforge-26.2-2026.11.14.jar` from this repo's build folder, an older build than the source.
- Unit tests (`FluidIndexTest`) and compile on all ten builds. The other nine were not started in a client.

## 2026.11.18 / 2026.11.19: no hints in the interface

- Unit tests (`gradlew test`, through the Gradle slot) pass on NeoForge 26.3 and Forge 26.3.
- Real-client screen tour (`BEI_SCREENS`, isolated launcher) on NeoForge 26.3 and Forge 26.3: frames in `docs/frames/neoforge-26.3` and `docs/frames/forge-26.3` (browser, search, group and item tooltips, variants, recipe popup, stations, uses, settings, themes, cheat mode, planner). The settings popup, recipe popup and group tooltip show names and values only; no leftover hint text.
- The other eight builds compile; they carry the same change.
