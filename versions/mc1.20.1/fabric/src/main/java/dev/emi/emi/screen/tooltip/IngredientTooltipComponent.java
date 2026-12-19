package dev.emi.emi.screen.tooltip;

import dev.emi.emi.api.stack.EmiIngredient;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

public class IngredientTooltipComponent implements ClientTooltipComponent {
    public IngredientTooltipComponent(List<? extends EmiIngredient> ingredients) {}
    @Override public int getHeight() { return 0; }
    @Override public int getWidth(Font font) { return 0; }
}
