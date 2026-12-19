package dev.emi.emi.screen.tooltip;

import dev.emi.emi.api.stack.EmiIngredient;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

public class RemainderTooltipComponent implements ClientTooltipComponent {
    public RemainderTooltipComponent(EmiIngredient ingredient) {}
    @Override public int getHeight() { return 0; }
    @Override public int getWidth(Font font) { return 0; }
}
