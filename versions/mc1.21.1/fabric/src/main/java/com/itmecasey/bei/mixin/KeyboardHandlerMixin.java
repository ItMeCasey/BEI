package com.itmecasey.bei.mixin;

import com.itmecasey.bei.client.ScreenHooks;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Routes typed characters to BEI while a popup or search bar is active (1.21.1 Fabric Screen API has no allowCharType). */
@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "charTyped", at = @At("HEAD"), cancellable = true)
    private void bei$onCharTyped(long window, int codePoint, int modifiers, CallbackInfo ci) {
        if (window == this.minecraft.getWindow().getWindow() && ScreenHooks.onChar(this.minecraft.screen, codePoint)) {
            ci.cancel();
        }
    }
}
