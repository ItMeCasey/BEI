package com.itmecasey.bei.client;

import com.itmecasey.bei.Bei;
import com.itmecasey.bei.client.input.CharacterEvent;
import com.itmecasey.bei.client.input.KeyEvent;
import com.itmecasey.bei.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;

/**
 * Wires the browser panel and its popups into every container screen (inventory, chests, crafting
 * tables...). While a popup is open it takes all input. The 1.21.1 screen events report raw values,
 * so they are wrapped into the same small event objects the 26.1.2 build receives.
 */
@EventBusSubscriber(modid = Bei.MODID, value = Dist.CLIENT)
public final class ScreenHooks {
    private ScreenHooks() {
    }

    private static boolean popupOpen() {
        return RecipePopup.isOpen() || SettingsPopup.isOpen();
    }

    /** The game screen's own slot tooltip must not show through the recipe popup. */
    @SubscribeEvent
    public static void onTooltip(RenderTooltipEvent.Pre event) {
        if (RecipePopup.coversMouse()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof AbstractContainerScreen<?> screen) {
            BrowserPanel.layout(screen);
        }
    }

    @SubscribeEvent
    public static void onRender(ScreenEvent.Render.Post event) {
        if (event.getScreen() instanceof AbstractContainerScreen<?> screen) {
            Draw draw = new Draw(event.getGuiGraphics());
            try {
                boolean covered = SettingsPopup.isOpen() || RecipePopup.coversMouse();
                int mx = covered ? -1000 : event.getMouseX();
                int my = covered ? -1000 : event.getMouseY();
                BrowserPanel.renderInventoryHighlight(draw, screen);
                BrowserPanel.render(screen, draw, mx, my);
                RecipePopup.render(draw, screen.width, screen.height, event.getMouseX(), event.getMouseY());
                SettingsPopup.render(draw, screen.width, screen.height, event.getMouseX(), event.getMouseY());
                Cheats.renderHeld(draw, event.getMouseX(), event.getMouseY());
            } finally {
                draw.finish();
            }
        }
    }

    @SubscribeEvent
    public static void onClick(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)) {
            return;
        }
        MouseButtonEvent info = new MouseButtonEvent(event.getMouseX(), event.getMouseY(), event.getButton(), Ui.modifiers());
        boolean handled;
        if (SettingsPopup.isOpen()) {
            handled = SettingsPopup.mouseClicked(info);
        } else if (RecipePopup.isOpen()) {
            if (!RecipePopup.mouseClicked(info)) {
                BrowserPanel.mouseClicked(screen, info);
            }
            handled = true;
        } else if (Cheats.holding()) {
            handled = true;
            if (!BrowserPanel.mouseClicked(screen, info)) {
                var slot = screen.getSlotUnderMouse();
                if (slot != null) {
                    Cheats.place(screen.getMenu().containerId, slot, event.getButton() == 1);
                } else {
                    Cheats.clearHeld();
                }
            }
        } else {
            handled = BrowserPanel.mouseClicked(screen, info);
        }
        if (handled) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRelease(ScreenEvent.MouseButtonReleased.Pre event) {
        if (event.getScreen() instanceof AbstractContainerScreen<?> && BrowserPanel.mouseReleased(new MouseButtonEvent(event.getMouseX(), event.getMouseY(), event.getButton(), Ui.modifiers()))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onScroll(ScreenEvent.MouseScrolled.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?>)) {
            return;
        }
        if (SettingsPopup.isOpen()) { SettingsPopup.mouseScrolled(event.getScrollDeltaY()); event.setCanceled(true); return; }
        if (RecipePopup.isOpen()) {
            if (RecipePopup.coversMouse()) {
                RecipePopup.mouseScrolled(event.getScrollDeltaY());
            } else {
                BrowserPanel.mouseScrolled(event.getMouseX(), event.getMouseY(), event.getScrollDeltaY());
            }
            event.setCanceled(true);
            return;
        } else if (BrowserPanel.mouseScrolled(event.getMouseX(), event.getMouseY(), event.getScrollDeltaY())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onKey(ScreenEvent.KeyPressed.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)) {
            return;
        }
        KeyEvent info = new KeyEvent(event.getKeyCode(), event.getScanCode(), event.getModifiers());
        boolean handled;
        if (SettingsPopup.isOpen()) {
            handled = SettingsPopup.keyPressed(info);
        } else if (RecipePopup.isOpen()) {
            if (BrowserPanel.searchFocused() && info.key() != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
                handled = BrowserPanel.keyPressed(screen, info);
            } else {
                handled = RecipePopup.keyPressed(info, Ui.mouseX(), Ui.mouseY());
                if (!handled && !RecipePopup.coversMouse()) {
                    handled = BrowserPanel.keyPressed(screen, info);
                }
            }
        } else if (Cheats.holding() && info.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
            Cheats.clearHeld();
            handled = true;
        } else {
            handled = BrowserPanel.keyPressed(screen, info);
        }
        if (handled) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onChar(ScreenEvent.CharacterTyped.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?>)) {
            return;
        }
        if ((SettingsPopup.isOpen() || (RecipePopup.isOpen() && !BrowserPanel.searchFocused())) || BrowserPanel.charTyped(new CharacterEvent(event.getCodePoint()))) {
            event.setCanceled(true);
        }
    }
}
