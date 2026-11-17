package com.itmecasey.bei.client;

import com.itmecasey.bei.api.FluidStacks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

/**
 * Draws a fluid stack (see {@link FluidStacks}) as the fluid's own texture, tinted the way the game tints it, in place of
 * the bucket that carries it. The version-specific part of fluid drawing lives here.
 */
public final class FluidArt {
    private FluidArt() {
    }

    /** Draws the stack as a fluid and returns true, or returns false (nothing drawn) when it is an ordinary item. */
    public static boolean draw(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        Fluid fluid = FluidStacks.fluidOf(stack);
        if (fluid == null) {
            return false;
        }
        try {
            FluidModel model = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluid.defaultFluidState());
            var state = fluid.defaultFluidState();
            int tint = model.tintSource() == null ? 0xFFFFFFFF : 0xFF000000 | model.tintSource().color(state.createLegacyBlock());
            g.blitSprite(RenderPipelines.GUI_TEXTURED, model.stillMaterial().sprite(), x, y, 16, 16, tint);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
