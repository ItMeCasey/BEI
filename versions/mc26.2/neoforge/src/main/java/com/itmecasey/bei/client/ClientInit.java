package com.itmecasey.bei.client;

import com.itmecasey.bei.Bei;
import com.itmecasey.bei.BeiConfig;
import com.itmecasey.bei.index.ItemIndex;
import com.itmecasey.bei.project.Project;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

/** Client setup: the keys, the index build when a world is joined, and the per-tick work. */
@EventBusSubscriber(modid = Bei.MODID, value = Dist.CLIENT)
public final class ClientInit {
    private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Bei.id("main"));
    /** Opens the full project tree. */
    public static final KeyMapping OPEN_PROJECT = key("open_project", GLFW.GLFW_KEY_J, KeyConflictContext.IN_GAME);
    /** Shows or hides the Master Project HUD. */
    public static final KeyMapping TOGGLE_HUD = key("toggle_hud", GLFW.GLFW_KEY_H, KeyConflictContext.IN_GAME);
    /** On a hovered item: show how it is made. */
    public static final KeyMapping SHOW_RECIPES = key("show_recipes", GLFW.GLFW_KEY_R, KeyConflictContext.UNIVERSAL);
    /** On a hovered item: show what it is used in. */
    public static final KeyMapping SHOW_USES = key("show_uses", GLFW.GLFW_KEY_U, KeyConflictContext.UNIVERSAL);
    /** On a hovered item: make it the Master Project (again to clear). */
    public static final KeyMapping SET_PROJECT = key("set_project", GLFW.GLFW_KEY_P, KeyConflictContext.UNIVERSAL);
    /** On a hovered item: add or remove it from bookmarks. */
    public static final KeyMapping BOOKMARK = key("bookmark", GLFW.GLFW_KEY_A, KeyConflictContext.GUI);
    /** Focus the browser search bar. */
    public static final KeyMapping FOCUS_SEARCH = key("focus_search", GLFW.GLFW_KEY_SLASH, KeyConflictContext.GUI);
    /** Go back in recipe popup history. */
    public static final KeyMapping RECIPE_BACK = key("recipe_back", GLFW.GLFW_KEY_BACKSPACE, KeyConflictContext.GUI);
    /** Go forward in recipe popup history. */
    public static final KeyMapping RECIPE_FORWARD = key("recipe_forward", GLFW.GLFW_KEY_RIGHT, KeyConflictContext.GUI);
    /** Show or hide the item browser panel. */
    public static final KeyMapping TOGGLE_BROWSER = key("toggle_browser", KeyModifier.CONTROL, GLFW.GLFW_KEY_O, KeyConflictContext.GUI);
    /** Previous page (or scroll up a page). */
    public static final KeyMapping PREV_PAGE = key("prev_page", GLFW.GLFW_KEY_PAGE_UP, KeyConflictContext.GUI);
    /** Next page (or scroll down a page). */
    public static final KeyMapping NEXT_PAGE = key("next_page", GLFW.GLFW_KEY_PAGE_DOWN, KeyConflictContext.GUI);
    /** Toggle cheat mode (unbound by default). */
    public static final KeyMapping TOGGLE_CHEAT = unboundKey("toggle_cheat", KeyConflictContext.GUI);
    /** Toggle edit mode (unbound by default). */
    public static final KeyMapping TOGGLE_EDIT = unboundKey("toggle_edit", KeyConflictContext.GUI);

    private ClientInit() {
    }

    private static KeyMapping key(String name, int code, KeyConflictContext context) {
        return key(name, KeyModifier.NONE, code, context);
    }

    private static KeyMapping key(String name, KeyModifier modifier, int code, KeyConflictContext context) {
        return new KeyMapping("key.bei." + name, context, modifier, InputConstants.Type.KEYSYM, code, CATEGORY);
    }

    private static KeyMapping unboundKey(String name, KeyConflictContext context) {
        return new KeyMapping("key.bei." + name, context, KeyModifier.NONE, InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), CATEGORY);
    }

    /** True when the key mapping is bound and matches the key event with the exact modifier state. */
    public static boolean matches(KeyMapping mapping, net.minecraft.client.input.KeyEvent event) {
        if (mapping.isUnbound() || !mapping.matches(event)) {
            return false;
        }
        int mods = event.modifiers();
        boolean ctrl = (mods & GLFW.GLFW_MOD_CONTROL) != 0;
        boolean shift = (mods & GLFW.GLFW_MOD_SHIFT) != 0;
        boolean alt = (mods & GLFW.GLFW_MOD_ALT) != 0;
        return switch (mapping.getKeyModifier()) {
            case CONTROL -> ctrl;
            case SHIFT -> shift;
            case ALT -> alt;
            default -> !ctrl && !alt;
        };
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(OPEN_PROJECT);
        event.register(TOGGLE_HUD);
        event.register(SHOW_RECIPES);
        event.register(SHOW_USES);
        event.register(SET_PROJECT);
        event.register(BOOKMARK);
        event.register(FOCUS_SEARCH);
        event.register(RECIPE_BACK);
        event.register(RECIPE_FORWARD);
        event.register(TOGGLE_BROWSER);
        event.register(PREV_PAGE);
        event.register(NEXT_PAGE);
        event.register(TOGGLE_CHEAT);
        event.register(TOGGLE_EDIT);
    }

    /** The Mods screen opens the generated config screen for bei-client.toml. */
    @SubscribeEvent
    public static void registerConfigScreen(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        net.neoforged.fml.ModLoadingContext.get().getActiveContainer().registerExtensionPoint(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class, net.neoforged.neoforge.client.gui.ConfigurationScreen::new);
    }

    @SubscribeEvent
    public static void onJoin(ClientPlayerNetworkEvent.LoggingIn event) {
        com.itmecasey.bei.plugin.PluginHost.loadOnce();
        com.itmecasey.bei.compat.ModJsCompat.load();
        ItemIndex.rebuild();
        com.itmecasey.bei.index.RecipeIndex.buildLocal();
        Project.load();
    }

    @SubscribeEvent
    public static void onLogout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        com.itmecasey.bei.compat.JeiHooks.onDisconnect();
        com.itmecasey.bei.index.VanillaRecipes.setServerBrewing(java.util.List.of());
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        ClientData.migrateOnce();
        Minecraft game = Minecraft.getInstance();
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
