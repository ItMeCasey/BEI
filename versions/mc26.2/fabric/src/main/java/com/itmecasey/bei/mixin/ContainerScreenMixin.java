package com.itmecasey.bei.mixin;

import com.itmecasey.bei.client.RecipePopup;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The container screen's own slot tooltip must not show through the recipe popup. */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin {
    @Inject(method = "extractTooltip", at = @At("HEAD"), cancellable = true)
    private void bei$hideTooltipUnderPopup(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
        if (RecipePopup.coversMouse()) {
            ci.cancel();
        }
    }
}
