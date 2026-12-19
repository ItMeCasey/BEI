package dev.emi.emi.widget;

import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import net.minecraft.client.gui.GuiGraphics;

public class RecipeButtonWidget extends Widget {
    private final Bounds bounds;
    public RecipeButtonWidget(int x, int y, int u, int v, EmiRecipe recipe) {
        this.bounds = new Bounds(x, y, 12, 12);
    }
    public int getTextureOffset(int mouseX, int mouseY) { return 0; }
    @Override public Bounds getBounds() { return bounds; }
    @Override public void render(GuiGraphics draw, int mouseX, int mouseY, float delta) {}
}
