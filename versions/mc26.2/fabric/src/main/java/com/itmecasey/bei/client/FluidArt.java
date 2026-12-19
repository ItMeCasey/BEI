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
            int tint = 0xFFFFFFFF;
            if (model.tintSource() != null) {
                var mc = Minecraft.getInstance();
                var state = fluid.defaultFluidState().createLegacyBlock();
                int rgb = mc.level != null && mc.player != null
                        ? model.tintSource().colorInWorld(state, mc.level, mc.player.blockPosition())
                        : model.tintSource().color(state);
                tint = (rgb & 0x00FFFFFF) == 0 ? 0xFFFFFFFF : 0xFF000000 | rgb;
            }
            if (fluid.isSame(net.minecraft.world.level.material.Fluids.WATER) && tint == 0xFFFFFFFF) {
                tint = 0xFF3F76E4;
            }
            g.blitSprite(RenderPipelines.GUI_TEXTURED, model.stillMaterial().sprite(), x, y, 16, 16, tint);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
