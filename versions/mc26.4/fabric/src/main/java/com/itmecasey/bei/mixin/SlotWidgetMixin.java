package com.itmecasey.bei.mixin;

import com.itmecasey.bei.client.RecipePopup;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The container screen's own slot tooltip must not show through the recipe popup. */
@Mixin(SlotWidget.class)
public abstract class SlotWidgetMixin {
    @Inject(method = "extractTooltipForNextRenderPass", at = @At("HEAD"), cancellable = true)
    private void bei$hideTooltipUnderPopup(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (RecipePopup.coversMouse()) {
            ci.cancel();
        }
    }
}
