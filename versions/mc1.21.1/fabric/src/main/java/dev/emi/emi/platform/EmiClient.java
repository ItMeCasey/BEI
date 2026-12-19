package dev.emi.emi.platform;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.handler.StandardRecipeHandler;
import java.util.List;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

public final class EmiClient {
    public static boolean onServer = false;
    private EmiClient() {}
    public static <T extends net.minecraft.world.inventory.AbstractContainerMenu> void sendFillRecipe(
            StandardRecipeHandler<T> handler, AbstractContainerScreen<T> screen, int syncId, int action, List<ItemStack> stacks, EmiRecipe recipe) {}
}
