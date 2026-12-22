package com.itmecasey.bei.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/**
 * Wires the browser panel and its popups into every container screen (inventory, chests, crafting
 * tables...). While a popup is open it takes all input (except outside clicks/scrolls/unhandled hotkeys
 * which route to the browser panel).
 */
public final class ScreenHooks {
    private ScreenHooks() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof AbstractContainerScreen<?> container)) {
                return;
            }
            BrowserPanel.layout(container);
            // The panel is drawn before the screen's own hover text, so tooltips stay on top of it.
            ScreenEvents.afterForeground(screen).register((s, graphics) -> {
                int mouseX = (int) client.mouseHandler.getScaledXPos(client.getWindow());
                int mouseY = (int) client.mouseHandler.getScaledYPos(client.getWindow());
                if (!popupOpen()) {
                    renderPanel(container, graphics, mouseX, mouseY);
                }
            });
            ScreenEvents.afterExtract(screen).register((s, graphics) -> {
                int mouseX = (int) client.mouseHandler.getScaledXPos(client.getWindow());
                int mouseY = (int) client.mouseHandler.getScaledYPos(client.getWindow());
                // With a popup open the panel stays here, so its own hover text is not hidden under the popup.
                if (popupOpen()) {
                    renderPanel(container, graphics, mouseX, mouseY);
                }
                RecipePopup.render(graphics, container.width, container.height, mouseX, mouseY);
                SettingsPopup.render(graphics, container.width, container.height, mouseX, mouseY);
                Cheats.renderHeld(graphics, mouseX, mouseY);
            });
            ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> !handleClick(container, event));
            ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> !BrowserPanel.mouseReleased(event));
            ScreenMouseEvents.allowMouseScroll(screen).register((s, mouseX, mouseY, horizontal, vertical) -> !handleScroll(container, mouseX, mouseY, vertical));
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> !handleKey(container, event));
            ScreenKeyboardEvents.allowCharType(screen).register((s, event) -> !onChar(container, event));
        });
    }

    private static boolean popupOpen() {
        return RecipePopup.isOpen() || SettingsPopup.isOpen();
    }

    private static void renderPanel(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        boolean covered = SettingsPopup.isOpen() || RecipePopup.coversMouse();
        int mx = covered ? -1000 : mouseX;
        int my = covered ? -1000 : mouseY;
        BrowserPanel.renderInventoryHighlight(graphics, screen);
        BrowserPanel.render(screen, graphics, mx, my);
    }

    private static boolean handleClick(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
        if (SettingsPopup.isOpen()) {
            return SettingsPopup.mouseClicked(event);
        }
        if (RecipePopup.isOpen()) {
            if (!RecipePopup.mouseClicked(event)) {
                BrowserPanel.mouseClicked(screen, event);
            }
            return true;
        }
        if (Cheats.holding()) {
            if (BrowserPanel.mouseClicked(screen, event)) {
                return true;
            }
            var slot = Ui.hoveredSlot(screen);
            if (slot != null) {
                Cheats.place(screen.getMenu().containerId, slot, MouseButtons.isRight(event.button()));
            } else {
                Cheats.clearHeld();
            }
            return true;
        }
        return BrowserPanel.mouseClicked(screen, event);
    }

    private static boolean handleScroll(AbstractContainerScreen<?> screen, double mouseX, double mouseY, double scrollDeltaY) {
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

    private static boolean handleKey(AbstractContainerScreen<?> screen, KeyEvent event) {
        Minecraft game = Minecraft.getInstance();
        if (SettingsPopup.isOpen()) {
            return SettingsPopup.keyPressed(event);
        }
        if (RecipePopup.isOpen()) {
            if (BrowserPanel.searchFocused() && event.key() != InputConstants.KEY_ESCAPE) {
                return BrowserPanel.keyPressed(screen, event);
            }
            boolean handled = RecipePopup.keyPressed(event, game.mouseHandler.getScaledXPos(game.getWindow()),
                    game.mouseHandler.getScaledYPos(game.getWindow()));
            if (!handled && !RecipePopup.coversMouse()) {
                handled = BrowserPanel.keyPressed(screen, event);
            }
            return handled;
        }
        if (Cheats.holding() && event.key() == InputConstants.KEY_ESCAPE) {
            Cheats.clearHeld();
            return true;
        }
        return BrowserPanel.keyPressed(screen, event);
    }

    public static boolean onChar(Screen screen, CharacterEvent event) {
        if (!(screen instanceof AbstractContainerScreen<?>)) {
            return false;
        }
        return (SettingsPopup.isOpen() || (RecipePopup.isOpen() && !BrowserPanel.searchFocused())) || BrowserPanel.charTyped(event);
    }
}
