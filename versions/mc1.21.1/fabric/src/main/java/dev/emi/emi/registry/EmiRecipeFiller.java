package dev.emi.emi.registry;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.handler.EmiCraftContext;
import dev.emi.emi.api.recipe.handler.EmiRecipeHandler;
import dev.emi.emi.api.recipe.handler.StandardRecipeHandler;
import java.util.List;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

public final class EmiRecipeFiller {
    private EmiRecipeFiller() {}
    public static <T extends AbstractContainerMenu> boolean clientFill(StandardRecipeHandler<T> handler, EmiRecipe recipe,
            AbstractContainerScreen<T> screen, List<ItemStack> stacks, EmiCraftContext.Destination destination) { return false; }
    public static <T extends AbstractContainerMenu> List<EmiRecipeHandler<T>> getAllHandlers(AbstractContainerScreen<T> screen) { return List.of(); }
    public static <T extends AbstractContainerMenu> EmiRecipeHandler<T> getFirstValidHandler(EmiRecipe recipe, AbstractContainerScreen<T> screen) { return null; }
    public static <T extends AbstractContainerMenu> List<ItemStack> getStacks(StandardRecipeHandler<T> handler, EmiRecipe recipe,
            AbstractContainerScreen<T> screen, int amount) { return List.of(); }
    public static <T extends AbstractContainerMenu> boolean performFill(EmiRecipe recipe, AbstractContainerScreen<T> screen,
            EmiCraftContext.Type type, EmiCraftContext.Destination destination, int amount) { return false; }
}
