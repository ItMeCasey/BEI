package com.itmecasey.bei.mixin;

import me.shedaniel.math.Rectangle;
import me.shedaniel.rei.api.client.gui.widgets.Panel;
import me.shedaniel.rei.api.client.gui.widgets.Widgets;
import me.shedaniel.rei.impl.ClientInternals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * REI's recipe background reads REI's config, which does not exist without REI. Every plugin category that draws one
 * would be skipped, so the bridge's panel is returned directly.
 */
@Mixin(value = Widgets.class, remap = false)
public abstract class ReiRecipeBaseMixin {
    @Inject(method = "createRecipeBase(Lme/shedaniel/math/Rectangle;)Lme/shedaniel/rei/api/client/gui/widgets/Panel;",
            at = @At("HEAD"), cancellable = true)
    private static void bei$recipeBase(Rectangle bounds, CallbackInfoReturnable<Panel> cir) {
        cir.setReturnValue(ClientInternals.getWidgetsProvider().createPanelWidget(bounds));
    }
}
