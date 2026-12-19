package com.itmecasey.bei.client;

import com.itmecasey.bei.api.FluidStacks;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandler;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

/** Draws a fluid stack as the fluid's own tinted sprite via Fabric's FluidRenderHandlerRegistry (1.21.1). */
public final class FluidArt {
    private FluidArt() {
    }

    public static boolean draw(GuiGraphics g, ItemStack stack, int x, int y) {
        Fluid fluid = FluidStacks.fluidOf(stack);
        if (fluid == null) {
            return false;
        }
        try {
            FluidRenderHandler handler = FluidRenderHandlerRegistry.INSTANCE.get(fluid);
            if (handler == null) {
                return false;
            }
            Minecraft mc = Minecraft.getInstance();
            TextureAtlasSprite[] sprites = handler.getFluidSprites(mc.level,
                    mc.player != null ? mc.player.blockPosition() : null, fluid.defaultFluidState());
            if (sprites == null || sprites.length == 0 || sprites[0] == null) {
                return false;
            }
            int tint = handler.getFluidColor(mc.level,
                    mc.player != null ? mc.player.blockPosition() : null, fluid.defaultFluidState());
            if ((tint & 0x00FFFFFF) == 0) {
                tint = 0xFFFFFF;
            }
            g.setColor((tint >> 16 & 255) / 255F, (tint >> 8 & 255) / 255F, (tint & 255) / 255F, 1F);
            g.blit(x, y, 0, 16, 16, sprites[0]);
            g.setColor(1F, 1F, 1F, 1F);
            return true;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }
}
