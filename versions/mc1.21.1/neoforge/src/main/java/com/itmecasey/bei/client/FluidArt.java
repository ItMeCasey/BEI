package com.itmecasey.bei.client;

import com.itmecasey.bei.api.FluidStacks;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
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
    public static boolean draw(GuiGraphics g, ItemStack stack, int x, int y) {
        Fluid fluid = FluidStacks.fluidOf(stack);
        if (fluid == null) {
            return false;
        }
        try {
            IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(fluid);
            ResourceLocation texture = extensions.getStillTexture();
            TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture);
            int tint = extensions.getTintColor();
            g.setColor((tint >> 16 & 255) / 255F, (tint >> 8 & 255) / 255F, (tint & 255) / 255F, 1F);
            g.blit(x, y, 0, 16, 16, sprite);
            g.setColor(1F, 1F, 1F, 1F);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
