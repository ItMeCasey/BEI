package com.itmecasey.bei.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.itmecasey.bei.Bei;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * Wires the browser panel and its popups into every container screen (inventory, chests, crafting
 * tables...). While a popup is open it takes all input.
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

    /** The panel is drawn before the screen's own hover text, so tooltips stay on top of it. */
    @SubscribeEvent
    public static void onForeground(ScreenEvent.Render.Foreground event) {
        if (!popupOpen() && event.getScreen() instanceof AbstractContainerScreen<?> screen) {
            renderPanel(screen, event.getGuiGraphics(), event.getGuiGraphics().mouseX(), event.getGuiGraphics().mouseY());
        }
    }

    private static void renderPanel(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        boolean covered = SettingsPopup.isOpen() || RecipePopup.coversMouse();
        int mx = covered ? -1000 : mouseX;
        int my = covered ? -1000 : mouseY;
        BrowserPanel.renderInventoryHighlight(graphics, screen);
        BrowserPanel.render(screen, graphics, mx, my);
    }

    @SubscribeEvent
    public static void onRender(ScreenEvent.Render.Post event) {
        if (event.getScreen() instanceof AbstractContainerScreen<?> screen) {
            int rawX = event.getGuiGraphics().mouseX();
            int rawY = event.getGuiGraphics().mouseY();
            // With a popup open the panel stays here, so its own hover text is not hidden under the popup.
            if (popupOpen()) {
                renderPanel(screen, event.getGuiGraphics(), rawX, rawY);
            }
            RecipePopup.render(event.getGuiGraphics(), screen.width, screen.height, rawX, rawY);
            SettingsPopup.render(event.getGuiGraphics(), screen.width, screen.height, rawX, rawY);
            Cheats.renderHeld(event.getGuiGraphics(), rawX, rawY);
        }
    }

    @SubscribeEvent
    public static void onClick(ScreenEvent.MouseButtonPressed.Pre event) {
        if (handleClick(event)) {
            event.setCanceled(true);
        }
    }

    private static boolean handleClick(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)) {
            return false;
        }
        if (SettingsPopup.isOpen()) {
            return SettingsPopup.mouseClicked(event.getMouseButtonEvent());
        }
        if (RecipePopup.isOpen()) {
            if (!RecipePopup.mouseClicked(event.getMouseButtonEvent())) {
                // The item list works as usual (it replaces what the popup shows); the screen behind it ignores the click.
                BrowserPanel.mouseClicked(screen, event.getMouseButtonEvent());
            }
            return true;
        }
        if (Cheats.holding()) {
            if (BrowserPanel.mouseClicked(screen, event.getMouseButtonEvent())) {
                return true;
            }
            var slot = Ui.hoveredSlot(screen);
            if (slot != null) {
                Cheats.place(screen.getMenu().containerId, slot, MouseButtons.isRight(event.getMouseButtonEvent().button()));
            } else {
                Cheats.clearHeld();
            }
            return true;
        }
        return BrowserPanel.mouseClicked(screen, event.getMouseButtonEvent());
    }

    @SubscribeEvent
    public static void onRelease(ScreenEvent.MouseButtonReleased.Pre event) {
        if (event.getScreen() instanceof AbstractContainerScreen<?> && BrowserPanel.mouseReleased(event.getMouseButtonEvent())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onScroll(ScreenEvent.MouseScrolled.Pre event) {
        if (handleScroll(event)) {
            event.setCanceled(true);
        }
    }

    private static boolean handleScroll(ScreenEvent.MouseScrolled.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?>)) {
            return false;
        }
        if (SettingsPopup.isOpen()) {
            SettingsPopup.mouseScrolled(event.getScrollDeltaY());
            return true;
        }
        if (RecipePopup.isOpen()) {
            if (RecipePopup.coversMouse()) {
                RecipePopup.mouseScrolled(event.getScrollDeltaY());
            } else {
                BrowserPanel.mouseScrolled(event.getMouseX(), event.getMouseY(), event.getScrollDeltaY());
            }
            return true;
        }
        return BrowserPanel.mouseScrolled(event.getMouseX(), event.getMouseY(), event.getScrollDeltaY());
    }

    @SubscribeEvent
    public static void onKey(ScreenEvent.KeyPressed.Pre event) {
        if (handleKey(event)) {
            event.setCanceled(true);
        }
    }

    private static boolean handleKey(ScreenEvent.KeyPressed.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)) {
            return false;
        }
        Minecraft game = Minecraft.getInstance();
        if (SettingsPopup.isOpen()) {
            return SettingsPopup.keyPressed(event.getKeyEvent());
        }
        if (RecipePopup.isOpen()) {
            if (BrowserPanel.searchFocused() && event.getKeyEvent().key() != com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
                return BrowserPanel.keyPressed(screen, event.getKeyEvent());
            }
            boolean handled = RecipePopup.keyPressed(event.getKeyEvent(), game.mouseHandler.getScaledXPos(game.getWindow()),
                    game.mouseHandler.getScaledYPos(game.getWindow()));
            if (!handled && !RecipePopup.coversMouse()) {
                handled = BrowserPanel.keyPressed(screen, event.getKeyEvent());
            }
            return handled;
        }
        if (Cheats.holding() && event.getKeyEvent().key() == InputConstants.KEY_ESCAPE) {
            Cheats.clearHeld();
            return true;
        }
        return BrowserPanel.keyPressed(screen, event.getKeyEvent());
    }

    @SubscribeEvent
    public static void onChar(ScreenEvent.CharacterTyped.Pre event) {
        if (handleChar(event)) {
            event.setCanceled(true);
        }
    }

    private static boolean handleChar(ScreenEvent.CharacterTyped.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?>)) {
            return false;
        }
        return (SettingsPopup.isOpen() || (RecipePopup.isOpen() && !BrowserPanel.searchFocused())) || BrowserPanel.charTyped(event.getCharacterEvent());
    }
}
