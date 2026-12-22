package com.itmecasey.bei.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.itmecasey.bei.Bei;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ContainerScreenEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Wires the browser panel and its popups into every container screen (inventory, chests, crafting
 * tables...). While a popup is open it takes all input.
 */
@Mod.EventBusSubscriber(modid = Bei.MODID, value = Dist.CLIENT)
public final class ScreenHooks {
    private ScreenHooks() {
    }

    private static boolean popupOpen() {
        return RecipePopup.isOpen() || SettingsPopup.isOpen();
    }

    /** The game screen's own slot tooltip must not show through the recipe popup. */
    @SubscribeEvent
    public static boolean onTooltip(RenderTooltipEvent.Pre event) {
        return RecipePopup.coversMouse();
    }

    @SubscribeEvent
    public static void onInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof AbstractContainerScreen<?> screen) {
            BrowserPanel.layout(screen);
        }
    }

    /** The panel is drawn before the screen's own hover text, so tooltips stay on top of it. */
    @SubscribeEvent
    public static void onForeground(ContainerScreenEvent.Render.Foreground event) {
        if (!popupOpen()) {
            GuiGraphicsExtractor graphics = event.getGuiGraphics();
            // Some versions fire this event moved to the screen's corner; the panel uses window coordinates.
            graphics.pose().pushMatrix();
            graphics.pose().identity();
            renderPanel(event.getContainerScreen(), graphics, event.getMouseX(), event.getMouseY());
            graphics.pose().popMatrix();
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
            // With a popup open the panel stays here, so its own hover text is not hidden under the popup.
            if (popupOpen()) {
                renderPanel(screen, event.getGuiGraphics(), event.getMouseX(), event.getMouseY());
            }
            RecipePopup.render(event.getGuiGraphics(), screen.width, screen.height, event.getMouseX(), event.getMouseY());
            SettingsPopup.render(event.getGuiGraphics(), screen.width, screen.height, event.getMouseX(), event.getMouseY());
            Cheats.renderHeld(event.getGuiGraphics(), event.getMouseX(), event.getMouseY());
        }
    }

    @SubscribeEvent
    public static boolean onClick(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)) {
            return false;
        }
        if (SettingsPopup.isOpen()) {
            return SettingsPopup.mouseClicked(event.getInfo());
        }
        if (RecipePopup.isOpen()) {
            if (!RecipePopup.mouseClicked(event.getInfo())) {
                // The item list works as usual (it replaces what the popup shows); the screen behind it ignores the click.
                BrowserPanel.mouseClicked(screen, event.getInfo());
            }
            return true;
        }
        if (Cheats.holding()) {
            if (BrowserPanel.mouseClicked(screen, event.getInfo())) {
                return true;
            }
            var slot = screen.getSlotUnderMouse();
            if (slot != null) {
                Cheats.place(screen.getMenu().containerId, slot, MouseButtons.isRight(event.getInfo().button()));
            } else {
                Cheats.clearHeld();
            }
            return true;
        }
        return BrowserPanel.mouseClicked(screen, event.getInfo());
    }

    @SubscribeEvent
    public static boolean onRelease(ScreenEvent.MouseButtonReleased.Pre event) {
        if (event.getScreen() instanceof AbstractContainerScreen<?>) {
            return BrowserPanel.mouseReleased(new net.minecraft.client.input.MouseButtonEvent(event.getMouseX(), event.getMouseY(), new net.minecraft.client.input.MouseButtonInfo(event.getButton(), 0)));
        }
        return false;
    }

    @SubscribeEvent
    public static boolean onScroll(ScreenEvent.MouseScrolled.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?>)) {
            return false;
        }
        if (SettingsPopup.isOpen()) {
            SettingsPopup.mouseScrolled(event.getDeltaY());
            return true;
        }
        if (RecipePopup.isOpen()) {
            if (RecipePopup.coversMouse()) {
                RecipePopup.mouseScrolled(event.getDeltaY());
            } else {
                BrowserPanel.mouseScrolled(event.getMouseX(), event.getMouseY(), event.getDeltaY());
            }
            return true;
        }
        return BrowserPanel.mouseScrolled(event.getMouseX(), event.getMouseY(), event.getDeltaY());
    }

    @SubscribeEvent
    public static boolean onKey(ScreenEvent.KeyPressed.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)) {
            return false;
        }
        Minecraft game = Minecraft.getInstance();
        if (SettingsPopup.isOpen()) {
            return SettingsPopup.keyPressed(event.getInfo());
        }
        if (RecipePopup.isOpen()) {
            if (BrowserPanel.searchFocused() && event.getInfo().key() != com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
                return BrowserPanel.keyPressed(screen, event.getInfo());
            }
            boolean handled = RecipePopup.keyPressed(event.getInfo(), game.mouseHandler.getScaledXPos(game.getWindow()),
                    game.mouseHandler.getScaledYPos(game.getWindow()));
            if (!handled && !RecipePopup.coversMouse()) {
                handled = BrowserPanel.keyPressed(screen, event.getInfo());
            }
            return handled;
        }
        if (Cheats.holding() && event.getInfo().key() == InputConstants.KEY_ESCAPE) {
            Cheats.clearHeld();
            return true;
        }
        return BrowserPanel.keyPressed(screen, event.getInfo());
    }

    @SubscribeEvent
    public static boolean onChar(ScreenEvent.CharacterTyped.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?>)) {
            return false;
        }
        return (SettingsPopup.isOpen() || (RecipePopup.isOpen() && !BrowserPanel.searchFocused())) || BrowserPanel.charTyped(event.getInfo());
    }
}
