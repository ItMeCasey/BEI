package dev.emi.emi.api.stack;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;

/** Minimal list ingredient implementation compatible with EMI's API jar. */
public class ListEmiIngredient implements EmiIngredient {
    private final List<? extends EmiIngredient> ingredients;
    private final List<EmiStack> fullList;
    private long amount;
    private float chance = 1;

    public ListEmiIngredient(List<? extends EmiIngredient> ingredients, long amount) {
        this.ingredients = List.copyOf(ingredients);
        this.fullList = this.ingredients.stream().flatMap(i -> i.getEmiStacks().stream()).toList();
        if (this.fullList.isEmpty()) {
            throw new IllegalArgumentException("ListEmiIngredient cannot be empty");
        }
        this.amount = amount;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof ListEmiIngredient other && other.getEmiStacks().equals(this.getEmiStacks());
    }

    @Override public int hashCode() { return fullList.hashCode(); }

    @Override
    public EmiIngredient copy() {
        ListEmiIngredient copy = new ListEmiIngredient(ingredients, amount);
        copy.setChance(chance);
        return copy;
    }

    @Override public String toString() { return "Ingredient" + fullList; }
    @Override public List<EmiStack> getEmiStacks() { return fullList; }
    @Override public long getAmount() { return amount; }
    @Override public EmiIngredient setAmount(long amount) { this.amount = amount; return this; }
    @Override public float getChance() { return chance; }
    @Override public EmiIngredient setChance(float chance) { this.chance = chance; return this; }

    @Override
    public void render(GuiGraphics draw, int x, int y, float delta, int flags) {
        if (!fullList.isEmpty()) {
            int idx = (int) ((System.currentTimeMillis() / 1000L) % fullList.size());
            fullList.get(idx).render(draw, x, y, delta, flags);
        }
    }

    @Override
    public List<ClientTooltipComponent> getTooltip() {
        return fullList.isEmpty() ? List.of() : fullList.get(0).getTooltip();
    }

    public List<? extends EmiIngredient> getIngredients() { return ingredients; }
}
