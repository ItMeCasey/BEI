package dev.emi.emi.api.stack;

import dev.emi.emi.runtime.EmiTagKey;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.material.Fluid;

/** Minimal tag ingredient implementation compatible with EMI's API jar. */
public class TagEmiIngredient implements EmiIngredient {
    private final ResourceLocation id;
    private final List<EmiStack> stacks;
    public final TagKey<?> key;
    private final EmiTagKey<?> tagKey;
    private long amount;
    private float chance = 1;

    public TagEmiIngredient(TagKey<?> key, long amount) {
        this(EmiTagKey.of(key), resolveTag(key), amount);
    }

    public TagEmiIngredient(TagKey<?> key, List<EmiStack> stacks, long amount) {
        this(EmiTagKey.of(key), stacks, amount);
    }

    public TagEmiIngredient(EmiTagKey<?> key, long amount) {
        this(key, resolveTag(key.key()), amount);
    }

    private TagEmiIngredient(EmiTagKey<?> key, List<EmiStack> stacks, long amount) {
        this.id = key.key().location();
        this.key = key.key();
        this.tagKey = key;
        this.stacks = stacks == null ? List.of() : List.copyOf(stacks);
        this.amount = amount;
    }

    @SuppressWarnings("unchecked")
    private static List<EmiStack> resolveTag(TagKey<?> raw) {
        List<EmiStack> out = new ArrayList<>();
        try {
            if (raw.registry().equals(BuiltInRegistries.ITEM.key())) {
                for (var h : BuiltInRegistries.ITEM.getTagOrEmpty((TagKey<Item>) raw)) {
                    out.add(new ItemEmiStack(h.value().getDefaultInstance(), 1));
                }
            } else if (raw.registry().equals(BuiltInRegistries.FLUID.key())) {
                for (var h : BuiltInRegistries.FLUID.getTagOrEmpty((TagKey<Fluid>) raw)) {
                    out.add(new FluidEmiStack(h.value()));
                }
            }
        } catch (RuntimeException ignored) {}
        return out;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof TagEmiIngredient tag && tag.key.equals(this.key);
    }

    @Override public int hashCode() { return id.hashCode(); }

    @Override
    public EmiIngredient copy() {
        TagEmiIngredient copy = new TagEmiIngredient(tagKey, stacks, amount);
        copy.setChance(chance);
        return copy;
    }

    @Override public List<EmiStack> getEmiStacks() { return stacks; }
    @Override public long getAmount() { return amount; }
    @Override public EmiIngredient setAmount(long amount) { this.amount = amount; return this; }
    @Override public float getChance() { return chance; }
    @Override public EmiIngredient setChance(float chance) { this.chance = chance; return this; }

    @Override
    public void render(GuiGraphics draw, int x, int y, float delta, int flags) {
        if (!stacks.isEmpty()) {
            int idx = (int) ((System.currentTimeMillis() / 1000L) % stacks.size());
            stacks.get(idx).render(draw, x, y, delta, flags);
        }
    }

    @Override
    public List<ClientTooltipComponent> getTooltip() {
        return stacks.isEmpty() ? List.of() : stacks.get(0).getTooltip();
    }
}
