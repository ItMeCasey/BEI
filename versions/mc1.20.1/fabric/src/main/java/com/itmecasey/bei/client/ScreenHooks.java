package com.itmecasey.bei.client;

import com.itmecasey.bei.client.input.CharacterEvent;
import com.itmecasey.bei.client.input.KeyEvent;
import com.itmecasey.bei.client.input.MouseButtonEvent;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.lwjgl.glfw.GLFW;

/** Wires BEI's browser panel and popups into every container screen on Fabric 1.21.1. */
public final class ScreenHooks {
    private ScreenHooks() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof AbstractContainerScreen<?> container)) {
                return;
            }
            BrowserPanel.layout(container);
            ScreenEvents.afterRender(screen).register((s, graphics, mouseX, mouseY, tickDelta) -> {
                Draw draw = new Draw(graphics);
                try {
                    boolean covered = SettingsPopup.isOpen() || RecipePopup.coversMouse();
                    int mx = covered ? -1000 : mouseX;
                    int my = covered ? -1000 : mouseY;
                    BrowserPanel.renderInventoryHighlight(draw, container);
                    BrowserPanel.render(container, draw, mx, my);
                    RecipePopup.render(draw, container.width, container.height, mouseX, mouseY);
                    SettingsPopup.render(draw, container.width, container.height, mouseX, mouseY);
                    Cheats.renderHeld(draw, mouseX, mouseY);
                } finally {
                    draw.finish();
                }
            });
            ScreenMouseEvents.allowMouseRelease(screen).register((s, mx, my, btn) -> !BrowserPanel.mouseReleased(new MouseButtonEvent(mx, my, btn, Ui.modifiers())));
            ScreenMouseEvents.allowMouseClick(screen).register((s, mouseX, mouseY, button) -> !handleClick(container, mouseX, mouseY, button));
            ScreenMouseEvents.allowMouseScroll(screen).register((s, mouseX, mouseY, horizontal, vertical) -> !handleScroll(mouseX, mouseY, vertical));
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, key, scancode, modifiers) -> !handleKey(container, key, scancode, modifiers));
        });
    }

    private static boolean handleClick(AbstractContainerScreen<?> screen, double mouseX, double mouseY, int button) {
        MouseButtonEvent info = new MouseButtonEvent(mouseX, mouseY, button, Ui.modifiers());
        if (SettingsPopup.isOpen()) {
            return SettingsPopup.mouseClicked(info);
        }
        if (RecipePopup.isOpen()) {
            if (!RecipePopup.mouseClicked(info)) {
                BrowserPanel.mouseClicked(screen, info);
            }
            return true;
        }
        if (Cheats.holding()) {
            if (!BrowserPanel.mouseClicked(screen, info)) {
                var slot = Ui.hoveredSlot(screen);
                if (slot != null) {
                    Cheats.place(screen.getMenu().containerId, slot, button == 1);
                } else {
                    Cheats.clearHeld();
                }
            }
            return true;
        }
        return BrowserPanel.mouseClicked(screen, info);
    }

    private static boolean handleScroll(double mouseX, double mouseY, double scrollDeltaY) {
        if (SettingsPopup.isOpen()) {
            SettingsPopup.mouseScrolled(scrollDeltaY);
            return true;
        }
        if (RecipePopup.isOpen()) {
            if (RecipePopup.coversMouse()) {
                RecipePopup.mouseScrolled(scrollDeltaY);
            } else {
                BrowserPanel.mouseScrolled(mouseX, mouseY, scrollDeltaY);
            }
            return true;
        }
        return BrowserPanel.mouseScrolled(mouseX, mouseY, scrollDeltaY);
    }

    private static boolean handleKey(AbstractContainerScreen<?> screen, int key, int scancode, int modifiers) {
        KeyEvent info = new KeyEvent(key, scancode, modifiers);
        if (SettingsPopup.isOpen()) {
            return SettingsPopup.keyPressed(info);
        }
        if (RecipePopup.isOpen()) {
            if (BrowserPanel.searchFocused() && info.key() != GLFW.GLFW_KEY_ESCAPE) {
                return BrowserPanel.keyPressed(screen, info);
            }
            boolean handled = RecipePopup.keyPressed(info, Ui.mouseX(), Ui.mouseY());
            if (!handled && !RecipePopup.coversMouse()) {
                handled = BrowserPanel.keyPressed(screen, info);
            }
            return handled;
        }
        if (Cheats.holding() && info.key() == GLFW.GLFW_KEY_ESCAPE) {
            Cheats.clearHeld();
            return true;
        }
        return BrowserPanel.keyPressed(screen, info);
    }

    public static boolean onChar(Screen screen, int codePoint) {
        if (!(screen instanceof AbstractContainerScreen<?>)) {
            return false;
        }
        return (SettingsPopup.isOpen() || (RecipePopup.isOpen() && !BrowserPanel.searchFocused()))
                || BrowserPanel.charTyped(new CharacterEvent(codePoint));
    }
}
