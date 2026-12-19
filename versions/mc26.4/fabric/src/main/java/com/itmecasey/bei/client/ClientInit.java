package com.itmecasey.bei.client;

import com.itmecasey.bei.Bei;
import com.itmecasey.bei.BeiConfig;
import com.itmecasey.bei.index.ItemIndex;
import com.itmecasey.bei.net.Channels;
import com.itmecasey.bei.project.Project;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Client setup on Fabric: registers keys, HUD, screen hooks, networking receivers, join & tick listeners. */
public final class ClientInit implements ClientModInitializer {
    private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Bei.id("main"));
    /** Opens the full project tree. */
    public static final KeyMapping OPEN_PROJECT = key("open_project", InputConstants.KEY_J);
    /** Shows or hides the Master Project HUD. */
    public static final KeyMapping TOGGLE_HUD = key("toggle_hud", InputConstants.KEY_H);
    /** On a hovered item: show how it is made. */
    public static final KeyMapping SHOW_RECIPES = key("show_recipes", InputConstants.KEY_R);
    /** On a hovered item: show what it is used in. */
    public static final KeyMapping SHOW_USES = key("show_uses", InputConstants.KEY_U);
    /** On a hovered item: make it the Master Project (again to clear). */
    public static final KeyMapping SET_PROJECT = key("set_project", InputConstants.KEY_P);
    /** On a hovered item: add or remove it from bookmarks. */
    public static final KeyMapping BOOKMARK = key("bookmark", InputConstants.KEY_A);
    /** Focus the browser search bar. */
    public static final KeyMapping FOCUS_SEARCH = key("focus_search", InputConstants.KEY_SLASH);
    /** Go back in recipe popup history. */
    public static final KeyMapping RECIPE_BACK = key("recipe_back", InputConstants.KEY_BACKSPACE);
    /** Go forward in recipe popup history. */
    public static final KeyMapping RECIPE_FORWARD = key("recipe_forward", InputConstants.KEY_RIGHT);
    /** Show or hide the item browser panel (Ctrl+O by default). */
    public static final KeyMapping TOGGLE_BROWSER = key("toggle_browser", InputConstants.KEY_O);
    /** Previous page (or scroll up a page). */
    public static final KeyMapping PREV_PAGE = key("prev_page", InputConstants.KEY_PAGEUP);
    /** Next page (or scroll down a page). */
    public static final KeyMapping NEXT_PAGE = key("next_page", InputConstants.KEY_PAGEDOWN);
    /** Toggle cheat mode (unbound by default). */
    public static final KeyMapping TOGGLE_CHEAT = unboundKey("toggle_cheat");
    /** Toggle edit mode (unbound by default). */
    public static final KeyMapping TOGGLE_EDIT = unboundKey("toggle_edit");

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.bei." + name, InputConstants.Type.KEYBOARD, code, CATEGORY);
    }

    private static KeyMapping unboundKey(String name) {
        return new KeyMapping("key.bei." + name, InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), CATEGORY);
    }

    /** True when the key mapping is bound and matches the key event with the exact modifier state. */
    public static boolean matches(KeyMapping mapping, net.minecraft.client.input.KeyEvent event) {
        if (mapping.isUnbound() || !mapping.matches(event)) {
            return false;
        }
        int mods = event.modifiers();
        boolean ctrl = (mods & InputConstants.MOD_CONTROL) != 0;
        boolean alt = (mods & InputConstants.MOD_ALT) != 0;
        if (mapping == TOGGLE_BROWSER) {
            return ctrl && !alt;
        }
        return !ctrl && !alt;
    }

    @Override
    public void onInitializeClient() {
        com.itmecasey.bei.compat.JeiHooks.initEarly();
        registerKeys();
        Channels.registerClient();
        ScreenHooks.register();
        ProjectHud.register();
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(() -> {
            com.itmecasey.bei.plugin.PluginHost.loadOnce();
            com.itmecasey.bei.compat.ModJsCompat.load();
            ItemIndex.rebuild();
            com.itmecasey.bei.index.RecipeIndex.buildLocal();
            Project.load();
        }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            com.itmecasey.bei.compat.JeiHooks.onDisconnect();
            com.itmecasey.bei.index.VanillaRecipes.setServerBrewing(java.util.List.of());
        }));
        ClientTickEvents.END_CLIENT_TICK.register(ClientInit::onClientTick);
    }

    private static void registerKeys() {
        KeyMappingHelper.registerKeyMapping(OPEN_PROJECT);
        KeyMappingHelper.registerKeyMapping(TOGGLE_HUD);
        KeyMappingHelper.registerKeyMapping(SHOW_RECIPES);
        KeyMappingHelper.registerKeyMapping(SHOW_USES);
        KeyMappingHelper.registerKeyMapping(SET_PROJECT);
        KeyMappingHelper.registerKeyMapping(BOOKMARK);
        KeyMappingHelper.registerKeyMapping(FOCUS_SEARCH);
        KeyMappingHelper.registerKeyMapping(RECIPE_BACK);
        KeyMappingHelper.registerKeyMapping(RECIPE_FORWARD);
        KeyMappingHelper.registerKeyMapping(TOGGLE_BROWSER);
        KeyMappingHelper.registerKeyMapping(PREV_PAGE);
        KeyMappingHelper.registerKeyMapping(NEXT_PAGE);
        KeyMappingHelper.registerKeyMapping(TOGGLE_CHEAT);
        KeyMappingHelper.registerKeyMapping(TOGGLE_EDIT);
    }

    private static void onClientTick(Minecraft game) {
        ScreenTour.onClientTick();
        ClientData.migrateOnce();
        ItemIndex.tickTooltips(1_500_000L);
        Project.tick();
        if (!(game.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)) {
            Cheats.clearHeld();
        }
        while (TOGGLE_HUD.consumeClick()) {
            if (game.gui.screen() == null && game.player != null) {
                BeiConfig.setHudVisible(!BeiConfig.hudVisible());
                game.gui.hud.setOverlayMessage(Component.translatable(BeiConfig.hudVisible() ? "bei.hud.shown" : "bei.hud.hidden"), false);
            }
        }
        while (OPEN_PROJECT.consumeClick()) {
            if (game.gui.screen() == null && game.player != null) {
                game.setScreenAndShow(new ProjectScreen(null));
            }
        }
    }
}
