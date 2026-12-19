package com.itmecasey.bei.client;

import com.itmecasey.bei.Bei;
import com.itmecasey.bei.BeiConfig;
import com.itmecasey.bei.index.ItemIndex;
import com.itmecasey.bei.project.Project;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Client setup on Fabric 1.21.1: registers keys, HUD, screen hooks, networking receivers, join & tick listeners. */
public final class ClientInit implements ClientModInitializer {
    private static final String CATEGORY = "key.categories.bei";
    public static final KeyMapping OPEN_PROJECT = key("open_project", GLFW.GLFW_KEY_J);
    public static final KeyMapping TOGGLE_HUD = key("toggle_hud", GLFW.GLFW_KEY_H);
    public static final KeyMapping SHOW_RECIPES = key("show_recipes", GLFW.GLFW_KEY_R);
    public static final KeyMapping SHOW_USES = key("show_uses", GLFW.GLFW_KEY_U);
    public static final KeyMapping SET_PROJECT = key("set_project", GLFW.GLFW_KEY_P);
    public static final KeyMapping BOOKMARK = key("bookmark", GLFW.GLFW_KEY_A);
    public static final KeyMapping FOCUS_SEARCH = key("focus_search", GLFW.GLFW_KEY_SLASH);
    public static final KeyMapping RECIPE_BACK = key("recipe_back", GLFW.GLFW_KEY_BACKSPACE);
    public static final KeyMapping RECIPE_FORWARD = key("recipe_forward", GLFW.GLFW_KEY_RIGHT);
    public static final KeyMapping TOGGLE_BROWSER = key("toggle_browser", GLFW.GLFW_KEY_O);
    public static final KeyMapping PREV_PAGE = key("prev_page", GLFW.GLFW_KEY_PAGE_UP);
    public static final KeyMapping NEXT_PAGE = key("next_page", GLFW.GLFW_KEY_PAGE_DOWN);
    public static final KeyMapping TOGGLE_CHEAT = unboundKey("toggle_cheat");
    public static final KeyMapping TOGGLE_EDIT = unboundKey("toggle_edit");

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.bei." + name, InputConstants.Type.KEYSYM, code, CATEGORY);
    }

    private static KeyMapping unboundKey(String name) {
        return new KeyMapping("key.bei." + name, InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), CATEGORY);
    }

    public static boolean matches(KeyMapping mapping, com.itmecasey.bei.client.input.KeyEvent event) {
        if (mapping.isUnbound() || !mapping.matches(event.key(), event.scancode())) {
            return false;
        }
        boolean ctrl = Screen.hasControlDown();
        boolean alt = Screen.hasAltDown();
        if (mapping == TOGGLE_BROWSER) {
            return ctrl && !alt;
        }
        return !ctrl && !alt;
    }

    @Override
    public void onInitializeClient() {
        com.itmecasey.bei.compat.JeiHooks.initEarly();
        registerKeys();
        com.itmecasey.bei.net.ThemeChannel.registerClient();
        com.itmecasey.bei.net.GroupChannel.registerClient();
        ScreenHooks.register();
        ProjectHud.register();
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(() -> {
            com.itmecasey.bei.plugin.PluginHost.loadOnce();
            com.itmecasey.bei.compat.ModJsCompat.load();
            ItemIndex.rebuild();
            com.itmecasey.bei.index.RecipeIndex.buildLocal();
            if (client.level != null) {
                com.itmecasey.bei.compat.JeiHooks.reload();
                com.itmecasey.bei.index.RecipeIndex.rebuild(client.level.getRecipeManager());
            }
            Project.load();
        }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            com.itmecasey.bei.compat.JeiHooks.onDisconnect();
            com.itmecasey.bei.index.VanillaRecipes.setServerBrewing(java.util.List.of());
        }));
        ClientTickEvents.END_CLIENT_TICK.register(ClientInit::onClientTick);
    }

    private static void registerKeys() {
        KeyBindingHelper.registerKeyBinding(OPEN_PROJECT);
        KeyBindingHelper.registerKeyBinding(TOGGLE_HUD);
        KeyBindingHelper.registerKeyBinding(SHOW_RECIPES);
        KeyBindingHelper.registerKeyBinding(SHOW_USES);
        KeyBindingHelper.registerKeyBinding(SET_PROJECT);
        KeyBindingHelper.registerKeyBinding(BOOKMARK);
        KeyBindingHelper.registerKeyBinding(FOCUS_SEARCH);
        KeyBindingHelper.registerKeyBinding(RECIPE_BACK);
        KeyBindingHelper.registerKeyBinding(RECIPE_FORWARD);
        KeyBindingHelper.registerKeyBinding(TOGGLE_BROWSER);
        KeyBindingHelper.registerKeyBinding(PREV_PAGE);
        KeyBindingHelper.registerKeyBinding(NEXT_PAGE);
        KeyBindingHelper.registerKeyBinding(TOGGLE_CHEAT);
        KeyBindingHelper.registerKeyBinding(TOGGLE_EDIT);
    }

    private static void onClientTick(Minecraft game) {
        ClientData.migrateOnce();
        ItemIndex.tickTooltips(1_500_000L);
        Project.tick();
        if (!(game.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)) {
            Cheats.clearHeld();
        }
        while (TOGGLE_HUD.consumeClick()) {
            if (game.screen == null && game.player != null) {
                BeiConfig.setHudVisible(!BeiConfig.hudVisible());
                game.gui.setOverlayMessage(Component.translatable(BeiConfig.hudVisible() ? "bei.hud.shown" : "bei.hud.hidden"), false);
            }
        }
        while (OPEN_PROJECT.consumeClick()) {
            if (game.screen == null && game.player != null) {
                game.setScreen(new ProjectScreen(null));
            }
        }
    }
}
