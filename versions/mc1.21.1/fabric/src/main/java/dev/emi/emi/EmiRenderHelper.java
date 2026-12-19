package dev.emi.emi;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.runtime.EmiDrawContext;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

public final class EmiRenderHelper {
    public static final ResourceLocation BUTTONS = ResourceLocation.fromNamespaceAndPath("emi", "textures/gui/buttons.png");
    public static final ResourceLocation WIDGETS = ResourceLocation.fromNamespaceAndPath("emi", "textures/gui/widgets.png");
    private EmiRenderHelper() {}

    public static void drawSlotHightlight(EmiDrawContext context, int x, int y, int w, int h, int z) {
        context.fill(x, y, w, h, 0x80FFFFFF);
    }

    public static Component getAmountText(EmiIngredient stack, long amount) {
        return Component.literal(Long.toString(amount));
    }

    public static void renderCatalyst(EmiIngredient stack, EmiDrawContext context, int x, int y) {}
    public static void renderIngredient(EmiIngredient stack, EmiDrawContext context, int x, int y) {}
    public static void renderRemainder(EmiIngredient stack, EmiDrawContext context, int x, int y) {}
    public static void renderTag(EmiIngredient stack, EmiDrawContext context, int x, int y) {}
}
