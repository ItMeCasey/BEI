package dev.emi.emi.screen.tooltip;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

public final class EmiTooltip {
    private EmiTooltip() {}
    public static ClientTooltipComponent chance(String type, float chance) {
        return new ClientTooltipComponent() {
            @Override public int getHeight() { return 10; }
            @Override public int getWidth(Font font) { return 0; }
        };
    }
}
